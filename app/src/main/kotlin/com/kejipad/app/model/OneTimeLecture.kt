package com.kejipad.app.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.util.Locale

data class OneTimeLecture(
    val id: String, val title: String, val date: String, val startTime: String,
    val endTime: String = "", val reminder: Boolean = true
)

internal const val LECTURE_ID_PREFIX = "lecture_"
private val scheduleClock = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
private val displayClock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
internal fun parseScheduleClock(value: String): LocalTime? =
    runCatching { LocalTime.parse(value.trim(), scheduleClock) }.getOrNull()
internal fun scheduleClockText(value: LocalTime): String = value.format(displayClock)

internal data class LectureTime(val start: LocalDateTime, val end: LocalDateTime?)
internal fun OneTimeLecture.resolveTime(): LectureTime? {
    val day = runCatching { LocalDate.parse(date.trim()) }.getOrNull()?.takeIf { it.year in 1900..2199 } ?: return null
    val start = parseScheduleClock(startTime) ?: return null
    val end = if (endTime.isBlank()) null else parseScheduleClock(endTime)?.takeIf { it > start } ?: return null
    return LectureTime(day.atTime(start), end?.let { day.atTime(it) })
}

internal fun lecturesInWeek(semester: SemesterData, week: Int, now: LocalDate = LocalDate.now()): List<OneTimeLecture> {
    val base = runCatching { LocalDate.parse(semester.startDate) }.getOrElse {
        now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((semester.currentWeek - 1).coerceAtLeast(0).toLong())
    }
    val monday = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks((week - 1).toLong())
    val end = monday.plusDays(7)
    return semester.lectures.mapNotNull { lecture -> lecture.resolveTime()?.let { lecture to it.start } }
        .filter { (_, start) -> !start.toLocalDate().isBefore(monday) && start.toLocalDate().isBefore(end) }
        .sortedBy { it.second }.map { it.first }
}

internal fun lectureReminderMillis(lecture: OneTimeLecture, zone: ZoneId): Long? =
    if (lecture.reminder) lecture.resolveTime()?.start?.atZone(zone)?.toInstant()?.toEpochMilli() else null

internal fun nextLectureReminderMillis(events: List<OneTimeLecture>, now: Long, zone: ZoneId): Long? =
    events.mapNotNull { lectureReminderMillis(it, zone) }.filter { it > now }.minOrNull()

/** Change clock labels, not slot identity or the clocks already saved on a course. */
internal fun editTemplateTimes(original: List<PeriodSlot>, input: List<Pair<String, String>>): List<PeriodSlot>? {
    if (original.isEmpty() || original.size != input.size) return null
    var previousEnd: LocalTime? = null
    return original.zip(input).map { (slot, pair) ->
        val start = parseScheduleClock(pair.first) ?: return null
        val end = parseScheduleClock(pair.second) ?: return null
        if (end <= start || previousEnd?.let { start < it } == true) return null
        previousEnd = end
        slot.copy(startTime = scheduleClockText(start), endTime = scheduleClockText(end))
    }
}
