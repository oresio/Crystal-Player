package com.nexusiptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.nexusiptv.data.*
import com.nexusiptv.theme.VortexColors

@Composable
fun SeriesDetailScreen(
    seriesTitle: String,
    seriesId: Int,
    creds: XtreamCredentials,
    onPlayEpisode: (MediaCardItem) -> Unit,
    onBack: () -> Unit
) {
    var info by remember(seriesId) { mutableStateOf<SeriesInfoResponse?>(null) }
    var selectedSeason by remember(seriesId) { mutableStateOf<String?>(null) }
    var errorMsg by remember(seriesId) { mutableStateOf<String?>(null) }

    LaunchedEffect(seriesId) {
        runCatching {
            val api = NetworkClient.xtream(creds.normalizedUrl())
            api.getSeriesInfo(creds.username, creds.password, seriesId)
        }.onSuccess { res ->
            info = res
            selectedSeason = res.episodes?.keys?.sortedBy { it.toIntOrNull() ?: 999 }?.firstOrNull()
        }.onFailure {
            errorMsg = "Não foi possível carregar os episódios."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VortexColors.ObsidianBase)
            .padding(horizontal = 40.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onBack) { Text("← Voltar") }
            Text(seriesTitle, color = VortexColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = VortexColors.LiveAlert)
        } else if (info == null) {
            Text("A carregar temporadas e episódios...", color = VortexColors.TextMuted)
        } else {
            val seasonKeys = info?.episodes?.keys?.sortedBy { it.toIntOrNull() ?: 999 }.orEmpty()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(seasonKeys) { seasonKey ->
                    Button(onClick = { selectedSeason = seasonKey }) {
                        Text(if (selectedSeason == seasonKey) "• Temporada $seasonKey" else "Temporada $seasonKey")
                    }
                }
            }

            val episodes = info?.episodes?.get(selectedSeason).orEmpty()
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(episodes) { ep ->
                    val ext = ep.container_extension ?: "mp4"
                    val url = "${creds.normalizedUrl()}series/${creds.username}/${creds.password}/${ep.id}.$ext"
                    Surface(
                        onClick = {
                            onPlayEpisode(
                                MediaCardItem(
                                    id = "ep_${ep.id}",
                                    title = "$seriesTitle • T${selectedSeason}E${ep.episode_num} ${ep.title.orEmpty()}",
                                    backdropUrl = ep.info?.movie_image ?: info?.info?.cover.orEmpty(),
                                    streamUrl = url,
                                    badge = "EP ${ep.episode_num}"
                                )
                            )
                        },
                        colors = ClickableSurfaceDefaults.colors(containerColor = VortexColors.CardSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Ep. ${ep.episode_num} — ${ep.title ?: "Episódio"}",
                                color = VortexColors.TextPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            ep.info?.plot?.takeIf { it.isNotBlank() }?.let {
                                Text(it, color = VortexColors.TextMuted, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}
