package com.mosi.snapforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun HeroWallpaper(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier.clip(
            RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
        ),
    ) {
        WallTile(
            AppIcons.Video, Color(0xFF3D060D), Color(0xFFFF5A4D),
            Modifier.align(Alignment.TopStart).offset(x = 18.dp, y = 6.dp).size(78.dp), -12f,
        )
        WallTile(
            AppIcons.Music, Color(0xFF2E1F05), Color(0xFFFFC53D),
            Modifier.align(Alignment.TopCenter).offset(x = (-36).dp, y = 20.dp).size(84.dp), 8f,
        )
        WallTile(
            AppIcons.Share, Color(0xFF331A05), Color(0xFFFF7A1A),
            Modifier.align(Alignment.TopEnd).offset(x = (-16).dp, y = 2.dp).size(76.dp), -8f,
        )
        WallTile(
            AppIcons.Image, Color(0xFF2A0A12), Color(0xFFFF8FA3),
            Modifier.align(Alignment.TopStart).offset(x = 96.dp, y = 86.dp).size(88.dp), 10f,
        )
        WallTile(
            AppIcons.PlayArrow, Color(0xFF3A2405), Color(0xFFFFD166),
            Modifier.align(Alignment.TopCenter).offset(x = 44.dp, y = 96.dp).size(80.dp), -6f,
        )
        WallTile(
            AppIcons.Chat, Color(0xFF241012), Color(0xFFFF9E6B),
            Modifier.align(Alignment.TopEnd).offset(x = (-92).dp, y = 92.dp).size(84.dp), 12f,
        )
        WallTile(
            AppIcons.DownloadArrow, Color(0xFF3D0E06), Color(0xFFFF6B35),
            Modifier.align(Alignment.TopStart).offset(x = 26.dp, y = 174.dp).size(82.dp), 8f,
        )
        WallTile(
            AppIcons.Globe, Color(0xFF1F0D10), Color(0xFFFFC53D),
            Modifier.align(Alignment.TopEnd).offset(x = (-28).dp, y = 178.dp).size(78.dp), -10f,
        )
        WallTile(
            AppIcons.Lock, Color(0xFF2E1F05), Color(0xFFFFB703),
            Modifier.align(Alignment.TopCenter).offset(x = (-86).dp, y = 184.dp).size(74.dp), 6f,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.10f),
                        0.30f to background.copy(alpha = 0.35f),
                        0.72f to background.copy(alpha = 0.94f),
                        1f to background,
                    )
                ),
        )
    }
}

@Composable
internal fun WallTile(
    icon: ImageVector,
    container: Color,
    tint: Color,
    modifier: Modifier,
    rotation: Float,
) {
    Box(
        modifier = modifier
            .graphicsLayer(rotationZ = rotation, alpha = 0.55f)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 8.dp, bottomEnd = 20.dp, bottomStart = 8.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(36.dp),
        )
    }
}

@Composable
internal fun SnapSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    leadingIcon: ImageVector,
    actionIcon: ImageVector,
    actionDescription: String,
    actionEnabled: Boolean,
    loading: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { if (actionEnabled && !loading) onAction() },
                    ),
                )
            }
            Spacer(Modifier.width(6.dp))
            val active = actionEnabled || loading
            Surface(
                onClick = onAction,
                enabled = actionEnabled && !loading,
                shape = CircleShape,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            actionIcon,
                            contentDescription = actionDescription,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PasteChip(onPaste: () -> Unit) {
    SnapTextButton(
        text = LocalStrings.current.pasteClipboard,
        onClick = onPaste,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
internal fun EnginePreparingRow() {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        Text(
            strings.enginePreparing,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

