package com.kejipad.app.ui.notes

import com.kejipad.app.model.ClassNote
import java.util.Locale

data class NoteSearchHit(
    val sourceLabel: String,
    val snippet: String,
    val seekSec: Int?,
    val targetSubTab: Int,
    val targetRecordSubMode: Int = 0
)

private fun extractContextSnippet(text: String, query: String, radius: Int = 18): String? {
    if (text.isBlank()) return null
    val idx = text.indexOf(query, ignoreCase = true)
    if (idx < 0) return null
    val start = (idx - radius).coerceAtLeast(0)
    val end = (idx + query.length + radius).coerceAtMost(text.length)
    val raw = text.substring(start, end)
        .replace(Regex("[#*>`\\s]+"), " ")
        .trim()
    if (raw.isBlank()) return null
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < text.length) "…" else ""
    return prefix + raw + suffix
}

/**
 * 知识库搜词时定位正文/逐字稿/事务中的命中片段，供列表展示与点击直达。
 * subTab 约定：0 = 课程讲义，1 = 课堂记录（recordSubMode: 0 正文 / 1 逐字稿 / 3 事务）。
 */
fun findNoteSearchHit(note: ClassNote, query: String): NoteSearchHit? {
    val q = query.trim()
    if (q.isBlank()) return null

    extractContextSnippet(note.summaryMarkdown, q)?.let {
        return NoteSearchHit(
            sourceLabel = "讲义",
            snippet = it,
            seekSec = null,
            targetSubTab = 0,
            targetRecordSubMode = 0
        )
    }

    extractContextSnippet(note.lectureRecordMarkdown, q)?.let {
        return NoteSearchHit(
            sourceLabel = "记录",
            snippet = it,
            seekSec = null,
            targetSubTab = 1,
            targetRecordSubMode = 0
        )
    }

    note.transcript.firstOrNull { it.text.contains(q, ignoreCase = true) }?.let { seg ->
        val snip = extractContextSnippet(seg.text, q) ?: seg.text.trim()
        val sec = seg.timeSec.coerceAtLeast(0)
        val label = String.format(Locale.US, "逐字稿 %02d:%02d", sec / 60, sec % 60)
        return NoteSearchHit(
            sourceLabel = label,
            snippet = snip,
            seekSec = sec,
            targetSubTab = 1,
            targetRecordSubMode = 1
        )
    }

    extractContextSnippet(note.classAffairsMarkdown, q)?.let {
        return NoteSearchHit(
            sourceLabel = "事务",
            snippet = it,
            seekSec = null,
            targetSubTab = 1,
            targetRecordSubMode = 3
        )
    }

    return null
}
