package com.kejipad.app.ui

import java.security.MessageDigest
import java.time.LocalDate

/** A practice source is an outline, never a conversation, transcript, or generated fallback message. */
internal data class StudyPoint(
    val key: String, val noteId: String, val course: String, val lecture: String,
    val section: String, val topic: String, val text: String, val example: Boolean,
    val boldTerms: List<String> = emptyList()
)

internal object OutlinePractice {
    private val skip = Regex("考核进度|考核时间|考核评价|考核提醒|备考安排|考试定档|结课提交|报告加分|实验提醒|课程任务时间线|随堂考核题|实验课汇报|作业|上交|截止日期|提交要求|签到|考勤|考核安排|考试安排|考试通知|课程考核|考试时间|评分标准|课堂通知|教学安排|考核方式|课程安排|交作业|下节课|课后任务|复习建议|参考资料|拓展阅读|课后练习|随堂问答|AI[ 伴陪学]*回答|课件解读|图片解读")
    private val error = Regex("未检测到有效教学|转写失败|提纲生成失败|生成提纲失败|原始录音文件不存在|正在转写|检查总结大模型|生成失败|未生成提纲|暂无有效|跳过提纲|课堂录音已保存")
    private val case = Regex("案例|举例|实例|例如|平方公里|公顷|以.{1,18}为例|课堂故事|[0-9]{3,}\\s*(亩|人|万|亿元|平方)")
    private val heading = Regex("^(#{1,6})\\s*(.+)$")
    private val lead = Regex("^(?:[-*+•]\\s+|(?:[0-9]+[.)、]|[一二三四五六七八九十]+、)\\s*)")
    private val strong = Regex("\\*\\*([^*]{1,65})\\*\\*")
    private val stamp = Regex("\\[\\d{1,3}:\\d{2}[^]]*]")
    private val digest = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }
    private fun plain(s: String) = stamp.replace(s, "").replace("**", "").replace("__", "")
        .replace(96.toChar().toString(), "").trim()
    private fun title(s: String) = plain(s).replace(Regex("^(?:[一二三四五六七八九十0-9]+[.、．]\\s*)"), "").trim()
    private fun id(s: String): String {
        val alphabet = "0123456789abcdef"
        return checkNotNull(digest.get()).digest(s.toByteArray()).take(16).joinToString("") {
            val n = it.toInt() and 255
            "${alphabet[n shr 4]}${alphabet[n and 15]}"
        }
    }

    fun parse(note: String, course: String, lecture: String, markdown: String): List<StudyPoint> {
        if (markdown.isBlank() || error.containsMatchIn(markdown.take(250))) return emptyList()
        val result = linkedMapOf<String, StudyPoint>()
        val heads = sortedMapOf<Int,String>()
        var fence = false
        var formula = false
        var tableHeader = emptyList<String>()
        val lines = markdown.lines()
        for ((index, raw) in lines.withIndex()) {
            val s = raw.trim()
            if (s.startsWith(96.toChar().toString().repeat(3)) || s.startsWith("~~~")) { fence = !fence; continue }
            if (fence || s.isEmpty() || s.startsWith("![") || s.startsWith(">") || s.startsWith("<!--")) continue
            if (s.startsWith("$$")) {
                if (s.length == 2 || !s.endsWith("$$")) formula = !formula
                continue
            }
            if (formula) continue
            val h = heading.find(s)
            if (h != null) {
                val depth = h.groupValues[1].length
                heads.keys.removeAll { it >= depth }
                tableHeader = emptyList()
                heads[depth] = title(h.groupValues[2])
                continue
            }
            val section = heads.values.lastOrNull().orEmpty().ifBlank { "课堂要点" }
            if (heads.any { (level, name) -> (level != 1 || heads.size == 1 || !name.contains("·")) && skip.containsMatchIn(name) } || skip.containsMatchIn(s) || error.containsMatchIn(s)) continue
            var topic: String
            var text: String
            if (s.startsWith("|") && s.count { it == '|' } >= 2) {
                val cells = s.trim('|').split('|').map(::plain)
                if (cells.all { it.trim(' ',':','-').isEmpty() }) continue
                if (lines.getOrNull(index+1)?.trim()?.let { it.startsWith("|") && it.contains("---") } == true) {
                    tableHeader = cells
                    continue
                }
                topic = cells.first()
                text = cells.indices.drop(1).filter { cells[it].isNotBlank() }.joinToString("；") {
                    tableHeader.getOrNull(it)?.let { h -> "$h：${cells[it]}" } ?: cells[it]
                }
            } else {
                val entry = s.replace(lead, "").trim()
                val clean = plain(entry)
                val sep = clean.indexOfAny(charArrayOf('：', ':'))
                val bold = strong.find(entry)?.takeIf { it.range.first == 0 }?.groupValues?.get(1)
                when {
                    sep in 2..42 -> { topic = clean.take(sep); text = clean.drop(sep + 1) }
                    bold != null && clean.length > bold.length + 3 -> { topic = bold; text = clean.drop(bold.length) }
                    (heads.isNotEmpty() || s != entry) && clean.length >= 8 -> { topic = section; text = clean }
                    else -> continue
                }
            }
            topic = topic.trim(' ', '：', ':')
            text = text.trim(' ', '：', ':', '，','。')
            if (topic.isBlank() || text.length < 2 || text == topic || text.length > 1200) continue
            val boldTerms = strong.findAll(s)
                .map { it.groupValues[1].trim() }
                .filter { it.length in 2..18 && it != topic && text.contains(it) }
                .distinct()
                .toList()
            val example = case.containsMatchIn("$section $topic $text") || heads.values.any { case.containsMatchIn(it) }
            val key = "outline2:" + id(listOf(note, course, section, topic, text).joinToString("\u001f"))
            result[key] = StudyPoint(key, note, course, lecture, section, topic, text, example, boldTerms)
        }
        return result.values.toList()
    }

    fun queue(points: List<StudyPoint>, stages: Map<String, ReviewStep>, mode: Int, today: LocalDate): List<StudyPoint> {
        val distinct = points.distinctBy { it.key }
        return when (mode) {
            1 -> distinct.filter { stages[it.key]?.level == 0 }
            2 -> distinct
            else -> distinct.filter { stages[it.key]?.due?.isAfter(today) != true }
                .sortedWith(compareBy<StudyPoint> { stages.containsKey(it.key) }.thenBy { stages[it.key]?.due })
        }
    }
}
