package com.crystalplayer.tv.ui

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import com.crystalplayer.tv.R

/**
 * Crystal Player top navigation component.
 *
 * The visual hierarchy remains defined by view_crystal_top_bar.xml for
 * the non-Shell screens. CrystalShellActivity uses the separate glass layout
 * view_crystal_top_bar_glass.xml and binds its own navigation IDs.
 */
class CrystalTopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    init {
        LayoutInflater.from(context).inflate(R.layout.view_crystal_top_bar, this, true)
        clipChildren = false
        clipToPadding = false
    }
}
