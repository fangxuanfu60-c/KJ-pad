package com.kejipad.app

import com.kejipad.app.model.*
import com.kejipad.app.ui.principleExample
import com.kejipad.app.ui.StudyAiQuestionGenerator
import org.junit.Assert.*
import org.junit.Test

class AfternoonWorkflowTest {
    private val note = ClassNote("1","规划","第一讲","","")
    @Test fun separateTasksAndKeepBody() {
        val item = note.copy(lectureRecordMarkdown = "## 原理\n主要结论\n<!-- CLASS_AFFAIRS_START -->\n## 作业与截止\n周五前交图\n<!-- CLASS_AFFAIRS_END -->\n## 案例\n甲乙",
            summaryMarkdown = "## 原理\n原理正文\n## 课程考核与重要通知\n提交三份\n## 案例\n例一").organized()
        assertTrue(item.classAffairsMarkdown.contains("周五前交图") && item.classAffairsMarkdown.contains("提交三份"))
        assertFalse(item.lectureRecordMarkdown.contains("交图") || item.summaryMarkdown.contains("提交"))
        assertTrue(item.summaryMarkdown.contains("例一") && item.lectureRecordMarkdown.contains("甲乙"))
        assertEquals(item, item.organized())
    }
    @Test fun preserveKnowledgeAndLegacy() {
        val doc = "## 作业成本法\n成本对象\n## 第一部分：课程考核与重要通知\n周二交\n## 第二部分：本讲知识架构\n计算方法"
        val (body, tasks) = splitAffairs(doc)
        assertTrue("作业成本法" in body && "计算方法" in body && "周二交" in tasks)
        assertEquals("正文", splitAffairs("正文").first)
    }
    @Test fun outlineDetectionDoesNotRequireRegexBraces() {
        fun rejects(text: String) = StudyAiQuestionGenerator.hasOutlineLabels(StudyBankQuestion.parseClozeSegments(text))
        assertTrue(rejects("{{1|独立性|}}：避免重复计量"))
        assertTrue(rejects("要求 {{1|独立性|}}  : 避免重复计量"))
        assertFalse(rejects("评价指标缺少数据来源时，首先受到影响的是{{1|可操作性|}}。"))
        assertFalse(rejects("案例：重复计量违背{{1|独立性|}}原则。"))
    }

    @Test fun mergeIndependentFillAndRetainLegacy() {
        val sample = principleExample()
        val questions = StudyAiQuestionGenerator.mergeConceptGroups(sample)
        assertEquals(3, questions.size)
        val fill = questions.single { it.questionType == StudyQuestionType.CLOZE }
        assertEquals(2,fill.distractorWords.size)
        assertTrue(fill.rubricPoints.isEmpty())
        val old = fill.copy(rubricPoints = listOf("独立性：避免重复计量"), clozeTemplate="{{1|独立性|}}：避免重复计量")
        assertEquals(old, StudyAiQuestionGenerator.mergeConceptGroups(listOf(old)).single())
    }
}
