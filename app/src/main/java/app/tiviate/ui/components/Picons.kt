package app.tiviate.ui.components

import android.net.Uri
import app.tiviate.data.db.ChannelEntity
import app.tiviate.data.sync.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import java.util.Locale

/**
 * Resolves channel logos against the public Picons UTF8SNP index.
 *
 * The index maps channel/service identifiers and channel names to a canonical logo filename.
 * We keep the index in memory for the current process and only resolve channels that have no
 * provider/EPG/local logo candidate.
 */
internal object Picons {
    private const val INDEX_URL =
        "https://raw.githubusercontent.com/picons/picons/master/build-source/utf8snp.index"
    private const val LOGO_BASE =
        "https://raw.githubusercontent.com/picons/picons/master/build-source/logos/"
    private val mutex = Mutex()
    @Volatile private var index: Map<String, String>? = null
    private val client by lazy { HttpClients.create() }

    suspend fun logoCandidates(channel: ChannelEntity): List<String> = withContext(Dispatchers.IO) {
        val lookup = index ?: mutex.withLock {
            index ?: downloadIndex().also { index = it }
        }
        if (lookup.isEmpty()) return@withContext emptyList()

        // Picons service/tvg identifiers take priority over display names.
        val keys = buildList {
            channel.tvgId?.trim()?.takeIf(String::isNotEmpty)?.let { addAll(keysFor(it)) }
            sequenceOf(channel.tvgName, channel.name)
                .filterNotNull()
                .flatMap { keysFor(it).asSequence() }
                .forEach(::add)
        }.distinct()

        val slug = keys.firstNotNullOfOrNull { lookup[it] } ?: return@withContext emptyList()
        val encoded = Uri.encode(slug)
        listOf("${LOGO_BASE}${encoded}.default.svg", "${LOGO_BASE}${encoded}.default.png")
    }

    private fun keysFor(value: String): List<String> {
        val lower = value.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return emptyList()
        val compact = lower.filter(Char::isLetterOrDigit)
        return listOf(lower, compact).filter(String::isNotEmpty).distinct()
    }

    private fun downloadIndex(): Map<String, String> = runCatching {
        val request = Request.Builder().url(INDEX_URL).header("Accept", "text/plain").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching emptyMap()
            response.body?.string().orEmpty().lineSequence().mapNotNull { line ->
                val separator = line.indexOf('=')
                if (separator <= 0 || separator == line.lastIndex) null
                else line.substring(0, separator).trim().lowercase(Locale.ROOT) to
                    line.substring(separator + 1).trim()
            }.filter { (key, slug) -> key.isNotEmpty() && slug.isNotEmpty() }.toMap()
        }
    }.getOrDefault(emptyMap())
}
