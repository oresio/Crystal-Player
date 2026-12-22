package com.crystalplayer.tv.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.crystalplayer.tv.BuildConfig
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.data.xtream.XtreamAccountStatusSource
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamLiveEpgSource
import com.crystalplayer.tv.data.xtream.XtreamLiveResult
import com.crystalplayer.tv.home.SearchCatalogSession
import com.crystalplayer.tv.ui.setup.XtreamSetupActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SettingsFragment : Fragment() {
    private var section = SettingsSection.ACCOUNT
    private lateinit var user: TextView
    private lateinit var meta: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var options: OptionsAdapter
    private var status = "A verificar"
    private var expiry = "—"
    private var cacheText = "A calcular"
    private val prefs by lazy { requireContext().getSharedPreferences("crystal_settings", 0) }
    private val epgSource = XtreamLiveEpgSource()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, state: Bundle?) {
        user = view.findViewById(R.id.tvAccountUser)
        meta = view.findViewById(R.id.tvAccountMeta)
        title = view.findViewById(R.id.tvDetailTitle)
        subtitle = view.findViewById(R.id.tvDetailSubtitle)
        view.findViewById<Button>(R.id.btnSwitchAccount).setOnClickListener {
            startActivity(Intent(requireContext(), XtreamSetupActivity::class.java))
        }
        view.findViewById<RecyclerView>(R.id.rvSettingsCategories).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = CategoryAdapter { showSection(it) }
        }
        options = OptionsAdapter { handle(it) }
        view.findViewById<RecyclerView>(R.id.rvSettingsOptions).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = options
        }
        refreshAccount()
        refreshCacheSize()
        showSection(section)
    }

    private fun showSection(value: SettingsSection) {
        section = value
        val c = XtreamCredentialsStore(requireContext()).load()
        val host = c?.serverUrl?.removePrefix("https://")?.removePrefix("http://") ?: "—"
        title.text = when (value) {
            SettingsSection.ACCOUNT -> "Conta e Subscrição"
            SettingsSection.PLAYBACK -> "Reprodução e Vídeo"
            SettingsSection.AUDIO_SUBTITLES -> "Áudio e Legendas"
            SettingsSection.METADATA_EPG -> "Metadados e EPG"
            SettingsSection.NETWORK_STORAGE -> "Rede e Armazenamento"
            SettingsSection.ABOUT -> "Acerca da App"
        }
        subtitle.text = "Crystal Player · Preferências da sessão atual"
        val rows = optionsForSection(value, c?.username ?: "—", host, "$status · Validade: $expiry", cacheText, BuildConfig.VERSION_NAME, BuildConfig.FLAVOR.ifBlank { "androidtv" })
        options.submit(rows.map { row ->
            val display = when (row.id) {
                "resize" -> prefs.getString("resize", "Fit") ?: "Fit"
                "buffer_live" -> prefs.getString("buffer_live", "Moderado") ?: "Moderado"
                "resume" -> if (prefs.getBoolean("resume", true)) "Ativo" else "Desativado"
                else -> row.valueText
            }
            row.copy(valueText = display)
        })
    }

    private fun refreshAccount() {
        val c = XtreamCredentialsStore(requireContext()).load() ?: run {
            user.text = "Sem conta Xtream"; meta.text = "Configura uma conta"; status = "Sem sessão"; expiry = "—"; showSection(section); return
        }
        user.text = c.username
        meta.text = c.serverUrl
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { XtreamAccountStatusSource().fetch(c) } }
            result.onSuccess {
                status = it.status; expiry = it.expiry
                meta.text = c.serverUrl + " · " + it.status + " · " + it.expiry
                showSection(section)
            }.onFailure { status = "Não verificada"; expiry = "—"; showSection(section) }
        }
    }

    private fun handle(row: SettingOptionRow) {
        when (row.id) {
            "refresh_auth" -> refreshAccount()
            "logout" -> confirmLogout()
            "resize" -> choose("Modo de Ecrã", "resize", listOf("Fit", "Fill", "Zoom"))
            "buffer_live" -> choose("Buffer Live TV", "buffer_live", listOf("Curto", "Moderado", "Longo"))
            "audio_lang" -> choose("Áudio Preferido", "audio_lang", listOf("Idioma do dispositivo", "Português", "Inglês"))
            "sub_lang" -> choose("Legendas Preferidas", "sub_lang", listOf("Idioma do dispositivo", "Português", "Inglês"))
            "epg_cache" -> choose("Cache EPG", "epg_cache", listOf("1 min", "5 min", "15 min"))
            "resume", "sub_enabled", "tmdb_enrich" -> {
                val v = !prefs.getBoolean(row.id, true); prefs.edit().putBoolean(row.id, v).apply()
                message(row.title + ": " + if (v) "Ativo" else "Desativado"); showSection(section)
            }
            "reload_epg" -> forceEpg()
            "reload_catalog" -> { SearchCatalogSession.clear(); message("Cache de catálogo limpa. Será recarregada ao entrar no ecrã principal.") }
            "clear_cache" -> clearCache()
            "test_conn" -> testConnection()
            "cache_size" -> refreshCacheSize()
        }
    }

    private fun choose(title: String, key: String, values: List<String>) {
        val current = prefs.getString(key, values[0])
        AlertDialog.Builder(requireContext()).setTitle(title).setSingleChoiceItems(values.toTypedArray(), values.indexOf(current).coerceAtLeast(0)) { d, i ->
            prefs.edit().putString(key, values[i]).apply(); d.dismiss(); showSection(section)
        }.setNegativeButton("Cancelar", null).show()
    }

    private fun forceEpg() {
        val c = XtreamCredentialsStore(requireContext()).load() ?: return message("Sem conta Xtream.")
        val channel = LiveChannelsSession.channels.value.firstOrNull() ?: return message("Ainda não há canais carregados.")
        viewLifecycleOwner.lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { epgSource.fetchShortEpg(c, channel.id, true) }
            if (r is XtreamLiveResult.Success) LiveChannelsSession.updateEpg(channel.id, r.data)
            message(if (r is XtreamLiveResult.Success) "EPG atualizado para " + channel.name else "Falha ao atualizar EPG.")
        }
    }

    private fun testConnection() {
        val c = XtreamCredentialsStore(requireContext()).load() ?: return message("Sem conta Xtream.")
        viewLifecycleOwner.lifecycleScope.launch {
            val start = System.currentTimeMillis()
            val r = withContext(Dispatchers.IO) { runCatching { XtreamAccountStatusSource().fetch(c) } }
            val elapsed = System.currentTimeMillis() - start
            message(r.fold({ "Servidor: " + it.status + " · " + elapsed + " ms" }, { "Falha: " + (it.message ?: "erro de rede") }))
        }
    }

    private fun refreshCacheSize() {
        viewLifecycleOwner.lifecycleScope.launch {
            val size = withContext(Dispatchers.IO) { dirSize(requireContext().cacheDir) + dirSize(requireContext().externalCacheDir) }
            cacheText = bytes(size); if (::options.isInitialized) showSection(section)
        }
    }

    private fun clearCache() {
        AlertDialog.Builder(requireContext()).setTitle("Limpar Cache")
            .setMessage("Apaga ficheiros temporários e imagens. Mantém credenciais e histórico de reprodução.")
            .setNegativeButton("Cancelar", null).setPositiveButton("Limpar") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { Glide.get(requireContext()).clearDiskCache(); requireContext().cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                    Glide.get(requireContext()).clearMemory(); SearchCatalogSession.clear(); epgSource.clearEpgCache()
                    cacheText = "0 B"; showSection(section); message("Cache temporária limpa. Credenciais mantidas.")
                }
            }.show()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(requireContext()).setTitle("Terminar Sessão")
            .setMessage("Remove credenciais Xtream, catálogo em memória e histórico de reprodução.")
            .setNegativeButton("Cancelar", null).setPositiveButton("Terminar") { _, _ ->
                XtreamCredentialsStore(requireContext()).clear(); SearchCatalogSession.clear()
                WatchProgressStore(requireContext()).clear(); com.crystalplayer.tv.player.PlaybackPrefsStore(requireContext()).clearAllResumePositions(); prefs.edit().clear().apply()
                startActivity(Intent(requireContext(), com.crystalplayer.tv.ui.splash.SplashActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK })
                requireActivity().finish()
            }.show()
    }

    private fun message(text: String) { if (isAdded) AlertDialog.Builder(requireContext()).setMessage(text).setPositiveButton("OK", null).show() }
    override fun onResume() { super.onResume(); if (::user.isInitialized) refreshAccount() }
    private fun dirSize(file: File?): Long = if (file == null || !file.exists()) 0L else if (file.isFile) file.length() else file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    private fun bytes(n: Long) = if (n < 1048576) "%.1f KB".format(n / 1024.0) else "%.1f MB".format(n / 1048576.0)
}

