package com.kejipad.app.ui.components

import com.kejipad.app.ui.theme.readableOn
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.paperSageBg
import com.kejipad.app.ui.theme.paperSageBorder
import com.kejipad.app.ui.theme.paperSageSecondary
import com.kejipad.app.ui.theme.paperSageStructuralAccent
import com.kejipad.app.ui.theme.paperSageSubtle
import com.kejipad.app.ui.theme.paperSageText
import com.kejipad.app.ui.theme.paperWarmBg
import com.kejipad.app.ui.theme.paperWarmBorder
import com.kejipad.app.ui.theme.paperWarmSecondary
import com.kejipad.app.ui.theme.paperWarmStructuralAccent
import com.kejipad.app.ui.theme.paperWarmSubtle
import com.kejipad.app.ui.theme.paperWarmText
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Functions
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kejipad.app.export.ChartCanvasRenderer
import com.kejipad.app.export.ChartRenderPalette
import com.kejipad.app.export.FrameworkCanvasRenderer
import com.kejipad.app.export.InlineSpan
import com.kejipad.app.export.LogicChainParser
import com.kejipad.app.export.LogicChainStep
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.storage.RecordedSpanMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val REGEX_TIMESTAMP_CHIP = Regex("\\[(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})]")

data class StudyReadingConfig(
    val memorizeMode: Boolean = false,
    val revealedClozeKeys: Set<String> = emptySet(),
    val onToggleCloze: (String) -> Unit = {},
    val fontScale: Float = 1.0f,
    val fontFamilyMode: String = "sans",
    val lineHeightMode: String = "balanced",
    val pageWidthMode: String = "standard",
    val highlightStyle: String = "accent",
    val paperTone: String = "system",
    val highlightColorHex: String = "",
    val onAskSnippet: ((String) -> Unit)? = null,
    val selectable: Boolean = true,
    val slideAttachments: List<SlideAttachment> = emptyList(),
    val recordedSpans: List<RecordedSpan> = emptyList(),
    val onSlideClick: ((SlideAttachment) -> Unit)? = null,
    val highlightQuote: String = "",
    val highlightNonce: Int = 0,
    val allowedTimestampSeconds: Set<Int>? = null
) {
    val resolvedFontFamily: FontFamily
        get() = if (fontFamilyMode == "serif") bookFamily else FontFamily.Default

    val lineHeightMultiplier: Float
        get() = when (lineHeightMode) {
            "compact" -> 0.88f
            "relaxed" -> 1.18f
            else -> 1.0f
        }

    val paragraphSpacingDp: Int
        get() = when (lineHeightMode) {
            "compact" -> 8
            "relaxed" -> 15
            else -> 11
        }

    val pageMaxWidthDp: Int
        get() = when (pageWidthMode) {
            "focused" -> 660
            "wide" -> 980
            else -> 760
        }
}

private fun parseOptionalHexColor(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val value = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or value) else value
    return Color(argb.toInt())
}

data class PaperThemePalette(
    val paperBg: Color,
    val textColor: Color,
    val secondaryText: Color,
    val subtleSurface: Color,
    val borderColor: Color,
    /** 文档结构骨架色：始终锚定学院蓝（标题竖条/列表点/编号/引用线/表头/公式/时间戳），不随重点墨水变色 */
    val structuralAccent: Color,
    /** 重点批注墨水色：仅作用于加粗重点词与背诵挖空，随纸面色温与暗夜模式自动校准 */
    val emphasisInk: Color
) {
    val accentColor: Color get() = structuralAccent
}

@Composable
fun resolvePaperPalette(
    highlightColorHex: String = "",
    paperTone: String = "system"
): PaperThemePalette {
    val cs = MaterialTheme.colorScheme
    val isDarkShell = cs.surface.luminance() < 0.2f
    val effTone = if (isDarkShell) "system" else paperTone

    val paperBg: Color
    val textColor: Color
    val secondaryText: Color
    val subtleSurface: Color
    val borderColor: Color
    val structuralAccent: Color
    when (effTone) {
        "warm" -> {
            paperBg = paperWarmBg
            textColor = paperWarmText
            secondaryText = paperWarmSecondary
            subtleSurface = paperWarmSubtle
            borderColor = paperWarmBorder
            structuralAccent = cs.primary.readableOn(paperBg)
        }
        "sage" -> {
            paperBg = paperSageBg
            textColor = paperSageText
            secondaryText = paperSageSecondary
            subtleSurface = paperSageSubtle
            borderColor = paperSageBorder
            structuralAccent = cs.primary.readableOn(paperBg)
        }
        else -> {
            paperBg = cs.surface
            textColor = cs.onSurface
            secondaryText = cs.onSurfaceVariant
            subtleSurface = cs.surfaceVariant.copy(alpha = 0.45f)
            borderColor = cs.outlineVariant
            structuralAccent = cs.primary
        }
    }

    val cleanHex = highlightColorHex.trim().uppercase()
    val emphasisInk = when {
        cleanHex.isEmpty() -> structuralAccent
        cleanHex == "#315AC4" -> if (isDarkShell) Color(0xFF91B7FF) else Color(0xFF315AC4)
        cleanHex == "#B45309" || cleanHex == "#D97706" -> when {
            isDarkShell -> Color(0xFFF59E0B)
            effTone == "warm" -> Color(0xFF9A4406)
            else -> Color(0xFFB45309)
        }
        cleanHex == "#0F766E" || cleanHex == "#16A34A" -> when {
            isDarkShell -> Color(0xFF2DD4BF)
            effTone == "warm" -> Color(0xFF115E59)
            else -> Color(0xFF0F766E)
        }
        cleanHex == "#BE123C" || cleanHex == "#E11D48" -> when {
            isDarkShell -> Color(0xFFFB7185)
            effTone == "warm" -> Color(0xFF9F1239)
            else -> Color(0xFFBE123C)
        }
        else -> {
            val parsed = parseOptionalHexColor(cleanHex)
            when {
                parsed == null -> structuralAccent
                isDarkShell && parsed.luminance() < 0.04f -> Color(0xFFE2E8F0)
                else -> parsed.readableOn(paperBg)
            }
        }
    }
    return PaperThemePalette(
        paperBg = paperBg,
        textColor = textColor,
        secondaryText = secondaryText,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        structuralAccent = structuralAccent,
        emphasisInk = emphasisInk
    )
}

