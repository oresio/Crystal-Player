package com.nexusiptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.nexusiptv.data.MediaCardItem
import com.nexusiptv.theme.VortexColors
import com.nexusiptv.ui.components.VortexPosterCard

@Composable
fun SectionCatalogScreen(heroTitle: String, heroSubtitle: String, rowTitle: String, items: List<MediaCardItem>, onSelect: (MediaCardItem) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(VortexColors.ObsidianBase).padding(horizontal = 40.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(heroTitle, color = VortexColors.TextPrimary, style = MaterialTheme.typography.headlineLarge)
                Text(heroSubtitle, color = VortexColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(rowTitle, color = VortexColors.FocusCyan, style = MaterialTheme.typography.titleMedium)
                if (items.isEmpty()) {
                    Text("Configura as tuas credenciais Xtream Codes em Definições.", color = VortexColors.TextMuted)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(items) { item -> VortexPosterCard(item = item, onClick = { onSelect(item) }) }
                    }
                }
            }
        }
    }
}
