package com.crystalplayer.tv.trailer

import android.net.Uri
import java.io.IOException

data class ExtractedTrailer(
    val videoId: String,
    val streamUrl: String,
    val expiresAtEpochMs: Long,
    val isAdaptiveHlsOrDash: Boolean = false
)

interface TrailerExtractor {
    @Throws(IOException::class)
    suspend fun resolveTrailer(videoIdOrUrl: String): ExtractedTrailer?
}

object YouTubeIdParser {
    private val regexes = listOf(
        Regex("""(?:v=|/vi/|/v/|/e/|/embed/|/shorts/)([A-Za-z0-9_-]{11})"""),
        Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
        Regex("""^([A-Za-z0-9_-]{11})$""")
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        for (re in regexes) {
            val match = re.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return Uri.parse(trimmed).getQueryParameter("v")?.takeIf { it.length == 11 }
    }
}
