package app.resonance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private val AmberContainer = Color(0xFF3A2C10)
private val ErrorContainer = Color(0xFF3B1210)

/** Lets screens (such as the share card) paint in the active light/dark mode. */
val LocalResonanceDarkTheme = staticCompositionLocalOf { true }

/**
 * Pulls a neutral surface a few percent toward the active accent. The panes
 * read as charcoal (or warm paper) with a hint of the chosen hue instead of
 * keeping the emerald cast of the original brand palette.
 */
private fun tinted(base: Color, accent: Color, amount: Float): Color =
    lerp(base, accent, amount)

private fun resonanceDarkColors(accent: AccentOption) = darkColorScheme(
    primary = accent.primary,
    onPrimary = accent.onPrimary,
    primaryContainer = accent.container,
    onPrimaryContainer = accent.soft,
    inversePrimary = accent.soft,
    secondary = MistDim,
    onSecondary = Ink,
    secondaryContainer = tinted(SurfaceHigh, accent.primary, 0.08f),
    onSecondaryContainer = Mist,
    tertiary = Amber,
    onTertiary = Ink,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = Amber,
    background = tinted(Ink, accent.primary, 0.015f),
    onBackground = Mist,
    surface = tinted(Ink, accent.primary, 0.015f),
    onSurface = Mist,
    surfaceVariant = tinted(SurfaceContainer, accent.primary, 0.07f),
    onSurfaceVariant = Muted,
    surfaceTint = accent.primary,
    inverseSurface = Mist,
    inverseOnSurface = Ink,
    error = ErrorRed,
    onError = OnErrorRed,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorRed,
    outline = tinted(Outline, accent.primary, 0.08f),
    outlineVariant = tinted(OutlineSoft, accent.primary, 0.06f),
    scrim = Ink,
    surfaceBright = tinted(SurfaceHighest, accent.primary, 0.09f),
    surfaceDim = tinted(Ink, accent.primary, 0.015f),
    surfaceContainerLowest = tinted(InkElevated, accent.primary, 0.03f),
    surfaceContainerLow = tinted(SurfaceLow, accent.primary, 0.05f),
    surfaceContainer = tinted(SurfaceContainer, accent.primary, 0.07f),
    surfaceContainerHigh = tinted(SurfaceHigh, accent.primary, 0.08f),
    surfaceContainerHighest = tinted(SurfaceHighest, accent.primary, 0.09f)
)

private fun resonanceLightColors(accent: AccentOption) = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = Color.White,
    primaryContainer = accent.lightContainer,
    onPrimaryContainer = accent.lightSoft,
    inversePrimary = accent.primary,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = tinted(LightSecondaryContainer, accent.lightPrimary, 0.05f),
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightAmber,
    onTertiary = Color.White,
    tertiaryContainer = LightAmberContainer,
    onTertiaryContainer = LightOnAmberContainer,
    background = Paper,
    onBackground = LightInk,
    surface = Paper,
    onSurface = LightInk,
    surfaceVariant = tinted(PaperContainer, accent.lightPrimary, 0.03f),
    onSurfaceVariant = LightMuted,
    surfaceTint = accent.lightPrimary,
    inverseSurface = LightInk,
    inverseOnSurface = Paper,
    error = LightErrorRed,
    onError = LightOnErrorRed,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = tinted(LightOutline, accent.lightPrimary, 0.06f),
    outlineVariant = tinted(LightOutlineSoft, accent.lightPrimary, 0.06f),
    scrim = LightInk,
    surfaceBright = PaperLowest,
    surfaceDim = tinted(PaperHigh, accent.lightPrimary, 0.04f),
    surfaceContainerLowest = PaperLowest,
    surfaceContainerLow = tinted(PaperContainerLow, accent.lightPrimary, 0.02f),
    surfaceContainer = tinted(PaperContainer, accent.lightPrimary, 0.03f),
    surfaceContainerHigh = tinted(PaperHigh, accent.lightPrimary, 0.04f),
    surfaceContainerHighest = tinted(PaperHighest, accent.lightPrimary, 0.045f)
)

private val ResonanceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ResonanceTheme(
    accent: AccentOption = AccentOption.Emerald,
    mode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit
) {
    val darkTheme = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = remember(accent, darkTheme) {
        if (darkTheme) resonanceDarkColors(accent) else resonanceLightColors(accent)
    }
    CompositionLocalProvider(LocalResonanceDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colors,
            typography = ResonanceTypography,
            shapes = ResonanceShapes,
            content = content
        )
    }
}
