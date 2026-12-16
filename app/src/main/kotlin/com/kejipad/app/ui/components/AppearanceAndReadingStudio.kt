package com.kejipad.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kejipad.app.model.AppSettings
import com.kejipad.app.widget.WidgetPrivacy
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.backgroundDark
import com.kejipad.app.ui.theme.backgroundLight
import com.kejipad.app.ui.theme.backgroundOled
import com.kejipad.app.ui.theme.outlineVariantDark
import com.kejipad.app.ui.theme.outlineVariantLight
import com.kejipad.app.ui.theme.outlineVariantOled
import com.kejipad.app.ui.theme.paperSageBg
import com.kejipad.app.ui.theme.paperWarmBg
import com.kejipad.app.ui.theme.primaryDark
import com.kejipad.app.ui.theme.primaryLight
import com.kejipad.app.ui.theme.surfaceContainerLowDark
import com.kejipad.app.ui.theme.surfaceContainerLowLight
import com.kejipad.app.ui.theme.surfaceContainerLowOled
import com.kejipad.app.ui.theme.surfaceDark
import com.kejipad.app.ui.theme.surfaceLight
import com.kejipad.app.ui.theme.surfaceOled
import kotlin.math.abs
import kotlin.math.roundToInt

data class HighlightColorPreset(
    val hex: String,
    val label: String,
    val lightInk: Color?,
    val darkInk: Color?
)

data class PaperTonePreset(
    val key: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val swatchColor: Color
)

val HIGHLIGHT_COLOR_PRESETS = listOf(
    HighlightColorPreset("", "跟随主题色", null, null),
    HighlightColorPreset("#315AC4", "靛蓝", Color(0xFF315AC4), Color(0xFF91B7FF)),
    HighlightColorPreset("#B45309", "古铜琥珀", Color(0xFFB45309), Color(0xFFF59E0B)),
    HighlightColorPreset("#0F766E", "松石青绿", Color(0xFF0F766E), Color(0xFF2DD4BF)),
    HighlightColorPreset("#BE123C", "学院朱砂", Color(0xFFBE123C), Color(0xFFFB7185))
)

val PAPER_TONE_PRESETS = listOf(
    PaperTonePreset("system", "纯净白纸", "纯净", "随全局主题", surfaceLight),
    PaperTonePreset("warm", "羊皮暖纸", "羊皮暖", "柔和低蓝光", paperWarmBg),
    PaperTonePreset("sage", "松烟灰纸", "松烟灰", "柔对比纸面", paperSageBg)
)

val READING_FONT_SCALE_STEPS = listOf(0.85f, 0.92f, 1.0f, 1.10f, 1.20f)

private const val SAMPLE_LECTURE_MARKDOWN =
    "## 二、需求价格弹性与总收益\n" +
        "- **核心判定**：当 **富有弹性（|Ed| > 1）** 时，适当降价反而能提高总收益 `TR = P × Q`。\n" +
        "- **边际边界**：在单位弹性处总收益达到极大值 [04:18]。"

fun AppSettings.hasCustomReadingTypography(): Boolean {
    return abs(readingFontScale - 1.0f) > 0.02f ||
        readingFontFamily != "sans" ||
        readingLineHeightMode != "balanced" ||
        readingPageWidthMode != "standard" ||
        readingHighlightStyle != "accent" ||
        readingPaperTone != "system" ||
        noteHighlightColorHex.isNotBlank()
}

fun AppSettings.resetReadingTypography(): AppSettings = copy(
    readingFontScale = 1.0f,
    readingFontFamily = "sans",
    readingLineHeightMode = "balanced",
    readingPageWidthMode = "standard",
    readingHighlightStyle = "accent",
    readingPaperTone = "system",
    noteHighlightColorHex = ""
)

