package com.crystalplayer.tv.ui.catalog

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.xtream.MediaCatalogItem
import com.crystalplayer.tv.xtream.MediaKind

class MediaTrayAdapter(
    private val onItemFocused: (MediaCatalogItem) -> Unit,
    private val onItemPlay: (MediaCatalogItem) -> Unit,
    private val epgLookup: (MediaCatalogItem) -> ChannelEpgNowNext? = { null },
    private val onVerticalMove: ((View, Int) -> Boolean)? = null
) : RecyclerView.Adapter<MediaTrayAdapter.CardVH>() {
    private val items = mutableListOf<MediaCatalogItem>()

    init {
        setHasStableIds(true)
    }

    fun submitList(list: List<MediaCatalogItem>) {
        if (items == list) return
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = items.size
            override fun getNewListSize() = list.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
                items[oldItemPosition].id == list[newItemPosition].id
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
                items[oldItemPosition] == list[newItemPosition]
        })
        items.clear()
        items.addAll(list)
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemId(position: Int): Long = items[position].id.hashCode().toLong()

    fun refreshEpg() = notifyItemRangeChanged(0, itemCount, PAYLOAD_EPG)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_crystal_media_card, parent, false)
        view.stateListAnimator = null
        return CardVH(view)
    }

    override fun onBindViewHolder(holder: CardVH, position: Int) = holder.bind(items[position])
    override fun onBindViewHolder(holder: CardVH, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_EPG)) holder.bindEpg(items[position])
        else holder.bind(items[position])
    }
    override fun getItemCount() = items.size

    override fun onViewRecycled(holder: CardVH) {
        holder.recycle()
        super.onViewRecycled(holder)
    }

    inner class CardVH(view: View) : RecyclerView.ViewHolder(view) {
        private val image: ImageView = view.findViewById(R.id.ivCardArtwork)
        private val title: TextView = view.findViewById(R.id.tvCardTitle)
        private val epg: TextView = view.findViewById(R.id.tvCardEpg)

        fun bind(item: MediaCatalogItem) {
            title.text = item.title
            bindEpg(item)
            Glide.with(image).clear(image)
            image.setImageDrawable(null)
            val art = item.posterPortraitUrl ?: item.backdropLandscapeUrl
            if (!art.isNullOrBlank()) {
                Glide.with(image).load(art).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .dontAnimate().into(image)
            }
            itemView.animate().cancel()
            itemView.isSelected = false
            itemView.isActivated = false
            itemView.stateListAnimator = null
            itemView.setOnFocusChangeListener { _, focused ->
                if (focused) onItemFocused(item)
            }
            itemView.setOnClickListener { onItemPlay(item) }
            itemView.setOnKeyListener { view, keyCode, event ->
                if (event.action != android.view.KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val direction = when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                    else -> return@setOnKeyListener false
                }
                onVerticalMove?.invoke(view, direction) == true
            }
        }

        fun recycle() {
            itemView.animate().cancel()
            itemView.setOnFocusChangeListener(null)
            itemView.setOnClickListener(null)
            itemView.setOnKeyListener(null)
            itemView.nextFocusUpId = View.NO_ID
            itemView.nextFocusDownId = View.NO_ID
            itemView.nextFocusLeftId = View.NO_ID
            itemView.nextFocusRightId = View.NO_ID
        }

        fun bindEpg(item: MediaCatalogItem) {
            val current = if (item.kind == MediaKind.LIVE) epgLookup(item)?.current else null
            if (current == null) {
                epg.text = null
                epg.visibility = View.GONE
            } else {
                epg.text = itemView.context.getString(R.string.card_epg_live, current.title)
                epg.visibility = View.VISIBLE
            }
        }
    }

    companion object { private const val PAYLOAD_EPG = "epg" }
}