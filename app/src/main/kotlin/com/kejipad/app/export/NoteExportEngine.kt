package com.kejipad.app.export

import com.kejipad.app.model.isAutomatic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.components.LatexCanvasDrawer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.sqrt

data class InlineSpan(
    val text: String,
    val bold: Boolean = false,
    val code: Boolean = false,
    val math: Boolean = false
)

data class TranscriptIntervalBlock(
    val startSec: Int,
    val endSec: Int,
    val segments: List<TranscriptSegment>,
    val combinedText: String
)

data class TranscriptGroupingResult(
    val intervalSec: Int,
    val blocks: List<TranscriptIntervalBlock>
)

enum class ExportDocumentTarget {
    SUMMARY_OUTLINE,
    LECTURE_RECORD
}

sealed class MdBlock {
    data class Heading(val level: Int, val spans: List<InlineSpan>) : MdBlock()
    data class Bullet(val spans: List<InlineSpan>) : MdBlock()
    data class Numbered(val prefix: String, val spans: List<InlineSpan>) : MdBlock()
    data class Quote(val spans: List<InlineSpan>) : MdBlock()
    data class Paragraph(val spans: List<InlineSpan>) : MdBlock()
    data class Formula(val latex: String) : MdBlock()
    data class Chart(val rawJson: String, val spec: ChartSpec?) : MdBlock()
    data class Framework(val rawSource: String, val spec: FrameworkSpec?) : MdBlock()
    data class LogicChain(val steps: List<LogicChainStep>, val rawSource: String) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
    data class GeoGebra(val commands: List<String>, val rawSource: String, val appMode: String = "graphing") : MdBlock()
    data class SlideImage(val slideId: String, val caption: String) : MdBlock()
    data class Table(
        val headers: List<List<InlineSpan>>,
        val rows: List<List<List<InlineSpan>>>
    ) : MdBlock()
}

object NoteExportEngine {

    private val REGEX_HEADING = Regex("^(#{1,6})\\s*(.+)$")
    private val REGEX_QUOTE = Regex("^>\\s*(.+)$")
    private val REGEX_BULLET = Regex("^[-*+•]\\s+(.+)$")
    private val REGEX_NUMBERED = Regex("^(\\d+[.)、])\\s*(.+)$")
    private val REGEX_SLIDE_IMAGE_LINE = Regex("^!\\[([^\\]]*)]\\(slide://([^)\\s]+)\\)$")
    private val REGEX_MD_IMAGE = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
    private val REGEX_MD_LINK = Regex("\\[([^\\]]+)]\\([^)]*\\)")
    private val REGEX_INLINE_SPAN = Regex(
        "(`([^`]+)`|" +
            "\\\\\\(([^\\n]+?)\\\\\\)|" +
            "(?<!\\\\)(?<!\\$)\\$([^$\\n]+?)\\$(?!\\$)|" +
            "(?<!\\*)(?:(?<![A-Za-z0-9_)])\\*\\*|\\*\\*(?![A-Za-z0-9_(]))(?!\\*)([^`\\n]+?)(?<!\\*)(?:(?<![A-Za-z0-9_)])\\*\\*|\\*\\*(?![A-Za-z0-9_(]))(?!\\*)|" +
            "__(.+?)__|" +
            "(?<!\\*)\\*(?![*\\s])([^`\\n*]+?)(?<![*\\s])\\*(?!\\*)|" +
            "(?:\\$\\$([^\\n]+?)\\$\\$|\\\\\\[([^\\n]+?)\\\\\\]))"
    )
    private val REGEX_NESTED_MATH = Regex(
        "\\\\\\(([^\\n]+?)\\\\\\)|" +
            "\\$\\$([^\\n]+?)\\$\\$|" +
            "\\\\\\[([^\\n]+?)\\\\\\]|" +
            "(?<!\\\\)(?<!\\$)\\$([^$\\n]+?)\\$(?!\\$)"
    )
    private val REGEX_RESIDUAL_BOLD = Regex(
        "(?<!\\*)(?:(?<![A-Za-z0-9_)])\\*\\*|\\*\\*(?![A-Za-z0-9_(]))(?!\\*)"
    )
    private val REGEX_TIMESTAMPS = Regex("\\s*(?:\\[(?:\\d{1,2}:)?\\d{1,3}:\\d{2}]\\s*[—–\\-~至]?\\s*)+")
    private val REGEX_PUNCT_SPACE = Regex("\\s+([。，；：！？、,.!?;:])")
    private val REGEX_MULTI_SPACE = Regex(" {2,}")
    private val REGEX_TABLE_SEP_CELL = Regex("^:?-{2,}:?$")

