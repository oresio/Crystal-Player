package com.nexusiptv.data

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nexusiptv.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MetadataCache(context: Context) {
    private val cacheFile = File(context.cacheDir, "nexus_metadata_cache.json")
    private val gson = Gson()
    private val memory = mutableMapOf<String, EnrichedMetadata>()

    init {
        if (cacheFile.exists()) {
            runCatching {
                val type = object : TypeToken<Map<String, EnrichedMetadata>>() {}.type
                val loaded: Map<String, EnrichedMetadata>? = gson.fromJson(cacheFile.readText(), type)
                if (loaded != null) {
                    memory.putAll(loaded)
                }
            }
        }
    }

    private fun save() {
        runCatching { cacheFile.writeText(gson.toJson(memory)) }
    }

    suspend fun enrich(rawTitle: String, preferredType: String = "movie"): EnrichedMetadata {
        val cleanTitle = rawTitle
            .replace(Regex("""\([^)]*\)|\[[^]]*]|4K|FHD|HD|PT|EN|VIP|MULTI""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanTitle.isBlank()) return EnrichedMetadata()

        memory[cleanTitle.lowercase()]?.let { return it }

        var backdropUrl: String? = null
        var clearLogoUrl: String? = null
        var overview: String? = null
        var imdbRating: String? = null

        if (BuildConfig.TMDB_API_KEY.isNotBlank() || BuildConfig.TMDB_ACCESS_TOKEN.isNotBlank()) {
            runCatching {
                val search = NetworkClient.tmdb.search(cleanTitle)
                val match = search.results.firstOrNull { !it.backdrop_path.isNullOrBlank() }
                    ?: search.results.firstOrNull()
                if (match != null) {
                    val mediaType = match.media_type ?: preferredType
                    match.backdrop_path?.let { backdropUrl = "https://image.tmdb.org/t/p/w780$it" }
                    overview = match.overview
                    val images = NetworkClient.tmdb.getImages(mediaType, match.id)
                    val logo = images.logos.firstOrNull { it.iso_639_1 == "pt" }
                        ?: images.logos.firstOrNull { it.iso_639_1 == "en" }
                        ?: images.logos.firstOrNull()
                    logo?.file_path?.let { clearLogoUrl = "https://image.tmdb.org/t/p/w500$it" }
                }
            }
        }

        if (BuildConfig.OMDB_API_KEY.isNotBlank()) {
            runCatching {
                val omdb = NetworkClient.omdb.getByTitle(cleanTitle)
                if (!omdb.imdbRating.isNullOrBlank() && omdb.imdbRating != "N/A") {
                    imdbRating = omdb.imdbRating
                }
            }
        }

        val result = EnrichedMetadata(
            backdropUrl = backdropUrl,
            clearLogoUrl = clearLogoUrl,
            imdbRating = imdbRating,
            overview = overview
        )
        memory[cleanTitle.lowercase()] = result
        save()
        return result
    }
}

/** Descodifica Base64 usado por vários painéis Xtream no EPG */
fun decodeEpgText(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return runCatching {
        String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8)
    }.getOrDefault(raw)
}

/** Converte timestamp Unix para o formato YYYY-MM-DD:HH-mm usado no timeshift.php */
fun formatTimeshiftStart(startTimestamp: String?, fallbackStart: String?): String {
    val epoch = startTimestamp?.toLongOrNull()
    if (epoch != null) {
        val sdf = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US)
        return sdf.format(Date(epoch * 1000L))
    }
    return (fallbackStart ?: "").replace(" ", ":").take(16)
}

fun calculateDurationMinutes(startTs: String?, stopTs: String?): Int {
    val s = startTs?.toLongOrNull() ?: return 60
    val e = stopTs?.toLongOrNull() ?: return 60
    return ((e - s) / 60L).toInt().coerceIn(5, 360)
}
