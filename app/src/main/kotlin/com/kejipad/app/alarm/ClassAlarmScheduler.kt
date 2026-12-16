package com.kejipad.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.kejipad.app.MainActivity
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.UpcomingCourseInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object ClassAlarmScheduler {

    const val ACTION_PRE_CLASS_ALERT = "com.kejipad.app.ACTION_PRE_CLASS_ALERT"
    const val ACTION_AUTO_STOP_RECORDING = "com.kejipad.app.ACTION_AUTO_STOP_RECORDING"
    const val ACTION_AUTO_RESUME_RECORDING = "com.kejipad.app.ACTION_AUTO_RESUME_RECORDING"
    const val ACTION_DAILY_WEEK_SYNC = "com.kejipad.app.ACTION_DAILY_WEEK_SYNC"
    const val EXTRA_COURSE_ID = "extra_course_id"

    private const val PRE_CLASS_REQ_BASE = 2000
    private const val DELAY_REQ_CODE = 3999
    private const val AUTO_STOP_REQ_CODE = 4001
    private const val DAILY_WEEK_SYNC_REQ_CODE = 4002
    private const val AUTO_RESUME_REQ_CODE = 4003

    private val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun rescheduleAll(context: Context) {
        AppRepository.ensureInitialized(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val courses = AppRepository.courses.value
        val settings = AppRepository.settings.value

        // 动态清理已注册的常规课程闹钟槽位（遍历至 clearLimit，避免因中间空洞提前 break 遗留高位槽位）
        val history = context.getSharedPreferences("scheduled_course_count", Context.MODE_PRIVATE)
        val clearLimit = maxOf(128, courses.size + 64,history.getInt("count",0))
        history.edit().putInt("count",courses.size).apply()
        for (idx in 0 until clearLimit) {
            val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
                action = ACTION_PRE_CLASS_ALERT
            }
            val pi = PendingIntent.getBroadcast(
                context,
                PRE_CLASS_REQ_BASE + idx,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                runCatching { alarmManager.cancel(pi) }
                pi.cancel()
            }
        }

        val now = System.currentTimeMillis()
        val skippedDates = loadSkippedCourseDates(context)
        courses.forEachIndexed { index, course ->
            val triggerAt = computeRescheduledTriggerMillis(
                course = course,
                currentWeek = settings.currentWeek,
                leadMinutes = settings.leadMinutes,
                nowMillis = now,
                holidayDates = settings.holidayDates,
                mergeConsecutive = settings.mergeConsecutiveClasses,
                allCourses = courses,
                skippedDateForCourse = skippedDates[course.id]
            ) ?: return@forEachIndexed

            val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
                action = ACTION_PRE_CLASS_ALERT
                putExtra(EXTRA_COURSE_ID, course.id)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                PRE_CLASS_REQ_BASE + index,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleExactSafe(context, alarmManager, triggerAt, pi)
        }
        if (settings.autoAdvanceWeek) {
            scheduleDailyWeekSync(context, alarmManager, now)
        }
        LectureReminderScheduler.scheduleNext(context, now)
    }

    internal fun computeRescheduledTriggerMillis(
        course: CourseItem,
        currentWeek: Int,
        leadMinutes: Int,
        nowMillis: Long,
        holidayDates: Set<String> = emptySet(),
        mergeConsecutive: Boolean = true,
        allCourses: List<CourseItem> = emptyList(),
        skippedDateForCourse: String? = null
    ): Long? {
        if (!course.autoRecord) return null
        val baseTrigger = computeNextTriggerMillis(course, leadMinutes, nowMillis)
        val nowWeekStart = weekStartMondayMillis(nowMillis)
        for (weekShift in 0..4) {
            val candidateTrigger = baseTrigger + weekShift * 7L * 24 * 60 * 60_000L
            val weekDelta = ((weekStartMondayMillis(candidateTrigger) - nowWeekStart) / (7L * 24 * 60 * 60_000L))
                .toInt().coerceAtLeast(0)
            val effectiveWeek = currentWeek + weekDelta
            if (!course.isActiveInWeek(effectiveWeek)) continue
            if (course.isSkippedInWeek(effectiveWeek)) continue
            if (allCourses.isNotEmpty() && isConsecutiveContinuation(course, allCourses, effectiveWeek, mergeConsecutive)) {
                return null
            }
            if (isHolidayDate(candidateTrigger, holidayDates)) continue
            if (!skippedDateForCourse.isNullOrBlank() && formatDateIso(candidateTrigger) == skippedDateForCourse) continue
            return candidateTrigger
        }
        return null
    }

    private const val PREFS_SKIPPED_DATES = "skipped_course_dates"

    internal fun formatDateIso(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    fun markCourseSkippedForDate(
        context: Context,
        courseId: String,
        dateIso: String = formatDateIso(System.currentTimeMillis())
    ) {
        if (courseId.isBlank()) return
        context.getSharedPreferences(PREFS_SKIPPED_DATES, Context.MODE_PRIVATE)
            .edit()
            .putString(courseId, dateIso)
            .apply()
    }

    fun isCourseSkippedOnDate(
        context: Context,
        courseId: String,
        millis: Long = System.currentTimeMillis()
    ): Boolean {
        if (courseId.isBlank()) return false
        val saved = context.getSharedPreferences(PREFS_SKIPPED_DATES, Context.MODE_PRIVATE)
            .getString(courseId, null)
        return isSkippedCourseDate(courseId, millis, if (saved.isNullOrBlank()) emptyMap() else mapOf(courseId to saved))
    }

    internal fun isSkippedCourseDate(
        courseId: String,
        millis: Long,
        skippedByCourse: Map<String, String>
    ): Boolean {
        val target = skippedByCourse[courseId] ?: return false
        return target.isNotBlank() && target == formatDateIso(millis)
    }

    internal fun loadSkippedCourseDates(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS_SKIPPED_DATES, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, String>()
        for ((k, v) in prefs.all) {
            if (v is String && v.isNotBlank()) result[k] = v
        }
        return result
    }

    fun isHolidayDate(millis: Long, holidayDates: Set<String>): Boolean {
        if (holidayDates.isEmpty()) return false
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
        return holidayDates.contains(dateStr)
    }

    fun isConsecutiveContinuation(
        course: CourseItem,
        allCourses: List<CourseItem>,
        currentWeek: Int,
        mergeEnabled: Boolean
    ): Boolean {
        if (!mergeEnabled) return false
        val myStart = parseHhMmToMin(course.startTime)
        val myName = course.name.trim()
        return allCourses.any { other ->
            other.id != course.id &&
                other.autoRecord &&
                other.dayOfWeek == course.dayOfWeek &&
                other.name.trim() == myName &&
                other.isActiveInWeek(currentWeek) &&
                !other.isSkippedInWeek(currentWeek) &&
                parseHhMmToMin(other.startTime) < myStart &&
                (myStart - parseHhMmToMin(other.endTime)) in 0..35
        }
    }

    fun resolveMergedEndTime(
        course: CourseItem,
        allCourses: List<CourseItem>,
        currentWeek: Int,
        mergeEnabled: Boolean
    ): String {
        if (!mergeEnabled || allCourses.isEmpty()) return course.endTime
        val myName = course.name.trim()
        val sameDaySameCourse = allCourses
            .filter {
                it.dayOfWeek == course.dayOfWeek &&
                    it.name.trim() == myName &&
                    it.isActiveInWeek(currentWeek) &&
                    !it.isSkippedInWeek(currentWeek)
            }
            .sortedBy { parseHhMmToMin(it.startTime) }

        var curEndTime = course.endTime
        var curEndMin = parseHhMmToMin(curEndTime)
        for (candidate in sameDaySameCourse) {
            val candStartMin = parseHhMmToMin(candidate.startTime)
            val candEndMin = parseHhMmToMin(candidate.endTime)
            if (candEndMin > curEndMin && (candStartMin - curEndMin) in 0..35) {
                curEndTime = candidate.endTime
                curEndMin = candEndMin
            }
        }
        return curEndTime
    }

    /**
     * 连堂合并课程自动生成每小节交界书签（如“第 1 节结束 · 课间”“第 2 节开始”），仅落入实际录制区间内才写入。
     */
    internal fun computeConsecutiveBoundaryAnchors(
        course: CourseItem,
        allCourses: List<CourseItem>,
        currentWeek: Int,
        mergeEnabled: Boolean,
        recordedSpans: List<RecordedSpan>
    ): List<BookmarkAnchor> {
        if (!mergeEnabled || allCourses.isEmpty() || recordedSpans.isEmpty()) return emptyList()
        val myName = course.name.trim()
        val sameDaySameCourse = allCourses
            .filter {
                it.dayOfWeek == course.dayOfWeek &&
                    it.name.trim() == myName &&
                    it.isActiveInWeek(currentWeek) &&
                    !it.isSkippedInWeek(currentWeek)
            }
            .sortedBy { parseHhMmToMin(it.startTime) }

        val chain = mutableListOf(course)
        var curEndMin = parseHhMmToMin(course.endTime)
        for (candidate in sameDaySameCourse) {
            if (candidate.id == course.id) continue
            val candStartMin = parseHhMmToMin(candidate.startTime)
            val candEndMin = parseHhMmToMin(candidate.endTime)
            if (candEndMin > curEndMin && (candStartMin - curEndMin) in 0..35) {
                chain.add(candidate)
                curEndMin = candEndMin
            }
        }
        val sorted = chain.distinctBy { it.id }.sortedBy { parseHhMmToMin(it.startTime) }
        if (sorted.size < 2) return emptyList()

        val firstWallMs = recordedSpans.minOf { it.wallStartMs }
        val dayZeroMs = Calendar.getInstance().apply {
            timeInMillis = firstWallMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun wallToAudioSec(targetMs: Long): Int? {
            val span = recordedSpans.firstOrNull { targetMs in it.wallStartMs..it.wallEndMs } ?: return null
            return (span.audioStartSec + ((targetMs - span.wallStartMs) / 1000L).toInt()).coerceAtLeast(0)
        }

        val anchors = mutableListOf<BookmarkAnchor>()
        sorted.forEachIndexed { idx, slot ->
            if (idx < sorted.lastIndex) {
                val endMs = dayZeroMs + parseHhMmToMin(slot.endTime) * 60_000L
                wallToAudioSec(endMs)?.let { sec ->
                    anchors.add(BookmarkAnchor(sec, "📌 第 ${idx + 1} 节结束 · 课间（${slot.endTime}）"))
                }
            }
            if (idx > 0) {
                val startMs = dayZeroMs + parseHhMmToMin(slot.startTime) * 60_000L
                wallToAudioSec(startMs)?.let { sec ->
                    anchors.add(BookmarkAnchor(sec, "📌 第 ${idx + 1} 节开始（${slot.startTime}）"))
                }
            }
        }
        return anchors.sortedBy { it.timeSec }.distinctBy { it.timeSec to it.label }
    }

    fun scheduleDailyWeekSync(
        context: Context,
        alarmManager: AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            DAILY_WEEK_SYNC_REQ_CODE,
            Intent(context, InternalAlarmReceiver::class.java).apply { action = ACTION_DAILY_WEEK_SYNC },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    private fun weekStartMondayMillis(timeMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timeMillis
            firstDayOfWeek = Calendar.MONDAY
            val dow = get(Calendar.DAY_OF_WEEK)
            val offset = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY)
            add(Calendar.DAY_OF_MONTH, -offset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun scheduleDelayedAlert(context: Context, courseId: String, delayMinutes: Int = 3) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
            action = ACTION_PRE_CLASS_ALERT
            putExtra(EXTRA_COURSE_ID, courseId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            DELAY_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafe(context, alarmManager, triggerAt, pi)
    }

    fun scheduleAutoStop(context: Context, stopAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
            action = ACTION_AUTO_STOP_RECORDING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AUTO_STOP_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafe(context, alarmManager, stopAtMillis, pi)
    }

    fun cancelAutoStop(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
            action = ACTION_AUTO_STOP_RECORDING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AUTO_STOP_REQ_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleAutoResume(context: Context, triggerAtMillis: Long) {
        if (triggerAtMillis <= System.currentTimeMillis() + 1_000L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
            action = ACTION_AUTO_RESUME_RECORDING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AUTO_RESUME_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafe(context, alarmManager, triggerAtMillis, pi)
    }

    fun cancelAutoResume(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, InternalAlarmReceiver::class.java).apply {
            action = ACTION_AUTO_RESUME_RECORDING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AUTO_RESUME_REQ_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
            pi.cancel()
        }
    }

    fun getNextUpcomingCourse(
        courses: List<CourseItem>,
        currentWeek: Int,
        leadMinutes: Int,
        ignoreWeekFilter: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): UpcomingCourseInfo? {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return courses
            .mapNotNull { course ->
                val trigger = if (ignoreWeekFilter) {
                    if (!course.autoRecord) return@mapNotNull null
                    computeNextTriggerMillis(course, leadMinutes, nowMillis)
                } else {
                    computeRescheduledTriggerMillis(course, currentWeek, leadMinutes, nowMillis)
                        ?: return@mapNotNull null
                }
                UpcomingCourseInfo(
                    course = course,
                    triggerTimeMillis = trigger,
                    triggerTimeText = fmt.format(Date(trigger)),
                    dayLabel = DAY_LABELS.getOrElse(course.dayOfWeek) { "周一" }
                )
            }
            .minByOrNull { it.triggerTimeMillis }
    }

    /**
     * 闹钟预览与课表焦点专用选课：绝不回弹已经下课的历史课程（如 23:00 不再弹出下午/傍晚已结束的课），
     * 优先取正在上课、即将开课或接下来最近的一节未来课程（如明天早八）。
     */
    fun resolveNextAlertCourse(
        courses: List<CourseItem>,
        currentWeek: Int,
        leadMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): CourseItem? = resolveContextCourse(
        courses = courses,
        currentWeek = currentWeek,
        leadMinutes = leadMinutes,
        nowMillis = nowMillis,
        includeRecentEndedWindowMinutes = 0
    )

    /**
     * 按当前真实课表上下文智能选课：
     * 1) 正在上课中；2) 30 分钟内即将开课；3) 仅在 [includeRecentEndedWindowMinutes] 分钟内刚下课拖堂；
     * 4) 本周/下周下一节即将触发的未来课程（含明天首节课）；5) 有效课兜底。
     */
    fun resolveContextCourse(
        courses: List<CourseItem>,
        currentWeek: Int,
        leadMinutes: Int,
        nowMillis: Long = System.currentTimeMillis(),
        includeRecentEndedWindowMinutes: Int = 15
    ): CourseItem? {
        if (courses.isEmpty()) return null
        val activeInWeek = courses.filter { it.isActiveInWeek(currentWeek) && !it.isSkippedInWeek(currentWeek) }
        val pool = activeInWeek.ifEmpty { courses }

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayIdx = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val todayCourses = pool.filter { it.dayOfWeek == todayIdx }

        // 1. 正在上课中（开课前 15 分钟到下课之间），同距离优选开启自动录音的课程
        val ongoing = todayCourses
            .filter { c ->
                val st = parseHhMmToMin(c.startTime)
                val et = parseHhMmToMin(c.endTime)
                nowMin in (st - 15)..et
            }
            .sortedWith(
                compareBy<CourseItem> { kotlin.math.abs(parseHhMmToMin(it.startTime) - nowMin) }
                    .thenByDescending { it.autoRecord }
            )
            .firstOrNull()
        if (ongoing != null) return ongoing

        // 2. 今天 30 分钟内即将开课，同时段优选开启自动录音的课程
        val soonToday = todayCourses
            .filter { c ->
                val st = parseHhMmToMin(c.startTime)
                st in (nowMin + 1)..(nowMin + 30)
            }
            .sortedWith(
                compareBy<CourseItem> { parseHhMmToMin(it.startTime) }
                    .thenByDescending { it.autoRecord }
            )
            .firstOrNull()
        if (soonToday != null) return soonToday

        // 3. 仅在下课后短窗口（默认 15 分钟内）才视为刚下课拖堂；超时一律切向下一节未来课
        if (includeRecentEndedWindowMinutes > 0) {
            val recentEndedToday = todayCourses
                .filter { c ->
                    val elapsedAfterEnd = nowMin - parseHhMmToMin(c.endTime)
                    elapsedAfterEnd in 1..includeRecentEndedWindowMinutes
                }
                .sortedWith(
                    compareByDescending<CourseItem> { parseHhMmToMin(it.endTime) }
                        .thenByDescending { it.autoRecord }
                )
                .firstOrNull()
            if (recentEndedToday != null) return recentEndedToday
        }

        // 4. 接下来即将提醒的未来课程（优先本周/跨周开启自动录音的课，若均未开启再放开 autoRecord 选最近一节未来课）
        val upcomingAuto = getNextUpcomingCourse(
            courses = courses,
            currentWeek = currentWeek,
            leadMinutes = leadMinutes,
            ignoreWeekFilter = activeInWeek.isEmpty(),
            nowMillis = nowMillis
        )?.course
        if (upcomingAuto != null) return upcomingAuto

        val upcomingAny = pool
            .map { c -> c to computeNextTriggerMillis(c, leadMinutes, nowMillis) }
            .minByOrNull { it.second }
            ?.first
        if (upcomingAny != null) return upcomingAny

        // 5. 兜底
        return pool.sortedByDescending { it.autoRecord }.firstOrNull()
    }

    private fun parseHhMmToMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun computeNextTriggerMillis(course: CourseItem, leadMinutes: Int, nowMillis: Long): Long {
        val parts = course.startTime.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val targetCalDay = when (course.dayOfWeek) {
            0 -> Calendar.MONDAY
            1 -> Calendar.TUESDAY
            2 -> Calendar.WEDNESDAY
            3 -> Calendar.THURSDAY
            4 -> Calendar.FRIDAY
            5 -> Calendar.SATURDAY
            else -> Calendar.SUNDAY
        }

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_WEEK, targetCalDay)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, -leadMinutes)
        }
        if (cal.timeInMillis <= nowMillis + 2_000L) {
            cal.add(Calendar.WEEK_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun computeCourseEndMillis(endTime: String): Long {
        val parts = endTime.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 40
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return if (cal.timeInMillis > now + 60_000L) {
            cal.timeInMillis
        } else {
            now + 45 * 60_000L
        }
    }

    /**
     * 下课拖堂宽限延录计算：在基础下课时间上顺延 [graceMinutes] 分钟，
     * 若当天紧接着有下一节本周活跃课程，则硬截断在下一节上课前 [bufferBeforeNextMin] 分钟。
     */
    fun computeAutoStopWithOvertimeGraceMillis(
        baseStopAtMillis: Long,
        graceMinutes: Int,
        currentDayOfWeek: Int?,
        allCourses: List<CourseItem>,
        currentWeek: Int,
        excludeCourseId: String = "",
        bufferBeforeNextMin: Int = 2
    ): Long {
        val safeGrace = graceMinutes.coerceIn(0, 15)
        if (safeGrace <= 0) return baseStopAtMillis
        val desiredStopAt = baseStopAtMillis + safeGrace * 60_000L
        val dayIdx = currentDayOfWeek ?: return desiredStopAt
        val baseCal = Calendar.getInstance().apply {
            timeInMillis = baseStopAtMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayMidnightMs = baseCal.timeInMillis
        val nextStartMs = allCourses
            .asSequence()
            .filter {
                it.id != excludeCourseId &&
                    it.dayOfWeek == dayIdx &&
                    it.isActiveInWeek(currentWeek) &&
                    !it.isSkippedInWeek(currentWeek)
            }
            .map { dayMidnightMs + parseHhMmToMin(it.startTime) * 60_000L }
            .filter { it >= baseStopAtMillis }
            .minOrNull()
            ?: return desiredStopAt
        val hardCap = (nextStartMs - bufferBeforeNextMin * 60_000L).coerceAtLeast(baseStopAtMillis)
        return minOf(desiredStopAt, hardCap)
    }

    internal fun scheduleExactSafe(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        operation: PendingIntent
    ) {
        val canExact = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
        }.getOrDefault(false)

        if (canExact) {
            val scheduledExact = runCatching {
                val showIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    operation
                )
            }.isSuccess
            if (scheduledExact) return
        }
        // 部分国产 ROM（MIUI / HyperOS / OriginOS）会限制精确闹钟配额，降级为非精确提醒避免启动崩溃
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }
}
