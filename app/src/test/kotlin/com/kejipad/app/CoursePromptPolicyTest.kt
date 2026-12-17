package com.kejipad.app

import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.CoursePromptPolicy
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.PromptPreset
import com.kejipad.app.model.SemesterData
import org.junit.Assert.*
import org.junit.Test

class CoursePromptPolicyTest {
    private val global = AppSettings(recordPrompt = "global record", summaryPrompt = "global summary",
        asrApiKey = "fake-asr-key", asrModel = "fake-asr-model")
    private val monday = CourseItem("mon", "合成课", "老师甲", "教室甲", 0, "1", startTime = "08:00", endTime = "09:35")
    private val tuesday = monday.copy(id = "tue", dayOfWeek = 1)
    private val adjacent = monday.copy(id = "adj", startNode = 3, startTime = "09:45", endTime = "11:20")
    private val meeting = "builtin_meeting"
    private val talk = "builtin_talk"
    private val practicum = "builtin_practicum"

    @Test fun weeklyExceptionRecursOnlyAtItsOwnPositionAndCanBeCleared() {
        val series = CoursePromptPolicy.updateChoice(monday, talk)
        val exception = CoursePromptPolicy.updateChoice(series, practicum, 4)
        val courses = listOf(exception, tuesday, adjacent)
        assertTrue(CoursePromptPolicy.freeze(global, courses, "mon", 4).recordPrompt.contains("田野"))
        assertTrue(CoursePromptPolicy.freeze(global, courses, "mon", 3).recordPrompt.contains("论点"))
        assertTrue(CoursePromptPolicy.freeze(global, courses, "mon", 5).recordPrompt.contains("论点"))
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT, CoursePromptPolicy.freeze(global, courses, "tue", 4).recordPrompt)
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT, CoursePromptPolicy.freeze(global, courses, "adj", 4).recordPrompt)
        assertEquals("global record", CoursePromptPolicy.freeze(global, courses, "", 4).recordPrompt)
        assertEquals("global summary", CoursePromptPolicy.freeze(global, courses, "gone", 4).summaryPrompt)
        val reset = CoursePromptPolicy.updateChoice(exception, null, 4)
        assertTrue(reset.lecturePromptOverrides.isEmpty())
        assertTrue(CoursePromptPolicy.freeze(global, listOf(reset), "mon", 4).recordPrompt.contains("论点"))
        val explicitListening = CoursePromptPolicy.updateChoice(series, "default", 4)
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT, CoursePromptPolicy.freeze(global, listOf(explicitListening), "mon", 4).recordPrompt)
        assertTrue(reset.autoRecord)
    }

    @Test fun eachActivityIsActuallyInjectedIntoBothDocumentTasksWithoutClassroomOnlyFormat() {
        listOf(Triple(meeting, "不同观点", "负责人"), Triple(talk, "论点", "后续资源"),
            Triple(practicum, "田野观察", "创作迭代")).forEach { (id, recordCue, summaryCue) ->
            val course = CoursePromptPolicy.updateChoice(monday, id)
            val snapshot = CoursePromptPolicy.freeze(global, listOf(course), course.id, 3)
            val content = snapshot.applyTo(global)
            val dual = AiPromptCatalog.buildSharedDualLecturePrompts(course.name, "", "", "这是合成材料，现场进行了口头练习。",
                content)
            assertTrue(dual.recordUserPrompt.contains(recordCue))
            assertTrue(dual.summaryUserPrompt.contains(summaryCue))
            assertTrue(dual.summaryUserPrompt.contains("不强套考试复习"))
            assertFalse(dual.summaryUserPrompt.contains("每章 8–12"))
            assertTrue(AiPromptCatalog.buildLectureRecordPrompts(course.name, "", "", "合成记录", content).first.contains(recordCue))
            assertTrue(AiPromptCatalog.buildLectureSummaryPrompts(course.name, "", "", "合成记录", content).first.contains(summaryCue))
            assertEquals(global.asrModel, content.asrModel)
            assertEquals(global.asrApiKey, content.asrApiKey)
        }
    }

    @Test fun languagePracticumUsesCompleteWorkflowWithoutInventingSteps() {
        val course = CoursePromptPolicy.updateChoice(monday, practicum)
        val content = CoursePromptPolicy.freeze(global, listOf(course), course.id, 2).applyTo(global)
        val transcript = "语言课练习：同桌先各选一段短文。模拟访谈先请对方复述，再让对方补一个例子。老师后来提醒，答不上来先换个问法。如何选短文没有说明。"
        val dual = AiPromptCatalog.buildSharedDualLecturePrompts("语言访谈练习", "", "", transcript, content)
        assertTrue(dual.sharedSystemPrompt.contains(transcript))
        for (prompt in listOf(dual.recordUserPrompt, dual.summaryUserPrompt)) {
            assertTrue(prompt.contains("完整操作流程"))
            assertTrue(prompt.contains("编号"))
            assertTrue(prompt.contains("前置条件"))
            assertTrue(prompt.contains("检查点"))
            assertTrue(prompt.contains("反馈"))
            assertTrue(prompt.contains("原理"))
            assertTrue(prompt.contains("步骤依据") || prompt.contains("步骤的依据"))
            assertTrue(prompt.contains("评分标准"))
            assertTrue(prompt.contains("范例"))
            assertTrue(prompt.contains("对照材料"))
            assertTrue(prompt.contains("怎么判断做对"))
            assertTrue(prompt.contains("不补编") || prompt.contains("不编造"))
        }
    }

    @Test fun focusCopyFollowsCurrentOccurrenceBeforeStartAndFrozenTemplateDuringRecording() {
        val planned = monday.copy(lecturePromptPresetId = meeting, lecturePromptOverrides = mapOf(4 to practicum))
        val frozen = CoursePromptPolicy.freeze(global, listOf(planned), planned.id, 4)
        fun title(items: List<CourseItem>, id: String?, week: Int, recording: Boolean) =
            CoursePromptPolicy.focusTitle(global, items, id, week, recording, frozen)

        assertEquals("这次想弄清哪些操作或原理？", title(listOf(planned), planned.id, 4, false))
        assertEquals("这场组会想跟进什么？", title(listOf(planned), planned.id, 5, false))
        val changed = planned.copy(lecturePromptPresetId = talk, lecturePromptOverrides = emptyMap())
        assertEquals("这场讲座想重点听什么？", title(listOf(changed), changed.id, 4, false))
        assertEquals("这次想弄清哪些操作或原理？", title(listOf(changed), changed.id, 4, true))
        assertEquals(CoursePromptPolicy.CLASSROOM_FOCUS_TITLE, title(listOf(changed), null, 4, false))
        assertEquals(CoursePromptPolicy.CLASSROOM_FOCUS_TITLE,
            CoursePromptPolicy.focusTitle(global, listOf(changed), changed.id, 4, true, null))
    }

    @Test fun customAndSnapshotSurviveChoiceDeletionRebootAndRenameWithoutTouchingGlobal() {
        val custom = PromptPreset("custom-1", "自定义合成方案", "custom summary", "", "", recordPrompt = "custom record")
        val withCustom = global.copy(customPromptPresets = listOf(custom))
        val course = monday.copy(lecturePromptPresetId = custom.id, lecturePromptOverrides = mapOf(4 to meeting))
        val frozen = CoursePromptPolicy.freeze(withCustom, listOf(course), course.id, 4)
        val note = ClassNote("sample", course.name, "synthetic", "2026-09-28", "", scheduleCourseId = course.id,
            lessonDate = "2026-09-28", lecturePromptSnapshot = frozen)
        val term = SemesterData("one", "合成学期", courses = listOf(course.copy(name = "更名")), notes = listOf(note))
        val restored = AppRepository.jsonToSemester(AppRepository.semesterToJson(term))
        assertEquals(meeting, restored.courses.single().lecturePromptOverrides[4])
        assertEquals(frozen, restored.notes.single().lecturePromptSnapshot)
        assertEquals(custom.id, restored.courses.single().lecturePromptPresetId)
        assertTrue(CoursePromptPolicy.forNote(global, restored.copy(courses = emptyList()), restored.notes.single())
            .recordPrompt.contains("不同观点"))
        assertEquals("custom record", CoursePromptPolicy.freeze(withCustom, restored.courses, course.id, 5).recordPrompt)
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT,
            CoursePromptPolicy.freeze(global, restored.courses, course.id, 5).recordPrompt)
        assertEquals("global record", global.recordPrompt)
    }

    @Test fun importsNeverGuessAmongSimilarPositionsAndMergeHonorsExceptions() {
        val old = monday.copy(lecturePromptPresetId = meeting, lecturePromptOverrides = mapOf(4 to "default"))
        val fresh = monday.copy(id = "new_mon")
        assertEquals(old, CoursePromptPolicy.reconcileSameTerm(listOf(old), listOf(fresh)).single())
        assertEquals(fresh, CoursePromptPolicy.reconcileSameTerm(listOf(old, old.copy(id = "duplicate")), listOf(fresh)).single())
        val schedule = listOf(old, adjacent)
        assertTrue(ClassAlarmScheduler.isConsecutiveContinuation(adjacent, schedule, 3, true))
        assertTrue(ClassAlarmScheduler.isConsecutiveContinuation(adjacent, schedule, 4, true))
        assertFalse(ClassAlarmScheduler.isMergedContentContinuation(adjacent, schedule, 3, true))
        assertTrue(ClassAlarmScheduler.isMergedContentContinuation(adjacent, schedule, 4, true))
        assertEquals("09:35", ClassAlarmScheduler.resolveMergedEndTime(old, schedule, 3, true))
        assertEquals("11:20", ClassAlarmScheduler.resolveMergedEndTime(old, schedule, 4, true))
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT,
            CoursePromptPolicy.freeze(global, listOf(fresh), fresh.id, 4).recordPrompt)
    }
}
