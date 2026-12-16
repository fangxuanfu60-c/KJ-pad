package com.kejipad.app.export

import java.util.Locale

/**
 * 逻辑流程树子项（支持多级缩进与短标签分色）。
 */
data class LogicChainItem(
    val depth: Int,
    val leadLabel: String,
    val text: String
)

/**
 * 逻辑流程树主干步骤节点。
 */
data class LogicChainStep(
    val badge: String,
    val title: String,
    val items: List<LogicChainItem>
)

/**
 * ASCII 逻辑流程树解析器：
 * 将 AI 在未标语言/纯文本代码块中手画的 `│ / ▼ / ├─ / └─` 字符树
 * 稳定还原为结构化主干步骤与多级子要点，并严格避免误伤真正的代码块。
 */
object LogicChainParser {

    private val ALLOWED_FENCE_LANGS = setOf(
        "", "text", "txt", "plaintext", "ascii", "diagram", "outline", "markdown", "md"
    )

    private val CODE_LINE_PATTERNS = listOf(
        Regex("^\\s*(def|fun|class|function|package|namespace|struct|enum|interface|trait)\\s+[A-Za-z_]"),
        Regex("^\\s*import\\s+[A-Za-z_][A-Za-z0-9_.*]*"),
        Regex("^\\s*(SELECT|INSERT|UPDATE|DELETE|CREATE|DROP|ALTER)\\s+", RegexOption.IGNORE_CASE),
        Regex("^\\s*(public|private|protected)\\s+(static\\s+)?[A-Za-z_<>\\[\\]]+\\s+[A-Za-z_]"),
        Regex("^\\s*#include\\s*[<\"]"),
        Regex("^\\s*\"[A-Za-z_][A-Za-z0-9_]*\"\\s*:\\s*[\"{0-9\\[]"),
        Regex("^\\s*(const|var|let|val)\\s+[A-Za-z_][A-Za-z0-9_]*\\s*="),
        Regex("^\\s*return\\s+.+;\\s*$"),
        Regex("^\\s*\\{\\s*$"),
        Regex("^\\s*\\}\\s*[,;]?\\s*$")
    )

    private val CONNECTOR_LINE_REGEX = Regex("^[\\s│┃|┆┊▼▽↓vV]+$")
    private val TRUNK_ARROW_REGEX = Regex("^[\\s│┃|]*(▼|▽|↓|v|V)\\s*$")
    private val BADGE_COLON_REGEX = Regex("^([^：:\\s][^：:]{0,13})[：:]\\s*(.+)$")
    private val LEAD_LABEL_REGEX = Regex("^([^：:\\s][^：:]{0,11})[：:]\\s*(.+)$")
    private val TIMESTAMP_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?.*")
    private val URL_REGEX = Regex("^[A-Za-z][A-Za-z0-9+.-]*://.*")

    private val BRANCH_GLYPHS = setOf('├', '└', '┣', '┗', '┠', '┖', '╟', '╚', '╠')
    private val VERTICAL_GLYPHS = setOf('│', '┃', '|', '┆', '┊')

    fun parseIfAsciiLogicTree(rawBody: String, fenceLang: String): List<LogicChainStep>? {
        val lang = fenceLang.trim().lowercase(Locale.US)
        if (lang !in ALLOWED_FENCE_LANGS) return null

        val body = rawBody.replace("\r\n", "\n").trim()
        if (body.isEmpty()) return null

        val lines = body.split('\n')
        var branchLineCount = 0
        var trunkArrowCount = 0
        var pipeConnectorCount = 0

        for (line in lines) {
            if (line.any { it in BRANCH_GLYPHS }) branchLineCount++
            if (TRUNK_ARROW_REGEX.matches(line)) trunkArrowCount++
            else if (line.isNotBlank() && CONNECTOR_LINE_REGEX.matches(line)) pipeConnectorCount++
        }

        val hasEnoughStructure = branchLineCount >= 2 ||
            trunkArrowCount >= 1 ||
            (branchLineCount == 1 && pipeConnectorCount >= 1)
        if (!hasEnoughStructure) return null
        if (looksLikeCode(lines)) return null

        return parseSteps(lines)
    }

    fun formatAsPlainText(steps: List<LogicChainStep>): String = buildString {
        steps.forEachIndexed { idx, step ->
            if (idx > 0) appendLine()
            val header = if (step.badge.isNotBlank() && !step.title.startsWith(step.badge)) {
                "【${step.badge}】${step.title}"
            } else {
                "【${step.title}】"
            }
            appendLine(header)
            step.items.forEach { item ->
                val indent = "  ".repeat(item.depth + 1)
                if (item.leadLabel.isNotBlank()) {
                    appendLine("$indent• ${item.leadLabel}：${item.text}")
                } else {
                    appendLine("$indent• ${item.text}")
                }
            }
        }
    }.trimEnd()

    private fun looksLikeCode(lines: List<String>): Boolean {
        var codeHits = 0
        var nonEmpty = 0
        for (line in lines) {
            if (line.isBlank() || CONNECTOR_LINE_REGEX.matches(line)) continue
            nonEmpty++
            if (CODE_LINE_PATTERNS.any { it.containsMatchIn(line) }) {
                codeHits++
            }
        }
        if (nonEmpty == 0) return true
        return codeHits >= 2 || (codeHits >= 1 && nonEmpty <= 3)
    }

