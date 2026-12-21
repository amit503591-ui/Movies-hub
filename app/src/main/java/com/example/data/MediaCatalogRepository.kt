package com.example.data

import android.net.Uri
import android.util.Log
import com.example.data.remote.ArchiveDocDto
import com.example.data.remote.ArchiveOrgApi
import com.example.data.remote.ItunesMovieApi
import com.example.data.remote.ItunesMovieDto
import com.example.data.remote.NetworkModule
import com.example.data.remote.TvMazeApi
import com.example.data.remote.TvMazeShowDto
import com.example.data.remote.WikipediaCastApi
import com.example.model.CastMember
import com.example.model.CatalogTaxonomy
import com.example.model.MediaItem
import com.example.model.MediaType
import com.example.model.WatchLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class MediaCatalogRepository(
    private val tvMazeApi: TvMazeApi = NetworkModule.tvMazeApi,
    private val itunesApi: ItunesMovieApi = NetworkModule.itunesMovieApi,
    private val wikipediaApi: WikipediaCastApi = NetworkModule.wikipediaCastApi,
    private val archiveOrgApi: ArchiveOrgApi = NetworkModule.archiveOrgApi,
) {
    private val mediaCache = ConcurrentHashMap<String, MediaItem>()
    private val castCache = ConcurrentHashMap<String, List<CastMember>>()
    private val archiveMetadataCache = ConcurrentHashMap<String, List<WatchLink>>()

    data class DiscoveryFeed(
        val featured: MediaItem?,
        val newLaunches: List<MediaItem>,
        val popularByYear: Map<String, List<MediaItem>>,
        val availableYears: List<String>,
        val allTimePopular: List<MediaItem>,
        val indianCinema: List<MediaItem> = emptyList(),
        val freeToStream: List<MediaItem> = emptyList(),
        val allFetched: List<MediaItem>,
    )

    suspend fun fetchDiscoveryFeed(): DiscoveryFeed = withContext(Dispatchers.IO) {
        coroutineScope {
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val recentYears = (0..4).map { (currentYear - it).toString() }
            val classicQueries = listOf("blockbuster", "oscar", "action", "sci-fi", "thriller", "comedy", "horror", "animation")

            // Seed multiple world storefronts with rich Indian language coverage
            val regionalSeeds = listOf(
                Triple("hindi", "IN", "Hindi"),
                Triple("bollywood", "IN", "Hindi"),
                Triple("tamil", "IN", "Tamil"),
                Triple("telugu", "IN", "Telugu"),
                Triple("malayalam", "IN", "Malayalam"),
                Triple("kannada", "IN", "Kannada"),
                Triple("bengali", "IN", "Bengali"),
                Triple("marathi", "IN", "Marathi"),
                Triple("punjabi", "IN", "Punjabi"),
                Triple("korean", "KR", "Korean"),
                Triple("anime", "JP", "Japanese"),
                Triple("spanish", "ES", "Spanish"),
                Triple("french", "FR", "French"),
            )

            val usQueries = (recentYears + classicQueries).distinct()
            val usMovieDeferreds = usQueries.mapIndexed { queryIdx, term ->
                async {
                    try {
                        val isClassicQuery = term in classicQueries
                        itunesApi.searchMovies(term = term, country = "US", limit = 14).results
                            .mapIndexedNotNull { rankIdx, dto ->
                                val baseScore = if (isClassicQuery) 128.0 else 112.0
                                val rankScore = (baseScore - rankIdx * 2.2).coerceAtLeast(60.0)
                                dto.toMediaItem(
                                    popularityHint = rankScore - queryIdx * 0.35,
                                    languageHint = "English",
                                )
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "iTunes US fetch failed for term=$term: ${e.message}")
                        emptyList()
                    }
                }
            }

            val regionalMovieDeferreds = regionalSeeds.map { (term, country, langName) ->
                async {
                    try {
                        itunesApi.searchMovies(term = term, country = country, limit = 12).results
                            .mapIndexedNotNull { rankIdx, dto ->
                                val score = (114.0 - rankIdx * 2.0).coerceAtLeast(64.0)
                                dto.toMediaItem(
                                    popularityHint = score,
                                    languageHint = langName,
                                    extraGenre = if (term == "anime") "Anime" else null,
                                )
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "iTunes regional fetch failed for $country/$term: ${e.message}")
                        emptyList()
                    }
                }
            }

            val recentShowsDeferred = async {
                try {
                    tvMazeApi.getWebSchedule()
                        .mapNotNull { entry ->
                            val show = entry._embedded?.show ?: return@mapNotNull null
                            if (show.name.isNullOrBlank() || show.image?.medium == null) return@mapNotNull null
                            show.toMediaItem(airdateFallback = entry.airdate)
                        }
                        .distinctBy { it.id }
                        .take(35)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "TVMaze web schedule fetch failed: ${e.message}")
                    emptyList()
                }
            }

            val catalogShowsDeferred = async {
                try {
                    val page0 = tvMazeApi.getShows(page = 0)
                    val page1 = runCatching { tvMazeApi.getShows(page = 1) }.getOrDefault(emptyList())
                    val page2 = runCatching { tvMazeApi.getShows(page = 2) }.getOrDefault(emptyList())
                    (page0 + page1 + page2)
                        .filter { !it.name.isNullOrBlank() && it.image?.original != null && !it.summary.isNullOrBlank() }
                        .sortedByDescending { (it.rating?.average ?: 6.5) * 10.0 + (it.weight ?: 50) * 0.55 }
                        .take(110)
                        .map { it.toMediaItem() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "TVMaze shows fetch failed: ${e.message}")
                    emptyList()
                }
            }

            val indianShowsDeferred = async {
                val indianQueries = listOf("hindi", "indian", "sacred games", "mirzapur", "panchayat", "scam", "mahabharat", "ramayan")
                indianQueries.map { q ->
                    async {
                        runCatching {
                            tvMazeApi.searchShows(query = q)
                                .mapNotNull { it.show?.toMediaItem() }
                                .map { show ->
                                    if (show.language.equals("English", ignoreCase = true) && q in listOf("hindi", "indian", "sacred games", "mirzapur", "panchayat", "mahabharat", "ramayan")) {
                                        show.copy(region = "India", language = "Hindi")
                                    } else {
                                        show
                                    }
                                }
                                .take(10)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten().distinctBy { it.id }
            }

            val archiveIndianDeferred = async {
                fetchArchiveIndianClassics()
            }

            val movies = (usMovieDeferreds.awaitAll().flatten() + regionalMovieDeferreds.awaitAll().flatten())
                .groupBy { it.id }
                .values
                .map { duplicates -> duplicates.maxBy { it.popularityScore } }

            val shows = (recentShowsDeferred.await() + catalogShowsDeferred.await() + indianShowsDeferred.await())
                .groupBy { it.id }
                .values
                .map { duplicates -> duplicates.maxBy { it.popularityScore } }

            val seededIndian = IndianCatalogSeeds.allItems()
            val liveArchiveIndian = archiveIndianDeferred.await()

            val allItems = (seededIndian + liveArchiveIndian + movies + shows).distinctBy { it.id }
            allItems.forEach { cacheItem(it) }

            buildDiscoveryFeed(allItems, currentYear)
        }
    }

    suspend fun fetchPopularForYear(
        year: String,
        language: String = "All",
        genre: String = "All",
    ): DiscoveryFeed = withContext(Dispatchers.IO) {
        val trimmedYear = year.trim()
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val langOption = CatalogTaxonomy.findLanguage(language)
        val country = if (language.equals("All", ignoreCase = true)) "US" else (langOption?.itunesCountry ?: "US")
        val langTag = if (language.equals("All", ignoreCase = true)) "English" else (langOption?.name ?: "English")

        if (trimmedYear.length == 4 && trimmedYear.all { it.isDigit() }) {
            val movieQuery = buildList {
                if (!language.equals("All", ignoreCase = true) && !language.equals("English", ignoreCase = true)) {
                    add(langOption?.searchTerm.orEmpty())
                }
                if (!genre.equals("All", ignoreCase = true)) {
                    add(genre)
                }
                add(trimmedYear)
            }.filter { it.isNotBlank() }.joinToString(" ")

            coroutineScope {
                val moviesDeferred = async {
                    runCatching {
                        itunesApi.searchMovies(term = movieQuery, country = country, limit = 25).results
                            .mapIndexedNotNull { rankIdx, dto ->
                                val score = (118.0 - rankIdx * 1.8).coerceAtLeast(65.0)
                                dto.toMediaItem(
                                    popularityHint = score,
                                    languageHint = langTag,
                                    extraGenre = genre.takeIf { !it.equals("All", ignoreCase = true) },
                                )
                            }
                            .filter { it.releaseYear == trimmedYear }
                    }.getOrDefault(emptyList())
                }
                val showsDeferred = async {
                    runCatching {
                        tvMazeApi.searchShows(query = trimmedYear)
                            .mapNotNull { it.show?.toMediaItem() }
                            .filter { it.releaseYear == trimmedYear }
                    }.getOrDefault(emptyList())
                }
                val newlyFetched = moviesDeferred.await() + showsDeferred.await()
                newlyFetched.forEach { cacheItem(it) }
            }
        }
        buildDiscoveryFeed(mediaCache.values.toList(), currentYear)
    }

    suspend fun fetchForGenreAndLanguage(
        genre: String,
        language: String,
    ): DiscoveryFeed = withContext(Dispatchers.IO) {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val langOption = CatalogTaxonomy.findLanguage(language)
        val isAllLang = language.equals("All", ignoreCase = true)
        val isAllGenre = genre.equals("All", ignoreCase = true)
        val country = if (isAllLang) "US" else (langOption?.itunesCountry ?: "US")
        val langTag = if (isAllLang) "English" else (langOption?.name ?: "English")

        if (!isAllLang || !isAllGenre) {
            coroutineScope {
                val movieTerms = buildList {
                    when {
                        !isAllLang && !isAllGenre -> {
                            add("${langOption?.searchTerm ?: language} $genre")
                            add(genre)
                            add(langOption?.searchTerm ?: language)
                        }
                        !isAllLang -> {
                            val langTerm = langOption?.searchTerm?.ifBlank { language } ?: language
                            add(langTerm)
                            add("$langTerm $currentYear")
                            add("$langTerm ${currentYear - 1}")
                        }
                        !isAllGenre -> {
                            add(genre)
                            add("$genre $currentYear")
                            add("$genre ${currentYear - 1}")
                        }
                    }
                }.distinct()

                val movieDeferreds = movieTerms.map { term ->
                    async {
                        runCatching {
                            itunesApi.searchMovies(term = term, country = country, limit = 20).results
                                .mapIndexedNotNull { rankIdx, dto ->
                                    val score = (116.0 - rankIdx * 1.9).coerceAtLeast(62.0)
                                    dto.toMediaItem(
                                        popularityHint = score,
                                        languageHint = langTag,
                                        extraGenre = genre.takeIf { !isAllGenre },
                                    )
                                }
                        }.getOrDefault(emptyList())
                    }
                }

                val tvTerms = buildList {
                    if (!isAllGenre) add(genre)
                    if (!isAllLang && !language.equals("English", ignoreCase = true)) {
                        add(langOption?.searchTerm?.ifBlank { language } ?: language)
                    }
                }.distinct()

                val tvDeferreds = tvTerms.map { term ->
                    async {
                        runCatching {
                            tvMazeApi.searchShows(query = term)
                                .mapNotNull { it.show?.toMediaItem() }
                                .take(20)
                        }.getOrDefault(emptyList())
                    }
                }

                val fetched = movieDeferreds.awaitAll().flatten() + tvDeferreds.awaitAll().flatten()
                fetched.forEach { cacheItem(it) }
            }
        }
        buildDiscoveryFeed(mediaCache.values.toList(), currentYear)
    }

    private fun buildDiscoveryFeed(allItems: List<MediaItem>, currentYear: Int): DiscoveryFeed {
        val newestMovies = allItems
            .filter { it.type == MediaType.MOVIE && it.releaseYear.length == 4 }
            .sortedWith(
                compareByDescending<MediaItem> { it.releaseDateIso ?: "${it.releaseYear}-01-01" }
                    .thenByDescending { it.popularityScore }
            )

        val newestShows = allItems
            .filter { it.type == MediaType.TV_SHOW && it.releaseYear.length == 4 }
            .sortedWith(
                compareByDescending<MediaItem> { it.releaseDateIso ?: "${it.releaseYear}-01-01" }
                    .thenByDescending { it.popularityScore }
            )

        val newLaunches = (newestMovies.take(60) + newestShows.take(60))
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<MediaItem> { it.releaseDateIso ?: "${it.releaseYear}-01-01" }
                    .thenByDescending { it.popularityScore }
            )

        val groupedByYear = allItems
            .filter { item ->
                val y = item.releaseYear.toIntOrNull()
                y != null && y in 1980..currentYear
            }
            .groupBy { it.releaseYear }
            .mapValues { (_, items) ->
                val sortedMovies = items.filter { it.type == MediaType.MOVIE }.sortedByDescending { it.popularityScore }
                val sortedShows = items.filter { it.type == MediaType.TV_SHOW }.sortedByDescending { it.popularityScore }
                interleaveLists(sortedMovies, sortedShows)
                    .sortedByDescending { it.popularityScore }
            }

        val recentYearSlots = (0..5).map { (currentYear - it).toString() }
        val populatedYears = groupedByYear.entries
            .filter { it.value.isNotEmpty() }
            .map { it.key }
        val availableYears = (populatedYears + recentYearSlots)
            .distinct()
            .filter { (it.toIntOrNull() ?: 0) <= currentYear }
            .sortedDescending()
            .take(12)

        val topMoviesAllTime = allItems
            .filter { it.type == MediaType.MOVIE }
            .sortedByDescending { it.popularityScore }
        val topShowsAllTime = allItems
            .filter { it.type == MediaType.TV_SHOW }
            .sortedByDescending { it.popularityScore }

        val allTimePopular = interleaveLists(topShowsAllTime, topMoviesAllTime)
            .distinctBy { it.id }
            .sortedByDescending { it.popularityScore }

        val featured = newLaunches.firstOrNull {
            it.officialTrailerStreamUrl != null && it.storyline.length > 80
        } ?: newLaunches.firstOrNull()
            ?: allTimePopular.firstOrNull()

        val indianCinema = allItems
            .filter { CatalogTaxonomy.isIndianItem(it) }
            .sortedWith(
                compareByDescending<MediaItem> { it.iframeEmbedUrl != null }
                    .thenByDescending { it.releaseDateIso ?: "${it.releaseYear}-01-01" }
                    .thenByDescending { it.popularityScore }
            )
            .take(50)

        val freeToStream = allItems
            .filter { !it.iframeEmbedUrl.isNullOrBlank() || it.officialWatchLinks.any { link -> link.isFree } }
            .sortedWith(
                compareByDescending<MediaItem> { !it.iframeEmbedUrl.isNullOrBlank() }
                    .thenByDescending { CatalogTaxonomy.isIndianItem(it) }
                    .thenByDescending { it.popularityScore }
            )
            .take(40)

        return DiscoveryFeed(
            featured = featured,
            newLaunches = newLaunches,
            popularByYear = groupedByYear,
            availableYears = availableYears,
            allTimePopular = allTimePopular,
            indianCinema = indianCinema,
            freeToStream = freeToStream,
            allFetched = allItems,
        )
    }

    suspend fun searchTitles(
        query: String,
        filterType: MediaType? = null,
        language: String = "All",
        genre: String = "All",
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val isAllLang = language.equals("All", ignoreCase = true)
        val isAllGenre = genre.equals("All", ignoreCase = true)
        if (trimmed.isEmpty() && isAllLang && isAllGenre) return@withContext emptyList()

        val langOption = CatalogTaxonomy.findLanguage(language)
        val effectiveTerm = buildList {
            if (trimmed.isNotEmpty()) add(trimmed)
            if (!isAllLang && !language.equals("English", ignoreCase = true)) {
                val langKw = langOption?.searchTerm.orEmpty()
                if (langKw.isNotBlank() && !trimmed.contains(langKw, ignoreCase = true)) {
                    add(langKw)
                }
            }
            if (!isAllGenre && !trimmed.contains(genre, ignoreCase = true)) {
                add(genre)
            }
        }.joinToString(" ").trim()

        coroutineScope {
            val movieDeferreds = if (filterType == MediaType.TV_SHOW) {
                emptyList()
            } else {
                val storefronts: List<Pair<String, String>> = when {
                    !isAllLang -> listOfNotNull(
                        (langOption?.itunesCountry ?: "US") to (langOption?.name ?: language),
                        if (langOption?.itunesCountry != "US" && trimmed.isNotEmpty()) "US" to (langOption?.name ?: language) else null,
                    )
                    trimmed.isNotEmpty() -> listOf("US" to "English", "IN" to "Hindi")
                    else -> listOf("US" to "English")
                }

                storefronts.map { (country, langHint) ->
                    async {
                        try {
                            val termForStore = if (trimmed.isNotEmpty() && isAllLang && isAllGenre) trimmed else effectiveTerm
                            itunesApi.searchMovies(term = termForStore, country = country, limit = 25).results
                                .mapIndexedNotNull { rankIdx, dto ->
                                    dto.toMediaItem(
                                        popularityHint = (115.0 - rankIdx * 1.5).coerceAtLeast(60.0),
                                        languageHint = langHint,
                                        extraGenre = genre.takeIf { !isAllGenre },
                                    )
                                }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Movie search failed ($country): ${e.message}")
                            emptyList()
                        }
                    }
                }
            }

            val showsDeferred = async {
                if (filterType == MediaType.MOVIE) return@async emptyList()
                try {
                    val tvQuery = trimmed.ifBlank { effectiveTerm }
                    tvMazeApi.searchShows(query = tvQuery)
                        .mapNotNull { it.show?.toMediaItem() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "TV show search failed: ${e.message}")
                    emptyList()
                }
            }

            val archiveDeferred = async {
                if (trimmed.isEmpty() && isAllLang) return@async emptyList()
                searchArchiveVideos(
                    query = trimmed.ifBlank { effectiveTerm },
                    languageHint = if (isAllLang) "Hindi" else language,
                    mediaTypeFilter = filterType,
                )
            }

            val fetchedMovies = movieDeferreds.awaitAll().flatten().distinctBy { it.id }
            val fetchedShows = showsDeferred.await().distinctBy { it.id }
            val fetchedArchive = archiveDeferred.await().distinctBy { it.id }
            val cachedMatches = mediaCache.values.filter { item ->
                val matchesType = filterType == null || item.type == filterType
                val matchesQuery = trimmed.isEmpty() ||
                    item.title.contains(trimmed, ignoreCase = true) ||
                    item.storyline.contains(trimmed, ignoreCase = true) ||
                    item.directorOrNetwork?.contains(trimmed, ignoreCase = true) == true ||
                    item.genres.any { it.contains(trimmed, ignoreCase = true) } ||
                    item.language.contains(trimmed, ignoreCase = true)
                val matchesLang = CatalogTaxonomy.matchesLanguage(item, language)
                val matchesGen = CatalogTaxonomy.matchesGenre(item, genre)
                matchesType && matchesQuery && matchesLang && matchesGen
            }

            val liveCombined = (fetchedArchive + interleaveLists(fetchedMovies, fetchedShows))
                .distinctBy { it.id }
            liveCombined.forEach { cacheItem(it) }

            val strictlyFilteredLive = liveCombined.filter { item ->
                val matchesType = filterType == null || item.type == filterType
                val matchesLang = CatalogTaxonomy.matchesLanguage(item, language)
                val matchesGen = CatalogTaxonomy.matchesGenre(item, genre)
                matchesType && matchesLang && matchesGen
            }

            val combined = (strictlyFilteredLive + cachedMatches)
                .distinctBy { it.id }
                .ifEmpty {
                    // If user typed a specific title query with strict filters that returned 0, show best live matches
                    if (trimmed.isNotEmpty()) {
                        liveCombined.filter { filterType == null || it.type == filterType }
                    } else {
                        emptyList()
                    }
                }

            combined.take(45)
        }
    }

    suspend fun fetchCandidatesByGenres(genres: List<String>): List<MediaItem> = withContext(Dispatchers.IO) {
        val targetGenres = genres.distinct().take(3)
        if (targetGenres.isEmpty()) return@withContext mediaCache.values.toList()

        coroutineScope {
            val fetched = targetGenres.map { genre ->
                async {
                    val m = runCatching {
                        itunesApi.searchMovies(term = genre, limit = 12).results.mapNotNull { it.toMediaItem() }
                    }.getOrDefault(emptyList())
                    val t = runCatching {
                        tvMazeApi.searchShows(query = genre).mapNotNull { it.show?.toMediaItem() }.take(8)
                    }.getOrDefault(emptyList())
                    m + t
                }
            }.awaitAll().flatten()

            fetched.forEach { cacheItem(it) }
            (mediaCache.values + fetched).distinctBy { it.id }
        }
    }

    fun getCachedMedia(mediaId: String): MediaItem? = mediaCache[mediaId]

    fun getAllCachedMedia(): List<MediaItem> = mediaCache.values.toList()

    suspend fun getMediaDetailWithCast(mediaId: String): MediaItem? = withContext(Dispatchers.IO) {
        val base = mediaCache[mediaId] ?: fetchSingleById(mediaId) ?: return@withContext null
        val cachedCast = castCache[mediaId]

        val resolvedBase = if (base.id.startsWith("archive_")) {
            enrichArchiveDownloadLinks(base)
        } else {
            attachMatchingArchiveEmbedIfAvailable(base)
        }

        if (cachedCast != null && cachedCast.isNotEmpty()) {
            return@withContext resolvedBase.copy(cast = cachedCast).also { cacheItem(it) }
        }

        val fetchedCast = when (resolvedBase.type) {
            MediaType.TV_SHOW -> fetchTvMazeCast(resolvedBase.externalId)
            MediaType.MOVIE -> fetchWikipediaMovieCast(
                resolvedBase.title,
                resolvedBase.releaseYear,
                resolvedBase.directorOrNetwork,
            )
        }

        if (fetchedCast.isNotEmpty()) {
            castCache[mediaId] = fetchedCast
        }
        val enriched = resolvedBase.copy(cast = fetchedCast.ifEmpty { resolvedBase.cast })
        cacheItem(enriched)
        enriched
    }

    private suspend fun fetchSingleById(mediaId: String): MediaItem? {
        return try {
            when {
                mediaId.startsWith("archive_") -> {
                    val identifier = mediaId.removePrefix("archive_")
                    val seeded = IndianCatalogSeeds.allItems().firstOrNull { it.id == mediaId }
                    if (seeded != null) {
                        seeded.also { cacheItem(it) }
                    } else {
                        archiveOrgApi.getMetadata(identifier).metadata?.toMediaItem(
                            fallbackIdentifier = identifier,
                            languageHint = "Hindi",
                        )?.also { cacheItem(it) }
                    }
                }
                mediaId.startsWith("tv_") -> {
                    val id = mediaId.removePrefix("tv_").toIntOrNull() ?: return null
                    tvMazeApi.getShowById(id).toMediaItem().also { cacheItem(it) }
                }
                mediaId.startsWith("movie_") -> {
                    val trackId = mediaId.removePrefix("movie_")
                    itunesApi.lookupMovie(trackId).results.firstOrNull()?.toMediaItem()?.also { cacheItem(it) }
                }
                else -> IndianCatalogSeeds.allItems().firstOrNull { it.id == mediaId }?.also { cacheItem(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Single media fetch failed for $mediaId: ${e.message}")
            null
        }
    }

    private suspend fun enrichArchiveDownloadLinks(item: MediaItem): MediaItem {
        val identifier = item.externalId
        val cachedLinks = archiveMetadataCache[identifier]
        if (cachedLinks != null) {
            return item.copy(officialWatchLinks = (cachedLinks + item.officialWatchLinks).distinctBy { it.url })
        }
        return try {
            val metadata = archiveOrgApi.getMetadata(identifier)
            val directMp4Links = metadata.files
                .filter { file ->
                    val name = file.name.orEmpty().lowercase(Locale.US)
                    val format = file.format.orEmpty().lowercase(Locale.US)
                    (name.endsWith(".mp4") || format.contains("mpeg4") || format.contains("h.264")) &&
                        !name.contains(".ia.")
                }
                .take(3)
                .mapIndexed { idx, file ->
                    val rawName = file.name.orEmpty()
                    val encodedName = rawName.split("/").joinToString("/") { Uri.encode(it) }
                    val sizeMb = file.size?.toLongOrNull()?.let { bytes ->
                        val mb = bytes / (1024L * 1024L)
                        if (mb > 0) " (${mb} MB)" else ""
                    }.orEmpty()
                    val suffix = if (idx == 0) "" else " · Part ${idx + 1}"
                    WatchLink(
                        label = "Direct Free MP4 Download$suffix$sizeMb",
                        provider = "Internet Archive",
                        url = "https://archive.org/download/$identifier/$encodedName",
                        supportsDownload = true,
                        isFree = true,
                        isDirectDownload = true,
                    )
                }
            archiveMetadataCache[identifier] = directMp4Links
            item.copy(
                officialWatchLinks = (directMp4Links + item.officialWatchLinks).distinctBy { it.url },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Archive metadata lookup skipped for $identifier: ${e.message}")
            item
        }
    }

    private suspend fun attachMatchingArchiveEmbedIfAvailable(item: MediaItem): MediaItem {
        if (!item.iframeEmbedUrl.isNullOrBlank()) return item
        if (!CatalogTaxonomy.isIndianItem(item)) return item
        return try {
            val cleanTitle = item.title.replace(Regex("[^a-zA-Z0-9 ]"), " ").trim()
            if (cleanTitle.length < 3) return item
            val query = "mediatype:movies AND title:(\"$cleanTitle\") AND (subject:(indian OR hindi OR tamil OR telugu OR bengali OR india) OR collection:(feature_films))"
            val match = archiveOrgApi.searchMovies(query = query, rows = 3)
                .response?.docs.orEmpty()
                .firstOrNull { doc ->
                    val docTitle = doc.title?.firstOrEmpty().orEmpty()
                    !doc.identifier.isNullOrBlank() &&
                        docTitle.contains(cleanTitle, ignoreCase = true)
                } ?: return item
            val id = match.identifier ?: return item
            val embedUrl = "https://archive.org/embed/$id"
            val detailsUrl = "https://archive.org/details/$id"
            val freeLink = WatchLink(
                label = "Free Stream & Download (Archive.org)",
                provider = "Internet Archive",
                url = detailsUrl,
                supportsDownload = true,
                isFree = true,
                isDirectDownload = true,
            )
            item.copy(
                iframeEmbedUrl = embedUrl,
                freeSourceBadge = "Free Stream · Archive.org",
                officialWatchLinks = (listOf(freeLink) + item.officialWatchLinks).distinctBy { it.url },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            item
        }
    }

    private suspend fun fetchArchiveIndianClassics(): List<MediaItem> = coroutineScope {
        val queries = listOf(
            "mediatype:movies AND (subject:(\"India Public Domain\" OR \"Films Division\" OR \"hindi movie\" OR \"bollywood classic\" OR \"indian cinema\")) AND NOT format:Torrent",
            "mediatype:movies AND (title:(bengali OR tamil OR telugu OR malayalam OR marathi) AND (classic OR film OR movie))",
        )
        queries.map { q ->
            async {
                try {
                    archiveOrgApi.searchMovies(query = q, rows = 14)
                        .response?.docs.orEmpty()
                        .mapNotNull { it.toMediaItem(languageHint = "Hindi") }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Archive.org Indian classics fetch skipped: ${e.message}")
                    emptyList()
                }
            }
        }.awaitAll().flatten().distinctBy { it.id }.take(20)
    }

    private suspend fun searchArchiveVideos(
        query: String,
        languageHint: String,
        mediaTypeFilter: MediaType?,
    ): List<MediaItem> {
        val sanitized = query.replace(Regex("[^a-zA-Z0-9 ]"), " ").trim()
        if (sanitized.length < 2) return emptyList()
        return try {
            val archiveQuery = "mediatype:movies AND title:($sanitized)"
            archiveOrgApi.searchMovies(query = archiveQuery, rows = 10)
                .response?.docs.orEmpty()
                .mapNotNull { doc ->
                    doc.toMediaItem(languageHint = languageHint)?.let { item ->
                        if (mediaTypeFilter == null || item.type == mediaTypeFilter) item else null
                    }
                }
                .take(8)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Archive.org live search failed for '$query': ${e.message}")
            emptyList()
        }
    }

    private fun ArchiveDocDto.toMediaItem(
        fallbackIdentifier: String? = null,
        languageHint: String = "Hindi",
    ): MediaItem? {
        val rawId = (identifier ?: fallbackIdentifier)?.trim().orEmpty()
        if (rawId.isBlank() || !SAFE_ARCHIVE_ID_REGEX.matches(rawId)) return null
        val idStr = rawId
        val rawTitle = title?.firstOrEmpty()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val lowerTitle = rawTitle.lowercase(Locale.US)
        if (lowerTitle.length < 2) return null

        val rawDesc = stripHtml(description?.joined(limit = 3))
            .ifBlank { "Free archival video available to stream in-app via Internet Archive and download legally when permitted." }
        val yearStr = (year?.firstOrEmpty() ?: date?.firstOrEmpty()?.take(4))
            ?.filter { it.isDigit() }
            ?.take(4)
            .orEmpty()
        val combinedMeta = "$rawTitle $rawDesc ${subject?.joined(limit = 6).orEmpty()} ${language?.joined(limit = 3).orEmpty()}".lowercase(Locale.US)
        val inferredLang = when {
            combinedMeta.contains("tamil") -> "Tamil"
            combinedMeta.contains("telugu") -> "Telugu"
            combinedMeta.contains("malayalam") -> "Malayalam"
            combinedMeta.contains("kannada") -> "Kannada"
            combinedMeta.contains("bengali") || combinedMeta.contains("bangla") -> "Bengali"
            combinedMeta.contains("marathi") -> "Marathi"
            combinedMeta.contains("punjabi") -> "Punjabi"
            combinedMeta.contains("gujarati") -> "Gujarati"
            combinedMeta.contains("hindi") || combinedMeta.contains("bollywood") -> "Hindi"
            languageHint.isNotBlank() && !languageHint.equals("All", ignoreCase = true) -> languageHint
            else -> "English"
        }
        val isSeries = combinedMeta.contains("tv series") ||
            combinedMeta.contains("doordarshan") ||
            combinedMeta.contains("episode") ||
            combinedMeta.contains("serial")
        val isIndian = inferredLang in CatalogTaxonomy.INDIAN_LANGUAGES ||
            combinedMeta.contains("india") ||
            combinedMeta.contains("bollywood") ||
            combinedMeta.contains("doordarshan") ||
            combinedMeta.contains("films division")

        val genres = buildList {
            add("Classic")
            if (combinedMeta.contains("documentary") || combinedMeta.contains("films division")) add("Documentary")
            if (combinedMeta.contains("comedy")) add("Comedy")
            if (combinedMeta.contains("horror") || combinedMeta.contains("ghost")) add("Horror")
            if (combinedMeta.contains("romance") || combinedMeta.contains("love")) add("Romance")
            if (combinedMeta.contains("mythology") || combinedMeta.contains("ramayan") || combinedMeta.contains("mahabharat")) add("Mythology")
            if (combinedMeta.contains("action")) add("Action")
            if (size == 1) add("Drama")
        }.distinct()

        val encodedQuery = Uri.encode("$rawTitle $yearStr full movie")
        val encodedTitle = Uri.encode(rawTitle)
        val detailsUrl = "https://archive.org/details/$idStr"
        val embedUrl = "https://archive.org/embed/$idStr"
        val posterUrl = "https://archive.org/services/img/$idStr"
        val dlCount = downloads ?: 100L
        val score = (88.0 + (kotlin.math.log10(dlCount.coerceAtLeast(10L).toDouble()) * 8.0)).coerceAtMost(135.0)

        val watchLinks = buildList {
            add(
                WatchLink(
                    label = "Free Stream & Download (Archive.org)",
                    provider = "Internet Archive",
                    url = detailsUrl,
                    supportsDownload = true,
                    isFree = true,
                    isDirectDownload = true,
                )
            )
            if (isIndian) {
                add(
                    WatchLink(
                        label = "Browse Free Indian Shows on WAVES",
                        provider = "Prasar Bharati · WAVES",
                        url = "https://www.wavespb.com/",
                        supportsDownload = false,
                        isFree = true,
                    )
                )
                add(
                    WatchLink(
                        label = "Find Official Indian Streaming",
                        provider = "JustWatch India",
                        url = "https://www.justwatch.com/in/search?q=$encodedTitle",
                        supportsDownload = true,
                        isFree = false,
                    )
                )
            }
        }

        return MediaItem(
            id = "archive_$idStr",
            externalId = idStr,
            type = if (isSeries) MediaType.TV_SHOW else MediaType.MOVIE,
            title = rawTitle.take(100),
            releaseYear = yearStr,
            runtimeMinutes = null,
            contentRating = inferredLang,
            externalRating = null,
            genres = genres,
            storyline = rawDesc.take(650),
            posterUrl = posterUrl,
            backdropUrl = posterUrl,
            directorOrNetwork = creator?.firstOrEmpty()?.takeIf { it.isNotBlank() } ?: "Internet Archive",
            officialTrailerStreamUrl = null,
            officialTrailerYoutubeUrl = "https://www.youtube.com/results?search_query=$encodedQuery",
            iframeEmbedUrl = embedUrl,
            freeSourceBadge = "Free Stream · Archive.org",
            officialWatchLinks = watchLinks,
            cast = emptyList(),
            statusLabel = "Free Stream · Archive.org",
            releaseDateIso = if (yearStr.length == 4) "$yearStr-01-01" else null,
            popularityScore = score,
            language = inferredLang,
            region = if (isIndian) "India" else null,
        )
    }

    private suspend fun fetchTvMazeCast(externalId: String): List<CastMember> {
        val numericId = externalId.toIntOrNull() ?: return emptyList()
        return try {
            tvMazeApi.getShowCast(numericId)
                .mapNotNull { entry ->
                    val name = entry.person?.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val role = entry.character?.name?.takeIf { it.isNotBlank() } ?: "Cast"
                    val photo = entry.person.image?.medium ?: entry.character?.image?.medium
                    CastMember(name = name, role = role, photoUrl = photo)
                }
                .distinctBy { it.name }
                .take(15)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "TVMaze cast fetch failed for $externalId: ${e.message}")
            emptyList()
        }
    }

    private suspend fun fetchWikipediaMovieCast(
        title: String,
        releaseYear: String,
        director: String?,
    ): List<CastMember> {
        val results = mutableListOf<CastMember>()
        try {
            val searchQuery = if (releaseYear.isNotBlank()) "$title $releaseYear film" else "$title film"
            val searchResp = wikipediaApi.searchPage(query = searchQuery)
            val pageTitle = searchResp.query?.search?.firstOrNull()?.title
            if (!pageTitle.isNullOrBlank()) {
                val sections = wikipediaApi.getSections(page = pageTitle).parse?.sections.orEmpty()
                val castSection = sections.firstOrNull { sec ->
                    val label = sec.line?.lowercase().orEmpty()
                    label == "cast" || label == "voice cast" || label.startsWith("cast")
                }
                if (castSection?.index != null) {
                    val wikitext = wikipediaApi.getSectionWikitext(
                        page = pageTitle,
                        section = castSection.index,
                    ).parse?.wikitext?.content.orEmpty()
                    val parsed = parseWikiCastLines(wikitext)
                    if (parsed.isNotEmpty()) {
                        val thumbMap = fetchActorThumbnails(parsed.map { it.name })
                        parsed.forEach { member ->
                            results.add(member.copy(photoUrl = thumbMap[member.name]))
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia cast lookup skipped for $title: ${e.message}")
        }

        if (!director.isNullOrBlank() && results.none { it.name.equals(director, ignoreCase = true) }) {
            results.add(0, CastMember(name = director, role = "Director", photoUrl = null))
        }
        return results.take(14)
    }

    private suspend fun fetchActorThumbnails(names: List<String>): Map<String, String> {
        if (names.isEmpty()) return emptyMap()
        return try {
            val joined = names.take(12).joinToString("|")
            val response = wikipediaApi.getPageThumbnails(titles = joined)
            val pages = response.query?.pages.orEmpty()
            val map = mutableMapOf<String, String>()
            pages.values.forEach { page ->
                val pageTitle = page.title
                val thumb = page.thumbnail?.source
                if (!pageTitle.isNullOrBlank() && !thumb.isNullOrBlank()) {
                    map[pageTitle] = thumb
                }
            }
            map
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseWikiCastLines(wikitext: String): List<CastMember> {
        val cast = mutableListOf<CastMember>()
        val bulletRegex = Regex("""^\*\s*\[\[([^\]|]+)(?:\|([^\]]+))?\]\](.*)""")
        wikitext.lines().forEach { rawLine ->
            val line = rawLine.trim()
            val match = bulletRegex.find(line) ?: return@forEach
            val displayName = (match.groupValues[2].ifBlank { match.groupValues[1] }).trim()
            if (displayName.length < 2 || displayName.length > 60) return@forEach
            if (displayName.startsWith("File:") || displayName.startsWith("Category:")) return@forEach

            val remainder = match.groupValues[3]
                .replace(Regex("""<ref[^>]*>.*?</ref>"""), "")
                .replace(Regex("""<ref[^/>]*/>"""), "")
                .replace(Regex("""\[\[[^\]|]+\|([^\]]+)\]\]"""), "$1")
                .replace(Regex("""\[\[([^\]]+)\]\]"""), "$1")
                .replace(Regex("""\{\{[^}]+\}\}"""), "")
                .replace("'''", "")
                .replace("''", "")
                .trim()

            val role = remainder
                .removePrefix("as ")
                .removePrefix(": ")
                .removePrefix("- ")
                .removePrefix("– ")
                .removePrefix("— ")
                .split(",", ";", ".")
                .firstOrNull()
                ?.trim()
                ?.take(48)
                .orEmpty()
                .ifBlank { "Starring" }

            cast.add(CastMember(name = displayName, role = role))
        }
        return cast.distinctBy { it.name }.take(12)
    }

    private fun cacheItem(item: MediaItem) {
        val existing = mediaCache[item.id]
        if (existing != null && existing.cast.isNotEmpty() && item.cast.isEmpty()) {
            mediaCache[item.id] = item.copy(cast = existing.cast)
        } else {
            mediaCache[item.id] = item
        }
    }

    private fun ItunesMovieDto.toMediaItem(
        popularityHint: Double = 92.0,
        languageHint: String = "English",
        extraGenre: String? = null,
    ): MediaItem? {
        val idNum = trackId ?: return null
        val name = trackName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val isoDate = releaseDate?.take(10)?.takeIf { it.length >= 4 }
        val year = isoDate?.take(4).orEmpty()
        val hiResPoster = artworkUrl100
            ?.replace("100x100bb", "600x600bb")
            ?.replace("http://", "https://")
        val storylineText = (longDescription ?: shortDescription).orEmpty().trim()
            .ifBlank { "Feature film directed by ${artistName ?: "acclaimed filmmakers"}." }
        val encodedQuery = Uri.encode("$name $year official trailer")
        val encodedTitle = Uri.encode(name)

        val inferredLanguage = inferLanguage(
            hint = languageHint,
            genreText = primaryGenreName.orEmpty(),
            titleText = name,
            descriptionText = storylineText,
        )
        val isIndian = inferredLanguage in CatalogTaxonomy.INDIAN_LANGUAGES ||
            primaryGenreName.orEmpty().contains("Bollywood", ignoreCase = true) ||
            primaryGenreName.orEmpty().contains("Indian", ignoreCase = true)

        val watchLinks = buildList {
            if (!trackViewUrl.isNullOrBlank()) {
                add(
                    WatchLink(
                        label = "Watch or Download on Apple TV",
                        provider = "Apple TV / iTunes",
                        url = trackViewUrl,
                        supportsDownload = true,
                    )
                )
            }
            if (isIndian) {
                add(
                    WatchLink(
                        label = "Check Free Indian Streams on MX Player",
                        provider = "MX Player",
                        url = "https://www.mxplayer.in/",
                        supportsDownload = true,
                        isFree = true,
                    )
                )
                add(
                    WatchLink(
                        label = "Find Free Official Full Movie on YouTube",
                        provider = "YouTube Official",
                        url = "https://www.youtube.com/results?search_query=${Uri.encode("$name full movie official")}",
                        supportsDownload = false,
                        isFree = true,
                    )
                )
            }
            add(
                WatchLink(
                    label = if (isIndian) "Find Official Indian Streaming" else "Find Official Streaming & Download",
                    provider = if (isIndian) "JustWatch India" else "JustWatch",
                    url = "https://www.justwatch.com/${if (isIndian) "in" else "us"}/search?q=$encodedTitle",
                    supportsDownload = true,
                )
            )
        }

        val baseGenres = listOfNotNull(primaryGenreName?.takeIf { it.isNotBlank() })
            .flatMap { it.split("&", "/").map { g -> g.trim() } }
            .filter { it.isNotBlank() }
        val combinedGenres = (baseGenres + listOfNotNull(extraGenre?.takeIf { it.isNotBlank() }))
            .distinct()

        val computedPopularity = popularityHint +
            (if (!previewUrl.isNullOrBlank()) 4.0 else 0.0) +
            (if (!longDescription.isNullOrBlank() && longDescription.length > 100) 2.5 else 0.0)

        return MediaItem(
            id = "movie_$idNum",
            externalId = idNum.toString(),
            type = MediaType.MOVIE,
            title = name,
            releaseYear = year,
            runtimeMinutes = trackTimeMillis?.let { (it / 60_000L).toInt() }?.takeIf { it > 0 },
            contentRating = contentAdvisoryRating?.takeIf { it.isNotBlank() },
            externalRating = null,
            genres = combinedGenres.ifEmpty { listOf("Cinema") },
            storyline = storylineText,
            posterUrl = hiResPoster,
            backdropUrl = hiResPoster,
            directorOrNetwork = artistName?.takeIf { it.isNotBlank() },
            officialTrailerStreamUrl = previewUrl?.replace("http://", "https://"),
            officialTrailerYoutubeUrl = "https://www.youtube.com/results?search_query=$encodedQuery",
            officialWatchLinks = watchLinks,
            cast = listOfNotNull(
                artistName?.takeIf { it.isNotBlank() }?.let { CastMember(name = it, role = "Director") }
            ),
            statusLabel = "Feature Film",
            releaseDateIso = isoDate,
            popularityScore = computedPopularity,
            language = inferredLanguage,
            region = if (isIndian) "India" else null,
        )
    }

    private fun inferLanguage(
        hint: String,
        genreText: String,
        titleText: String,
        descriptionText: String,
    ): String {
        val combined = "$genreText $titleText $descriptionText".lowercase()
        return when {
            genreText.contains("Bollywood", ignoreCase = true) || combined.contains("hindi") -> "Hindi"
            genreText.contains("Tamil", ignoreCase = true) || combined.contains("tamil") -> "Tamil"
            genreText.contains("Telugu", ignoreCase = true) || combined.contains("telugu") -> "Telugu"
            genreText.contains("Malayalam", ignoreCase = true) -> "Malayalam"
            genreText.contains("Kannada", ignoreCase = true) -> "Kannada"
            genreText.contains("Bengali", ignoreCase = true) || combined.contains("bengali") -> "Bengali"
            genreText.contains("Marathi", ignoreCase = true) || combined.contains("marathi") -> "Marathi"
            genreText.contains("Punjabi", ignoreCase = true) || combined.contains("punjabi") -> "Punjabi"
            genreText.contains("Gujarati", ignoreCase = true) || combined.contains("gujarati") -> "Gujarati"
            genreText.contains("Korean", ignoreCase = true) -> "Korean"
            genreText.contains("Anime", ignoreCase = true) || genreText.contains("Japanese", ignoreCase = true) -> "Japanese"
            hint.isNotBlank() && !hint.equals("All", ignoreCase = true) -> hint
            else -> "English"
        }
    }

    private fun TvMazeShowDto.toMediaItem(airdateFallback: String? = null): MediaItem {
        val showName = name.orEmpty().ifBlank { "Untitled Series" }
        val isoDate = (premiered?.take(10)?.takeIf { it.length >= 4 }
            ?: airdateFallback?.take(10)?.takeIf { it.length >= 4 })
        val year = isoDate?.take(4).orEmpty()
        val networkName = network?.name ?: webChannel?.name
        val cleanStory = stripHtml(summary).ifBlank {
            "Television series streaming on ${networkName ?: "official broadcast networks"}."
        }
        val encodedQuery = Uri.encode("$showName $year official trailer")
        val encodedTitle = Uri.encode(showName)
        val showLanguage = language?.trim()?.takeIf { it.isNotBlank() } ?: "English"
        val isIndianShow = showLanguage in CatalogTaxonomy.INDIAN_LANGUAGES ||
            cleanStory.contains("india", ignoreCase = true) ||
            cleanStory.contains("mumbai", ignoreCase = true) ||
            cleanStory.contains("delhi", ignoreCase = true) ||
            networkName.orEmpty().contains("Hotstar", ignoreCase = true) ||
            networkName.orEmpty().contains("Sony", ignoreCase = true) ||
            networkName.orEmpty().contains("ZEE", ignoreCase = true) ||
            networkName.orEmpty().contains("Colors", ignoreCase = true) ||
            networkName.orEmpty().contains("Doordarshan", ignoreCase = true) ||
            networkName.orEmpty().contains("MX", ignoreCase = true)

        val watchLinks = buildList {
            val primaryUrl = officialSite?.takeIf { it.isNotBlank() }
                ?: webChannel?.officialSite?.takeIf { it.isNotBlank() }
                ?: network?.officialSite?.takeIf { it.isNotBlank() }
            if (primaryUrl != null) {
                add(
                    WatchLink(
                        label = if (networkName != null) "Watch on $networkName" else "Official Show Site",
                        provider = networkName ?: "Official Network",
                        url = primaryUrl,
                        supportsDownload = true,
                    )
                )
            }
            if (isIndianShow) {
                add(
                    WatchLink(
                        label = "Free Indian Series on MX Player",
                        provider = "MX Player",
                        url = "https://www.mxplayer.in/",
                        supportsDownload = true,
                        isFree = true,
                    )
                )
                add(
                    WatchLink(
                        label = "Free Shows on WAVES (Prasar Bharati)",
                        provider = "Prasar Bharati · WAVES",
                        url = "https://www.wavespb.com/",
                        supportsDownload = false,
                        isFree = true,
                    )
                )
            }
            add(
                WatchLink(
                    label = if (isIndianShow) "Find Official Indian Streaming" else "Find Official Streaming & Download",
                    provider = if (isIndianShow) "JustWatch India" else "JustWatch",
                    url = "https://www.justwatch.com/${if (isIndianShow) "in" else "us"}/search?q=$encodedTitle",
                    supportsDownload = true,
                )
            )
            if (!url.isNullOrBlank()) {
                add(
                    WatchLink(
                        label = "Official Episode Guide",
                        provider = "TVMaze",
                        url = url,
                        supportsDownload = false,
                    )
                )
            }
        }

        val score = (rating?.average ?: 6.8) * 9.5 + (weight ?: 60) * 0.6

        return MediaItem(
            id = "tv_$id",
            externalId = id.toString(),
            type = MediaType.TV_SHOW,
            title = showName,
            releaseYear = year,
            runtimeMinutes = averageRuntime ?: runtime,
            contentRating = showLanguage,
            externalRating = rating?.average,
            genres = genres.orEmpty().ifEmpty { listOf("Series") },
            storyline = cleanStory,
            posterUrl = image?.medium?.replace("http://", "https://"),
            backdropUrl = (image?.original ?: image?.medium)?.replace("http://", "https://"),
            directorOrNetwork = networkName,
            officialTrailerStreamUrl = null,
            officialTrailerYoutubeUrl = "https://www.youtube.com/results?search_query=$encodedQuery",
            officialWatchLinks = watchLinks,
            cast = emptyList(),
            statusLabel = status?.takeIf { it.isNotBlank() } ?: "TV Series",
            releaseDateIso = isoDate,
            popularityScore = score,
            language = showLanguage,
            region = if (isIndianShow) "India" else null,
        )
    }

    private fun stripHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun <T> interleaveLists(first: List<T>, second: List<T>): List<T> {
        val result = mutableListOf<T>()
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) result.add(first[i])
            if (i < second.size) result.add(second[i])
        }
        return result
    }

    private companion object {
        const val TAG = "MediaCatalogRepo"
        val SAFE_ARCHIVE_ID_REGEX = Regex("^[a-zA-Z0-9._-]{2,180}$")
    }
}