fun AppSettings.toStudyReadingConfig(
    memorizeMode: Boolean = false,
    revealedClozeKeys: Set<String> = emptySet(),
    onToggleCloze: (String) -> Unit = {},
    onAskSnippet: ((String) -> Unit)? = null,
    selectable: Boolean = true,
    slideAttachments: List<com.kejipad.app.model.SlideAttachment> = emptyList(),
    recordedSpans: List<com.kejipad.app.model.RecordedSpan> = emptyList(),
    highlightQuote: String = "",
    highlightNonce: Int = 0
): StudyReadingConfig = StudyReadingConfig(
    memorizeMode = memorizeMode,
    revealedClozeKeys = revealedClozeKeys,
    onToggleCloze = onToggleCloze,
    fontScale = readingFontScale,
    fontFamilyMode = readingFontFamily,
    lineHeightMode = readingLineHeightMode,
    pageWidthMode = readingPageWidthMode,
    highlightStyle = readingHighlightStyle,
    paperTone = readingPaperTone,
    highlightColorHex = noteHighlightColorHex,
    onAskSnippet = onAskSnippet,
    selectable = selectable,
    slideAttachments = slideAttachments,
    recordedSpans = recordedSpans,
    highlightQuote = highlightQuote,
    highlightNonce = highlightNonce
)

