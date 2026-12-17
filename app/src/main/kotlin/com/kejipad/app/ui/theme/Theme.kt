package com.kejipad.app.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.kejipad.app.data.AppRepository

@Immutable
data class KeJiSemanticColors(
    val success: Color, val onSuccess: Color,
    val warning: Color, val onWarning: Color,
    val accentPurple: Color, val onAccentPurple: Color
)

internal val LightSemantic = KeJiSemanticColors(
    success = Color(0xFF15803D), onSuccess = Color.White,
    warning = Color(0xFFB45309), onWarning = Color.White,
    accentPurple = Color(0xFF6D28D9), onAccentPurple = Color.White
)
internal val WarmSemantic = KeJiSemanticColors(
    success = Color(0xFF166534), onSuccess = Color.White,
    warning = Color(0xFFA14A08), onWarning = Color.White,
    accentPurple = Color(0xFF6D28D9), onAccentPurple = Color.White
)
internal val DarkSemantic = KeJiSemanticColors(
    success = Color(0xFF4ADE80), onSuccess = Color(0xFF052E16),
    warning = Color(0xFFFBBF24), onWarning = Color(0xFF451A03),
    accentPurple = Color(0xFFC4B5FD), onAccentPurple = Color(0xFF2E1065)
)

val LocalKeJiColors = staticCompositionLocalOf { LightSemantic }
val keJiColors: KeJiSemanticColors
    @Composable get() = LocalKeJiColors.current

/** 主题感知型课程强调色：暗夜与亮色下自动采用同温域饱和度校准后的色板。 */
@Composable
fun courseAccentColor(index: Int): Color =
    timetableCourseAccent(index, MaterialTheme.colorScheme.surface.luminance() < 0.2f)

internal fun timetableCourseAccent(index: Int, isDark: Boolean): Color {
    val palette = if (isDark) CourseAccentsDark else CourseAccents
    return palette[Math.floorMod(index, palette.size)]
}

// 透明色块叠到纸面后，对比度可能低于纯白底。仅修正文字，不改品牌色或底色。
internal fun Color.readableOn(opaqueSurface: Color): Color {
    val bg = opaqueSurface.luminance() + 0.05f
    val ink = if (bg > 0.23f) Color.Black else Color.White
    for (step in 0..20) {
        val candidate = if (step == 0) this else ink.copy(alpha = step / 20f).compositeOver(this)
        val fg = candidate.luminance() + 0.05f
        if (maxOf(bg, fg) / minOf(bg, fg) >= 4.52f) return candidate
    }
    return ink
}

@Composable
internal fun Color.onTint(alpha: Float): Color =
    readableOn(copy(alpha = alpha).compositeOver(MaterialTheme.colorScheme.surfaceVariant))

/** 纸面、卡片、控件、微型标签。 */
object KeJiRadius {
    val Container = 16.dp
    val Card = 12.dp
    val Control = 8.dp
    val Badge = 6.dp
}

val KeJiPadShapes = Shapes(
    extraSmall = RoundedCornerShape(KeJiRadius.Badge),
    small = RoundedCornerShape(KeJiRadius.Control),
    medium = RoundedCornerShape(KeJiRadius.Card),
    large = RoundedCornerShape(KeJiRadius.Container),
    extraLarge = RoundedCornerShape(KeJiRadius.Container)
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
    surfaceTint = primaryDark,
    surfaceBright = surfaceContainerHighDark,
    surfaceDim = backgroundDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark
)

private val OledDarkColorScheme = darkColorScheme(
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
    background = backgroundOled,
    onBackground = onBackgroundDark,
    surface = surfaceOled,
    surfaceTint = primaryDark,
    surfaceBright = surfaceContainerHighOled,
    surfaceDim = backgroundOled,
    surfaceContainerLowest = surfaceContainerLowestOled,
    surfaceContainerLow = surfaceContainerLowOled,
    surfaceContainer = surfaceContainerOled,
    surfaceContainerHigh = surfaceContainerHighOled,
    surfaceContainerHighest = surfaceContainerHighestOled,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantOled,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineOled,
    outlineVariant = outlineVariantOled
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
    surfaceTint = primaryLight,
    surfaceBright = surfaceLight,
    surfaceDim = backgroundLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainer = surfaceContainerLight,
    surfaceContainerHigh = surfaceContainerHighLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight
)

