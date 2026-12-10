package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.model.MediaReview
import com.example.model.MediaType
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String = LOCAL_USER_ID,
    val displayName: String = "Cinephile",
    val favoriteGenres: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toModel(): UserProfile = UserProfile(
        id = id,
        displayName = displayName,
        favoriteGenres = favoriteGenres,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )

    companion object {
        const val LOCAL_USER_ID = "local_user"
    }
}

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val mediaId: String,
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
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toModel(): WatchHistoryEntry = WatchHistoryEntry(
        id = mediaId,
        mediaId = mediaId,
        mediaType = mediaType,
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        genres = genres,
        castNames = castNames,
        director = director,
        releaseYear = releaseYear,
        status = status,
        userRating = userRating,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "media_reviews")
data class MediaReviewEntity(
    @PrimaryKey val id: String,
    val authorName: String = "Cinephile",
    val mediaId: String,
    val mediaType: String = MediaType.MOVIE.apiValue,
    val mediaTitle: String = "",
    val rating: Long = 5L,
    val headline: String = "",
    val body: String = "",
    val containsSpoilers: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toModel(): MediaReview = MediaReview(
        id = id,
        authorName = authorName,
        mediaId = mediaId,
        mediaType = mediaType,
        mediaTitle = mediaTitle,
        rating = rating,
        headline = headline,
        body = body,
        containsSpoilers = containsSpoilers,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

class StringListConverter {
    @TypeConverter
    fun fromStringList(list: List<String>): String {
        if (list.isEmpty()) return ""
        return list.joinToString(separator = DELIMITER) { it.replace(DELIMITER, " ") }
    }

    @TypeConverter
    fun toStringList(serialized: String): List<String> {
        if (serialized.isBlank()) return emptyList()
        return serialized.split(DELIMITER).map { it.trim() }.filter { it.isNotBlank() }
    }

    private companion object {
        const val DELIMITER = "\u001F"
    }
}
