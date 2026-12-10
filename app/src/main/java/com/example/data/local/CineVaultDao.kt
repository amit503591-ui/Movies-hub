package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CineVaultDao {
    @Query("SELECT * FROM user_profile WHERE id = :id LIMIT 1")
    fun observeUserProfile(id: String = UserProfileEntity.LOCAL_USER_ID): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = :id LIMIT 1")
    suspend fun getUserProfile(id: String = UserProfileEntity.LOCAL_USER_ID): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM watch_history ORDER BY updatedAtMillis DESC")
    fun observeWatchHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getWatchEntry(mediaId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchEntry(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE mediaId = :mediaId")
    suspend fun deleteWatchEntry(mediaId: String)

    @Query("SELECT * FROM media_reviews WHERE mediaId = :mediaId ORDER BY updatedAtMillis DESC")
    fun observeReviewsForMedia(mediaId: String): Flow<List<MediaReviewEntity>>

    @Query("SELECT * FROM media_reviews ORDER BY updatedAtMillis DESC")
    fun observeAllReviews(): Flow<List<MediaReviewEntity>>

    @Query("SELECT * FROM media_reviews WHERE id = :reviewId LIMIT 1")
    suspend fun getReviewById(reviewId: String): MediaReviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReview(review: MediaReviewEntity)

    @Query("DELETE FROM media_reviews WHERE id = :reviewId")
    suspend fun deleteReview(reviewId: String)
}
