package com.crystalplayer.tv.ui.home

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
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.home.HomeRow

class RowPosterAdapter(
    private val onItemClick: (HomePosterItem) -> Unit,
    private val onItemFocused: ((HomePosterItem) -> Unit)? = null
) : RecyclerView.Adapter<RowPosterAdapter.PosterViewHolder>() {
    private var items: List<HomePosterItem> = emptyList()

    fun submitList(newItems: List<HomePosterItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PosterViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_home_poster, parent, false)
        return PosterViewHolder(view)
    }

    override fun onBindViewHolder(holder: PosterViewHolder, position: Int) = holder.bind(items[position])
    override fun getItemCount(): Int = items.size

    override fun onViewRecycled(holder: PosterViewHolder) {
        Glide.with(holder.itemView).clear(holder.poster)
        holder.poster.setImageDrawable(null)
        holder.poster.setTag(R.id.tag_poster_url, null)
        super.onViewRecycled(holder)
    }

    inner class PosterViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val poster: ImageView = view.findViewById(R.id.iv_poster)

        fun bind(item: HomePosterItem) {
            val url = item.posterUrl.takeIf { it.isNotBlank() } ?: item.backdropUrl
            poster.setTag(R.id.tag_poster_url, url)
            if (url.isNullOrBlank()) {
                Glide.with(itemView).clear(poster)
                poster.setImageDrawable(null)
            } else {
                Glide.with(itemView).load(url)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.bg_crystal_input)
                    .error(R.drawable.bg_crystal_input)
                    .centerCrop()
                    .into(poster)
            }
            itemView.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.05f else 1f)
                    .scaleY(if (focused) 1.05f else 1f).setDuration(120).start()
                view.elevation = if (focused) 10f else 0f
                if (focused) onItemFocused?.invoke(item)
            }
            itemView.setOnClickListener { onItemClick(item) }
        }
    }
}

class SectionsAdapter(
    private val onItemClick: (HomePosterItem) -> Unit,
    private val onItemFocused: ((HomePosterItem) -> Unit)? = null
) : RecyclerView.Adapter<SectionsAdapter.SectionViewHolder>() {
    private val sharedPool = RecyclerView.RecycledViewPool()
    private var sections: List<HomeRow> = emptyList()

    fun submitSections(newSections: List<HomeRow>) {
        sections = newSections
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_home_section, parent, false)
        return SectionViewHolder(view)
    }

    override fun onBindViewHolder(holder: SectionViewHolder, position: Int) = holder.bind(sections[position])
    override fun getItemCount(): Int = sections.size

    inner class SectionViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.tvSectionTitle)
        private val row: RecyclerView = view.findViewById(R.id.rvRowPosters)
        private val rowAdapter = RowPosterAdapter(onItemClick, onItemFocused)

        init {
            row.layoutManager = LinearLayoutManager(view.context, LinearLayoutManager.HORIZONTAL, false)
            row.setRecycledViewPool(sharedPool)
            row.setHasFixedSize(true)
            row.isNestedScrollingEnabled = false
            row.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            row.adapter = rowAdapter
        }

        fun bind(section: HomeRow) {
            title.text = section.title
            rowAdapter.submitList(section.limitedItems)
        }
    }
}
