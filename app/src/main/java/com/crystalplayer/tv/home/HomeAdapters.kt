package com.crystalplayer.tv.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R

class HomePosterAdapter(
    private val items: List<HomePosterItem>,
    private val loadImage: (ImageView, String) -> Unit,
    private val onItemFocused: (HomePosterItem) -> Unit,
    private val onItemClicked: (HomePosterItem) -> Unit
) : RecyclerView.Adapter<HomePosterAdapter.PosterVH>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PosterVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_home_poster, parent, false)
        return PosterVH(view)
    }

    override fun onBindViewHolder(holder: PosterVH, position: Int) {
        val item = items[position]
        loadImage(holder.poster, item.posterUrl)

        val progress = item.progressPercent
        if (progress != null && progress > 0) {
            holder.progressBar.visibility = View.VISIBLE
            holder.progressBar.progress = progress.coerceIn(0, 100)
        } else {
            holder.progressBar.visibility = View.GONE
        }

        holder.itemView.setOnFocusChangeListener { v, hasFocus ->
            v.animate()
                .scaleX(if (hasFocus) 1.08f else 1.0f)
                .scaleY(if (hasFocus) 1.08f else 1.0f)
                .setDuration(130)
                .start()
            v.elevation = if (hasFocus) 12f else 0f
            if (hasFocus) onItemFocused(item)
        }

        holder.itemView.setOnClickListener { onItemClicked(item) }
    }

    override fun getItemCount(): Int = items.size

    class PosterVH(view: View) : RecyclerView.ViewHolder(view) {
        val poster: ImageView = view.findViewById(R.id.iv_poster)
        val progressBar: ProgressBar = view.findViewById(R.id.pb_watch_progress)
    }
}

class HomeRowsAdapter(
    private val rows: List<HomeRow>,
    private val loadImage: (ImageView, String) -> Unit,
    private val onItemFocused: (HomePosterItem) -> Unit,
    private val onItemClicked: (HomePosterItem) -> Unit
) : RecyclerView.Adapter<HomeRowsAdapter.RowVH>() {

    private val sharedPool = RecyclerView.RecycledViewPool()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_home_row, parent, false)
        return RowVH(view)
    }

    override fun onBindViewHolder(holder: RowVH, position: Int) {
        val row = rows[position]
        holder.title.text = row.title
        holder.recyclerView.setRecycledViewPool(sharedPool)
        holder.recyclerView.isNestedScrollingEnabled = false
        holder.recyclerView.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        holder.recyclerView.layoutManager =
            LinearLayoutManager(holder.itemView.context, LinearLayoutManager.HORIZONTAL, false)
        holder.recyclerView.adapter = HomePosterAdapter(
            items = row.limitedItems, // Máximo de 30 posters garantido
            loadImage = loadImage,
            onItemFocused = onItemFocused,
            onItemClicked = onItemClicked
        )
    }

    override fun getItemCount(): Int = rows.size

    class RowVH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.tv_row_title)
        val recyclerView: RecyclerView = view.findViewById(R.id.rv_posters)
    }
}
