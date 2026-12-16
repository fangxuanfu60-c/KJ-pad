package com.kejipad.app.model

private val affairsTitle = Regex("""^(?:[一二三四五六七八九十0-9]+[、. ]+)?(?:第[一二三四五六七八九十0-9]+部分[：: ]*)?(?:课程考核与重要通知|课程考核与作业要求|学业与作业要求|作业与事务|作业与截止|课程作业|课后作业|作业要求|考核与课堂通知|考试安排|考试通知|作业与考试安排|考核与作业|作业与考核|课外资源|拓展书目|参考书目|调课通知|提交要求|作业布置|作业)[：:]?$""")

internal const val AFFAIRS_CURRENT_MARK = "【当前生效】"
internal const val AFFAIRS_HISTORY_MARK = "【历史记录】"

private val dateTokenRegex = Regex("""周[一二三四五六日天]|星期[一二三四五六日天]|[0-9]{1,2}月[0-9]{1,2}日""")
private val submissionKeywords = listOf("截止", "提交", "延期", "上传", "交至", "交到", "改期", "推迟", "提前")
private val namedAssignmentRegex = Regex(
    """^(?:第[一二三四五六七八九十0-9]+[次章讲节]?(?:作业|实验|测验|报告|论文)|(?:课程)?大作业[一二三四五六七八九十0-9]*|课后作业[一二三四五六七八九十0-9]*|实验[一二三四五六七八九十0-9]+|作业[一二三四五六七八九十0-9]+|论文[一二三四五六七八九十0-9]*|报告[一二三四五六七八九十0-9]*)(?=[：:、.．\s]|$)"""
)

internal fun splitAffairs(markdown: String): Pair<String, String> {
    val main = mutableListOf<String>()
    val extra = mutableListOf<String>()
    var level = 0
    var marked = false
    var fence = false
    for (line in markdown.replace("<!-- CLASS_AFFAIRS_START -->", "\n<!-- CLASS_AFFAIRS_START -->\n")
        .replace("<!-- CLASS_AFFAIRS_END -->", "\n<!-- CLASS_AFFAIRS_END -->\n").lineSequence()) {
        val t = line.trim()
        if (t.startsWith("```")) fence = !fence
        if (!fence && t == "<!-- CLASS_AFFAIRS_START -->") { marked = true; level = 0; continue }
        if (!fence && t == "<!-- CLASS_AFFAIRS_END -->") { marked = false; level = 0; continue }
        if (!marked && !fence && t.startsWith("#")) {
            val depth = t.takeWhile { it == '#' }.length
            if (depth <= level) level = 0
            if (level == 0 && affairsTitle.matches(t.drop(depth).replace("**", "").replace("（有则保留）", "").trim())) level = depth
        }
        if (!marked && !fence && t.startsWith("**") && t.endsWith("**")) {
            val title = t.trim('*').trim()
            if (affairsTitle.matches(title)) level = 7
            else if (level == 7 && title.startsWith("第") && title.contains("部分")) level = 0
        }
        val task = !fence && t.removePrefix("- ").replace("**", "").startsWithAnyTask()
        (if (marked || level > 0 || task) extra else main).add(line)
    }
    return (if (extra.isEmpty() && !markdown.contains("<!-- CLASS_AFFAIRS")) markdown else main.joinToString("\n").trim()) to extra.joinToString("\n").trim()
}

private fun String.startsWithAnyTask() =
    listOf("课后作业：", "作业要求：", "作业：", "提交截止：", "考试通知：", "调课通知：").any { startsWith(it) }

private fun stripRevisionMark(block: String): String = block.trim()
    .removePrefix(AFFAIRS_CURRENT_MARK)
    .removePrefix(AFFAIRS_HISTORY_MARK)
    .trim()

private fun assignmentGroupKey(rawBlock: String): String? {
    val firstLine = rawBlock.lineSequence().map(String::trim).firstOrNull(String::isNotEmpty) ?: return null
    val normalized = firstLine.removePrefix("- ").replace("**", "").trim()
    val named = namedAssignmentRegex.find(normalized)?.value?.trim()
    if (!named.isNullOrBlank()) return "named:$named"
    val hasSubmission = rawBlock.lines().any { line -> submissionKeywords.any { line.contains(it) } }
    return if (hasSubmission) "__generic_submission__" else null
}

private fun extractDistinctDates(block: String): Set<String> {
    val lineMatches = block.lines()
        .filter { line -> submissionKeywords.any { line.contains(it) } }
        .flatMap { line -> dateTokenRegex.findAll(line).map { it.value }.toList() }
        .toSet()
    if (lineMatches.isNotEmpty()) return lineMatches
    return if (assignmentGroupKey(block) != null) {
        dateTokenRegex.findAll(block).map { it.value }.toSet()
    } else emptySet()
}

