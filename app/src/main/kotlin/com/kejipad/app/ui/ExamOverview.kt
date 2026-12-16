package com.kejipad.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.StudyBankQuestion
import java.time.LocalDate

internal data class ExamGroup(val title: String, val questions: List<StudyBankQuestion>)

internal fun examGroups(input: List<StudyBankQuestion>, today: LocalDate, tab: Int): List<ExamGroup> {
    val bank = input.filterNot { it.archived || it.isLocalFallback }.distinctBy { it.id }
    val groups = when (tab) {
        1 -> bank.filter { it.isPracticed }.sortedBy { it.nextDueDay }.groupBy {
            if (it.isDue(today)) "到期复习" else runCatching { LocalDate.ofEpochDay(it.nextDueDay).toString() }.getOrDefault("日期待确认")
        }
        2 -> return bank.filter { it.conceptName.isNotBlank() }.groupBy { it.courseName to it.conceptName.trim() }
            .filterValues { qs -> qs.distinctBy { it.noteId }.size > 1 }
            .map { (pair, qs) -> ExamGroup(pair.first + " · " + pair.second, qs) }.sortedBy { it.title }
        3 -> bank.filter { it.isWeak || it.starred }.groupBy { if (it.isWeak) "薄弱题" else "收藏题" }
        else -> return bank.groupBy { it.courseName to it.chapterTitle.ifBlank { "未分类章节" } }
            .map { (pair, qs) -> ExamGroup(pair.first + " · " + pair.second, qs) }
            .sortedByDescending { it.questions.count { q -> q.isWeak } }
    }
    return groups.map { (title, qs) -> ExamGroup(title, qs) }
}

@Composable
internal fun ExamOverview(
    questions: List<StudyBankQuestion>, today: LocalDate,
    titles: Map<String, String>, launch: (StudyBankQuestion) -> Unit, source: (StudyBankQuestion) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val groups = remember(questions, today, tab) { examGroups(questions, today, tab) }
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("章节", "计划", "跨讲", "错题与收藏").forEachIndexed { i, label ->
            FilterChip(tab == i, { tab = i }, { Text(label) })
        }
    }
    if (groups.isEmpty()) {
        Text(listOf("当前范围暂无题目", "练习后会出现复习日期", "暂无多讲共用的同名考点", "暂无薄弱题或收藏")[tab],
            style = MaterialTheme.typography.bodySmall)
        return
    }
    var opened by remember(tab) { mutableStateOf<String?>(null) }
    key(tab) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { group ->
                val qs = group.questions
                item(key = "group:" + group.title) {
                    Surface(Modifier.fillMaxWidth().clickable { opened = if (opened == group.title) null else group.title },
                        color = cs.surfaceVariant.copy(alpha = .46f), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(group.title, fontWeight = FontWeight.SemiBold)
                            val done = qs.count { it.isPracticed }
                            val weak = qs.count { it.isWeak }
                            Text("已练 $done / ${qs.size} · 薄弱 $weak", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(progress = { done.toFloat() / qs.size }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (opened == group.title && tab == 2) item(key = "network:" + group.title) {
                    TopicMap(qs, titles, source)
                }
                if (opened == group.title) items(qs, key = { "review:" + it.id }) { q ->
                    Column(Modifier.animateItem().fillMaxWidth().padding(horizontal = 8.dp)) {
                        Text(titles[q.noteId].orEmpty(), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        val explanation = q.memoryTip.ifBlank { q.sourceQuote }.ifBlank { q.referenceAnswer }.ifBlank { q.explanation }
                        if (explanation.isNotBlank() && q.conceptName.isNotBlank())
                            RecallCard(q.conceptName, explanation)
                        else Text(q.conceptName.ifBlank { q.stem }.take(90))
                        Row {
                            TextButton({ launch(q) }) { Text("练这题") }
                            TextButton({ source(q) }) { Text("看原文") }
                        }
                    }
                }
            }
        }
    }
}
