package com.nexusiptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.nexusiptv.data.MediaCardItem
import com.nexusiptv.theme.VortexColors
import com.nexusiptv.ui.components.VortexPosterCard

@Composable
fun SectionCatalogScreen(
    sectionTitle: String,
    sectionSubtitle: String,
    rowTitle: String,
    items: List<MediaCardItem>,
    showHeroPoster: Boolean,
    onSelect: (MediaCardItem) -> Unit
) {
    var featured by remember(items) { mutableStateOf(items.firstOrNull()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VortexColors.ObsidianBase),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                if (showHeroPoster && featured?.backdropUrl?.isNotBlank() == true) {
                    AsyncImage(
                        model = featured!!.backdropUrl,
                        contentDescription = featured!!.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Gradientes para fundir o banner com o topo e a base obsidiana
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    VortexColors.ObsidianBase.copy(alpha = 0.96f),
                                    VortexColors.ObsidianBase.copy(alpha = 0.55f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    VortexColors.ObsidianBase.copy(alpha = 0.85f),
                                    Color.Transparent,
                                    VortexColors.ObsidianBase
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 40.dp, vertical = 20.dp)
                        .fillMaxWidth(0.55f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showHeroPoster && featured != null) {
                        if (!featured!!.clearLogoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = featured!!.clearLogoUrl,
                                contentDescription = featured!!.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.height(52.dp)
                            )
                        } else {
                            Text(
                                text = featured!!.title.uppercase(),
                                color = VortexColors.TextPrimary,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = featured!!.subtitle ?: sectionSubtitle,
                            color = VortexColors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .background(VortexColors.CardSurface.copy(alpha = 0.9f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "▶ REPRODUZIR TRAILER AUTOMÁTICO • EM DESTAQUE",
                                color = VortexColors.FocusCyan,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    } else {
                        Text(
                            text = sectionTitle,
                            color = VortexColors.TextPrimary,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sectionSubtitle,
                            color = VortexColors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(rowTitle, color = VortexColors.FocusCyan, style = MaterialTheme.typography.titleMedium)
                if (items.isEmpty()) {
                    Text("Configura as tuas credenciais Xtream Codes em Definições.", color = VortexColors.TextMuted)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(items) { item ->
                            VortexPosterCard(
                                item = item,
                                onClick = { onSelect(item) },
                                modifier = Modifier.onFocusChanged { state ->
                                    if (state.isFocused) featured = item
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