/**
 * 统一「外观与阅读」工作台：
 * 1) 全局日夜外壳（采用所选主题色，护眼暖纸/松烟灰收归讲义纸面容器，绝不撕裂全局风格）；
 * 2) 讲义纸面与排版工作台（结构骨架色与重点批注墨水严格分权）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceAndReadingStudioSection(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onPreviewTimestamp: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptics = rememberKeJiHaptics()
    val cs = MaterialTheme.colorScheme
    val isDarkShell = cs.surface.luminance() < 0.2f
    val palette = resolvePaperPalette(settings.noteHighlightColorHex, settings.readingPaperTone)
    val animatedPaperBg by animateColorAsState(
        targetValue = palette.paperBg,
        animationSpec = tween(200),
        label = "studioPreviewPaperBg"
    )
    val isDarkPaper = palette.paperBg.luminance() < 0.2f

    var previewMemorize by remember { mutableStateOf(false) }
    var previewRevealed by remember { mutableStateOf(emptySet<String>()) }

    val lineHeightLabel = when (settings.readingLineHeightMode) {
        "compact" -> "紧凑行距"
        "relaxed" -> "舒朗行距"
        else -> "适中行距"
    }
    val fontFamilyLabel = if (settings.readingFontFamily == "serif") "书卷衬线" else "现代无衬线"
    val widthRulerFraction = when (settings.readingPageWidthMode) {
        "focused" -> 0.66f
        "wide" -> 1.0f
        else -> 0.80f
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Card 1: 全局日夜外观（主题与纸张独立）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = cs.surface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, cs.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("全局日夜外观", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "主题色应用于导航、按钮与讲义标记，阅读纸色可单独设置。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("桌面图标跟随主题色", style = MaterialTheme.typography.titleSmall)
                        Text("退出到桌面后生效，部分桌面可能重新排列图标", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(settings.matchHomeIcon, { onUpdateSettings(settings.copy(matchHomeIcon = it)) })
                }
                val widgetContext = LocalContext.current
                var hideDesktopNames by remember(widgetContext) {
                    mutableStateOf(WidgetPrivacy.hideCourseNames(widgetContext))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("桌面小组件隐藏课名", style = MaterialTheme.typography.titleSmall)
                        Text("桌面仍显示时间和录音状态；教室、教师和笔记内容不会显示。",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Switch(hideDesktopNames, {
                        hideDesktopNames = it
                        WidgetPrivacy.setHideCourseNames(widgetContext, it)
                    })
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = if(maxWidth >= 400.dp) 4 else 2
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        com.kejipad.app.ui.theme.accents.entries.chunked(columns).forEach { colors ->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                colors.forEach { (name,hue) ->
                                    val chosen=settings.uiAccent==name
                                    Surface(onClick={onUpdateSettings(settings.copy(uiAccent=name))},
                                        modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp),
                                        color=cs.surface,border=BorderStroke(if(chosen) 2.dp else 1.dp,if(chosen) cs.primary else cs.outlineVariant)) {
                                        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                            Surface(Modifier.fillMaxWidth().height(28.dp),shape=RoundedCornerShape(6.dp),color=hue.copy(alpha=0.13f)) {
                                                Row(Modifier.padding(6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                                    Surface(Modifier.size(16.dp),shape=RoundedCornerShape(5.dp),color=hue){}
                                                    Surface(Modifier.weight(1f).height(5.dp),shape=RoundedCornerShape(3.dp),color=hue.copy(alpha=.46f)){}
                                                }
                                            }
                                            Text(name+if(chosen) " ✓" else "",style=MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                val themeOptions = listOf(
                    Triple("system", "跟随系统", "自动日夜切换"),
                    Triple("light", "洁净浅色", "明亮低饱和"),
                    Triple("dark", "静谧暗夜", "深夜低眩光")
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 460.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            themeOptions.forEach { (mode, label, sub) ->
                                ThemeSkeletonCard(
                                    mode = mode,
                                    label = label,
                                    subtitle = sub,
                                    selected = settings.uiThemeMode == mode,
                                    oledDark = settings.uiOledDark,
                                    onClick = {
                                        haptics.tick()
                                        onUpdateSettings(settings.copy(uiThemeMode = mode))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            themeOptions.forEach { (mode, label, sub) ->
                                ThemeSkeletonCard(
                                    mode = mode,
                                    label = label,
                                    subtitle = sub,
                                    selected = settings.uiThemeMode == mode,
                                    oledDark = settings.uiOledDark,
                                    onClick = {
                                        haptics.tick()
                                        onUpdateSettings(settings.copy(uiThemeMode = mode))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "暗夜模式使用 OLED 纯黑底色",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "深黑底板减少夜间熄灯阅读时的屏幕泛光与耗电（仅深色下生效）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.uiOledDark,
                                onCheckedChange = { enabled ->
                                    haptics.tick()
                                    onUpdateSettings(settings.copy(uiOledDark = enabled))
                                }
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "当前整体呈现",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant
                            )
                            val paperBadge = when {
                                isDarkShell -> if (settings.uiOledDark) "静谧暗夜 · OLED 纯黑" else "静谧暗夜 · 深墨护眼"
                                settings.readingPaperTone == "warm" -> "洁净浅色 · 羊皮暖纸"
                                settings.readingPaperTone == "sage" -> "洁净浅色 · 松烟灰纸"
                                else -> "洁净浅色 · ${settings.uiAccent}"
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = paperBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 2: 讲义纸面与阅读排版（结构色与批注墨水严格分权）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = cs.surface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, cs.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("讲义纸面与阅读排版", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "标题与结构线始终与全局同色，重点墨水仅高亮核心考点词；与知识库「Aa 阅读」双向实时同步。",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (settings.hasCustomReadingTypography()) {
                        TextButton(
                            onClick = {
                                haptics.tick()
                                onUpdateSettings(settings.resetReadingTypography())
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("恢复默认", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // 实时可交互讲义样张（与外部卡片层级对比直观可见）
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = animatedPaperBg,
                    border = BorderStroke(1.dp, palette.borderColor)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.surfaceContainerLow)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "样张预览 · ${(settings.readingFontScale * 100).roundToInt()}% · $fontFamilyLabel · $lineHeightLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (previewMemorize) cs.primary.copy(alpha = 0.14f) else cs.surface,
                                border = BorderStroke(1.dp, if (previewMemorize) cs.primary else cs.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        haptics.tick()
                                        previewMemorize = !previewMemorize
                                        if (!previewMemorize) previewRevealed = emptySet()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (previewMemorize) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = if (previewMemorize) cs.primary else cs.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (previewMemorize) "点遮罩揭晓" else "试一试挖空",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (previewMemorize) cs.primary else cs.onSurface
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = palette.borderColor.copy(alpha = 0.65f))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            RichNoteContent(
                                markdown = SAMPLE_LECTURE_MARKDOWN,
                                onTimestampClick = { sec -> onPreviewTimestamp?.invoke(sec) },
                                readingConfig = settings.toStudyReadingConfig(
                                    memorizeMode = previewMemorize,
                                    revealedClozeKeys = previewRevealed,
                                    onToggleCloze = { k ->
                                        previewRevealed = if (k in previewRevealed) previewRevealed - k else previewRevealed + k
                                    },
                                    selectable = false
                                ),
                                modifier = Modifier.fillMaxWidth(widthRulerFraction)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.surfaceContainerLow.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(widthRulerFraction)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.structuralAccent.copy(alpha = 0.45f))
                            )
                        }
                    }
                }

                // 分组 1：讲义纸面底色 + 同温域重点墨水 + 标记形态
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 纸面底色（仅日间生效）
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("讲义纸面质感（日间模式）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                if (isDarkShell) {
                                    Text(
                                        text = "暗夜已统一接管",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PAPER_TONE_PRESETS.forEach { preset ->
                                    val active = !isDarkShell && settings.readingPaperTone == preset.key
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) cs.primary.copy(alpha = 0.08f) else cs.surface,
                                        border = BorderStroke(
                                            if (active) 1.5.dp else 1.dp,
                                            if (active) cs.primary else cs.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !isDarkShell) {
                                                haptics.tick()
                                                onUpdateSettings(settings.copy(readingPaperTone = preset.key))
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(preset.swatchColor)
                                                    .border(1.dp, cs.outline, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (active) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = cs.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = when {
                                                        isDarkShell -> cs.onSurfaceVariant.copy(alpha = 0.55f)
                                                        active -> cs.primary
                                                        else -> cs.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = preset.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant.copy(alpha = if (isDarkShell) 0.5f else 1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))

                        // 同温域低饱和学术墨水色卡（仅作用于加粗考点，不染色结构骨架）
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("考点批注墨水色", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "仅作用于加粗考点与挖空遮罩，Word/PDF 导出同步沿用",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = HIGHLIGHT_COLOR_PRESETS.firstOrNull {
                                        it.hex.equals(settings.noteHighlightColorHex, ignoreCase = true)
                                    }?.label ?: "自定义色",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.emphasisInk,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HIGHLIGHT_COLOR_PRESETS.forEach { preset ->
                                    val selected = settings.noteHighlightColorHex.equals(preset.hex, ignoreCase = true)
                                    val dotColor = when {
                                        preset.lightInk == null -> palette.structuralAccent
                                        isDarkShell -> preset.darkInk ?: cs.primary
                                        else -> preset.lightInk
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                haptics.tick()
                                                onUpdateSettings(settings.copy(noteHighlightColorHex = preset.hex))
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .border(
                                                    width = if (selected) 2.dp else 1.dp,
                                                    color = if (selected) dotColor else cs.outlineVariant,
                                                    shape = CircleShape
                                                )
                                                .padding(3.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = preset.label,
                                                    tint = if (dotColor.luminance() > 0.55f) Color.Black else Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) cs.primary else cs.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("重点标记形态", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cs.surface)
                                    .border(1.dp, cs.outlineVariant, RoundedCornerShape(10.dp))
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    "accent" to "纯色加粗",
                                    "marker" to "荧光马克笔",
                                    "underline" to "着重下划线"
                                ).forEach { (styleKey, label) ->
                                    val active = settings.readingHighlightStyle == styleKey
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (active) cs.primary.copy(alpha = 0.12f) else Color.Transparent,
                                        border = if (active) BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable {
                                                haptics.tick()
                                                onUpdateSettings(settings.copy(readingHighlightStyle = styleKey))
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val sampleStyled = buildAnnotatedString {
                                                withStyle(
                                                    when (styleKey) {
                                                        "marker" -> SpanStyle(
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = palette.textColor,
                                                            background = palette.emphasisInk.copy(alpha = if (isDarkPaper) 0.30f else 0.18f)
                                                        )
                                                        "underline" -> SpanStyle(
                                                            fontWeight = FontWeight.Bold,
                                                            color = palette.emphasisInk,
                                                            textDecoration = TextDecoration.Underline
                                                        )
                                                        else -> SpanStyle(
                                                            fontWeight = FontWeight.Bold,
                                                            color = palette.emphasisInk
                                                        )
                                                    }
                                                ) { append("考点") }
                                            }
                                            Text(sampleStyled, style = MaterialTheme.typography.labelSmall)
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (active) cs.primary else cs.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 分组 2：字体气质与字号步进
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("讲义字体气质", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf(
                                    Triple("sans", "现代无衬线", "利落清晰 · 公式与扫读"),
                                    Triple("serif", "书卷衬线", "优雅印刷 · 长文精读")
                                ).forEach { (key, title, desc) ->
                                    val active = settings.readingFontFamily == key
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) cs.primary.copy(alpha = 0.08f) else cs.surface,
                                        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) cs.primary else cs.outlineVariant),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                haptics.tick()
                                                onUpdateSettings(settings.copy(readingFontFamily = key))
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Aa",
                                                fontFamily = if (key == "serif") bookFamily else FontFamily.Default,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) cs.primary else cs.onSurface
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (active) cs.primary else cs.onSurface
                                                )
                                                Text(
                                                    text = desc,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("正文字号步进", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${(settings.readingFontScale * 100).roundToInt()}%" +
                                        if (abs(settings.readingFontScale - 1.0f) < 0.02f) "（标准）" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.primary
                                )
                            }
                            FontScaleStepBar(
                                currentScale = settings.readingFontScale,
                                onSelectScale = { sc ->
                                    haptics.tick()
                                    onUpdateSettings(settings.copy(readingFontScale = sc))
                                }
                            )
                        }
                    }
                }

                // 分组 3：行距与版心宽度
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("行距与呼吸感", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            SegmentedChoiceRow(
                                options = listOf("compact" to "紧凑（速刷）", "balanced" to "适中（默认）", "relaxed" to "舒朗（精读）"),
                                selectedKey = settings.readingLineHeightMode,
                                onSelect = { mode ->
                                    haptics.tick()
                                    onUpdateSettings(settings.copy(readingLineHeightMode = mode))
                                }
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("平板阅读版心宽度", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            SegmentedChoiceRow(
                                options = listOf("focused" to "专注 660dp", "standard" to "标准 760dp", "wide" to "宽幅 980dp"),
                                selectedKey = settings.readingPageWidthMode,
                                onSelect = { mode ->
                                    haptics.tick()
                                    onUpdateSettings(settings.copy(readingPageWidthMode = mode))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * AI 图表与结构化生成开关卡片（独立归入「提示词」板块，不再干扰视觉外观与阅读排版工作台）。
 */
