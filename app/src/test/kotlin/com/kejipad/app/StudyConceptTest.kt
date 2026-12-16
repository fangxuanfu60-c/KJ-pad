package com.kejipad.app

import com.kejipad.app.model.*
import com.kejipad.app.ui.StudyAiQuestionGenerator as Engine
import com.kejipad.app.ui.principleExample
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StudyConceptTest {
    private val note = ClassNote("note", "城市规划", "示例", "", "")

    @Test fun oneConceptThreeViewsKeepAllSixPoints() {
        val variants = principleExample()
        assertEquals(3, variants.map { it.id }.distinct().size)
        assertEquals(1, variants.distinctBy { it.conceptName }.size)
        val cloze = variants.single { it.questionType == StudyQuestionType.CLOZE }
        assertEquals(1, StudyBankQuestion.parseClozeSegments(cloze.clozeTemplate).filterIsInstance<ClozeSegment.Blank>().size)
        val answer = variants.single { it.questionType == StudyQuestionType.SHORT_ANSWER }
        assertTrue(cloze.rubricPoints.isEmpty())
        assertEquals(6, answer.rubricPoints.size)
        assertEquals(2, cloze.distractorWords.size)
        assertFalse(cloze.clozeTemplate.contains("}}："))
        assertTrue(answer.rubricPoints.last().startsWith("动态性"))
        assertTrue(Engine.exportReviewSheetMarkdown("期末", variants).contains("动态性"))
    }

    @Test fun newDoesNotMeanDue() {
        val today = LocalDate.of(2026,12,13)
        val q = principleExample().first()
        assertFalse(q.isDue(today))
        assertTrue(q.copy(nextDueDay = today.toEpochDay()).isDue(today))
        assertFalse(q.copy(nextDueDay = today.plusDays(1).toEpochDay()).isDue(today))
    }

    @Test fun longLectureTailAndMiddleAreNotLost() {
        val segments = (0..599).map { TranscriptSegment(it * 15, "编号[$it] " + "概念与定义".repeat(16) + "。") }
        val long = note.copy(transcript = segments, lectureRecordMarkdown = "补充说明".repeat(5000) + "末尾补充", summaryMarkdown = "课堂提纲")
        val parts = Engine.lectureParts(long)
        assertTrue(parts.size > 1)
        assertTrue(segments.all { s -> parts.any { s.text in it } })
        assertTrue(parts.last().contains("末尾补充"))
        val edit = long.copy(transcript = segments.mapIndexed { i,v -> if(i == 321) v.copy(text = "改过") else v })
        assertNotEquals(Engine.computeNoteSourceHash(long), Engine.computeNoteSourceHash(edit))
    }

    @Test fun onlyAcceptAnchoredCompleteQuestions() {
        val source = "评价指标必须覆盖主要维度且避免重复计量。"
        val valid = """[{"conceptName":"构建评价指标的原则","stem":"构建评价指标时应遵循哪两项原则？请简要说明。","sourceQuote":"评价指标必须覆盖主要维度",
            "explanation":"完备性要求评价覆盖所有关键维度，独立性要求同一特征不重复计量。前者解决遗漏，后者解决重复造成的权重偏差。",
            "points":[{"term":"完备性","meaning":"覆盖评价对象的主要维度。"},{"term":"独立性","meaning":"避免同一特征重复计量。"}]}]"""
        fun parse(text: String) = Engine.parseConcepts(text,"s",note,source)
        assertEquals(listOf(StudyQuestionType.SHORT_ANSWER), parse(valid).map { it.questionType })
        assertTrue(parse(valid.replace("两项","六项")).isEmpty())
        assertTrue(parse(valid.replace("评价指标必须覆盖主要维度","原文不存在的引文")).isEmpty())
        assertTrue(parse(valid.replace("构建评价指标时应遵循哪两项原则？请简要说明。","请简述「方法阐释」的主要步骤或方法。")).isEmpty())
    }

    @Test fun quoteAnchoringAllowsLightAsrCleanupAndRejectsScatteredWords() {
        val asrSource = "分别是啊，对吧？然后评价指标体系呢，必须覆盖主要维度，并且避免重复计量。" +
            "无关过渡内容".repeat(200) + "最后总结城市空间结构演变。"
        val cleaned = """[{"conceptName":"构建评价指标的原则","stem":"构建评价指标时应遵循哪两项原则？请简要说明。","sourceQuote":"评价指标体系必须覆盖主要维度，避免重复计量",
            "explanation":"完备性要求评价覆盖所有关键维度，独立性要求同一特征不重复计量。前者解决遗漏，后者解决重复造成的权重偏差。",
            "points":[{"term":"完备性","meaning":"覆盖评价对象的主要维度。"},{"term":"独立性","meaning":"避免同一特征重复计量。"}]}]"""
        val parsed = Engine.parseConcepts(cleaned, "s", note, asrSource)
        assertEquals(listOf(StudyQuestionType.SHORT_ANSWER), parsed.map { it.questionType })

        val scattered = """[{"conceptName":"构建评价指标的原则","stem":"构建评价指标时应遵循哪两项原则？请简要说明。","sourceQuote":"评价指标与城市空间结构演变的虚假拼凑",
            "explanation":"完备性要求评价覆盖所有关键维度，独立性要求同一特征不重复计量。前者解决遗漏，后者解决重复造成的权重偏差。",
            "points":[{"term":"完备性","meaning":"覆盖评价对象的主要维度。"},{"term":"独立性","meaning":"避免同一特征重复计量。"}]}]"""
        assertTrue(Engine.parseConcepts(scattered, "s", note, asrSource).isEmpty())
    }

    @Test fun choiceOptionsAreShuffledWithAlignedReasonsAndLegacyDisplayOrder() {
        val source = "城市开发边界划定需综合资源环境承载能力、人口分布和经济布局等因素。"
        val correctIndices = mutableSetOf<Int>()
        for (k in 1..20) {
            val raw = """[{
                "conceptName":"开发边界划定依据$k",
                "stem":"划定城市开发边界时应综合考虑哪些因素（案例$k）？",
                "sourceQuote":"综合资源环境承载能力、人口分布和经济布局",
                "points":[
                    {"term":"承载能力","meaning":"评估水土生态上限与约束条件。"},
                    {"term":"经济布局","meaning":"匹配城镇人口集聚与产业方向。"}
                ],
                "choice":{
                    "explanation":"人口规模决定需求，资源环境承载能力限制开发规模，产业分布影响空间布局。单靠人口预测只能估计需求，无法判断开发上限。",
                    "stem":"关于城市开发边界划定依据（情境$k），哪项最准确？",
                    "options":["综合承载能力、人口分布和经济布局","仅依据现有建设用地现状","仅按未来人口预测划定","以经济指标作为唯一标准"],
                    "correctIndex":0,"correctAnswer":"综合承载能力、人口分布和经济布局",
                    "optionReasons":["体现多因素综合统筹","忽略资源环境约束","片面放大单一因素","将经济目标绝对化"]
                }
            }]"""
            val items = Engine.parseConcepts(raw, "s", note, source)
            val choice = items.single { it.questionType == StudyQuestionType.CHOICE }
            correctIndices += choice.correctIndex
            assertEquals("综合承载能力、人口分布和经济布局", choice.options[choice.correctIndex])
            assertEquals("体现多因素综合统筹", choice.optionReasons[choice.correctIndex])
        }
        assertTrue("Expected shuffled answers across >=3 positions, got $correctIndices", correctIndices.size >= 3)

        val legacyDisplayPositions = (1..20).map { k ->
            Engine.deterministicOptionOrder("choice-view|legacy_q_$k", 4).indexOf(0)
        }.toSet()
        assertTrue("Expected legacy render shuffle across >=3 positions, got $legacyDisplayPositions", legacyDisplayPositions.size >= 3)
    }

    @Test fun longLectureSeparatesStreamsAndTimeAlignsSlides() {
        val segments = (0..599).map { TranscriptSegment(it * 15, "片段[$it] " + "国土规划原则".repeat(14) + "。") }
        val slides = listOf(
            SlideAttachment(id = "a1", timeSec = 60, imagePath = "s1.jpg", caption = "开头板书", visionAnalysis = "早期板书内容ALPHA"),
            SlideAttachment(id = "a2", timeSec = 8900, imagePath = "s2.jpg", caption = "结尾板书", visionAnalysis = "结尾板书内容OMEGA")
        )
        val long = note.copy(
            transcript = segments,
            attachments = slides,
            lectureRecordMarkdown = "结构化课堂记录".repeat(3000) + "记录尾声",
            summaryMarkdown = "# 提纲\n- 一、导论"
        )
        val parts = Engine.lectureParts(long)
        assertTrue(parts.size >= 3)
        // 分块后不再把课堂实录与课堂记录按字符比例硬拼到同一片段
        assertTrue(parts.none { it.contains("【课堂实录】") && it.contains("【课堂记录】") })
        val transcriptParts = parts.filter { it.contains("【课堂实录】") }
        assertTrue(transcriptParts.first().contains("早期板书内容ALPHA"))
        assertFalse(transcriptParts.first().contains("结尾板书内容OMEGA"))
        assertTrue(transcriptParts.last().contains("结尾板书内容OMEGA"))
        assertTrue(parts.last().contains("记录尾声"))
    }

    @Test fun mergeConceptGroupsHandlesGroupWithoutShortAnswer() {
        val choiceOnly = StudyBankQuestion(
            id = "q_choice_only",
            semesterId = "s",
            courseName = "城市规划",
            noteId = "note",
            chapterTitle = "第一章",
            conceptName = "单一选择题考点",
            questionType = StudyQuestionType.CHOICE,
            stem = "这是一道不含简答母题的选择题？",
            options = listOf("一", "二", "三", "四"),
            correctIndex = 1,
            optionReasons = listOf("r1", "r2", "r3", "r4")
        )
        val merged = Engine.mergeConceptGroups(listOf(choiceOnly))
        assertEquals(1, merged.size)
        assertEquals("q_choice_only", merged.single().id)
    }

    @Test fun anchorsPromoteManualPriorityAndFilterNoiseQuestions() {
        val anchoredNote = note.copy(
            transcript = listOf(
                TranscriptSegment(180, "首先讲解土地登记效力的核心法律特征，登记生效与对抗原则区别明显。"),
                TranscriptSegment(500, "这里举个日常例子说明。")
            ),
            anchors = listOf(
                BookmarkAnchor(185, "★ 手动标记重点"),
                BookmarkAnchor(190, "★ 手动标记重点"),
                BookmarkAnchor(300, "❓ 老师提问：你们家房本什么颜色？"),
                BookmarkAnchor(500, "★ 自动重点：日常示例")
            )
        )
        val priorityAnchors = Engine.extractPriorityAnchors(anchoredNote)
        // 15秒桶去重 + 屏蔽普通提问噪音
        assertEquals(1, priorityAnchors.size)
        assertEquals(185, priorityAnchors[0].timeSec)
        assertFalse(priorityAnchors.any { it.label.contains("自动") })

        val src = "土地登记效力的核心法律特征是登记生效与对抗原则区别明显。"
        val raw = """[{
            "conceptName":"土地登记效力的法律特征",
            "priority":2,
            "explanation":"判断时应先区分物权变动是否发生和能否对抗第三人。前者涉及变动本身的效力，后者讨论对外的效力，两者不能混同。",
            "stem":"不动产与土地登记中的登记生效与登记对抗效力有什么区别？",
            "sourceQuote":"土地登记效力的核心法律特征是登记生效与对抗原则区别明显",
            "points":[
                {"term":"登记生效","meaning":"未经登记不发生物权变动效力。"},
                {"term":"登记对抗","meaning":"未登记不得对抗善意第三人。"}
            ]
        }]"""
        val parsed = Engine.parseConcepts(raw, "s", anchoredNote, src)
        assertEquals(listOf(StudyQuestionType.SHORT_ANSWER), parsed.map { it.questionType })
        assertTrue(parsed.all { it.priority == 1 })
        val matched = Engine.findMatchedAnchor(parsed.first(), anchoredNote)
        assertNotNull(matched)
        assertEquals(185, matched?.timeSec)
    }

    @Test fun slideMatcherSelectsRelevantSlideAndRejectsAccidentalShots() {
        val slidesNote = note.copy(
            attachments = listOf(
                SlideAttachment(
                    id = "s_noise",
                    timeSec = 895,
                    imagePath = "/tmp/noise.jpg",
                    caption = "误拍：教室座椅",
                    visionAnalysis = "画面中未包含课程相关板书或PPT内容"
                ),
                SlideAttachment(
                    id = "s_good",
                    timeSec = 890,
                    imagePath = "/tmp/slide.jpg",
                    caption = "土地登记概念对比",
                    visionAnalysis = "对比土地登记效力中的登记生效主义与登记对抗主义核心要件"
                )
            )
        )
        val question = StudyBankQuestion(
            id = "q_slide",
            semesterId = "s",
            courseName = "自然资源权籍管理",
            noteId = "note",
            chapterTitle = "第一章",
            conceptName = "土地登记效力对比",
            questionType = StudyQuestionType.SHORT_ANSWER,
            matchedSec = 900,
            sourceQuote = "土地登记效力与登记对抗主义比较"
        )
        val matched = Engine.findRelevantSlide(question, slidesNote)
        assertNotNull(matched)
        assertEquals("s_good", matched?.id)

        val onlyNoiseNote = slidesNote.copy(attachments = listOf(slidesNote.attachments.first()))
        assertNull(Engine.findRelevantSlide(question, onlyNoiseNote))
    }
}
