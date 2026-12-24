package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LumenExtras(
    val isDark: Boolean,
    val glassScrim: Color,
    val glassHairline: Color,
    val crimsonSoft: Color,
    val tertiaryText: Color,
)

val LocalLumenExtras = staticCompositionLocalOf {
    LumenExtras(
        isDark = true,
        glassScrim = DarkGlassScrim,
        glassHairline = DarkGlassHairline,
        crimsonSoft = AppleCrimsonSoftDark,
        tertiaryText = DarkTextTertiary,
    )
}

val LocalShowThumbnailResumeBars = staticCompositionLocalOf { true }

private val LumenDarkScheme = darkColorScheme(
    primary = AppleCrimsonDark,
    onPrimary = Color.White,
    primaryContainer = AppleCrimsonSoftDark,
    onPrimaryContainer = AppleCrimsonDark,
    secondary = DarkSurfaceElevated3,
    onSecondary = DarkTextPrimary,
    background = OledBlack,
    onBackground = DarkTextPrimary,
    surface = DarkSurfaceElevated1,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated2,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = DarkSurfaceElevated1,
    surfaceContainer = DarkSurfaceElevated2,
    surfaceContainerHigh = DarkSurfaceElevated3,
    outline = DarkGlassHairline,
    outlineVariant = Color(0x14FFFFFF),
    error = Color(0xFFFF453A),
    onError = Color.White,
)

private val LumenLightScheme = lightColorScheme(
    primary = AppleCrimsonLight,
    onPrimary = Color.White,
    primaryContainer = AppleCrimsonSoftLight,
    onPrimaryContainer = AppleCrimsonLight,
    secondary = LightSurfaceElevated3,
    onSecondary = LightTextPrimary,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurfaceElevated1,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated2,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightCanvas,
    surfaceContainer = LightSurfaceElevated2,
    surfaceContainerHigh = LightSurfaceElevated3,
    outline = LightGlassHairline,
    outlineVariant = Color(0x12000000),
    error = Color(0xFFD70015),
    onError = Color.White,
)

val LumenShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun LumenTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) LumenDarkScheme else LumenLightScheme
    val extras = if (darkTheme) {
        LumenExtras(
            isDark = true,
            glassScrim = DarkGlassScrim,
            glassHairline = DarkGlassHairline,
            crimsonSoft = AppleCrimsonSoftDark,
            tertiaryText = DarkTextTertiary,
        )
    } else {
        LumenExtras(
            isDark = false,
            glassScrim = LightGlassScrim,
            glassHairline = LightGlassHairline,
            crimsonSoft = AppleCrimsonSoftLight,
            tertiaryText = LightTextTertiary,
        )
    }

    CompositionLocalProvider(LocalLumenExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LumenTypography,
            shapes = LumenShapes,
            content = content,
        )
    }
}

fun sponsorSegmentColor(category: String): Color = when (category) {
    "sponsor" -> SponsorColor
    "intro" -> IntroColor
    "outro" -> OutroColor
    "selfpromo" -> SelfPromoColor
    "interaction" -> InteractionColor
    else -> FillerColor
}
