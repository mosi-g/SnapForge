package com.mosi.snapforge.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFFC40014),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3D6),
    onPrimaryContainer = Color(0xFF4A0508),
    secondary = Color(0xFF9A6A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF0C2),
    onSecondaryContainer = Color(0xFF3D2A00),
    tertiary = Color(0xFFD35400),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0CC),
    onTertiaryContainer = Color(0xFF431C00),
    background = Color(0xFFFFF7EE),
    onBackground = Color(0xFF200607),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF200607),
    surfaceVariant = Color(0xFFF7E8DC),
    onSurfaceVariant = Color(0xFF6E4A44),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF3E6),
    surfaceContainer = Color(0xFFFAEAD9),
    surfaceContainerHigh = Color(0xFFF3DEC9),
    surfaceContainerHighest = Color(0xFFEAD0B8),
    outline = Color(0xFFD8B4A6),
    outlineVariant = Color(0xFFEDD8CB),
    inverseSurface = Color(0xFF1A0507),
    inverseOnSurface = Color(0xFFFFE9D2),
    inversePrimary = Color(0xFFFFC53D),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color.Black,
)

// Fiery identity (v5): deep black, ember red, gold — inspired by the
// owner's reference artwork. Same layout/composition as before; only
// colors and corner shapes changed, so usability is unchanged.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFE1061B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3D060D),
    onPrimaryContainer = Color(0xFFFFD9A0),
    secondary = Color(0xFFFFC53D),
    onSecondary = Color(0xFF2A1A00),
    secondaryContainer = Color(0xFF2E1F05),
    onSecondaryContainer = Color(0xFFFFE3A3),
    tertiary = Color(0xFFFF7A1A),
    onTertiary = Color(0xFF2A1000),
    tertiaryContainer = Color(0xFF331A05),
    onTertiaryContainer = Color(0xFFFFCF9E),
    background = Color(0xFF070203),
    onBackground = Color(0xFFFFF1E6),
    surface = Color(0xFF120507),
    onSurface = Color(0xFFFFF1E6),
    surfaceVariant = Color(0xFF241012),
    onSurfaceVariant = Color(0xFFC9A79B),
    surfaceContainerLowest = Color(0xFF050102),
    surfaceContainerLow = Color(0xFF120507),
    surfaceContainer = Color(0xFF1A0A0C),
    surfaceContainerHigh = Color(0xFF241012),
    surfaceContainerHighest = Color(0xFF30181B),
    outline = Color(0xFF5A2A2E),
    outlineVariant = Color(0xFF3A1B1F),
    inverseSurface = Color(0xFFFFF1E6),
    inverseOnSurface = Color(0xFF200607),
    inversePrimary = Color(0xFFC40014),
    error = Color(0xFFFFB4A2),
    onError = Color(0xFF5F0D08),
    errorContainer = Color(0xFF5C1410),
    onErrorContainer = Color(0xFFFFDAD2),
    scrim = Color.Black,
)

private val SnapShapes = Shapes(
    extraSmall = RoundedCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
    small = RoundedCornerShape(topStart = 16.dp, topEnd = 6.dp, bottomEnd = 16.dp, bottomStart = 6.dp),
    medium = RoundedCornerShape(topStart = 20.dp, topEnd = 8.dp, bottomEnd = 20.dp, bottomStart = 8.dp),
    large = RoundedCornerShape(topStart = 26.dp, topEnd = 10.dp, bottomEnd = 26.dp, bottomStart = 10.dp),
    extraLarge = RoundedCornerShape(topStart = 32.dp, topEnd = 12.dp, bottomEnd = 32.dp, bottomStart = 12.dp),
)

private val SnapType = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 21.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun SnapForgeTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SnapType,
        shapes = SnapShapes,
        content = content,
    )
}

/** Convert ASCII digits (and decimal point) to Persian digits for the UI. */
fun faDigits(input: String): String = buildString {
    for (c in input) {
        append(
            when (c) {
                in '0'..'9' -> '۰' + (c - '0')
                '.' -> '٫'
                else -> c
            }
        )
    }
}

/** Persian digits for numbers shown in the UI. */
fun faNum(n: Number): String {
    val s = if (n is Double && n % 1.0 == 0.0) n.toLong().toString() else n.toString()
    return faDigits(s)
}
