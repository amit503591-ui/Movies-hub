package com.example.model

data class UserProfile(
    val id: String = "local_user",
    val displayName: String = "Cinephile",
    val favoriteGenres: List<String> = emptyList(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
)

data class WatchHistoryEntry(
    val id: String = "",
    val mediaId: String = "",
    val mediaType: String = MediaType.MOVIE.apiValue,
    val title: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val genres: List<String> = emptyList(),
    val castNames: List<String> = emptyList(),
    val director: String? = null,
    val releaseYear: String = "",
    val status: String = WatchStatus.WATCHED.apiValue,
    val userRating: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun parsedType(): MediaType = MediaType.fromRaw(mediaType)
    fun parsedStatus(): WatchStatus = WatchStatus.fromRaw(status)
}

data class MediaReview(
    val id: String = "",
    val authorName: String = "Cinephile",
    val mediaId: String = "",
    val mediaType: String = MediaType.MOVIE.apiValue,
    val mediaTitle: String = "",
    val rating: Long = 5L,
    val headline: String = "",
    val body: String = "",
    val containsSpoilers: Boolean = false,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun parsedType(): MediaType = MediaType.fromRaw(mediaType)
}
