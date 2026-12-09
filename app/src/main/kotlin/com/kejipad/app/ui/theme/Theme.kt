package com.kejipad.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.kejipad.app.data.AppRepository

/** 三档统一圆角体系：容器 16dp / 卡片 12dp / 控件与标签 8dp */
object KeJiRadius {
    val Container = 16.dp
    val Card = 12.dp
    val Control = 8.dp
}

val KeJiPadShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(KeJiRadius.Control),
    medium = RoundedCornerShape(KeJiRadius.Card),
    large = RoundedCornerShape(KeJiRadius.Container),
    extraLarge = RoundedCornerShape(20.dp)
)

private val DarkColorScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondaryDark,
    onSecondary = onSecondaryDark,
    secondaryContainer = secondaryContainerDark,
    onSecondaryContainer = onSecondaryContainerDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    tertiaryContainer = tertiaryContainerDark,
    onTertiaryContainer = onTertiaryContainerDark,
    error = errorDark,
    onError = onErrorDark,
    errorContainer = errorContainerDark,
    onErrorContainer = onErrorContainerDark,
    background = backgroundDark,
    onBackground = onBackgroundDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark
)

private val LightColorScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondaryLight,
    onSecondary = onSecondaryLight,
    secondaryContainer = secondaryContainerLight,
    onSecondaryContainer = onSecondaryContainerLight,
    tertiary = tertiaryLight,
    onTertiary = onTertiaryLight,
    tertiaryContainer = tertiaryContainerLight,
    onTertiaryContainer = onTertiaryContainerLight,
    error = errorLight,
    onError = onErrorLight,
    errorContainer = errorContainerLight,
    onErrorContainer = onErrorContainerLight,
    background = backgroundLight,
    onBackground = onBackgroundLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight
)

private val WarmColorScheme = lightColorScheme(
    primary = primaryWarm,
    onPrimary = onPrimaryWarm,
    primaryContainer = primaryContainerWarm,
    onPrimaryContainer = onPrimaryContainerWarm,
    secondary = secondaryWarm,
    onSecondary = onSecondaryWarm,
    secondaryContainer = secondaryContainerWarm,
    onSecondaryContainer = onSecondaryContainerWarm,
    tertiary = tertiaryWarm,
    onTertiary = onTertiaryWarm,
    tertiaryContainer = tertiaryContainerWarm,
    onTertiaryContainer = onTertiaryContainerWarm,
    error = errorWarm,
    onError = onErrorWarm,
    errorContainer = errorContainerWarm,
    onErrorContainer = onErrorContainerWarm,
    background = backgroundWarm,
    onBackground = onBackgroundWarm,
    surface = surfaceWarm,
    onSurface = onSurfaceWarm,
    surfaceVariant = surfaceVariantWarm,
    onSurfaceVariant = onSurfaceVariantWarm,
    outline = outlineWarm,
    outlineVariant = outlineVariantWarm
)

@Composable
fun KeJiPadTheme(
    themeMode: String? = null,
    content: @Composable () -> Unit
) {
    val settings by AppRepository.settings.collectAsState()
    val effectiveMode = themeMode ?: settings.uiThemeMode
    val isSystemDark = isSystemInDarkTheme()
    val useDark = when (effectiveMode) {
        "dark" -> true
        "light", "warm" -> false
        else -> isSystemDark
    }
    val colorScheme = when {
        effectiveMode == "warm" -> WarmColorScheme
        useDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !useDark
            insets.isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = KeJiPadShapes,
        content = content
    )
}
