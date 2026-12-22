package com.crystalplayer.tv.ui.shell

import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.ui.catalog.MediaTrayAdapter
import com.crystalplayer.tv.xtream.MediaCatalogItem

enum class ShellTab { HOME, LIVE, VOD, SERIES }

enum class CategoryStatus { IDLE, LOADING, LOADED, EMPTY, ERROR }

data class CategoryBucket(
    val items: List<MediaCatalogItem> = emptyList(),
    val status: CategoryStatus = CategoryStatus.IDLE,
    val lastError: String? = null,
    val isStale: Boolean = false
)

data class ShellSection(
    val title: String,
    val bucket: CategoryBucket
)

class ShellSectionAdapter(
    private val sharedPool: RecyclerView.RecycledViewPool,
    private val onItemFocused: (MediaCatalogItem) -> Unit,
    private val onItemPlay: (MediaCatalogItem) -> Unit,
    private val epgLookup: (MediaCatalogItem) -> ChannelEpgNowNext?,
    private val onRetry: () -> Unit,
    private val onBoundaryFocus: (Int) -> Unit
) : RecyclerView.Adapter<ShellSectionAdapter.SectionVH>() {

    private val sections = mutableListOf<ShellSection>()
    private val activeAdapters = linkedSetOf<MediaTrayAdapter>()
    private var outerRecycler: RecyclerView? = null

    init {
        setHasStableIds(false)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        outerRecycler = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        if (outerRecycler === recyclerView) outerRecycler = null
    }

    fun submitSections(next: List<ShellSection>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = sections.size
            override fun getNewListSize() = next.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
                sections[oldItemPosition].title == next[newItemPosition].title
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
                sections[oldItemPosition] == next[newItemPosition]
        })
        sections.clear()
        sections.addAll(next)
        diff.dispatchUpdatesTo(this)
    }

    fun focusFirstAvailableItem() {
        val target = sections.indexOfFirst { it.bucket.items.isNotEmpty() }
        if (target >= 0) {
            focusSection(target, View.FOCUS_DOWN)
        } else {
            val parent = outerRecycler ?: return
            parent.scrollToPosition(0)
            parent.post {
                (parent.findViewHolderForAdapterPosition(0) as? SectionVH)?.status?.requestFocus()
            }
        }
    }

    private fun moveVertical(fromPosition: Int, direction: Int): Boolean {
        if (fromPosition == RecyclerView.NO_POSITION) {
            onBoundaryFocus(direction)
            return true
        }
        val step = if (direction == View.FOCUS_DOWN) 1 else -1
        var target = fromPosition + step
        while (target in sections.indices) {
            if (sections[target].bucket.items.isNotEmpty()) {
                focusSection(target, direction)
                return true
            }
            target += step
        }
        onBoundaryFocus(direction)
        return true
    }

    private fun focusSection(position: Int, direction: Int) {
        val parent = outerRecycler ?: return
        parent.scrollToPosition(position)
        parent.post {
            val holder = parent.findViewHolderForAdapterPosition(position) as? SectionVH ?: return@post
            val targetPosition = if (direction == View.FOCUS_DOWN) 0 else holder.cards.adapter?.itemCount?.minus(1) ?: 0
            holder.cards.scrollToPosition(targetPosition)
            holder.cards.post {
                holder.cards.findViewHolderForAdapterPosition(targetPosition)?.itemView?.requestFocus()
            }
        }
    }

    fun refreshEpg() {
        activeAdapters.toList().forEach { it.refreshEpg() }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionVH {
        val context = parent.context
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clipChildren = false
            clipToPadding = false
            setPadding(0, 0, 0, dp(context, 14))
        }
        val heading = TextView(context).apply {
            setTextColor(context.getColor(R.color.crystal_text_primary))
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(context, 4), dp(context, 8), 0, dp(context, 6))
            isFocusable = false
        }
        val status = TextView(context).apply {
            setTextColor(context.getColor(R.color.crystal_text_secondary))
            textSize = 13f
            setPadding(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 8))
            visibility = View.GONE
            isFocusable = true
            isClickable = true
            setOnClickListener { onRetry() }
            setOnFocusChangeListener { view, focused -> view.alpha = if (focused) 1f else 0.82f }
        }
        val cards = RecyclerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 150)
            )
            layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
            setRecycledViewPool(sharedPool)
            clipChildren = false
            clipToPadding = false
            itemAnimator = null
            setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 10))
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        root.addView(heading)
        root.addView(status)
        root.addView(cards)
        return SectionVH(root, heading, status, cards)
    }

    override fun onBindViewHolder(holder: SectionVH, position: Int) {
        holder.bind(sections[position])
    }

    override fun onViewRecycled(holder: SectionVH) {
        holder.cards.stopScroll()
        holder.cards.clearFocus()
        holder.cards.adapter = null
        holder.status.setOnKeyListener(null)
        holder.status.setOnFocusChangeListener(null)
        holder.status.setOnClickListener(null)
        holder.status.isFocusable = false
        holder.status.isClickable = false
        holder.boundAdapter?.let(activeAdapters::remove)
        holder.boundAdapter = null
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = sections.size

    inner class SectionVH(
        root: View,
        val heading: TextView,
        val status: TextView,
        val cards: RecyclerView
    ) : RecyclerView.ViewHolder(root) {
        var boundAdapter: MediaTrayAdapter? = null

        fun bind(section: ShellSection) {
            heading.text = section.title
            val bucket = section.bucket
            val statusText = when (bucket.status) {
                CategoryStatus.IDLE -> if (bucket.items.isEmpty()) "À espera de catálogo." else ""
                CategoryStatus.LOADING -> if (bucket.isStale) "A atualizar · a mostrar os últimos dados disponíveis." else "A carregar..."
                CategoryStatus.LOADED -> ""
                CategoryStatus.EMPTY -> if (bucket.isStale) "A atualização não devolveu resultados · a mostrar dados anteriores." else "Sem conteúdos disponíveis nesta categoria."
                CategoryStatus.ERROR -> (bucket.lastError ?: "Não foi possível carregar esta categoria.") +
                    if (bucket.isStale) " · A mostrar dados anteriores." else ""
            }
            status.text = statusText
            status.visibility = if (statusText.isBlank()) View.GONE else View.VISIBLE
            status.isFocusable = statusText.isNotBlank() || bucket.items.isEmpty()
            status.isClickable = status.isFocusable
            status.setOnClickListener { onRetry() }
            status.setOnFocusChangeListener { view, focused ->
                view.alpha = if (focused) 1f else 0.82f
            }
            status.setOnKeyListener { _, keyCode, event ->
                if (event.action != android.view.KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val direction = when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                    else -> return@setOnKeyListener false
                }
                moveVertical(bindingAdapterPosition, direction)
            }
            val adapter = boundAdapter ?: MediaTrayAdapter(
                onItemFocused,
                onItemPlay,
                epgLookup,
                onVerticalMove = { _, direction -> moveVertical(bindingAdapterPosition, direction) }
            ).also {
                boundAdapter = it
                activeAdapters += it
            }
            if (cards.adapter !== adapter) cards.adapter = adapter
            adapter.submitList(bucket.items)
            cards.visibility = if (bucket.items.isEmpty()) View.GONE else View.VISIBLE
            if (bucket.items.isEmpty()) {
                status.isFocusable = true
                status.isClickable = true
            }
        }
    }

    companion object {
        private fun dp(viewContext: android.content.Context, value: Int): Int =
            (value * viewContext.resources.displayMetrics.density).toInt()
    }
}
