package com.kejipad.app.model

import java.security.MessageDigest
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal enum class AcademicTaskKind(val label: String) {
    ASSIGNMENT("作业提交"), EXAM("考试"), EXAM_REGISTRATION("考试报名")
}

internal enum class AcademicTaskAction { SET, CHANGE, CANCEL, REVIEW }
internal enum class AcademicTaskStatus { ACTIVE, REVIEW, CANCELLED, DELETED }

internal data class AcademicTaskEvidence(
    val noteId: String,
    val courseId: String,
    val lessonDay: LocalDate,
    val recordedStartMillis: Long,
    val order: Int,
    val timeSec: Int,
    val transcript: String,
    val kind: AcademicTaskKind
)

internal data class AcademicTaskSignal(
    val id: String,
    val title: String,
    val course: String,
    val day: LocalDate?,
    val clock: LocalTime?,
    val action: AcademicTaskAction,
    val evidence: AcademicTaskEvidence
)

internal data class AcademicTimetableTask(
    val id: String,
    val title: String,
    val course: String,
    val day: LocalDate?,
    val clock: LocalTime?,
    val status: AcademicTaskStatus,
    val evidence: AcademicTaskEvidence,
    val done: Boolean = false,
    val userManaged: Boolean = false
)

private val orderOfEvidence = compareBy<AcademicTaskEvidence> { it.recordedStartMillis }.thenBy { it.order }
private val tag = Regex("""^\s*<!--\s*SCHEDULE_EVIDENCE:\s*(.{8,240}?)\s*-->\s*$""")
private val scopeAmbiguity = Regex("例如|举例|这是例|比如|假如|假设|要是|如果|听说|同学[问说:]|学生[问说:]|会不会|不用考试吗|我们要不要|是不是|去年|上学期|上届|上一届|历年|上一年|原以为|往年|假设题|演示")
private val doubtful = Regex("可能|暂定|待定|看情况|不一定|另行通知|尚未|未确定|没确定|没有确定|还没定|再通知|再定|不确定|大概|左右|是否")
private val change = Regex("改到|改为|改至|调整到|调整为|调整至|延到|延期至|延期到|推迟到|推迟至|提前到|提前至|改期到|顺延到|重新定在")
private val unspecifiedChange = Regex("改期|延期|推迟|提前|调整|延后|变更|顺延|改时间")
private val cancellation = Regex("取消|作废|不再.{0,7}(?:交|考试|报名)|不(?:用|必|需要)(?:再)?(?:提交|上交|交|考试|报名)|(?:作业|考试|报名)不(?:交|考|报)了")
private val notCancellation = Regex("不取消|没有取消|没取消|不要取消|不予取消|取消不了|取消之外|不能取消|不得取消|不应取消|尚未取消|暂不取消|不必取消|不会取消|未取消")
private val negatedInstruction = Regex("不会|不安排|不是|并非|没有|没说|尚无|还没|不考|不交|不必|无需|不用|不要|不再|不需要|不能|不提交|不改|不延|不推迟|作废")
private val contrast = Regex("但|而是|不过|改用|换成|仍需|还是|仅限|只是|别把|纸质|电子")
private val terminalCancellation = Regex("取消(?:了)?$|作废(?:了)?$|(?:不交|不考|不报名)了$|(?:不再|不用|不必|不需要)(?:再)?(?:提交|上交|交|考试|报名)(?:了)?$")
private val assignmentWords = Regex("作业|实验报告|课程论文|大作业|报告")
private val submission = Regex("提交|上交|交到|交给|上传|截止|交齐|交完|交作业|交报告|交论文|交[，。；！!]*$")
private val firmSubmission = Regex("请|必须|务必|要求|截止|之前|以前|上传|上交|提交|交到|交给|交齐|交完|按时|记得|别忘|交[，。；！!\\s]*$")
private val firmExam = Regex("举行|定于|定为|定在|安排在|安排为|确定在|将于|统一.{0,6}考|[日号天一二三四五六]考|开考|考试时间|报名时间|报名截止|开始报名|开放报名|截止")
private val genericExam = Regex("期中考试|期末考试|结课考试|阶段考试|期中考|期末考|补考|考试|第[一二三四五六七八九十0-9]+次测验|测验")
private val namedAssignment = Regex("第[一二三四五六七八九十0-9]{1,3}(?:次|周|章|讲|单元)?(?:课后)?(?:大作业|作业|实验报告|课程论文|报告)|(?:课程)?大作业[一二三四五六七八九十0-9]{0,3}|(?:作业|实验报告)[一二三四五六七八九十0-9]{1,3}|课程论文|实验报告")
private val quotedTopic = Regex("《([^》]{2,36})》")
private val topicNumber = Regex("[一二两三四五六七八九十0-9]{1,3}")
private const val numeral = "[0-9零〇一二两三四五六七八九十]"
private val chineseDate = Regex("""(?:(($numeral{4}))年)?($numeral{1,3})月($numeral{1,3})[日号]""")
private val isoDate = Regex("""(?<!\d)(20\d{2})[-./](\d{1,2})[-./](\d{1,2})(?!\d)""")
private val explicitWeek = Regex("""(?<![上下前后])(本|这|下)(?:周|星期)([一二三四五六日天1-7])""")
private val relativeDay = Regex("今天|明天|后天")
private val looseDay = Regex("""(?:下下|上|前两|后两)周|(?<![本这下])(?:周|星期)[一二三四五六日天1-7]|(?:几|哪)[天日号]|月底|月初|下次|次日|明年|明早|明晚|礼拜|之后|过后""")
private val exactClock = Regex("""(?<!\d)([01]?\d|2[0-3]):([0-5]\d)(?!\d)""")
private val chineseClock = Regex("""(凌晨|上午|早上|中午|下午|晚上)?($numeral{1,3})点(?:($numeral{1,3})分|(半))?""")
private val heading = Regex("""(?m)^\s*<!-- CLASS_AFFAIRS_(START|END) -->\s*$""")
private val sentenceBreaks = Regex("""(?:[。！？!?；;\n])""")

