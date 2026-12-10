package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

interface WikipediaCastApi {
    @GET("w/api.php")
    suspend fun searchPage(
        @Query("action") action: String = "query",
        @Query("list") list: String = "search",
        @Query("srsearch") query: String,
        @Query("srlimit") limit: Int = 3,
        @Query("format") format: String = "json",
    ): WikiSearchResponseDto

    @GET("w/api.php")
    suspend fun getSections(
        @Query("action") action: String = "parse",
        @Query("page") page: String,
        @Query("prop") prop: String = "sections",
        @Query("format") format: String = "json",
    ): WikiSectionsResponseDto

    @GET("w/api.php")
    suspend fun getSectionWikitext(
        @Query("action") action: String = "parse",
        @Query("page") page: String,
        @Query("section") section: String,
        @Query("prop") prop: String = "wikitext",
        @Query("format") format: String = "json",
    ): WikiWikitextResponseDto

    @GET("w/api.php")
    suspend fun getPageThumbnails(
        @Query("action") action: String = "query",
        @Query("titles") titles: String,
        @Query("prop") prop: String = "pageimages",
        @Query("pithumbsize") thumbSize: Int = 240,
        @Query("redirects") redirects: Int = 1,
        @Query("format") format: String = "json",
    ): WikiThumbnailsResponseDto
}

@JsonClass(generateAdapter = true)
data class WikiSearchResponseDto(val query: WikiSearchQueryDto? = null)

@JsonClass(generateAdapter = true)
data class WikiSearchQueryDto(val search: List<WikiSearchHitDto> = emptyList())

@JsonClass(generateAdapter = true)
data class WikiSearchHitDto(val title: String? = null)

@JsonClass(generateAdapter = true)
data class WikiSectionsResponseDto(val parse: WikiSectionsParseDto? = null)

@JsonClass(generateAdapter = true)
data class WikiSectionsParseDto(val sections: List<WikiSectionDto> = emptyList())

@JsonClass(generateAdapter = true)
data class WikiSectionDto(val index: String? = null, val line: String? = null)

@JsonClass(generateAdapter = true)
data class WikiWikitextResponseDto(val parse: WikiWikitextParseDto? = null)

@JsonClass(generateAdapter = true)
data class WikiWikitextParseDto(val wikitext: WikiWikitextBodyDto? = null)

@JsonClass(generateAdapter = true)
data class WikiWikitextBodyDto(@Json(name = "*") val content: String? = null)

@JsonClass(generateAdapter = true)
data class WikiThumbnailsResponseDto(val query: WikiThumbnailsQueryDto? = null)

@JsonClass(generateAdapter = true)
data class WikiThumbnailsQueryDto(val pages: Map<String, WikiPageThumbDto>? = null)

@JsonClass(generateAdapter = true)
data class WikiPageThumbDto(val title: String? = null, val thumbnail: WikiThumbUrlDto? = null)

@JsonClass(generateAdapter = true)
data class WikiThumbUrlDto(val source: String? = null)
