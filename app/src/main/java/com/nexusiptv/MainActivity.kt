package com.nexusiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.*
import com.nexusiptv.data.*
import com.nexusiptv.theme.VortexColors
import com.nexusiptv.ui.player.VortexPlayerScreen
import com.nexusiptv.ui.screens.CatchupScreen
import com.nexusiptv.ui.screens.SectionCatalogScreen
import com.nexusiptv.ui.screens.SeriesDetailScreen
import com.nexusiptv.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

enum class NexusTab(val label: String) {
    HOME("Início"),
    LIVE("Canais"),
    MOVIES("Filmes"),
    SERIES("Séries"),
    CATCHUP("Catch-up"),
    SETTINGS("Definições")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = UserPrefs(this)
        val metadataCache = MetadataCache(this)

        setContent {
            val creds by prefs.credentials.collectAsState(initial = XtreamCredentials())
            var activeTab by remember { mutableStateOf(NexusTab.HOME) }
            val tabFocusRequesters = remember { NexusTab.entries.map { FocusRequester() } }
            var playing by remember { mutableStateOf<MediaCardItem?>(null) }
            var selectedSeries by remember { mutableStateOf<MediaCardItem?>(null) }

            var liveItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }
            var catchupChannels by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }
            var movieItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }
            var seriesItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }

            LaunchedEffect(creds) {
                if (creds.isConfigured) {
                    runCatching {
                        val api = NetworkClient.xtream(creds.normalizedUrl())
                        val lives = api.getLiveStreams(creds.username, creds.password)

                        liveItems = lives.take(40).map {
                            MediaCardItem(
                                id = "live_${it.stream_id}",
                                title = it.name,
                                backdropUrl = it.stream_icon ?: "",
                                streamUrl = "${creds.normalizedUrl()}live/${creds.username}/${creds.password}/${it.stream_id}.m3u8",
                                badge = if ((it.tv_archive ?: 0) == 1) "AO VIVO • ARCHIVE" else "AO VIVO",
                                isLive = true,
                                streamId = it.stream_id,
                                hasArchive = (it.tv_archive ?: 0) == 1,
                                archiveDurationDays = it.tv_archive_duration ?: 0
                            )
                        }

                        catchupChannels = liveItems.filter { it.hasArchive }

                        val vods = api.getVodStreams(creds.username, creds.password).take(30)
                        movieItems = vods.map {
                            val ext = it.container_extension ?: "mp4"
                            val meta = metadataCache.enrich(it.name, "movie")
                            MediaCardItem(
                                id = "vod_${it.stream_id}",
                                title = it.name,
                                backdropUrl = meta.backdropUrl ?: it.stream_icon ?: "",
                                clearLogoUrl = meta.clearLogoUrl,
                                streamUrl = "${creds.normalizedUrl()}movie/${creds.username}/${creds.password}/${it.stream_id}.$ext",
                                badge = meta.imdbRating?.let { r -> "IMDb $r" } ?: "HD",
                                imdbRating = meta.imdbRating
                            )
                        }

                        val sers = api.getSeries(creds.username, creds.password).take(30)
                        seriesItems = sers.map {
                            val meta = metadataCache.enrich(it.name, "tv")
                            MediaCardItem(
                                id = "ser_${it.series_id}",
                                title = it.name,
                                backdropUrl = meta.backdropUrl ?: it.cover ?: "",
                                clearLogoUrl = meta.clearLogoUrl,
                                streamUrl = "",
                                badge = meta.imdbRating?.let { r -> "IMDb $r" } ?: "SÉRIE",
                                imdbRating = meta.imdbRating,
                                seriesId = it.series_id
                            )
                        }
                    }
                }
            }

            when {
                playing != null -> {
                    VortexPlayerScreen(
                        title = playing!!.title,
                        streamUrl = playing!!.streamUrl,
                        isLive = playing!!.isLive,
                        onBack = { playing = null }
                    )
                }
                selectedSeries != null -> {
                    SeriesDetailScreen(
                        seriesTitle = selectedSeries!!.title,
                        seriesId = selectedSeries!!.seriesId!!,
                        creds = creds,
                        onPlayEpisode = { ep -> playing = ep },
                        onBack = { selectedSeries = null }
                    )
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize().background(VortexColors.ObsidianBase)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Text("NEXUS IPTV", color = VortexColors.FocusCyan, style = MaterialTheme.typography.titleLarge)
                            NexusTab.entries.forEachIndexed { index, tab ->
                                Button(
                                    onClick = { activeTab = tab },
                                    border = ButtonDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, VortexColors.FocusCyan),
                                            shape = ButtonDefaults.shape().shape
                                        )
                                    ),
                                    modifier = Modifier
                                        .focusRequester(tabFocusRequesters[index])
                                        .focusProperties {
                                            left = tabFocusRequesters[(index - 1).coerceAtLeast(0)]
                                            right = tabFocusRequesters[(index + 1).coerceAtMost(NexusTab.entries.lastIndex)]
                                        }
                                ) {
                                    Text(tab.label)
                                }
                            }
                        }

                        when (activeTab) {
                            NexusTab.HOME -> SectionCatalogScreen(
                                "NEXUS IPTV",
                                "O teu portal de entretenimento para Android TV & Fire OS 8",
                                "EM DIRETO AGORA",
                                liveItems,
                                onSelect = { if (it.streamUrl.isNotBlank()) playing = it }
                            )
                            NexusTab.LIVE -> SectionCatalogScreen(
                                "LIVE TV",
                                "Canais em direto (.m3u8 / .ts)",
                                "CANAIS DISPONÍVEIS",
                                liveItems,
                                onSelect = { if (it.streamUrl.isNotBlank()) playing = it }
                            )
                            NexusTab.MOVIES -> SectionCatalogScreen(
                                "FILMES",
                                "Catálogo enriquecido com TMDB & IMDb",
                                "FILMES EM DESTAQUE",
                                movieItems,
                                onSelect = { if (it.streamUrl.isNotBlank()) playing = it }
                            )
                            NexusTab.SERIES -> SectionCatalogScreen(
                                "SÉRIES",
                                "Temporadas e episódios reais via Xtream Codes",
                                "SÉRIES RECOMENDADAS",
                                seriesItems,
                                onSelect = { if (it.seriesId != null) selectedSeries = it }
                            )
                            NexusTab.CATCHUP -> CatchupScreen(
                                archiveChannels = catchupChannels,
                                creds = creds,
                                onPlayProgram = { playing = it }
                            )
                            NexusTab.SETTINGS -> SettingsScreen(
                                current = creds,
                                onSave = { newCreds ->
                                    lifecycleScope.launch { prefs.saveCredentials(newCreds) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