private class CategoryAdapter(val click: (SettingsSection) -> Unit) : RecyclerView.Adapter<CategoryAdapter.Holder>() {
    private val data = SettingsSection.values().toList(); private var selected = SettingsSection.ACCOUNT
    class Holder(v: View) : RecyclerView.ViewHolder(v) { val label: TextView = v.findViewById(R.id.tvCategoryName) }
    fun setSelected(s: SettingsSection) { selected = s; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = Holder(LayoutInflater.from(p.context).inflate(R.layout.item_settings_category, p, false))
    override fun onBindViewHolder(h: Holder, i: Int) {
        val s = data[i]; h.label.text = when(s) { SettingsSection.ACCOUNT -> "Conta e Subscrição"; SettingsSection.PLAYBACK -> "Reprodução e Vídeo"; SettingsSection.AUDIO_SUBTITLES -> "Áudio e Legendas"; SettingsSection.METADATA_EPG -> "Metadados e EPG"; SettingsSection.NETWORK_STORAGE -> "Rede e Armazenamento"; SettingsSection.ABOUT -> "Acerca da App" }
        h.itemView.isSelected = s == selected; h.itemView.setOnClickListener { selected = s; notifyDataSetChanged(); click(s) }
    }
    override fun getItemCount() = data.size
}

private class OptionsAdapter(val click: (SettingOptionRow) -> Unit) : RecyclerView.Adapter<OptionsAdapter.Holder>() {
    private var data = emptyList<SettingOptionRow>()
    class Holder(v: View) : RecyclerView.ViewHolder(v) { val title: TextView = v.findViewById(R.id.tvOptionTitle); val value: TextView = v.findViewById(R.id.tvOptionValue); val action: TextView = v.findViewById(R.id.tvOptionAction) }
    fun submit(rows: List<SettingOptionRow>) { data = rows; notifyDataSetChanged() }
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = Holder(LayoutInflater.from(p.context).inflate(R.layout.item_settings_option, p, false))
    override fun onBindViewHolder(h: Holder, i: Int) { val r = data[i]; h.title.text = r.title; h.value.text = r.valueText; h.itemView.setBackgroundResource(if (r.isDestructive) R.drawable.bg_settings_danger_row else R.drawable.bg_settings_detail_row); h.action.visibility = if (r.isActionable) View.VISIBLE else View.GONE; h.action.setTextColor(if (r.isDestructive) 0xFFF87171.toInt() else 0xFF38BDF8.toInt()); h.itemView.isFocusable = r.isActionable; h.itemView.isClickable = r.isActionable; h.itemView.setOnClickListener { if (r.isActionable) click(r) } }
    override fun getItemCount() = data.size
}