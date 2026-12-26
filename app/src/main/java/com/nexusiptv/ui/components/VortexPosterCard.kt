package com.nexusiptv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@Composable
fun VortexPosterCard(
    item: MediaCardItem,
    onFocus: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(260.dp)
            .aspectRatio(16f / 9f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = VortexColors.CardSurface,
            focusedContainerColor = VortexColors.CardSurface
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.5.dp, VortexColors.FocusCyan),
                shape = RoundedCornerShape(10.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (item.isLive) {
                // Cartão de canal: fundo escuro + logo do canal centrado + badge AO VIVO
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VortexColors.CardSurface),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.backdropUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.backdropUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight(0.58f)
                        )
                    } else {
                        Text(
                            text = item.title.uppercase(),
                            color = VortexColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                // Filme / Série / Catch-up: poster landscape TMDB + clearlogo queimado na base
                if (item.backdropUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.backdropUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(VortexColors.CardSurface)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    VortexColors.ObsidianBase.copy(alpha = 0.88f)
                                ),
                                startY = 70f
                            )
                        )
                )

                if (!item.clearLogoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.clearLogoUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                            .height(34.dp)
                    )
                } else {
                    Text(
                        text = item.title.uppercase(),
                        color = VortexColors.TextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                    )
                }
            }

            item.badge?.let { badge ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(
                            if (item.isLive) VortexColors.LiveAlert else VortexColors.CardSurface.copy(alpha = 0.92f),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        color = if (item.isLive) VortexColors.ObsidianBase else VortexColors.TextPrimary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
