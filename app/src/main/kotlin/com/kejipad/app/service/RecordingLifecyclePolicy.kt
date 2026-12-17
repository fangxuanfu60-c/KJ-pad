package com.kejipad.app.service

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.parseScheduleClock
import java.time.Instant
import java.time.ZoneId

/** A timetable end is a label and a bound for class break metadata, never a recording stop. */
internal fun scheduledEndReferenceMillis(
    course: CourseItem?,
    mergedEnd: String,
    nowMillis: Long,
    zone: ZoneId,
    teachingWeek: Int
): Long {
    if (course == null || !course.isActiveInWeek(teachingWeek)) return 0L
    val date = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    if (date.dayOfWeek.value - 1 != course.dayOfWeek) return 0L
    val start = parseScheduleClock(course.startTime) ?: return 0L
    val end = parseScheduleClock(mergedEnd) ?: return 0L
    if (start == end) return 0L
    return (if (end < start) date.plusDays(1) else date).atTime(end).atZone(zone).toInstant().toEpochMilli()
}

internal enum class RecordingRelaunch { NO_INTERRUPTION, SUGGEST_MANUAL_START, CHECK_SAVED_AUDIO }

internal fun recordingRelaunch(
    now: Long, heartbeat: Long, classEndsAt: Long, paused: Boolean, stillRecording: Boolean
): RecordingRelaunch = when {
    stillRecording || heartbeat <= 0L -> RecordingRelaunch.NO_INTERRUPTION
    !paused && now - heartbeat in 0L..90_000L && now < classEndsAt -> RecordingRelaunch.SUGGEST_MANUAL_START
    else -> RecordingRelaunch.CHECK_SAVED_AUDIO
}
