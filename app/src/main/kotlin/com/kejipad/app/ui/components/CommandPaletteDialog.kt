package com.kejipad.app.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.ui.theme.KeJiRadius

internal data class PaletteEntry(
    val id: String,
    val category: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: String = "",
    val onExecute: () -> Unit
)

@Composable
fun CommandPaletteDialog(
    courses: List<CourseItem>,
    notes: List<ClassNote>,
    studyQuestions: List<StudyBankQuestion>,
    isRecording: Boolean,
    onDismiss: () -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenCourseNotes: (String) -> Unit,
    onOpenStudyQuestion: (courseName: String, noteId: String, questionId: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    var query by remember { mutableStateOf("") }
    var selectedIdx by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val activeNotes = remember(notes) {
        notes.filter { it.deletedAtMillis == 0L }.sortedByDescending { it.createdAtText }
    }
    val allEntries = remember(courses, activeNotes, studyQuestions, isRecording) {
        val list = mutableListOf<PaletteEntry>()
        list += PaletteEntry(
            id = "nav:5",
            category = "快速跳转",
            title = "学习台（刷题与巩固）",
            subtitle = "切换至学习工作台",
            icon = Icons.Default.Home,
            badge = "Tab",
            onExecute = { onNavigateTab(5) }
        )
        list += PaletteEntry(
            id = "nav:0",
            category = "快速跳转",
            title = "周课表",
            subtitle = "查看本周课程与此刻时间线",
            icon = Icons.Default.CalendarMonth,
            badge = "Tab",
            onExecute = { onNavigateTab(0) }
        )
        list += PaletteEntry(
            id = "nav:1",
            category = "快速跳转",
            title = "个人知识库",
            subtitle = "检索课堂记录、课程讲义与原文回放",
            icon = Icons.AutoMirrored.Filled.MenuBook,
            badge = "Tab",
            onExecute = { onNavigateTab(1) }
        )
        list += PaletteEntry(
            id = "nav:2",
            category = "快速跳转",
            title = if (isRecording) "回到录音台（正在专注记录）" else "打开录音台",
            subtitle = "实时转写、板书抓拍与重点标记",
            icon = Icons.Default.Mic,
            badge = if (isRecording) "进行中" else "Tab",
            onExecute = { onNavigateTab(2) }
        )
        list += PaletteEntry(
            id = "nav:3",
            category = "快速跳转",
            title = "文件库",
            subtitle = "管理导出讲义、录音与资料包",
            icon = Icons.Default.FolderOpen,
            badge = "Tab",
            onExecute = { onNavigateTab(3) }
        )
        list += PaletteEntry(
            id = "nav:4",
            category = "快速跳转",
            title = "设置与 Prompt 工作台",
            subtitle = "配置大模型、离线语音与学习参数",
            icon = Icons.Default.Settings,
            badge = "Tab",
            onExecute = { onNavigateTab(4) }
        )

        val courseNames = (courses.map { it.name } + activeNotes.map { it.courseName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        courseNames.forEach { courseName ->
            val noteCount = activeNotes.count { it.courseName == courseName }
            list += PaletteEntry(
                id = "course:$courseName",
                category = "课程",
                title = courseName,
                subtitle = if (noteCount > 0) "共 $noteCount 篇课堂笔记 · 进入知识库筛选" else "查看课程笔记",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                badge = "课程",
                onExecute = { onOpenCourseNotes(courseName) }
            )
        }

        activeNotes.forEach { note ->
            list += PaletteEntry(
                id = "note:${note.id}",
                category = "课堂笔记",
                title = note.title.ifBlank { note.courseName },
                subtitle = "${note.courseName} · ${note.createdAtText}",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                badge = "笔记",
                onExecute = { onOpenNote(note.id) }
            )
        }

        studyQuestions
            .filter { !it.archived }
            .distinctBy { "${it.noteId}:${it.conceptName}:${it.questionType}" }
            .forEach { q ->
                list += PaletteEntry(
                    id = "study:${q.id}",
                    category = "题库考点",
                    title = q.conceptName,
                    subtitle = "${q.courseName} · ${q.questionType.label}",
                    icon = Icons.Default.AutoAwesome,
                    badge = q.questionType.label,
                    onExecute = { onOpenStudyQuestion(q.courseName, q.noteId, q.id) }
                )
            }

        list
    }

    val filtered = remember(allEntries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            allEntries.take(24)
        } else {
            val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
            allEntries.filter { item ->
                val hay = "${item.title} ${item.subtitle} ${item.category} ${item.badge}".lowercase()
                tokens.all { hay.contains(it) }
            }.take(30)
        }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isEmpty()) {
            selectedIdx = 0
        } else if (selectedIdx >= filtered.size) {
            selectedIdx = 0
        }
    }

    LaunchedEffect(selectedIdx) {
        if (selectedIdx in filtered.indices) {
            runCatching { listState.animateScrollToItem(selectedIdx) }
        }
    }

    fun triggerSelected() {
        val item = filtered.getOrNull(selectedIdx) ?: return
        haptics.confirm()
        onDismiss()
        item.onExecute()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_ESCAPE -> {
                            onDismiss()
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (filtered.isNotEmpty()) {
                                selectedIdx = (selectedIdx + 1) % filtered.size
                                haptics.tick()
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                            if (filtered.isNotEmpty()) {
                                selectedIdx = (selectedIdx - 1 + filtered.size) % filtered.size
                                haptics.tick()
                            }
                            true
                        }
                        AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            triggerSelected()
                            true
                        }
                        else -> false
                    }
                },
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "输入课程名、笔记标题、考点或功能名称…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                selectedIdx = 0
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                            cursorBrush = SolidColor(cs.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    KeJiStatusTag("Esc 关闭", KeJiStatusTone.NEUTRAL)
                    androidx.compose.material3.IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = cs.outlineVariant)

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "没有找到匹配「$query」的课程、笔记或考点",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .padding(vertical = 6.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                            val isSelected = idx == selectedIdx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(KeJiRadius.Control))
                                    .background(
                                        if (isSelected) cs.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        haptics.confirm()
                                        onDismiss()
                                        item.onExecute()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) cs.primary else cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.badge.isNotBlank()) {
                                    KeJiStatusTag(
                                        text = item.badge,
                                        tone = if (isSelected) KeJiStatusTone.PRIMARY else KeJiStatusTone.NEUTRAL
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cs.background.copy(alpha = 0.6f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "↑↓ 选择 · Enter 直达 · 支持多关键词空格匹配",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Ctrl+K",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = cs.primary
                    )
                }
            }
        }
    }
}
