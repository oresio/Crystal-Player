package com.nexusiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.*
import com.nexusiptv.data.*
import com.nexusiptv.theme.VortexColors
import com.nexusiptv.ui.player.VortexPlayerScreen
import com.nexusiptv.ui.screens.SectionCatalogScreen
import com.nexusiptv.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

enum class NexusTab(val label: String) {
    HOME("Início"), LIVE("Canais"), MOVIES("Filmes"), SERIES("Séries"), RECORDINGS("Gravações"), SETTINGS("Definições")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = UserPrefs(this)
        setContent {
            val creds by prefs.credentials.collectAsState(initial = XtreamCredentials())
            var activeTab by remember { mutableStateOf(NexusTab.HOME) }
            var playing by remember { mutableStateOf<MediaCardItem?>(null) }
            var liveItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }
            var movieItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }
            var seriesItems by remember { mutableStateOf<List<MediaCardItem>>(emptyList()) }

            LaunchedEffect(creds) {
                if (creds.isConfigured) {
                    runCatching {
                        val api = NetworkClient.xtream(creds.normalizedUrl())
                        val lives = api.getLiveStreams(creds.username, creds.password).take(30)
                        liveItems = lives.map {
                            MediaCardItem(
                                id = "live_${it.stream_id}", title = it.name, backdropUrl = it.stream_icon ?: "",
                                streamUrl = "${creds.normalizedUrl()}live/${creds.username}/${creds.password}/${it.stream_id}.m3u8",
                                badge = "AO VIVO", isLive = true
                            )
                        }
                        val vods = api.getVodStreams(creds.username, creds.password).take(30)
                        movieItems = vods.map {
                            val ext = it.container_extension ?: "mp4"
                            MediaCardItem(
                                id = "vod_${it.stream_id}", title = it.name, backdropUrl = it.stream_icon ?: "",
                                streamUrl = "${creds.normalizedUrl()}movie/${creds.username}/${creds.password}/${it.stream_id}.$ext",
                                badge = "HD"
                            )
                        }
                        val sers = api.getSeries(creds.username, creds.password).take(30)
                        seriesItems = sers.map {
                            MediaCardItem(id = "ser_${it.series_id}", title = it.name, backdropUrl = it.cover ?: "", streamUrl = "", badge = "SÉRIE")
                        }
                    }
                }
            }
            if (playing != null) {
                VortexPlayerScreen(title = playing!!.title, streamUrl = playing!!.streamUrl, isLive = playing!!.isLive, onBack = { playing = null })
            } else {
                Column(Modifier.fillMaxSize().background(VortexColors.ObsidianBase)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text("NEXUS IPTV", color = VortexColors.FocusCyan, style = MaterialTheme.typography.titleLarge)
                        NexusTab.entries.forEach { tab -> Button(onClick = { activeTab = tab }) { Text(tab.label) } }
                    }
                    when (activeTab) {
                        NexusTab.HOME -> SectionCatalogScreen("NEXUS IPTV", "O teu portal de entretenimento para Android TV & Fire OS 8", "EM DIRETO AGORA", liveItems, onSelect = { if (it.streamUrl.isNotBlank()) playing = it })
                        NexusTab.LIVE -> SectionCatalogScreen("LIVE TV", "Canais em direto com zapping rápido", "CANAIS DISPONÍVEIS", liveItems, onSelect = { if (it.streamUrl.isNotBlank()) playing = it })
                        NexusTab.MOVIES -> SectionCatalogScreen("FILMES", "Catálogo em formato paisagem com clearlogo", "FILMES EM DESTAQUE", movieItems, onSelect = { if (it.streamUrl.isNotBlank()) playing = it })
                        NexusTab.SERIES -> SectionCatalogScreen("SÉRIES", "Temporadas e episódios sincronizados", "SÉRIES RECOMENDADAS", seriesItems, onSelect = { /* abrir episódios */ })
                        NexusTab.RECORDINGS -> SectionCatalogScreen("GRAVAÇÕES AUTOMÁTICAS", "Os teus canais gravados automaticamente", "GRAVADOS HOJE", liveItems.take(8).map { it.copy(badge = "GRAVADO", isLive = false) }, onSelect = { if (it.streamUrl.isNotBlank()) playing = it })
                        NexusTab.SETTINGS -> SettingsScreen(current = creds, onSave = { newCreds -> lifecycleScope.launch { prefs.saveCredentials(newCreds) } })
                    }
                }
            }
        }
    }
}
