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
    "poi_highlight" -> HighlightColor
    else -> FillerColor
}

@Immutable
data class GroupAccentTokens(
    val accent: Color,
    val washTop: Color,
    val badgeBg: Color,
    val border: Color,
    val pinnedBorder: Color,
    val monogramBg: Color,
    val monogramFg: Color,
)

private val GroupAccentsDark: List<GroupAccentTokens> = listOf(
    GroupAccentTokens(GroupCrimsonDark, GroupCrimsonWashDark, GroupCrimsonDark.copy(alpha = 0.20f), GroupCrimsonDark.copy(alpha = 0.28f), GroupCrimsonDark.copy(alpha = 0.62f), GroupCrimsonDark.copy(alpha = 0.24f), GroupCrimsonDark),
    GroupAccentTokens(GroupBlueDark, GroupBlueWashDark, GroupBlueDark.copy(alpha = 0.20f), GroupBlueDark.copy(alpha = 0.28f), GroupBlueDark.copy(alpha = 0.62f), GroupBlueDark.copy(alpha = 0.24f), GroupBlueDark),
    GroupAccentTokens(GroupEmeraldDark, GroupEmeraldWashDark, GroupEmeraldDark.copy(alpha = 0.20f), GroupEmeraldDark.copy(alpha = 0.28f), GroupEmeraldDark.copy(alpha = 0.62f), GroupEmeraldDark.copy(alpha = 0.24f), GroupEmeraldDark),
    GroupAccentTokens(GroupAmberDark, GroupAmberWashDark, GroupAmberDark.copy(alpha = 0.20f), GroupAmberDark.copy(alpha = 0.28f), GroupAmberDark.copy(alpha = 0.62f), GroupAmberDark.copy(alpha = 0.24f), GroupAmberDark),
    GroupAccentTokens(GroupVioletDark, GroupVioletWashDark, GroupVioletDark.copy(alpha = 0.20f), GroupVioletDark.copy(alpha = 0.28f), GroupVioletDark.copy(alpha = 0.62f), GroupVioletDark.copy(alpha = 0.24f), GroupVioletDark),
    GroupAccentTokens(GroupTealDark, GroupTealWashDark, GroupTealDark.copy(alpha = 0.20f), GroupTealDark.copy(alpha = 0.28f), GroupTealDark.copy(alpha = 0.62f), GroupTealDark.copy(alpha = 0.24f), GroupTealDark),
    GroupAccentTokens(GroupCoralDark, GroupCoralWashDark, GroupCoralDark.copy(alpha = 0.20f), GroupCoralDark.copy(alpha = 0.28f), GroupCoralDark.copy(alpha = 0.62f), GroupCoralDark.copy(alpha = 0.24f), GroupCoralDark),
    GroupAccentTokens(GroupIndigoDark, GroupIndigoWashDark, GroupIndigoDark.copy(alpha = 0.20f), GroupIndigoDark.copy(alpha = 0.28f), GroupIndigoDark.copy(alpha = 0.62f), GroupIndigoDark.copy(alpha = 0.24f), GroupIndigoDark),
)

private val GroupAccentsLight: List<GroupAccentTokens> = listOf(
    GroupAccentTokens(GroupCrimsonLight, GroupCrimsonWashLight, GroupCrimsonLight.copy(alpha = 0.14f), GroupCrimsonLight.copy(alpha = 0.24f), GroupCrimsonLight.copy(alpha = 0.56f), GroupCrimsonLight.copy(alpha = 0.16f), GroupCrimsonLight),
    GroupAccentTokens(GroupBlueLight, GroupBlueWashLight, GroupBlueLight.copy(alpha = 0.14f), GroupBlueLight.copy(alpha = 0.24f), GroupBlueLight.copy(alpha = 0.56f), GroupBlueLight.copy(alpha = 0.16f), GroupBlueLight),
    GroupAccentTokens(GroupEmeraldLight, GroupEmeraldWashLight, GroupEmeraldLight.copy(alpha = 0.14f), GroupEmeraldLight.copy(alpha = 0.24f), GroupEmeraldLight.copy(alpha = 0.56f), GroupEmeraldLight.copy(alpha = 0.16f), GroupEmeraldLight),
    GroupAccentTokens(GroupAmberLight, GroupAmberWashLight, GroupAmberLight.copy(alpha = 0.15f), GroupAmberLight.copy(alpha = 0.28f), GroupAmberLight.copy(alpha = 0.60f), GroupAmberLight.copy(alpha = 0.17f), GroupAmberLight),
    GroupAccentTokens(GroupVioletLight, GroupVioletWashLight, GroupVioletLight.copy(alpha = 0.14f), GroupVioletLight.copy(alpha = 0.24f), GroupVioletLight.copy(alpha = 0.56f), GroupVioletLight.copy(alpha = 0.16f), GroupVioletLight),
    GroupAccentTokens(GroupTealLight, GroupTealWashLight, GroupTealLight.copy(alpha = 0.15f), GroupTealLight.copy(alpha = 0.28f), GroupTealLight.copy(alpha = 0.60f), GroupTealLight.copy(alpha = 0.17f), GroupTealLight),
    GroupAccentTokens(GroupCoralLight, GroupCoralWashLight, GroupCoralLight.copy(alpha = 0.14f), GroupCoralLight.copy(alpha = 0.24f), GroupCoralLight.copy(alpha = 0.56f), GroupCoralLight.copy(alpha = 0.16f), GroupCoralLight),
    GroupAccentTokens(GroupIndigoLight, GroupIndigoWashLight, GroupIndigoLight.copy(alpha = 0.14f), GroupIndigoLight.copy(alpha = 0.24f), GroupIndigoLight.copy(alpha = 0.56f), GroupIndigoLight.copy(alpha = 0.16f), GroupIndigoLight),
)

/**
 * Deterministically assigns a group accent palette strictly from immutable [groupId]
 * so renaming a group preserves its visual identity. Uses [Math.floorMod] to guarantee
 * a non-negative index even if hashCode() == Int.MIN_VALUE.
 */
fun groupAccentFor(groupId: Long, isDark: Boolean): GroupAccentTokens {
    val palette = if (isDark) GroupAccentsDark else GroupAccentsLight
    val index = Math.floorMod(groupId.hashCode(), palette.size)
    return palette[index]
}