private fun normalized(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("""\s+"""), "")
private fun digit(c: Char) = c.digitToIntOrNull() ?: when (c) {
    '零', '〇' -> 0
    '一' -> 1
    '二', '两' -> 2
    '三' -> 3
    '四' -> 4
    '五' -> 5
    '六' -> 6
    '七' -> 7
    '八' -> 8
    '九' -> 9
    else -> null
}
private fun textNumber(value: String): Int? {
    if ('十' in value) {
        val parts = value.split('十')
        if (parts.size != 2 || parts.any { it.length > 1 }) return null
        val tens = parts[0].firstOrNull()?.let { digit(it) ?: return null } ?: 1
        val ones = parts[1].firstOrNull()?.let { digit(it) ?: return null } ?: 0
        return tens * 10 + ones
    }
    return value.map { digit(it) ?: return null }.joinToString("").toIntOrNull()
}

private fun safeDate(y: Int, m: Int, d: Int): LocalDate? =
    runCatching { LocalDate.of(y, m, d) }.getOrNull()

private fun concreteDate(sentence: String, sourceDay: LocalDate): LocalDate? {
    val dates = mutableListOf<LocalDate>()
    val copy = StringBuilder(sentence)
    fun removeMatch(match: MatchResult) {
        match.range.forEach { copy.setCharAt(it, ' ') }
    }
    for (m in isoDate.findAll(sentence)) {
        dates += safeDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) ?: return null
        removeMatch(m)
    }
    for (m in chineseDate.findAll(copy.toString())) {
        val yearText = m.groupValues[1]
        val month = textNumber(m.groupValues[3]) ?: return null
        val day = textNumber(m.groupValues[4]) ?: return null
        if (yearText.isNotBlank()) {
            dates += safeDate(textNumber(yearText) ?: return null, month, day) ?: return null
        } else {
            val inWindow = (sourceDay.year..sourceDay.year + 1).mapNotNull { safeDate(it, month, day) }.filter {
                it >= sourceDay && it <= sourceDay.plusDays(183)
            }
            dates += inWindow.singleOrNull() ?: return null
        }
        removeMatch(m)
    }
    for (m in explicitWeek.findAll(copy.toString())) {
        val dow = when (m.groupValues[2]) {
            "日", "天" -> 7
            else -> textNumber(m.groupValues[2]) ?: return null
        }
        val monday = sourceDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        dates += monday.plusDays((dow - 1L) + if (m.groupValues[1] == "下") 7L else 0L)
        removeMatch(m)
    }
    for (m in relativeDay.findAll(copy.toString())) {
        dates += sourceDay.plusDays(when (m.value) { "明天" -> 1; "后天" -> 2; else -> 0 }.toLong())
        removeMatch(m)
    }
    if (looseDay.containsMatchIn(copy)) return null
    return dates.distinct().singleOrNull()?.takeIf { it >= sourceDay && it <= sourceDay.plusDays(366) }
}

