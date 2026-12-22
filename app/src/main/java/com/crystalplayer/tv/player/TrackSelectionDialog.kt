package com.crystalplayer.tv.player

import android.content.Context
import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.crystalplayer.tv.R

class TrackSelectionDialog(
    private val context: Context,
    private val player: ExoPlayer,
    private val trackSelector: DefaultTrackSelector
) {
    private var activeDialog: AlertDialog? = null

    fun show() {
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setBackgroundResource(R.drawable.bg_crystal_open_mask_button)
            clipChildren = false
            clipToPadding = false
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(content)
        }
        addSection(content, "Áudio", C.TRACK_TYPE_AUDIO, includeOff = false)
        addSection(content, "Legendas", C.TRACK_TYPE_TEXT, includeOff = true)

        val dialog = AlertDialog.Builder(context)
            .setView(scroll)
            .setNegativeButton("Fechar", null)
            .create()
        activeDialog = dialog
        val returnFocus = (context as? Activity)?.currentFocus
        dialog.setOnDismissListener {
            activeDialog = null
            returnFocus?.post { if (returnFocus.isShown) returnFocus.requestFocus() }
        }
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout(dp(760), (context.resources.displayMetrics.heightPixels * 0.82f).toInt())
            firstFocusable(content)?.requestFocus()
        }
        dialog.show()
    }

    private fun addSection(parent: LinearLayout, heading: String, type: Int, includeOff: Boolean) {
        parent.addView(TextView(context).apply {
            text = heading
            setTextColor(context.getColor(R.color.crystal_accent))
            textSize = 17f
            setPadding(0, dp(12), 0, dp(8))
        })
        val groups = player.currentTracks.groups.filter { it.type == type && it.isSupported }
        if (includeOff) {
            addOption(parent, "Desativar legendas", false) {
                trackSelector.parameters = trackSelector.buildUponParameters()
                    .clearOverridesOfType(type)
                    .setTrackTypeDisabled(type, true)
                    .build()
            }
        }
        if (groups.isEmpty()) {
            parent.addView(TextView(context).apply {
                text = if (type == C.TRACK_TYPE_AUDIO) "Nenhuma faixa de áudio disponível." else "Nenhuma legenda disponível."
                setTextColor(context.getColor(R.color.crystal_text_secondary))
                textSize = 13f
                setPadding(0, dp(6), 0, dp(8))
            })
        }
        groups.forEachIndexed { index, group ->
            val format = group.getTrackFormat(0)
            val language = format.language?.takeIf { it.isNotBlank() } ?: "und"
            val label = format.label?.takeIf { it.isNotBlank() }
                ?: "${index + 1} · $language" + (format.sampleMimeType?.let { " · $it" } ?: "")
            addOption(parent, label, group.isSelected) {
                trackSelector.parameters = trackSelector.buildUponParameters()
                    .setTrackTypeDisabled(type, false)
                    .clearOverridesOfType(type)
                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, 0))
                    .build()
            }
        }
    }

    private fun addOption(parent: LinearLayout, label: String, selected: Boolean, action: () -> Unit) {
        val option = TextView(context).apply {
            text = if (selected) "●  $label" else label
            setTextColor(context.getColorStateList(R.color.selector_bar_text_crystal))
            setBackgroundResource(R.drawable.bg_bar_nav_item_crystal)
            textSize = 14f
            isFocusable = true
            isFocusableInTouchMode = false
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.03f else 1f)
                    .scaleY(if (focused) 1.03f else 1f).setDuration(110L).start()
            }
            setOnClickListener {
                action()
                activeDialog?.dismiss()
            }
        }
        parent.addView(option, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(7) })
    }

    private fun firstFocusable(view: View): View? {
        if (view.isFocusable && view.visibility == View.VISIBLE) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                firstFocusable(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
