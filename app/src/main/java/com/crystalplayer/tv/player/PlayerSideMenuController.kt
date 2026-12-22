package com.crystalplayer.tv.player

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

enum class PlayerMenuMode { AUDIO_SUBTITLES, PLAYBACK_SETTINGS }

data class TrackChoice(
    val id: String,
    val label: String,
    val isSubtitle: Boolean,
    val isOffOption: Boolean = false
)

class PlayerSideMenuController(
    private val drawer: View,
    private val tvTitle: TextView,
    private val tvSubtitle: TextView,
    private val rvItems: RecyclerView,
    private val confirmBar: View,
    private val btnConfirm: Button,
    private val btnCancel: Button,
    private val tvHint: TextView,
    private val onApplyAudioAndSubtitles: (audioId: String?, subtitleId: String?) -> Unit,
    private val onClose: () -> Unit
) {
    private var pendingAudioId: String? = null
    private var pendingSubtitleId: String? = null

    fun openAudioSubtitles(mediaTitle: String, currentAudioId: String?, currentSubtitleId: String?) {
        pendingAudioId = currentAudioId
        pendingSubtitleId = currentSubtitleId
        tvTitle.text = "Áudio e Legendas"
        tvSubtitle.text = mediaTitle
        confirmBar.visibility = View.VISIBLE
        tvHint.visibility = View.GONE
        showDrawer()
        btnConfirm.setOnClickListener {
            onApplyAudioAndSubtitles(pendingAudioId, pendingSubtitleId)
            close()
        }
        btnCancel.setOnClickListener { close() }
    }

    fun openPlaybackSettings(mediaTitle: String) {
        tvTitle.text = "Definições de Reprodução"
        tvSubtitle.text = "Ajustes e qualidade de vídeo · $mediaTitle"
        confirmBar.visibility = View.GONE
        tvHint.visibility = View.VISIBLE
        showDrawer()
    }

    fun setPendingTrack(choice: TrackChoice) {
        if (choice.isSubtitle) pendingSubtitleId = if (choice.isOffOption) null else choice.id
        else pendingAudioId = choice.id
    }

    fun close() {
        drawer.visibility = View.GONE
        rvItems.adapter = null
        onClose()
    }

    fun isOpen(): Boolean = drawer.visibility == View.VISIBLE

    private fun showDrawer() {
        drawer.visibility = View.VISIBLE
        drawer.bringToFront()
        rvItems.post { rvItems.requestFocus() }
    }
}