internal fun extractTimestampMatches(text: String): List<Pair<String, Int>> {
    return REGEX_TIMESTAMP_CHIP.findAll(text).map { m ->
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val s = m.groupValues[3].toIntOrNull() ?: 0
        m.value to (h * 3600 + min * 60 + s)
    }.toList()
}

internal fun extractHeadingToc(blocks: List<MdBlock>): List<Pair<Int, String>> {
    return blocks.mapIndexedNotNull { idx, block ->
        if (block is MdBlock.Heading) {
            val title = block.spans.joinToString("") { it.text }.trim()
            if (title.isNotBlank()) idx to title else null
        } else null
    }
}

internal fun collectAllClozeKeys(blocks: List<MdBlock>): Set<String> {
    val keys = linkedSetOf<String>()
    blocks.forEachIndexed { bIdx, block ->
        when (block) {
            is MdBlock.Bullet -> block.spans.forEachIndexed { sIdx, s ->
                if (s.bold && s.text.isNotBlank()) keys.add("b${bIdx}_s$sIdx")
            }
            is MdBlock.Numbered -> block.spans.forEachIndexed { sIdx, s ->
                if (s.bold && s.text.isNotBlank()) keys.add("b${bIdx}_s$sIdx")
            }
            is MdBlock.Quote -> block.spans.forEachIndexed { sIdx, s ->
                if (s.bold && s.text.isNotBlank()) keys.add("b${bIdx}_s$sIdx")
            }
            is MdBlock.Paragraph -> block.spans.forEachIndexed { sIdx, s ->
                if (s.bold && s.text.isNotBlank()) keys.add("b${bIdx}_s$sIdx")
            }
            is MdBlock.Table -> block.rows.forEachIndexed { rIdx, row ->
                row.forEachIndexed { cIdx, spans ->
                    spans.forEachIndexed { sIdx, s ->
                        if (s.bold && s.text.isNotBlank()) keys.add("b${bIdx}_r${rIdx}_c${cIdx}_s$sIdx")
                    }
                }
            }
            else -> Unit
        }
    }
    return keys
}

private class QuoteContextMenuSession(
    val dataProvider: TextContextMenuDataProvider
) : TextContextMenuSession {
    private val closeChannel = Channel<Unit>(Channel.CONFLATED)
    override fun close() {
        closeChannel.trySend(Unit)
    }
    suspend fun awaitClose() {
        closeChannel.receive()
    }
}

private val LocalInsideOuterSelectionContainer = staticCompositionLocalOf { false }

internal class SelectionClearController {
    var activeCoords: LayoutCoordinates? = null
    var activeSession: Any? = null
    var onClear: (() -> Unit)? = null

    fun register(coords: LayoutCoordinates?, session: Any?, clear: () -> Unit) {
        if (activeSession != null && activeSession !== session) {
            onClear?.invoke()
        }
        activeCoords = coords
        activeSession = session
        onClear = clear
    }

    fun unregisterIfMatches(session: Any?) {
        if (session != null && activeSession === session) {
            activeSession = null
            activeCoords = null
            onClear = null
        }
    }

    fun clearIfActive() {
        val clear = onClear
        activeSession = null
        activeCoords = null
        onClear = null
        clear?.invoke()
    }
}

internal val LocalSelectionClearController = staticCompositionLocalOf<SelectionClearController?> { null }

