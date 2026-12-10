package com.example.data

import android.net.Uri
import android.util.Log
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
import java.util.concurrent.ConcurrentHashMap

class MediaCatalogRepository(
    private val tvMazeApi: TvMazeApi = NetworkModule.tvMazeApi,
    private val itunesApi: ItunesMovieApi = NetworkModule.itunesMovieApi,
    private val wikipediaApi: WikipediaCastApi = NetworkModule.wikipediaCastApi,
) {
    private val mediaCache = ConcurrentHashMap<String, MediaItem>()
    private val castCache = ConcurrentHashMap<String, List<CastMember>>()

    data class DiscoveryFeed(
        val featured: MediaItem?,
        val newLaunches: List<MediaItem>,
        val popularByYear: Map<String, List<MediaItem>>,
        val availableYears: List<String>,
        val allTimePopular: List<MediaItem>,
        val allFetched: List<MediaItem>,
    )

    suspend fun fetchDiscoveryFeed(): DiscoveryFeed = withContext(Dispatchers.IO) {
        coroutineScope {
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val recentYears = (0..4).map { (currentYear - it).toString() }
            val classicQueries = listOf("blockbuster", "oscar", "action", "sci-fi", "thriller", "comedy", "horror", "animation")

            // Seed multiple world storefronts so multiple languages are immediately populated
            val regionalSeeds = listOf(
                Triple("hindi", "IN", "Hindi"),
                Triple("tamil", "IN", "Tamil"),
                Triple("telugu", "IN", "Telugu"),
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

            val movies = (usMovieDeferreds.awaitAll().flatten() + regionalMovieDeferreds.awaitAll().flatten())
                .groupBy { it.id }
                .values
                .map { duplicates -> duplicates.maxBy { it.popularityScore } }

            val shows = (recentShowsDeferred.await() + catalogShowsDeferred.await())
                .groupBy { it.id }
                .values
                .map { duplicates -> duplicates.maxBy { it.popularityScore } }

            val allItems = (movies + shows).distinctBy { it.id }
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

        return DiscoveryFeed(
            featured = featured,
            newLaunches = newLaunches,
            popularByYear = groupedByYear,
            availableYears = availableYears,
            allTimePopular = allTimePopular,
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

            val fetchedMovies = movieDeferreds.awaitAll().flatten().distinctBy { it.id }
            val fetchedShows = showsDeferred.await().distinctBy { it.id }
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

            val liveCombined = interleaveLists(fetchedMovies, fetchedShows).distinctBy { it.id }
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

            combined.take(40)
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
        if (cachedCast != null && cachedCast.isNotEmpty()) {
            return@withContext base.copy(cast = cachedCast)
        }

        val fetchedCast = when (base.type) {
            MediaType.TV_SHOW -> fetchTvMazeCast(base.externalId)
            MediaType.MOVIE -> fetchWikipediaMovieCast(base.title, base.releaseYear, base.directorOrNetwork)
        }

        if (fetchedCast.isNotEmpty()) {
            castCache[mediaId] = fetchedCast
        }
        val enriched = base.copy(cast = fetchedCast.ifEmpty { base.cast })
        cacheItem(enriched)
        enriched
    }

    private suspend fun fetchSingleById(mediaId: String): MediaItem? {
        return try {
            when {
                mediaId.startsWith("tv_") -> {
                    val id = mediaId.removePrefix("tv_").toIntOrNull() ?: return null
                    tvMazeApi.getShowById(id).toMediaItem().also { cacheItem(it) }
                }
                mediaId.startsWith("movie_") -> {
                    val trackId = mediaId.removePrefix("movie_")
                    itunesApi.lookupMovie(trackId).results.firstOrNull()?.toMediaItem()?.also { cacheItem(it) }
                }
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Single media fetch failed for $mediaId: ${e.message}")
            null
        }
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
            add(
                WatchLink(
                    label = "Find Official Streaming & Download",
                    provider = "JustWatch",
                    url = "https://www.justwatch.com/us/search?q=$encodedTitle",
                    supportsDownload = true,
                )
            )
        }

        val baseGenres = listOfNotNull(primaryGenreName?.takeIf { it.isNotBlank() })
            .flatMap { it.split("&", "/").map { g -> g.trim() } }
            .filter { it.isNotBlank() }
        val combinedGenres = (baseGenres + listOfNotNull(extraGenre?.takeIf { it.isNotBlank() }))
            .distinct()

        val inferredLanguage = inferLanguage(
            hint = languageHint,
            genreText = primaryGenreName.orEmpty(),
            titleText = name,
            descriptionText = storylineText,
        )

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
            add(
                WatchLink(
                    label = "Find Official Streaming & Download",
                    provider = "JustWatch",
                    url = "https://www.justwatch.com/us/search?q=$encodedTitle",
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
        val showLanguage = language?.trim()?.takeIf { it.isNotBlank() } ?: "English"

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
    }
}
