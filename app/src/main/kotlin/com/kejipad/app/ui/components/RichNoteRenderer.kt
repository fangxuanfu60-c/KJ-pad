package com.kejipad.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kejipad.app.export.ChartCanvasRenderer
import com.kejipad.app.export.ChartRenderPalette
import com.kejipad.app.export.FrameworkCanvasRenderer
import com.kejipad.app.export.InlineSpan
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val REGEX_TIMESTAMP_CHIP = Regex("\\[(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})]")

data class StudyReadingConfig(
    val memorizeMode: Boolean = false,
    val revealedClozeKeys: Set<String> = emptySet(),
    val onToggleCloze: (String) -> Unit = {},
    val fontScale: Float = 1.0f,
    val highlightColorHex: String = "",
    val onAskSnippet: ((String) -> Unit)? = null,
    val selectable: Boolean = true
)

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
    val accentColor: Color
)

@Composable
fun resolvePaperPalette(highlightColorHex: String = ""): PaperThemePalette = PaperThemePalette(
    paperBg = MaterialTheme.colorScheme.surface,
    textColor = MaterialTheme.colorScheme.onSurface,
    secondaryText = MaterialTheme.colorScheme.onSurfaceVariant,
    subtleSurface = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    borderColor = MaterialTheme.colorScheme.outlineVariant,
    accentColor = parseOptionalHexColor(highlightColorHex) ?: MaterialTheme.colorScheme.primary
)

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
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        tonalElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (copyItem != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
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
    val palette = resolvePaperPalette(readingConfig.highlightColorHex)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
    headerContent: (@Composable () -> Unit)? = null
) {
    val palette = resolvePaperPalette(readingConfig.highlightColorHex)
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accentColor)
                    Text(
                        text = "正在排版讲义结构...",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText
                    )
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
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxWidth()
                    .background(palette.paperBg),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(11.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (headerContent != null) {
                    item(key = "__header__") {
                        Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                            headerContent()
                        }
                    }
                }
                itemsIndexed(blocks, key = { idx, _ -> idx }) { idx, block ->
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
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
    val bodyFontSize = (14.5f * scale).sp
    val bodyLineHeight = (23.5f * scale).sp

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
                            .clip(RoundedCornerShape(2.dp))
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
                                fontSize = ((if (isMajor) 17f else 15f) * scale).sp,
                                lineHeight = ((if (isMajor) 25f else 22f) * scale).sp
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
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette)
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
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = bodyFontSize)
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
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette)
            }
        }

        is MdBlock.Quote -> {
            val plain = remember(block) { block.spans.joinToString("") { it.text } }
            Surface(
                shape = RoundedCornerShape(10.dp),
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
                                fontSize = bodyFontSize,
                                lineHeight = (24.5f * scale).sp
                            ),
                            color = palette.textColor
                        )
                    }
                }
                TimestampChipsRow(plain, onTimestampClick, palette)
            }
        }

        is MdBlock.Formula -> {
            LatexFormulaBlock(
                latex = block.latex,
                textColor = palette.textColor,
                containerColor = palette.subtleSurface,
                fontScale = scale
            )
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
                    shape = RoundedCornerShape(10.dp),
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
                    shape = RoundedCornerShape(10.dp),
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
                shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(999.dp),
                            color = palette.accentColor,
                            modifier = Modifier.clickable { showGgbDialog = true }
                        ) {
                            Text(
                                text = "交互打开",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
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
private fun rememberThemeChartPalette(palette: PaperThemePalette): ChartRenderPalette {
    return remember(palette) {
        ChartRenderPalette(
            backgroundColor = palette.subtleSurface.toArgb(),
            borderColor = palette.borderColor.toArgb(),
            gridColor = palette.borderColor.copy(alpha = 0.5f).toArgb(),
            axisColor = palette.secondaryText.toArgb(),
            textColor = palette.textColor.toArgb(),
            mutedTextColor = palette.secondaryText.toArgb(),
            seriesColors = listOf(
                palette.accentColor.toArgb(),
                Color(0xFFD97706).toArgb(),
                Color(0xFF059669).toArgb(),
                Color(0xFFDC2626).toArgb(),
                Color(0xFF7C3AED).toArgb()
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
                                    fontSize = ((if (isHeader) 13.5f else 12.5f) * scale).sp,
                                    lineHeight = (19.5f * scale).sp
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
        shape = RoundedCornerShape(12.dp),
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
    palette: PaperThemePalette
) {
    val matches = remember(text) { extractTimestampMatches(text) }
    if (matches.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(start = 14.dp)
    ) {
        matches.forEach { (label, sec) ->
            Surface(
                shape = RoundedCornerShape(8.dp),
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
    val primaryColor = palette.accentColor
    val codeBg = palette.subtleSurface
    val haptic = LocalHapticFeedback.current
    // 实心不透明混合遮罩 + Transparent 前景文字，彻底杜绝半透明叠加导致文字依然清晰可见
    val clozeMaskBg = lerp(palette.paperBg, primaryColor, 0.28f)

    return buildAnnotatedString {
        spans.forEachIndexed { sIdx, s ->
            when {
                s.code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontWeight = FontWeight.Medium,
                        color = primaryColor
                    )
                ) { append(" ${s.text} ") }

                s.math -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        background = codeBg.copy(alpha = 0.7f),
                        color = primaryColor
                    )
                ) { append(" ${s.text} ") }

                s.bold && !isHeading && readingConfig.memorizeMode -> {
                    val key = "${keyPrefix}_s$sIdx"
                    val isRevealed = key in readingConfig.revealedClozeKeys
                    val style = if (isRevealed) {
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                            background = primaryColor.copy(alpha = 0.12f)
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
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            readingConfig.onToggleCloze(key)
                        }
                    )
                    withLink(link) {
                        append(" ${s.text} ")
                    }
                }

                s.bold && !isHeading -> withStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                ) { append(s.text) }

                else -> append(s.text)
            }
        }
    }
}