@Composable
private fun QuotableSelectionContainer(
    onQuote: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val controller = LocalSelectionClearController.current
    var clearTick by remember { mutableIntStateOf(0) }
    if (onQuote == null) {
        key(clearTick) {
            SelectionContainer(modifier = modifier) {
                CompositionLocalProvider(LocalInsideOuterSelectionContainer provides true) {
                    content()
                }
            }
        }
        return
    }
    val baseClipboard = LocalClipboard.current
    val lookup = LocalTranscriptLookup.current
    val currentOnQuote by rememberUpdatedState(onQuote)
    val pendingQuoteRef = remember { mutableStateOf<((String) -> Unit)?>(null) }
    val density = LocalDensity.current

    val proxyClipboard = remember(baseClipboard) {
        object : Clipboard {
            override val nativeClipboard get() = baseClipboard.nativeClipboard
            override suspend fun getClipEntry(): ClipEntry? = baseClipboard.getClipEntry()
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                val cb = pendingQuoteRef.value
                if (cb != null) {
                    pendingQuoteRef.value = null
                    val quoted = runCatching {
                        clipEntry?.clipData?.let { cd ->
                            if (cd.itemCount > 0) cd.getItemAt(0).text?.toString().orEmpty() else ""
                        }.orEmpty()
                    }.getOrDefault("").trim()
                    if (quoted.isNotBlank()) cb(quoted)
                } else {
                    baseClipboard.setClipEntry(clipEntry)
                }
            }
        }
    }

    var activeSession by remember { mutableStateOf<QuoteContextMenuSession?>(null) }
    var anchorCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val toolbarProvider = remember {
        object : TextContextMenuProvider {
            override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                val session = QuoteContextMenuSession(dataProvider)
                activeSession = session
                controller?.register(anchorCoords, session) {
                    session.close()
                    if (activeSession === session) {
                        activeSession = null
                    }
                    clearTick++
                }
                try {
                    session.awaitClose()
                } finally {
                    controller?.unregisterIfMatches(session)
                    if (activeSession === session) {
                        activeSession = null
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeSession?.let { s ->
                controller?.unregisterIfMatches(s)
                s.close()
            }
            activeSession = null
        }
    }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                anchorCoords = coords
                if (activeSession != null && controller?.activeSession === activeSession) {
                    controller?.activeCoords = coords
                }
            }
        }
    ) {
        CompositionLocalProvider(
            LocalClipboard provides proxyClipboard,
            LocalTextContextMenuToolbarProvider provides toolbarProvider,
            LocalInsideOuterSelectionContainer provides true
        ) {
            key(clearTick) {
                SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                    content()
                }
            }
        }

        activeSession?.let { session ->
            val dataProvider = session.dataProvider
            val menuData = dataProvider.data()
            val items = menuData.components.filterIsInstance<TextContextMenuItem>()
            val copyItem = items.firstOrNull { it.key == TextContextMenuKeys.CopyKey }
            val selectAllItem = items.firstOrNull { it.key == TextContextMenuKeys.SelectAllKey }
            if (copyItem != null || selectAllItem != null) {
                val gapPx = with(density) { 10.dp.roundToPx() }
                val marginPx = with(density) { 12.dp.roundToPx() }
                val positionProvider = remember(dataProvider, anchorCoords, gapPx, marginPx) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize
                        ): IntOffset {
                            val localBounds = anchorCoords?.takeIf { it.isAttached }?.let { coords ->
                                runCatching { dataProvider.contentBounds(coords) }.getOrNull()
                            }
                            val selLeft = anchorBounds.left + (localBounds?.left ?: 0f)
                            val selRight = anchorBounds.left + (localBounds?.right ?: anchorBounds.width.toFloat())
                            val selTop = anchorBounds.top + (localBounds?.top ?: 0f)
                            val selBottom = anchorBounds.top + (localBounds?.bottom ?: anchorBounds.height.toFloat())
                            val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                            val x = ((selLeft + selRight) / 2f - popupContentSize.width / 2f)
                                .roundToInt()
                                .coerceIn(marginPx, maxX)
                            val aboveY = (selTop - popupContentSize.height - gapPx).roundToInt()
                            val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
                            val y = if (aboveY >= marginPx) {
                                aboveY
                            } else {
                                (selBottom + gapPx).roundToInt().coerceIn(marginPx, maxY)
                            }
                            return IntOffset(x, y)
                        }
                    }
                }
                Popup(
                    popupPositionProvider = positionProvider,
                    onDismissRequest = { session.close() },
                    properties = PopupProperties(focusable = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        tonalElevation = 0.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (copyItem != null) {
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.clickable {
                                        pendingQuoteRef.value = { raw -> currentOnQuote(raw) }
                                        copyItem.onClick(session)
                                        session.close()
                                    }
                                ) {
                                    Text(
                                        text = "引用提问",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                if (lookup != null) Text(
                                    "找原话",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable {
                                        pendingQuoteRef.value = lookup
                                        copyItem.onClick(session)
                                        session.close()
                                    }.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                                Text(
                                    text = "复制",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            copyItem.onClick(session)
                                            session.close()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            if (selectAllItem != null) {
                                Text(
                                    text = "全选",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            selectAllItem.onClick(session)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeSelectable(
    enabled: Boolean,
    contentKey: Any?,
    modifier: Modifier = Modifier,
    onQuote: ((String) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (!enabled || LocalInsideOuterSelectionContainer.current) {
        Box(modifier = modifier) { content() }
    } else {
        key(contentKey) {
            QuotableSelectionContainer(onQuote = onQuote, modifier = modifier) {
                content()
            }
        }
    }
}

@Composable
fun RichNoteContent(
    markdown: String,
    onTimestampClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    readingConfig: StudyReadingConfig = StudyReadingConfig()
) {
    val blocks = remember(markdown) { NoteExportEngine.parseMarkdownBlocks(markdown) }
    val palette = resolvePaperPalette(readingConfig.highlightColorHex, readingConfig.paperTone)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(readingConfig.paragraphSpacingDp.dp)
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = "暂无笔记正文内容",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
            return@Column
        }
        blocks.forEachIndexed { idx, block ->
            RichNoteBlockItem(
                blockIdx = idx,
                block = block,
                onTimestampClick = onTimestampClick,
                readingConfig = readingConfig,
                palette = palette
            )
        }
    }
}

/**
 * 异步分块解析 + LazyColumn 惰性渲染 + 居中 760dp 纸张版心 + 自由划词 + 背诵挖空模式。
 */
@Composable
fun RichNoteLazyColumn(
    markdown: String,
    onTimestampClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
    listState: LazyListState = rememberLazyListState(),
    readingConfig: StudyReadingConfig = StudyReadingConfig(),
    onBlocksReady: (List<MdBlock>) -> Unit = {},
    headerContent: (@Composable () -> Unit)? = null,
    studyRecordBlockIdx: Int? = null
) {
    val palette = resolvePaperPalette(readingConfig.highlightColorHex, readingConfig.paperTone)
    val animatedPaperBg by animateColorAsState(
        targetValue = palette.paperBg,
        animationSpec = tween(200),
        label = "paperBgAnim"
    )
    val parsedState by produceState(
        initialValue = true to emptyList<MdBlock>(),
        key1 = markdown
    ) {
        val parsed = withContext(Dispatchers.Default) {
            NoteExportEngine.parseMarkdownBlocks(markdown)
        }
        value = false to parsed
    }
    val (isParsing, blocks) = parsedState
    LaunchedEffect(isParsing, blocks) {
        if (!isParsing) onBlocksReady(blocks)
    }

    when {
        isParsing -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .background(palette.paperBg)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("正在排版讲义", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                    listOf(.45f, .93f, .81f, .66f).forEach { fraction ->
                        Box(Modifier.fillMaxWidth(fraction).height(12.dp)
                            .background(palette.secondaryText.copy(alpha = .10f), RoundedCornerShape(6.dp)))
                    }
                }
            }
        }

        blocks.isEmpty() -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .background(palette.paperBg)
                    .padding(contentPadding)
            ) {
                Text(
                    text = "暂无笔记正文内容",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
            }
        }

        else -> {
            val matchedBlockIdx = remember(blocks, readingConfig.highlightQuote, studyRecordBlockIdx) {
                val needle = readingConfig.highlightQuote.trim()
                if (studyRecordBlockIdx != null) {
                    val key = com.kejipad.app.ui.studySourceKey(needle)
                    val block = blocks.getOrNull(studyRecordBlockIdx)
                    if (key.isNotEmpty() && block != null && key in com.kejipad.app.ui.studySourceKey(com.kejipad.app.ui.studyRecordBlockText(block)))
                        studyRecordBlockIdx else -1
                } else if (needle.isEmpty()) -1 else {
                    val keyProbe = needle.take(18)
                    blocks.indexOfFirst { block ->
                        val text = when (block) {
                            is MdBlock.Heading -> block.spans.joinToString("") { it.text }
                            is MdBlock.Paragraph -> block.spans.joinToString("") { it.text }
                            is MdBlock.Bullet -> block.spans.joinToString("") { it.text }
                            is MdBlock.Numbered -> block.spans.joinToString("") { it.text }
                            is MdBlock.Quote -> block.spans.joinToString("") { it.text }
                            is MdBlock.Table -> block.rows.flatten().flatten().joinToString("") { it.text }
                            is MdBlock.LogicChain -> LogicChainParser.formatAsPlainText(block.steps)
                            is MdBlock.CodeBlock -> block.code
                            else -> ""
                        }
                        text.contains(keyProbe, ignoreCase = true) || text.contains(needle, ignoreCase = true)
                    }
                }
            }
            val sweepFraction = remember(readingConfig.highlightQuote, readingConfig.highlightNonce) {
                Animatable(0f)
            }
            val sweepAlpha = remember(readingConfig.highlightQuote, readingConfig.highlightNonce) {
                Animatable(0.32f)
            }
            LaunchedEffect(isParsing, matchedBlockIdx, readingConfig.highlightQuote, readingConfig.highlightNonce) {
                if (!isParsing && matchedBlockIdx >= 0) {
                    val scrollTarget = matchedBlockIdx + if (headerContent != null) 1 else 0
                    kotlinx.coroutines.yield()
                    runCatching { listState.animateScrollToItem((scrollTarget - 1).coerceAtLeast(0)) }
                    sweepFraction.snapTo(0f)
                    sweepAlpha.snapTo(0.34f)
                    sweepFraction.animateTo(1f, animationSpec = tween(720, easing = FastOutSlowInEasing))
                    kotlinx.coroutines.delay(500L)
                    sweepAlpha.animateTo(0.08f, animationSpec = tween(650))
                }
            }
            val sweepColor = keJiColors.warning

            val maxPaperWidth = readingConfig.pageMaxWidthDp.dp
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxWidth()
                    .background(animatedPaperBg),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(readingConfig.paragraphSpacingDp.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (headerContent != null) {
                    item(key = "__header__") {
                        Box(modifier = Modifier.widthIn(max = maxPaperWidth).fillMaxWidth()) {
                            headerContent()
                        }
                    }
                }
                itemsIndexed(blocks, key = { idx, _ -> idx }) { idx, block ->
                    val isMatched = idx == matchedBlockIdx && sweepFraction.value > 0f
                    Box(
                        modifier = Modifier
                            .widthIn(max = maxPaperWidth)
                            .fillMaxWidth()
                            .drawBehind {
                                if (isMatched) {
                                    drawRoundRect(
                                        color = sweepColor.copy(alpha = sweepAlpha.value),
                                        size = Size(size.width * sweepFraction.value, size.height),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                            }
                            .then(if (isMatched) Modifier.padding(horizontal = 6.dp, vertical = 2.dp) else Modifier)
                    ) {
                        RichNoteBlockItem(
                            blockIdx = idx,
                            block = block,
                            onTimestampClick = onTimestampClick,
                            readingConfig = readingConfig,
                            palette = palette
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RichNoteBlockItem(
    blockIdx: Int,
    block: MdBlock,
    onTimestampClick: (Int) -> Unit,
    readingConfig: StudyReadingConfig,
    palette: PaperThemePalette
) {
    val scale = readingConfig.fontScale.coerceIn(0.85f, 1.3f)
    val lineMult = readingConfig.lineHeightMultiplier
    val bodyFontFamily = readingConfig.resolvedFontFamily
    val bodyFontSize = (14.5f * scale).sp
    val bodyLineHeight = (23.5f * scale * lineMult).sp

    when (block) {
        is MdBlock.Heading -> {
            val isMajor = block.level <= 2
            Column {
                Spacer(Modifier.height(if (isMajor) 8.dp else 4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(if (isMajor) 22.dp else 17.dp)
                            .clip(RoundedCornerShape(KeJiRadius.Badge))
                            .background(palette.accentColor)
                    )
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = block,
                        onQuote = readingConfig.onAskSnippet,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = block.spans,
                                keyPrefix = "b${blockIdx}",
                                isHeading = true,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = (if (isMajor) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall).copy(
                                fontFamily = bodyFontFamily,
                                fontSize = ((if (isMajor) 17f else 15f) * scale).sp,
                                lineHeight = ((if (isMajor) 25f else 22f) * scale * lineMult).sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = palette.textColor
                        )
                    }
                }
            }
        }

        is MdBlock.Bullet -> {
            val plain = remember(block) { block.spans.joinToString("") { it.text } }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        color = palette.accentColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = (15.5f * scale).sp
                    )
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = block,
                        onQuote = readingConfig.onAskSnippet,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = block.spans,
                                keyPrefix = "b${blockIdx}",
                                isHeading = false,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = bodyFontFamily,
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette, readingConfig.allowedTimestampSeconds)
            }
        }

        is MdBlock.Numbered -> {
            val plain = remember(block) { block.spans.joinToString("") { it.text } }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = block.prefix,
                        color = palette.accentColor,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = bodyFontFamily, fontSize = bodyFontSize)
                    )
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = block,
                        onQuote = readingConfig.onAskSnippet,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = block.spans,
                                keyPrefix = "b${blockIdx}",
                                isHeading = false,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = bodyFontFamily,
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette, readingConfig.allowedTimestampSeconds)
            }
        }

        is MdBlock.Quote -> {
            val plain = remember(block) { block.spans.joinToString("") { it.text } }
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Control),
                color = palette.accentColor.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = block,
                        onQuote = readingConfig.onAskSnippet,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = block.spans,
                                keyPrefix = "b${blockIdx}",
                                isHeading = false,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = bodyFontFamily,
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight
                            ),
                            color = palette.textColor
                        )
                    }
                }
            }
        }

        is MdBlock.Paragraph -> {
            val singleCodeSpan = block.spans.singleOrNull()?.takeIf { it.code && it.text.contains('\n') }
            if (singleCodeSpan != null) {
                RichCodeBlock(
                    language = "",
                    code = singleCodeSpan.text,
                    readingConfig = readingConfig,
                    palette = palette
                )
            } else {
            val plain = remember(block) { block.spans.joinToString("") { it.text } }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = block,
                        onQuote = readingConfig.onAskSnippet,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = block.spans,
                                keyPrefix = "b${blockIdx}",
                                isHeading = false,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = bodyFontFamily,
                                fontSize = bodyFontSize,
                                lineHeight = (24.5f * scale * lineMult).sp
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette, readingConfig.allowedTimestampSeconds)
            }
            }
        }

        is MdBlock.Formula -> {
            val stages = remember(block.latex) { formulaStages(block.latex) }
            var step by remember(block.latex) { mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth()) {
            if (stages.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.TextButton(onClick = { step = if (step == 0) 1 else 0 }) {
                    Text(if (step == 0) "逐步看等式" else "显示完整等式")
                }
                if (step > 0) {
                    androidx.compose.material3.TextButton({ step-- }, enabled = step > 1) { Text("上一步") }
                    Text("$step / ${stages.size}")
                    androidx.compose.material3.TextButton({ step++ }, enabled = step < stages.size) { Text("下一步") }
                }
            }
            LatexFormulaBlock(
                latex = if (step == 0) block.latex else stages[step - 1],
                textColor = palette.textColor,
                containerColor = palette.subtleSurface,
                fontScale = scale
            )
            }
        }

        is MdBlock.Chart -> {
            val spec = block.spec
            if (spec != null) {
                val density = LocalDensity.current
                val chartPalette = rememberThemeChartPalette(palette)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(235.dp)
                ) {
                    val scalePx = density.density
                    drawIntoCanvas { canvas ->
                        ChartCanvasRenderer.drawChart(
                            canvas = canvas.nativeCanvas,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spec = spec,
                            palette = chartPalette,
                            scaleFactor = scalePx * 0.95f
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = palette.subtleSurface,
                    border = BorderStroke(1.dp, palette.borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = block.rawJson,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        is MdBlock.Framework -> {
            val spec = block.spec
            if (spec != null) {
                val density = LocalDensity.current
                val chartPalette = rememberThemeChartPalette(palette)
                val heightDp = remember(spec) { FrameworkCanvasRenderer.estimateHeightDp(spec) }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heightDp.dp)
                ) {
                    val scalePx = density.density
                    drawIntoCanvas { canvas ->
                        FrameworkCanvasRenderer.drawFramework(
                            canvas = canvas.nativeCanvas,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spec = spec,
                            palette = chartPalette,
                            scaleFactor = scalePx * 0.95f
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = palette.subtleSurface,
                    border = BorderStroke(1.dp, palette.borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = block.rawSource,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        is MdBlock.GeoGebra -> {
            var showGgbDialog by remember { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = palette.subtleSurface,
                border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentColor)
                            Text(
                                text = if (block.appMode == "3d") "GeoGebra 3D 交互演示" else "GeoGebra 数学实验室",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentColor
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = palette.accentColor,
                            modifier = Modifier.clickable { showGgbDialog = true }
                        ) {
                            Text(
                                text = "交互打开",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary.readableOn(palette.accentColor),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    block.commands.forEach { cmd ->
                        Text(
                            text = cmd,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = palette.textColor
                        )
                    }
                }
            }
            if (showGgbDialog) {
                GeoGebraLabDialog(
                    initialCommands = block.commands,
                    initialMode = block.appMode,
                    onDismiss = { showGgbDialog = false }
                )
            }
        }

        is MdBlock.SlideImage -> {
            val att = remember(block.slideId, readingConfig.slideAttachments) {
                readingConfig.slideAttachments.firstOrNull { it.id == block.slideId }
            }
            if (att != null) {
                var expandedAnalysis by remember(att.id) { mutableStateOf(false) }
                var showZoomPreview by remember(att.id) { mutableStateOf(false) }
                val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = att.imagePath) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            val file = File(att.imagePath)
                            if (!file.exists() || file.length() <= 0L) return@runCatching null
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.absolutePath, bounds)
                            var sample = 1
                            while ((bounds.outWidth / sample) > 1280 || (bounds.outHeight / sample) > 1280) {
                                sample *= 2
                            }
                            BitmapFactory.decodeFile(
                                file.absolutePath,
                                BitmapFactory.Options().apply { inSampleSize = sample }
                            )?.asImageBitmap()
                        }.getOrNull()
                    }
                }
                val tsLabel = RecordedSpanMapper.formatDualTimestamp(att.timeSec, readingConfig.recordedSpans)
                val displayTitle = block.caption.ifBlank { att.caption }.ifBlank { "课堂图片" }
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = palette.subtleSurface,
                    border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🖼️ $displayTitle",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (att.timeSourceTag.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                        color = palette.paperBg,
                                        border = BorderStroke(1.dp, palette.borderColor)
                                    ) {
                                        Text(
                                            text = att.timeSourceTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.secondaryText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = palette.accentColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.32f)),
                                modifier = Modifier.clickable { onTimestampClick(att.timeSec) }
                            ) {
                                Text(
                                    text = "▶ $tsLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp!!,
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(KeJiRadius.Control))
                                    .background(palette.paperBg)
                                    .clickable {
                                        val cb = readingConfig.onSlideClick
                                        if (cb != null) cb(att) else showZoomPreview = true
                                    }
                            )
                        }
                        if (att.visionAnalysis.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val preview = remember(att.visionAnalysis) { NoteExportEngine.analysisPreview(att.visionAnalysis) }
                                Text(if (expandedAnalysis) "图片解读   收起" else "图片解读   展开",
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { expandedAnalysis = !expandedAnalysis })
                                if (expandedAnalysis) {
                                    RichNoteContent(NoteExportEngine.analysisMarkdown(att.visionAnalysis), onTimestampClick,
                                        readingConfig = readingConfig.copy(slideAttachments = emptyList(), memorizeMode = false))
                                } else Text(preview, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                    color = palette.secondaryText, style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.clickable { expandedAnalysis = true })
                            }
                        }
                    }
                }
                if (showZoomPreview && bmp != null) {
                    Dialog(
                        onDismissRequest = { showZoomPreview = false },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                                .clip(RoundedCornerShape(KeJiRadius.Container))
                                .background(Color.Black.copy(alpha = 0.92f))
                                .clickable { showZoomPreview = false }
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp!!,
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                            )
                        }
                    }
                }
            }
        }

        is MdBlock.LogicChain -> {
            RichLogicChainBlock(
                steps = block.steps,
                readingConfig = readingConfig,
                palette = palette
            )
        }

        is MdBlock.CodeBlock -> {
            RichCodeBlock(
                language = block.language,
                code = block.code,
                readingConfig = readingConfig,
                palette = palette
            )
        }

        is MdBlock.Table -> {
            RichNoteTable(
                blockIdx = blockIdx,
                table = block,
                readingConfig = readingConfig,
                palette = palette
            )
        }
    }
}

