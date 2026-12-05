package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = WaveBluePrimary,
    onPrimary = Color.White,
    primaryContainer = WaveBlueContainerLight,
    onPrimaryContainer = WaveBlueDark,
    secondary = WaveCyan,
    onSecondary = Color.White,
    secondaryContainer = WaveCyanSoft,
    onSecondaryContainer = WaveCyanDark,
    tertiary = WaveBlueBright,
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceCardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceMutedLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = OutlineLight,
    outlineVariant = OutlineLight,
    error = DangerCrimson,
    onError = Color.White,
    errorContainer = DangerContainerLight,
    onErrorContainer = DangerCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF06204E),
    primaryContainer = WaveBlueContainerDark,
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF042F3B),
    secondaryContainer = Color(0xFF104152),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF0A2558),
    background = SurfaceDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceCardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceMutedDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = OutlineDark,
    outlineVariant = OutlineDark,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = DangerContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

val ChatWaveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ChatWaveTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChatWaveTypography,
        shapes = ChatWaveShapes,
        content = content
    )
}
