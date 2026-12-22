package com.crystalplayer.tv.ui.series

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R

class SeriesFeedAdapter(
    private val onItemFocused: (SeriesPosterItem) -> Unit,
    private val onItemClicked: (SeriesPosterItem) -> Unit
) : RecyclerView.Adapter<SeriesFeedAdapter.RowViewHolder>() {

    private val rows = mutableListOf<SeriesFeedRow>()
    private val sharedPool = RecyclerView.RecycledViewPool()
    private val scrollStates = HashMap<String, Parcelable?>()

    fun submitRows(newRows: List<SeriesFeedRow>) {
        rows.clear()
        rows.addAll(newRows)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_series_feed_row, parent, false)
        return RowViewHolder(view)
    }

    override fun onBindViewHolder(holder: RowViewHolder, position: Int) = holder.bind(rows[position])

    override fun onViewRecycled(holder: RowViewHolder) {
        holder.saveScrollState()
        super.onViewRecycled(holder)
    }

    fun clearScrollStates() = scrollStates.clear()

    inner class RowViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView.findViewById(R.id.tvRowTitle)
        private val itemsView: RecyclerView = itemView.findViewById(R.id.rvRowItems)
        private val posterAdapter = PosterRowAdapter(onItemFocused, onItemClicked)
        private var currentRowId: String? = null

        init {
            itemsView.setRecycledViewPool(sharedPool)
            itemsView.layoutManager = LinearLayoutManager(itemView.context, LinearLayoutManager.HORIZONTAL, false)
            itemsView.adapter = posterAdapter
            itemsView.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }

        fun bind(row: SeriesFeedRow) {
            currentRowId = row.stableId
            title.text = row.title
            posterAdapter.submitList(row.items)
            val manager = itemsView.layoutManager as LinearLayoutManager
            val state = scrollStates[row.stableId]
            if (state != null) manager.onRestoreInstanceState(state) else manager.scrollToPosition(0)
        }

        fun saveScrollState() {
            val id = currentRowId ?: return
            val manager = itemsView.layoutManager as? LinearLayoutManager ?: return
            scrollStates[id] = manager.onSaveInstanceState()
        }
    }

    private class PosterRowAdapter(
        private val onItemFocused: (SeriesPosterItem) -> Unit,
        private val onItemClicked: (SeriesPosterItem) -> Unit
    ) : RecyclerView.Adapter<PosterRowAdapter.PosterViewHolder>() {
        private val items = mutableListOf<SeriesPosterItem>()

        fun submitList(newItems: List<SeriesPosterItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PosterViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_series_poster, parent, false)
            return PosterViewHolder(view)
        }

        override fun onBindViewHolder(holder: PosterViewHolder, position: Int) = holder.bind(items[position])

        override fun onViewRecycled(holder: PosterViewHolder) {
            holder.clear()
            super.onViewRecycled(holder)
        }

        inner class PosterViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val image: ImageView = itemView.findViewById(R.id.ivSeriesPoster)
            private val rank: TextView = itemView.findViewById(R.id.tvRankBadge)

            fun bind(item: SeriesPosterItem) {
                val badge = item.rankBadge
                rank.visibility = if (badge != null && badge in 1..10) View.VISIBLE else View.GONE
                rank.text = if (rank.visibility == View.VISIBLE) "#$badge" else ""
                val url = item.posterUrl ?: item.backdropUrl
                if (url.isNullOrBlank()) {
                    Glide.with(image).clear(image)
                    image.setImageDrawable(null)
                } else {
                    Glide.with(image).load(url).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).into(image)
                }
                itemView.onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
                    if (focused) onItemFocused(item)
                }
                itemView.setOnClickListener { onItemClicked(item) }
            }

            fun clear() {
                itemView.onFocusChangeListener = null
                itemView.setOnClickListener(null)
                Glide.with(image).clear(image)
                image.setImageDrawable(null)
            }
        }
    }
}
