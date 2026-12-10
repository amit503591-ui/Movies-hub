package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface TvMazeApi {
    @GET("shows")
    suspend fun getShows(@Query("page") page: Int = 0): List<TvMazeShowDto>

    @GET("search/shows")
    suspend fun searchShows(@Query("q") query: String): List<TvMazeSearchResultDto>

    @GET("shows/{id}")
    suspend fun getShowById(@Path("id") id: Int): TvMazeShowDto

    @GET("shows/{id}/cast")
    suspend fun getShowCast(@Path("id") id: Int): List<TvMazeCastEntryDto>

    @GET("schedule/web")
    suspend fun getWebSchedule(): List<TvMazeWebScheduleEntryDto>
}

@JsonClass(generateAdapter = true)
data class TvMazeWebScheduleEntryDto(
    val id: Int? = null,
    val airdate: String? = null,
    val _embedded: TvMazeEmbeddedShowDto? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeEmbeddedShowDto(
    val show: TvMazeShowDto? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeSearchResultDto(
    val score: Double? = null,
    val show: TvMazeShowDto? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeShowDto(
    val id: Int,
    val url: String? = null,
    val name: String? = null,
    val type: String? = null,
    val language: String? = null,
    val genres: List<String>? = null,
    val status: String? = null,
    val runtime: Int? = null,
    val averageRuntime: Int? = null,
    val premiered: String? = null,
    val officialSite: String? = null,
    val rating: TvMazeRatingDto? = null,
    val weight: Int? = null,
    val network: TvMazeNetworkDto? = null,
    val webChannel: TvMazeNetworkDto? = null,
    val image: TvMazeImageDto? = null,
    val summary: String? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeRatingDto(val average: Double? = null)

@JsonClass(generateAdapter = true)
data class TvMazeNetworkDto(val name: String? = null, val officialSite: String? = null)

@JsonClass(generateAdapter = true)
data class TvMazeImageDto(val medium: String? = null, val original: String? = null)

@JsonClass(generateAdapter = true)
data class TvMazeCastEntryDto(
    val person: TvMazePersonDto? = null,
    val character: TvMazeCharacterDto? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazePersonDto(val name: String? = null, val image: TvMazeImageDto? = null)

@JsonClass(generateAdapter = true)
data class TvMazeCharacterDto(val name: String? = null, val image: TvMazeImageDto? = null)
