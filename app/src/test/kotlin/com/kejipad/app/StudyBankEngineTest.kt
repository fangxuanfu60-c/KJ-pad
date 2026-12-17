package com.kejipad.app

import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.ClozeSegment
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudyRating
import com.kejipad.app.model.StudySpacing
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.StudyAiQuestionGenerator
import com.kejipad.app.ui.StudyPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyBankEngineTest {

    private fun sampleNote(): ClassNote = ClassNote(
        id = "note_urban_06",
        courseName = "国土空间规划",
        title = "第六讲 · 国土空间用途管制",
        createdAtText = "2026-12-12 10:00",
        audioPath = "",
        room = "教二301",
        durationSec = 2400,
        sizeMb = "12MB",
        status = "双文档已总结",
        metricsText = "",
        summaryMarkdown = "## 国土空间用途管制\n- 城市开发边界：指在一定时期内，因城市发展需要，可以集中进行城市开发建设、以城市功能为主的区域边界。",
        lectureRecordMarkdown = "城市开发边界划定时需要综合考虑资源环境承载能力、人口分布、经济布局等因素。",
        transcript = listOf(
            TranscriptSegment(120, "今天我们先讲国土空间用途管制的基本体系"),
            TranscriptSegment(1936, "城市开发边界是指在一定时期内可以集中进行城市开发建设的区域边界，划定时要综合考虑资源环境承载能力、人口分布和经济布局")
        )
    )

    @Test
    fun clozeParserAndPayloadRoundTripPreserveExactBlanksAndMetadata() {
        val tpl = "城市开发边界是指在{{1|一定时期内|时间限定}}，可以{{2|集中进行城市开发建设|建设活动}}的区域边界。"
        val segs = StudyBankQuestion.parseClozeSegments(tpl)
        val blanks = segs.filterIsInstance<ClozeSegment.Blank>()
        assertEquals(2, blanks.size)
        assertEquals("一定时期内", blanks[0].answer)
        assertEquals("时间限定", blanks[0].hint)
        assertEquals("城市开发边界是指在一定时期内，可以集中进行城市开发建设的区域边界。", StudyBankQuestion.stripClozeToPlainText(tpl))

        val original = StudyBankQuestion(
            id = "sbq_1",
            semesterId = "sem_1",
            courseName = "国土空间规划",
            noteId = "note_urban_06",
            chapterTitle = "国土空间用途管制",
            conceptName = "城市开发边界",
            questionType = StudyQuestionType.CLOZE,
            priority = 1,
            sourceHash = "abc123",
            sourceSection = "用途管制",
            sourceQuote = "一定时期内可以集中进行城市开发建设",
            matchedSec = 1936,
            memoryTip = "一定时期、集中建设、城市功能",
            commonOmissions = "易漏时间限定",
            clozeTemplate = tpl,
            distractorWords = listOf("永久基本农田", "生态保护红线")
        )
        val restored = StudyBankQuestion.fromPayloadJson(
            id = original.id,
            semesterId = original.semesterId,
            courseName = original.courseName,
            noteId = original.noteId,
            chapterTitle = original.chapterTitle,
            conceptName = original.conceptName,
            questionTypeWire = original.questionType.wire,
            priority = original.priority,
            payloadJson = original.payloadToJson(),
            sourceHash = original.sourceHash,
            reviewLevel = 1,
            nextDueDay = 20000L,
            starred = true,
            archived = false,
            updatedAt = 123456L
        )
        assertEquals(original.clozeTemplate, restored.clozeTemplate)
        assertEquals(original.distractorWords, restored.distractorWords)
        assertEquals(1936, restored.matchedSec)
        assertEquals(original.memoryTip, restored.memoryTip)
        assertTrue(restored.starred)
    }

    @Test
    fun validatorAcceptsHighQualityCardsAndRejectsNoiseOverBlankAndLeaks() {
        val note = sampleNote()
        val raw = """
            ```json
            [
              {
                "questionType": "CLOZE",
                "chapterTitle": "国土空间用途管制",
                "conceptName": "城市开发边界",
                "priority": 1,
                "clozeTemplate": "城市开发边界是指在{{1|一定时期内|时间限定}}，因城市发展需要，可以集中进行城市开发建设、以{{2|城市功能为主|功能属性}}的区域边界。",
                "distractorWords": ["永久不变", "生态功能为主"],
                "memoryTip": "一定时期、集中建设、城市功能",
                "commonOmissions": "容易忽略时间限定",
                "sourceSection": "用途管制",
                "sourceQuote": "城市开发边界是指在一定时期内可以集中进行城市开发建设"
              },
              {
                "questionType": "CLOZE",
                "chapterTitle": "国土空间用途管制",
                "conceptName": "挖空过长会被过滤",
                "priority": 2,
                "clozeTemplate": "{{1|这里把几乎整句话全都挖掉了|太长}}，只剩五个字。",
                "sourceSection": "用途管制",
                "sourceQuote": "测试"
              },
              {
                "questionType": "CLOZE",
                "chapterTitle": "作业通知",
                "conceptName": "下周交作业截止日期",
                "priority": 2,
                "clozeTemplate": "大家记得在{{1|本周五前|时间}}提交实验报告以免影响平时分。",
                "sourceSection": "通知",
                "sourceQuote": "交作业"
              },
              {
                "questionType": "CHOICE",
                "chapterTitle": "国土空间用途管制",
                "conceptName": "城市开发边界划定依据",
                "priority": 1,
                "stem": "关于城市开发边界划定依据的理解，下列哪一项最准确？",
                "options": [
                  "主要依据现有建设用地的实际分布确定",
                  "综合资源环境承载能力、人口分布和经济布局等因素确定",
                  "主要依据未来人口增长预测确定",
                  "以地区经济发展目标作为唯一划定依据"
                ],
                "correctIndex": 1,
                "optionReasons": [
                  "只考虑现状分布，忽略约束条件",
                  "体现多因素综合统筹原则",
                  "片面放大单一人口因素",
                  "将经济目标绝对化"
                ],
                "sourceSection": "用途管制",
                "sourceQuote": "综合考虑资源环境承载能力、人口分布和经济布局"
              },
              {
                "questionType": "SHORT_ANSWER",
                "chapterTitle": "国土空间用途管制",
                "conceptName": "城市开发边界定义",
                "priority": 1,
                "stem": "什么是城市开发边界？其定义包含哪三个关键限定？",
                "referenceAnswer": "是指在一定时期内，因城市发展需要，可以集中进行城市开发建设、以城市功能为主的区域边界。",
                "rubricPoints": [
                  "时间限定：一定时期内",
                  "建设活动：集中进行城市开发建设",
                  "功能属性：以城市功能为主"
                ],
                "commonOmissions": "易漏时间限定",
                "memoryTip": "一定时期、集中建设、城市功能",
                "sourceSection": "用途管制",
                "sourceQuote": "城市开发边界是指在一定时期内可以集中进行城市开发建设"
              }
            ]
            ```
        """.trimIndent()

        val valid = StudyAiQuestionGenerator.validateAndParseLectureQuestions(raw, "sem_1", note)
        assertEquals(3, valid.size)
        assertEquals(StudyQuestionType.CLOZE, valid[0].questionType)
        assertEquals(1936, valid[0].matchedSec)
        assertEquals(StudyQuestionType.CHOICE, valid[1].questionType)
        assertEquals(4, valid[1].optionReasons.size)
        assertEquals(StudyQuestionType.SHORT_ANSWER, valid[2].questionType)
        assertEquals(3, valid[2].rubricPoints.size)
    }

    @Test
    fun localClozeFallbackAndThreeTierSpacingWorkDeterministically() {
        val note = sampleNote()
        val pt = StudyPoint(
            key = "p1",
            noteId = note.id,
            course = note.courseName,
            lecture = note.title,
            section = "国土空间用途管制",
            topic = "城市开发边界",
            text = "城市开发边界是指在一定时期内，因城市发展需要，可以集中进行城市开发建设、以城市功能为主的区域边界。",
            example = false
        )
        val fallback = StudyAiQuestionGenerator.buildLocalClozeFallback("sem_1", note, listOf(pt), listOf(pt))
        assertEquals(1, fallback.size)
        assertEquals(StudyQuestionType.CLOZE, fallback[0].questionType)
        assertTrue(fallback[0].isLocalFallback)
        assertNull(fallback[0].matchedSec) // The whole quote does not occur in one transcript segment.

        val today = LocalDate.of(2026, 12, 13)
        val (lvlForgot, dueForgot) = StudySpacing.nextReview(2, StudyRating.FORGOT, today)
        assertEquals(0, lvlForgot)
        assertEquals(today.plusDays(1).toEpochDay(), dueForgot)

        val (lvlPartial, duePartial) = StudySpacing.nextReview(2, StudyRating.PARTIAL, today)
        assertEquals(1, lvlPartial)
        assertEquals(today.plusDays(2).toEpochDay(), duePartial)

        val (lvlMastered, dueMastered) = StudySpacing.nextReview(1, StudyRating.MASTERED, today)
        assertEquals(2, lvlMastered)
        assertEquals(today.plusDays(7).toEpochDay(), dueMastered)

        // Transcript mismatch returns null rather than fabricating a timestamp
        val noHit = StudyAiQuestionGenerator.matchTranscriptTimestampSec(note, "完全无关的量子力学公式", "薛定谔方程")
        assertNull(noHit)
    }

    @Test
    fun outlineBoldTermsDriveLocalClozeAndReviewSheetExportsBothParts() {
        val md = "## 用途管制\n- **执法防线核心**：及时识别违规抢建（降低 **既定事实执法成本**）与虚增系数。"
        val parsed = com.kejipad.app.ui.OutlinePractice.parse("n_bold", "国土空间规划", "第6讲", md)
        assertEquals(1, parsed.size)
        assertTrue("既定事实执法成本" in parsed[0].boldTerms)

        val note = sampleNote().copy(id = "n_bold", summaryMarkdown = md)
        val clozes = StudyAiQuestionGenerator.buildLocalClozeFallback("sem_1", note, parsed, parsed)
        assertEquals(1, clozes.size)
        val blanks = StudyBankQuestion.parseClozeSegments(clozes[0].clozeTemplate)
            .filterIsInstance<ClozeSegment.Blank>()
        assertEquals("既定事实执法成本", blanks.first().answer)

        val exported = StudyAiQuestionGenerator.exportReviewSheetMarkdown("国土空间规划", clozes)
        assertTrue(exported.contains("## 一、试题部分"))
        assertTrue(exported.contains("（ ＿＿＿＿ ）"))
        assertTrue(exported.contains("## 二、参考答案与解析"))
        assertTrue(exported.contains("既定事实执法成本"))
    }
}
