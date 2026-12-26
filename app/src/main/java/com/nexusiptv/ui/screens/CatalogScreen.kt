package com.nexusiptv.ui.screens

import androidx.compose.runtime.Composable
import com.nexusiptv.data.MediaCardItem

@Composable
fun CatalogScreen(title: String, subtitle: String, rowTitle: String, items: List<MediaCardItem>, onSelect: (MediaCardItem) -> Unit) =
    SectionCatalogScreen(title, subtitle, rowTitle, items, onSelect)
