package com.crystalplayer.tv.ui.series

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.XtreamResult
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamEpisode
import com.crystalplayer.tv.data.xtream.XtreamSeason
import com.crystalplayer.tv.data.xtream.XtreamSeriesDetail
import com.crystalplayer.tv.data.xtream.XtreamSeriesInfoSource
import com.crystalplayer.tv.ui.player.CrystalPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class SeriesDetailsActivity : AppCompatActivity() {
    private val source = XtreamSeriesInfoSource()
    private lateinit var titleView: TextView
    private lateinit var overviewView: TextView
    private lateinit var stateView: TextView
    private lateinit var retryButton: Button
    private lateinit var seasonsView: RecyclerView
    private lateinit var episodesView: RecyclerView
    private var detail: XtreamSeriesDetail? = null
    private var selectedSeason: Int? = null
    private var seriesId = ""
    private var fallbackTitle = ""
    private var fallbackBackdrop: String? = null
    private var fallbackPoster: String? = null
    private val prefs by lazy { getSharedPreferences("crystal_series_resume", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_series_details)
        seriesId = intent.getStringExtra(EXTRA_SERIES_ID).orEmpty()
        fallbackTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        fallbackBackdrop = intent.getStringExtra(EXTRA_BACKDROP)
        fallbackPoster = intent.getStringExtra(EXTRA_POSTER)
        titleView = findViewById(R.id.tvSeriesTitle)
        overviewView = findViewById(R.id.tvSeriesOverview)
        stateView = findViewById(R.id.tvSeriesState)
        retryButton = findViewById(R.id.btnRetrySeries)
        seasonsView = findViewById(R.id.rvSeasons)
        episodesView = findViewById(R.id.rvEpisodes)
        seasonsView.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        episodesView.layoutManager = LinearLayoutManager(this)
        retryButton.setOnClickListener { loadSeries() }
        loadSeries()
    }

    private fun loadSeries() {
        val creds = XtreamCredentialsStore(this).load()
        if (creds == null || seriesId.isBlank()) {
            showError("Credenciais Xtream ou identificador da série indisponíveis.")
            return
        }
        showState("A carregar temporadas e episódios…", loading = true)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                source.fetchSeriesInfo(creds, seriesId, fallbackTitle, fallbackBackdrop, fallbackPoster)
            }
            when (result) {
                is XtreamResult.Success -> render(result.data)
                XtreamResult.AuthError -> showError("A autenticação Xtream falhou ao carregar a série.")
                is XtreamResult.HttpError -> showError("Erro HTTP ${result.code}: ${result.message}")
                is XtreamResult.NetworkError -> showError(result.cause)
                is XtreamResult.ParseError -> showError(result.cause)
            }
        }
    }

    private fun render(value: XtreamSeriesDetail) {
        detail = value
        titleView.text = value.title
        overviewView.text = value.overview.orEmpty()
        showState("", loading = false)
        if (value.seasons.isEmpty()) {
            showError("Esta série não tem episódios disponíveis no painel Xtream.")
            return
        }
        val savedSeason = prefs.getInt("season_$seriesId", value.seasons.first().seasonNumber)
        val selected = value.seasons.firstOrNull { it.seasonNumber == savedSeason } ?: value.seasons.first()
        seasonsView.adapter = SeasonAdapter(value.seasons, selected.seasonNumber) { season ->
            selectedSeason = season.seasonNumber
            prefs.edit().putInt("season_$seriesId", season.seasonNumber).apply()
            renderEpisodes(season)
        }
        selectedSeason = selected.seasonNumber
        renderEpisodes(selected)
    }

    private fun renderEpisodes(season: XtreamSeason) {
        val savedEpisode = prefs.getString("episode_$seriesId", null)
        episodesView.adapter = EpisodeAdapter(season.episodes) { episode ->
            prefs.edit().putInt("season_$seriesId", episode.seasonNumber)
                .putString("episode_$seriesId", episode.id).apply()
            playEpisode(episode)
        }
        val resumeIndex = season.episodes.indexOfFirst { it.id == savedEpisode }
        if (resumeIndex >= 0) episodesView.scrollToPosition(resumeIndex)
        if (season.episodes.isEmpty()) showError("Não existem episódios nesta temporada.")
        else showState("", loading = false)
    }

    private fun playEpisode(episode: XtreamEpisode) {
        val series = detail ?: return
        val title = "${series.title} · T${episode.seasonNumber}E${episode.episodeNumber} - ${episode.title}"
        startActivity(Intent(this, CrystalPlayerActivity::class.java).apply {
            putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, false)
            putExtra(CrystalPlayerActivity.EXTRA_IS_SERIES, true)
            putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, episode.streamUrl)
            putExtra(CrystalPlayerActivity.EXTRA_TITLE, title)
            putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, "Temporada ${episode.seasonNumber} · Episódio ${episode.episodeNumber}")
            putExtra(CrystalPlayerActivity.EXTRA_CONTENT_ID, "series_${series.seriesId}_episode_${episode.id}")
            putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, episode.stillUrl ?: series.posterUrl)
        })
    }

    private fun showState(message: String, loading: Boolean) {
        stateView.text = message
        stateView.visibility = if (message.isBlank()) View.GONE else View.VISIBLE
        retryButton.visibility = if (!loading && message.isNotBlank()) View.VISIBLE else View.GONE
        retryButton.isEnabled = !loading
    }

    private fun showError(message: String) {
        showState(message, loading = false)
        if (detail == null) AlertDialog.Builder(this).setTitle("Séries").setMessage(message)
            .setPositiveButton("Repetir") { _, _ -> loadSeries() }
            .setNegativeButton("Fechar", null).show()
    }

    companion object {
        const val EXTRA_SERIES_ID = "extra_series_id"
        const val EXTRA_TITLE = "extra_series_title"
        const val EXTRA_BACKDROP = "extra_series_backdrop"
        const val EXTRA_POSTER = "extra_series_poster"
    }
}