/**
 * 合并原有事务与新提取事务：
 * 1. 绝不删除用户手写内容或非提交类通知；
 * 2. 不同命名的作业（如“实验一”与“大作业二”）按独立键分组，不互相覆盖或误合并；
 * 3. 同一作业（或通用提交要求）出现日期变更/修订时，保留历史依据并标注【当前生效】与【历史记录】；
 * 4. 重复运行多次完全幂等。
 */
internal fun mergeAffairsBlocks(existing: String, incoming: List<String>): String {
    val existingRawBlocks = existing.split("\n\n").map(String::trim).filter(String::isNotEmpty)
    val incomingRawBlocks = incoming.flatMap { it.split("\n\n") }.map(String::trim).filter(String::isNotEmpty)
    if (existingRawBlocks.isEmpty() && incomingRawBlocks.isEmpty()) return ""

    // 还原已有块的时间顺序：同一组内先历史后当前，保证后续追加与重算幂等。
    val historyOrder = mutableListOf<String>()
    val currentOrder = mutableListOf<String>()
    val plainOrder = mutableListOf<String>()
    for (block in existingRawBlocks) {
        when {
            block.startsWith(AFFAIRS_HISTORY_MARK) -> historyOrder.add(stripRevisionMark(block))
            block.startsWith(AFFAIRS_CURRENT_MARK) -> currentOrder.add(stripRevisionMark(block))
            else -> plainOrder.add(block)
        }
    }
    val orderedCanonical = (plainOrder + historyOrder + currentOrder + incomingRawBlocks.map(::stripRevisionMark))
        .filter(String::isNotEmpty)

    // 按原始出现顺序记录每个槽位（独立块或作业组键）
    val slotOrder = mutableListOf<String>()
    val groupBlocks = LinkedHashMap<String, MutableList<String>>()
    val independentBlocks = LinkedHashMap<String, String>()
    var independentSeq = 0

    for (raw in orderedCanonical) {
        val key = assignmentGroupKey(raw)
        if (key == null) {
            if (!independentBlocks.containsValue(raw)) {
                val slot = "ind:${independentSeq++}"
                independentBlocks[slot] = raw
                slotOrder.add(slot)
            }
        } else {
            val list = groupBlocks.getOrPut(key) {
                slotOrder.add("grp:$key")
                mutableListOf()
            }
            if (raw !in list) list.add(raw)
        }
    }

    val rendered = mutableListOf<String>()
    for (slot in slotOrder) {
        if (slot.startsWith("ind:")) {
            independentBlocks[slot]?.let(rendered::add)
        } else {
            val key = slot.removePrefix("grp:")
            val items = groupBlocks[key].orEmpty()
            if (items.size <= 1) {
                items.firstOrNull()?.let(rendered::add)
            } else {
                val allDates = items.flatMap(::extractDistinctDates).distinct()
                if (allDates.size > 1) {
                    rendered.add("$AFFAIRS_CURRENT_MARK ${items.last()}")
                    items.dropLast(1).forEach { rendered.add("$AFFAIRS_HISTORY_MARK $it") }
                } else {
                    rendered.addAll(items)
                }
            }
        }
    }
    return rendered.joinToString("\n\n")
}

internal fun ClassNote.organized(): ClassNote {
    val (record, tasks) = splitAffairs(lectureRecordMarkdown)
    val (summary, other) = splitAffairs(summaryMarkdown)
    if (record == lectureRecordMarkdown && summary == summaryMarkdown) return this
    // Never silently overwrite teacher corrections or notes entered by hand.
    val affairs = mergeAffairsBlocks(classAffairsMarkdown, listOf(tasks, other).filter(String::isNotBlank))
    return copy(lectureRecordMarkdown = record, summaryMarkdown = summary, classAffairsMarkdown = affairs)
}

internal fun BookmarkAnchor.isAutomatic() = label.trim().let {
    it.startsWith("🖼") || it.startsWith("★ 自动重点") || it.startsWith("❓ 老师提问") || it.startsWith("自动重点：")
}

internal fun affairsForReading(text: String): String {
    if (text.isBlank()) return text
    val blocks = text.split("\n\n").map(String::trim).filter(String::isNotEmpty)
    val datesByGroup = LinkedHashMap<String, MutableSet<String>>()
    for (block in blocks) {
        val raw = stripRevisionMark(block)
        val key = assignmentGroupKey(raw) ?: continue
        val found = extractDistinctDates(raw)
        if (found.isNotEmpty()) {
            datesByGroup.getOrPut(key) { linkedSetOf() }.addAll(found)
        }
    }
    val hasConflict = datesByGroup.values.any { it.size > 1 }
    return if (hasConflict) "> 有多个提交日期，请核对作业和最新通知。\n\n$text" else text
}
