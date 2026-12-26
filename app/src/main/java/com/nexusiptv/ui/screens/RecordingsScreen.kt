package com.nexusiptv.ui.screens

import androidx.compose.runtime.Composable
import com.nexusiptv.data.MediaCardItem

@Composable
fun RecordingsScreen(items: List<MediaCardItem>, onSelect: (MediaCardItem) -> Unit) =
    SectionCatalogScreen("GRAVAÇÕES AUTOMÁTICAS", "Os teus canais gravados automaticamente", "GRAVADOS HOJE", items, onSelect)
