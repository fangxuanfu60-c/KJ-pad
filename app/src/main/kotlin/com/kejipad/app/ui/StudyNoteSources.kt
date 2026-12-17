package com.kejipad.app.ui

import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.knowledgeTranscript

internal data class StudyNoteSource(
    val noteId: String,
    val semesterId: String,
    val quote: String = "",
    val transcriptSec: Int? = null,
    val recordStartOnly: Boolean = false,
    val recordBlockIdx: Int? = null,
    val recordHeadingOnly: Boolean = false
)

internal fun studySourceKey(value: String): String = value.filter { it.isLetterOrDigit() }.lowercase()

internal fun studyRecordBlockText(block: MdBlock): String = when (block) {
    is MdBlock.Heading -> block.spans.joinToString("") { it.text }
    is MdBlock.Paragraph -> block.spans.joinToString("") { it.text }
    is MdBlock.Bullet -> block.spans.joinToString("") { it.text }
    is MdBlock.Numbered -> block.spans.joinToString("") { it.text }
    is MdBlock.Quote -> block.spans.joinToString("") { it.text }
    is MdBlock.Table -> (listOf(block.headers) + block.rows).joinToString(" ") { row ->
        row.joinToString(" ") { cell -> cell.joinToString("") { it.text } }
    }
    else -> ""
}

/** A quote must be present in a single textual block. If duplicated, an exact section can disambiguate it. */
internal fun studyRecordQuoteIndex(blocks: List<MdBlock>, quote: String, section: String = ""): Int? {
    val key = studySourceKey(quote)
    if (key.length < 6) return null
    val sectionKey = studySourceKey(section)
    var heading = ""
    val hits = mutableListOf<Pair<Int, String>>()
    blocks.forEachIndexed { i, block ->
        val text = studySourceKey(studyRecordBlockText(block))
        if (block is MdBlock.Heading) heading = text
        else if (key in text) hits += i to heading
    }
    return hits.singleOrNull()?.first ?: hits.singleOrNull { sectionKey.isNotEmpty() && it.second == sectionKey }?.first
}

internal fun studyExactTranscriptTime(note: ClassNote, quote: String, preferred: Int? = null): Int? {
    val key = studySourceKey(quote)
    if (key.length < 6) return null
    val matches = note.knowledgeTranscript().filter { it.timeSec >= 0 && key in studySourceKey(it.text) }.map { it.timeSec }.distinct()
    return matches.singleOrNull() ?: matches.singleOrNull { it == preferred }
}

internal fun resolveStudyNoteSource(question: StudyBankQuestion, note: ClassNote?, semesterId: String): StudyNoteSource? {
    if (note == null || semesterId.isBlank() || question.semesterId != semesterId ||
        question.noteId.isBlank() || question.noteId != note.id || note.deletedAtMillis != 0L || !note.isKnowledgeNote()) return null
    val base = StudyNoteSource(note.id, semesterId)
    val blocks = NoteExportEngine.parseMarkdownBlocks(note.lectureRecordMarkdown)
    val section = question.sourceSection.ifBlank { question.chapterTitle }
    val sectionKey = studySourceKey(section)
    val quote = question.sourceQuote.trim()
    studyRecordQuoteIndex(blocks, quote, section)?.let { return base.copy(quote = quote, recordBlockIdx = it) }

    // A real, uniquely named body heading is a better default than an arbitrary transcript timestamp.
    if (sectionKey.length >= 3 && sectionKey !in setOf("课堂记录", "正文", "小结", "提纲", "总结")) {
        val heading = blocks.filterIsInstance<MdBlock.Heading>().singleOrNull {
            studySourceKey(studyRecordBlockText(it)) == sectionKey
        }
        if (heading != null && blocks.drop(blocks.indexOf(heading) + 1)
                .takeWhile { it !is MdBlock.Heading || it.level > heading.level }
                .any { it !is MdBlock.Heading && studySourceKey(studyRecordBlockText(it)).length >= 6 }) {
            return base.copy(quote = studyRecordBlockText(heading), recordBlockIdx = blocks.indexOf(heading), recordHeadingOnly = true)
        }
    }
    val transSec = studyExactTranscriptTime(note, quote, question.matchedSec)
    if (transSec != null) return base.copy(quote = quote, transcriptSec = transSec)
    if (blocks.any { it !is MdBlock.Heading && studySourceKey(studyRecordBlockText(it)).length >= 6 }) {
        return base.copy(recordStartOnly = true)
    }
    return null
}
