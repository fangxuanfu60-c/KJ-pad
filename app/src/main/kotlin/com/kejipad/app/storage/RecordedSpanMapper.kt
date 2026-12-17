package com.kejipad.app.storage

import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.RecordedSpan
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class SpanAlignmentResult(
    val audioTimeSec: Int,
    val duringGap: Boolean,
    val noteHint: String
)

data class PeriodBoundaryAnchor(
    val periodLabel: String,
    val startWallMillis: Long
)

/**
 * 墙钟时间（System.currentTimeMillis）与音频物理偏移（audioOffsetSec）双向映射工具，
 * 以及课表子节次（45 分钟小节 / 10~25 分钟课间）自动续录边界计算引擎。
 */
object RecordedSpanMapper {

    private const val EDGE_TOLERANCE_MS = 15L * 60_000L

    fun wallMillisToAudioOffset(
        wallMillis: Long,
        spans: List<RecordedSpan>,
        maxDurationSec: Int
    ): SpanAlignmentResult? {
        if (wallMillis <= 0L || spans.isEmpty()) return null
        val sorted = spans.sortedBy { it.wallStartMs }
        val capSec = maxOf(maxDurationSec, sorted.maxOfOrNull { it.audioEndSec } ?: 0)

        sorted.firstOrNull { wallMillis in it.wallStartMs..it.wallEndMs }?.let { span ->
            val offsetInSpan = ((wallMillis - span.wallStartMs) / 1000L).toInt().coerceAtLeast(0)
            val spanMax = maxOf(span.audioStartSec, span.audioEndSec)
            val mapped = (span.audioStartSec + offsetInSpan).coerceIn(span.audioStartSec, spanMax)
            return SpanAlignmentResult(
                audioTimeSec = mapped.coerceIn(0, capSec),
                duringGap = false,
                noteHint = ""
            )
        }

        val first = sorted.first()
        if (wallMillis < first.wallStartMs) {
            return if (first.wallStartMs - wallMillis <= EDGE_TOLERANCE_MS) {
                SpanAlignmentResult(
                    audioTimeSec = first.audioStartSec.coerceIn(0, capSec),
                    duringGap = true,
                    noteHint = "开录前拍下，已对齐开头"
                )
            } else {
                null
            }
        }

        for (i in 0 until sorted.lastIndex) {
            val left = sorted[i]
            val right = sorted[i + 1]
            if (wallMillis > left.wallEndMs && wallMillis < right.wallStartMs) {
                return SpanAlignmentResult(
                    audioTimeSec = right.audioStartSec.coerceIn(0, capSec),
                    duringGap = true,
                    noteHint = "课间/暂停期间拍摄，已对齐复录起点"
                )
            }
        }

        val last = sorted.last()
        if (wallMillis > last.wallEndMs && wallMillis - last.wallEndMs <= EDGE_TOLERANCE_MS) {
            return SpanAlignmentResult(
                audioTimeSec = last.audioEndSec.coerceIn(0, capSec),
                duringGap = true,
                noteHint = "停录后拍下，已附着至结尾"
            )
        }
        return null
    }

    fun audioOffsetToWallMillis(audioSec: Int, spans: List<RecordedSpan>): Long? {
        if (spans.isEmpty() || audioSec < 0) return null
        val sorted = spans.sortedBy { it.audioStartSec }
        sorted.firstOrNull { audioSec in it.audioStartSec..it.audioEndSec }?.let { span ->
            return span.wallStartMs + (audioSec - span.audioStartSec).toLong() * 1000L
        }
        val nearest = sorted.minByOrNull { span ->
            when {
                audioSec < span.audioStartSec -> span.audioStartSec - audioSec
                audioSec > span.audioEndSec -> audioSec - span.audioEndSec
                else -> 0
            }
        } ?: return null
        return when {
            audioSec <= nearest.audioStartSec -> nearest.wallStartMs
            else -> nearest.wallEndMs
        }
    }

    fun formatAudioSec(sec: Int): String {
        val safe = sec.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatWallClockHHmm(wallMillis: Long): String {
        if (wallMillis <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(wallMillis))
    }

    fun formatDualTimestamp(audioSec: Int, spans: List<RecordedSpan>): String {
        val base = formatAudioSec(audioSec)
        val wall = audioOffsetToWallMillis(audioSec, spans) ?: return base
        val hhmm = formatWallClockHHmm(wall)
        return if (hhmm.isNotBlank()) "$base | $hhmm" else base
    }

    /**
     * 当无法读取照片 EXIF 日期但 AI 识别到了水印中的时间（可能是仅含 "HH:mm:ss"），结合笔记当天日期合成为毫秒时间戳。
     */
    fun resolveWatermarkTimestampOnDate(rawWatermark: String, referenceDayMillis: Long): Long? {
        val clean = rawWatermark.trim()
        if (clean.isBlank()) return null

        val fullPatterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy.MM.dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy/MM/dd HH:mm"
        )
        for (pat in fullPatterns) {
            runCatching {
                SimpleDateFormat(pat, Locale.CHINA).apply { isLenient = false }.parse(clean)?.time
            }.getOrNull()?.let { return it }
        }

        val hhmmMatch = Regex("""(\d{1,2})[:：](\d{2})(?:[:：](\d{2}))?""").find(clean) ?: return null
        val hour = hhmmMatch.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val min = hhmmMatch.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        val sec = hhmmMatch.groupValues.getOrNull(3)?.toIntOrNull()?.takeIf { it in 0..59 } ?: 0
        if (referenceDayMillis <= 0L) return null

        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceDayMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, min)
            set(Calendar.SECOND, sec)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun mergeRecordedSpans(orderedParts: List<ClassNote>): List<RecordedSpan> {
        if (orderedParts.isEmpty()) return emptyList()
        var offsetSec = 0
        val out = mutableListOf<RecordedSpan>()
        for (part in orderedParts) {
            val partDur = part.durationSec.coerceAtLeast(0)
            part.recordedSpans.forEach { span ->
                out.add(
                    RecordedSpan(
                        wallStartMs = span.wallStartMs,
                        wallEndMs = span.wallEndMs,
                        audioStartSec = (offsetSec + span.audioStartSec).coerceAtLeast(0),
                        audioEndSec = (offsetSec + span.audioEndSec).coerceAtLeast(offsetSec + span.audioStartSec)
                    )
                )
            }
            offsetSec += partDur
        }
        return out.sortedBy { it.audioStartSec }
    }

