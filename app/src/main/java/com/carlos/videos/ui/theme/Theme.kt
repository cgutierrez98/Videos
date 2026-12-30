package com.carlos.videos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
data class VideosExtendedColors(
    val accent: Color,
    val accentText: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val bannerBackground: Color,
    val placeholder: Color,
    val outline: Color,
    val danger: Color
)

private val DarkExtendedColors = VideosExtendedColors(
    accent = ElectricLime,
    accentText = ElectricLime,
    onAccent = Obsidian,
    accentSoft = OliveSoftDark,
    bannerBackground = OliveBannerDark,
    placeholder = OlivePlaceholderDark,
    outline = OliveOutlineDark,
    danger = DangerDark
)

private val LightExtendedColors = VideosExtendedColors(
    accent = ElectricLime,
    accentText = ElectricLimeTextLight,
    onAccent = Obsidian,
    accentSoft = LightSoft,
    bannerBackground = LightBanner,
    placeholder = LightPlaceholder,
    outline = LightOutline,
    danger = DangerLight
)

val LocalVideosColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = ElectricLime,
    onPrimary = Obsidian,
    secondary = ElectricLime,
    onSecondary = Obsidian,
    background = Obsidian,
    onBackground = OffWhite,
    surface = OliveCharcoal,
    onSurface = OffWhite,
    surfaceVariant = OliveBannerDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = OliveOutlineDark,
    error = DangerDark
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricLimeTextLight,
    onPrimary = PureWhite,
    secondary = ElectricLimeTextLight,
    onSecondary = PureWhite,
    background = OffWhite,
    onBackground = Obsidian,
    surface = PureWhite,
    onSurface = Obsidian,
    surfaceVariant = LightBanner,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    error = DangerLight
)

val VideosShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp)
)

@Composable
fun VideosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalVideosColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VideosTypography,
            shapes = VideosShapes,
            content = content
        )
    }
}

object VideosThemeDefaults {
    val colors: VideosExtendedColors
        @Composable get() = LocalVideosColors.current
}
