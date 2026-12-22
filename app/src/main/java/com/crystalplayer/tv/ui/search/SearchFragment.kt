package com.crystalplayer.tv.ui.search

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamLiveEpgSource
import com.crystalplayer.tv.data.xtream.XtreamLiveResult
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.home.SearchCatalogSession
import com.crystalplayer.tv.ui.player.CrystalPlayerActivity
import com.crystalplayer.tv.ui.series.SeriesDetailsActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {
    private lateinit var queryView: TextView
    private lateinit var countView: TextView
    private lateinit var resultsAdapter: SearchResultsAdapter
    private lateinit var movies: List<SearchableEntry>
    private lateinit var series: List<SearchableEntry>
    private lateinit var live: List<SearchableEntry>
    private var query = StringBuilder()
    private var filter = SearchFilterTab.ALL
    private var filterJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, state: Bundle?) {
        queryView = view.findViewById(R.id.tvSearchQuery)
        countView = view.findViewById(R.id.tvResultsCount)
        val keypad = view.findViewById<RecyclerView>(R.id.rvKeypad)
        keypad.layoutManager = GridLayoutManager(requireContext(), 10)
        keypad.adapter = SearchKeypadAdapter { action -> handleKey(action) }
        resultsAdapter = SearchResultsAdapter { openEntry(it) }
        view.findViewById<RecyclerView>(R.id.rvSearchResults).apply {
            layoutManager = GridLayoutManager(requireContext(), 3)
            adapter = resultsAdapter
            isNestedScrollingEnabled = false
        }
        bindFilters(view)
        view.findViewById<ImageButton>(R.id.btnClearInline).setOnClickListener { clearQuery() }
        val movieItems = SearchCatalogSession.movieItems()
        val seriesItems = SearchCatalogSession.seriesItems()
        movies = movieItems.map { SearchableEntry(it.id, it.title, it.year, SearchMediaType.MOVIE, it.posterUrl, it.streamUrl) }
        series = seriesItems.map { SearchableEntry(it.id, it.title, it.year, SearchMediaType.SERIES, it.posterUrl, null) }
        refreshLiveCatalog()
        scheduleFilter()
        keypad.requestFocus()
    }

    private fun refreshLiveCatalog() {
        val cached = LiveChannelsSession.channels.value
        if (cached.isNotEmpty()) {
            live = cached.map { SearchableEntry("live_" + it.id, it.name, null, SearchMediaType.LIVE_TV, it.logoUrl, it.streamUrl) }
            scheduleFilter()
            return
        }
        val credentials = XtreamCredentialsStore(requireContext()).load() ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { XtreamLiveEpgSource().fetchLiveStreams(credentials) }
            if (result is XtreamLiveResult.Success) {
                LiveChannelsSession.updateChannels(result.data)
                live = result.data.map { SearchableEntry("live_" + it.id, it.name, null, SearchMediaType.LIVE_TV, it.logoUrl, it.streamUrl) }
                scheduleFilter()
            }
        }
    }

    private fun bindFilters(root: View) {
        val buttons = listOf(
            R.id.filterAll to SearchFilterTab.ALL,
            R.id.filterMovies to SearchFilterTab.MOVIES,
            R.id.filterSeries to SearchFilterTab.SERIES,
            R.id.filterLive to SearchFilterTab.LIVE_TV
        )
        buttons.forEach { (id, tab) ->
            root.findViewById<Button>(id).apply {
                isSelected = tab == filter
                setOnClickListener { filter = tab; buttons.forEach { (otherId, otherTab) -> root.findViewById<Button>(otherId).isSelected = otherTab == filter }; scheduleFilter() }
            }
        }
    }

    private fun handleKey(action: String) {
        when (action) {
            "SPACE" -> query.append(' ')
            "DELETE" -> if (query.isNotEmpty()) query.deleteCharAt(query.length - 1)
            "CLEAR" -> query.clear()
            "SEARCH" -> scheduleFilter()
            else -> query.append(action)
        }
        queryView.text = query.toString()
        scheduleFilter()
    }

    private fun clearQuery() {
        query.clear()
        queryView.text = ""
        scheduleFilter()
    }

    private fun scheduleFilter() {
        filterJob?.cancel()
        filterJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(180L)
            val found = filterUserCatalog(movies, series, live, query.toString(), filter, 90)
            resultsAdapter.submit(found)
            countView.text = "${found.size} resultados"
        }
    }

    private fun openEntry(entry: SearchableEntry) {
        when (entry.type) {
            SearchMediaType.MOVIE -> {
                val movie = SearchCatalogSession.movieItems().firstOrNull { it.id == entry.id } ?: return
                val stream = movie.streamUrl?.takeIf { it.isNotBlank() } ?: return
                startActivity(Intent(requireContext(), CrystalPlayerActivity::class.java).apply {
                    putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, false)
                    putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, stream)
                    putExtra(CrystalPlayerActivity.EXTRA_TITLE, movie.title)
                    putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, movie.meta)
                    putExtra(CrystalPlayerActivity.EXTRA_CONTENT_ID, movie.id)
                    putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, movie.posterUrl)
                })
            }
            SearchMediaType.SERIES -> {
                val item = SearchCatalogSession.seriesItems().firstOrNull { it.id == entry.id } ?: return
                val id = item.id.removePrefix("xtream_series_")
                startActivity(Intent(requireContext(), SeriesDetailsActivity::class.java).apply {
                    putExtra(SeriesDetailsActivity.EXTRA_SERIES_ID, id)
                    putExtra(SeriesDetailsActivity.EXTRA_TITLE, item.title)
                    putExtra(SeriesDetailsActivity.EXTRA_BACKDROP, item.backdropUrl)
                    putExtra(SeriesDetailsActivity.EXTRA_POSTER, item.posterUrl)
                })
            }
            SearchMediaType.LIVE_TV -> {
                val channel = LiveChannelsSession.channels.value.firstOrNull { "live_${it.id}" == entry.id } ?: return
                startActivity(Intent(requireContext(), CrystalPlayerActivity::class.java).apply {
                    putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, true)
                    putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, channel.streamUrl)
                    putExtra(CrystalPlayerActivity.EXTRA_TITLE, channel.name)
                    putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, LiveChannelsSession.epgFor(channel.id)?.title.orEmpty())
                    putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, channel.logoUrl)
                })
            }
        }
    }

    override fun onDestroyView() {
        filterJob?.cancel()
        super.onDestroyView()
    }
}