@Composable
private fun rememberAnimatedColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 220)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "secondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "secondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "onSecondaryContainer")
    val background by animateColorAsState(target.background, spec, label = "background")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBackground")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant")
    val outline by animateColorAsState(target.outline, spec, label = "outline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "outlineVariant")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "surfaceContainerLowest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "surfaceContainerLow")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "surfaceContainer")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "surfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "surfaceContainerHighest")
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outlineVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest
    )
}

@Composable
fun KeJiPadTheme(
    themeMode: String? = null,
    oledDark: Boolean? = null,
    content: @Composable () -> Unit
) {
    val settings by AppRepository.settings.collectAsState()
    val effectiveMode = themeMode ?: settings.uiThemeMode
    val effectiveOled = oledDark ?: settings.uiOledDark
    val isSystemDark = isSystemInDarkTheme()
    val useDark = when (effectiveMode) {
        "dark" -> true
        "light", "warm" -> false
        else -> isSystemDark
    }

    val rawColorScheme = resolveKeJiColorScheme(useDark, effectiveOled, settings.uiAccent)
    val colorScheme = if (themeMode == null) rememberAnimatedColorScheme(rawColorScheme) else rawColorScheme

    val view = LocalView.current
    if (!view.isInEditMode && themeMode == null) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !useDark
            insets.isAppearanceLightNavigationBars = !useDark
        }
    }

    val semantic = if (useDark) DarkSemantic else LightSemantic
    // 使用 Modifier.background 的阅读区域没有 Surface 来注入默认文字色。
    CompositionLocalProvider(
        LocalKeJiColors provides semantic,
        LocalContentColor provides colorScheme.onSurface
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = KeJiPadShapes,
            content = content
        )
    }
}

internal fun resolveKeJiColorScheme(useDark: Boolean, oled: Boolean, uiAccent: String): ColorScheme {
    val shell = when {
        useDark && oled -> OledDarkColorScheme
        useDark -> DarkColorScheme
        else -> LightColorScheme
    }
    val hue = accents[uiAccent] ?: accents.getValue("松石青")
    val ink = if (useDark) androidx.compose.ui.graphics.lerp(hue,Color.White,0.58f) else hue
    val tint = androidx.compose.ui.graphics.lerp(shell.surface,hue,if(useDark) 0.32f else 0.13f)
    return shell.copy(
        primary=ink, onPrimary=if(useDark) Color.Black else Color.White,
        primaryContainer=tint, onPrimaryContainer=if(useDark) Color.White else androidx.compose.ui.graphics.lerp(hue,Color.Black,0.48f),
        secondary=ink, onSecondary=if(useDark) Color.Black else Color.White,
        surfaceVariant=androidx.compose.ui.graphics.lerp(shell.surface,hue,if(useDark) .14f else .06f),
        surfaceContainerHigh=androidx.compose.ui.graphics.lerp(shell.surface,hue,if(useDark) .15f else .04f),
        surfaceContainer=androidx.compose.ui.graphics.lerp(shell.surface,hue,if(useDark) .10f else .025f),
        secondaryContainer=tint, onSecondaryContainer=shell.onSurface, surfaceTint=ink,
        background=if(useDark) shell.background else androidx.compose.ui.graphics.lerp(Color.White,hue,0.043f)
    )
}

internal val accents = linkedMapOf(
    "松石青" to Color(0xFF087F78), "学院蓝" to Color(0xFF3658C9),
    "森林绿" to Color(0xFF347451), "鸢尾紫" to Color(0xFF7154C8),
    "玫瑰灰" to Color(0xFFA65372), "陶土橙" to Color(0xFFB65A32),
    "咖啡棕" to Color(0xFF835D46), "石墨黑" to Color(0xFF41454D)
)