    private val mdBlockCacheLock = Any()
    private val mdBlockLruCache = object : LinkedHashMap<String, List<MdBlock>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<MdBlock>>?): Boolean = size > 24
    }

    fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
        if (markdown.isBlank()) return emptyList()
        val canCache = markdown.length <= 160_000
        if (canCache) {
            synchronized(mdBlockCacheLock) {
                mdBlockLruCache[markdown]?.let { return it }
            }
        }
        val blocks = mutableListOf<MdBlock>()
        val lines = markdown.replace("\r\n", "\n").lines()
        val paraBuf = mutableListOf<String>()

        fun flushPara() {
            if (paraBuf.isNotEmpty()) {
                val joined = paraBuf.joinToString("\n").trim()
                if (joined.isNotBlank()) {
                    blocks.add(MdBlock.Paragraph(parseInlineSpans(joined)))
                }
                paraBuf.clear()
            }
        }

        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx].trim()
            if (line.isBlank()) {
                flushPara()
                idx++
                continue
            }
            if (line == "---" || line == "***" || line == "___") {
                flushPara()
                idx++
                continue
            }

            // 检测栅格围栏代码块（支持 ```chart / ```plot / ```graph 原生矢量图渲染，其余代码平滑保留文本）
            if (line.startsWith("```")) {
                flushPara()
                val fenceLang = line.removePrefix("```").trim().lowercase(Locale.US)
                val bodyBuf = mutableListOf<String>()
                idx++
                while (idx < lines.size) {
                    val rawLine = lines[idx]
                    if (rawLine.trim().startsWith("```")) {
                        idx++
                        break
                    }
                    bodyBuf.add(rawLine)
                    idx++
                }
                val rawBody = bodyBuf.joinToString("\n").trim()
                if (rawBody.isNotBlank()) {
                    val isExplicitFramework = fenceLang in setOf("mindmap", "flow", "flowchart", "tree", "framework")
                    val isExplicitChart = fenceLang in setOf("chart", "plot", "graph")
                    val isExplicitGgb = fenceLang in setOf("geogebra", "ggb")
                    val autoFramework = if (!isExplicitFramework && (fenceLang in setOf("chart", "plot", "graph", "json", ""))) {
                        val trimmedLower = rawBody.lowercase(Locale.US)
                        if (trimmedLower.contains("\"mindmap\"") || trimmedLower.contains("\"flowchart\"") ||
                            (rawBody.startsWith("{") && (rawBody.contains("\"edges\"") || rawBody.contains("\"root\"")))
                        ) {
                            FrameworkDiagramEngine.parse(rawBody, fenceLang)
                        } else null
                    } else null
                    val autoChartSpec = if (!isExplicitChart && !isExplicitFramework && autoFramework == null &&
                        (fenceLang.isBlank() || fenceLang == "json") &&
                        rawBody.contains("\"type\"") &&
                        (rawBody.contains("\"series\"") || rawBody.contains("\"categories\"") || rawBody.contains("\"labels\"") || rawBody.contains("\"r\"") || rawBody.contains("\"fn\""))
                    ) {
                        ChartDslEngine.parse(rawBody)
                    } else null

                    val autoLogicChain = if (!isExplicitFramework && !isExplicitChart && !isExplicitGgb &&
                        autoFramework == null && autoChartSpec == null
                    ) {
                        LogicChainParser.parseIfAsciiLogicTree(rawBody, fenceLang)
                    } else null

                    when {
                        isExplicitFramework || autoFramework != null -> {
                            blocks.add(
                                MdBlock.Framework(
                                    rawSource = rawBody,
                                    spec = autoFramework ?: FrameworkDiagramEngine.parse(rawBody, fenceLang)
                                )
                            )
                        }
                        isExplicitGgb -> {
                            val cmds = rawBody.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("//") && !it.startsWith("#") }
                            val mode = if (cmds.any { it.contains("z=", ignoreCase = true) || it.contains("z =", ignoreCase = true) || it.contains("Surface(", ignoreCase = true) }) "3d" else "graphing"
                            blocks.add(MdBlock.GeoGebra(commands = cmds, rawSource = rawBody, appMode = mode))
                        }
                        isExplicitChart -> {
                            blocks.add(MdBlock.Chart(rawJson = rawBody, spec = ChartDslEngine.parse(rawBody)))
                        }
                        autoChartSpec != null -> {
                            blocks.add(MdBlock.Chart(rawJson = rawBody, spec = autoChartSpec))
                        }
                        autoLogicChain != null -> {
                            blocks.add(MdBlock.LogicChain(steps = autoLogicChain, rawSource = rawBody))
                        }
                        else -> {
                            blocks.add(MdBlock.Paragraph(listOf(InlineSpan(rawBody, code = true))))
                        }
                    }
                }
                continue
            }

            // 检测块级 LaTeX 公式（单行 $$...$$、多行 $$\n...\n$$ 或 \[...\]）
            if (line.startsWith("$$") || line.startsWith("\\[")) {
                flushPara()
                val isBracket = line.startsWith("\\[")
                val closeToken = if (isBracket) "\\]" else "$$"
                val strippedStart = line.removePrefix(if (isBracket) "\\[" else "$$").trim()
                if (strippedStart.endsWith(closeToken) && strippedStart.length > closeToken.length) {
                    val expr = strippedStart.removeSuffix(closeToken).trim()
                    if (expr.isNotBlank()) blocks.add(MdBlock.Formula(expr))
                    idx++
                    continue
                }
                val formulaLines = mutableListOf<String>()
                if (strippedStart.isNotBlank()) formulaLines.add(strippedStart)
                idx++
                while (idx < lines.size) {
                    val cur = lines[idx].trim()
                    if (cur.endsWith(closeToken)) {
                        val tail = cur.removeSuffix(closeToken).trim()
                        if (tail.isNotBlank()) formulaLines.add(tail)
                        idx++
                        break
                    }
                    formulaLines.add(cur)
                    idx++
                }
                val joinedFormula = formulaLines.joinToString(" ").trim()
                if (joinedFormula.isNotBlank()) {
                    blocks.add(MdBlock.Formula(joinedFormula))
                }
                continue
            }

            // 检测 Markdown 表格（支持标准分隔行或连续多行管道符分隔表）
            if (isPotentialTableStart(lines, idx)) {
                flushPara()
                val tableLines = mutableListOf<String>()
                while (idx < lines.size) {
                    val cur = lines[idx].trim()
                    if (cur.isBlank() || !cur.contains('|')) break
                    tableLines.add(cur)
                    idx++
                }
                val parsedTable = parseTableLines(tableLines)
                if (parsedTable != null) {
                    blocks.add(parsedTable)
                } else {
                    tableLines.forEach { paraBuf.add(it) }
                }
                continue
            }

            val headingMatch = REGEX_HEADING.find(line)
            if (headingMatch != null) {
                flushPara()
                val level = headingMatch.groupValues[1].length
                val content = headingMatch.groupValues[2].trim()
                blocks.add(MdBlock.Heading(level, parseInlineSpans(content)))
                idx++
                continue
            }

            val quoteMatch = REGEX_QUOTE.find(line)
            if (quoteMatch != null) {
                flushPara()
                blocks.add(MdBlock.Quote(parseInlineSpans(quoteMatch.groupValues[1].trim())))
                idx++
                continue
            }

            val bulletMatch = REGEX_BULLET.find(line)
            if (bulletMatch != null) {
                flushPara()
                blocks.add(MdBlock.Bullet(parseInlineSpans(bulletMatch.groupValues[1].trim())))
                idx++
                continue
            }

            val numMatch = REGEX_NUMBERED.find(line)
            if (numMatch != null) {
                flushPara()
                blocks.add(MdBlock.Numbered(numMatch.groupValues[1], parseInlineSpans(numMatch.groupValues[2].trim())))
                idx++
                continue
            }

            val slideImgMatch = REGEX_SLIDE_IMAGE_LINE.find(line)
            if (slideImgMatch != null) {
                flushPara()
                blocks.add(
                    MdBlock.SlideImage(
                        slideId = slideImgMatch.groupValues[2].trim(),
                        caption = slideImgMatch.groupValues[1].trim()
                    )
                )
                idx++
                continue
            }

            paraBuf.add(line)
            idx++
        }
        flushPara()
        val result = blocks.toList()
        if (canCache) {
            synchronized(mdBlockCacheLock) {
                mdBlockLruCache[markdown] = result
            }
        }
        return result
    }

    private fun isPotentialTableStart(lines: List<String>, index: Int): Boolean {
        val cur = lines[index].trim()
        if (!cur.contains('|')) return false
        val next = lines.getOrNull(index + 1)?.trim().orEmpty()
        if (isMarkdownTableSeparator(next)) return true
        // 无分隔行兜底：连续 >= 2 行且都至少有 2 个 '|'，防止单行数学绝对值误判
        if (cur.count { it == '|' } >= 2 && next.count { it == '|' } >= 2) {
            val colsCur = splitMarkdownTableRow(cur).size
            val colsNext = splitMarkdownTableRow(next).size
            return colsCur >= 2 && colsCur == colsNext
        }
        return false
    }

    private fun isMarkdownTableSeparator(line: String): Boolean {
        if (!line.contains('-')) return false
        val stripped = line.trim().removePrefix("|").removeSuffix("|")
        if (stripped.isBlank()) return false
        val parts = stripped.split('|').map { it.trim() }
        return parts.isNotEmpty() && parts.all { REGEX_TABLE_SEP_CELL.matches(it) }
    }

    internal fun splitMarkdownTableRow(line: String): List<String> {
        var inner = line.trim()
        if (inner.startsWith("|")) inner = inner.substring(1)
        if (inner.endsWith("|") && !inner.endsWith("\\|")) {
            inner = inner.substring(0, inner.length - 1)
        }
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        var inDollarMath = false
        var inParenMath = false
        while (i < inner.length) {
            val ch = inner[i]
            val next = inner.getOrNull(i + 1)
            when {
                // 仅将 \| 识别为转义竖线，完整保留所有 LaTeX 命令的反斜杠（如 \sum, \frac, \begin{cases}, \\）
                ch == '\\' && next == '|' -> {
                    cur.append('|')
                    i += 2
                }
                ch == '\\' && next == '(' -> {
                    inParenMath = true
                    cur.append("\\(")
                    i += 2
                }
                ch == '\\' && next == ')' -> {
                    inParenMath = false
                    cur.append("\\)")
                    i += 2
                }
                ch == '$' && (i == 0 || inner[i - 1] != '\\') -> {
                    inDollarMath = !inDollarMath
                    cur.append(ch)
                    i++
                }
                ch == '|' && !inDollarMath && !inParenMath -> {
                    cells.add(cur.toString().trim())
                    cur.setLength(0)
                    i++
                }
                else -> {
                    cur.append(ch)
                    i++
                }
            }
        }
        cells.add(cur.toString().trim())
        return cells
    }

    private fun parseTableLines(tableLines: List<String>): MdBlock.Table? {
        val dataRows = tableLines.filterNot { isMarkdownTableSeparator(it) }
        if (dataRows.isEmpty()) return null
        val rawHeaders = splitMarkdownTableRow(dataRows.first())
        if (rawHeaders.size < 2) return null
        val colCount = rawHeaders.size
        val headers = rawHeaders.map { parseInlineSpans(it) }
        val rows = dataRows.drop(1).map { line ->
            val rawCells = splitMarkdownTableRow(line)
            (0 until colCount).map { colIdx ->
                parseInlineSpans(rawCells.getOrElse(colIdx) { "" })
            }
        }
        return MdBlock.Table(headers, rows)
    }

    /**
     * 基于各列内容长度计算平方根平滑列宽权重（避免 4 字首列被长文本列挤压成“浪漫主\n义”式折行）。
     */
    internal fun computeTableColumnWeights(table: MdBlock.Table): List<Float> {
        val colCount = table.headers.size.coerceAtLeast(1)
        val rawWeights = FloatArray(colCount) { colIdx ->
            val headerLen = table.headers[colIdx].sumOf { it.text.length }.coerceAtLeast(2)
            val maxCellLen = table.rows.maxOfOrNull { row ->
                row.getOrNull(colIdx)?.sumOf { it.text.length } ?: 0
            } ?: 0
            val representative = maxOf(headerLen, minOf(maxCellLen, 42)).coerceIn(4, 42)
            sqrt(representative.toDouble()).toFloat()
        }
        val minW = rawWeights.minOrNull()?.coerceAtLeast(1f) ?: 1f
        val maxRatio = if (colCount >= 4) 2.2f else 2.6f
        return rawWeights.map { (it / minW).coerceIn(1f, maxRatio) }
    }

    /**
     * 水位填充式列宽归一化：确保每列不小于 minWidth（受限于总宽均分值），且各列之和严格等于 totalWidth，绝不撑破表格右边框。
     */
    internal fun normalizeColumnWidths(
        weights: List<Float>,
        totalWidth: Float,
        minWidth: Float
    ): List<Float> {
        if (weights.isEmpty()) return emptyList()
        val colCount = weights.size
        val effectiveMin = minOf(minWidth, totalWidth / colCount)
        val safeWeights = weights.map { it.coerceAtLeast(0.1f) }
        val pinned = BooleanArray(colCount)
        val widths = FloatArray(colCount)
        var remainingWidth = totalWidth
        repeat(colCount) {
            val freeWeightSum = safeWeights.indices
                .filter { !pinned[it] }
                .sumOf { safeWeights[it].toDouble() }
                .toFloat()
                .coerceAtLeast(0.1f)
            var newlyPinned = false
            for (i in 0 until colCount) {
                if (!pinned[i]) {
                    val w = remainingWidth * (safeWeights[i] / freeWeightSum)
                    if (w < effectiveMin) {
                        widths[i] = effectiveMin
                        pinned[i] = true
                        remainingWidth -= effectiveMin
                        newlyPinned = true
                    } else {
                        widths[i] = w
                    }
                }
            }
            if (!newlyPinned) return widths.toList()
        }
        return widths.toList()
    }

    internal fun collectSavedStudySessionsForExport(note: ClassNote): List<AiStudySession> {
        val sessions = note.aiStudySessions.mapNotNull { sess ->
            val validTurns = sess.turns.filter { it.answerMarkdown.isNotBlank() && it.errorMsg == null }
            if (validTurns.isEmpty()) null else sess.copy(turns = validTurns)
        }
        val legacyTurns = note.aiQaRecords.filter { it.answerMarkdown.isNotBlank() && it.errorMsg == null }
        return if (legacyTurns.isNotEmpty()) {
            sessions + AiStudySession(
                id = "legacy_inclass_export",
                title = "课中实录与速查记录",
                createdAtText = note.createdAtText,
                turns = legacyTurns
            )
        } else {
            sessions
        }
    }

    private fun appendStyledWithNestedMath(out: MutableList<InlineSpan>, rawInner: String, bold: Boolean) {
        if (!rawInner.contains('$') && !rawInner.contains("\\(") && !rawInner.contains("\\[")) {
            val cleaned = stripResidualSymbols(rawInner)
            if (cleaned.isNotEmpty()) out.add(InlineSpan(cleaned, bold = bold))
            return
        }
        var last = 0
        for (mm in REGEX_NESTED_MATH.findAll(rawInner)) {
            if (mm.range.first > last) {
                val txt = stripResidualSymbols(rawInner.substring(last, mm.range.first))
                if (txt.isNotEmpty()) out.add(InlineSpan(txt, bold = bold))
            }
            val expr = mm.groupValues[1].ifEmpty { mm.groupValues[2] }.ifEmpty { mm.groupValues[3] }.ifEmpty { mm.groupValues[4] }
            val isDollarCandidate = mm.groupValues[4].isNotEmpty()
            if (!isDollarCandidate || LatexMathEngine.isLikelyInlineMath(expr)) {
                out.add(InlineSpan(LatexMathEngine.toReadableUnicode(expr.trim()), bold = bold, math = true))
            } else {
                val txt = stripResidualSymbols(mm.value)
                if (txt.isNotEmpty()) out.add(InlineSpan(txt, bold = bold))
            }
            last = mm.range.last + 1
        }
        if (last < rawInner.length) {
            val tail = stripResidualSymbols(rawInner.substring(last))
            if (tail.isNotEmpty()) out.add(InlineSpan(tail, bold = bold))
        }
    }

    fun parseInlineSpans(raw: String): List<InlineSpan> {
        val cleaned = raw
            .replace(REGEX_MD_IMAGE, "$1")
            .replace(REGEX_MD_LINK, "$1")

        val spans = mutableListOf<InlineSpan>()
        var lastEnd = 0
        for (m in REGEX_INLINE_SPAN.findAll(cleaned)) {
            if (m.range.first > lastEnd) {
                spans.add(InlineSpan(stripResidualSymbols(cleaned.substring(lastEnd, m.range.first))))
            }
            when {
                m.groupValues[2].isNotEmpty() -> spans.add(InlineSpan(m.groupValues[2], code = true))
                m.groupValues[3].isNotEmpty() -> {
                    val rawMath = m.groupValues[3].trim()
                    spans.add(InlineSpan(LatexMathEngine.toReadableUnicode(rawMath), math = true))
                }
                m.groupValues[4].isNotEmpty() -> {
                    val candidate = m.groupValues[4]
                    if (LatexMathEngine.isLikelyInlineMath(candidate)) {
                        spans.add(InlineSpan(LatexMathEngine.toReadableUnicode(candidate), math = true))
                    } else {
                        spans.add(InlineSpan(m.value))
                    }
                }
                m.groupValues[5].isNotEmpty() -> appendStyledWithNestedMath(spans, m.groupValues[5], bold = true)
                m.groupValues[6].isNotEmpty() -> appendStyledWithNestedMath(spans, m.groupValues[6], bold = true)
                m.groupValues[7].isNotEmpty() -> appendStyledWithNestedMath(spans, m.groupValues[7], bold = true)
                m.groupValues[8].isNotEmpty() || m.groupValues[9].isNotEmpty() -> {
                    val rawMath = m.groupValues[8].ifEmpty { m.groupValues[9] }.trim()
                    spans.add(InlineSpan(LatexMathEngine.toReadableUnicode(rawMath), math = true))
                }
            }
            lastEnd = m.range.last + 1
        }
        if (lastEnd < cleaned.length) {
            spans.add(InlineSpan(stripResidualSymbols(cleaned.substring(lastEnd))))
        }
        return spans.filter { it.text.isNotEmpty() }
    }

    private fun stripResidualSymbols(text: String): String {
        return text
            .replace(REGEX_RESIDUAL_BOLD, "")
            .replace("###", "")
            .replace("##", "")
    }

    private fun resolveTargetMarkdown(note: ClassNote, target: ExportDocumentTarget): String {
        return when (target) {
            ExportDocumentTarget.SUMMARY_OUTLINE -> note.summaryMarkdown
            ExportDocumentTarget.LECTURE_RECORD -> note.lectureRecordMarkdown
                .ifBlank { "> 当前笔记暂未生成「课堂记录」。" }
        }
    }

    private fun buildSlideTagText(att: SlideAttachment, fallbackCaption: String): String {
        val label = fallbackCaption.ifBlank { att.caption }.ifBlank { "课堂图片" }
        val src = att.timeSourceTag.trim()
        return if (src.isNotBlank()) {
            "[图片标签] [${formatMmSs(att.timeSec)}] $label（来源：$src）"
        } else {
            "[图片标签] [${formatMmSs(att.timeSec)}] $label"
        }
    }

    fun analysisMarkdown(raw: String): String = buildString {
        var fence = false
        var config = false
        for (line in raw.lines()) {
            if (line.trimStart().startsWith("```")) {
                if (!fence) {
                    fence = true
                    config = line.trim().removePrefix("```").trim().lowercase() in listOf("chart","framework","json","geogebra","mermaid")
                    if (config) appendLine("（图示内容请参照原图）")
                } else {
                    fence = false
                    config = false
                }
            } else if (!config) appendLine(if (fence) "`" + line + "`" else line)
        }
    }.trim()

    fun analysisPreview(raw: String): String = buildString {
        appendBlocksAsPlainText(this, parseMarkdownBlocks(analysisMarkdown(raw)).filterNot { it is MdBlock.SlideImage })
    }.trim().replace("`","").ifBlank { "请参照原图" }

    private fun buildSlideAnalysisText(att: SlideAttachment): String {
        val analysis = att.visionAnalysis.trim()
        return if (analysis.isNotBlank()) {
            "图片解读：${analysisPreview(analysis)}"
        } else {
            "图片解读：暂未生成视觉解读缓存。"
        }
    }

    private data class ScaledDocxImage(
        val bytes: ByteArray,
        val isJpeg: Boolean,
        val cxEmu: Long,
        val cyEmu: Long
    )

    private fun loadScaledSlideImageForDocx(imagePath: String): ScaledDocxImage? {
        if (imagePath.isBlank()) return null
        val file = File(imagePath)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while ((bounds.outWidth / sample) > 1280 || (bounds.outHeight / sample) > 1280) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            try {
                val maxW = 5486400L // ~15.2 cm width inside A4 margin
                val ratio = bmp.height.coerceAtLeast(1).toDouble() / bmp.width.coerceAtLeast(1).toDouble()
                val cy = (maxW * ratio).toLong().coerceIn(1_200_000L, 4_600_000L)
                val cx = if (ratio > 1.25) (cy / ratio).toLong().coerceAtMost(maxW) else maxW
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 86, baos)
                val bytes = baos.toByteArray()
                if (bytes.isEmpty()) null else ScaledDocxImage(bytes, isJpeg = true, cxEmu = cx, cyEmu = cy)
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
    }

    private fun cleanBodyForExport(markdown: String, keepTimestamps: Boolean): String {
        val noSlideRefs = markdown.replace("\r\n", "\n")
            .lines()
            .filterNot { REGEX_SLIDE_IMAGE_LINE.matches(it.trim()) }
            .joinToString("\n")
        return cleanBodyPreservingSlideLines(noSlideRefs, keepTimestamps)
    }

    private fun cleanBodyPreservingSlideLines(markdown: String, keepTimestamps: Boolean): String {
        if (keepTimestamps) return markdown.trim()
        return markdown
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { line ->
                if (REGEX_SLIDE_IMAGE_LINE.matches(line.trim())) {
                    line.trim()
                } else {
                    line.replace(REGEX_TIMESTAMPS, " ")
                        .replace(REGEX_PUNCT_SPACE, "$1")
                        .replace(REGEX_MULTI_SPACE, " ")
                        .trimEnd()
                }
            }
            .trim()
    }

    private fun appendPlainHeader(sb: StringBuilder, note: ClassNote, docTypeLabel: String = "") {
        sb.appendLine("课程：${note.courseName}")
        sb.appendLine(if (docTypeLabel.isNotBlank()) "标题：${note.title}（$docTypeLabel）" else "标题：${note.title}")
        sb.appendLine("时间：${note.createdAtText}    地点：${note.room}")
        sb.appendLine("════════════════════════════════════════")
        sb.appendLine()
    }

    private fun appendBlocksAsPlainText(
        sb: StringBuilder,
        blocks: List<MdBlock>,
        attachmentsById: Map<String, SlideAttachment> = emptyMap(),
        includeSlideImages: Boolean = false,
        renderedSlideIds: MutableSet<String> = mutableSetOf()
    ) {
        for (b in blocks) {
            when (b) {
                is MdBlock.Heading -> {
                    val txt = b.spans.joinToString("") { it.text }
                    sb.appendLine()
                    if (b.level <= 3) {
                        sb.appendLine("【$txt】")
                    } else {
                        sb.appendLine("▸ $txt")
                    }
                }
                is MdBlock.Bullet -> {
                    sb.appendLine("  • ${b.spans.joinToString("") { it.text }}")
                }
                is MdBlock.Numbered -> {
                    sb.appendLine("  ${b.prefix} ${b.spans.joinToString("") { it.text }}")
                }
                is MdBlock.Quote -> {
                    sb.appendLine("  ｜${b.spans.joinToString("") { it.text }}")
                }
                is MdBlock.Paragraph -> {
                    sb.appendLine(b.spans.joinToString("") { it.text })
                    sb.appendLine()
                }
                is MdBlock.Formula -> {
                    sb.appendLine("    ${LatexMathEngine.toReadableUnicode(b.latex)}")
                    sb.appendLine()
                }
                is MdBlock.Chart -> {
                    val summary = b.spec?.let(ChartDslEngine::toPlainSummary) ?: "[图表数据块]\n${b.rawJson}"
                    sb.appendLine(summary)
                    sb.appendLine()
                }
                is MdBlock.Framework -> {
                    val summary = b.spec?.let(FrameworkDiagramEngine::toPlainSummary) ?: "[思维框架]\n${b.rawSource}"
                    sb.appendLine(summary)
                    sb.appendLine()
                }
                is MdBlock.LogicChain -> {
                    sb.appendLine(LogicChainParser.formatAsPlainText(b.steps))
                    sb.appendLine()
                }
                is MdBlock.CodeBlock -> {
                    sb.appendLine(b.code)
                    sb.appendLine()
                }
                is MdBlock.GeoGebra -> {
                    sb.appendLine("[GeoGebra 交互指令（${b.appMode}）]")
                    b.commands.forEach { sb.appendLine("  • $it") }
                    sb.appendLine()
                }
                is MdBlock.SlideImage -> {
                    if (!includeSlideImages) continue
                    val att = attachmentsById[b.slideId]
                    if (att != null) {
                        renderedSlideIds.add(att.id)
                        sb.appendLine(buildSlideTagText(att, b.caption))
                        sb.appendLine("  文件：${att.imagePath}")
                        sb.appendLine("  ${buildSlideAnalysisText(att)}")
                        sb.appendLine()
                    } else if (b.caption.isNotBlank()) {
                        sb.appendLine("[图片标签] ${b.caption}")
                        sb.appendLine()
                    }
                }
                is MdBlock.Table -> {
                    val headerNames = b.headers.map { spans -> spans.joinToString("") { it.text }.trim() }
                    sb.appendLine("【${headerNames.joinToString(" ｜ ")}】")
                    b.rows.forEach { row ->
                        val formattedCells = row.mapIndexedNotNull { cIdx, spans ->
                            val cellTxt = spans.joinToString("") { it.text }.trim()
                            if (cellTxt.isBlank()) return@mapIndexedNotNull null
                            val h = headerNames.getOrElse(cIdx) { "" }
                            if (cIdx == 0) "• $cellTxt"
                            else if (h.isNotBlank()) "$h：$cellTxt"
                            else cellTxt
                        }
                        if (formattedCells.isNotEmpty()) {
                            sb.appendLine("  " + formattedCells.joinToString("；"))
                        }
                    }
                    sb.appendLine()
                }
            }
        }
    }

    fun toCleanPlainText(
        note: ClassNote,
        includeTimestampsInBody: Boolean = false,
        includeAnchorsAppendix: Boolean = false,
        includeAiStudyAppendix: Boolean = false,
        target: ExportDocumentTarget = ExportDocumentTarget.SUMMARY_OUTLINE
    ): String {
        val sb = StringBuilder()
        val isRecord = target == ExportDocumentTarget.LECTURE_RECORD
        appendPlainHeader(sb, note, if (isRecord) "课堂记录" else "")

        val rawBody = resolveTargetMarkdown(note, target)
        val cleanedMd = if (isRecord) {
            cleanBodyPreservingSlideLines(rawBody, includeTimestampsInBody)
        } else {
            cleanBodyForExport(rawBody, includeTimestampsInBody)
        }
        val attachmentsById = note.attachments.associateBy { it.id }
        val renderedSlideIds = mutableSetOf<String>()
        appendBlocksAsPlainText(
            sb = sb,
            blocks = parseMarkdownBlocks(cleanedMd),
            attachmentsById = attachmentsById,
            includeSlideImages = isRecord,
            renderedSlideIds = renderedSlideIds
        )

        if (isRecord) {
            val remaining = note.attachments.filter { it.id !in renderedSlideIds }
            if (remaining.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("【未在正文定位的课堂图片补充】")
                remaining.sortedBy { it.timeSec }.forEach { att ->
                    sb.appendLine(buildSlideTagText(att, att.caption))
                    if (att.imagePath.isNotBlank()) sb.appendLine("  文件：${att.imagePath}")
                    sb.appendLine("  ${buildSlideAnalysisText(att)}")
                    sb.appendLine()
                }
            }
        }

        if (includeAnchorsAppendix && note.anchors.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("【课堂重点时间戳】")
            note.anchors.filterNot { it.isAutomatic() }.forEach { a ->
                sb.appendLine("  [${formatMmSs(a.timeSec)}] ${a.label}")
            }
        }

        if (includeAiStudyAppendix) {
            val sessions = collectSavedStudySessionsForExport(note)
            if (sessions.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("════════════════════════════════════════")
                sb.appendLine("【本课 AI 陪学记录】")
                sessions.forEachIndexed { sIdx, sess ->
                    sb.appendLine()
                    sb.appendLine("▸ 专题 ${sIdx + 1}：${sess.title}（${sess.createdAtText}）")
                    sess.turns.forEachIndexed { tIdx, turn ->
                        sb.appendLine("  Q${tIdx + 1}：${turn.question.trim()}")
                        val ansMd = cleanBodyForExport(turn.answerMarkdown, includeTimestampsInBody)
                        appendBlocksAsPlainText(sb, parseMarkdownBlocks(ansMd))
                    }
                }
            }
        }
        return sb.toString().trim()
    }

    fun exportToMarkdown(
        outputStream: OutputStream,
        note: ClassNote,
        includeTimestampsInBody: Boolean = false,
        includeAnchorsAppendix: Boolean = false,
        includeAiStudyAppendix: Boolean = false,
        target: ExportDocumentTarget = ExportDocumentTarget.SUMMARY_OUTLINE
    ) {
        val isRecord = target == ExportDocumentTarget.LECTURE_RECORD
        val rawBody = resolveTargetMarkdown(note, target)
        val cleanedMd = if (isRecord) {
            cleanBodyPreservingSlideLines(rawBody, includeTimestampsInBody)
        } else {
            cleanBodyForExport(rawBody, includeTimestampsInBody)
        }
        val attachmentsById = note.attachments.associateBy { it.id }
        val renderedSlideIds = mutableSetOf<String>()
        val finalMdBody = if (isRecord) {
            cleanedMd.lines().joinToString("\n") { line ->
                val m = REGEX_SLIDE_IMAGE_LINE.find(line.trim())
                if (m != null) {
                    val slideId = m.groupValues[2].trim()
                    val cap = m.groupValues[1].trim()
                    val att = attachmentsById[slideId]
                    if (att != null) {
                        renderedSlideIds.add(att.id)
                        buildString {
                            if (att.imagePath.isNotBlank()) {
                                appendLine("![${cap.ifBlank { att.caption }}](${att.imagePath})")
                            }
                            appendLine("- **${buildSlideTagText(att, cap)}**")
                            append("> **图片解读**：${att.visionAnalysis.trim().ifBlank { "暂未生成视觉解读缓存。" }}")
                        }
                    } else {
                        "- **[图片标签]** $cap"
                    }
                } else {
                    line
                }
            }
        } else {
            cleanedMd
        }
        val content = buildString {
            appendLine(if (isRecord) "# ${note.title}（课堂记录）" else "# ${note.title}")
            appendLine()
            appendLine("- **课程**：${note.courseName}")
            appendLine("- **时间**：${note.createdAtText}")
            appendLine("- **教室**：${note.room}")
            appendLine()
            appendLine(finalMdBody)
            if (isRecord) {
                val remaining = note.attachments.filter { it.id !in renderedSlideIds }
                if (remaining.isNotEmpty()) {
                    appendLine()
                    appendLine("## 未在正文定位的课堂图片补充")
                    remaining.sortedBy { it.timeSec }.forEach { att ->
                        appendLine()
                        if (att.imagePath.isNotBlank()) {
                            appendLine("![${att.caption.ifBlank { "课堂图片" }}](${att.imagePath})")
                        }
                        appendLine("- **${buildSlideTagText(att, att.caption)}**")
                        appendLine("> **图片解读**：${att.visionAnalysis.trim().ifBlank { "暂未生成视觉解读缓存。" }}")
                    }
                }
            }
            if (includeAnchorsAppendix && note.anchors.isNotEmpty()) {
                appendLine()
                appendLine("## 课堂重点时间戳")
                note.anchors.filterNot { it.isAutomatic() }.forEach { a ->
                    appendLine("- `[${formatMmSs(a.timeSec)}]` ${a.label}")
                }
            }
            if (includeAiStudyAppendix) {
                val sessions = collectSavedStudySessionsForExport(note)
                if (sessions.isNotEmpty()) {
                    appendLine()
                    appendLine("## 本课 AI 陪学记录")
                    sessions.forEachIndexed { sIdx, sess ->
                        appendLine()
                        appendLine("### ${sIdx + 1}. ${sess.title}（${sess.createdAtText}）")
                        sess.turns.forEachIndexed { tIdx, turn ->
                            appendLine()
                            appendLine("#### Q${tIdx + 1}：${turn.question.trim()}")
                            appendLine()
                            appendLine(cleanBodyForExport(turn.answerMarkdown, includeTimestampsInBody))
                        }
                    }
                }
            }
        }
        outputStream.write(content.toByteArray(Charsets.UTF_8))
    }

    fun exportToPlainText(
        outputStream: OutputStream,
        note: ClassNote,
        includeTimestampsInBody: Boolean = false,
        includeAnchorsAppendix: Boolean = false,
        includeAiStudyAppendix: Boolean = false,
        target: ExportDocumentTarget = ExportDocumentTarget.SUMMARY_OUTLINE
    ) {
        outputStream.write(
            toCleanPlainText(
                note = note,
                includeTimestampsInBody = includeTimestampsInBody,
                includeAnchorsAppendix = includeAnchorsAppendix,
                includeAiStudyAppendix = includeAiStudyAppendix,
                target = target
            ).toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * 组装完整 ASR 课堂逐字稿纯文本（可选每段前带 [MM:SS] 时间戳）。
     */
    fun toAsrTranscriptText(
        note: ClassNote,
        includeTimestamps: Boolean = false
    ): String {
        val sb = StringBuilder()
        appendPlainHeader(sb, note)
        sb.appendLine("【ASR 课堂逐字稿】（共 ${note.transcript.size} 段）")
        sb.appendLine()
        if (note.transcript.isEmpty()) {
            sb.appendLine("暂无 ASR 逐字稿内容。")
            return sb.toString().trim()
        }
        note.transcript.forEach { seg ->
            val clean = seg.text.trim()
            if (clean.isNotBlank()) {
                if (includeTimestamps) {
                    sb.appendLine("[${formatMmSs(seg.timeSec)}] $clean")
                } else {
                    sb.appendLine(clean)
                }
            }
        }
        return sb.toString().trim()
    }

    /**
     * 导出 ASR 逐字稿为 UTF-8 纯文本（.txt）。
     */
    fun exportTranscriptToTxt(
        outputStream: OutputStream,
        note: ClassNote,
        includeTimestamps: Boolean = false
    ) {
        outputStream.write(
            toAsrTranscriptText(note, includeTimestamps).toByteArray(Charsets.UTF_8)
        )
    }

    data class ReadingStyle(
        val ink: String = "",
        val serif: Boolean = false,
        val scale: Float = 1f,
        val spacing: Float = 1f,
        val highlight: String = "accent",
        val paper: String = "FFFFFF",
        val resources: android.content.res.Resources? = null
    ) {
        val markerFill: String get() = ink.chunked(2).joinToString("") {
            "%02X".format((it.toInt(16)*0.16 + 255*0.84).toInt())
        }
    }

    internal data class ExportAccentPalette(
        val accentHex: String,
        val strongHex: String,
        val tableHeaderFillHex: String,
        val reading: ReadingStyle = ReadingStyle()
    )

    internal fun resolveExportAccentPalette(highlightColorHex: String): ExportAccentPalette {
        val raw = highlightColorHex.trim().removePrefix("#")
        val hex6 = when {
            raw.length == 6 && raw.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } -> raw.uppercase(Locale.US)
            raw.length == 8 && raw.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } -> raw.substring(2).uppercase(Locale.US)
            else -> return ExportAccentPalette(
                accentHex = "1D4ED8",
                strongHex = "1E3A8A",
                tableHeaderFillHex = "EFF6FF"
            )
        }
        val r = hex6.substring(0, 2).toInt(16)
        val g = hex6.substring(2, 4).toInt(16)
        val b = hex6.substring(4, 6).toInt(16)
        val softR = ((r * 0.10f) + (255f * 0.90f)).toInt().coerceIn(0, 255)
        val softG = ((g * 0.10f) + (255f * 0.90f)).toInt().coerceIn(0, 255)
        val softB = ((b * 0.10f) + (255f * 0.90f)).toInt().coerceIn(0, 255)
        val softHex = String.format(Locale.US, "%02X%02X%02X", softR, softG, softB)
        return ExportAccentPalette(
            accentHex = hex6,
            strongHex = hex6,
            tableHeaderFillHex = softHex
        )
    }

    private fun appendSlideToDocx(
        bodyXml: StringBuilder,
        att: SlideAttachment,
        fallbackCaption: String,
        embeddedImages: MutableList<Pair<String, ByteArray>>,
        palette: ExportAccentPalette
    ) {
        val scaled = loadScaledSlideImageForDocx(att.imagePath)
        if (scaled != null) {
            val imgIdx = embeddedImages.size + 1
            val rId = "rIdChart$imgIdx"
            val ext = if (scaled.isJpeg) "jpg" else "png"
            val fileName = "media/slide_$imgIdx.$ext"
            embeddedImages.add(fileName to scaled.bytes)
            bodyXml.append(
                docxEmbeddedImageParagraph(
                    rId = rId,
                    docPrId = imgIdx,
                    title = fallbackCaption.ifBlank { att.caption },
                    cx = scaled.cxEmu,
                    cy = scaled.cyEmu
                )
            )
        }
        bodyXml.append(
            docxParagraph(palette.reading,
                spans = listOf(InlineSpan(buildSlideTagText(att, fallbackCaption), bold = true)),
                fontSizeHalfPt = 20,
                colorHex = palette.accentHex,
                leftIndentTwips = 240,
                spaceBefore = 60,
                spaceAfter = 40
            )
        )
        bodyXml.append(
            docxParagraph(palette.reading,
                spans = listOf(InlineSpan(buildSlideAnalysisText(att))),
                fontSizeHalfPt = 20,
                colorHex = "475569",
                leftIndentTwips = 240,
                spaceAfter = 120
            )
        )
    }

    private fun appendBlocksToDocx(
        bodyXml: StringBuilder,
        blocks: List<MdBlock>,
        embeddedImages: MutableList<Pair<String, ByteArray>> = mutableListOf(),
        palette: ExportAccentPalette = resolveExportAccentPalette(""),
        attachmentsById: Map<String, SlideAttachment> = emptyMap(),
        includeSlideImages: Boolean = false,
        renderedSlideIds: MutableSet<String> = mutableSetOf()
    ) {
        for (b in blocks) {
            when (b) {
                is MdBlock.Heading -> {
                    val sz = if (b.level <= 2) 28 else 24
                    val color = if (b.level <= 2) palette.accentHex else "0F172A"
                    val boldSpans = b.spans.map { it.copy(bold = true) }
                    bodyXml.append(docxParagraph(palette.reading, boldSpans, fontSizeHalfPt = sz, colorHex = color, spaceBefore = 180, spaceAfter = 100))
                }
                is MdBlock.Bullet -> {
                    val spans = listOf(InlineSpan("•  ")) + b.spans
                    bodyXml.append(docxParagraph(palette.reading, spans, body = true, fontSizeHalfPt = 22, leftIndentTwips = 360, spaceAfter = 80))
                }
                is MdBlock.Numbered -> {
                    val spans = listOf(InlineSpan("${b.prefix} ")) + b.spans
                    bodyXml.append(docxParagraph(palette.reading, spans, body = true, fontSizeHalfPt = 22, leftIndentTwips = 360, spaceAfter = 80))
                }
                is MdBlock.Quote -> {
                    bodyXml.append(docxParagraph(palette.reading, b.spans, body = true, fontSizeHalfPt = 21, colorHex = "475569", leftIndentTwips = 420, spaceAfter = 100))
                }
                is MdBlock.Paragraph -> {
                    bodyXml.append(docxParagraph(palette.reading, b.spans, body = true, fontSizeHalfPt = 22, spaceAfter = 120))
                }
                is MdBlock.Formula -> {
                    val mathText = LatexMathEngine.toReadableUnicode(b.latex)
                    bodyXml.append(
                        docxParagraph(palette.reading,
                            spans = listOf(InlineSpan(mathText, math = true)),
                            fontSizeHalfPt = 23,
                            colorHex = palette.strongHex,
                            leftIndentTwips = 480,
                            spaceBefore = 80,
                            spaceAfter = 120
                        )
                    )
                }
                is MdBlock.Chart -> {
                    val spec = b.spec
                    val pngBytes = if (spec != null) ChartCanvasRenderer.renderChartToPngBytes(spec) else ByteArray(0)
                    if (pngBytes.isNotEmpty() && spec != null) {
                        val imgIdx = embeddedImages.size + 1
                        val rId = "rIdChart$imgIdx"
                        val fileName = "media/chart_$imgIdx.png"
                        embeddedImages.add(fileName to pngBytes)
                        bodyXml.append(docxEmbeddedImageParagraph(rId = rId, docPrId = imgIdx, title = spec.title))
                    } else {
                        val summary = spec?.let(ChartDslEngine::toPlainSummary) ?: b.rawJson
                        bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan(summary)), fontSizeHalfPt = 20, colorHex = "334155", leftIndentTwips = 320, spaceAfter = 100))
                    }
                }
                is MdBlock.Framework -> {
                    val spec = b.spec
                    val pngBytes = if (spec != null) FrameworkCanvasRenderer.renderToPngBytes(spec) else ByteArray(0)
                    if (pngBytes.isNotEmpty() && spec != null) {
                        val imgIdx = embeddedImages.size + 1
                        val rId = "rIdChart$imgIdx"
                        val fileName = "media/chart_$imgIdx.png"
                        embeddedImages.add(fileName to pngBytes)
                        bodyXml.append(docxEmbeddedImageParagraph(rId = rId, docPrId = imgIdx, title = spec.title))
                    } else {
                        val summary = spec?.let(FrameworkDiagramEngine::toPlainSummary) ?: b.rawSource
                        bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan(summary)), fontSizeHalfPt = 20, colorHex = "334155", leftIndentTwips = 320, spaceAfter = 100))
                    }
                }
                is MdBlock.LogicChain -> {
                    b.steps.forEach { step ->
                        val headSpans = buildList {
                            if (step.badge.isNotBlank()) add(InlineSpan("[${step.badge}] ", bold = true))
                            add(InlineSpan(step.title, bold = true))
                        }
                        bodyXml.append(docxParagraph(palette.reading, headSpans, fontSizeHalfPt = 22, colorHex = palette.accentHex, spaceBefore = 100, spaceAfter = 40))
                        step.items.forEach { item ->
                            val itemSpans = buildList {
                                add(InlineSpan("•  "))
                                if (item.leadLabel.isNotBlank()) add(InlineSpan("${item.leadLabel}：", bold = true))
                                add(InlineSpan(item.text))
                            }
                            bodyXml.append(
                                docxParagraph(
                                    palette.reading,
                                    itemSpans,
                                    body = true,
                                    fontSizeHalfPt = 21,
                                    leftIndentTwips = 320 + item.depth * 240,
                                    spaceAfter = 50
                                )
                            )
                        }
                    }
                }
                is MdBlock.CodeBlock -> {
                    bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan(b.code, code = true)), fontSizeHalfPt = 19, colorHex = "334155", leftIndentTwips = 280, spaceAfter = 100))
                }
                is MdBlock.GeoGebra -> {
                    val lineText = "[GeoGebra 交互演示] ${b.commands.joinToString("；")}"
                    bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan(lineText)), fontSizeHalfPt = 20, colorHex = palette.strongHex, leftIndentTwips = 320, spaceAfter = 100))
                }
                is MdBlock.SlideImage -> {
                    if (!includeSlideImages) continue
                    val att = attachmentsById[b.slideId]
                    if (att != null) {
                        renderedSlideIds.add(att.id)
                        appendSlideToDocx(bodyXml, att, b.caption, embeddedImages, palette)
                    } else if (b.caption.isNotBlank()) {
                        bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan("[图片标签] ${b.caption}", bold = true)), fontSizeHalfPt = 20, colorHex = palette.accentHex, spaceAfter = 80))
                    }
                }
                is MdBlock.Table -> {
                    bodyXml.append(docxTable(b, palette))
                }
            }
        }
    }

    fun exportToDocx(
        outputStream: OutputStream,
        note: ClassNote,
        includeTimestampsInBody: Boolean = false,
        includeAnchorsAppendix: Boolean = false,
        includeAiStudyAppendix: Boolean = false,
        highlightColorHex: String = "",
        target: ExportDocumentTarget = ExportDocumentTarget.SUMMARY_OUTLINE,
        reading: ReadingStyle = ReadingStyle()
    ) {
        val isRecord = target == ExportDocumentTarget.LECTURE_RECORD
        val palette = resolveExportAccentPalette(highlightColorHex).copy(reading = reading)
        val rawBody = resolveTargetMarkdown(note, target)
        val cleanedMd = if (isRecord) {
            cleanBodyPreservingSlideLines(rawBody, includeTimestampsInBody)
        } else {
            cleanBodyForExport(rawBody, includeTimestampsInBody)
        }
        val blocks = parseMarkdownBlocks(cleanedMd)
        val bodyXml = StringBuilder()
        val embeddedImages = mutableListOf<Pair<String, ByteArray>>()
        val attachmentsById = note.attachments.associateBy { it.id }
        val renderedSlideIds = mutableSetOf<String>()

        // 文档大标题与元信息
        val titleText = if (isRecord) "${note.title}（课堂记录）" else "${note.title}（课程讲义）"
        bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan(titleText, bold = true)), fontSizeHalfPt = 36, colorHex = palette.strongHex, spaceAfter = 120))
        bodyXml.append(
            docxParagraph(palette.reading,
                listOf(InlineSpan("${note.courseName}  |  ${note.createdAtText}  |  ${note.room}")),
                fontSizeHalfPt = 20,
                colorHex = "64748B",
                spaceAfter = 240
            )
        )

        appendBlocksToDocx(
            bodyXml = bodyXml,
            blocks = blocks,
            embeddedImages = embeddedImages,
            palette = palette,
            attachmentsById = attachmentsById,
            includeSlideImages = isRecord,
            renderedSlideIds = renderedSlideIds
        )

        if (isRecord) {
            val remaining = note.attachments.filter { it.id !in renderedSlideIds }
            if (remaining.isNotEmpty()) {
                bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan("未在正文定位的课堂图片补充", bold = true)), fontSizeHalfPt = 26, colorHex = palette.accentHex, spaceBefore = 220, spaceAfter = 100))
                remaining.sortedBy { it.timeSec }.forEach { att ->
                    appendSlideToDocx(bodyXml, att, att.caption, embeddedImages, palette)
                }
            }
        }

        if (includeAnchorsAppendix && note.anchors.isNotEmpty()) {
            bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan("课堂重点时间戳", bold = true)), fontSizeHalfPt = 26, colorHex = "B45309", spaceBefore = 240, spaceAfter = 100))
            note.anchors.filterNot { it.isAutomatic() }.forEach { a ->
                val spans = listOf(
                    InlineSpan("[${formatMmSs(a.timeSec)}]  ", bold = true),
                    InlineSpan(stripResidualSymbols(a.label))
                )
                bodyXml.append(docxParagraph(palette.reading, spans, fontSizeHalfPt = 21, leftIndentTwips = 320, spaceAfter = 70))
            }
        }

        if (includeAiStudyAppendix) {
            val sessions = collectSavedStudySessionsForExport(note)
            if (sessions.isNotEmpty()) {
                bodyXml.append(docxParagraph(palette.reading, listOf(InlineSpan("本课 AI 陪学记录", bold = true)), fontSizeHalfPt = 28, colorHex = palette.accentHex, spaceBefore = 260, spaceAfter = 120))
                sessions.forEachIndexed { sIdx, sess ->
                    bodyXml.append(
                        docxParagraph(palette.reading,
                            listOf(InlineSpan("${sIdx + 1}. ${sess.title}（${sess.createdAtText}）", bold = true)),
                            fontSizeHalfPt = 24,
                            colorHex = "0F172A",
                            spaceBefore = 180,
                            spaceAfter = 80
                        )
                    )
                    sess.turns.forEachIndexed { tIdx, turn ->
                        bodyXml.append(
                            docxParagraph(palette.reading,
                                listOf(InlineSpan("Q${tIdx + 1}：${turn.question.trim()}", bold = true)),
                                fontSizeHalfPt = 22,
                                colorHex = palette.strongHex,
                                spaceBefore = 120,
                                spaceAfter = 70
                            )
                        )
                        val ansMd = cleanBodyForExport(turn.answerMarkdown, includeTimestampsInBody)
                        appendBlocksToDocx(bodyXml, parseMarkdownBlocks(ansMd), embeddedImages, palette)
                    }
                }
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:background w:color="${reading.paper}"/>
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(outputStream).use { zos ->
            val hasPng = embeddedImages.any { it.first.endsWith(".png", ignoreCase = true) }
            val hasJpg = embeddedImages.any { it.first.endsWith(".jpg", ignoreCase = true) || it.first.endsWith(".jpeg", ignoreCase = true) }
            val imgDefaultTags = buildString {
                if (hasPng) append("\n  <Default Extension=\"png\" ContentType=\"image/png\"/>")
                if (hasJpg) append("\n  <Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>")
            }
            writeZip(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>$imgDefaultTags
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/fontTable.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml"/>
  <Default Extension="odttf" ContentType="application/vnd.openxmlformats-officedocument.obfuscatedFont"/>
</Types>"""
            )
            writeZip(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )
            run {
                val relLines = embeddedImages.mapIndexed { idx, (fileName, _) ->
                    val rId = "rIdChart${idx + 1}"
                    """  <Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="$fileName"/>"""
                }.joinToString("\n")
                writeZip(
                    zos,
                    "word/_rels/document.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rStyle" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rSettings" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>
  <Relationship Id="rFonts" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/fontTable" Target="fontTable.xml"/>
$relLines
</Relationships>"""
                )
                embeddedImages.forEach { (fileName, pngBytes) ->
                    writeZipBytes(zos, "word/$fileName", pngBytes)
                }
            }
            val ns = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            val relNs = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
            val face = if (reading.serif) "Noto Serif SC" else "微软雅黑"
            val fonts = """<w:rFonts w:ascii="$face" w:hAnsi="$face" w:eastAsia="$face" w:cs="$face" w:hint="eastAsia"/>"""
            writeZip(zos, "word/styles.xml", """<w:styles xmlns:w="$ns"><w:docDefaults><w:rPrDefault><w:rPr>$fonts</w:rPr></w:rPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:rPr>$fonts</w:rPr></w:style></w:styles>""")
            writeZip(zos, "word/settings.xml", """<w:settings xmlns:w="$ns"><w:displayBackgroundShape/></w:settings>""")
            var embed = ""
            if (reading.serif && reading.resources != null) {
                val bytes = reading.resources.openRawResource(com.kejipad.app.R.font.noto_serif_sc).use { it.readBytes() }
                val key = java.util.UUID.randomUUID().toString().uppercase()
                val mask = key.replace("-", "").chunked(2).map { it.toInt(16) }.reversed()
                for (index in 0..31) bytes[index] = (bytes[index].toInt() xor mask[index%16]).toByte()
                writeZipBytes(zos,"word/fonts/book.odttf",bytes)
                writeZip(zos,"word/_rels/fontTable.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rBook" Type="$relNs/font" Target="fonts/book.odttf"/></Relationships>""")
                embed = """<w:embedRegular r:id="rBook" w:fontKey="{$key}"/>"""
            }
            writeZip(zos, "word/fontTable.xml", """<w:fonts xmlns:w="$ns" xmlns:r="$relNs"><w:font w:name="$face"><w:altName w:val="${if(reading.serif) "宋体" else "Microsoft YaHei"}"/>$embed</w:font></w:fonts>""")
            writeZip(zos, "word/document.xml", documentXml)
        }
    }

    private fun docxEmbeddedImageParagraph(
        rId: String,
        docPrId: Int,
        title: String,
        cx: Long = 5486400L,
        cy: Long = 3037000L
    ): String {
        val safeTitle = escapeXml(title.ifBlank { "Chart" })
        return """<w:p><w:pPr><w:jc w:val="center"/><w:spacing w:before="100" w:after="140"/></w:pPr><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="$cx" cy="$cy"/><wp:docPr id="$docPrId" name="$safeTitle"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="$docPrId" name="$safeTitle"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
    }

    internal data class PdfLineSlice(
        val startLine: Int,
        val endLine: Int,
        val startY: Float,
        val sliceTopPx: Int,
        val sliceBottomPx: Int,
        val pageOffset: Int
    )

    internal fun computePdfLineSlices(
        lineTops: List<Int>,
        lineBottoms: List<Int>,
        initialY: Float,
        topMargin: Float,
        bottomLimit: Float
    ): List<PdfLineSlice> {
        if (lineTops.isEmpty() || lineTops.size != lineBottoms.size) return emptyList()
        val slices = mutableListOf<PdfLineSlice>()
        var lineIdx = 0
        val totalLines = lineTops.size
        var curY = initialY
        var pageOffset = 0
        while (lineIdx < totalLines) {
            var sliceAvail = bottomLimit - curY
            val firstLineHeight = (lineBottoms[lineIdx] - lineTops[lineIdx]).coerceAtLeast(1)
            if (sliceAvail < firstLineHeight && curY > topMargin) {
                pageOffset++
                curY = topMargin
                sliceAvail = bottomLimit - curY
            }
            val sliceStartTop = lineTops[lineIdx]
            var endLine = lineIdx
            while (endLine + 1 < totalLines) {
                val nextBottom = lineBottoms[endLine + 1]
                if (nextBottom - sliceStartTop <= sliceAvail) {
                    endLine++
                } else {
                    break
                }
            }
            val sliceBottom = lineBottoms[endLine]
            slices.add(
                PdfLineSlice(
                    startLine = lineIdx,
                    endLine = endLine,
                    startY = curY,
                    sliceTopPx = sliceStartTop,
                    sliceBottomPx = sliceBottom,
                    pageOffset = pageOffset
                )
            )
            curY += (sliceBottom - sliceStartTop).toFloat().coerceAtLeast(1f)
            lineIdx = endLine + 1
            if (lineIdx < totalLines) {
                pageOffset++
                curY = topMargin
            }
        }
        return slices
    }

    fun exportToPdf(
        outputStream: OutputStream,
        note: ClassNote,
        includeTimestampsInBody: Boolean = false,
        includeAnchorsAppendix: Boolean = false,
        includeAiStudyAppendix: Boolean = false,
        highlightColorHex: String = "",
        target: ExportDocumentTarget = ExportDocumentTarget.SUMMARY_OUTLINE,
        reading: ReadingStyle = ReadingStyle()
    ) {
        val isRecord = target == ExportDocumentTarget.LECTURE_RECORD
        val attachmentsById = note.attachments.associateBy { it.id }
        val renderedSlideIds = mutableSetOf<String>()
        val palette = resolveExportAccentPalette(highlightColorHex).copy(reading = reading)
        val accentColorInt = Color.parseColor("#${palette.accentHex}")
        val strongColorInt = Color.parseColor("#${palette.strongHex}")
        val headerBgColorInt = Color.parseColor("#${palette.tableHeaderFillHex}")
        val family = if (reading.serif) reading.resources?.getFont(com.kejipad.app.R.font.noto_serif_sc) ?: Typeface.SERIF else Typeface.SANS_SERIF
        fun emphasize(text: SpannableStringBuilder, start: Int) {
            fun applyStyle(value: Any) { text.setSpan(value, start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            if (reading.highlight == "marker" && reading.ink.isNotBlank()) {
                applyStyle(android.text.style.BackgroundColorSpan(Color.parseColor("#" + reading.markerFill)))
            } else {
                applyStyle(ForegroundColorSpan(if (reading.ink.isBlank()) strongColorInt else Color.parseColor("#" + reading.ink)))
                if (reading.highlight == "underline") applyStyle(android.text.style.UnderlineSpan())
            }
        }
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 44f
        val contentWidth = (pageWidth - marginX * 2).toInt()
        val topMargin = 50f
        val bottomLimit = pageHeight - 54f

        val pdf = PdfDocument()
        try {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            canvas.drawColor(Color.parseColor("#" + reading.paper))
            var curY = topMargin

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }

            fun finishPageAndStartNext() {
                canvas.drawText("第 $pageNum 页 · 课记 Pad 课堂笔记", pageWidth / 2f, pageHeight - 24f, footerPaint)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
            canvas.drawColor(Color.parseColor("#" + reading.paper))
                curY = topMargin
            }

            fun drawSpansBlock(
                spans: List<InlineSpan>,
                prefix: String = "",
                textSize: Float,
                colorInt: Int,
                defaultBold: Boolean = false,
                indent: Float = 0f,
                spaceAfter: Float = 8f
            ) {
                val ssb = SpannableStringBuilder()
                if (prefix.isNotEmpty()) {
                    ssb.append(prefix)
                }
                for (sp in spans) {
                    val start = ssb.length
                    ssb.append(sp.text)
                    if (sp.text.isNotEmpty()) {
                        if (!defaultBold && sp.bold) {
                            ssb.setSpan(StyleSpan(Typeface.BOLD), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            emphasize(ssb, start)
                        } else if (sp.code) {
                            ssb.setSpan(TypefaceSpan("monospace"), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            ssb.setSpan(ForegroundColorSpan(Color.parseColor("#0F766E")), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.textSize = textSize * reading.scale
                    this.color = colorInt
                    this.typeface = if (defaultBold) Typeface.create(family, Typeface.BOLD) else family
                }
                val availW = (contentWidth - indent).toInt().coerceAtLeast(100)
                val layout = StaticLayout.Builder.obtain(ssb, 0, ssb.length, tp, availW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.18f * reading.spacing)
                    .build()

                val pageAvailableMax = bottomLimit - topMargin
                if (layout.height <= pageAvailableMax) {
                    if (curY + layout.height > bottomLimit) {
                        finishPageAndStartNext()
                    }
                    canvas.save()
                    canvas.translate(marginX + indent, curY)
                    layout.draw(canvas)
                    canvas.restore()
                    curY += layout.height + spaceAfter
                } else {
                    // 超出单页高度的长段落按行高逐行切片跨页绘制，避免裁切丢字
                    val lineTops = (0 until layout.lineCount).map { layout.getLineTop(it) }
                    val lineBottoms = (0 until layout.lineCount).map { layout.getLineBottom(it) }
                    val slices = computePdfLineSlices(lineTops, lineBottoms, curY, topMargin, bottomLimit)
                    var currentSlicePage = 0
                    slices.forEach { slice ->
                        while (currentSlicePage < slice.pageOffset) {
                            finishPageAndStartNext()
                            currentSlicePage++
                        }
                        canvas.save()
                        canvas.translate(marginX + indent, slice.startY - slice.sliceTopPx)
                        canvas.clipRect(0f, slice.sliceTopPx.toFloat(), availW.toFloat(), slice.sliceBottomPx.toFloat())
                        layout.draw(canvas)
                        canvas.restore()
                        curY = slice.startY + (slice.sliceBottomPx - slice.sliceTopPx).toFloat().coerceAtLeast(1f)
                    }
                    curY += spaceAfter
                }
            }

            fun drawTableBlock(table: MdBlock.Table) {
                val weights = computeTableColumnWeights(table)
                val colWidths = normalizeColumnWidths(weights, contentWidth.toFloat(), 64f)
                val cellPadX = 6f
                val cellPadY = 5f
                val borderPaint = Paint().apply {
                    color = Color.parseColor("#CBD5E1")
                    strokeWidth = 0.8f
                    style = Paint.Style.STROKE
                }
                val headerBgPaint = Paint().apply {
                    color = headerBgColorInt
                    style = Paint.Style.FILL
                }
                val altBgPaint = Paint().apply {
                    color = Color.parseColor("#F8FAFC")
                    style = Paint.Style.FILL
                }

                fun buildRowLayouts(cells: List<List<InlineSpan>>, isHeader: Boolean): Pair<List<StaticLayout>, Float> {
                    val layouts = cells.mapIndexed { colIdx, spans ->
                        val ssb = SpannableStringBuilder()
                        for (sp in spans) {
                            val st = ssb.length
                            ssb.append(sp.text)
                            if (!isHeader && sp.bold && sp.text.isNotEmpty()) {
                                ssb.setSpan(StyleSpan(Typeface.BOLD), st, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                emphasize(ssb, st)
                            }
                        }
                        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            textSize = (if (isHeader) 10.5f else 10f) * reading.scale
                            color = if (isHeader) strongColorInt else Color.parseColor("#1E293B")
                            typeface = if (isHeader) Typeface.create(family, Typeface.BOLD) else family
                        }
                        val availW = (colWidths[colIdx] - cellPadX * 2).toInt().coerceAtLeast(24)
                        StaticLayout.Builder.obtain(ssb, 0, ssb.length, tp, availW)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.12f * reading.spacing)
                            .build()
                    }
                    val rowH = (layouts.maxOfOrNull { it.height } ?: 14) + cellPadY * 2
                    return layouts to rowH
                }

                fun drawRow(layouts: List<StaticLayout>, rowH: Float, isHeader: Boolean, rowIndex: Int) {
                    var x = marginX
                    val y = curY
                    if (isHeader) {
                        canvas.drawRect(marginX, y, marginX + contentWidth, y + rowH, headerBgPaint)
                    } else if (rowIndex % 2 == 1) {
                        canvas.drawRect(marginX, y, marginX + contentWidth, y + rowH, altBgPaint)
                    }
                    layouts.forEachIndexed { colIdx, layout ->
                        val cw = colWidths[colIdx]
                        canvas.drawRect(x, y, x + cw, y + rowH, borderPaint)
                        canvas.save()
                        canvas.translate(x + cellPadX, y + cellPadY)
                        layout.draw(canvas)
                        canvas.restore()
                        x += cw
                    }
                    curY += rowH
                }

                val (headerLayouts, headerH) = buildRowLayouts(table.headers, isHeader = true)
                // Split at each cell's own line boundary, including mixed font heights.
                fun pagedRow(layouts: List<StaticLayout>, height: Float, header: Boolean, row: Int) {
                    val repeatHead = !header && headerH < (bottomLimit - topMargin) / 2
                    fun nextPage() {
                        finishPageAndStartNext()
                        if (repeatHead) drawRow(headerLayouts,headerH,true,-1)
                    }
                    if (curY + height > bottomLimit && curY > topMargin &&
                        height <= bottomLimit - topMargin - (if (repeatHead) headerH else 0f)) nextPage()
                    if (curY + height <= bottomLimit) {
                        drawRow(layouts,height,header,row)
                        return
                    }
                    val starts = IntArray(layouts.size)
                    while (layouts.indices.any { starts[it] < layouts[it].lineCount }) {
                        val available = bottomLimit - curY - 2 * cellPadY
                        val ends = starts.copyOf()
                        var h = 0
                        layouts.forEachIndexed { i,l ->
                            val top = l.getLineTop(starts[i])
                            while (ends[i] < l.lineCount && l.getLineBottom(ends[i]) - top <= available) ends[i]++
                            h = maxOf(h,l.getLineTop(ends[i])-top)
                        }
                        if (h == 0) {
                            check(available < (bottomLimit-topMargin)/2) { "表格字号超出页面" }
                            nextPage()
                            continue
                        }
                        val y = curY
                        val band = h + 2 * cellPadY
                        if (header || row % 2 == 1) canvas.drawRect(marginX,y,marginX+contentWidth,y+band,
                            if (header) headerBgPaint else altBgPaint)
                        var x = marginX
                        layouts.forEachIndexed { i,l ->
                            val width = colWidths[i]
                            canvas.drawRect(x,y,x+width,y+band,borderPaint)
                            if (ends[i] > starts[i]) {
                                val top = l.getLineTop(starts[i])
                                canvas.save()
                                canvas.clipRect(x,y+cellPadY,x+width,y+cellPadY+l.getLineTop(ends[i])-top)
                                canvas.translate(x+cellPadX,y+cellPadY-top)
                                l.draw(canvas)
                                canvas.restore()
                            }
                            starts[i] = ends[i]
                            x += width
                        }
                        curY += band
                        if (layouts.indices.any { starts[it] < layouts[it].lineCount }) nextPage()
                    }
                }
                curY += 2f
                pagedRow(headerLayouts,headerH,true,-1)
                table.rows.forEachIndexed { index, cells ->
                    val (layouts,height) = buildRowLayouts(cells,false)
                    pagedRow(layouts,height,false,index)
                }
                curY += 10f
            }

            fun drawTextBlock(text: String, textSize: Float, colorInt: Int, bold: Boolean, indent: Float = 0f, spaceAfter: Float = 8f) {
                drawSpansBlock(
                    spans = listOf(InlineSpan(text, bold = bold)),
                    textSize = textSize,
                    colorInt = colorInt,
                    defaultBold = bold,
                    indent = indent,
                    spaceAfter = spaceAfter
                )
            }

            fun drawMdBlocks(mdBlocks: List<MdBlock>) {
                for (b in mdBlocks) {
                    when (b) {
                        is MdBlock.Heading -> {
                            val txt = b.spans.joinToString("") { it.text }
                            curY += 6f
                            drawTextBlock(txt, if (b.level <= 2) 14f else 12.5f, accentColorInt, bold = true, spaceAfter = 6f)
                        }
                        is MdBlock.Bullet -> {
                            drawSpansBlock(b.spans, prefix = "•  ", textSize = 11.5f, colorInt = Color.parseColor("#1E293B"), indent = 14f, spaceAfter = 5f)
                        }
                        is MdBlock.Numbered -> {
                            drawSpansBlock(b.spans, prefix = "${b.prefix} ", textSize = 11.5f, colorInt = Color.parseColor("#1E293B"), indent = 14f, spaceAfter = 5f)
                        }
                        is MdBlock.Quote -> {
                            drawSpansBlock(b.spans, textSize = 11f, colorInt = Color.parseColor("#475569"), indent = 16f, spaceAfter = 6f)
                        }
                        is MdBlock.Paragraph -> {
                            drawSpansBlock(b.spans, textSize = 11.5f, colorInt = Color.parseColor("#1E293B"), spaceAfter = 8f)
                        }
                        is MdBlock.Formula -> {
                            val ast = LatexMathEngine.parse(b.latex)
                            val colorInt = Color.parseColor("#0F172A")
                            var fSize = 13.5f
                            var metrics = LatexCanvasDrawer.measure(ast, fSize, colorInt)
                            val maxW = (contentWidth - 28f).coerceAtLeast(120f)
                            if (metrics.width > maxW && metrics.width > 1f) {
                                fSize = (fSize * (maxW / metrics.width)).coerceAtLeast(8.5f)
                                metrics = LatexCanvasDrawer.measure(ast, fSize, colorInt)
                            }
                            val boxH = metrics.height + 16f
                            if (curY + boxH > bottomLimit && curY > topMargin) {
                                finishPageAndStartNext()
                            }
                            val boxBg = Paint().apply {
                                color = Color.parseColor("#F8FAFC")
                                style = Paint.Style.FILL
                            }
                            val boxBorder = Paint().apply {
                                color = Color.parseColor("#CBD5E1")
                                strokeWidth = 0.8f
                                style = Paint.Style.STROKE
                            }
                            val rect = RectF(marginX, curY, marginX + contentWidth, curY + boxH)
                            canvas.drawRoundRect(rect, 6f, 6f, boxBg)
                            canvas.drawRoundRect(rect, 6f, 6f, boxBorder)
                            val drawX = marginX + ((contentWidth - metrics.width) / 2f).coerceAtLeast(10f)
                            val baselineY = curY + 8f + metrics.ascent
                            LatexCanvasDrawer.draw(canvas, ast, drawX, baselineY, fSize, colorInt)
                            curY += boxH + 8f
                        }
                        is MdBlock.Chart -> {
                            val spec = b.spec
                            if (spec != null) {
                                val chartH = 220f
                                if (curY + chartH > bottomLimit && curY > topMargin) {
                                    finishPageAndStartNext()
                                }
                                ChartCanvasRenderer.drawChart(
                                    canvas = canvas,
                                    left = marginX,
                                    top = curY,
                                    width = contentWidth.toFloat(),
                                    height = chartH,
                                    spec = spec,
                                    palette = ChartRenderPalette.lightDefault(),
                                    scaleFactor = 0.85f
                                )
                                curY += chartH + 10f
                            } else {
                                drawTextBlock(b.rawJson, 10f, Color.parseColor("#475569"), bold = false, spaceAfter = 6f)
                            }
                        }
                        is MdBlock.Framework -> {
                            val spec = b.spec
                            if (spec != null) {
                                val fwH = FrameworkCanvasRenderer.estimateHeightDp(spec).coerceIn(180f, 360f)
                                if (curY + fwH > bottomLimit && curY > topMargin) {
                                    finishPageAndStartNext()
                                }
                                FrameworkCanvasRenderer.drawFramework(
                                    canvas = canvas,
                                    left = marginX,
                                    top = curY,
                                    width = contentWidth.toFloat(),
                                    height = fwH,
                                    spec = spec,
                                    palette = ChartRenderPalette.lightDefault(),
                                    scaleFactor = 0.82f
                                )
                                curY += fwH + 10f
                            } else {
                                drawTextBlock(b.rawSource, 10f, Color.parseColor("#475569"), bold = false, spaceAfter = 6f)
                            }
                        }
                        is MdBlock.LogicChain -> {
                            b.steps.forEachIndexed { sIdx, step ->
                                val titleLine = if (step.badge.isNotBlank()) "${step.badge} · ${step.title}" else step.title
                                drawTextBlock(titleLine, 12f, accentColorInt, bold = true, indent = 4f, spaceAfter = 3f)
                                step.items.forEach { item ->
                                    val prefix = if (item.leadLabel.isNotBlank()) "•  ${item.leadLabel}：" else "•  "
                                    drawTextBlock("$prefix${item.text}", 11f, Color.parseColor("#1E293B"), bold = false, indent = 16f + item.depth * 14f, spaceAfter = 3f)
                                }
                                if (sIdx < b.steps.lastIndex) curY += 4f
                            }
                            curY += 6f
                        }
                        is MdBlock.CodeBlock -> {
                            drawTextBlock(b.code, 10f, Color.parseColor("#334155"), bold = false, indent = 10f, spaceAfter = 8f)
                        }
                        is MdBlock.GeoGebra -> {
                            val txt = "[GeoGebra 交互图板] " + b.commands.joinToString("；")
                            drawTextBlock(txt, 10.5f, strongColorInt, bold = false, indent = 12f, spaceAfter = 6f)
                        }
                        is MdBlock.SlideImage -> {
                            if (!isRecord) continue
                            val att = attachmentsById[b.slideId]
                            if (att != null) {
                                renderedSlideIds.add(att.id)
                                runCatching {
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                                    val bmp = if (att.imagePath.isNotBlank() && File(att.imagePath).exists()) {
                                        BitmapFactory.decodeFile(att.imagePath, opts)
                                    } else null
                                    if (bmp != null) {
                                        try {
                                            val maxImgW = contentWidth.toFloat()
                                            val maxImgH = 260f
                                            val scale = minOf(maxImgW / bmp.width.coerceAtLeast(1), maxImgH / bmp.height.coerceAtLeast(1), 1f)
                                            val drawW = bmp.width * scale
                                            val drawH = bmp.height * scale
                                            if (curY + drawH + 14f > bottomLimit && curY > topMargin) {
                                                finishPageAndStartNext()
                                            }
                                            val left = marginX + (contentWidth - drawW) / 2f
                                            canvas.drawBitmap(bmp, null, RectF(left, curY, left + drawW, curY + drawH), null)
                                            curY += drawH + 6f
                                        } finally {
                                            bmp.recycle()
                                        }
                                    }
                                }
                                drawTextBlock(buildSlideTagText(att, b.caption), 10.2f, accentColorInt, bold = true, indent = 8f, spaceAfter = 3f)
                                drawTextBlock(buildSlideAnalysisText(att), 9.8f, Color.parseColor("#475569"), bold = false, indent = 8f, spaceAfter = 10f)
                            } else if (b.caption.isNotBlank()) {
                                drawTextBlock("[图片标签] ${b.caption}", 10.2f, accentColorInt, bold = true, indent = 8f, spaceAfter = 6f)
                            }
                        }
                        is MdBlock.Table -> {
                            drawTableBlock(b)
                        }
                    }
                }
            }

            val pdfTitle = if (isRecord) "${note.title}（课堂记录）" else "${note.title}（课程讲义）"
            drawTextBlock(pdfTitle, 18f, Color.parseColor("#0F172A"), bold = true, spaceAfter = 6f)
            drawTextBlock("${note.courseName} · ${note.createdAtText} · ${note.room}", 10.5f, Color.parseColor("#64748B"), bold = false, spaceAfter = 14f)

            val rawBody = resolveTargetMarkdown(note, target)
            val cleanedMd = if (isRecord) {
                cleanBodyPreservingSlideLines(rawBody, includeTimestampsInBody)
            } else {
                cleanBodyForExport(rawBody, includeTimestampsInBody)
            }
            drawMdBlocks(parseMarkdownBlocks(cleanedMd))

            if (isRecord) {
                val remainingSlides = note.attachments.filter { it.id !in renderedSlideIds }
                if (remainingSlides.isNotEmpty()) {
                    curY += 10f
                    drawTextBlock("未在正文定位的课堂图片补充（共 ${remainingSlides.size} 张）", 13.5f, accentColorInt, bold = true, spaceAfter = 8f)
                    remainingSlides.sortedBy { it.timeSec }.forEach { att ->
                        runCatching {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                            val bmp = if (att.imagePath.isNotBlank() && File(att.imagePath).exists()) {
                                BitmapFactory.decodeFile(att.imagePath, opts)
                            } else null
                            if (bmp != null) {
                                try {
                                    val maxImgW = contentWidth.toFloat()
                                    val maxImgH = 260f
                                    val scale = minOf(maxImgW / bmp.width.coerceAtLeast(1), maxImgH / bmp.height.coerceAtLeast(1), 1f)
                                    val drawW = bmp.width * scale
                                    val drawH = bmp.height * scale
                                    if (curY + drawH + 14f > bottomLimit && curY > topMargin) {
                                        finishPageAndStartNext()
                                    }
                                    val left = marginX + (contentWidth - drawW) / 2f
                                    canvas.drawBitmap(bmp, null, RectF(left, curY, left + drawW, curY + drawH), null)
                                    curY += drawH + 6f
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                        drawTextBlock(buildSlideTagText(att, att.caption), 10.2f, accentColorInt, bold = true, indent = 8f, spaceAfter = 3f)
                        drawTextBlock(buildSlideAnalysisText(att), 9.8f, Color.parseColor("#475569"), bold = false, indent = 8f, spaceAfter = 10f)
                    }
                }
            }

            if (includeAnchorsAppendix && note.anchors.isNotEmpty()) {
                curY += 8f
                drawTextBlock("课堂重点时间戳", 13.5f, Color.parseColor("#B45309"), bold = true, spaceAfter = 6f)
                note.anchors.filterNot { it.isAutomatic() }.forEach { a ->
                    drawTextBlock("[${formatMmSs(a.timeSec)}]  ${stripResidualSymbols(a.label)}", 11f, Color.parseColor("#334155"), bold = false, indent = 12f, spaceAfter = 4f)
                }
            }

            if (includeAiStudyAppendix) {
                val sessions = collectSavedStudySessionsForExport(note)
                if (sessions.isNotEmpty()) {
                    curY += 10f
                    drawTextBlock("本课 AI 陪学记录", 14f, accentColorInt, bold = true, spaceAfter = 8f)
                    sessions.forEachIndexed { sIdx, sess ->
                        curY += 4f
                        drawTextBlock("${sIdx + 1}. ${sess.title}（${sess.createdAtText}）", 12.5f, Color.parseColor("#0F172A"), bold = true, spaceAfter = 6f)
                        sess.turns.forEachIndexed { tIdx, turn ->
                            drawTextBlock("Q${tIdx + 1}：${turn.question.trim()}", 11.5f, strongColorInt, bold = true, spaceAfter = 4f)
                            val ansMd = cleanBodyForExport(turn.answerMarkdown, includeTimestampsInBody)
                            drawMdBlocks(parseMarkdownBlocks(ansMd))
                        }
                    }
                }
            }

            canvas.drawText("第 $pageNum 页 · 课记 Pad 课堂笔记", pageWidth / 2f, pageHeight - 24f, footerPaint)
            pdf.finishPage(page)
            pdf.writeTo(outputStream)
        } finally {
            runCatching { pdf.close() }
        }
    }

    private fun docxParagraph(
        reading: ReadingStyle,
        spans: List<InlineSpan>,
        fontSizeHalfPt: Int = 22,
        colorHex: String = "1E293B",
        leftIndentTwips: Int = 0,
        spaceBefore: Int = 0,
        spaceAfter: Int = 80,
        body: Boolean = false
    ): String {
        val runs = spans.joinToString("") { span ->
            val rPr = buildString {
                append("<w:rPr>")
                val emphasis = body && span.bold && reading.ink.isNotBlank()
                val ink = if (emphasis && reading.highlight != "marker") reading.ink else colorHex
                val size = (fontSizeHalfPt * reading.scale + 0.5f).toInt()
                val west = if (reading.serif) "Times New Roman" else "Calibri"
                val east = if (reading.serif) "Noto Serif SC" else "微软雅黑"
                append("""<w:rFonts w:ascii="$west" w:hAnsi="$west" w:eastAsia="$east" w:hint="eastAsia" w:cs="$west"/>""")
                if (span.bold) append("<w:b/>")
                if (span.math) append("<w:i/>")
                append("""<w:color w:val="$ink"/><w:sz w:val="$size"/><w:szCs w:val="$size"/>""")
                if (emphasis && reading.highlight == "underline") append("""<w:u w:val="single" w:color="$ink"/>""")
                if (emphasis && reading.highlight == "marker") append("""<w:shd w:val="clear" w:fill="${reading.markerFill}"/>""")
                append("</w:rPr>")
            }
            "<w:r>$rPr<w:t xml:space=\"preserve\">${escapeXml(span.text)}</w:t></w:r>"
        }
        val indentXml = if (leftIndentTwips > 0) "<w:ind w:left=\"$leftIndentTwips\"/>" else ""
        return """<w:p><w:pPr><w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="${(320 * reading.spacing).toInt()}" w:lineRule="auto"/>$indentXml</w:pPr>$runs</w:p>"""
    }

    private fun docxTable(table: MdBlock.Table, palette: ExportAccentPalette = resolveExportAccentPalette("")): String {
        val weights = computeTableColumnWeights(table)
        val tableWidthTwips = 9026
        val colTwipsMutable = normalizeColumnWidths(weights, tableWidthTwips.toFloat(), 1150f)
            .map { it.toInt().coerceAtLeast(600) }
            .toMutableList()
        if (colTwipsMutable.isNotEmpty()) {
            val diff = tableWidthTwips - colTwipsMutable.sum()
            val widestIdx = colTwipsMutable.indices.maxByOrNull { colTwipsMutable[it] } ?: 0
            colTwipsMutable[widestIdx] = (colTwipsMutable[widestIdx] + diff).coerceAtLeast(600)
        }
        val colTwips = colTwipsMutable.toList()
        val gridColsXml = colTwips.joinToString("") { "<w:gridCol w:w=\"$it\"/>" }

        fun buildCell(spans: List<InlineSpan>, widthTwips: Int, isHeader: Boolean, isAlt: Boolean): String {
            val shdXml = when {
                isHeader -> "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"${palette.tableHeaderFillHex}\"/>"
                isAlt -> "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F8FAFC\"/>"
                else -> ""
            }
            val effectiveSpans = if (isHeader) spans.map { it.copy(bold = true) } else spans
            val pXml = docxParagraph(palette.reading,
                body = !isHeader,
                spans = effectiveSpans.ifEmpty { listOf(InlineSpan("")) },
                fontSizeHalfPt = if (isHeader) 20 else 19,
                colorHex = if (isHeader) palette.strongHex else "1E293B",
                spaceBefore = 20,
                spaceAfter = 20
            )
            return """<w:tc><w:tcPr><w:tcW w:w="$widthTwips" w:type="dxa"/>$shdXml</w:tcPr>$pXml</w:tc>"""
        }

        val headerRowXml = "<w:tr><w:trPr><w:tblHeader/></w:trPr>" +
            table.headers.mapIndexed { idx, spans -> buildCell(spans, colTwips[idx], isHeader = true, isAlt = false) }.joinToString("") +
            "</w:tr>"

        val dataRowsXml = table.rows.mapIndexed { rIdx, row ->
            "<w:tr>" + row.mapIndexed { cIdx, spans ->
                buildCell(spans, colTwips[cIdx], isHeader = false, isAlt = rIdx % 2 == 1)
            }.joinToString("") + "</w:tr>"
        }.joinToString("")

        return """
            <w:tbl>
              <w:tblPr>
                <w:tblW w:w="$tableWidthTwips" w:type="dxa"/>
                <w:tblBorders>
                  <w:top w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:left w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:bottom w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:right w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:insideH w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
                  <w:insideV w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>
                </w:tblBorders>
                <w:tblCellMar>
                  <w:top w:w="80" w:type="dxa"/>
                  <w:left w:w="110" w:type="dxa"/>
                  <w:bottom w:w="80" w:type="dxa"/>
                  <w:right w:w="110" w:type="dxa"/>
                </w:tblCellMar>
              </w:tblPr>
              <w:tblGrid>$gridColsXml</w:tblGrid>
              $headerRowXml
              $dataRowsXml
            </w:tbl>
            <w:p><w:pPr><w:spacing w:after="100"/></w:pPr></w:p>
        """.trimIndent().replace("\n", "")
    }

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            val validXml10 = cp == 0x9 || cp == 0xA || cp == 0xD ||
                (cp in 0x20..0xD7FF) ||
                (cp in 0xE000..0xFFFD) ||
                (cp in 0x10000..0x10FFFF)
            if (!validXml10) continue
            when (cp) {
                '&'.code -> sb.append("&amp;")
                '<'.code -> sb.append("&lt;")
                '>'.code -> sb.append("&gt;")
                '"'.code -> sb.append("&quot;")
                '\''.code -> sb.append("&apos;")
                else -> sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    private fun writeZip(zos: ZipOutputStream, name: String, content: String) {
        writeZipBytes(zos, name, content.toByteArray(Charsets.UTF_8))
    }

    private fun writeZipBytes(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun formatMmSs(sec: Int): String {
        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
    }

    /**
     * 将逐句 ASR 文稿按自适应时间区间聚合为阅读段落，确保超长课程也稳定控制在 100 行以内，同时保留单句与时间戳定位能力。
     */
    fun groupTranscriptByTimeIntervals(
        segments: List<TranscriptSegment>,
        maxGroups: Int = 75
    ): TranscriptGroupingResult {
        val valid = segments.filter { it.text.isNotBlank() }
        if (valid.isEmpty()) return TranscriptGroupingResult(intervalSec = 60, blocks = emptyList())

        val sorted = valid.sortedBy { it.timeSec.coerceAtLeast(0) }
        val minSec = sorted.first().timeSec.coerceAtLeast(0)
        val maxSec = sorted.last().timeSec.coerceAtLeast(0)

        // 若缺少有效时间戳（如全部为 00:00 的导入文稿），按句数均衡分段避免退化为单卡片过长或数百卡片
        if (maxSec - minSec <= 1) {
            if (sorted.size <= maxGroups && sorted.size <= 15) {
                return TranscriptGroupingResult(
                    intervalSec = 0,
                    blocks = sorted.map { seg ->
                        TranscriptIntervalBlock(seg.timeSec, seg.timeSec, listOf(seg), seg.text.trim())
                    }
                )
            }
            val targetBuckets = maxGroups.coerceIn(1, 40)
            val chunkSize = ((sorted.size + targetBuckets - 1) / targetBuckets).coerceAtLeast(4)
            val chunked = sorted.chunked(chunkSize).map { group ->
                TranscriptIntervalBlock(
                    startSec = group.first().timeSec,
                    endSec = group.last().timeSec,
                    segments = group,
                    combinedText = joinTranscriptGroupText(group)
                )
            }
            return TranscriptGroupingResult(intervalSec = 0, blocks = chunked)
        }

        val candidates = listOf(60, 90, 120, 180, 240, 300, 450, 600, 900)
        val chosenInterval = candidates.firstOrNull { width ->
            sorted.asSequence().map { it.timeSec.coerceAtLeast(0) / width }.distinct().count() <= maxGroups
        } ?: (((maxSec - minSec) / maxGroups.coerceAtLeast(1)) + 30).coerceAtLeast(900)

        val groupedMap = linkedMapOf<Int, MutableList<TranscriptSegment>>()
        sorted.forEach { seg ->
            val bucket = seg.timeSec.coerceAtLeast(0) / chosenInterval
            groupedMap.getOrPut(bucket) { mutableListOf() }.add(seg)
        }

        val blocks = groupedMap.values.map { group ->
            TranscriptIntervalBlock(
                startSec = group.first().timeSec.coerceAtLeast(0),
                endSec = group.last().timeSec.coerceAtLeast(0),
                segments = group,
                combinedText = joinTranscriptGroupText(group)
            )
        }
        return TranscriptGroupingResult(intervalSec = chosenInterval, blocks = blocks)
    }

    internal fun joinTranscriptGroupText(segments: List<TranscriptSegment>): String {
        val sb = StringBuilder()
        segments.forEach { seg ->
            val clean = seg.text.trim()
            if (clean.isBlank()) return@forEach
            if (sb.isNotEmpty()) {
                val lastChar = sb[sb.length - 1]
                if (lastChar !in "。！？；：.!?;:") {
                    sb.append(' ')
                }
            }
            sb.append(clean)
        }
        return sb.toString()
    }
}