private val ambiguousNightBoundary = Regex("""晚上(?:0?0[:点]|12[:点]|零点|十二点)""")

private fun clockHour(hour: Int, partOfDay: String, isTwentyFourHourText: Boolean): Int? = when (partOfDay) {
    "" -> hour.takeIf { it in 0..23 && (isTwentyFourHourText || it == 0 || it >= 13) }
    "凌晨" -> if (hour == 12) 0 else hour.takeIf { it in 0..5 }
    "上午" -> hour.takeIf { it in 1..11 }
    "早上" -> hour.takeIf { it in 5..11 }
    "中午" -> hour.takeIf { it in 12..13 }
    "下午" -> when (hour) { in 1..11 -> hour + 12; in 13..19 -> hour; else -> null }
    "晚上" -> when (hour) { in 5..11 -> hour + 12; in 17..23 -> hour; else -> null }
    else -> null
}

private fun concreteClock(sentence: String): LocalTime? {
    val clocks = mutableSetOf<LocalTime>()
    for (m in exactClock.findAll(sentence)) {
        val digits = m.groupValues[1]
        val prefix = sentence.substring(0, m.range.first).takeLast(2)
            .takeIf { it in listOf("凌晨", "上午", "早上", "中午", "下午", "晚上") }.orEmpty()
        val hour = clockHour(digits.toInt(), prefix, digits.length == 2) ?: return null
        clocks += LocalTime.of(hour, m.groupValues[2].toInt())
    }
    for (m in chineseClock.findAll(sentence)) {
        val number = textNumber(m.groupValues[2]) ?: return null
        val minute = when {
            m.groupValues[4].isNotBlank() -> 30
            m.groupValues[3].isBlank() -> 0
            else -> textNumber(m.groupValues[3]) ?: return null
        }
        val hour = clockHour(number, m.groupValues[1], false) ?: return null
        clocks += runCatching { LocalTime.of(hour, minute) }.getOrNull() ?: return null
    }
    return clocks.singleOrNull()
}

private data class Topic(val name: String, val stable: Boolean, val kind: AcademicTaskKind)
private fun topicOf(text: String): Topic? {
    val exam = genericExam.findAll(text).toList()
    val isAssignment = assignmentWords.containsMatchIn(text)
    if (exam.isNotEmpty()) {
        if (isAssignment) return null
        val match = exam.map {
            when (it.value) {
                "期末考" -> "期末考试"
                "期中考" -> "期中考试"
                else -> canonicalNumberedTopic(it.value)
            }
        }
        val distinct = match.filter { it != "考试" }.distinct()
        if (distinct.size > 1) return null
        val base = distinct.singleOrNull() ?: "考试"
        val registration = text.contains("报名")
        if (registration && (!Regex("报名截止|报名.{0,12}(?:截止|之前|以前|完成)|(?:报名时间|开始报名|开放报名|报名定于)|报名.{0,9}(?:改到|改为|延到|取消|作废)").containsMatchIn(text)
            && !cancellation.containsMatchIn(text))) return null
        return Topic(
            if (registration) base + "报名" else base,
            base !in listOf("考试", "测验"),
            if (registration) AcademicTaskKind.EXAM_REGISTRATION else AcademicTaskKind.EXAM
        )
    }
    if (!isAssignment) return null
    val labels = (quotedTopic.findAll(text).map { "《" + it.groupValues[1] + "》" }.toList()
        .ifEmpty { namedAssignment.findAll(text).map { canonicalNumberedTopic(it.value) }.toList() }).distinct()
    if (labels.size > 1) return null
    val specific = labels.singleOrNull()
    return Topic(specific ?: "本次作业", specific != null && specific !in listOf("实验报告", "大作业"), AcademicTaskKind.ASSIGNMENT)
}

