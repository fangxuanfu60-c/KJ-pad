package com.kejipad.app.ui

import com.kejipad.app.ui.components.KeJiAlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.data.AcademicTaskStore
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private val taskDayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private fun LocalDate.shortLabel() = "${monthValue}月${dayOfMonth}日"
private fun LocalDate.relativeLabel(today: LocalDate) = when (this) {
    today -> "今天"
    today.plusDays(1) -> "明天"
    else -> "${shortLabel()} ${taskDayNames[dayOfWeek.value - 1]}"
}

/**
 * 与旧版 StudyStore 共用 study_desk_v1 的 t:<len>:<sem>: 前缀，确保既有作业待办零丢失迁移至课表页。
 */
internal class ScheduleTaskStore(context: Context, semesterId: String) {
    private val prefs = context.applicationContext.getSharedPreferences("study_desk_v1", Context.MODE_PRIVATE)
    private val taskPrefix = "t:${semesterId.length}:$semesterId:"
    private val automatic = AcademicTaskStore(context, semesterId)
    val tasks = mutableStateMapOf<String, Assignment>()

    init { reload() }

    fun observeAutomatic() = automatic.observe(::reload)

    fun reload() {
        tasks.clear()
        prefs.all.forEach { (key, raw) ->
            if (key.startsWith(taskPrefix)) {
                runCatching {
                    val id = key.removePrefix(taskPrefix)
                    val json = JSONObject(raw.toString())
                    tasks[id] = Assignment(
                        id = id,
                        text = json.getString("text"),
                        course = json.getString("course"),
                        due = LocalDate.ofEpochDay(json.getLong("due")),
                        done = json.getBoolean("done"),
                        clock = json.optString("clock").takeIf(String::isNotEmpty)?.let(LocalTime::parse)
                    )
                }
            }
        }
        runCatching { automatic.visible() }.getOrDefault(emptyList()).forEach { item ->
            tasks[item.id] = Assignment(item.id, item.title, item.course, checkNotNull(item.day),
                item.done, item.clock, item.evidence)
        }
    }

    fun save(task: Assignment) {
        if (task.source != null) {
            automatic.saveUser(task.id, task.text, task.course, task.due, task.clock, task.done)
            reload()
            return
        }
        val json = JSONObject()
            .put("text", task.text)
            .put("course", task.course)
            .put("due", task.due.toEpochDay())
            .put("clock", task.clock?.toString())
            .put("done", task.done)
        prefs.edit().putString(taskPrefix + task.id, json.toString()).apply()
        tasks[task.id] = task
    }

    fun remove(task: Assignment) {
        if (task.source != null) {
            automatic.deleteUser(task.id)
            reload()
        } else {
            prefs.edit().remove(taskPrefix + task.id).apply()
            tasks.remove(task.id)
        }
    }
}

@Composable
internal fun ObserveScheduleTaskStore(store: ScheduleTaskStore) {
    DisposableEffect(store) {
        val unsubscribe = store.observeAutomatic()
        store.reload()
        onDispose { unsubscribe() }
    }
}

