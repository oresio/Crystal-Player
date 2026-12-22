package com.crystalplayer.tv.ui.home

import android.graphics.Bitmap
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

class HeroBannerBinder(
    private val root: View,
    private val scope: CoroutineScope
) {
    private var boundItems: List<HeroBannerItem> = emptyList()
    private var lastBoundHeroId: String? = null
    private var backdropJob: Job? = null
    private var bindGeneration = 0

    fun bind(items: List<HeroBannerItem>, startIndex: Int = 0) {
        boundItems = items
        if (items.isEmpty()) {
            clearBackdrop()
            return
        }
        showIndex(startIndex)
    }

    fun showIndex(index: Int) {
        if (boundItems.isEmpty()) return
        val safeIndex = ((index % boundItems.size) + boundItems.size) % boundItems.size
        showItem(boundItems[safeIndex])
    }

    private fun showItem(item: HeroBannerItem) {
        val sameItem = lastBoundHeroId == item.id
        lastBoundHeroId = item.id
        if (!sameItem) {
            bindBackdrop(item.backdropUrl)
            val logo = root.findViewById<ImageView>(R.id.ivHeroClearLogo)
            val title = root.findViewById<TextView>(R.id.tvHeroTitle)
            Glide.with(root).clear(logo)
            logo.setImageDrawable(null)
            if (!item.clearLogoUrl.isNullOrBlank()) {
                title.visibility = View.GONE
                logo.visibility = View.VISIBLE
                Glide.with(root).load(item.clearLogoUrl)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .listener(object : com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable> {
                        override fun onLoadFailed(
                            e: com.bumptech.glide.load.engine.GlideException?,
                            model: Any?,
                            target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>,
                            isFirstResource: Boolean
                        ): Boolean {
                            logo.post {
                                if (lastBoundHeroId == item.id) {
                                    logo.visibility = View.GONE
                                    title.text = item.title
                                    title.visibility = View.VISIBLE
                                }
                            }
                            return false
                        }

                        override fun onResourceReady(
                            resource: android.graphics.drawable.Drawable,
                            model: Any,
                            target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>,
                            dataSource: com.bumptech.glide.load.DataSource,
                            isFirstResource: Boolean
                        ): Boolean = false
                    }).into(logo)
            } else {
                logo.visibility = View.GONE
                title.text = item.title
                title.visibility = View.VISIBLE
            }
        }

        text(R.id.tvHeroYear, item.year)
        text(R.id.tvHeroGenres, item.genres)
        text(R.id.tvHeroQuality, item.quality)
        text(R.id.tvRatingTmdb, item.tmdbRating?.let { "TMDB $it" }.orEmpty())
        text(R.id.tvRatingImdb, item.imdbRating?.let { "IMDb $it" }.orEmpty())
        text(R.id.tvRatingMatch, item.scorePercent.orEmpty())
        text(R.id.tvHeroOverview, item.synopsis)
        val pills = listOf(R.id.tvHeroYear, R.id.tvHeroGenres, R.id.tvHeroQuality)
        root.findViewById<View>(R.id.layoutHeroChips).visibility =
            if (pills.any { root.findViewById<TextView>(it).visibility == View.VISIBLE }) View.VISIBLE else View.GONE
        val ratings = listOf(R.id.tvRatingTmdb, R.id.tvRatingImdb, R.id.tvRatingMatch)
        root.findViewById<View>(R.id.layoutHeroRatings).visibility =
            if (ratings.any { root.findViewById<TextView>(it).visibility == View.VISIBLE }) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.layoutHeroMeta).bringToFront()
    }

    private fun bindBackdrop(rawUrl: String?) {
        val image = root.findViewById<ImageView>(R.id.ivHeroBackdrop)
        backdropJob?.cancel()
        bindGeneration += 1
        val generation = bindGeneration
        clearBackdrop()
        val url = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val lower = url.lowercase()
        if (lower.contains("poster") || lower.contains("portrait") || lower.contains("cover_vertical")) return

        backdropJob = scope.launch {
            val valid = try {
                withContext(Dispatchers.IO) {
                    val bitmap: Bitmap = Glide.with(root.context.applicationContext)
                        .asBitmap().load(url)
                        .submit(com.bumptech.glide.request.target.Target.SIZE_ORIGINAL,
                            com.bumptech.glide.request.target.Target.SIZE_ORIGINAL).get()
                    bitmap.width > bitmap.height && bitmap.width >= 600
                }
            } catch (_: CancellationException) {
                throw CancellationException()
            } catch (_: Exception) {
                false
            }
            if (generation != bindGeneration || !valid) return@launch
            Glide.with(root).load(url)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .dontAnimate()
                .centerCrop()
                .into(image)
        }
    }

    private fun clearBackdrop() {
        val image = root.findViewById<ImageView>(R.id.ivHeroBackdrop)
        Glide.with(root).clear(image)
        image.setImageDrawable(null)
    }

    private fun text(id: Int, value: String) {
        root.findViewById<TextView>(id).apply {
            text = value
            visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        }
    }

    fun release() {
        bindGeneration += 1
        backdropJob?.cancel()
        backdropJob = null
        lastBoundHeroId = null
        boundItems = emptyList()
        clearBackdrop()
        Glide.with(root).clear(root.findViewById<ImageView>(R.id.ivHeroClearLogo))
    }
}
