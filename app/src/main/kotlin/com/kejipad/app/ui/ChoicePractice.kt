package com.kejipad.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.kejipad.app.ui.theme.KeJiRadius
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import kotlin.random.Random

internal data class AiGeneratedQuestion(
    val choicePrompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val recitePrompt: String
)

internal data class ChoiceItem(
    val title: String,
    val prompt: String,
    val options: List<String>,
    val correct: Int,
    val explanation: String = "",
    val isAiGenerated: Boolean = false
)

internal object StudyQuestionEngine {
    private val questionHead = Regex("^(?:为什么|为何|如何|怎么|怎样|哪些|哪几种|什么|是否|能否)")
    private val compareKw = Regex("区别|对比|差异|异同|优缺点|联系")
    private val processKw = Regex("步骤|流程|过程|方法|算法|实现|做法")
    private val reasonKw = Regex("原因|意义|作用|影响|目的|优势|局限|特点|特征|条件|原则|机制")
    private val defKw = Regex("定义|概念|定理|定律|公式|原理|结构|含义")
    private val defLead = Regex("^(?:是指|是|即|等于|定义为|称为)")

    fun compactSummary(text: String, maxLen: Int): String {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.length <= maxLen) return clean
        val cut = clean.take(maxLen)
        val sentenceEnd = cut.lastIndexOfAny(charArrayOf('。', '；', '，', ';', ','))
        return if (sentenceEnd >= maxLen / 2) cut.take(sentenceEnd) else "$cut…"
    }

    fun recitePrompt(point: StudyPoint, aiCached: AiGeneratedQuestion? = null): String {
        val cached = aiCached?.recitePrompt?.trim().orEmpty()
        if (cached.isNotBlank()) return cached

        val topic = point.topic.trim()
        val text = point.text.trim()
        val section = point.section.trim()

        if (topic == section) {
            if (text.endsWith("？") || text.endsWith("?")) return text
            val sep = text.indexOfAny(charArrayOf('：', ':', '—'))
            if (sep in 2..24) {
                val head = text.take(sep).trim()
                return "在「$section」中，请说明「$head」的具体内容"
            }
            return "关于「$section」，请简述：${compactSummary(text, 28)}"
        }

        if (topic.endsWith("？") || topic.endsWith("?") || questionHead.containsMatchIn(topic)) {
            return if (topic.endsWith("？") || topic.endsWith("?")) topic else "$topic？"
        }
        if (compareKw.containsMatchIn(topic)) {
            return "请比较并说明：$topic"
        }
        if (processKw.containsMatchIn(topic)) {
            return "请简述「$topic」的主要步骤或方法"
        }
        if (reasonKw.containsMatchIn(topic)) {
            return "请说明「$topic」"
        }
        if (defKw.containsMatchIn(topic) || defLead.containsMatchIn(text) || topic.length <= 12) {
            return "什么是「$topic」？请写出核心内容"
        }
        return if (section.isNotBlank() && section != "课堂要点") {
            "请结合「$section」，简述「$topic」"
        } else {
            "请简述「$topic」的核心内容"
        }
    }
}

internal object ChoicePractice {
    fun progressKey(point: StudyPoint, choice: Boolean) =
        if (choice) "recognize:" + point.key else point.key

    fun question(
        p: StudyPoint,
        pool: List<StudyPoint>,
        seed: Int,
        aiCached: AiGeneratedQuestion? = null
    ): ChoiceItem {
        if (aiCached != null &&
            aiCached.choicePrompt.isNotBlank() &&
            aiCached.options.size == 4 &&
            aiCached.correctIndex in 0..3
        ) {
            return ChoiceItem(
                title = "AI 精编考题",
                prompt = aiCached.choicePrompt,
                options = aiCached.options,
                correct = aiCached.correctIndex,
                explanation = aiCached.explanation,
                isAiGenerated = true
            )
        }

        val rng = Random(seed)
        val others = pool.filter { it.course == p.course && it.key != p.key }
        val rankedOthers = others.shuffled(rng).sortedBy {
            when {
                it.noteId == p.noteId && it.section == p.section -> 0
                it.noteId == p.noteId -> 1
                else -> 2
            }
        }

        // Mode 1: Forward exam style ("关于 X，下列说法正确的是？") when descriptions are concise
        val forwardCandidates = rankedOthers
            .map { StudyQuestionEngine.compactSummary(it.text, 64) }
            .distinct()
            .filter { it.length >= 8 && it != StudyQuestionEngine.compactSummary(p.text, 64) }
            .take(3)
        if (p.topic != p.section && p.text.length in 8..90 && forwardCandidates.size >= 3 && seed % 2 == 0) {
            val correctText = StudyQuestionEngine.compactSummary(p.text, 64)
            val options = (forwardCandidates + correctText).shuffled(rng)
            return ChoiceItem(
                title = "概念辨析",
                prompt = "关于「${p.topic}」，下列说法正确的是哪一项？",
                options = options,
                correct = options.indexOf(correctText)
            )
        }

        // Prepare topic-based distractors for cloze / reverse match
        val equivalent = others.filter { it.text == p.text }.map { it.topic }.toSet()
        val nearTopics = rankedOthers
            .filterNot { it.topic == p.topic || it.topic in equivalent || p.text.contains(it.topic) }
            .map { it.topic }
            .distinct()
            .take(3)
        val topicLabels = if (nearTopics.size >= 2) nearTopics else
            (nearTopics + listOf(p.section, p.course, p.lecture)
                .filter { it.isNotBlank() && it != p.topic })
                .distinct()
                .take(3)

        // Mode 2: Cloze choice if topic appears inside text
        if (p.topic != p.section && p.text.contains(p.topic) && topicLabels.size >= 2) {
            val masked = StudyQuestionEngine.compactSummary(p.text.replace(p.topic, "（   ）"), 96)
            val options = (topicLabels + p.topic).shuffled(rng)
            return ChoiceItem(
                title = "填空自测",
                prompt = "在「${p.section}」中：$masked，括号处应填入？",
                options = options,
                correct = options.indexOf(p.topic)
            )
        }

        // Mode 3: Forward fallback even if seed was odd, when forward candidates exist
        if (p.topic != p.section && forwardCandidates.size >= 2) {
            val correctText = StudyQuestionEngine.compactSummary(p.text, 64)
            val options = (forwardCandidates + correctText).shuffled(rng)
            return ChoiceItem(
                title = "概念辨析",
                prompt = "关于「${p.topic}」，下列描述最准确的是？",
                options = options,
                correct = options.indexOf(correctText)
            )
        }

        // Mode 4: Reverse definition match with natural phrasing
        val cleanDesc = StudyQuestionEngine.compactSummary(
            if (p.topic != p.section) p.text.replace(p.topic, "该概念") else p.text,
            90
        )
        val options = (topicLabels + p.topic).shuffled(rng)
        return ChoiceItem(
            title = "概念匹配",
            prompt = "下列哪一项最符合这一描述：「$cleanDesc」？",
            options = options,
            correct = options.indexOf(p.topic)
        )
    }
}

