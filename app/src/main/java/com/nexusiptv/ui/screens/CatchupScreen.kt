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
fun CatchupScreen(
    archiveChannels: List<MediaCardItem>,
    creds: XtreamCredentials,
    onPlayProgram: (MediaCardItem) -> Unit
) {
    var selectedChannel by remember(archiveChannels) { mutableStateOf(archiveChannels.firstOrNull()) }
    var programs by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(selectedChannel) {
        val streamId = selectedChannel?.streamId ?: return@LaunchedEffect
        loading = true
        runCatching {
            val api = NetworkClient.xtream(creds.normalizedUrl())
            api.getShortEpg(creds.username, creds.password, streamId)
        }.onSuccess { res ->
            programs = res.epg_listings
        }.onFailure {
            programs = emptyList()
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VortexColors.ObsidianBase)
            .padding(horizontal = 40.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("CATCH-UP / ARCHIVE", color = VortexColors.FocusCyan, style = MaterialTheme.typography.headlineMedium)
        Text("Canais com arquivo disponível na tua lista IPTV", color = VortexColors.TextMuted)

        if (archiveChannels.isEmpty()) {
            Text("Nenhum canal com tv_archive=1 encontrado.", color = VortexColors.TextMuted)
            return
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(archiveChannels) { ch ->
                Button(onClick = { selectedChannel = ch }) {
                    Text(if (selectedChannel?.id == ch.id) "• ${ch.title}" else ch.title)
                }
            }
        }

        if (loading) {
            Text("A carregar EPG...", color = VortexColors.TextMuted)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(programs) { prog ->
                    val title = decodeEpgText(prog.title)
                    val desc = decodeEpgText(prog.description)
                    val startParam = formatTimeshiftStart(prog.start_timestamp, prog.start)
                    val durationMin = calculateDurationMinutes(prog.start_timestamp, prog.stop_timestamp)
                    val chId = selectedChannel?.streamId ?: 0
                    val url = buildCatchupUrl(creds, chId, startParam, durationMin)

                    Surface(
                        onClick = {
                            onPlayProgram(
                                MediaCardItem(
                                    id = "catch_${chId}_${prog.id ?: startParam}",
                                    title = "${selectedChannel?.title} • $title",
                                    backdropUrl = selectedChannel?.backdropUrl.orEmpty(),
                                    streamUrl = url,
                                    badge = "ARCHIVE"
                                )
                            )
                        },
                        colors = ClickableSurfaceDefaults.colors(containerColor = VortexColors.CardSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "$title (${prog.start.orEmpty()})",
                                color = VortexColors.TextPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (desc.isNotBlank()) {
                                Text(desc, color = VortexColors.TextMuted, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}
