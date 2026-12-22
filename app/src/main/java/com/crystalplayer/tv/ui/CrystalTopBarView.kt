package com.crystalplayer.tv.ui

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import com.crystalplayer.tv.R

class CrystalTopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    enum class Tab { INICIO, TV, FILMES, SERIES }

    private val navInicio: TextView
    private val navTv: TextView
    private val navFilmes: TextView
    private val navSeries: TextView
    private val btnSearch: ImageButton
    private val btnProfile: ImageButton
    private var selectedTab = Tab.INICIO
    private var onTabSelected: ((Tab) -> Unit)? = null
    private var onSearchClick: (() -> Unit)? = null
    private var onProfileClick: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_crystal_top_bar_overlay, this, true)
        navInicio = findViewById(R.id.navInicio)
        navTv = findViewById(R.id.navTv)
        navFilmes = findViewById(R.id.navFilmes)
        navSeries = findViewById(R.id.navSeries)
        btnSearch = findViewById(R.id.btnBarSearch)
        btnProfile = findViewById(R.id.btnBarProfile)
        setupTab(navInicio, Tab.INICIO)
        setupTab(navTv, Tab.TV)
        setupTab(navFilmes, Tab.FILMES)
        setupTab(navSeries, Tab.SERIES)
        btnSearch.setOnClickListener { onSearchClick?.invoke() }
        btnProfile.setOnClickListener { onProfileClick?.invoke() }
        elevation = dp(12).toFloat()
        updateVisualState()
    }

    fun bindCallbacks(
        onTabSelected: (Tab) -> Unit,
        onSearchClick: () -> Unit,
        onProfileClick: () -> Unit
    ) {
        this.onTabSelected = onTabSelected
        this.onSearchClick = onSearchClick
        this.onProfileClick = onProfileClick
    }

    fun setSelectedTab(tab: Tab) {
        selectedTab = tab
        updateVisualState()
    }

    fun applyBackdropBlur(backdropTarget: View?, radius: Float = 18f) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropTarget != null) {
            backdropTarget.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        }
    }

    private fun setupTab(view: TextView, tab: Tab) {
        view.setOnClickListener {
            setSelectedTab(tab)
            onTabSelected?.invoke(tab)
        }
        view.setOnFocusChangeListener { v, focused ->
            v.animate().scaleX(if (focused) 1.04f else 1f).scaleY(if (focused) 1.04f else 1f).setDuration(120).start()
        }
    }

    private fun updateVisualState() {
        listOf(
            Tab.INICIO to navInicio,
            Tab.TV to navTv,
            Tab.FILMES to navFilmes,
            Tab.SERIES to navSeries
        ).forEach { (tab, view) ->
            view.isSelected = tab == selectedTab
            view.setTextColor(if (tab == selectedTab) 0xFFFFFFFF.toInt() else 0xFFE2E8F0.toInt())
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}