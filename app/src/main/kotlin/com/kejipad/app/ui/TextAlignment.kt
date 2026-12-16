package com.kejipad.app.ui

import com.kejipad.app.export.MdBlock

private fun normalizeExcerpt(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it in "+-=*/<>×÷±−≠≈≤≥^%()（）" }.lowercase()

internal fun uniqueExcerptIndex(excerpt: String, candidates: List<String>): Int? {
    val needle = normalizeExcerpt(excerpt)
    if (needle.length < 5) return null
    var result: Int? = null
    candidates.forEachIndexed { index, candidate ->
        if (normalizeExcerpt(candidate).contains(needle)) {
            if (result != null) return null
            result = index
        }
    }
    return result
}

internal fun readingText(block: MdBlock): String = when (block) {
    is MdBlock.Heading -> block.spans.joinToString("") { it.text }
    is MdBlock.Paragraph -> block.spans.joinToString("") { it.text }
    is MdBlock.Bullet -> block.spans.joinToString("") { it.text }
    is MdBlock.Numbered -> block.spans.joinToString("") { it.text }
    is MdBlock.Quote -> block.spans.joinToString("") { it.text }
    else -> ""
}
