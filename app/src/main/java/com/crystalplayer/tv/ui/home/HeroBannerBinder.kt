package com.crystalplayer.tv.ui.home

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.bumptech.glide.Glide
import com.crystalplayer.tv.R

data class HeroBannerItem(
    val id: String,
    val title: String,
    val backdropUrl: String?,
    val clearLogoUrl: String?,
    val trailerThumbUrl: String?,
    val year: String,
    val genres: String,
    val quality: String = "",
    val audio: String = "",
    val tmdbRating: String?,
    val imdbRating: String?,
    val scorePercent: String?,
    val synopsis: String,
    val trailerSource: String? = null
)

class HeroBannerBinder(
    private val root: View,
    private val onWatch: (HeroBannerItem) -> Unit,
    private val onDetails: (HeroBannerItem) -> Unit,
    private val onTrailerClick: (HeroBannerItem) -> Unit,
    private val onPageSelected: (Int) -> Unit = {},
    private val autoRotate: Boolean = false
) {
    private var items: List<HeroBannerItem> = emptyList()
    private var currentIndex = 0
    private var muted = true
    private val handler = Handler(Looper.getMainLooper())
    private val rotate = object : Runnable {
        override fun run() {
            if (items.size > 1 && root.isShown) showIndex(currentIndex + 1)
            handler.postDelayed(this, ROTATION_MS)
        }
    }

    fun bind(items: List<HeroBannerItem>, startIndex: Int = 0) {
        this.items = items
        handler.removeCallbacks(rotate)
        if (items.isEmpty()) return
        showIndex(startIndex.coerceIn(0, items.lastIndex))
        if (autoRotate && items.size > 1) handler.postDelayed(rotate, ROTATION_MS)
        root.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { showIndex(currentIndex - 1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { showIndex(currentIndex + 1); true }
                else -> false
            }
        }
    }

    fun showIndex(index: Int) {
        if (items.isEmpty()) return
        currentIndex = ((index % items.size) + items.size) % items.size
        val item = items[currentIndex]
        load(R.id.ivHeroBackdrop, item.backdropUrl)
        load(R.id.ivTrailerThumb, item.trailerThumbUrl ?: item.backdropUrl)
        val logo = root.findViewById<ImageView>(R.id.ivHeroClearLogo)
        val fallback = root.findViewById<TextView>(R.id.tvHeroTitleFallback)
        if (!item.clearLogoUrl.isNullOrBlank()) {
            logo.visibility = View.VISIBLE
            fallback.visibility = View.GONE
            Glide.with(root).load(item.clearLogoUrl).into(logo)
        } else {
            Glide.with(root).clear(logo)
            logo.visibility = View.GONE
            fallback.visibility = View.VISIBLE
            fallback.text = item.title
        }
        text(R.id.tvChipYear, item.year)
        text(R.id.tvChipGenres, item.genres)
        text(R.id.tvChipQuality, item.quality)
        text(R.id.tvChipAudio, item.audio)
        text(R.id.tvRatingTmdb, item.tmdbRating?.let { "TMDB $it" }.orEmpty())
        text(R.id.tvRatingImdb, item.imdbRating?.let { "IMDb $it" }.orEmpty())
        text(R.id.tvRatingScore, item.scorePercent.orEmpty())
        text(R.id.tvHeroSynopsis, item.synopsis)
        root.findViewById<Button>(R.id.btnHeroWatch).setOnClickListener { onWatch(item) }
        root.findViewById<Button>(R.id.btnHeroDetails).setOnClickListener { onDetails(item) }
        root.findViewById<View>(R.id.trailerCard).apply {
            val available = !item.trailerSource.isNullOrBlank()
            visibility = if (available) View.VISIBLE else View.GONE
            isEnabled = available
            setOnClickListener(if (available) View.OnClickListener { onTrailerClick(item) } else null)
        }
        root.findViewById<ImageButton>(R.id.btnTrailerMute).apply {
            setImageResource(if (muted) android.R.drawable.ic_lock_silent_mode else android.R.drawable.ic_lock_silent_mode_off)
            setOnClickListener {
                muted = !muted
                setImageResource(if (muted) android.R.drawable.ic_lock_silent_mode else android.R.drawable.ic_lock_silent_mode_off)
            }
        }
        renderDots()
        onPageSelected(currentIndex)
    }

    private fun load(id: Int, url: String?) {
        val target = root.findViewById<ImageView>(id)
        Glide.with(root).load(url).centerCrop().into(target)
    }
    private fun text(id: Int, value: String) { root.findViewById<TextView>(id).apply { text = value; visibility = if (value.isBlank()) View.GONE else View.VISIBLE } }
    private fun renderDots() {
        val container = root.findViewById<LinearLayout>(R.id.heroDotsContainer)
        container.removeAllViews()
        val density = root.resources.displayMetrics.density
        items.forEachIndexed { index, _ ->
            val dot = View(root.context)
            val active = index == currentIndex
            dot.layoutParams = LinearLayout.LayoutParams((if (active) 12 else 9).times(density).toInt(), (if (active) 12 else 9).times(density).toInt()).apply { marginStart = (5*density).toInt(); marginEnd = (5*density).toInt() }
            dot.setBackgroundResource(if (active) android.R.drawable.presence_online else android.R.drawable.radiobutton_off_background)
            dot.alpha = if (active) 1f else .45f
            container.addView(dot)
        }
    }
    fun release() { handler.removeCallbacks(rotate); Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivHeroBackdrop)); Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivTrailerThumb)); Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivHeroClearLogo)) }
    companion object { private const val ROTATION_MS = 8_000L }
}