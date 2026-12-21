package com.crystalplayer.tv.ui

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import com.crystalplayer.tv.R

class CrystalTopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    enum class Tab { INICIO, TV, FILMES, SERIES }

    private val pillContainer: LinearLayout
    private val navInicio: LinearLayout
    private val navTv: LinearLayout
    private val navFilmes: LinearLayout
    private val navSeries: LinearLayout
    private val btnSearch: ImageButton
    private val btnProfile: ImageButton

    private var selectedTab: Tab = Tab.INICIO
    private var onTabSelected: ((Tab) -> Unit)? = null
    private var onSearchClick: (() -> Unit)? = null
    private var onProfileClick: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_crystal_top_bar, this, true)

        pillContainer = findViewById(R.id.pill_container)
        navInicio = findViewById(R.id.nav_inicio)
        navTv = findViewById(R.id.nav_tv)
        navFilmes = findViewById(R.id.nav_filmes)
        navSeries = findViewById(R.id.nav_series)
        btnSearch = findViewById(R.id.btn_search)
        btnProfile = findViewById(R.id.btn_profile)

        setupTab(navInicio, Tab.INICIO)
        setupTab(navTv, Tab.TV)
        setupTab(navFilmes, Tab.FILMES)
        setupTab(navSeries, Tab.SERIES)

        btnSearch.setOnClickListener { onSearchClick?.invoke() }
        btnProfile.setOnClickListener { onProfileClick?.invoke() }

        // Desativa toque de forma explícita em toda a barra
        isClickable = false
        isFocusableInTouchMode = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS

        applyTranslucentBackdropFallback()
    }

    // Bloqueia eventos táteis; a navegação continua disponível pelo D-Pad.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = false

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

    /**
     * Aplica blur apenas numa camada de fundo dedicada (nunca ao texto/ícones),
     * caso passes um backdropView do ecrã atual. Em API < 31 ou Fire OS sem suporte,
     * mantém o vidro escuro translúcido do drawable.
     */
    fun applyBackdropBlur(backdropTarget: View?, radius: Float = 24f) {
        if (backdropTarget == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropTarget.setRenderEffect(
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
            )
        }
    }

    private fun applyTranslucentBackdropFallback() {
        // Mantém transparência real para encaixar sobre o conteúdo de baixo
        setBackgroundColor(0x00000000)
        pillContainer.alpha = 0.96f
    }

    private fun setupTab(view: LinearLayout, tab: Tab) {
        view.setOnClickListener {
            setSelectedTab(tab)
            onTabSelected?.invoke(tab)
        }
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate()
                .scaleX(if (hasFocus) 1.05f else 1.0f)
                .scaleY(if (hasFocus) 1.05f else 1.0f)
                .setDuration(120)
                .start()
            if (hasFocus) {
                setSelectedTab(tab)
            }
        }
    }

    private fun updateVisualState() {
        val tabs = listOf(
            Tab.INICIO to navInicio,
            Tab.TV to navTv,
            Tab.FILMES to navFilmes,
            Tab.SERIES to navSeries
        )
        tabs.forEach { (tab, view) ->
            val active = tab == selectedTab
            view.setBackgroundResource(
                if (active) R.drawable.bg_nav_item_active else android.R.color.transparent
            )
            setTintRecursive(view, if (active) 0xFFFFFFFF.toInt() else 0xFFDCE8F5.toInt())
        }
    }

    private fun setTintRecursive(group: ViewGroup, color: Int) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is android.widget.ImageView) {
                child.setColorFilter(color)
            } else if (child is android.widget.TextView) {
                child.setTextColor(color)
            } else if (child is ViewGroup) {
                setTintRecursive(child, color)
            }
        }
    }
}
