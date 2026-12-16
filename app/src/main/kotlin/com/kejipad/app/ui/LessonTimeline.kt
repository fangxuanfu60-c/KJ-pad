package com.kejipad.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.ClassNote
import java.util.Locale

internal data class LessonEvent(val sec: Int, val kind: String, val title: String, val detail: String = "")

internal fun lessonEvents(note: ClassNote): List<LessonEvent> {
    val events = mutableListOf<LessonEvent>()
    val spans = note.recordedSpans.filter { it.audioEndSec >= it.audioStartSec }.sortedBy { it.wallStartMs }
    val total = note.durationSec.takeIf { it > 0 } ?: spans.maxOfOrNull { it.audioEndSec } ?: 0
    if (total > 0) events += LessonEvent(0, "录音", "开始录音")
    for ((first, next) in spans.zipWithNext()) {
        val gap = (next.wallStartMs - first.wallEndMs) / 1000
        if (gap > 0) events += LessonEvent(next.audioStartSec, "录音", "继续录音", "此前间隔 " + clockLabel(gap.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()))
    }
    note.anchors.forEach { events += LessonEvent(it.timeSec, "标记", it.label.ifBlank { "课堂重点" }) }
    note.attachments.forEach {
        events += LessonEvent(it.timeSec, "课件", it.caption.ifBlank { "课堂照片" },
            listOf(if (it.capturedDuringPause) "暂停期间拍摄" else "", it.visionAnalysis).filter { s -> s.isNotBlank() }.joinToString(" · "))
    }
    val questions = note.aiQaRecords + note.aiStudySessions.flatMap { it.turns }.filter { it.savedInRecorder }
    questions.distinctBy { it.id }.filter { it.question.isNotBlank() }.forEach {
        events += LessonEvent(it.timeSec, "提问", it.question, it.answerMarkdown)
    }
    if (total > 0) events += LessonEvent(total, "录音", "录音结束")
    return events.filter { it.sec >= 0 && (total == 0 || it.sec <= total) }.sortedBy { it.sec }
}

private fun clockLabel(t: Int) = String.format(Locale.ROOT, "%02d:%02d", t / 60, t % 60)

@Composable
internal fun LessonTimeline(note: ClassNote, positionSec: Int, onSeek: (Int) -> Unit) {
    val events = remember(note) { lessonEvents(note) }
    val kinds = remember(events) { listOf("全部") + events.map { it.kind }.distinct() }
    var filter by remember(note.id, kinds) { mutableStateOf("全部") }
    val shown = remember(events, filter) { events.filter { filter == "全部" || it.kind == filter } }
    val cs = MaterialTheme.colorScheme
    val active = shown.indexOfLast { it.sec <= positionSec }
    val audio = remember(note.audioPath) { java.io.File(note.audioPath).isFile }
    if (events.isEmpty()) {
        Text("这节课还没有带时间的记录", color = cs.onSurfaceVariant)
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEach { kind ->
                FilterChip(filter == kind, { filter = kind }, { Text(kind) })
            }
        }
        Text(if (audio) "点时间回听 · 点内容展开" else "本地未找到录音，可查看课堂记录", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        key(filter) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(shown) { index, event ->
                    val here = audio && active == index
                    var expanded by remember(event) { mutableStateOf(false) }
                    val tint by animateColorAsState(if (here) cs.primaryContainer.copy(alpha = .46f) else cs.surface,
                        tween(165), label = "event")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = audio, onClick = { onSeek(event.sec) }) { Text(clockLabel(event.sec)) }
                        Box(Modifier.width(24.dp).height(68.dp).drawBehind {
                            drawLine(cs.outlineVariant, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
                            drawCircle(if (here) cs.primary else cs.outline, if (here) 5.dp.toPx() else 3.dp.toPx())
                        })
                        Surface(Modifier.weight(1f).padding(vertical = 3.dp).clickable { expanded = !expanded },
                            color = tint, shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(event.kind, color = cs.primary, style = MaterialTheme.typography.labelSmall)
                                Text(event.title, fontWeight = FontWeight.Medium, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                                if (event.detail.isNotBlank()) Text(event.detail, color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall, maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