@Composable
internal fun ChoiceDialog(
    point: StudyPoint,
    peers: List<StudyPoint>,
    aiCached: AiGeneratedQuestion? = null,
    position: Int,
    total: Int,
    close: () -> Unit,
    source: () -> Unit,
    score: (Boolean) -> Unit,
    advance: () -> Unit,
    onBlock: (() -> Unit)? = null
) {
    val seed = rememberSaveable { Random.nextInt() }
    val item = remember(point, seed, aiCached) { ChoicePractice.question(point, peers, seed, aiCached) }
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val focusReq = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusReq.requestFocus() } }
    fun chooseOption(idx: Int) {
        if (picked < 0 && idx in item.options.indices) {
            picked = idx
            score(idx == item.correct)
        }
    }
    Dialog(onDismissRequest = close) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = colors.surface,
            modifier = Modifier
                .focusRequester(focusReq)
                .focusProperties { canFocus = true }
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.One, Key.NumPad1 -> { chooseOption(0); true }
                        Key.Two, Key.NumPad2 -> { chooseOption(1); true }
                        Key.Three, Key.NumPad3 -> { chooseOption(2); true }
                        Key.Four, Key.NumPad4 -> { chooseOption(3); true }
                        Key.Spacebar -> { advance(); true }
                        else -> false
                    }
                }
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${item.title}    $position / $total", Modifier.weight(1f), color = colors.primary)
                    if (item.isAiGenerated) {
                        KeJiStatusTag("AI 精编", KeJiStatusTone.PRIMARY)
                    }
                    if (onBlock != null) {
                        TextButton(onBlock, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("屏蔽此题") }
                    }
                    TextButton(close, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("退出") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${point.course}  /  ${point.section}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(item.prompt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    item.options.forEachIndexed { i, label ->
                        val right = picked >= 0 && i == item.correct
                        val wrong = picked == i && !right
                        val answerColor by animateColorAsState(
                            targetValue = when {
                                right -> colors.primaryContainer
                                wrong -> colors.errorContainer
                                else -> colors.surfaceVariant.copy(alpha = .5f)
                            },
                            animationSpec = tween(155),
                            label = "answerColor"
                        )
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Card),
                            color = answerColor,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = picked < 0) {
                                chooseOption(i)
                            }
                        ) {
                            Text(
                                "${'A' + i}     $label" + when {
                                    right -> "    ✓ 正确"
                                    wrong -> "    × 你的选择"
                                    else -> ""
                                },
                                Modifier.padding(14.dp),
                                fontWeight = if (right) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    if (picked >= 0) {
                        val reveal = remember(item) { Animatable(0f) }
                        LaunchedEffect(reveal) { reveal.animateTo(1f, tween(240)) }
                        Text(
                            if (picked == item.correct) "答对了" else "已加入薄弱巩固",
                            color = if (picked == item.correct) colors.primary else colors.error,
                            modifier = Modifier.graphicsLayer { alpha = (reveal.value * 2f).coerceAtMost(1f) },
                            fontWeight = FontWeight.Bold
                        )
                        Column(
                            modifier = Modifier.graphicsLayer {
                                val progress = ((reveal.value - .25f) / .75f).coerceIn(0f, 1f)
                                alpha = progress
                                translationY = (1f - progress) * 5.dp.toPx()
                            },
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (item.explanation.isNotBlank()) {
                                Text("解析：${item.explanation}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("${point.section}  /  ${point.topic}：${point.text}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            if (picked != item.correct && !item.isAiGenerated) {
                                peers.firstOrNull { it.course == point.course && it.topic == item.options[picked] }?.let {
                                    Text("对比 · ${it.topic}：${it.text}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(source, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("查看来源笔记") }
                    Button(advance, shape = RoundedCornerShape(KeJiRadius.Control)) { Text(if (picked < 0) "本轮跳过" else if (position == total) "完成练习" else "下一题") }
                }
            }
        }
    }
}
