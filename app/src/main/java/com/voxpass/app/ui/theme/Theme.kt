package com.voxpass.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.voxpass.app.core.model.ThemeMode

private val DarkColors = darkColorScheme(
    primary = VoxTealPrimaryDark,
    onPrimary = VoxTealOnPrimaryDark,
    primaryContainer = VoxTealContainerDark,
    onPrimaryContainer = VoxTealOnContainerDark,
    secondary = VoxSkySecondaryDark,
    onSecondary = VoxSkyOnSecondaryDark,
    secondaryContainer = VoxSkyContainerDark,
    onSecondaryContainer = VoxSkyOnContainerDark,
    tertiary = VoxAmberTertiaryDark,
    onTertiary = VoxAmberOnTertiaryDark,
    tertiaryContainer = VoxAmberContainerDark,
    onTertiaryContainer = VoxAmberOnContainerDark,
    error = VoxErrorDark,
    onError = VoxOnErrorDark,
    errorContainer = VoxErrorContainerDark,
    onErrorContainer = VoxOnErrorContainerDark,
    background = VoxSurfaceDark,
    onBackground = VoxOnSurfaceDark,
    surface = VoxSurfaceDark,
    onSurface = VoxOnSurfaceDark,
    surfaceContainerLow = VoxSurfaceContainerLowDark,
    surfaceContainer = VoxSurfaceContainerDark,
    surfaceContainerHigh = VoxSurfaceContainerHighDark,
    surfaceContainerHighest = VoxSurfaceContainerHighestDark,
    onSurfaceVariant = VoxOnSurfaceVariantDark,
    outline = VoxOutlineDark,
    outlineVariant = VoxOutlineVariantDark
)

private val LightColors = lightColorScheme(
    primary = VoxTealPrimaryLight,
    onPrimary = VoxTealOnPrimaryLight,
    primaryContainer = VoxTealContainerLight,
    onPrimaryContainer = VoxTealOnContainerLight,
    secondary = VoxSkySecondaryLight,
    onSecondary = VoxSkyOnSecondaryLight,
    secondaryContainer = VoxSkyContainerLight,
    onSecondaryContainer = VoxSkyOnContainerLight,
    tertiary = VoxAmberTertiaryLight,
    onTertiary = VoxAmberOnTertiaryLight,
    tertiaryContainer = VoxAmberContainerLight,
    onTertiaryContainer = VoxAmberOnContainerLight,
    error = VoxErrorLight,
    onError = VoxOnErrorLight,
    errorContainer = VoxErrorContainerLight,
    onErrorContainer = VoxOnErrorContainerLight,
    background = VoxSurfaceLight,
    onBackground = VoxOnSurfaceLight,
    surface = VoxSurfaceLight,
    onSurface = VoxOnSurfaceLight,
    surfaceContainerLow = VoxSurfaceContainerLowLight,
    surfaceContainer = VoxSurfaceContainerLight,
    surfaceContainerHigh = VoxSurfaceContainerHighLight,
    surfaceContainerHighest = VoxSurfaceContainerHighestLight,
    onSurfaceVariant = VoxOnSurfaceVariantLight,
    outline = VoxOutlineLight,
    outlineVariant = VoxOutlineVariantLight
)

@Composable
fun VoxPassTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (isDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        isDark -> DarkColors
        else -> LightColors
    }

    val motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive()

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = motionScheme,
        shapes = VoxShapes,
        typography = VoxTypography,
        content = content
    )
}