private class SeasonAdapter(
    private val items: List<XtreamSeason>,
    private val selected: Int,
    private val onClick: (XtreamSeason) -> Unit
) : RecyclerView.Adapter<SeasonAdapter.Holder>() {
    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.tvSeason)
    }
    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_series_season, parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.label.text = item.name
        holder.label.setTextColor(if (item.seasonNumber == selected) 0xFF38BDF8.toInt() else 0xFFF8FAFC.toInt())
        holder.itemView.setOnClickListener { onClick(item) }
    }
    override fun getItemCount() = items.size
}

private class EpisodeAdapter(
    private val items: List<XtreamEpisode>,
    private val onClick: (XtreamEpisode) -> Unit
) : RecyclerView.Adapter<EpisodeAdapter.Holder>() {
    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.ivEpisodeStill)
        val title: TextView = view.findViewById(R.id.tvEpisodeTitle)
        val meta: TextView = view.findViewById(R.id.tvEpisodeMeta)
    }
    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_series_episode, parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val url = item.stillUrl
        holder.image.setTag(R.id.tag_poster_url, url)
        if (url.isNullOrBlank()) {
            Glide.with(holder.image).clear(holder.image)
            holder.image.setImageDrawable(null)
        } else {
            Glide.with(holder.image).load(url).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(R.drawable.bg_crystal_input).error(R.drawable.bg_crystal_input)
                .centerCrop().into(holder.image)
        }
        holder.title.text = "E${item.episodeNumber} · ${item.title}"
        holder.meta.text = listOfNotNull(item.durationText, item.overview).joinToString(" · ")
        holder.itemView.setOnClickListener { onClick(item) }
    }
    override fun onViewRecycled(holder: Holder) {
        Glide.with(holder.image).clear(holder.image)
        holder.image.setImageDrawable(null)
        holder.image.setTag(R.id.tag_poster_url, null)
        super.onViewRecycled(holder)
    }
    override fun getItemCount() = items.size
}
