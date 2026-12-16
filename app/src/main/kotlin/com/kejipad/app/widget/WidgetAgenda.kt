package com.kejipad.app.widget

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.OneTimeLecture
import com.kejipad.app.model.resolveTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.ChronoUnit
import java.util.Locale

internal const val WIDGET_MIN_WIDTH_DP = 104
internal const val WIDGET_MIN_HEIGHT_DP = 92
internal const val WIDGET_TODAY_WIDTH_DP = 216
internal const val WIDGET_TODAY_TALL_HEIGHT_DP = 144
private const val MAX_TEACHING_WEEK = 52

internal enum class AgendaFace(val rowLimit: Int) {
    NEXT(0), TODAY(2), TODAY_TALL(3)
}

internal fun agendaFace(widthDp: Int, heightDp: Int): AgendaFace = when {
    widthDp < WIDGET_TODAY_WIDTH_DP -> AgendaFace.NEXT
    heightDp >= WIDGET_TODAY_TALL_HEIGHT_DP -> AgendaFace.TODAY_TALL
    else -> AgendaFace.TODAY
}

internal data class AgendaLesson(
    val course: CourseItem?,
    val start: LocalDateTime,
    val end: LocalDateTime?,
    val lecture: OneTimeLecture? = null
) {
    val stableId: String get() = course?.id ?: lecture?.id.orEmpty()
    val title: String get() = course?.name ?: lecture?.title.orEmpty()
    val endUnknown: Boolean get() = end == null
}

internal data class WidgetAgenda(
    val now: LocalDateTime,
    val today: List<AgendaLesson>,
    val ongoing: AgendaLesson?,
    val next: AgendaLesson?
) {
    val todayRemaining get() = today.filter { it.end?.isAfter(now) ?: true }.sortedBy {
        it.endUnknown && it.start <= now
    }
    val startedWithoutEnd get() = today.lastOrNull { it.endUnknown && it.start <= now }
    val boundary: LocalDateTime
        get() = listOfNotNull(now.toLocalDate().plusDays(1).atStartOfDay(), ongoing?.end, next?.start).min()
}

private val agendaClockFormat = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val agendaDisplayClock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
internal fun agendaTime(start: LocalDateTime): String = start.format(agendaDisplayClock)

internal fun agendaDay(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "今天"
    today.plusDays(1) -> "明天"
    else -> date.monthValue.toString() + "月" + date.dayOfMonth + "日"
}

internal fun agendaCourseTitle(name: String, hideNames: Boolean, fallback: String = "课程"): String =
    if (hideNames) fallback else name.trim().ifBlank { fallback }

internal fun allowRecordingWidgetAction(
    active: Boolean,
    currentSessionId: String,
    requestedSessionId: String?,
    currentPaused: Boolean,
    requestedPaused: Boolean
): Boolean = active && currentSessionId.isNotBlank() &&
    currentSessionId == requestedSessionId && currentPaused != requestedPaused

/** Timetable occurrences are independent of reminder lead time and recording-only opt-outs. */
internal fun resolveWidgetAgenda(semester: SemesterData?, now: LocalDateTime): WidgetAgenda {
    val today = now.toLocalDate()
    if (semester == null) return WidgetAgenda(now, emptyList(), null, null)
    val todayMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekOne = runCatching {
        LocalDate.parse(semester.startDate.trim()).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }.getOrElse { todayMonday.minusWeeks((semester.currentWeek.coerceIn(1, MAX_TEACHING_WEEK) - 1).toLong()) }
    val yesterday = today.minusDays(1)
    val firstWeek = maxOf(1, ChronoUnit.WEEKS.between(weekOne, yesterday
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))).toInt() + 1)
    val lessons = ArrayList<AgendaLesson>()
    for (course in semester.courses) {
        if (course.dayOfWeek !in 0..6) continue
        val start = runCatching { LocalTime.parse(course.startTime.trim(), agendaClockFormat) }.getOrNull() ?: continue
        val end = runCatching { LocalTime.parse(course.endTime.trim(), agendaClockFormat) }.getOrNull() ?: continue
        if (end == start) continue
        val lastWeek = (course.activeWeeks.maxOrNull() ?: course.endWeek).coerceAtMost(MAX_TEACHING_WEEK)
        for (week in firstWeek..lastWeek) {
            if (!course.isActiveInWeek(week)) continue
            val date = weekOne.plusWeeks((week - 1).toLong()).plusDays(course.dayOfWeek.toLong())
            if (date < yesterday) continue
            val endsOn = if (end < start) date.plusDays(1) else date
            lessons += AgendaLesson(course, date.atTime(start), endsOn.atTime(end))
        }
    }
    semester.lectures.forEach { lecture ->
        val time = lecture.resolveTime() ?: return@forEach
        if (time.start.toLocalDate() >= today) lessons += AgendaLesson(null, time.start, time.end, lecture)
    }
    val sorted = lessons.sortedWith(compareBy<AgendaLesson> { it.start }.thenBy { it.stableId })
    val startsToday = sorted.filter { it.start.toLocalDate() == today }
    val ongoing = sorted.firstOrNull { it.start <= now && it.end?.isAfter(now) == true }
    val todayLessons = if (ongoing != null && ongoing.start.toLocalDate() < today) listOf(ongoing) + startsToday
    else startsToday
    return WidgetAgenda(now, todayLessons, ongoing, sorted.firstOrNull { now < it.start })
}
