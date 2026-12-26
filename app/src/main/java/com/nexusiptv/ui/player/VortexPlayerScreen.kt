package com.nexusiptv.ui.player

import android.net.Uri
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.nexusiptv.data.MediaCardItem
import com.nexusiptv.theme.VortexColors
import kotlinx.coroutines.delay

@Composable
private fun Modifier.tvFocusBorder(focused: Boolean, radiusDp: Int = 8): Modifier =
    if (focused) {
        this.border(BorderStroke(2.dp, VortexColors.FocusCyan), RoundedCornerShape(radiusDp.dp))
    } else {
        this
    }

@OptIn(UnstableApi::class)
@Composable
fun VortexPlayerScreen(
    title: String,
    streamUrl: String,
    isLive: Boolean,
    zapChannels: List<MediaCardItem> = emptyList(),
    nextEpisode: MediaCardItem? = null,
    onSelectChannel: (MediaCardItem) -> Unit = {},
    onPlayNext: (MediaCardItem) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showOverlay by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    var exitFocused by remember { mutableStateOf(false) }
    var nextFocused by remember { mutableStateOf(false) }
    var focusedZapId by remember { mutableStateOf<String?>(null) }

    val player = remember(streamUrl) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)

        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
        val mimeType = when {
            streamUrl.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            streamUrl.contains(".ts", ignoreCase = true) -> MimeTypes.VIDEO_MP2T
            streamUrl.contains("timeshift.php", ignoreCase = true) -> MimeTypes.VIDEO_MP2T
            else -> null
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .apply { if (mimeType != null) setMimeType(mimeType) }
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(mediaItem)
                prepare()
                playWhenReady = true
            }
    }

    LaunchedEffect(showOverlay, interactionTick) {
        if (showOverlay) {
            delay(5000)
            showOverlay = false
        }
    }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            isPlaying = player.isPlaying
            delay(1000)
        }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN) {
                    interactionTick++
                    if (!showOverlay) {
                        if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                            onBack()
                            return@onPreviewKeyEvent true
                        }
                        showOverlay = true
                        return@onPreviewKeyEvent true
                    }
                    if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                        showOverlay = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = false
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (showOverlay) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(VortexColors.ObsidianBase.copy(alpha = 0.88f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 36.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("NEXUS IPTV", color = VortexColors.FocusCyan, fontWeight = FontWeight.Bold)
                    Text(title, color = VortexColors.TextPrimary)
                    if (isLive) {
                        Box(
                            modifier = Modifier
                                .background(VortexColors.LiveAlert, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "AO VIVO",
                                color = VortexColors.ObsidianBase,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .onFocusChanged { exitFocused = it.isFocused }
                        .tvFocusBorder(exitFocused, 8)
                ) {
                    Text("Sair")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, VortexColors.ObsidianBase.copy(alpha = 0.95f))
                        )
                    )
                    .padding(horizontal = 36.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isLive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VortexColors.CardSurface.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(title, color = VortexColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                            Text("Buffer / Timeshift ativo • Ciano para foco", color = VortexColors.TextMuted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                                Text(if (isPlaying) "Pausa" else "Play")
                            }
                            Button(onClick = { player.seekBack() }) { Text("-10s") }
                            Button(onClick = { player.seekForward() }) { Text("+10s") }
                        }
                    }

                    if (zapChannels.isNotEmpty()) {
                        Text(
                            "CANAIS EM DIRETO • ZAPPING RÁPIDO",
                            color = VortexColors.FocusCyan,
                            style = MaterialTheme.typography.labelLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(zapChannels.take(12)) { ch ->
                                val isFocused = focusedZapId == ch.id
                                Surface(
                                    onClick = { onSelectChannel(ch) },
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(76.dp)
                                        .onFocusChanged { if (it.isFocused) focusedZapId = ch.id }
                                        .tvFocusBorder(isFocused, 8),
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(containerColor = VortexColors.CardSurface)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                                        if (ch.backdropUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = ch.backdropUrl,
                                                contentDescription = ch.title,
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Text(ch.title, color = VortexColors.TextPrimary, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VortexColors.CardSurface.copy(alpha = 0.94f), RoundedCornerShape(14.dp))
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val progress = if (durationMs > 0L) {
                                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(VortexColors.ObsidianBase, RoundedCornerShape(2.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(VortexColors.FocusCyan, RoundedCornerShape(2.dp))
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0L)) }) {
                                    Text("-10s")
                                }
                                Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                                    Text(if (isPlaying) "Pausa" else "Reproduzir")
                                }
                                Button(onClick = { player.seekTo(player.currentPosition + 10_000) }) {
                                    Text("+10s")
                                }
                                Button(onClick = onBack) { Text("Voltar") }
                            }
                        }

                        if (nextEpisode != null) {
                            Surface(
                                onClick = { onPlayNext(nextEpisode) },
                                modifier = Modifier
                                    .width(240.dp)
                                    .aspectRatio(16f / 9f)
                                    .onFocusChanged { nextFocused = it.isFocused }
                                    .tvFocusBorder(nextFocused, 10),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(containerColor = VortexColors.ObsidianBase)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (nextEpisode.backdropUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = nextEpisode.backdropUrl,
                                            contentDescription = nextEpisode.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        VortexColors.ObsidianBase.copy(alpha = 0.9f)
                                                    )
                                                )
                                            )
                                    )
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            "PRÓXIMO EPISÓDIO",
                                            color = VortexColors.FocusCyan,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Text(nextEpisode.title, color = VortexColors.TextPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}