@Composable
internal fun ScheduleTasksDialog(
    store: ScheduleTaskStore,
    courseNames: List<String>,
    onOpenNoteById: (String) -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Assignment?>(null) }
    var removing by remember { mutableStateOf<Assignment?>(null) }
    var menuId by remember { mutableStateOf<String?>(null) }
    var writeFailed by remember { mutableStateOf(false) }
    fun manage(change: () -> Unit) {
        writeFailed = runCatching(change).isFailure
    }

    val sorted = store.tasks.values.sortedWith(
        compareBy<Assignment> { it.done }.thenBy { it.due }.thenBy { it.clock }.thenBy { it.text }
    )
    val visible = sorted.filter { showDone || !it.done }
    val doneCount = sorted.count { it.done }

    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "作业与考试待办",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        editing = Assignment(UUID.randomUUID().toString(), "", courseNames.firstOrNull().orEmpty(), today)
                    }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("添加")
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                if (doneCount > 0) {
                    TextButton(onClick = { showDone = !showDone }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                        Text(if (showDone) "隐藏已完成 ($doneCount)" else "查看已完成 ($doneCount)")
                    }
                }

                HorizontalDivider(color = cs.outlineVariant)
                if (writeFailed) {
                    Text("没能保存这次修改，请重试。", style = MaterialTheme.typography.bodySmall, color = cs.error)
                }
                Text("有原话和日期的作业提交、考试与报名会自动加入这里，不占课表格。",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)

                if (visible.isEmpty()) {
                    Text(
                        text = if (sorted.isEmpty()) "还没有待办。可以手动添加，也可以等下一份课堂记录处理完成。" else "当前待办已全部完成。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp)) {
                        items(visible, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editing = item }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.done,
                                    onCheckedChange = { done -> manage { store.save(item.copy(done = done)) } }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.text,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.Medium
                                    )
                                    val meta = listOf(
                                        when {
                                            item.done -> "已完成"
                                            item.due < today -> "已逾期 · ${item.due.shortLabel()}"
                                            else -> item.due.relativeLabel(today)
                                        },
                                        item.clock?.toString().orEmpty(),
                                        item.course,
                                        item.source?.let { "课堂识别 · ${it.kind.label}" }.orEmpty()
                                    ).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!item.done && item.due < today) cs.error else cs.onSurfaceVariant
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuId = item.id }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "管理待办")
                                    }
                                    DropdownMenu(expanded = menuId == item.id, onDismissRequest = { menuId = null }) {
                                        DropdownMenuItem(text = { Text("编辑") }, onClick = { menuId = null; editing = item })
                                        DropdownMenuItem(text = { Text(if (item.done) "恢复未完成" else "标记完成") },
                                            onClick = { menuId = null; manage { store.save(item.copy(done = !item.done)) } })
                                        DropdownMenuItem(text = { Text("删除", color = cs.error) },
                                            onClick = { menuId = null; removing = item })
                                    }
                                }
                            }
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }

    editing?.let { item ->
        val existing = item.id in store.tasks
        ScheduleTaskEditorDialog(
            item = item,
            courseNames = courseNames,
            existing = existing,
            onOpenNote = { noteId -> editing = null; onClose(); onOpenNoteById(noteId) },
            onClose = { editing = null },
            onSave = { saved ->
                manage { store.save(saved); editing = null }
            },
            onRemove = { editing = null; removing = item }
        )
    }

    removing?.let { item ->
        KeJiAlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("删除这条待办？", fontWeight = FontWeight.Bold) },
            text = { Text(if (item.source == null) item.text else item.text + "\n只删除待办，不修改原课堂记录。") },
            confirmButton = {
                TextButton(onClick = { manage { store.remove(item); removing = null } }) { Text("删除", color = cs.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun ScheduleTaskEditorDialog(
    item: Assignment,
    courseNames: List<String>,
    existing: Boolean,
    onOpenNote: (String) -> Unit,
    onClose: () -> Unit,
    onSave: (Assignment) -> Unit,
    onRemove: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var text by remember { mutableStateOf(item.text) }
    var course by remember { mutableStateOf(item.course) }
    var due by remember { mutableStateOf(item.due) }
    var expanded by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(item.clock) }

    KeJiAlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (existing) "编辑待办" else "添加作业/考试待办", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(120) },
                    label = { Text("内容") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(KeJiRadius.Card)
                )
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Text(course.ifBlank { "不关联具体课程" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text("不关联具体课程") },
                            onClick = { course = ""; expanded = false }
                        )
                        courseNames.distinct().forEach { name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = { course = name; expanded = false }
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> due = LocalDate.of(y, m + 1, d) },
                            due.year, due.monthValue - 1, due.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("日期：$due (${taskDayNames[due.dayOfWeek.value - 1]})")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val selected = clock ?: LocalTime.of(12, 0)
                        TimePickerDialog(context, { _, hour, minute -> clock = LocalTime.of(hour, minute) },
                            selected.hour, selected.minute, true).show()
                    }, modifier = Modifier.weight(1f)) {
                        Text(clock?.let { "时间：$it" } ?: "添加时间（可选）")
                    }
                    if (clock != null) TextButton(onClick = { clock = null }) { Text("清除") }
                }
                item.source?.let { evidence ->
                    val minute = evidence.timeSec / 60
                    val second = (evidence.timeSec % 60).toString().padStart(2, '0')
                    HorizontalDivider()
                    val marker = if (evidence.timeSec > 0) " / $minute:$second" else ""
                    Text("课堂原话 · ${evidence.lessonDay}$marker", style = MaterialTheme.typography.labelMedium)
                    Text(evidence.transcript, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onOpenNote(evidence.noteId) }) { Text("打开对应课堂记录") }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = text.trim().isNotEmpty(),
                onClick = { onSave(item.copy(text = text.trim(), course = course, due = due, clock = clock)) },
                shape = RoundedCornerShape(KeJiRadius.Control)
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (existing) {
                    TextButton(onClick = onRemove, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("删除", color = cs.error) }
                }
                TextButton(onClick = onClose, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        }
    )
}
