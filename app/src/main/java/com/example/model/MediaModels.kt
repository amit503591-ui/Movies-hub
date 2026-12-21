package com.example.model

enum class MediaType(val apiValue: String, val label: String) {
    MOVIE("MOVIE", "Movie"),
    TV_SHOW("TV_SHOW", "TV Show");

    companion object {
        fun fromRaw(raw: String?): MediaType =
            entries.firstOrNull { it.apiValue == raw || it.name == raw } ?: MOVIE
    }
}

enum class WatchStatus(val apiValue: String, val label: String) {
    WATCHED("WATCHED", "Watched"),
    WATCHLIST("WATCHLIST", "Watchlist");

    companion object {
        fun fromRaw(raw: String?): WatchStatus =
            entries.firstOrNull { it.apiValue == raw || it.name == raw } ?: WATCHLIST
    }
}

enum class ThemeMode(val storageKey: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: DARK
    }
}

data class CastMember(
    val name: String,
    val role: String,
    val photoUrl: String? = null,
)

data class WatchLink(
    val label: String,
    val provider: String,
    val url: String,
    val supportsDownload: Boolean = true,
    val isFree: Boolean = false,
    val isDirectDownload: Boolean = false,
)

data class MediaItem(
    val id: String,
    val externalId: String,
    val type: MediaType,
    val title: String,
    val releaseYear: String,
    val runtimeMinutes: Int? = null,
    val contentRating: String? = null,
    val externalRating: Double? = null,
    val genres: List<String> = emptyList(),
    val storyline: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val directorOrNetwork: String? = null,
    val officialTrailerStreamUrl: String? = null,
    val officialTrailerYoutubeUrl: String = "",
    val iframeEmbedUrl: String? = null,
    val freeSourceBadge: String? = null,
    val officialWatchLinks: List<WatchLink> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val statusLabel: String? = null,
    val releaseDateIso: String? = null,
    val popularityScore: Double = 0.0,
    val language: String = "English",
    val region: String? = null,
)

data class LanguageOption(
    val name: String,
    val itunesCountry: String,
    val searchTerm: String,
)

object CatalogTaxonomy {
    val ALL_GENRES: List<String> = listOf(
        "All",
        "Action",
        "Adventure",
        "Animation",
        "Anime",
        "Biography",
        "Classic",
        "Comedy",
        "Crime",
        "Documentary",
        "Drama",
        "Family",
        "Fantasy",
        "History",
        "Horror",
        "Music",
        "Mystery",
        "Mythology",
        "Romance",
        "Sci-Fi",
        "Sports",
        "Thriller",
        "War",
        "Western",
    )

    val INDIAN_LANGUAGES: Set<String> = setOf(
        "Hindi",
        "Tamil",
        "Telugu",
        "Malayalam",
        "Kannada",
        "Bengali",
        "Marathi",
        "Punjabi",
        "Gujarati",
    )

