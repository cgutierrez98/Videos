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
    accent = StudioAccentDark,
    accentText = StudioOffWhite,
    onAccent = CinemaBlack,
    accentSoft = GraphiteSoft,
    bannerBackground = GraphiteElevated,
    placeholder = GraphitePlaceholder,
    outline = GraphiteOutline,
    danger = DangerDark
)

private val LightExtendedColors = VideosExtendedColors(
    accent = StudioAccentLight,
    accentText = StudioAccentLight,
    onAccent = PureWhite,
    accentSoft = LightSoft,
    bannerBackground = LightBanner,
    placeholder = LightPlaceholder,
    outline = LightOutline,
    danger = DangerLight
)

val LocalVideosColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = StudioOffWhite,
    onPrimary = CinemaBlack,
    secondary = StudioOffWhite,
    onSecondary = CinemaBlack,
    background = CinemaBlack,
    onBackground = StudioOffWhite,
    surface = GraphiteSurface,
    onSurface = StudioOffWhite,
    surfaceVariant = GraphiteElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = GraphiteOutline,
    error = DangerDark
)

private val LightColorScheme = lightColorScheme(
    primary = StudioAccentLight,
    onPrimary = PureWhite,
    secondary = StudioAccentLight,
    onSecondary = PureWhite,
    background = StudioOffWhite,
    onBackground = CinemaBlack,
    surface = PureWhite,
    onSurface = CinemaBlack,
    surfaceVariant = LightBanner,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    error = DangerLight
)

val VideosShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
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
