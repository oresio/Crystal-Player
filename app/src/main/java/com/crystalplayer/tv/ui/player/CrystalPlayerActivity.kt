package com.crystalplayer.tv.ui.player

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.TimeBar
import com.crystalplayer.tv.player.PlayerSideMenuController
import com.crystalplayer.tv.player.TrackChoice
import com.crystalplayer.tv.player.ResizeModePref
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamLiveEpgSource
import com.crystalplayer.tv.data.xtream.XtreamLiveResult
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.player.WatchProgressTracker
import com.crystalplayer.tv.player.PlaybackPrefsStore
import com.crystalplayer.tv.player.buildCrystalPlayer
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LiveChannelItem(
    val id: String,
    val number: String,
    val name: String,
    val logoUrl: String?,
    val streamUrl: String,
    val epgTitle: String,
    val epgRange: String,
    val epgProgress: Int
)

private data class TrackOption(val label: String, val isSelected: Boolean, val onSelect: () -> Unit)

@UnstableApi
class CrystalPlayerActivity : AppCompatActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var viewLeftAccentBar: View
    private lateinit var hudOverlay: FrameLayout
    private lateinit var channelDrawer: LinearLayout
    private lateinit var tracksDrawer: LinearLayout
    private lateinit var rvChannels: RecyclerView
    private lateinit var rvTracks: RecyclerView
    private lateinit var ivClearLogo: ImageView
    private lateinit var ivArtworkOrChannelLogo: ImageView
    private lateinit var tvBadgeLive: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvMetaOrEpg: TextView
    private lateinit var tvClock: TextView
    private lateinit var tvPosition: TextView
    private lateinit var tvEndsAt: TextView
    private lateinit var tvDuration: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var vodControlsRow: LinearLayout
    private var vodOverlay: View? = null
    private var vodTimeBar: DefaultTimeBar? = null
    private var vodElapsed: TextView? = null
    private var vodPlayPause: ImageButton? = null
    private var vodMenu: PlayerSideMenuController? = null
    private var vodFocusOrigin: View? = null
    private val vodTrackGroups = mutableMapOf<String, Pair<Tracks.Group, Int>>()

    private val handler = Handler(Looper.getMainLooper())
    private var isLiveTv = false
    private var channels: List<LiveChannelItem> = emptyList()
    private var contentId: String = ""
    private var resumePositionMs: Long = 0L
    private lateinit var playbackPrefsStore: PlaybackPrefsStore
    private var mediaKey: String = ""
    private var progressTracker: WatchProgressTracker? = null
    private var channelAdapter: ChannelAdapter? = null
    private val liveEpgSource = XtreamLiveEpgSource()

    private val hideHudRunnable = Runnable {
        if (!isLiveTv && vodOverlay != null) vodOverlay?.visibility = View.GONE else if (!isChannelDrawerOpen() && !isTracksDrawerOpen()) hudOverlay.visibility = View.GONE
    }
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isFinishing && ::player.isInitialized) {
                updateClockAndProgress()
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crystal_player)
        isLiveTv = intent.getBooleanExtra(EXTRA_IS_LIVE, false)
        contentId = intent.getStringExtra(EXTRA_CONTENT_ID).orEmpty()
        resumePositionMs = intent.getLongExtra(EXTRA_RESUME_POSITION_MS, 0L).coerceAtLeast(0L)
        playbackPrefsStore = PlaybackPrefsStore(applicationContext)
        mediaKey = stableMediaKey(contentId)
        val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
        bindViews()
        setupPlayer(streamUrl)
        setupHud(intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getStringExtra(EXTRA_META_OR_EPG).orEmpty())
        setupDrawers()
        if (!isLiveTv) setupVodOverlay()
        if (isLiveTv) {
            loadChannelsIntoDrawer()
            channels.firstOrNull()?.let { first ->
                tvTitle.text = first.name
                tvMetaOrEpg.text = "${first.epgTitle} · ${first.epgRange}"
                loadCrystalImage(ivArtworkOrChannelLogo, first.logoUrl)
            }
        }
        showHud()
    }

    private fun bindViews() {
        playerView = findViewById(R.id.playerView)
        viewLeftAccentBar = findViewById(R.id.viewLeftAccentBar)
        hudOverlay = findViewById(R.id.hudOverlay)
        channelDrawer = findViewById(R.id.channelDrawer)
        tracksDrawer = findViewById(R.id.tracksDrawer)
        rvChannels = findViewById(R.id.rvChannels)
        rvTracks = findViewById(R.id.rvTracks)
        ivClearLogo = findViewById(R.id.ivClearLogo)
        ivArtworkOrChannelLogo = findViewById(R.id.ivArtworkOrChannelLogo)
        tvBadgeLive = findViewById(R.id.tvBadgeLive)
        tvTitle = findViewById(R.id.tvTitle)
        tvMetaOrEpg = findViewById(R.id.tvMetaOrEpg)
        tvClock = findViewById(R.id.tvClock)
        tvPosition = findViewById(R.id.tvPosition)
        tvEndsAt = findViewById(R.id.tvEndsAt)
        tvDuration = findViewById(R.id.tvDuration)
        seekBar = findViewById(R.id.seekBar)
        vodControlsRow = findViewById(R.id.vodControlsRow)
    }

    private fun setupPlayer(streamUrl: String) {
        val prefs = playbackPrefsStore.read()
        player = buildCrystalPlayer(this, prefs, isLiveTv)
        playerView.useController = false
        playerView.resizeMode = prefs.resizeMode.media3Mode
        playerView.player = player
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { updateVodTechnicalBadges() }
            override fun onIsPlayingChanged(isPlaying: Boolean) { updateVodPlayIcon() }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED && !isLiveTv) {
                    playbackPrefsStore.clearResumePosition(mediaKey)
                }
            }
        })
        if (streamUrl.isNotBlank()) {
            val savedPosition = if (!isLiveTv && prefs.resumeEnabled) {
                playbackPrefsStore.getResumePositionMs(mediaKey).takeIf { it > 0L } ?: resumePositionMs
            } else 0L
            val mediaItem = MediaItem.fromUri(Uri.parse(streamUrl))
            if (!isLiveTv && prefs.resumeEnabled && savedPosition > 0L) {
                player.setMediaItem(mediaItem, savedPosition)
            } else {
                player.setMediaItem(mediaItem)
            }
            player.prepare()
            player.playWhenReady = true
        }
        if (!isLiveTv && contentId.isNotBlank()) {
            val item = HomePosterItem(
                id = contentId,
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                posterUrl = intent.getStringExtra(EXTRA_ARTWORK_URL).orEmpty(),
                streamUrl = streamUrl
            )
            progressTracker = WatchProgressTracker(
                store = WatchProgressStore(applicationContext),
                item = item,
                playerProvider = { if (::player.isInitialized) player else null },
                intervalMs = 15_000L
            )
        }
    }

    private fun persistWatchProgress() {
        if (isLiveTv || contentId.isBlank()) return
        val duration = player.duration
        val position = player.currentPosition
        if (duration > 0L && position >= 0L) {
            playbackPrefsStore.saveResumePositionMs(mediaKey, position, duration)
        }
        progressTracker?.saveNow()
    }

    private fun stableMediaKey(rawId: String): String {
        if (rawId.isBlank()) return ""
        val episodeMarker = "_episode_"
        if (rawId.startsWith("series_") && rawId.contains(episodeMarker)) {
            val series = rawId.removePrefix("series_").substringBefore(episodeMarker)
            val episode = rawId.substringAfter(episodeMarker)
            return "ep_${series}_${episode}"
        }
        val vodId = rawId.removePrefix("xtream_movie_").removePrefix("vod_")
        return "vod_$vodId"
    }

    private fun applyPlaybackPreferences() {
        if (!::playerView.isInitialized) return
        playerView.resizeMode = playbackPrefsStore.read().resizeMode.media3Mode
    }

    private fun setupHud(title: String, metaOrEpg: String) {
        tvTitle.text = title
        tvMetaOrEpg.text = metaOrEpg
        loadCrystalImage(ivClearLogo, intent.getStringExtra(EXTRA_CLEAR_LOGO_URL), hideWhenEmpty = true)
        loadCrystalImage(ivArtworkOrChannelLogo, intent.getStringExtra(EXTRA_ARTWORK_URL))
        if (isLiveTv) {
            viewLeftAccentBar.visibility = View.GONE
            tvBadgeLive.visibility = View.VISIBLE
            vodControlsRow.visibility = View.GONE
            seekBar.isEnabled = false
            ivArtworkOrChannelLogo.layoutParams = (ivArtworkOrChannelLogo.layoutParams as LinearLayout.LayoutParams).apply {
                width = dp(132); height = dp(84)
            }
        } else {
            viewLeftAccentBar.visibility = View.GONE
            tvBadgeLive.visibility = View.GONE
            vodControlsRow.visibility = View.VISIBLE
            seekBar.isEnabled = true
            ivArtworkOrChannelLogo.layoutParams = (ivArtworkOrChannelLogo.layoutParams as LinearLayout.LayoutParams).apply {
                width = dp(96); height = dp(136)
            }
        }

        findViewById<ImageButton>(R.id.btnPlayPause).setOnClickListener {
            if (player.isPlaying) player.pause() else player.play()
            resetHudTimer()
        }
        findViewById<ImageButton>(R.id.btnRewind).setOnClickListener {
            player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)); resetHudTimer()
        }
        findViewById<ImageButton>(R.id.btnForward).setOnClickListener {
            val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            player.seekTo((player.currentPosition + 10_000L).coerceAtMost(max)); resetHudTimer()
        }
        findViewById<Button>(R.id.btnSubtitles).setOnClickListener { openTracksDrawer(C.TRACK_TYPE_TEXT, "Legendas") }
        findViewById<Button>(R.id.btnAudio).setOnClickListener { openTracksDrawer(C.TRACK_TYPE_AUDIO, "Áudio") }
        findViewById<Button>(R.id.btnQuality).setOnClickListener { openTracksDrawer(C.TRACK_TYPE_VIDEO, "Qualidade") }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && player.duration > 0) player.seekTo(player.duration * progress / 1000L)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) { handler.removeCallbacks(hideHudRunnable) }
            override fun onStopTrackingTouch(sb: SeekBar?) { resetHudTimer() }
        })
    }


    private fun setupVodOverlay() {
        val root = findViewById<FrameLayout>(R.id.playerRoot)
        val overlay = LayoutInflater.from(this).inflate(R.layout.view_crystal_vod_overlay, root, false)
        root.addView(overlay)
        vodOverlay = overlay
        hudOverlay.visibility = View.GONE
        viewLeftAccentBar.visibility = View.GONE
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        overlay.findViewById<TextView>(R.id.tvHeaderTitle).text = title
        overlay.findViewById<TextView>(R.id.tvTitle).text = title
        overlay.findViewById<TextView>(R.id.tvSubtitle).text = intent.getStringExtra(EXTRA_META_OR_EPG).orEmpty()
        vodElapsed = overlay.findViewById(R.id.tvElapsed)
        vodPlayPause = overlay.findViewById(R.id.btnPlayPause)
        loadCrystalImage(overlay.findViewById(R.id.ivArtwork), intent.getStringExtra(EXTRA_ARTWORK_URL))
        loadCrystalImage(overlay.findViewById(R.id.ivHeaderLogo), intent.getStringExtra(EXTRA_CLEAR_LOGO_URL), true)
        overlay.findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        overlay.findViewById<View>(R.id.btnRew10).setOnClickListener { seekVod(-10000L) }
        overlay.findViewById<View>(R.id.btnFwd10).setOnClickListener { seekVod(10000L) }
        overlay.findViewById<ImageButton>(R.id.btnPrev).setOnClickListener {
            if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0L)
        }
        overlay.findViewById<ImageButton>(R.id.btnNext).setOnClickListener {
            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
        }
        vodPlayPause?.setOnClickListener { if (player.isPlaying) player.pause() else player.play(); updateVodPlayIcon() }
        val timeBar = overlay.findViewById<DefaultTimeBar>(R.id.vodTimeBar)
        vodTimeBar = timeBar
        timeBar.addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(timeBar: TimeBar, position: Long) { handler.removeCallbacks(hideHudRunnable) }
            override fun onScrubMove(timeBar: TimeBar, position: Long) {}
            override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                if (!canceled) player.seekTo(position)
                resetHudTimer()
            }
        })
        val drawer = overlay.findViewById<View>(R.id.drawerPlayerMenu)
        val rv = overlay.findViewById<RecyclerView>(R.id.rvDrawerItems)
        rv.layoutManager = LinearLayoutManager(this)
        vodMenu = PlayerSideMenuController(
            drawer, overlay.findViewById(R.id.tvDrawerTitle), overlay.findViewById(R.id.tvDrawerSubtitle),
            rv, overlay.findViewById(R.id.layoutDrawerConfirmBar), overlay.findViewById(R.id.btnDrawerConfirm),
            overlay.findViewById(R.id.btnDrawerCancel), overlay.findViewById(R.id.tvDrawerHint),
            ::applyVodTrackSelections,
            {
                vodFocusOrigin?.takeIf { it.isShown }?.requestFocus()
                vodFocusOrigin = null
                resetHudTimer()
            }
        )
        overlay.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                openVodSettings(overlay.findViewById(R.id.btnPlayPause)); true
            } else false
        }
        updateVodPlayIcon()
        updateVodTechnicalBadges()
    }

    private fun seekVod(delta: Long) {
        val max = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + delta).coerceIn(0L, max))
        resetHudTimer()
    }

    private fun updateVodPlayIcon() {
        vodPlayPause?.setImageResource(if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
    }

    private fun updateVodTechnicalBadges() {
        val groups = player.currentTracks.groups
        val vg = groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
        val ag = groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
        val vf = vg?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
        val af = ag?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
        val labels = mutableListOf<String>()
        if (vf != null && vf.height > 0) labels.add(vf.height.toString() + "p")
        af?.language?.let { labels.add(it.uppercase(Locale.getDefault())) }
        vodOverlay?.findViewById<TextView>(R.id.tvTechBadges)?.text = labels.distinct().joinToString(" · ")
    }

    private fun openVodTracks(anchor: View) {
        vodFocusOrigin = anchor
        vodTrackGroups.clear()
        var audioCurrent: String? = null
        var textCurrent: String? = null
        val choices = mutableListOf<TrackChoice>()
        choices.add(TrackChoice("text_off", "Desativar legendas", true, true))
        player.currentTracks.groups.forEachIndexed { gi, group ->
            if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (ti in 0 until group.length) {
                val id = "track_" + gi + "_" + ti
                vodTrackGroups[id] = group to ti
                val format = group.getTrackFormat(ti)
                val label = listOfNotNull(format.language?.uppercase(Locale.getDefault()), format.label, format.codecs)
                    .distinct().joinToString(" · ").ifBlank { "Faixa " + (ti + 1) }
                val subtitle = group.type == C.TRACK_TYPE_TEXT
                choices.add(TrackChoice(id, label, subtitle))
                if (group.isTrackSelected(ti)) {
                    if (subtitle) textCurrent = id else audioCurrent = id
                }
            }
        }
        vodMenu?.openAudioSubtitles(intent.getStringExtra(EXTRA_TITLE).orEmpty(), audioCurrent, textCurrent)
        setVodChoices(choices) { choice -> vodMenu?.setPendingTrack(choice) }
        handler.removeCallbacks(hideHudRunnable)
    }

    private fun applyVodTrackSelections(audioId: String?, subtitleId: String?) {
        val builder = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitleId == null)
        vodTrackGroups[audioId]?.let { builder.setOverrideForType(TrackSelectionOverride(it.first.mediaTrackGroup, it.second)) }
        vodTrackGroups[subtitleId]?.let { builder.setOverrideForType(TrackSelectionOverride(it.first.mediaTrackGroup, it.second)) }
        player.trackSelectionParameters = builder.build()
    }

    private fun openVodSettings(anchor: View) {
        vodFocusOrigin = anchor
        vodMenu?.openPlaybackSettings(intent.getStringExtra(EXTRA_TITLE).orEmpty())
        val actions = listOf<Pair<String, () -> Unit>>(
            "Velocidade · 0,75x" to { player.setPlaybackSpeed(0.75f) },
            "Velocidade · 1,0x" to { player.setPlaybackSpeed(1f) },
            "Velocidade · 1,25x" to { player.setPlaybackSpeed(1.25f) },
            "Velocidade · 1,5x" to { player.setPlaybackSpeed(1.5f) },
            "Imagem · Fit" to { setVodResize(ResizeModePref.FIT) },
            "Imagem · Fill" to { setVodResize(ResizeModePref.FILL) },
            "Imagem · Zoom" to { setVodResize(ResizeModePref.ZOOM) },
            "Estatísticas do decoder" to { showVodStats() }
        )
        setVodChoices(actions.mapIndexed { i, action -> TrackChoice("setting_" + i, action.first, false) }) { choice ->
            val index = choice.id.substringAfterLast('_').toIntOrNull() ?: return@setVodChoices
            actions.getOrNull(index)?.second?.invoke()
            vodMenu?.close()
        }
        handler.removeCallbacks(hideHudRunnable)
    }

    private fun setVodResize(mode: ResizeModePref) {
        playerView.resizeMode = mode.media3Mode
        getSharedPreferences("crystal_settings", MODE_PRIVATE).edit().putString("resize", mode.name).apply()
    }

    private fun showVodStats() {
        val video = player.videoFormat
        val audio = player.audioFormat
        val message = "Estado: " + player.playbackState + "\nVídeo: " +
            (video?.let { it.width.toString() + "×" + it.height + " · " + (it.codecs ?: "codec n/d") } ?: "indisponível") +
            "\nÁudio: " + (audio?.let { it.codecs ?: it.sampleMimeType ?: "codec n/d" } ?: "indisponível")
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Estatísticas de reprodução")
            .setMessage(message).setPositiveButton("Fechar", null).show()
    }

    private fun setVodChoices(items: List<TrackChoice>, onClick: (TrackChoice) -> Unit) {
        val rv = vodOverlay?.findViewById<RecyclerView>(R.id.rvDrawerItems) ?: return
        rv.adapter = VodTrackChoiceAdapter(items, onClick)
        rv.requestFocus()
    }

    private fun setupDrawers() {
        rvChannels.layoutManager = LinearLayoutManager(this)
        rvTracks.layoutManager = LinearLayoutManager(this)
    }

    fun setChannels(items: List<LiveChannelItem>) {
        channels = items
        channelAdapter = ChannelAdapter(items.toMutableList()) { channel ->
            isLiveTv = true
            progressTracker?.stopAndSave()
            progressTracker = null
            tvBadgeLive.visibility = View.VISIBLE
            vodControlsRow.visibility = View.GONE
            seekBar.isEnabled = false
            tvTitle.text = channel.name
            tvMetaOrEpg.text = "${channel.epgTitle} · ${channel.epgRange}"
            loadCrystalImage(ivArtworkOrChannelLogo, channel.logoUrl)
            player.setMediaItem(MediaItem.fromUri(Uri.parse(channel.streamUrl)))
            player.prepare()
            player.playWhenReady = true
            closeDrawers()
            showHud()
        }
        rvChannels.adapter = channelAdapter
    }

    private fun loadChannelsIntoDrawer() {
        val rawChannels = LiveChannelsSession.channels.value
        if (rawChannels.isEmpty()) return
        val items = rawChannels.map { channel ->
            val epg = LiveChannelsSession.epgFor(channel.id)
            LiveChannelItem(
                id = channel.id,
                number = channel.number,
                name = channel.name,
                logoUrl = channel.logoUrl,
                streamUrl = channel.streamUrl,
                epgTitle = epg?.title ?: "A carregar EPG...",
                epgRange = epg?.range ?: "--:-- - --:--",
                epgProgress = epg?.progress ?: 0
            )
        }
        setChannels(items)
    }

    private fun loadEpgForDrawer(startIndex: Int = 0, count: Int = 12) {
        val credentials = XtreamCredentialsStore(applicationContext).load() ?: return
        val raw = LiveChannelsSession.channels.value
        if (raw.isEmpty()) return
        val slice = raw.drop(startIndex.coerceAtLeast(0)).take(count)
        lifecycleScope.launch {
            for (channel in slice) {
                val result = withContext(Dispatchers.IO) {
                    liveEpgSource.fetchShortEpg(credentials, channel.id)
                }
                if (result is XtreamLiveResult.Success) {
                    LiveChannelsSession.updateEpg(channel.id, result.data)
                    if (isChannelDrawerOpen()) loadChannelsIntoDrawer()
                }
            }
        }
    }

    private fun openTracksDrawer(trackType: Int, title: String) {
        findViewById<TextView>(R.id.tvTracksTitle).text = title
        rvTracks.adapter = TrackAdapter(buildTrackOptions(trackType)) { option ->
            option.onSelect(); closeDrawers(); showHud()
        }
        channelDrawer.visibility = View.GONE
        tracksDrawer.visibility = View.VISIBLE
        rvTracks.requestFocus()
        handler.removeCallbacks(hideHudRunnable)
    }

    private fun buildTrackOptions(trackType: Int): List<TrackOption> {
        val result = mutableListOf<TrackOption>()
        if (trackType == C.TRACK_TYPE_TEXT) {
            result += TrackOption("Desativar", false) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            }
        }
        val tracks: Tracks = player.currentTracks
        for (group in tracks.groups) {
            if (group.type != trackType) continue
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = when (trackType) {
                    C.TRACK_TYPE_VIDEO -> if (format.height > 0) "${format.height}p" else (format.label ?: "Qualidade")
                    else -> format.language ?: format.label ?: "Faixa ${i + 1}"
                }
                result += TrackOption(label, group.isTrackSelected(i)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(trackType, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)).build()
                }
            }
        }
        if (result.isEmpty()) result += TrackOption("Nenhuma faixa disponível", false) {}
        return result
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && !isLiveTv && vodOverlay != null) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    if (vodMenu?.isOpen() == true) vodMenu?.close()
                    else openVodSettings(vodOverlay!!.findViewById(R.id.btnPlayPause))
                    return true
                }
                KeyEvent.KEYCODE_CAPTIONS -> {
                    if (vodMenu?.isOpen() == true) vodMenu?.close()
                    else openVodTracks(vodOverlay!!.findViewById(R.id.btnPlayPause))
                    return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (isLiveTv && !isTracksDrawerOpen() && !isChannelDrawerOpen()) {
                    channelDrawer.visibility = View.VISIBLE
                    loadChannelsIntoDrawer()
                    rvChannels.requestFocus()
                    val firstVisible = (rvChannels.layoutManager as? LinearLayoutManager)
                        ?.findFirstVisibleItemPosition()?.takeIf { it >= 0 } ?: 0
                    loadEpgForDrawer(firstVisible, 12)
                    handler.removeCallbacks(hideHudRunnable)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (!isChannelDrawerOpen() && !isTracksDrawerOpen() && hudOverlay.visibility != View.VISIBLE) {
                    showHud(); return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (vodMenu?.isOpen() == true) { vodMenu?.close(); return true }
                    if (isChannelDrawerOpen() || isTracksDrawerOpen()) { closeDrawers(); showHud(); return true }
                    if (!isLiveTv && vodOverlay?.visibility == View.VISIBLE) { vodOverlay?.visibility = View.GONE; return true }
                    if (hudOverlay.visibility == View.VISIBLE) { hudOverlay.visibility = View.GONE; return true }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isChannelDrawerOpen() = channelDrawer.visibility == View.VISIBLE
    private fun isTracksDrawerOpen() = tracksDrawer.visibility == View.VISIBLE
    private fun closeDrawers() { channelDrawer.visibility = View.GONE; tracksDrawer.visibility = View.GONE }
    private fun showHud() { if (!isLiveTv && vodOverlay != null) vodOverlay?.visibility = View.VISIBLE else hudOverlay.visibility = View.VISIBLE; resetHudTimer() }
    private fun resetHudTimer() {
        handler.removeCallbacks(hideHudRunnable)
        handler.postDelayed(hideHudRunnable, 6000L)
    }

    private fun updateClockAndProgress() {
        tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        vodElapsed?.text = formatDuration(player.currentPosition.coerceAtLeast(0L))
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0 } ?: 0L
        tvPosition.text = formatDuration(pos)
        tvDuration.text = if (dur > 0) formatDuration(dur) else ""
        if (dur > 0 && !isLiveTv) {
            vodTimeBar?.setDuration(dur)
            vodTimeBar?.setPosition(pos)
            vodTimeBar?.setBufferedPosition(player.bufferedPosition.coerceAtLeast(pos))
            seekBar.progress = ((pos * 1000L) / dur).toInt().coerceIn(0, 1000)
            val end = Date(System.currentTimeMillis() + (dur - pos).coerceAtLeast(0L))
            tvEndsAt.text = "Termina às " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(end)
        } else tvEndsAt.text = ""
    }

    private fun formatDuration(ms: Long): String {
        val h = TimeUnit.MILLISECONDS.toHours(ms)
        val m = TimeUnit.MILLISECONDS.toMinutes(ms) % 60
        val s = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
        return if (h > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
        else String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    override fun onStart() {
        super.onStart()
        applyPlaybackPreferences()
        handler.post(tickRunnable)
        if (!isLiveTv) progressTracker?.start()
    }
    override fun onPause() {
        if (::player.isInitialized && !isLiveTv) persistWatchProgress()
        super.onPause()
    }

    override fun onStop() {
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(hideHudRunnable)
        if (!isLiveTv) {
            progressTracker?.stopAndSave()
            persistWatchProgress()
        }
        player.pause()
        super.onStop()
    }
    override fun onDestroy() { playerView.player = null; player.release(); super.onDestroy() }

    companion object {
        const val EXTRA_IS_LIVE = "extra_is_live"
        const val EXTRA_IS_SERIES = "extra_is_series"
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_META_OR_EPG = "extra_meta_or_epg"
        const val EXTRA_CONTENT_ID = "extra_content_id"
        const val EXTRA_CLEAR_LOGO_URL = "extra_clear_logo_url"
        const val EXTRA_ARTWORK_URL = "extra_artwork_url"
        const val EXTRA_RESUME_POSITION_MS = "extra_resume_position_ms"

    }
}

private class VodTrackChoiceAdapter(
    private val items: List<TrackChoice>,
    private val onClick: (TrackChoice) -> Unit
) : RecyclerView.Adapter<VodTrackChoiceAdapter.VH>() {
    class VH(val label: TextView) : RecyclerView.ViewHolder(label)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (54 * resources.displayMetrics.density).toInt())
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(18, 0, 12, 0)
            textSize = 15f
            setTextColor(0xFFF8FAFC.toInt())
            isFocusable = true
            isClickable = true
            background = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.bg_player_option_row)
        }
        return VH(view)
    }
    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.label.text = item.label
        holder.label.setOnClickListener { onClick(item) }
    }
    override fun getItemCount() = items.size
}