@Composable
private fun RichLogicChainBlock(
    steps: List<LogicChainStep>,
    readingConfig: StudyReadingConfig,
    palette: PaperThemePalette
) {
    val scale = readingConfig.fontScale.coerceIn(0.85f, 1.3f)
    val lineMult = readingConfig.lineHeightMultiplier
    val bodyFontFamily = readingConfig.resolvedFontFamily
    val titleFontSize = (14.5f * scale).sp
    val titleLineHeight = (21.5f * scale * lineMult).sp
    val bodyFontSize = (13.8f * scale).sp
    val bodyLineHeight = (22f * scale * lineMult).sp
    val connectorColor = palette.accentColor.copy(alpha = 0.48f)

    var showPath by remember(steps) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (steps.size > 1) {
            androidx.compose.material3.TextButton(onClick = { showPath = !showPath }) {
                Text(if (showPath) "查看完整卡片" else "分步看逻辑关系")
            }
        }
        if (showPath) {
            LogicPath(steps, readingConfig.onAskSnippet)
            return@Column
        }
        steps.forEachIndexed { idx, step ->
            val isLeadContext = idx == 0 && step.items.isEmpty() && steps.size >= 2
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = if (isLeadContext) palette.accentColor.copy(alpha = 0.055f) else palette.subtleSurface,
                border = BorderStroke(
                    1.dp,
                    if (isLeadContext) palette.accentColor.copy(alpha = 0.24f) else palette.borderColor.copy(alpha = 0.85f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = if (step.items.isEmpty()) 11.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        if (step.badge.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Badge),
                                color = palette.accentColor.copy(alpha = 0.13f)
                            ) {
                                Text(
                                    text = step.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = (11.5f * scale).sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.accentColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        SafeSelectable(
                            enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                            contentKey = "lc_title_${idx}_${step.title}",
                            onQuote = readingConfig.onAskSnippet,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = bodyFontFamily,
                                    fontSize = titleFontSize,
                                    lineHeight = titleLineHeight,
                                    fontWeight = if (isLeadContext) FontWeight.Medium else FontWeight.Bold
                                ),
                                color = palette.textColor
                            )
                        }
                    }

                    if (step.items.isNotEmpty()) {
                        HorizontalDivider(color = palette.borderColor.copy(alpha = 0.55f))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            step.items.forEachIndexed { itemIdx, item ->
                                val indentDp = (item.depth * 18).dp
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = indentDp)
                                        .then(
                                            if (item.depth > 0) {
                                                Modifier
                                                    .drawBehind {
                                                        drawLine(
                                                            color = palette.borderColor.copy(alpha = 0.85f),
                                                            start = Offset(2.dp.toPx(), 2.dp.toPx()),
                                                            end = Offset(2.dp.toPx(), size.height - 2.dp.toPx()),
                                                            strokeWidth = 1.5.dp.toPx()
                                                        )
                                                    }
                                                    .padding(start = 10.dp)
                                            } else Modifier
                                        ),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = (8f * scale).dp)
                                            .size(if (item.depth == 0) 5.dp else 4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (item.depth == 0) palette.accentColor.copy(alpha = 0.72f)
                                                else palette.secondaryText.copy(alpha = 0.65f)
                                            )
                                    )
                                    SafeSelectable(
                                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                                        contentKey = "lc_item_${idx}_${itemIdx}_${item.text}",
                                        onQuote = readingConfig.onAskSnippet,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        val annotated = remember(item, palette.accentColor, palette.textColor) {
                                            buildAnnotatedString {
                                                if (item.leadLabel.isNotBlank()) {
                                                    withStyle(
                                                        SpanStyle(
                                                            color = palette.accentColor,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    ) {
                                                        append("${item.leadLabel}：")
                                                    }
                                                }
                                                append(item.text)
                                            }
                                        }
                                        Text(
                                            text = annotated,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = bodyFontFamily,
                                                fontSize = bodyFontSize,
                                                lineHeight = bodyLineHeight
                                            ),
                                            color = if (item.depth == 0) palette.textColor else palette.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (idx < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .padding(start = 26.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Canvas(modifier = Modifier.width(12.dp).fillMaxHeight()) {
                        val cx = size.width / 2f
                        val arrowH = 4.5.dp.toPx()
                        val arrowW = 4.dp.toPx()
                        drawLine(
                            color = connectorColor,
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height - arrowH),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        val tri = Path().apply {
                            moveTo(cx - arrowW, size.height - arrowH)
                            lineTo(cx + arrowW, size.height - arrowH)
                            lineTo(cx, size.height - 1.dp.toPx())
                            close()
                        }
                        drawPath(tri, color = connectorColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun RichCodeBlock(
    language: String,
    code: String,
    readingConfig: StudyReadingConfig,
    palette: PaperThemePalette
) {
    val scale = readingConfig.fontScale.coerceIn(0.85f, 1.3f)
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = palette.subtleSurface,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (language.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.borderColor.copy(alpha = 0.28f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = language,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = palette.secondaryText
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                SafeSelectable(
                    enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                    contentKey = "code_${code.hashCode()}",
                    onQuote = readingConfig.onAskSnippet
                ) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = (12.8f * scale).sp,
                            lineHeight = (19.5f * scale).sp
                        ),
                        color = palette.textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberThemeChartPalette(palette: PaperThemePalette): ChartRenderPalette {
    val tones = keJiColors
    val error = MaterialTheme.colorScheme.error
    return remember(palette, tones, error) {
        ChartRenderPalette(
            backgroundColor = palette.subtleSurface.toArgb(),
            borderColor = palette.borderColor.toArgb(),
            gridColor = palette.borderColor.copy(alpha = 0.5f).toArgb(),
            axisColor = palette.secondaryText.toArgb(),
            textColor = palette.textColor.toArgb(),
            mutedTextColor = palette.secondaryText.toArgb(),
            seriesColors = listOf(
                palette.accentColor.toArgb(),
                tones.warning.toArgb(),
                tones.success.toArgb(),
                error.toArgb(),
                tones.accentPurple.toArgb()
            )
        )
    }
}

@Composable
private fun RichNoteTable(
    blockIdx: Int,
    table: MdBlock.Table,
    readingConfig: StudyReadingConfig,
    palette: PaperThemePalette
) {
    val weights = remember(table) { NoteExportEngine.computeTableColumnWeights(table) }
    val colCount = table.headers.size.coerceAtLeast(1)
    val useHorizontalScroll = colCount > 4
    val headerBg = palette.accentColor.copy(alpha = 0.12f)
    val altRowBg = palette.subtleSurface
    val borderColor = palette.borderColor
    val scale = readingConfig.fontScale.coerceIn(0.85f, 1.3f)
    val lineMult = readingConfig.lineHeightMultiplier
    val cellFontFamily = readingConfig.resolvedFontFamily

    @Composable
    fun TableRowContent(cells: List<List<InlineSpan>>, isHeader: Boolean, isAlt: Boolean, rowIdx: Int) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(
                    when {
                        isHeader -> headerBg
                        isAlt -> altRowBg
                        else -> palette.paperBg
                    }
                )
        ) {
            for (cIdx in 0 until colCount) {
                val cellSpans = cells.getOrElse(cIdx) { emptyList() }
                val cellMod = if (useHorizontalScroll) {
                    Modifier.width((weights.getOrElse(cIdx) { 1f } * 120f).coerceIn(110f, 300f).dp)
                } else {
                    Modifier.weight(weights.getOrElse(cIdx) { 1f })
                }
                Box(
                    modifier = cellMod
                        .fillMaxHeight()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    SafeSelectable(
                        enabled = readingConfig.selectable && !readingConfig.memorizeMode,
                        contentKey = cellSpans,
                        onQuote = readingConfig.onAskSnippet
                    ) {
                        Text(
                            text = buildRichAnnotated(
                                spans = if (isHeader) cellSpans.map { it.copy(bold = true) } else cellSpans,
                                keyPrefix = "b${blockIdx}_r${rowIdx}_c${cIdx}",
                                isHeading = isHeader,
                                readingConfig = readingConfig,
                                palette = palette
                            ),
                            style = (if (isHeader) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall)
                                .copy(
                                    fontFamily = cellFontFamily,
                                    fontSize = ((if (isHeader) 13.5f else 12.5f) * scale).sp,
                                    lineHeight = (19.5f * scale * lineMult).sp
                                ),
                            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                            color = if (isHeader) palette.accentColor else palette.textColor
                        )
                    }
                }
                if (cIdx < colCount - 1) {
                    VerticalDivider(color = borderColor.copy(alpha = 0.7f))
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = palette.paperBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        val innerMod = if (useHorizontalScroll) {
            Modifier.horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxWidth()
        }
        Column(modifier = innerMod) {
            TableRowContent(table.headers, isHeader = true, isAlt = false, rowIdx = -1)
            table.rows.forEachIndexed { rIdx, rowCells ->
                HorizontalDivider(color = borderColor.copy(alpha = 0.7f))
                TableRowContent(rowCells, isHeader = false, isAlt = rIdx % 2 == 1, rowIdx = rIdx)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimestampChipsRow(
    text: String,
    onTimestampClick: (Int) -> Unit,
    palette: PaperThemePalette,
    allowedSeconds: Set<Int>?
) {
    val matches = remember(text, allowedSeconds) { extractTimestampMatches(text).filter { (_, seconds) ->
        allowedSeconds == null || seconds in allowedSeconds
    } }
    if (matches.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(start = 14.dp)
    ) {
        matches.forEach { (label, sec) ->
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Control),
                color = palette.accentColor.copy(alpha = 0.14f),
                modifier = Modifier.clickable { onTimestampClick(sec) }
            ) {
                Text(
                    text = "▶ 定位 $label",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = palette.accentColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun buildRichAnnotated(
    spans: List<InlineSpan>,
    keyPrefix: String = "g",
    isHeading: Boolean = false,
    readingConfig: StudyReadingConfig = StudyReadingConfig(),
    palette: PaperThemePalette = resolvePaperPalette()
): AnnotatedString {
    val structuralColor = palette.structuralAccent
    val emphasisColor = palette.emphasisInk
    val codeBg = palette.subtleSurface
    // 实心不透明混合遮罩 + Transparent 前景文字，彻底杜绝半透明叠加导致文字依然清晰可见
    val clozeMaskBg = lerp(palette.paperBg, emphasisColor, 0.28f)
    val clozeRevealedBg = emphasisColor.copy(alpha = 0.12f)
    val clozeRevealedSoft = emphasisColor.copy(alpha = 0.06f)

    return buildAnnotatedString {
        spans.forEachIndexed { sIdx, s ->
            when {
                s.code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontWeight = FontWeight.Medium,
                        color = structuralColor
                    )
                ) { append(" ${s.text} ") }

                s.math -> withStyle(
                    SpanStyle(
                        fontFamily = bookFamily,
                        fontStyle = FontStyle.Italic,
                        background = codeBg.copy(alpha = 0.7f),
                        color = structuralColor
                    )
                ) { append(" ${s.text} ") }

                s.bold && !isHeading && readingConfig.memorizeMode -> {
                    val key = "${keyPrefix}_s$sIdx"
                    val isRevealed = key in readingConfig.revealedClozeKeys
                    val style = if (isRevealed) {
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = emphasisColor,
                            background = clozeRevealedBg
                        )
                    } else {
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = Color.Transparent,
                            background = clozeMaskBg
                        )
                    }
                    val link = LinkAnnotation.Clickable(
                        tag = "cloze_$key",
                        styles = TextLinkStyles(style = style),
                        linkInteractionListener = {
                            readingConfig.onToggleCloze(key)
                        }
                    )
                    withLink(link) {
                        if (isRevealed) {
                            withStyle(SpanStyle(background = clozeRevealedSoft)) {
                                append(" ${s.text} ")
                            }
                        } else {
                            append(" ${s.text} ")
                        }
                    }
                }

                s.bold && !isHeading -> {
                    val isDarkPaper = palette.paperBg.luminance() < 0.2f
                    val style = when (readingConfig.highlightStyle) {
                        "marker" -> SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textColor,
                            background = emphasisColor.copy(alpha = if (isDarkPaper) 0.28f else 0.16f)
                        )
                        "underline" -> SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = emphasisColor,
                            textDecoration = TextDecoration.Underline
                        )
                        else -> SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = emphasisColor
                        )
                    }
                    withStyle(style) { append(s.text) }
                }

                else -> append(s.text)
            }
        }
    }
}

internal val bookFamily = FontFamily(androidx.compose.ui.text.font.Font(com.kejipad.app.R.font.noto_serif_sc))
