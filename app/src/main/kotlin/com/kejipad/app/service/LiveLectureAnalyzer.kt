package com.kejipad.app.service

import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.TranscriptSegment

enum class QuestionConfidence {
    NONE,
    MAYBE_QUESTION,
    DIRECT_INTERACTION
}

data class ExtractedKeyAnchor(
    val timeSec: Int,
    val text: String,
    val type: LiveFeedType
)

object LiveLectureAnalyzer {

    // A 级强交互指令词：明确点名或停顿待答，即使语音转写漏标问号也即时判定为老师提问
    private val DIRECT_INTERACTION_KEYWORDS = listOf(
        "哪位同学", "谁来回答", "谁来", "请回答", "回答一下",
        "叫一位", "点个名", "大家想一想", "想一想", "思考一下",
        "谁知道", "你说说", "有没有同学", "抽一位", "请一位同学"
    )

    // B 级高指向问答词：须同时带问号且通过“讲课过渡设问”黑名单过滤
    private val QUESTION_WITH_MARK_KEYWORDS = listOf(
        "怎么算", "为什么", "是什么", "有什么区别", "举个例子", "能不能", "如何理解", "怎么理解", "大家觉得",
        "哪几个", "哪几方面", "哪些方面", "哪些部分", "哪几类", "哪几种", "包括哪些", "包含哪些", "有哪些", "分为哪些",
        "怎么划分", "如何划定", "怎样划分", "是如何", "什么关系", "有何不同", "什么作用", "什么意义", "有什么特点"
    )

    // 讲课自问自答 / 过渡设问特征词（例如“它是怎么运作的呢？”后紧接讲解，一律过滤不弹窗）
    private val RHETORICAL_TRANSITION_PATTERNS = listOf(
        "怎么运作", "怎么工作", "怎么实现", "怎么来的", "怎么形成", "是怎么回事",
        "意味着什么", "说明什么", "说明了什么", "它是怎么", "它是如何",
        "下面我们", "接下来我们", "接下来看", "我们来看", "我们可以看到"
    )

    // 空洞点名引子中常见的无实际学科含义词汇（用于识别“有没有同学可以回答一下上节课？”这类纯开场白）
    private val GENERIC_CALLOUT_FILLER_TOKENS = listOf(
        "有没有同学", "哪位同学", "请一位同学", "谁来回答", "回答一下", "请回答", "谁来", "叫一位", "点个名",
        "谁知道", "你说说", "大家想一想", "想一想", "思考一下", "可以", "一下", "这个问题", "上节课", "今天", "刚才", "咱们"
    )

    private val HIGHLIGHT_KEYWORDS = listOf(
        "必考", "必背", "重难点", "重要考点", "核心考点", "核心概念", "期末考", "期末简答",
        "期末", "考试重点", "考点", "画下来", "划下来", "记下来", "重点记住", "一定要记住",
        "简答题", "论述题", "选择题", "布置作业", "课后作业", "实验作业", "下周检查", "下节课抽查",
        "容易错", "易混淆", "特别注意"
    )

    /**
     * 判断句子是否仅仅是“有没有同学可以回答一下上节课？”这种不含具体专业题干的点名引子。
     * 若为纯引子，后续紧接着出现的真实问句应当直接替换/升级它，而不是被冷却锁丢弃。
     */
    fun isGenericInteractionLeadOnly(text: String): Boolean {
        val t = text.trim()
        if (t.isBlank()) return false
        val hasDirect = DIRECT_INTERACTION_KEYWORDS.any { t.contains(it, ignoreCase = true) }
        if (!hasDirect) return false
        if (QUESTION_WITH_MARK_KEYWORDS.any { t.contains(it, ignoreCase = true) }) return false
        var stripped = t.replace(Regex("[？?!！。，,、\\s]"), "")
        GENERIC_CALLOUT_FILLER_TOKENS.forEach { token ->
            stripped = stripped.replace(token, "")
        }
        return stripped.length <= 4
    }

    fun hasSubstantiveQuestionSentence(text: String): Boolean {
        val t = text.trim()
        if (t.length < 6) return false
        val hasMark = t.contains("?") || t.contains("？")
        if (!hasMark) return false
        if (RHETORICAL_TRANSITION_PATTERNS.any { t.contains(it, ignoreCase = true) }) return false
        return !isGenericInteractionLeadOnly(t)
    }

    fun classifyQuestionConfidence(text: String): QuestionConfidence {
        val t = text.trim()
        if (t.isBlank()) return QuestionConfidence.NONE

        if (DIRECT_INTERACTION_KEYWORDS.any { t.contains(it, ignoreCase = true) }) {
            return QuestionConfidence.DIRECT_INTERACTION
        }

        val hasQuestionMark = t.contains("?") || t.contains("？")
        if (!hasQuestionMark || t.length < 8) return QuestionConfidence.NONE

        // 讲授过渡性自问自答句式直接降级为普通讲授，绝不触发提问弹窗
        if (RHETORICAL_TRANSITION_PATTERNS.any { t.contains(it, ignoreCase = true) }) {
            return QuestionConfidence.NONE
        }

        val hasHighSignalQuestionWord = QUESTION_WITH_MARK_KEYWORDS.any { t.contains(it, ignoreCase = true) }
        return if (hasHighSignalQuestionWord) QuestionConfidence.MAYBE_QUESTION else QuestionConfidence.NONE
    }

    fun classifySegment(text: String): LiveFeedType {
        val t = text.trim()
        if (t.isBlank()) return LiveFeedType.SPEECH
        if (classifyQuestionConfidence(t) != QuestionConfidence.NONE) {
            return LiveFeedType.QUESTION
        }
        if (t.length in 7..130 && HIGHLIGHT_KEYWORDS.any { t.contains(it, ignoreCase = true) }) {
            return LiveFeedType.HIGHLIGHT
        }
        return LiveFeedType.SPEECH
    }

    /**
     * 从一段切片返回的多句转写中，逐句精准提炼真正高价值的「老师提问」与「自动重点」锚点，
     * 严格拦截“它是怎么运作的呢？”类讲课设问过渡句。
     */
    fun extractKeyAnchors(
        segments: List<TranscriptSegment>,
        chunkStartSec: Int
    ): List<ExtractedKeyAnchor> {
        val results = mutableListOf<ExtractedKeyAnchor>()
        val seen = mutableSetOf<String>()
        val sentenceSplitter = Regex("(?<=[。！？?!])\\s*")

        for (seg in segments) {
            val raw = seg.text.trim()
            if (raw.isBlank()) continue
            val sentences = raw.split(sentenceSplitter).map { it.trim() }.filter { it.isNotBlank() }
            val segAbsTime = chunkStartSec + seg.timeSec.coerceAtLeast(0)
            for (sentence in sentences) {
                val type = classifySegment(sentence)
                if (type == LiveFeedType.QUESTION || type == LiveFeedType.HIGHLIGHT) {
                    val key = "${type.name}|$sentence"
                    if (seen.add(key)) {
                        results.add(ExtractedKeyAnchor(segAbsTime, sentence, type))
                    }
                }
            }
        }
        return results
    }
}
