package com.kejipad.app

import com.kejipad.app.ui.AiGeneratedQuestion
import com.kejipad.app.ui.ChoicePractice
import com.kejipad.app.ui.StudyAiQuestionGenerator
import com.kejipad.app.ui.StudyPoint
import com.kejipad.app.ui.StudyQuestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyQuestionEngineTest {

    private fun samplePoint(
        key: String = "k1",
        section: String = "深度学习基础",
        topic: String,
        text: String
    ) = StudyPoint(
        key = key,
        noteId = "n1",
        course = "机器学习",
        lecture = "第3讲",
        section = section,
        topic = topic,
        text = text,
        example = false
    )

    @Test
    fun recitePromptAdaptsToSemanticCategoryWithoutMechanicalTemplate() {
        val questionTopic = samplePoint(topic = "为什么需要梯度裁剪", text = "防止反向传播时梯度爆炸导致参数更新失控")
        assertEquals("为什么需要梯度裁剪？", StudyQuestionEngine.recitePrompt(questionTopic))

        val compareTopic = samplePoint(topic = "TCP 与 UDP 的区别", text = "TCP 面向连接可靠传输，UDP 无连接低延迟")
        assertTrue(StudyQuestionEngine.recitePrompt(compareTopic).contains("比较"))

        val processTopic = samplePoint(topic = "反向传播算法步骤", text = "前向计算损失，链式法则逐层回传梯度并更新权重")
        assertTrue(StudyQuestionEngine.recitePrompt(processTopic).contains("步骤"))

        val defTopic = samplePoint(topic = "过拟合", text = "是指模型在训练集表现很好但泛化能力差")
        assertTrue(StudyQuestionEngine.recitePrompt(defTopic).startsWith("什么是「过拟合」"))

        val fallbackTopic = samplePoint(section = "正则化方法", topic = "正则化方法", text = "Dropout 在训练时随机屏蔽部分神经元以降低共适应")
        val fallbackPrompt = StudyQuestionEngine.recitePrompt(fallbackTopic)
        assertFalse(fallbackPrompt.contains("的要点"))
        assertTrue(fallbackPrompt.contains("正则化方法"))
    }

    @Test
    fun choicePracticeGeneratesForwardAndAiCachedQuestions() {
        val p1 = samplePoint("k1", "优化算法", "动量法", "通过累积历史梯度的指数加权平均来加速收敛并抑制震荡")
        val p2 = samplePoint("k2", "优化算法", "Adam", "结合一阶动量与二阶自适应学习率估计")
        val p3 = samplePoint("k3", "优化算法", "SGD", "每次仅使用单个或小批量样本估计梯度方向")
        val p4 = samplePoint("k4", "优化算法", "学习率衰减", "随训练轮次逐步减小步长以稳定后期收敛")
        val pool = listOf(p1, p2, p3, p4)

        val localChoice = ChoicePractice.question(p1, pool, seed = 2)
        assertEquals(4, localChoice.options.size)
        assertFalse(localChoice.prompt.contains("这段提纲对应哪个要点"))
        assertEquals(p1.text, localChoice.options[localChoice.correct])

        val cached = AiGeneratedQuestion(
            choicePrompt = "在深层网络训练中，哪种优化方法通过累积历史梯度的指数加权平均来抑制震荡？",
            options = listOf("SGD", "动量法", "L2 正则", "批归一化"),
            correctIndex = 1,
            explanation = "动量法引入速度变量累积历史梯度。",
            recitePrompt = "动量法是如何缓解梯度震荡的？"
        )
        val aiChoice = ChoicePractice.question(p1, pool, seed = 1, aiCached = cached)
        assertTrue(aiChoice.isAiGenerated)
        assertEquals(1, aiChoice.correct)
        assertEquals("动量法是如何缓解梯度震荡的？", StudyQuestionEngine.recitePrompt(p1, cached))
    }

    @Test
    fun aiQuestionJsonParserHandlesFencesAndFiltersInvalidEntries() {
        val raw = """
            ```json
            [
              {
                "key": "k1",
                "choicePrompt": "关于梯度裁剪的说法正确的是？",
                "options": ["用于防止梯度爆炸", "用于增加模型层数", "用于替代激活函数", "用于扩大数据集"],
                "correctIndex": 0,
                "explanation": "梯度裁剪限制梯度范数上限。",
                "recitePrompt": "梯度裁剪主要解决什么问题？"
              },
              {
                "key": "invalid_key",
                "choicePrompt": "会被过滤",
                "options": ["a", "b", "c", "d"],
                "correctIndex": 0
              },
              {
                "key": "k2",
                "choicePrompt": "选项不足会被过滤",
                "options": ["a", "b"],
                "correctIndex": 0
              }
            ]
            ```
        """.trimIndent()

        val parsed = StudyAiQuestionGenerator.parseAiQuestionsJson(raw, setOf("k1", "k2"))
        assertEquals(1, parsed.size)
        assertTrue("k1" in parsed)
        assertEquals(0, parsed["k1"]?.correctIndex)
        assertEquals("梯度裁剪主要解决什么问题？", parsed["k1"]?.recitePrompt)
    }
}
