package com.nexusiptv.ui.screens

import androidx.compose.runtime.Composable
import com.nexusiptv.data.MediaCardItem

@Composable
fun LiveTvScreen(items: List<MediaCardItem>, onSelect: (MediaCardItem) -> Unit) =
    SectionCatalogScreen("LIVE TV", "Canais em direto com zapping rápido", "CANAIS DISPONÍVEIS", items, onSelect)