private fun canonicalNumberedTopic(name: String): String =
    topicNumber.replace(name) { textNumber(it.value)?.toString() ?: it.value }

private fun stableTaskId(courseId: String, topic: Topic): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(listOf(courseId, topic.kind.name, topic.name)
            .joinToString("\u0000").toByteArray())
    return "academic_" + digest.joinToString("") { "%02x".format(it) }.take(32)
}

/**
 * The model can nominate only a verbatim sentence from the affairs block. A local check must also
 * find that sentence, an explicit subject/action, and the date in the current original recording.
 */
internal fun academicTaskSignals(
    record: String,
    note: ClassNote,
    capturedCourse: CourseItem,
    capturedZone: String,
    expectedNoteId: String
): List<AcademicTaskSignal> {
    if (capturedZone.isBlank() || note.id != expectedNoteId || note.derivedFromNoteId != null ||
        note.scheduleCourseId != capturedCourse.id || note.deletedAtMillis != 0L || note.recordedSpans.isEmpty()) return emptyList()
    val zone = runCatching { ZoneId.of(capturedZone) }.getOrNull() ?: return emptyList()
    val sourceDay = runCatching { LocalDate.parse(note.lessonDate) }.getOrNull() ?: return emptyList()
    val spans = note.recordedSpans
    fun dayAt(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    if (spans.any { it.wallStartMs <= 0L || it.wallEndMs <= it.wallStartMs ||
            dayAt(it.wallStartMs) != sourceDay || dayAt(it.wallEndMs - 1) != sourceDay }) return emptyList()
    var inside = false
    val nominees = linkedSetOf<String>()
    var fenced = false
    for (line in record.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.startsWith("\u0060\u0060\u0060")) fenced = !fenced
        if (fenced) continue
        val blockMark = heading.matchEntire(trimmed)
        if (blockMark != null) {
            inside = blockMark.groupValues[1] == "START"
        } else if (inside && nominees.size < 40) {
            tag.matchEntire(trimmed)?.groupValues?.get(1)?.let { nominees.add(normalized(it).trimEnd('。', '.', '！', '!')) }
        }
    }
    val started = spans.minOf { it.wallStartMs }
    val result = mutableListOf<AcademicTaskSignal>()
    var order = 0
    for (segment in note.transcript) {
        for (raw in segment.text.split(sentenceBreaks)) {
            order++
            val sentence = normalized(raw)
            if (sentence.length !in 6..240 || scopeAmbiguity.containsMatchIn(sentence) ||
                segment.text.trimEnd().endsWith('？') || segment.text.trimEnd().endsWith('?')) continue
            val topic = topicOf(sentence)?.takeIf { it.stable } ?: continue
            val nominated = sentence in nominees
            if (!nominated) continue
            val canonicalTail = canonicalNumberedTopic(sentence)
            val cancelsNamedTask = terminalCancellation.containsMatchIn(sentence) ||
                canonicalTail.endsWith("取消" + topic.name) || canonicalTail.endsWith("取消本次" + topic.name)
            val cancelled = cancelsNamedTask && cancellation.containsMatchIn(sentence) &&
                !notCancellation.containsMatchIn(sentence) && !doubtful.containsMatchIn(sentence) &&
                !contrast.containsMatchIn(sentence)
            if (!cancelled && (negatedInstruction.containsMatchIn(sentence) || cancellation.containsMatchIn(sentence))) continue
            val changed = change.find(sentence)
            val relevant = when (topic.kind) {
                AcademicTaskKind.ASSIGNMENT -> submission.containsMatchIn(sentence) && firmSubmission.containsMatchIn(sentence)
                else -> firmExam.containsMatchIn(sentence)
            }
            val ambiguous = doubtful.containsMatchIn(sentence)
            val cue = changed?.let { sentence.substring(it.range.last + 1) } ?: sentence
            val date = if (cancelled || ambiguous || ambiguousNightBoundary.containsMatchIn(cue)) null else concreteDate(cue, sourceDay)
            val action = when {
                cancelled -> AcademicTaskAction.CANCEL
                changed != null && date != null -> AcademicTaskAction.CHANGE
                changed != null || unspecifiedChange.containsMatchIn(sentence) -> AcademicTaskAction.REVIEW
                relevant && date != null -> AcademicTaskAction.SET
                relevant -> AcademicTaskAction.REVIEW
                else -> continue
            }
            val time = if (date == null) null else concreteClock(cue)
            val title = (if (topic.kind == AcademicTaskKind.ASSIGNMENT) topic.name + " · 提交" else topic.name)
            result += AcademicTaskSignal(
                stableTaskId(capturedCourse.id, topic), title, capturedCourse.name, date, time, action,
                AcademicTaskEvidence(note.id, capturedCourse.id, sourceDay, started, order,
                    segment.timeSec.coerceAtLeast(0), raw.trim(), topic.kind)
            )
        }
    }
    if (result.size > 60) return emptyList()
    return result
}