    /**
     * 基于课表节次（如第 1 节 07:40–08:25、第 2 节 08:35–09:20、第 3 节 09:45–10:30），
     * 计算本场课程录音中所有后续子节次的开课时间点，供课间暂停后到点精准自动续录使用。
     */
    fun computeSessionResumeAnchors(
        courseId: String,
        courseName: String,
        allCourses: List<CourseItem>,
        slots: List<PeriodSlot>,
        currentWeek: Int,
        mergeEnabled: Boolean,
        scheduledClassEndAtMillis: Long,
        sessionStartWallMs: Long
    ): List<PeriodBoundaryAnchor> {
        if (slots.isEmpty() || (courseId.isBlank() && courseName.isBlank())) return emptyList()
        val calNow = Calendar.getInstance().apply { timeInMillis = sessionStartWallMs }
        val dow = when (calNow.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
        val sessionMin = calNow.get(Calendar.HOUR_OF_DAY) * 60 + calNow.get(Calendar.MINUTE)

        val primaryCourse = allCourses.find { courseId.isNotBlank() && it.id == courseId }
            ?: allCourses.filter {
                it.name.trim() == courseName.trim() &&
                    it.dayOfWeek == dow &&
                    it.isActiveInWeek(currentWeek) &&
                    !it.isSkippedInWeek(currentWeek)
            }.minByOrNull { abs(parseHhMmToMin(it.startTime) - sessionMin) }
            ?: return emptyList()

        val blockCourses = mutableListOf(primaryCourse)
        if (mergeEnabled) {
            val sameDaySameCourse = allCourses.filter {
                it.id != primaryCourse.id &&
                    it.dayOfWeek == primaryCourse.dayOfWeek &&
                    it.name.trim() == primaryCourse.name.trim() &&
                    com.kejipad.app.model.CoursePromptPolicy.canShareRecording(primaryCourse, it, currentWeek) &&
                    it.isActiveInWeek(currentWeek) &&
                    !it.isSkippedInWeek(currentWeek)
            }.sortedBy { parseHhMmToMin(it.startTime) }

            var curEndMin = parseHhMmToMin(primaryCourse.endTime)
            for (cand in sameDaySameCourse) {
                val candStartMin = parseHhMmToMin(cand.startTime)
                val candEndMin = parseHhMmToMin(cand.endTime)
                if (candEndMin > curEndMin && (candStartMin - curEndMin) in 0..35) {
                    blockCourses.add(cand)
                    curEndMin = candEndMin
                }
            }
        }

        val anchors = LinkedHashMap<Long, PeriodBoundaryAnchor>()
        for (course in blockCourses) {
            val cStartMin = parseHhMmToMin(course.startTime)
            val cEndMin = parseHhMmToMin(course.endTime)
            val nodeEnd = course.startNode + course.step.coerceAtLeast(1) - 1
            val coveredSlots = slots.filter { slot ->
                val nodeNum = slot.id.toIntOrNull()
                val matchByNode = nodeNum != null && nodeNum in course.startNode..nodeEnd
                val sMin = parseHhMmToMin(slot.startTime)
                val eMin = parseHhMmToMin(slot.endTime)
                val matchByTime = sMin >= cStartMin - 5 && eMin <= cEndMin + 5
                matchByNode || matchByTime
            }

            coveredSlots.forEach { slot ->
                val parts = slot.startTime.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
                val m = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach
                val triggerCal = Calendar.getInstance().apply {
                    timeInMillis = sessionStartWallMs
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val triggerMs = triggerCal.timeInMillis
                val afterStart = triggerMs > sessionStartWallMs + 60_000L
                val beforeClassEnd = scheduledClassEndAtMillis <= 0L || triggerMs < scheduledClassEndAtMillis - 60_000L
                if (afterStart && beforeClassEnd && !anchors.containsKey(triggerMs)) {
                    anchors[triggerMs] = PeriodBoundaryAnchor(
                        periodLabel = slot.label.ifBlank { "第 ${slot.id} 节" },
                        startWallMillis = triggerMs
                    )
                }
            }
        }
        return anchors.values.sortedBy { it.startWallMillis }
    }

    private fun parseHhMmToMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }
}