    private fun parseSteps(lines: List<String>): List<LogicChainStep>? {
        val headerIndices = mutableListOf<Int>()
        for ((i, line) in lines.withIndex()) {
            if (line.isBlank()) continue
            if (CONNECTOR_LINE_REGEX.matches(line)) continue
            if (isChildLine(line)) continue
            headerIndices.add(i)
        }
        if (headerIndices.isEmpty()) return null

        val steps = mutableListOf<LogicChainStep>()
        headerIndices.forEachIndexed { pos, headerIdx ->
            val nextIdx = if (pos + 1 < headerIndices.size) headerIndices[pos + 1] else lines.size
            val headerRaw = lines[headerIdx].trim()
            val childLines = lines.subList(headerIdx + 1, nextIdx)
            val items = parseChildItems(childLines)
            val (badge, title) = extractBadgeAndTitle(headerRaw, pos + 1)
            if (title.isNotBlank()) {
                steps.add(LogicChainStep(badge = badge, title = title, items = items))
            }
        }
        if (steps.isEmpty()) return null
        if (steps.size == 1 && steps.first().items.isEmpty()) return null
        return steps
    }

    private fun isChildLine(line: String): Boolean {
        val trimmedStart = line.trimStart()
        if (trimmedStart.isEmpty()) return false
        val first = trimmedStart[0]
        if (first in BRANCH_GLYPHS || first in VERTICAL_GLYPHS) return true
        // Leading whitespace (>= 2 spaces or tab) under a main node indicates a child line
        var leadingCols = 0
        for (c in line) {
            when (c) {
                ' ' -> leadingCols += 1
                '\t' -> leadingCols += 4
                else -> break
            }
        }
        return leadingCols >= 2
    }

    private data class RawChild(val indentCol: Int, val content: String)

    private fun parseChildItems(childLines: List<String>): List<LogicChainItem> {
        val raws = mutableListOf<RawChild>()
        for (line in childLines) {
            if (line.isBlank() || CONNECTOR_LINE_REGEX.matches(line)) continue
            val parsed = stripTreePrefixAndMeasureCol(line) ?: continue
            raws.add(parsed)
        }
        if (raws.isEmpty()) return emptyList()

        // Cluster distinct column positions (tolerance <= 1 col) into normalized depths 0, 1, 2...
        val sortedCols = raws.map { it.indentCol }.sorted()
        val levelAnchors = mutableListOf<Int>()
        for (col in sortedCols) {
            if (levelAnchors.isEmpty() || col - levelAnchors.last() >= 2) {
                levelAnchors.add(col)
            }
        }

        return raws.map { rc ->
            val depth = levelAnchors.indexOfLast { rc.indentCol >= it - 1 }.coerceIn(0, 3)
            val (lead, text) = splitLeadLabel(rc.content)
            LogicChainItem(depth = depth, leadLabel = lead, text = text)
        }
    }

    private fun stripTreePrefixAndMeasureCol(line: String): RawChild? {
        var idx = 0
        var col = 0
        var branchCol = -1
        while (idx < line.length) {
            val c = line[idx]
            when {
                c == ' ' -> {
                    col += 1
                    idx++
                }
                c == '\t' -> {
                    col += 4
                    idx++
                }
                c in VERTICAL_GLYPHS -> {
                    col += 1
                    idx++
                }
                c in BRANCH_GLYPHS -> {
                    if (branchCol < 0) branchCol = col
                    col += 1
                    idx++
                    // Consume horizontal dashes right after ├ / └
                    while (idx < line.length && (line[idx] == '─' || line[idx] == '━' || line[idx] == '-')) {
                        col += 1
                        idx++
                    }
                }
                else -> break
            }
        }
        val content = line.substring(idx).trim()
        if (content.isEmpty()) return null
        val effectiveCol = if (branchCol >= 0) branchCol else col
        return RawChild(indentCol = effectiveCol, content = content)
    }

    private fun extractBadgeAndTitle(header: String, seq: Int): Pair<String, String> {
        val m = BADGE_COLON_REGEX.matchEntire(header)
        if (m != null) {
            val rawBadge = m.groupValues[1].trim()
            val rest = m.groupValues[2].trim()
            if (rawBadge.isNotEmpty() && rest.isNotEmpty() &&
                !TIMESTAMP_REGEX.matches(header) && !URL_REGEX.matches(header)
            ) {
                return rawBadge to rest
            }
        }
        return String.format(Locale.US, "%02d", seq) to header
    }

    private fun splitLeadLabel(content: String): Pair<String, String> {
        if (TIMESTAMP_REGEX.matches(content) || URL_REGEX.matches(content)) {
            return "" to content
        }
        val m = LEAD_LABEL_REGEX.matchEntire(content) ?: return "" to content
        val label = m.groupValues[1].trim()
        val body = m.groupValues[2].trim()
        if (label.isEmpty() || body.isEmpty()) return "" to content
        if (label.contains('/') || label.contains("http", ignoreCase = true)) return "" to content
        // Avoid splitting math/ratio expressions like "1:2" or "A:B = ..."
        if (label.all { it.isDigit() }) return "" to content
        return label to body
    }
}