private class SearchKeypadAdapter(private val onKey: (String) -> Unit) :
    RecyclerView.Adapter<SearchKeypadAdapter.Holder>() {
    private val keys = listOf("1","2","3","4","5","6","7","8","9","0",
        "Q","W","E","R","T","Y","U","I","O","P",
        "A","S","D","F","G","H","J","K","L",
        "Z","X","C","V","B","N","M",
        "SPACE","DELETE","CLEAR","SEARCH")
    class Holder(val button: Button) : RecyclerView.ViewHolder(button)
    override fun onCreateViewHolder(parent: ViewGroup, type: Int): Holder {
        val button = Button(parent.context).apply {
            isAllCaps = false
            textSize = 14f
            minHeight = 38
            minimumHeight = 38
            setPadding(2, 0, 2, 0)
            background = parent.context.getDrawable(R.drawable.bg_search_key)
            isFocusable = true
        }
        return Holder(button)
    }
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val key = keys[position]
        holder.button.text = when (key) { "SPACE" -> "ESPAÇO"; "DELETE" -> "⌫"; "CLEAR" -> "LIMPAR"; "SEARCH" -> "PESQUISAR"; else -> key }
        holder.button.setOnClickListener { onKey(key) }
    }
    override fun getItemCount() = keys.size
    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        val manager = recyclerView.layoutManager as? GridLayoutManager ?: return
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (position >= keys.size - 4) 2 else 1
        }
    }
}

private class SearchResultsAdapter(private val onClick: (SearchableEntry) -> Unit) :
    RecyclerView.Adapter<SearchResultsAdapter.Holder>() {
    private var items: List<SearchableEntry> = emptyList()
    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: android.widget.ImageView = view.findViewById(R.id.ivThumb)
        val title: TextView = view.findViewById(R.id.tvTitle)
        val meta: TextView = view.findViewById(R.id.tvMeta)
    }
    fun submit(items: List<SearchableEntry>) { this.items = items; notifyDataSetChanged() }
    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_search_result, parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.meta.text = when (item.type) {
            SearchMediaType.MOVIE -> listOfNotNull("FILME", item.year).joinToString(" · ")
            SearchMediaType.SERIES -> listOfNotNull("SÉRIE", item.year).joinToString(" · ")
            SearchMediaType.LIVE_TV -> "CANAL TV"
        }
        val url = item.imageUrl.orEmpty()
        holder.image.setTag(R.id.tag_poster_url, url)
        if (url.isBlank()) {
            Glide.with(holder.image).clear(holder.image)
            holder.image.setImageDrawable(null)
        } else {
            Glide.with(holder.image).load(url).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(R.drawable.bg_crystal_input).error(R.drawable.bg_crystal_input).centerCrop().into(holder.image)
        }
        holder.itemView.setOnClickListener { onClick(item) }
    }
    override fun onViewRecycled(holder: Holder) {
        Glide.with(holder.image).clear(holder.image)
        holder.image.setTag(R.id.tag_poster_url, null)
        super.onViewRecycled(holder)
    }
    override fun getItemCount() = items.size
}