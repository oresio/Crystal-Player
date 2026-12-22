package com.crystalplayer.tv.home

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import com.crystalplayer.tv.player.PlaybackPrefsStore
import com.crystalplayer.tv.player.buildCrystalPlayer
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamLiveCategory
import com.crystalplayer.tv.data.xtream.XtreamLiveChannel
import com.crystalplayer.tv.data.xtream.XtreamLiveEpgSource
import com.crystalplayer.tv.data.xtream.XtreamLiveResult
import com.crystalplayer.tv.data.xtream.XtreamEpgSummary
import com.crystalplayer.tv.ui.player.CrystalPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

class LiveTvFragment : Fragment() {
    private val source = XtreamLiveEpgSource()
    private var previewPlayer: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var currentChannel: XtreamLiveChannel? = null
    private var focusedChannelId: String? = null
    private var activeChannelId: String? = null
    private var lastClickTimestampMs: Long = 0L
    private var allChannels: List<XtreamLiveChannel> = emptyList()
    private var visibleChannels: List<XtreamLiveChannel> = emptyList()
    private var categories: List<XtreamLiveCategory> = emptyList()
    private var activeCategoryId: String? = null
    private var drawer: LinearLayout? = null
    private var channelsAdapter: LiveChannelAdapter? = null
    private var categoriesAdapter: LiveCategoryAdapter? = null
    private var categoryBackCallback: OnBackPressedCallback? = null
    private var muted = true
    private var paused = false
    private var favorite = false
    private var epgDebounceJob: Job? = null
    private var epgRequestToken = 0L
    private var previewReleasedForFullscreen = false
    private val epgLoading = mutableSetOf<String>()
    private val epgLoaded = mutableSetOf<String>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.fragment_live_tv, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val creds = XtreamCredentialsStore(requireContext()).load()
        if (creds == null) {
            Toast.makeText(requireContext(), "Configura primeiro a conta Xtream.", Toast.LENGTH_LONG).show()
            return
        }
        drawer = view.findViewById(R.id.drawerCategories)
        val rvChannels = view.findViewById<RecyclerView>(R.id.rvLiveChannels)
        val rvCategories = view.findViewById<RecyclerView>(R.id.rvCategories)
        rvChannels.layoutManager = LinearLayoutManager(requireContext())
        rvCategories.layoutManager = LinearLayoutManager(requireContext())
        channelsAdapter = LiveChannelAdapter(
            onClick = { onChannelClicked(it, view, creds) },
            onLeft = { openCategoryDrawer(rvCategories) },
            onFocused = { focused -> onChannelFocused(focused, view, creds) }
        )
        categoriesAdapter = LiveCategoryAdapter(
            onClick = { selectCategory(it, view) },
            onRight = { closeCategoryDrawer(rvChannels) }
        )
        rvChannels.adapter = channelsAdapter
        rvChannels.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val last = (recyclerView.layoutManager as? LinearLayoutManager)?.findLastVisibleItemPosition() ?: return
                if (last >= visibleChannels.size - 4) loadEpgBatch(visibleChannels, last, creds)
            }
        })
        rvCategories.adapter = categoriesAdapter
        playerView = view.findViewById(R.id.previewPlayerView)
        previewPlayer = buildCrystalPlayer(requireContext(), PlaybackPrefsStore(requireContext()).read(), isLive = true).also {
            playerView?.useController = false
            playerView?.player = it
            it.volume = 0f
        }

        view.findViewById<ImageButton>(R.id.btnPreviewMute).setOnClickListener {
            muted = !muted
            previewPlayer?.volume = if (muted) 0f else 1f
            it.contentDescription = if (muted) "Ativar som" else "Silenciar"
        }
        view.findViewById<ImageButton>(R.id.btnPreviewPause).setOnClickListener {
            paused = !paused
            if (paused) previewPlayer?.pause() else previewPlayer?.play()
            (it as ImageButton).setImageResource(if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause)
        }
        view.findViewById<Button>(R.id.btnFullscreen).setOnClickListener {
            currentChannel?.let { launchFullscreenLive(it, view) }
        }
        view.findViewById<Button>(R.id.btnRecord).apply {
            setOnClickListener(null)
            isFocusable = false
            isClickable = false
            visibility = View.GONE
        }
        view.findViewById<Button>(R.id.btnFavorite).setOnClickListener {
            favorite = !favorite
            (it as Button).text = if (favorite) "★ Favorito" else "Favorito"
            currentChannel?.let { channel ->
                requireContext().getSharedPreferences("crystal_live_favorites", 0).edit()
                    .putBoolean(channel.id, favorite).apply()
            }
        }

        rvChannels.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                openCategoryDrawer(rvCategories)
                true
            } else false
        }
        drawer?.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_BACK)) {
                closeCategoryDrawer(rvChannels); true
            } else false
        }
        categoryBackCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawer?.visibility == View.VISIBLE) closeCategoryDrawer(rvChannels)
                else {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                    if (isAdded && !requireActivity().isFinishing) isEnabled = true
                }
            }
        }.also { requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, it) }
        rvCategories.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                closeCategoryDrawer(rvChannels); true
            } else false
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Pair(source.fetchLiveStreams(creds), source.fetchLiveCategories(creds))
            }
            val streams = result.first
            val cats = result.second
            if (streams !is XtreamLiveResult.Success) {
                val msg = (streams as? XtreamLiveResult.AuthError)?.message
                    ?: (streams as? XtreamLiveResult.NetworkError)?.message ?: "Não foi possível carregar os canais."
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                return@launch
            }
            allChannels = streams.data
            LiveChannelsSession.updateChannels(allChannels)
            categories = (cats as? XtreamLiveResult.Success)?.data.orEmpty()
            categoriesAdapter?.submit(listOf(XtreamLiveCategory(ALL_ID, "Todos")) + categories, ALL_ID)
            applyCategory(null, view)
            loadEpgBatch(allChannels, 0, creds)
        }
    }

    private fun selectCategory(category: XtreamLiveCategory, root: View) {
        activeCategoryId = category.id.takeUnless { it == ALL_ID }
        categoriesAdapter?.setActive(category.id)
        applyCategory(activeCategoryId, root)
        if (activeChannelId != null && visibleChannels.none { it.id == activeChannelId }) {
            activeChannelId = null
            currentChannel = null
            focusedChannelId = null
            epgDebounceJob?.cancel()
            epgRequestToken++
            releasePreviewPlayer()
            showNeutralEpg(root)
            channelsAdapter?.setSelected(null)
        }
        closeCategoryDrawer(root.findViewById(R.id.rvLiveChannels))
    }

    private fun applyCategory(id: String?, root: View) {
        visibleChannels = if (id == null) allChannels else allChannels.filter { it.categoryId == id }
        channelsAdapter?.submit(visibleChannels, activeChannelId)
        root.findViewById<RecyclerView>(R.id.rvLiveChannels).post {
            root.findViewById<RecyclerView>(R.id.rvLiveChannels).findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
        }
    }

    private fun onChannelClicked(channel: XtreamLiveChannel, root: View, creds: com.crystalplayer.tv.data.xtream.XtreamCredentials) {
        val now = SystemClock.elapsedRealtime()
        val isSameActive = activeChannelId == channel.id
        if (!isSameActive) {
            activeChannelId = channel.id
            previewReleasedForFullscreen = false
            lastClickTimestampMs = now
            selectChannel(channel, root, creds)
            muted = false
            previewPlayer?.volume = 1f
            root.findViewById<ImageButton>(R.id.btnPreviewMute).contentDescription = "Silenciar"
            return
        }
        if (now - lastClickTimestampMs >= 180L) {
            lastClickTimestampMs = now
            launchFullscreenLive(channel, root)
        }
    }

    private fun launchFullscreenLive(channel: XtreamLiveChannel, root: View) {
        epgDebounceJob?.cancel()
        epgRequestToken++
        releasePreviewPlayer()
        previewReleasedForFullscreen = true
        val intent = Intent(requireContext(), CrystalPlayerActivity::class.java).apply {
            putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, true)
            putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, channel.streamUrl)
            putExtra(CrystalPlayerActivity.EXTRA_TITLE, channel.name)
            putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, root.findViewById<TextView>(R.id.tvEpgProgramTitle).text.toString())
            putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, channel.logoUrl)
        }
        startActivity(intent)
    }

    private fun onChannelFocused(
        channel: XtreamLiveChannel,
        root: View,
        creds: com.crystalplayer.tv.data.xtream.XtreamCredentials
    ) {
        focusedChannelId = channel.id
        loadImage(root.findViewById(R.id.ivEpgChannelLogo), channel.logoUrl)
        root.findViewById<TextView>(R.id.tvEpgChannelName).text = channel.name
        val cached = LiveChannelsSession.epgFor(channel.id)
        if (cached != null) bindEpg(cached, root) else showNeutralEpg(root)
        epgDebounceJob?.cancel()
        val token = ++epgRequestToken
        epgDebounceJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(400L)
            if (focusedChannelId != channel.id || token != epgRequestToken) return@launch
            loadEpgForChannel(channel, root, creds, token)
        }
    }

    private fun selectChannel(
        channel: XtreamLiveChannel,
        root: View,
        creds: com.crystalplayer.tv.data.xtream.XtreamCredentials
    ) {
        currentChannel = channel
        activeChannelId = channel.id
        channelsAdapter?.setSelected(channel.id)
        val player = ensurePreviewPlayer()
        player?.apply {
            volume = if (muted) 0f else 1f
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            prepare()
            playWhenReady = !paused
        }
        val prefs = requireContext().getSharedPreferences("crystal_live_favorites", 0)
        favorite = prefs.getBoolean(channel.id, false)
        root.findViewById<Button>(R.id.btnFavorite).text = if (favorite) "★ Favorito" else "Favorito"
        onChannelFocused(channel, root, creds)
    }

    private fun showNeutralEpg(root: View) {
        root.findViewById<TextView>(R.id.tvEpgProgramTitle).text = "Sem informação EPG"
        root.findViewById<TextView>(R.id.tvEpgMeta).text = "EPG Xtream"
        root.findViewById<TextView>(R.id.tvEpgSynopsis).text = "Sem informação de programação disponível."
        root.findViewById<TextView>(R.id.tvSlotNowRange).text = "AGORA"
        root.findViewById<TextView>(R.id.tvSlotNowTitle).text = "Sem informação EPG"
        root.findViewById<TextView>(R.id.tvSlotNextRange).text = "A SEGUIR"
        root.findViewById<TextView>(R.id.tvSlotNextTitle).text = "A seguir indisponível"
        root.findViewById<TextView>(R.id.tvSlotLaterRange).text = "PRÓXIMO"
        root.findViewById<TextView>(R.id.tvSlotLaterTitle).text = "Indisponível"
        root.findViewById<ProgressBar>(R.id.pbSlotNow).apply { progress = 0; visibility = View.GONE }
    }

    private suspend fun loadEpgForChannel(
        channel: XtreamLiveChannel,
        root: View,
        creds: com.crystalplayer.tv.data.xtream.XtreamCredentials,
        token: Long
    ) {
        val cached = LiveChannelsSession.epgFor(channel.id)
        if (cached != null && System.currentTimeMillis() - cached.fetchedAtMs < EPG_TTL_MS) {
            if (focusedChannelId == channel.id && token == epgRequestToken) bindEpg(cached, root)
            return
        }
        if (!epgLoading.add(channel.id)) return
        try {
            val result = withContext(Dispatchers.IO) { source.fetchShortEpg(creds, channel.id) }
            if (result is XtreamLiveResult.Success) {
                LiveChannelsSession.updateEpg(channel.id, result.data)
                epgLoaded.add(channel.id)
                if (focusedChannelId == channel.id && token == epgRequestToken) bindEpg(result.data, root)
                channelsAdapter?.notifyDataSetChanged()
            } else if (focusedChannelId == channel.id && token == epgRequestToken) {
                showNeutralEpg(root)
            }
        } finally {
            epgLoading.remove(channel.id)
        }
    }

    private fun ensurePreviewPlayer(): ExoPlayer? {
        val context = context ?: return null
        val view = playerView ?: return null
        val existing = previewPlayer
        if (existing != null) {
            if (view.player !== existing) view.player = existing
            return existing
        }
        val created = buildCrystalPlayer(context, PlaybackPrefsStore(context).read(), isLive = true)
        created.volume = if (muted) 0f else 1f
        view.useController = false
        view.player = created
        previewPlayer = created
        return created
    }

    private fun releasePreviewPlayer() {
        val old = previewPlayer
        previewPlayer = null
        playerView?.player = null
        old?.run {
            playWhenReady = false
            stop()
            clearMediaItems()
            release()
        }
    }

    private fun loadEpgBatch(list: List<XtreamLiveChannel>, start: Int, creds: com.crystalplayer.tv.data.xtream.XtreamCredentials) {
        val batch = list.drop(start.coerceAtLeast(0)).take(8).filter { channel -> channel.id !in epgLoaded && epgLoading.add(channel.id) }
        if (batch.isEmpty()) return
        viewLifecycleOwner.lifecycleScope.launch {
            for (channel in batch) {
                val result = withContext(Dispatchers.IO) { source.fetchShortEpg(creds, channel.id) }
                epgLoading.remove(channel.id)
                if (result is XtreamLiveResult.Success) { epgLoaded.add(channel.id); LiveChannelsSession.updateEpg(channel.id, result.data) }
            }
            channelsAdapter?.notifyDataSetChanged()
            focusedChannelId?.let { focused -> LiveChannelsSession.epgFor(focused)?.let { summary -> view?.let { bindEpg(summary, it) } } }
        }
    }

    private fun bindEpg(epg: XtreamEpgSummary, root: View) {
        root.findViewById<TextView>(R.id.tvEpgProgramTitle).text = epg.title
        root.findViewById<TextView>(R.id.tvSlotNowRange).text = epg.range
        root.findViewById<TextView>(R.id.tvSlotNowTitle).text = epg.title
        root.findViewById<TextView>(R.id.tvEpgSynopsis).text = epg.synopsis.ifBlank { "Sem sinopse disponível." }
        root.findViewById<TextView>(R.id.tvSlotNextRange).text = epg.nextRange.ifBlank { "A SEGUIR" }
        root.findViewById<TextView>(R.id.tvSlotNextTitle).text = epg.nextTitle
        root.findViewById<TextView>(R.id.tvSlotLaterRange).text = epg.laterRange.ifBlank { "PRÓXIMO" }
        root.findViewById<TextView>(R.id.tvSlotLaterTitle).text = epg.laterTitle
        val progressBar = root.findViewById<ProgressBar>(R.id.pbSlotNow)
        val validInterval = epg.range.isNotBlank() && epg.range != "--:-- - --:--"
        progressBar.progress = if (validInterval) epg.progress.coerceIn(0, 100) else 0
        progressBar.visibility = if (validInterval) View.VISIBLE else View.GONE
    }

    private fun openCategoryDrawer(rv: RecyclerView) {
        drawer?.visibility = View.VISIBLE
        drawer?.translationX = -dp(250).toFloat()
        drawer?.animate()?.translationX(0f)?.setDuration(180)?.start()
        rv.post { rv.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
    }

    private fun closeCategoryDrawer(rv: RecyclerView) {
        drawer?.animate()?.translationX(-dp(250).toFloat())?.setDuration(150)?.withEndAction {
            drawer?.visibility = View.GONE
            drawer?.translationX = 0f
            rv.requestFocus()
        }?.start()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun loadImage(target: ImageView, url: String?) {
        if (url.isNullOrBlank()) {
            Glide.with(target).clear(target); target.setImageDrawable(null); return
        }
        Glide.with(target).load(url).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).into(target)
    }

    override fun onResume() {
        super.onResume()
        if (!isAdded || view == null || !isVisible) return
        if (previewReleasedForFullscreen) {
            activeChannelId = null
            currentChannel = null
            channelsAdapter?.setSelected(null)
            previewReleasedForFullscreen = false
            return
        }
        val player = ensurePreviewPlayer()
        val channel = currentChannel
        if (player != null && channel != null && visibleChannels.any { it.id == channel.id } && !previewReleasedForFullscreen) {
            player.volume = if (muted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(channel.streamUrl))
            player.prepare()
            player.playWhenReady = !paused && activeChannelId == channel.id
        }
    }

    override fun onPause() {
        epgDebounceJob?.cancel()
        epgDebounceJob = null
        epgRequestToken++
        releasePreviewPlayer()
        super.onPause()
    }

    override fun onDestroyView() {
        epgDebounceJob?.cancel()
        epgDebounceJob = null
        epgRequestToken++
        releasePreviewPlayer()
        playerView = null
        drawer = null
        channelsAdapter = null
        categoriesAdapter = null
        super.onDestroyView()
    }

    private class LiveChannelAdapter(
        private val onClick: (XtreamLiveChannel) -> Unit,
        private val onLeft: () -> Unit,
        private val onFocused: (XtreamLiveChannel) -> Unit
    ) :
        RecyclerView.Adapter<LiveChannelAdapter.Holder>() {
        private var items: List<XtreamLiveChannel> = emptyList()
        private var selectedId: String? = null
        fun submit(list: List<XtreamLiveChannel>, selected: String?) { items = list; selectedId = selected; notifyDataSetChanged() }
        fun setSelected(id: String?) { selectedId = id; notifyDataSetChanged() }
        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val number: TextView = v.findViewById(R.id.tvChannelNumber)
            val name: TextView = v.findViewById(R.id.tvChannelName)
            val epg: TextView = v.findViewById(R.id.tvChannelEpg)
            val pct: TextView = v.findViewById(R.id.tvChannelEpgPct)
            val progress: ProgressBar = v.findViewById(R.id.pbChannelEpg)
            val logo: ImageView = v.findViewById(R.id.ivChannelLogo)
        }
        override fun onCreateViewHolder(parent: ViewGroup, type: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_live_channel_row, parent, false))
        override fun onBindViewHolder(h: Holder, position: Int) {
            val item = items[position]
            val epg = LiveChannelsSession.epgFor(item.id)
            h.number.text = item.number
            h.name.text = item.name
            h.epg.text = epg?.title ?: "Programação indisponível"
            val hasInterval = epg != null && epg.range.isNotBlank() && epg.range != "--:-- - --:--"
            h.progress.progress = if (hasInterval) epg!!.progress.coerceIn(0, 100) else 0
            h.progress.visibility = if (hasInterval) View.VISIBLE else View.GONE
            h.pct.text = if (hasInterval) "${epg!!.progress.coerceIn(0, 100)}%" else "—"
            h.itemView.isSelected = selectedId == item.id
            if (item.logoUrl.isNullOrBlank()) { Glide.with(h.logo).clear(h.logo); h.logo.setImageDrawable(null) }
            else Glide.with(h.logo).load(item.logoUrl).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).into(h.logo)
            h.itemView.setOnClickListener { onClick(item) }
            h.itemView.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) onFocused(item) }
            h.itemView.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) { onLeft(); true } else false
            }
        }
        override fun getItemCount() = items.size
    }

    private class LiveCategoryAdapter(private val onClick: (XtreamLiveCategory) -> Unit, private val onRight: () -> Unit) :
        RecyclerView.Adapter<LiveCategoryAdapter.Holder>() {
        private var items: List<XtreamLiveCategory> = emptyList()
        private var active = ALL_ID
        fun submit(list: List<XtreamLiveCategory>, selected: String) { items = list; active = selected; notifyDataSetChanged() }
        fun setActive(id: String) { active = id; notifyDataSetChanged() }
        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val label: TextView = v.findViewById(android.R.id.text1)
            val marker: View = v.findViewById(R.id.categoryActiveMarker)
        }
        override fun onCreateViewHolder(parent: ViewGroup, type: Int): Holder {
            val row = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                isFocusable = true; isClickable = true
                setPadding(12, 14, 12, 14)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0x00101120); cornerRadius = 12f
                }
            }
            val marker = View(parent.context).apply { id = R.id.categoryActiveMarker }
            row.addView(marker, LinearLayout.LayoutParams(dpStatic(parent, 4), dpStatic(parent, 28)))
            val label = TextView(parent.context).apply { id = android.R.id.text1; setTextColor(0xFFF8FAFC.toInt()); textSize = 15f; setPadding(12, 0, 0, 0) }
            row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
            return Holder(row)
        }
        override fun onBindViewHolder(h: Holder, position: Int) {
            val item = items[position]
            val selected = item.id == active
            h.label.text = item.name
            h.label.setTextColor(if (selected) 0xFF38BDF8.toInt() else 0xFFF8FAFC.toInt())
            h.marker.setBackgroundColor(if (selected) 0xFF38BDF8.toInt() else 0x00000000)
            h.marker.layoutParams = h.marker.layoutParams.apply { width = dpStatic(h.itemView, 4); height = dpStatic(h.itemView, 28) }
            h.itemView.setOnClickListener { onClick(item) }
            h.itemView.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) { onRight(); true } else false
            }
            h.itemView.setOnFocusChangeListener { v, focused ->
                if (focused) v.setBackgroundColor(0x2238BDF8) else v.setBackgroundColor(0x00101120)
            }
        }
        override fun getItemCount() = items.size
        companion object {
            private fun dpStatic(v: View, n: Int) = (n * v.resources.displayMetrics.density).toInt()
            private fun dpStatic(parent: ViewGroup, n: Int) = (n * parent.resources.displayMetrics.density).toInt()
        }
    }

    companion object {
        private const val ALL_ID = "__all__"
        private const val EPG_TTL_MS = 5 * 60 * 1000L
    }
}