/** Automatic replay must never undo a person's edit, completion, or deletion. */
internal fun reduceAcademicTasks(
    existing: Map<String, AcademicTimetableTask>,
    signals: List<AcademicTaskSignal>
): Map<String, AcademicTimetableTask> {
    val result = existing.toMutableMap()
    for (signal in signals.sortedWith(compareBy(orderOfEvidence) { it.evidence })) {
        val prev = result[signal.id]
        if (prev?.userManaged == true || prev != null && orderOfEvidence.compare(signal.evidence, prev.evidence) <= 0) continue
        val sameDayAndTime = prev?.day == signal.day && (prev?.clock == signal.clock || prev?.clock == null || signal.clock == null)
        val status = when (signal.action) {
            AcademicTaskAction.CANCEL -> AcademicTaskStatus.CANCELLED
            AcademicTaskAction.REVIEW -> if (prev?.status == AcademicTaskStatus.CANCELLED) AcademicTaskStatus.CANCELLED else AcademicTaskStatus.REVIEW
            AcademicTaskAction.CHANGE -> AcademicTaskStatus.ACTIVE
            AcademicTaskAction.SET -> when {
                prev == null -> AcademicTaskStatus.ACTIVE
                prev.status == AcademicTaskStatus.ACTIVE && sameDayAndTime -> AcademicTaskStatus.ACTIVE
                else -> AcademicTaskStatus.REVIEW
            }
        }
        if (signal.day == null && status == AcademicTaskStatus.ACTIVE) continue
        result[signal.id] = AcademicTimetableTask(
            signal.id, signal.title, signal.course, signal.day.takeIf { status == AcademicTaskStatus.ACTIVE },
            (signal.clock ?: prev?.clock.takeIf { sameDayAndTime && signal.action == AcademicTaskAction.SET })
                .takeIf { status == AcademicTaskStatus.ACTIVE }, status, signal.evidence
        )
    }
    return result
}

internal fun userEditAcademicTask(
    task: AcademicTimetableTask, title: String, course: String, day: LocalDate, clock: LocalTime?, done: Boolean
): AcademicTimetableTask = task.copy(title = title, course = course, day = day, clock = clock, done = done, userManaged = true)

internal fun userDeleteAcademicTask(task: AcademicTimetableTask): AcademicTimetableTask = task.copy(
    title = "", course = "", day = null, clock = null, status = AcademicTaskStatus.DELETED,
    userManaged = true, evidence = task.evidence.copy(transcript = "")
)

/** Never show model nomination markup as teacher-facing note content. */
internal fun stripAcademicTaskEvidence(text: String): String =
    text.lineSequence().filterNot { tag.matches(it) }.joinToString("\n")
