package com.kejipad.app.widget

import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.resolveTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal const val WIDGET_WEEK_WIDTH_DP = 430
internal const val WIDGET_WEEK_MIN_HEIGHT_DP = 280
private const val WIDGET_GRID_RESERVED_HEIGHT_DP = 82
private const val WIDGET_MIN_ROW_HEIGHT_DP = 16
private const val MAX_ROWS = 18
private const val MAX_WEEK = 52

internal data class WeekWidgetSlot(val number: Int, val start: String, val end: String)

internal data class WeekWidgetBlock(
    val day: Int,
    val firstRow: Int, // zero-based, end is exclusive
    val endRow: Int,
    val title: String,
    val accent: Int,
    val skipped: Boolean = false,
    val overlapping: Int = 0,
    val ongoing: Boolean = false
)

internal data class WeekWidgetTable(
    val monday: LocalDate,
    val todayColumn: Int,
    val teachingWeek: Int?,
    val slots: List<WeekWidgetSlot>,
    val blocks: List<WeekWidgetBlock>,
    val unplaced: Int,
    val hasSemester: Boolean,
    val beforeSemester: Boolean
) {
    val emptyMessage: String
        get() = when {
            !hasSemester -> "还没有课表"
            beforeSemester && unplaced == 0 -> "还没到开学周"
            unplaced > 0 -> "有未排到节次的安排"
            else -> "本周没有排课"
        }
}

internal fun widgetWeekHeight(slots: Int) =
    maxOf(WIDGET_WEEK_MIN_HEIGHT_DP, WIDGET_GRID_RESERVED_HEIGHT_DP + slots * WIDGET_MIN_ROW_HEIGHT_DP)

internal fun timetableWidgetFace(width: Int, height: Int, fontScale: Float, slots: Int): AgendaFace =
    if (width >= WIDGET_WEEK_WIDTH_DP && height >= widgetWeekHeight(slots) && fontScale < 1.4f)
        AgendaFace.WEEK
    else agendaFace(width, height)

internal fun widgetWeekMonday(date: LocalDate): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

internal fun widgetTermWeekOne(semester: SemesterData, todayMonday: LocalDate): LocalDate =
    runCatching { widgetWeekMonday(LocalDate.parse(semester.startDate.trim())) }.getOrElse {
        todayMonday.minusWeeks((semester.currentWeek.coerceIn(1, MAX_WEEK) - 1).toLong())
    }

internal fun resolveWeekWidget(
    semester: SemesterData?, now: LocalDateTime, hideNames: Boolean, showWeekend: Boolean = true
): WeekWidgetTable {
    val visibleDayRange = 0..if (showWeekend) 6 else 4
    val today = now.toLocalDate()
    val monday = widgetWeekMonday(today)
    val weekFromTerm = semester?.let { ChronoUnit.WEEKS.between(widgetTermWeekOne(it, monday), monday) + 1L }
    val teachingWeek = weekFromTerm?.takeIf { it in 1..MAX_WEEK }?.toInt()
    val courses = if (teachingWeek == null) emptyList() else semester.courses
        .filter { it.dayOfWeek in visibleDayRange && it.isActiveInWeek(teachingWeek) }

    val configured = semester?.slots.orEmpty().take(MAX_ROWS)
    val rows = maxOf(configured.size, courses.maxOfOrNull {
        (it.startNode.coerceIn(1, MAX_ROWS) + it.step.coerceIn(1, MAX_ROWS) - 1).coerceIn(1, MAX_ROWS)
    } ?: 0)
    val slots = List(rows) { idx ->
        val slot = configured.getOrNull(idx)
        WeekWidgetSlot(idx + 1, slot?.startTime.orEmpty(), slot?.endTime.orEmpty())
    }
    var unplaced = 0
    val raw = ArrayList<WeekWidgetBlock>()
    courses.forEach { c ->
        if (c.startNode !in 1..rows) {
            unplaced++
        } else {
            val day = monday.plusDays(c.dayOfWeek.toLong())
            val start = agendaParseClock(c.startTime)?.let { day.atTime(it) }
            val end = agendaParseClock(c.endTime)?.let { day.atTime(it) }
            val ongoing = start != null && end != null && now >= start && now < end
            raw.add(
                WeekWidgetBlock(c.dayOfWeek, c.startNode - 1, minOf(rows, c.startNode - 1 + c.step.coerceIn(1, MAX_ROWS)),
                    agendaCourseTitle(c.name, hideNames), c.colorIndex,
                    skipped = c.isSkippedInWeek(teachingWeek!!), ongoing = ongoing)
            )
        }
    }

    semester?.lectures.orEmpty().forEach { lecture ->
        val time = lecture.resolveTime() ?: return@forEach
        val day = ChronoUnit.DAYS.between(monday, time.start.toLocalDate()).toInt()
        if (day !in visibleDayRange) return@forEach
        val start = time.start.toLocalTime()
        val end = time.end?.takeIf { it.toLocalDate() == time.start.toLocalDate() }?.toLocalTime()
            ?: if (time.end == null) start.plusMinutes(1).takeIf { it > start } else LocalTime.MAX
        val intersects = slots.indices.filter { idx ->
            val a = agendaParseClock(slots[idx].start) ?: return@filter false
            val z = agendaParseClock(slots[idx].end) ?: return@filter false
            end != null && z > a && start < z && end > a
        }
        if (intersects.isEmpty()) {
            unplaced++
        } else {
            raw.add(WeekWidgetBlock(day, intersects.first(), intersects.last() + 1,
                agendaCourseTitle(lecture.title, hideNames, "临时讲座"), 6,
                ongoing = time.end?.let { time.start <= now && now < it } ?: false))
        }
    }

    // Preserve the actual track of the first block. If other blocks would collide, show a count
    // instead of silently drawing them on top or stretching the first course into false periods.
    val visible = ArrayList<WeekWidgetBlock>()
    for (day in visibleDayRange) {
        var collisionUntil = -1
        for (block in raw.filter { it.day == day }
            .sortedWith(compareBy<WeekWidgetBlock> { it.firstRow }.thenByDescending { it.endRow })) {
            if (block.firstRow >= collisionUntil) {
                visible.add(block)
                collisionUntil = block.endRow
            } else {
                val cluster = visible.lastIndex
                val first = visible[cluster]
                visible[cluster] = first.copy(overlapping = first.overlapping + 1)
                collisionUntil = maxOf(collisionUntil, block.endRow)
            }
        }
    }
    return WeekWidgetTable(monday, today.dayOfWeek.value - 1, teachingWeek, slots, visible, unplaced,
        semester != null, weekFromTerm != null && weekFromTerm < 1)
}
