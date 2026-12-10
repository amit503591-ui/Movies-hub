package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

interface ItunesMovieApi {
    @GET("search")
    suspend fun searchMovies(
        @Query("term") term: String,
        @Query("media") media: String = "movie",
        @Query("entity") entity: String = "movie",
        @Query("country") country: String = "US",
        @Query("limit") limit: Int = 25,
    ): ItunesSearchResponseDto

    @GET("lookup")
    suspend fun lookupMovie(
        @Query("id") trackId: String,
        @Query("entity") entity: String = "movie",
        @Query("country") country: String = "US",
    ): ItunesSearchResponseDto
}

@JsonClass(generateAdapter = true)
data class ItunesSearchResponseDto(
    val resultCount: Int = 0,
    val results: List<ItunesMovieDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ItunesMovieDto(
    val wrapperType: String? = null,
    val kind: String? = null,
    val trackId: Long? = null,
    val artistName: String? = null,
    val trackName: String? = null,
    val trackViewUrl: String? = null,
    val previewUrl: String? = null,
    val artworkUrl100: String? = null,
    val releaseDate: String? = null,
    val trackTimeMillis: Long? = null,
    val primaryGenreName: String? = null,
    val contentAdvisoryRating: String? = null,
    val shortDescription: String? = null,
    val longDescription: String? = null,
)