private class ChannelAdapter(
    private var items: List<LiveChannelItem>,
    private val onClick: (LiveChannelItem) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {
    fun submitItems(updated: List<LiveChannelItem>) {
        items = updated.toList()
        notifyDataSetChanged()
    }
    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val num: TextView = view.findViewById(R.id.tvChNum)
        val name: TextView = view.findViewById(R.id.tvChName)
        val epg: TextView = view.findViewById(R.id.tvChEpg)
        val range: TextView = view.findViewById(R.id.tvChRange)
        val progress: ProgressBar = view.findViewById(R.id.pbChEpg)
        val logo: ImageView = view.findViewById(R.id.ivChLogo)
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_live_channel_epg, parent, false))
    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.num.text = item.number
        holder.name.text = item.name
        holder.epg.text = item.epgTitle
        holder.range.text = item.epgRange
        holder.progress.progress = item.epgProgress.coerceIn(0, 100)
        loadCrystalImage(holder.logo, item.logoUrl)
        holder.itemView.setOnClickListener { onClick(item) }
    }
    override fun getItemCount() = items.size
}

private class TrackAdapter(
    private val items: List<TrackOption>,
    private val onClick: (TrackOption) -> Unit
) : RecyclerView.Adapter<TrackAdapter.VH>() {
    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.tvTrackLabel)
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_track_option, parent, false))
    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.label.text = if (item.isSelected) "✓  ${item.label}" else item.label
        holder.label.setTextColor(if (item.isSelected) 0xFF38BDF8.toInt() else 0xFFF8FAFC.toInt())
        holder.itemView.setOnClickListener { onClick(item) }
    }
    override fun getItemCount() = items.size
}

private fun loadCrystalImage(target: ImageView, url: String?, hideWhenEmpty: Boolean = false) {
    val cleanUrl = url?.trim().orEmpty()
    if (cleanUrl.isEmpty()) {
        Glide.with(target).clear(target)
        target.setImageDrawable(null)
        target.visibility = if (hideWhenEmpty) View.GONE else View.INVISIBLE
        return
    }
    target.visibility = View.VISIBLE
    Glide.with(target).load(cleanUrl).into(target)
}
