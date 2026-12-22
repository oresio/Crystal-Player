package com.crystalplayer.tv.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.xtream.MediaCatalogItem

class LiveChannelAdapter(
    private val epgLookup: (MediaCatalogItem) -> ChannelEpgNowNext?,
    private val onSelected: (MediaCatalogItem) -> Unit
) : RecyclerView.Adapter<LiveChannelAdapter.ChannelViewHolder>() {
    private val items = mutableListOf<MediaCatalogItem>()
    private var selectedId: String? = null

    fun submit(items: List<MediaCatalogItem>, selectedId: String?) {
        this.items.clear()
        this.items.addAll(items)
        this.selectedId = selectedId
        notifyDataSetChanged()
    }

    fun select(id: String?) {
        selectedId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ChannelViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_crystal_live_channel, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) = holder.bind(items[position])

    inner class ChannelViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val title = view.findViewById<TextView>(R.id.tvLiveDrawerChannel)
        private val epg = view.findViewById<TextView>(R.id.tvLiveDrawerEpg)

        fun bind(item: MediaCatalogItem) {
            title.text = item.title
            val info = epgLookup(item)
            epg.text = listOfNotNull(
                info?.current?.title?.let { "Agora · $it" },
                info?.next?.title?.let { "A seguir · $it" }
            ).joinToString("\n").ifBlank { "Sem informação de EPG" }
            itemView.isSelected = item.id == selectedId
            itemView.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.035f else 1f)
                    .scaleY(if (focused) 1.035f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
            itemView.setOnClickListener { onSelected(item) }
        }
    }
}