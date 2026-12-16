package com.kejipad.app.ui

import com.kejipad.app.ui.components.KeJiAlertDialog
import android.app.DatePickerDialog
import android.content.Context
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
import org.json.JSONObject
import java.time.LocalDate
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
    val tasks = mutableStateMapOf<String, Assignment>()

    init {
        reload()
    }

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
                        done = json.getBoolean("done")
                    )
                }
            }
        }
    }

    fun save(task: Assignment) {
        val json = JSONObject()
            .put("text", task.text)
            .put("course", task.course)
            .put("due", task.due.toEpochDay())
            .put("done", task.done)
        prefs.edit().putString(taskPrefix + task.id, json.toString()).apply()
        tasks[task.id] = task
    }

    fun remove(task: Assignment) {
        prefs.edit().remove(taskPrefix + task.id).apply()
        tasks.remove(task.id)
    }
}

@Composable
internal fun ScheduleTasksDialog(
    store: ScheduleTaskStore,
    courseNames: List<String>,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Assignment?>(null) }

    val sorted = store.tasks.values.sortedWith(
        compareBy<Assignment> { it.done }.thenBy { it.due }.thenBy { it.text }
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

                if (visible.isEmpty()) {
                    Text(
                        text = if (sorted.isEmpty()) "记下作业截止日、实验汇报或考试时间，按日期自动排序。" else "当前待办已全部完成。",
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
                                    onCheckedChange = { store.save(item.copy(done = it)) }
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
                                        item.course
                                    ).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!item.done && item.due < today) cs.error else cs.onSurfaceVariant
                                    )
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
            onClose = { editing = null },
            onSave = { saved ->
                store.save(saved)
                editing = null
            },
            onRemove = {
                store.remove(item)
                editing = null
            }
        )
    }
}

@Composable
private fun ScheduleTaskEditorDialog(
    item: Assignment,
    courseNames: List<String>,
    existing: Boolean,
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
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        KeJiAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这条待办？", fontWeight = FontWeight.Bold) },
            text = { Text(item.text) },
            confirmButton = {
                TextButton(onClick = onRemove, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("删除", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    KeJiAlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (existing) "编辑待办" else "添加作业/考试待办", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Text("截止日期：${due.shortLabel()} (${taskDayNames[due.dayOfWeek.value - 1]})")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = text.trim().isNotEmpty(),
                onClick = { onSave(item.copy(text = text.trim(), course = course, due = due)) },
                shape = RoundedCornerShape(KeJiRadius.Control)
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (existing) {
                    TextButton(onClick = { confirmDelete = true }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("删除", color = cs.error) }
                }
                TextButton(onClick = onClose, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        }
    )
}