    val ALL_LANGUAGES: List<LanguageOption> = listOf(
        LanguageOption(name = "All", itunesCountry = "US", searchTerm = ""),
        LanguageOption(name = "Hindi", itunesCountry = "IN", searchTerm = "hindi"),
        LanguageOption(name = "Tamil", itunesCountry = "IN", searchTerm = "tamil"),
        LanguageOption(name = "Telugu", itunesCountry = "IN", searchTerm = "telugu"),
        LanguageOption(name = "Malayalam", itunesCountry = "IN", searchTerm = "malayalam"),
        LanguageOption(name = "Kannada", itunesCountry = "IN", searchTerm = "kannada"),
        LanguageOption(name = "Bengali", itunesCountry = "IN", searchTerm = "bengali"),
        LanguageOption(name = "Marathi", itunesCountry = "IN", searchTerm = "marathi"),
        LanguageOption(name = "Punjabi", itunesCountry = "IN", searchTerm = "punjabi"),
        LanguageOption(name = "Gujarati", itunesCountry = "IN", searchTerm = "gujarati"),
        LanguageOption(name = "English", itunesCountry = "US", searchTerm = "english"),
        LanguageOption(name = "Korean", itunesCountry = "KR", searchTerm = "korean"),
        LanguageOption(name = "Japanese", itunesCountry = "JP", searchTerm = "japanese"),
        LanguageOption(name = "Spanish", itunesCountry = "ES", searchTerm = "spanish"),
        LanguageOption(name = "French", itunesCountry = "FR", searchTerm = "french"),
        LanguageOption(name = "German", itunesCountry = "DE", searchTerm = "german"),
        LanguageOption(name = "Italian", itunesCountry = "IT", searchTerm = "italian"),
        LanguageOption(name = "Chinese", itunesCountry = "HK", searchTerm = "chinese"),
        LanguageOption(name = "Turkish", itunesCountry = "TR", searchTerm = "turkish"),
        LanguageOption(name = "Portuguese", itunesCountry = "BR", searchTerm = "portuguese"),
        LanguageOption(name = "Arabic", itunesCountry = "AE", searchTerm = "arabic"),
        LanguageOption(name = "Russian", itunesCountry = "RU", searchTerm = "russian"),
        LanguageOption(name = "Thai", itunesCountry = "TH", searchTerm = "thai"),
    )

    fun isIndianItem(item: MediaItem): Boolean {
        if (item.region.equals("India", ignoreCase = true)) return true
        return item.language in INDIAN_LANGUAGES ||
            item.genres.any {
                it.equals("Bollywood", ignoreCase = true) ||
                    it.equals("Indian Cinema", ignoreCase = true) ||
                    it.equals("Tollywood", ignoreCase = true) ||
                    it.equals("Kollywood", ignoreCase = true)
            }
    }

    fun languageNames(): List<String> = ALL_LANGUAGES.map { it.name }

    fun findLanguage(name: String): LanguageOption? =
        ALL_LANGUAGES.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun matchesGenre(item: MediaItem, selectedGenre: String): Boolean {
        if (selectedGenre.equals("All", ignoreCase = true)) return true
        val target = selectedGenre.lowercase()
        return item.genres.any { g ->
            val lower = g.lowercase()
            lower == target ||
                lower.contains(target) ||
                (target == "sci-fi" && (lower.contains("science fiction") || lower.contains("sci-fi"))) ||
                (target == "anime" && (lower.contains("anime") || (lower.contains("animation") && item.language.equals("Japanese", ignoreCase = true)))) ||
                (target == "action" && lower.contains("action"))
        }
    }

    fun matchesLanguage(item: MediaItem, selectedLanguage: String): Boolean {
        if (selectedLanguage.equals("All", ignoreCase = true)) return true
        return item.language.equals(selectedLanguage, ignoreCase = true)
    }
}

data class RecommendationItem(
    val media: MediaItem,
    val matchPercent: Int,
    val reason: String,
)

data class RatingBreakdown(
    val averageRating: Double,
    val totalReviews: Int,
    val starCounts: Map<Int, Int>,
) {
    fun fractionForStar(star: Int): Float {
        if (totalReviews <= 0) return 0f
        return (starCounts[star] ?: 0).toFloat() / totalReviews.toFloat()
    }

    companion object {
        fun fromReviews(reviews: List<MediaReview>): RatingBreakdown {
            if (reviews.isEmpty()) {
                return RatingBreakdown(
                    averageRating = 0.0,
                    totalReviews = 0,
                    starCounts = (1..5).associateWith { 0 },
                )
            }
            val counts = (1..5).associateWith { star ->
                reviews.count { it.rating.toInt() == star }
            }
            val avg = reviews.map { it.rating.toDouble() }.average()
            return RatingBreakdown(
                averageRating = avg,
                totalReviews = reviews.size,
                starCounts = counts,
            )
        }
    }
}
