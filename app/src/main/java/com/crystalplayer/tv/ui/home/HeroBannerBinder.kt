package com.crystalplayer.tv.ui.home

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.crystalplayer.tv.R

data class HeroBannerItem(
    val id: String,
    val title: String,
    val backdropUrl: String?,
    val clearLogoUrl: String?,
    val year: String,
    val genres: String,
    val quality: String = "",
    val seasonsOrRuntime: String = "",
    val tmdbRating: String?,
    val imdbRating: String?,
    val scorePercent: String?,
    val synopsis: String,
    val posterUrl: String? = null
)

class HeroBannerBinder(private val root: View) {
    private var lastBoundHeroId: String? = null

    fun bind(items: List<HeroBannerItem>, startIndex: Int = 0) {
        if (items.isEmpty()) return
        showItem(items[startIndex.coerceIn(0, items.lastIndex)])
    }

    fun showIndex(index: Int) {
        // The binder is intentionally driven by the current list supplied through bind.
        if (boundItems.isEmpty()) return
        showItem(boundItems[((index % boundItems.size) + boundItems.size) % boundItems.size])
    }

    private var boundItems: List<HeroBannerItem> = emptyList()

    private fun showItem(item: HeroBannerItem) {
        val sameItem = lastBoundHeroId == item.id
        lastBoundHeroId = item.id
        boundItems = boundItems.let { current ->
            if (current.none { it.id == item.id }) current + item else current.map { if (it.id == item.id) item else it }
        }

        if (!sameItem) {
            val backdrop = item.backdropUrl?.takeIf { it.isNotBlank() }
                ?: item.posterUrl?.takeIf { it.isNotBlank() }
            val image = root.findViewById<ImageView>(R.id.ivHeroBackdrop)
            Glide.with(root).load(backdrop).centerCrop().into(image)

            val logo = root.findViewById<ImageView>(R.id.ivHeroClearLogo)
            val title = root.findViewById<TextView>(R.id.tvHeroTitle)
            if (!item.clearLogoUrl.isNullOrBlank()) {
                logo.visibility = View.VISIBLE
                title.visibility = View.GONE
                Glide.with(root).load(item.clearLogoUrl).into(logo)
            } else {
                Glide.with(root).clear(logo)
                logo.visibility = View.GONE
                title.text = item.title
                title.visibility = View.VISIBLE
            }
        }

        text(R.id.tvHeroYear, item.year)
        text(R.id.tvHeroSeasonsOrRuntime, item.seasonsOrRuntime)
        text(R.id.tvHeroGenres, item.genres)
        text(R.id.tvHeroQuality, item.quality)
        text(R.id.tvRatingTmdb, item.tmdbRating?.let { "TMDB $it" }.orEmpty())
        text(R.id.tvRatingImdb, item.imdbRating?.let { "IMDb $it" }.orEmpty())
        text(R.id.tvRatingMatch, item.scorePercent.orEmpty())
        text(R.id.tvHeroOverview, item.synopsis)
        root.findViewById<View>(R.id.layoutHeroMeta).bringToFront()
    }

    private fun text(id: Int, value: String) {
        root.findViewById<TextView>(id).apply {
            text = value
            visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        }
    }

    fun release() {
        lastBoundHeroId = null
        boundItems = emptyList()
        Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivHeroBackdrop))
        Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivHeroClearLogo))
    }
}
