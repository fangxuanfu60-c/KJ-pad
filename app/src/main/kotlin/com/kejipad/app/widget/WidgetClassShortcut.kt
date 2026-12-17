package com.kejipad.app.widget

import com.kejipad.app.model.SemesterData
import java.security.MessageDigest
import java.time.LocalDateTime

internal const val WIDGET_CLASS_ACTION = "com.kejipad.app.OPEN_WIDGET_CLASS_PREPARATION"
internal const val WIDGET_CLASS_HOST = "timetable"
internal const val WIDGET_CLASS_SCHEME = "kejipad-widget"
internal const val WIDGET_CLASS_SHORTCUT_LABEL = "上课准备"
internal const val WIDGET_CLASS_SHORTCUT_DESCRIPTION = "打开上课准备，不会立即录音"

internal enum class WidgetClassHit { NONE, WHOLE_CARD, BUTTON }

internal fun widgetClassHit(face: AgendaFace, width: Float, height: Float, hasTarget: Boolean): WidgetClassHit =
    when {
        face != AgendaFace.NEXT || !hasTarget -> WidgetClassHit.NONE
        width >= 188f && height >= 105f -> WidgetClassHit.BUTTON
        else -> WidgetClassHit.WHOLE_CARD
    }

/** Do not place course names, times, or database IDs in a launcher-visible intent. */
internal fun widgetClassKey(semesterId: String, lesson: AgendaLesson): String? {
    if (semesterId.isBlank() || lesson.stableId.isBlank()) return null
    val parts = listOf(semesterId, if (lesson.lecture != null) "lecture" else "course", lesson.stableId,
        lesson.start.toString(), lesson.end?.toString().orEmpty())
    val payload = parts.joinToString("") { part -> part.length.toString() + ":" + part }
    return MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 255).toString(16).padStart(2, '0') }
}

internal fun isWidgetClassKey(key: String) =
    key.length == 64 && key.all { it in '0'..'9' || it in 'a'..'f' }

internal fun resolveWidgetClassTarget(
    semester: SemesterData?,
    key: String,
    now: LocalDateTime
): AgendaLesson? {
    if (semester == null || !isWidgetClassKey(key)) return null
    val agenda = resolveWidgetAgenda(semester, now)
    val weekdays = resolveWidgetAgenda(semester, now, showWeekend = false)
    return sequenceOf(agenda.next, agenda.ongoing, agenda.startedWithoutEnd,
        weekdays.next, weekdays.ongoing, weekdays.startedWithoutEnd).filterNotNull()
        .firstOrNull { widgetClassKey(semester.id, it) == key }
}

/** An upcoming later-date occurrence can be previewed, but cannot be recorded as today's lesson. */
internal fun canStartWidgetClass(lesson: AgendaLesson, now: LocalDateTime): Boolean =
    lesson.start.toLocalDate() == now.toLocalDate() && lesson.end?.isAfter(now) != false
