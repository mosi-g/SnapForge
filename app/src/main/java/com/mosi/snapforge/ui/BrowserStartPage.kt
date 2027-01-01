package com.mosi.snapforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.engine.BrowserSupport

@Composable
internal fun BrowserNavButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = description,
            tint = when {
                selected -> MaterialTheme.colorScheme.secondary
                enabled -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
        )
    }
}

private data class StartSite(
    val label: String,
    val url: String,
    val icon: ImageVector,
    val tile: Color,
    val onTile: Color,
)

/**
 * v7 browser home: pretty icon-tile menu in the app theme (light stays
 * light, dark stays dark), simple grid, FA/EN labels.
 */
@Composable
internal fun BrowserStartPage(onOpen: (String) -> Unit) {
    val strings = LocalStrings.current
    val sites = listOf(
        StartSite(strings.youtube, "https://m.youtube.com/", AppIcons.PlayArrow,
            Color(0xFFFF0000), Color.White),
        StartSite(strings.youtubeMusic, "https://music.youtube.com/", AppIcons.Music,
            Color(0xFF1A0507), Color(0xFFFFC53D)),
        StartSite(strings.soundcloud, "https://soundcloud.com/", AppIcons.Bolt,
            Color(0xFFFF5500), Color.White),
        StartSite(strings.dailymotion, "https://www.dailymotion.com/", AppIcons.Video,
            Color(0xFF0A0A0A), Color.White),
        StartSite(strings.google, "https://www.google.com/", AppIcons.Search,
            Color(0xFF4285F4), Color.White),
        StartSite(strings.browser, BrowserSupport.YOUTUBE_URL, AppIcons.Globe,
            Color(0xFFC40014), Color.White),
    )
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 12.dp,
                        bottomEnd = 28.dp, bottomStart = 12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        strings.startTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        strings.startSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            sites.chunked(2).forEach { rowSites ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowSites.forEach { site ->
                        Surface(
                            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 10.dp,
                                bottomEnd = 22.dp, bottomStart = 10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpen(site.url) },
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 18.dp, horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(site.tile),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        site.icon,
                                        contentDescription = site.label,
                                        tint = site.onTile,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    site.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (rowSites.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                strings.startHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
