package com.kejipad.app

import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.ai.ClassroomAskClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.storage.BreakAudioRange
import com.kejipad.app.storage.SCHEDULED_BREAK_CUE
import com.kejipad.app.storage.ScheduledBreakContext
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ScheduledBreakContextTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun wall(time: String) =
        LocalDateTime.parse("2026-12-14T" + time).atZone(zone).toInstant().toEpochMilli()

    private val morning = CourseItem("lesson", "生态学", "张老师", "A301", 0, "1",
        startNode = 1, step = 2, startTime = "07:40", endTime = "09:20")
    private val periods = listOf(
        PeriodSlot("1", "第1节", "07:40", "08:25"),
        PeriodSlot("2", "第2节", "08:35", "09:20"),
        PeriodSlot("3", "第3节", "09:45", "10:30")
    )

    @Test fun scheduledSlotsRatherThanFixedLessonLengthMarkOnlyTheActualGap() {
        val gap = ScheduledBreakContext.fromSchedule("lesson", listOf(morning), periods,
            week = 14, mergeConsecutive = false, sessionStartMs = wall("07:39"), zone = zone).single()
        assertEquals(wall("08:25"), gap.startWallMs)
        assertEquals(wall("08:35"), gap.endWallMs)
        assertTrue(gap.containsWallTime(wall("08:30")))
        assertFalse(gap.containsWallTime(wall("08:35")))
    }

    @Test fun absentIdWrongSelectedCourseInvalidWeekAndOtherClassMeanNoGuess() {
        fun windows(id: String, courses: List<CourseItem>, week: Int = 14, start: String = "07:39") =
            ScheduledBreakContext.fromSchedule(id, courses, periods, week, false, wall(start), zone)
        assertTrue(windows("free", listOf(morning)).isEmpty())
        assertTrue(windows("lesson", emptyList()).isEmpty())
        assertTrue(windows("lesson", listOf(morning.copy(dayOfWeek = 1))).isEmpty())
        assertTrue(windows("lesson", listOf(morning), week = 19).isEmpty())
        assertTrue(windows("lesson", listOf(morning), start = "12:30").isEmpty())
        assertTrue(windows("lesson", listOf(morning.copy(skippedWeeks = setOf(14)))).isEmpty())
        val other = morning.copy(id = "other", name = "测量学", startTime = "08:29", endTime = "08:34")
        assertTrue(windows("lesson", listOf(morning, other)).isEmpty())
    }

    @Test fun timetableMergeCanJoinTwoScheduledEntriesButNotDifferentSessions() {
        val first = morning.copy(endTime = "08:25", step = 1)
        val later = first.copy(id = "next", startTime = "08:35", endTime = "09:20", slotId = "2", startNode = 2)
        fun windows(next: CourseItem, merge: Boolean) =
            ScheduledBreakContext.fromSchedule(first.id, listOf(first, next), periods,
                14, merge, wall("07:39"), zone)
        assertEquals(1, windows(later, true).size)
        assertTrue(windows(later, false).isEmpty())
        assertTrue(windows(later.copy(room = "B201"), true).isEmpty())
    }

    @Test fun pausedAudioIsNotTreatedAsAnEntireBreakAfterResuming() {
        val window = ScheduledBreakContext.fromSchedule(morning.id, listOf(morning), periods,
            14, false, wall("07:40"), zone)
        val pauseCoversBreak = listOf(
            RecordedSpan(wall("07:40"), wall("08:25"), 0, 2700),
            RecordedSpan(wall("08:35"), wall("09:20"), 2700, 5400)
        )
        assertTrue(ScheduledBreakContext.audioRanges(window, pauseCoversBreak).isEmpty())
        val continued = listOf(RecordedSpan(wall("07:40"), wall("09:20"), 0, 6000))
        assertEquals(listOf(BreakAudioRange(2700, 3300)), ScheduledBreakContext.audioRanges(window, continued))
    }

    @Test fun lateStartShiftsAudioTimeButDoesNotShiftTheAbsoluteBreak() {
        val windows = ScheduledBreakContext.fromSchedule(morning.id, listOf(morning), periods,
            14, false, wall("07:52"), zone)
        val window = windows.single()
        assertEquals("08:25–08:35", ScheduledBreakContext.clockLabel(window, zone))
        val audio = listOf(RecordedSpan(wall("07:52"), wall("09:20"), 0, 5280))
        assertEquals(listOf(BreakAudioRange(1980, 2580)), ScheduledBreakContext.audioRanges(windows, audio))
        assertTrue(ScheduledBreakContext.audioRanges(windows, emptyList()).isEmpty())
    }

    @Test fun pendingJobKeepsTheOriginalAbsoluteWindowAndLegacyJobDoesNotInventOne() {
        val windows = ScheduledBreakContext.fromSchedule(morning.id, listOf(morning), periods,
            14, false, wall("07:40"), zone)
        val job = PendingTranscriptionJob("n", "s", "本学期", morning.id, morning.name,
            "A301", "/synthetic-test.m4a", 6000, 14, scheduledBreaks = windows)
        val encoded = AppRepository.pendingJobsToJson(listOf(job))
        val restored = AppRepository.jsonToPendingJobs(org.json.JSONArray(encoded.toString())).single()
        assertEquals(job, restored)
        val legacy = org.json.JSONArray(encoded.toString())
        legacy.getJSONObject(0).remove("scheduledBreaks")
        assertTrue(AppRepository.jsonToPendingJobs(legacy).single().scheduledBreaks.isEmpty())
        val corrupted = org.json.JSONArray(encoded.toString())
        corrupted.getJSONObject(0).getJSONArray("scheduledBreaks").getJSONObject(0).put("endWallMs", 0)
        assertTrue(AppRepository.jsonToPendingJobs(corrupted).single().scheduledBreaks.isEmpty())
    }

    @Test fun annotatedContextKeepsClassroomSpeechChatterAndRelevantQuestionsUnchangedInSource() {
        val teaching = "讲生态斑块的连通性。"
        val chatter = "中午我们吃什么？"
        val usefulDuringBreak = "提问：电路模型的有效电阻怎么解释？"
        val afterBreak = "接下来计算连接度。"
        val original = listOf(
            TranscriptSegment(20, teaching), TranscriptSegment(24, chatter),
            TranscriptSegment(28, usefulDuringBreak), TranscriptSegment(35, afterBreak)
        )
        val before = original.map { it.copy() }
        val ranges = listOf(BreakAudioRange(22, 34))
        val formatted = ClassroomAskClient.formatTranscriptCompactForLlm(original, breakRanges = ranges)
        val plain = ClassroomAskClient.formatTranscriptCompactForLlm(original)
        assertEquals(before, original)
        assertTrue(formatted.lines()[0].contains(teaching))
        assertFalse(formatted.lines()[0].contains(SCHEDULED_BREAK_CUE))
        assertTrue(formatted.lines()[1].contains(SCHEDULED_BREAK_CUE))
        assertTrue(formatted.lines()[1].contains(chatter))
        assertTrue(formatted.lines()[1].contains(usefulDuringBreak))
        assertTrue(formatted.lines()[2].contains(afterBreak))
        assertFalse(formatted.lines()[2].contains(SCHEDULED_BREAK_CUE))
        assertFalse(plain.contains(SCHEDULED_BREAK_CUE))
        assertEquals(ClassroomAskClient.countEffectiveTranscriptChars(plain),
            ClassroomAskClient.countEffectiveTranscriptChars(formatted))

        val prompts = AiPromptCatalog.buildSharedDualLecturePrompts("生态学", "", "", formatted, AppSettings())
        assertTrue(prompts.sharedSystemPrompt.contains("忽略明显无关的闲聊"))
        assertTrue(prompts.sharedSystemPrompt.contains("保留确有依据的继续授课、课程答疑、作业和调课通知"))
        assertTrue(prompts.sharedSystemPrompt.contains("不要把课表的推测写成课堂事实"))
        assertTrue(prompts.sharedSystemPrompt.contains(usefulDuringBreak))
    }

    @Test fun liveQuestionPreservesUncertainOrExplicitlyRequestedSpeechAndDoesNotForceContext() {
        val feed = listOf(
            LiveFeedItem(id = "q", timeSec = 34, text = "有效电阻怎么解释？", type = LiveFeedType.SPEECH),
            LiveFeedItem(id = "t", timeSec = 10, text = "连通性的例题", type = LiveFeedType.SPEECH)
        )
        val withContext = RecordingSessionManager.buildIncrementalLiveUserTurn(
            feed, emptySet(), "刚才问了有效电阻", "刚才讲了什么？", false, true,
            breakRanges = listOf(BreakAudioRange(20, 40)), partialInScheduledBreak = true
        )
        assertTrue(withContext.wireUserPrompt.contains(SCHEDULED_BREAK_CUE))
        assertTrue(withContext.wireUserPrompt.contains("有效电阻怎么解释？"))
        assertTrue(withContext.wireUserPrompt.contains("最近明确的教学内容"))
        assertEquals(setOf("q", "t"), withContext.newlyIncludedSpeechIds)
        val withoutContext = RecordingSessionManager.buildIncrementalLiveUserTurn(
            feed, emptySet(), "", "解释有效电阻", false, false,
            breakRanges = listOf(BreakAudioRange(20, 40))
        )
        assertEquals("解释有效电阻", withoutContext.wireUserPrompt)
        assertFalse(withoutContext.hasSpeechContext)
        assertEquals(2, feed.size)
    }
}
