package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.ToJson
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Official Internet Archive JSON API for discovering legal, free, public-domain & archival
 * Indian feature films, classic television series, and Films Division documentaries with
 * embeddable HTTPS iframe players (`https://archive.org/embed/{identifier}`) and downloadable files.
 */
interface ArchiveOrgApi {
    @GET("advancedsearch.php")
    suspend fun searchMovies(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = DEFAULT_FIELDS,
        @Query("sort[]") sort: List<String> = listOf("downloads desc"),
        @Query("rows") rows: Int = 20,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json",
    ): ArchiveSearchResponseDto

    @GET("metadata/{identifier}")
    suspend fun getMetadata(
        @Path("identifier") identifier: String,
    ): ArchiveMetadataResponseDto

    companion object {
        val DEFAULT_FIELDS = listOf(
            "identifier",
            "title",
            "description",
            "year",
            "date",
            "creator",
            "subject",
            "language",
            "downloads",
            "mediatype",
        )
    }
}

/**
 * Wrapper for Archive.org fields that may be returned as either a single JSON string
 * or an array of JSON strings (e.g., `description`, `subject`, `creator`, `language`).
 */
@JvmInline
value class ArchiveMultiString(val values: List<String>) {
    fun firstOrEmpty(): String = values.firstOrNull().orEmpty()
    fun joined(limit: Int = 4): String = values.filter { it.isNotBlank() }.take(limit).joinToString(" ")
}

class ArchiveMultiStringAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): ArchiveMultiString {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> ArchiveMultiString(listOf(reader.nextString()))
            JsonReader.Token.BEGIN_ARRAY -> {
                val items = mutableListOf<String>()
                reader.beginArray()
                while (reader.hasNext()) {
                    when (reader.peek()) {
                        JsonReader.Token.STRING -> items.add(reader.nextString())
                        JsonReader.Token.NUMBER -> items.add(reader.nextString())
                        else -> reader.skipValue()
                    }
                }
                reader.endArray()
                ArchiveMultiString(items)
            }
            JsonReader.Token.NUMBER -> ArchiveMultiString(listOf(reader.nextString()))
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                ArchiveMultiString(emptyList())
            }
            else -> {
                reader.skipValue()
                ArchiveMultiString(emptyList())
            }
        }
    }

    @ToJson
    fun toJson(value: ArchiveMultiString): List<String> = value.values
}

@JsonClass(generateAdapter = true)
data class ArchiveSearchResponseDto(
    val response: ArchiveSearchBodyDto? = null,
)

@JsonClass(generateAdapter = true)
data class ArchiveSearchBodyDto(
    val numFound: Int = 0,
    val docs: List<ArchiveDocDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ArchiveDocDto(
    val identifier: String? = null,
    val title: ArchiveMultiString? = null,
    val description: ArchiveMultiString? = null,
    val year: ArchiveMultiString? = null,
    val date: ArchiveMultiString? = null,
    val creator: ArchiveMultiString? = null,
    val subject: ArchiveMultiString? = null,
    val language: ArchiveMultiString? = null,
    val downloads: Long? = null,
    val mediatype: String? = null,
)

@JsonClass(generateAdapter = true)
data class ArchiveMetadataResponseDto(
    val files: List<ArchiveFileDto> = emptyList(),
    val metadata: ArchiveDocDto? = null,
)

@JsonClass(generateAdapter = true)
data class ArchiveFileDto(
    val name: String? = null,
    val format: String? = null,
    val size: String? = null,
    val length: String? = null,
)
