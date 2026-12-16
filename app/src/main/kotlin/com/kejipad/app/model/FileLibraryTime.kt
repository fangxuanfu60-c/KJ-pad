package com.kejipad.app.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal enum class LibraryTimeKind(val label: String) { RECORDED("录于"), IMPORTED("导入于"), MODIFIED("文件修改于") }
internal data class LibraryTime(val millis: Long, val kind: LibraryTimeKind)

private fun ClassNote.validSpans() = recordedSpans.filter { it.wallStartMs > 0 && it.wallEndMs >= it.wallStartMs }
internal fun ClassNote.recordedStartMillis(): Long? = validSpans().minOfOrNull { it.wallStartMs }
internal fun ClassNote.recordedDurationSec(): Int? =
    validSpans().maxOfOrNull { it.audioEndSec }?.takeIf { it > 0 }

internal fun libraryTime(note: ClassNote?, importedAt: Long?, fileModifiedAt: Long): LibraryTime? =
    note?.recordedStartMillis()?.let { LibraryTime(it, LibraryTimeKind.RECORDED) }
        ?: importedAt?.takeIf { it > 0 }?.let { LibraryTime(it, LibraryTimeKind.IMPORTED) }
        ?: fileModifiedAt.takeIf { it > 0 }?.let { LibraryTime(it, LibraryTimeKind.MODIFIED) }

private val noteDate = Regex("""^(\d{4}-\d{2}-\d{2})(?:T| (?:\S+ )?)(\d{2}:\d{2})(?::(\d{2}))?$""")
internal fun ClassNote.knowledgeDateSortMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    recordedStartMillis() ?: savedAtMillis.takeIf { it > 0 } ?: noteDate.matchEntire(createdAtText.trim())?.let { match ->
        runCatching {
            LocalDateTime.of(LocalDate.parse(match.groupValues[1]), LocalTime.parse(match.groupValues[2] +
                match.groupValues[3].takeIf { it.isNotBlank() }?.let { ":$it" }.orEmpty()))
                .atZone(zone).toInstant().toEpochMilli()
        }.getOrNull()
    } ?: Long.MIN_VALUE

private val fullDateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
internal fun formatLibraryDateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    fullDateTime.format(Instant.ofEpochMilli(millis).atZone(zone))

internal fun fileNoteCreatedAtText(recordedAt: Long?, createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    if (recordedAt != null) formatLibraryDateTime(recordedAt, zone)
    else "收录于 ${formatLibraryDateTime(createdAt, zone)} · 录制时间未知"

/** Used by both Files actions, keyed by the original audio, never by the file modification date. */
internal fun prepareFileRecordingNote(
    previous: ClassNote?, path: String, course: String, title: String, size: String, durationSec: Int,
    nowMillis: Long, newId: String, memo: String?
): ClassNote {
    val base = previous ?: ClassNote(
        id = newId, courseName = course, title = title,
        createdAtText = fileNoteCreatedAtText(null, nowMillis), savedAtMillis = nowMillis,
        room = "文件库导入", audioPath = path, status = "待转写", sizeMb = size,
        recordingKnowledge = RecordingKnowledge.PENDING
    )
    val sameCourse = base.courseName == course
    val adjusted = base.copy(
        courseName = course, audioPath = path,
        durationSec = base.durationSec.takeIf { it > 0 } ?: durationSec,
        scheduleCourseId = base.scheduleCourseId.takeIf { sameCourse }.orEmpty(),
        lessonDate = base.lessonDate.takeIf { sameCourse }.orEmpty()
    )
    return if (memo == null) adjusted.withRecordingOutcome(RecordingKnowledge.PENDING) else adjusted.copy(
        recordingKnowledge = RecordingKnowledge.MANUAL, status = "手动收录",
        summaryMarkdown = listOf(adjusted.knowledgeSummary(), memo.trim()).filter { it.isNotBlank() }
            .distinct().joinToString("\n\n")
    )
}
