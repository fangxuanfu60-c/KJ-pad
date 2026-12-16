package com.kejipad.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.*
import java.time.LocalDateTime

@Composable
internal fun PeriodTemplateDialog(slots: List<PeriodSlot>, close: () -> Unit, save: (List<PeriodSlot>) -> Unit) {
    val edits = remember(slots) { mutableStateListOf(*slots.map { it.startTime to it.endTime }.toTypedArray()) }
    val proposed = editTemplateTimes(slots, edits)
    AlertDialog(
        onDismissRequest = close, title = { Text("编辑本学期节次") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("仅用于新排课或主动改选节次，已有课程保持原时间。午休留空，不占节次。",
                    style = MaterialTheme.typography.bodySmall)
                slots.forEachIndexed { i, slot ->
                    Text(slot.label, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(edits[i].first, { edits[i] = it to edits[i].second },
                            Modifier.weight(1f), label = { Text("开始") }, singleLine = true)
                        OutlinedTextField(edits[i].second, { edits[i] = edits[i].first to it },
                            Modifier.weight(1f), label = { Text("结束") }, singleLine = true)
                    }
                }
                if (proposed == null) Text("请填有效时刻，并确保结束晚于开始、相邻节次不重叠。",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = proposed != null, onClick = { proposed?.let(save) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
}

@Composable
internal fun LectureWeekSection(lectures: List<OneTimeLecture>, onEdit: (OneTimeLecture) -> Unit) {
    if (lectures.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("本周临时讲座", style = MaterialTheme.typography.titleMedium)
        lectures.forEach { lecture ->
            Surface(onClick = { onEdit(lecture) }, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(lecture.title, style = MaterialTheme.typography.bodyLarge)
                    Text(lecture.date + " · " + lecture.startTime +
                        if (lecture.endTime.isBlank()) " · 结束待定" else "–" + lecture.endTime,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun LectureEditor(
    item: OneTimeLecture, existing: Boolean, recording: Boolean, now: LocalDateTime,
    close: () -> Unit, save: (OneTimeLecture) -> Unit, remove: () -> Unit,
    record: (OneTimeLecture) -> Unit
) {
    var title by rememberSaveable(item.id) { mutableStateOf(item.title) }
    var date by rememberSaveable(item.id) { mutableStateOf(item.date) }
    var start by rememberSaveable(item.id) { mutableStateOf(item.startTime) }
    var end by rememberSaveable(item.id) { mutableStateOf(item.endTime) }
    var reminder by rememberSaveable(item.id) { mutableStateOf(item.reminder) }
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    val next = item.copy(title = title.trim(), date = date.trim(), startTime = start.trim(), endTime = end.trim(), reminder = reminder)
    val times = next.resolveTime()
    val original = item.resolveTime()
    val canRecord = existing && !recording && original != null && original.start.toLocalDate() == now.toLocalDate() &&
        original.end?.let { now < it } != false
    AlertDialog(
        onDismissRequest = close, title = { Text(if (existing) "临时讲座" else "新增临时讲座") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("讲座名称") }, singleLine = true)
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("日期（年-月-日）") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start, { start = it }, Modifier.weight(1f), label = { Text("开始（如 13:10）") }, singleLine = true)
                    OutlinedTextField(end, { end = it }, Modifier.weight(1f), label = { Text("结束（可不填）") }, singleLine = true)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("开始时通知", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = reminder, onCheckedChange = { reminder = it })
                }
                Text("提醒不会开麦。录音由你开始和结束。", style = MaterialTheme.typography.bodySmall)
                if (times == null && start.isNotBlank()) Text(
                    "日期用年-月-日；开始需有效。结束可留空；填写时需晚于开始。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (existing) {
                    TextButton(enabled = canRecord && next == item, onClick = { record(item) }) {
                        Text(if (recording) "已有录音进行中" else "开始手动录音")
                    }
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("删除这次讲座", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = next.title.isNotBlank() && times != null, onClick = {
            times?.let { save(next.copy(startTime = scheduleClockText(it.start.toLocalTime()),
                endTime = it.end?.toLocalTime()?.let(::scheduleClockText).orEmpty())) }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text("删除这次讲座？") },
        text = { Text("同时取消本次提醒，不影响已有录音或笔记。") },
        confirmButton = { TextButton(onClick = remove) { Text("删除") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
    )
}