@Composable
fun AiDslGenerationCard(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberKeJiHaptics()
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = cs.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("AI 图表与结构化生成", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "控制 AI 生成讲义或陪学回答时允许嵌入的可视化代码块类型。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "允许输出数学函数 / 统计图表 / GeoGebra",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "默认开启。按需输出 ```chart 函数/统计图与 ```geogebra 3D 指令（无数据时严禁编造图表）。",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableChartDsl,
                            onCheckedChange = { enabled ->
                                haptics.tick()
                                onUpdateSettings(settings.copy(enableChartDsl = enabled))
                            }
                        )
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "允许输出思维导图 / 流程图卡片",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "默认关闭。开启后在知识库与总结中额外注入 ```mindmap 脑图与 ```flow 流程图排版提示词。",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableMindmapDsl,
                            onCheckedChange = { enabled ->
                                haptics.tick()
                                onUpdateSettings(settings.copy(enableMindmapDsl = enabled))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSkeletonCard(
    mode: String,
    label: String,
    subtitle: String,
    selected: Boolean,
    oledDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) cs.primary else cs.outlineVariant,
        animationSpec = tween(180),
        label = "themeCardBorder"
    )
    val cardBg by animateColorAsState(
        targetValue = if (selected) cs.primary.copy(alpha = 0.06f) else cs.surfaceContainerLow,
        animationSpec = tween(180),
        label = "themeCardBg"
    )

    Surface(
        modifier = modifier
            .keJiConfirmPop(selected)
            .clip(RoundedCornerShape(KeJiRadius.Card))
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = cardBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(9.dp))
            ) {
                when (mode) {
                    "system" -> {
                        Row(modifier = Modifier.fillMaxSize()) {
                            ThemeMiniCanvas(
                                bg = backgroundLight,
                                rail = surfaceContainerLowLight,
                                paper = surfaceLight,
                                primary = cs.primary,
                                outline = outlineVariantLight,
                                isLeftOnly = true,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            ThemeMiniCanvas(
                                bg = if (oledDark) backgroundOled else backgroundDark,
                                rail = if (oledDark) surfaceContainerLowOled else surfaceContainerLowDark,
                                paper = if (oledDark) surfaceOled else surfaceDark,
                                primary = androidx.compose.ui.graphics.lerp(cs.primary, Color.White, .42f),
                                outline = if (oledDark) outlineVariantOled else outlineVariantDark,
                                isRightOnly = true,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                    "dark" -> ThemeMiniCanvas(
                        bg = if (oledDark) backgroundOled else backgroundDark,
                        rail = if (oledDark) surfaceContainerLowOled else surfaceContainerLowDark,
                        paper = if (oledDark) surfaceOled else surfaceDark,
                        primary = androidx.compose.ui.graphics.lerp(cs.primary, Color.White, .42f),
                        outline = if (oledDark) outlineVariantOled else outlineVariantDark,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> ThemeMiniCanvas(
                        bg = backgroundLight,
                        rail = surfaceContainerLowLight,
                        paper = surfaceLight,
                        primary = cs.primary,
                        outline = outlineVariantLight,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = cs.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "已选中",
                                tint = cs.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ThemeMiniCanvas(
    bg: Color,
    rail: Color,
    paper: Color,
    primary: Color,
    outline: Color,
    isLeftOnly: Boolean = false,
    isRightOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(bg)
            .border(0.75.dp, outline)
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!isRightOnly) {
            Column(
                modifier = Modifier
                    .width(if (isLeftOnly) 11.dp else 14.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(rail)
                    .padding(2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(primary)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(outline)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(outline)
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(5.dp))
                .background(paper)
                .border(0.6.dp, outline, RoundedCornerShape(5.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(primary)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(outline)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(outline.copy(alpha = 0.75f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(primary.copy(alpha = 0.55f))
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .width(18.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(primary)
            )
        }
    }
}

@Composable
fun FontScaleStepBar(
    currentScale: Float,
    onSelectScale: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val nearestIdx = READING_FONT_SCALE_STEPS.indices.minByOrNull { abs(READING_FONT_SCALE_STEPS[it] - currentScale) } ?: 2
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Control),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier
                .clip(RoundedCornerShape(KeJiRadius.Control))
                .clickable(enabled = nearestIdx > 0) {
                    onSelectScale(READING_FONT_SCALE_STEPS[(nearestIdx - 1).coerceAtLeast(0)])
                }
        ) {
            Text(
                text = "A-",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (nearestIdx > 0) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(cs.surface)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(9.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            READING_FONT_SCALE_STEPS.forEachIndexed { idx, step ->
                val active = idx == nearestIdx
                val lbl = if (abs(step - 1.0f) < 0.02f) "标准" else "${(step * 100).roundToInt()}%"
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (active) cs.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectScale(step) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(KeJiRadius.Control),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier
                .clip(RoundedCornerShape(KeJiRadius.Control))
                .clickable(enabled = nearestIdx < READING_FONT_SCALE_STEPS.lastIndex) {
                    onSelectScale(READING_FONT_SCALE_STEPS[(nearestIdx + 1).coerceAtMost(READING_FONT_SCALE_STEPS.lastIndex)])
                }
        ) {
            Text(
                text = "A+",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (nearestIdx < READING_FONT_SCALE_STEPS.lastIndex) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun SegmentedChoiceRow(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(10.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (key, label) ->
            val active = selectedKey == key
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (active) cs.primary.copy(alpha = 0.12f) else Color.Transparent,
                border = if (active) BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)) else null,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { onSelect(key) }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) cs.primary else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 知识库右上角「Aa 阅读」浮动排版控制台（聚焦局部纸面与排版，不越权改动全局日夜外壳）。
 */
@Composable
fun ReadingQuickControlPopover(
    settings: AppSettings,
    subTab: Int,
    memorizeMode: Boolean,
    revealedCount: Int,
    totalClozeCount: Int,
    hasSlides: Boolean,
    slideCount: Int,
    isWide: Boolean,
    focusReadingMode: Boolean,
    onUpdateSettings: (AppSettings) -> Unit,
    onToggleMemorize: () -> Unit,
    onToggleRevealAllCloze: () -> Unit,
    onInsertSlide: () -> Unit,
    onToggleFocusReading: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberKeJiHaptics()
    val cs = MaterialTheme.colorScheme
    val isDarkShell = cs.surface.luminance() < 0.2f
    val palette = resolvePaperPalette(settings.noteHighlightColorHex, settings.readingPaperTone)

    Column(
        modifier = Modifier
            .width(336.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Aa · 讲义纸面与排版", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (settings.hasCustomReadingTypography()) {
                Text(
                    text = "恢复默认",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.tick()
                            onUpdateSettings(settings.resetReadingTypography())
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        // 局部纸面质感（日间可切纯净白 / 羊皮暖 / 松烟灰；暗夜下锁定为深墨护眼纸面）
        if (isDarkShell) {
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Control),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "暗夜模式下讲义纸面已随全局统一为深墨护眼底色",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PAPER_TONE_PRESETS.forEach { preset ->
                    val active = settings.readingPaperTone == preset.key
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = if (active) cs.primary.copy(alpha = 0.12f) else cs.surfaceContainerLow,
                        border = BorderStroke(1.dp, if (active) cs.primary else cs.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(KeJiRadius.Control))
                            .clickable {
                                haptics.tick()
                                onUpdateSettings(settings.copy(readingPaperTone = preset.key))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(preset.swatchColor)
                                    .border(0.75.dp, cs.outline, CircleShape)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = preset.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) cs.primary else cs.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 字号步进
        FontScaleStepBar(
            currentScale = settings.readingFontScale,
            onSelectScale = { sc ->
                haptics.tick()
                onUpdateSettings(settings.copy(readingFontScale = sc))
            }
        )

        // 字体 + 行距
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("sans" to "黑体", "serif" to "衬线").forEach { (key, lbl) ->
                val active = settings.readingFontFamily == key
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (active) cs.primary.copy(alpha = 0.12f) else cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (active) cs.primary else cs.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(KeJiRadius.Control))
                        .clickable {
                            haptics.tick()
                            onUpdateSettings(settings.copy(readingFontFamily = key))
                        }
                ) {
                    Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = lbl,
                            fontFamily = if (key == "serif") bookFamily else FontFamily.Default,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.primary else cs.onSurface
                        )
                    }
                }
            }
            listOf("compact" to "紧凑", "balanced" to "适中", "relaxed" to "舒朗").forEach { (key, lbl) ->
                val active = settings.readingLineHeightMode == key
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (active) cs.primary.copy(alpha = 0.12f) else cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (active) cs.primary else cs.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(KeJiRadius.Control))
                        .clickable {
                            haptics.tick()
                            onUpdateSettings(settings.copy(readingLineHeightMode = key))
                        }
                ) {
                    Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.primary else cs.onSurface
                        )
                    }
                }
            }
        }

        // 版心宽窄 + 标记形态
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("focused" to "窄版", "standard" to "标准", "wide" to "宽版").forEach { (key, lbl) ->
                val active = settings.readingPageWidthMode == key
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (active) cs.primary.copy(alpha = 0.12f) else cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (active) cs.primary else cs.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(KeJiRadius.Control))
                        .clickable {
                            haptics.tick()
                            onUpdateSettings(settings.copy(readingPageWidthMode = key))
                        }
                ) {
                    Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.primary else cs.onSurface
                        )
                    }
                }
            }
            listOf("accent" to "纯色", "marker" to "荧光", "underline" to "下划线").forEach { (key, lbl) ->
                val active = settings.readingHighlightStyle == key
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (active) cs.primary.copy(alpha = 0.12f) else cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (active) cs.primary else cs.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(KeJiRadius.Control))
                        .clickable {
                            haptics.tick()
                            onUpdateSettings(settings.copy(readingHighlightStyle = key))
                        }
                ) {
                    Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.primary else cs.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 4 颗同温域考点墨水速选
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("考点墨水", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                HIGHLIGHT_COLOR_PRESETS.forEach { preset ->
                    val selected = settings.noteHighlightColorHex.equals(preset.hex, ignoreCase = true)
                    val dotColor = when {
                        preset.lightInk == null -> palette.structuralAccent
                        isDarkShell -> preset.darkInk ?: cs.primary
                        else -> preset.lightInk
                    }
                    Box(
                        modifier = Modifier
                            .size(25.dp)
                            .border(
                                width = if (selected) 1.5.dp else 0.75.dp,
                                color = if (selected) dotColor else cs.outlineVariant,
                                shape = CircleShape
                            )
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .clickable {
                                haptics.tick()
                                onUpdateSettings(settings.copy(noteHighlightColorHex = preset.hex))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = preset.label,
                                tint = if (dotColor.luminance() > 0.55f) Color.Black else Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))

        // 讲义工具操作组
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (subTab == 0) {
                PopoverActionRow(
                    icon = if (memorizeMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    label = if (memorizeMode) "关闭背诵挖空 ($revealedCount/$totalClozeCount)" else "开启背诵挖空模式",
                    active = memorizeMode,
                    onClick = {
                        haptics.tick()
                        onToggleMemorize()
                        onDismiss()
                    }
                )
                if (memorizeMode && totalClozeCount > 0) {
                    val allRevealed = revealedCount >= totalClozeCount
                    PopoverActionRow(
                        icon = Icons.Default.Check,
                        label = if (allRevealed) "全部盖住挖空词" else "一键揭晓全部重点",
                        active = false,
                        onClick = {
                            haptics.tick()
                            onToggleRevealAllCloze()
                            onDismiss()
                        }
                    )
                }
            }
            PopoverActionRow(
                icon = Icons.Default.AddPhotoAlternate,
                label = if (hasSlides) "插入课件/板书图 ($slideCount)" else "插入课件/板书图",
                active = false,
                onClick = {
                    onDismiss()
                    onInsertSlide()
                }
            )
            if (isWide) {
                PopoverActionRow(
                    icon = if (focusReadingMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    label = if (focusReadingMode) "恢复左侧笔记栏" else "专注全屏阅读",
                    active = focusReadingMode,
                    onClick = {
                        haptics.tick()
                        onToggleFocusReading()
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun PopoverActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = if (active) cs.primary.copy(alpha = 0.10f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KeJiRadius.Control))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (active) cs.primary else cs.onSurfaceVariant
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) cs.primary else cs.onSurface
            )
        }
    }
}
