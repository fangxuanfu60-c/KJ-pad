package com.kejipad.app.storage

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.ScheduledClassBreak
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class BreakAudioRange(val startSec: Int, val endSec: Int) {
    operator fun contains(timeSec: Int): Boolean = timeSec >= startSec && timeSec < endSec
}

internal const val SCHEDULED_BREAK_CUE = "〔课表预计课间〕"

/** A schedule hint for AI, not a classification of a speaker or an edit to the transcript. */
internal object ScheduledBreakContext {
    private val labelFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    fun clockLabel(window: ScheduledClassBreak, zone: ZoneId): String {
        fun render(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(labelFormatter)
        return "${render(window.startWallMs)}–${render(window.endWallMs)}"
    }

    private val clockPattern = Regex("""^(\d{1,2}):(\d{2})$""")

    private data class SlotTime(val start: Int, val end: Int, val id: Int? = null)

    private fun parseMinutes(value: String): Int? {
        val match = clockPattern.matchEntire(value.trim()) ?: return null
        val (hour, minute) = match.destructured
        val h = hour.toInt()
        val m = minute.toInt()
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun times(start: String, end: String, id: Int? = null): SlotTime? {
        val from = parseMinutes(start) ?: return null
        val to = parseMinutes(end) ?: return null
        return if (to > from) SlotTime(from, to, id) else null
    }

    fun fromSchedule(
        courseId: String,
        courses: List<CourseItem>,
        slots: List<PeriodSlot>,
        week: Int,
        mergeConsecutive: Boolean,
        sessionStartMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledClassBreak> {
        if (courseId.isBlank() || week < 1 || sessionStartMs <= 0) return emptyList()
        val localStart = Instant.ofEpochMilli(sessionStartMs).atZone(zone)
        val dayOfWeek = localStart.dayOfWeek.value - 1
        val active = courses.filter {
            it.dayOfWeek == dayOfWeek && it.isActiveInWeek(week) && !it.isSkippedInWeek(week)
        }
        // Exact course identity only; similar course names, freestanding lectures and holidays do not imply a break.
        val primary = active.singleOrNull { it.id == courseId } ?: return emptyList()
        val primaryTime = times(primary.startTime, primary.endTime) ?: return emptyList()
        val startMinute = localStart.hour * 60 + localStart.minute
        if (startMinute !in ((primaryTime.start - 15) until primaryTime.end)) return emptyList()

        val slotTimes = slots.mapNotNull { times(it.startTime, it.endTime, it.id.toIntOrNull()) }
            .distinct().sortedBy { it.start }
        fun covers(time: SlotTime) = slotTimes.filter { it.start >= time.start && it.end <= time.end }
        val covered = covers(primaryTime).toMutableList()
        if (covered.isEmpty()) return emptyList()
        val linked = mutableSetOf(primary.id)
        var previousEnd = primaryTime.end
        if (mergeConsecutive) {
            val laterRows = active.filter { candidate ->
                candidate.id != primary.id && candidate.name.trim() == primary.name.trim() &&
                    com.kejipad.app.model.CoursePromptPolicy.canShareRecording(primary, candidate, week) &&
                    compatible(candidate.teacher, primary.teacher) && compatible(candidate.room, primary.room)
            }.mapNotNull { candidate ->
                times(candidate.startTime, candidate.endTime)?.let { candidate to it }
            }.sortedBy { (_, time) -> time.start }
            for ((candidate, time) in laterRows) {
                // The same maximum interval the recorder already uses to join consecutive course rows.
                if (time.start - previousEnd !in 0..35) continue
                val next = covers(time)
                if (next.isEmpty()) continue
                covered.addAll(next)
                linked.add(candidate.id)
                previousEnd = time.end
            }
        }

        val otherTimes = active.filter { it.id !in linked }.mapNotNull { times(it.startTime, it.endTime) }
        fun toWall(date: LocalDate, minutes: Int): Long =
            date.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()

        return covered.distinct().sortedBy { it.start }.zipWithNext().mapNotNull { (left, right) ->
            if (right.start <= left.end) return@mapNotNull null
            if (left.id != null && right.id != null && right.id != left.id + 1) return@mapNotNull null
            if (slotTimes.any { it != left && it != right && it.start < right.start && it.end > left.end }) return@mapNotNull null
            if (otherTimes.any { it.start < right.start && it.end > left.end }) return@mapNotNull null
            val date = localStart.toLocalDate()
            val end = toWall(date, right.start)
            if (end <= sessionStartMs) null else ScheduledClassBreak(toWall(date, left.end), end)
        }
    }

    private fun compatible(a: String, b: String): Boolean =
        a.isBlank() || b.isBlank() || a.trim() == b.trim()

    /** Only label audio actually recorded inside a known timetable gap. Never bridge a pause. */
    fun audioRanges(windows: List<ScheduledClassBreak>, spans: List<RecordedSpan>): List<BreakAudioRange> {
        if (windows.isEmpty()) return emptyList()
        return windows.flatMap { gap ->
            spans.mapNotNull { span ->
                val wallStart = maxOf(gap.startWallMs, span.wallStartMs)
                val wallEnd = minOf(gap.endWallMs, span.wallEndMs)
                if (wallEnd <= wallStart || span.audioStartSec >= span.audioEndSec) return@mapNotNull null
                val start = span.audioStartSec + ((wallStart - span.wallStartMs + 999L) / 1000L).toInt()
                val end = minOf(span.audioEndSec, span.audioStartSec + ((wallEnd - span.wallStartMs) / 1000L).toInt())
                if (start < end) BreakAudioRange(start, end) else null
            }
        }.distinct().sortedBy { it.startSec }
    }
}
