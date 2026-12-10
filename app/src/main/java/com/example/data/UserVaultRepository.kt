package com.example.data

import com.example.data.local.CineVaultDao
import com.example.data.local.MediaReviewEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.WatchHistoryEntity
import com.example.model.MediaItem
import com.example.model.MediaReview
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UserVaultRepository(
    private val dao: CineVaultDao,
) {
    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "entry" }
    }

    fun observeUserProfile(): Flow<UserProfile?> =
        dao.observeUserProfile().map { it?.toModel() }

    suspend fun ensureUserProfile(): Result<Unit> {
        return try {
            if (dao.getUserProfile() == null) {
                val now = System.currentTimeMillis()
                dao.upsertUserProfile(
                    UserProfileEntity(
                        id = UserProfileEntity.LOCAL_USER_ID,
                        displayName = "Cinephile",
                        favoriteGenres = emptyList(),
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFavoriteGenres(genres: List<String>): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val current = dao.getUserProfile()
            val bounded = genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
            dao.upsertUserProfile(
                UserProfileEntity(
                    id = UserProfileEntity.LOCAL_USER_ID,
                    displayName = current?.displayName ?: "Cinephile",
                    favoriteGenres = bounded,
                    createdAtMillis = current?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(displayName: String): Result<Unit> {
        return try {
            val safeName = displayName.trim().take(60).ifBlank { "Cinephile" }
            val now = System.currentTimeMillis()
            val current = dao.getUserProfile()
            dao.upsertUserProfile(
                UserProfileEntity(
                    id = UserProfileEntity.LOCAL_USER_ID,
                    displayName = safeName,
                    favoriteGenres = current?.favoriteGenres.orEmpty(),
                    createdAtMillis = current?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeWatchHistory(): Flow<List<WatchHistoryEntry>> =
        dao.observeWatchHistory().map { list -> list.map { it.toModel() } }

    suspend fun upsertWatchEntry(
        media: MediaItem,
        status: WatchStatus,
        userRating: Int = 0,
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val existing = dao.getWatchEntry(media.id)
            val safeRating = userRating.coerceIn(0, 5).toLong()
            val safeTitle = media.title.trim().take(200).ifBlank { "Untitled" }
            val safeGenres = media.genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
            val safeCast = media.cast.map { it.name.trim() }.filter { it.isNotBlank() }.distinct().take(15)
            val safeYear = media.releaseYear.trim().take(16)

            dao.upsertWatchEntry(
                WatchHistoryEntity(
                    mediaId = media.id,
                    mediaType = media.type.apiValue,
                    title = safeTitle,
                    posterUrl = media.posterUrl?.take(1000),
                    backdropUrl = media.backdropUrl?.take(1000),
                    genres = safeGenres,
                    castNames = safeCast,
                    director = media.directorOrNetwork?.take(120),
                    releaseYear = safeYear,
                    status = status.apiValue,
                    userRating = safeRating,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeWatchEntry(mediaId: String): Result<Unit> {
        return try {
            dao.deleteWatchEntry(mediaId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeReviewsForMedia(mediaId: String): Flow<List<MediaReview>> =
        dao.observeReviewsForMedia(mediaId).map { list -> list.map { it.toModel() } }

    fun observeUserReviews(): Flow<List<MediaReview>> =
        dao.observeAllReviews().map { list -> list.map { it.toModel() } }

    suspend fun submitReview(
        media: MediaItem,
        rating: Int,
        headline: String,
        body: String,
        containsSpoilers: Boolean,
    ): Result<Unit> {
        return try {
            val safeRating = rating.coerceIn(1, 5).toLong()
            val safeHeadline = headline.trim().take(120)
            val safeBody = body.trim().take(1500)
            require(safeHeadline.isNotEmpty()) { "Please enter a review headline." }
            require(safeBody.isNotEmpty()) { "Please enter your review thoughts." }

            val now = System.currentTimeMillis()
            val reviewId = "review_${sanitizeId(media.id)}"
            val existing = dao.getReviewById(reviewId)
            val authorName = dao.getUserProfile()?.displayName?.takeIf { it.isNotBlank() } ?: "Cinephile"
            val safeTitle = media.title.trim().take(200).ifBlank { "Untitled" }

            dao.upsertReview(
                MediaReviewEntity(
                    id = reviewId,
                    authorName = authorName,
                    mediaId = media.id,
                    mediaType = media.type.apiValue,
                    mediaTitle = safeTitle,
                    rating = safeRating,
                    headline = safeHeadline,
                    body = safeBody,
                    containsSpoilers = containsSpoilers,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteReview(reviewId: String): Result<Unit> {
        return try {
            dao.deleteReview(reviewId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
