package com.crystalplayer.tv.epg

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class EpgCacheRepository(private val cacheDir: File) {
    @Volatile private var indexByChannel: Map<String, List<EpgProgramme>> = emptyMap()

    suspend fun loadFromCache(nowMs: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val xml = File(cacheDir, "xtream_epg.xml")
        val fallback = File(cacheDir, "xtream_short_epg.json")
        pruneExpiredCache(xmlFile, shortJsonFile, nowMs)
        val xmlParsed = if (xmlFile.isFile && xmlFile.length() > 0L) runCatching { parseXmlTv(xmlFile) }.getOrDefault(emptyMap()) else emptyMap()
        val parsed = (if (xmlParsed.isNotEmpty()) xmlParsed else if (shortJsonFile.isFile && shortJsonFile.length() > 0L) parseShortEpgJson(shortJsonFile) else emptyMap()).mapValues
            xml.isFile && xml.length() > 0L -> runCatching { parseXmlTv(xml) }.getOrElse {
                if (fallback.isFile && fallback.length() > 0L) parseShortEpgJson(fallback) else emptyMap()
            }
            fallback.isFile && fallback.length() > 0L -> parseShortEpgJson(fallback)
            else -> emptyMap()
        }.mapValues { (_, entries) -> entries.filter { it.endEpochMs > nowMs - 6 * 60 * 60 * 1000L }.sortedBy { it.startEpochMs } }
        indexByChannel = parsed
        parsed.values.sumOf { it.size }
    }

    fun nowNextFor(channelKey: String, nowMs: Long = System.currentTimeMillis()): ChannelEpgNowNext {
        val entries = indexByChannel[channelKey] ?: return ChannelEpgNowNext(null, null)
        val currentIndex = entries.indexOfFirst { nowMs >= it.startEpochMs && nowMs < it.endEpochMs }
        val current = if (currentIndex >= 0) entries[currentIndex] else null
        val next = if (currentIndex >= 0) entries.drop(currentIndex + 1).firstOrNull()
            else entries.firstOrNull { it.startEpochMs > nowMs }
        return ChannelEpgNowNext(current, next)
    }

    private fun pruneExpiredCache(xml: File, fallback: File, nowMs: Long) {
        val maxAge = 24L * 60L * 60L * 1000L
        listOf(xml, fallback, File(cacheDir, "xtream_epg.xml.part"), File(cacheDir, "xtream_short_epg.json.part"))
            .filter { it.exists() && nowMs - it.lastModified() > maxAge }
            .forEach { it.delete() }
    }

    private fun parseXmlTv(file: File): Map<String, List<EpgProgramme>> {
        val result = LinkedHashMap<String, MutableList<EpgProgramme>>()
        file.inputStream().buffered().use { input ->
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(input, null)
            }
            var event = parser.eventType
            var channel = ""
            var start = 0L
            var end = 0L
            var title = ""
            var description: String? = null
            var active = false
            var tag = ""
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        tag = parser.name.orEmpty()
                        if (tag == "programme") {
                            active = true
                            channel = parser.getAttributeValue(null, "channel").orEmpty()
                            start = parseXmlTvDate(parser.getAttributeValue(null, "start"))
                            end = parseXmlTvDate(parser.getAttributeValue(null, "stop"))
                            title = ""
                            description = null
                        }
                    }
                    XmlPullParser.TEXT -> if (active) {
                        val value = parser.text?.trim().orEmpty()
                        if (value.isNotEmpty()) when (tag) {
                            "title" -> if (title.isEmpty()) title = value
                            "desc" -> if (description == null) description = value
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme" && active) {
                            if (channel.isNotBlank() && title.isNotBlank() && end > start) {
                                result.getOrPut(channel) { mutableListOf() }
                                    .add(EpgProgramme(channel, title, start, end, description))
                            }
                            active = false
                        }
                        tag = ""
                    }
                }
                event = parser.next()
            }
        }
        return result.mapValues { (_, values) -> values.sortedBy { it.startEpochMs } }
    }

    private fun parseShortEpgJson(file: File): Map<String, List<EpgProgramme>> {
        val text = file.bufferedReader().use { it.readText() }
        val result = LinkedHashMap<String, MutableList<EpgProgramme>>()
        // Current cache format: array of {stream_id, epg_listings}; accept keyed objects too.
        val root = runCatching { JSONObject(text) }.getOrNull()
        if (root != null) {
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val listings = root.optJSONObject(key)?.optJSONArray("epg_listings") ?: continue
                addListings(result, key, listings)
            }
        } else {
            val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyMap()
            for (i in 0 until array.length()) {
                val channel = array.optJSONObject(i) ?: continue
                val streamId = channel.optString("stream_id").takeIf { it.isNotBlank() }
                val epgId = channel.optString("epg_channel_id").takeIf { it.isNotBlank() && it != "null" }
                val listings = channel.optJSONArray("epg_listings") ?: JSONArray()
                if (epgId != null) addListings(result, epgId, listings)
                if (streamId != null && streamId != epgId) addListings(result, streamId, listings)
            }
        }
        return result.mapValues { (_, values) -> values.sortedBy { it.startEpochMs } }
    }

    private fun addListings(
        target: MutableMap<String, MutableList<EpgProgramme>>,
        channelKey: String,
        listings: JSONArray
    ) {
        val values = target.getOrPut(channelKey) { mutableListOf() }
        for (i in 0 until listings.length()) {
            val item = listings.optJSONObject(i) ?: continue
            val title = decodeText(item.optString("title")).trim()
            if (title.isEmpty()) continue
            val start = timestampMs(item.opt("start_timestamp") ?: item.opt("start"))
            val end = timestampMs(item.opt("stop_timestamp") ?: item.opt("end_timestamp") ?: item.opt("stop"))
            if (start <= 0L || end <= start) continue
            values.add(EpgProgramme(
                channelKey, title, start, end,
                decodeText(item.optString("description")).takeIf { it.isNotBlank() }
            ))
        }
    }

    private fun timestampMs(value: Any?): Long {
        val raw = value?.toString()?.trim().orEmpty()
        val numeric = raw.toLongOrNull() ?: return parseXmlTvDate(raw)
        return if (numeric < 10_000_000_000L) numeric * 1000L else numeric
    }

    private fun decodeText(value: String): String {
        val clean = value.trim()
        if (clean.isEmpty()) return clean
        return runCatching {
            String(android.util.Base64.decode(clean, android.util.Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault(clean).takeIf { it.isNotBlank() } ?: clean
    }

    private fun parseXmlTvDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmm Z", "yyyyMMddHHmmss", "yyyyMMddHHmm")
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw.trim())
            }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return 0L
    }
}
