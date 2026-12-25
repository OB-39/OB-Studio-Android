package com.obstudio.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OBStudioDarkColorScheme = darkColorScheme(
    primary = StudioAccent,
    onPrimary = StudioOnAccent,
    primaryContainer = StudioAccentSurface,
    onPrimaryContainer = StudioAccent,
    secondary = StudioAmber,
    onSecondary = StudioObsidian,
    secondaryContainer = StudioAmberSurface,
    onSecondaryContainer = StudioAmber,
    tertiary = StudioAccentDark,
    onTertiary = StudioTextPrimary,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StudioCrimson,
    onError = StudioTextPrimary,
    errorContainer = StudioCrimsonSurface,
    onErrorContainer = StudioCrimson
)

// Géométrie rectangulaire pro : angles nets de type console de montage vidéo
val OBStudioShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun OBStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OBStudioDarkColorScheme,
        typography = OBStudioTypography,
        shapes = OBStudioShapes,
        content = content
    )
}
