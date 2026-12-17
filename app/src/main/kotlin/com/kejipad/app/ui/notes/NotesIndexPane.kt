package com.kejipad.app.ui.notes

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.kejipad.app.ui.theme.courseAccentColor
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.onTint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.SemesterData
import com.kejipad.app.ui.theme.KeJiRadius

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun NotesIndexPane(
    modifier: Modifier = Modifier,
    scopedEntries: List<KnowledgeNoteEntry>,
    filteredEntries: List<KnowledgeNoteEntry>,
    semesters: List<SemesterData>,
    activeSemester: SemesterData,
    selectedSemesterFilterId: String,
    filterCourse: String,
    searchQuery: String,
    currentNoteId: String?,
    period: com.kejipad.app.ui.LectureRange,
    onPeriod: (com.kejipad.app.ui.LectureRange) -> Unit,
    newest: Boolean,
    onSort: () -> Unit,
    audioExistsMap: Map<String, Boolean>,
    pendingJobs: List<PendingTranscriptionJob>,
    hasTrashEntries: Boolean,
    trashCount: Int = 0,
    studyNoteIds: Set<String> = emptySet(),
    isWide: Boolean,
    onOpenRecycleBin: () -> Unit,
    onOpenRestoreBackup: () -> Unit,
    onBackupAll: () -> Unit,
    onOpenManualDialog: () -> Unit,
    onSelectSemester: (String) -> Unit,
    onOpenMergeDialog: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCourseFilter: (String) -> Unit,
    onToggleJointStudy: (Set<String>) -> Unit,
    onSelectNote: (String, Boolean) -> Unit,
    onSelectNoteWithHit: (String, NoteSearchHit, Boolean) -> Unit = { id, _, show -> onSelectNote(id, show) },
    onClearAllFiltersForSearch: () -> Unit = {},
    onSearchFocusChanged: (Boolean) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val tasks = rememberLectureTasks()
    var selection by remember { mutableStateOf(emptySet<String>()) }
    val visible = filteredEntries.map { it.note.id }.toSet()
    val picked = selection.intersect(visible)
    var showBatch by remember { mutableStateOf(false) }
    var docs by remember { mutableStateOf(true) }
    var bank by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(visible) { selection = selection.intersect(visible) }
    androidx.activity.compose.BackHandler(picked.isNotEmpty() && !showBatch) { selection = emptySet() }
    if (showBatch && picked.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatch = false },
            title = { Text("批量处理 · ${picked.size} 讲") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("同步整理" to "更新课程讲义和课堂记录", "生成习题库" to "保留星标、归档及匹配的复习进度")
                        .forEachIndexed { index, (title, description) ->
                            val checked = if (index == 0) docs else bank
                            Row(
                                Modifier.fillMaxWidth().toggleable(checked) { if (index == 0) docs = it else bank = it }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Checkbox(checked, null)
                                Column {
                                    Text(title, style = MaterialTheme.typography.titleSmall)
                                    Text(description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    if (picked.any { it in tasks.busy }) Text("自动跳过 ${picked.count { it in tasks.busy }} 讲进行中的任务。",style=MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("将使用当前模型并覆盖所选内容。两项都选时，逐讲先整理再命题。失败自动重试两次，仍失败则保留原内容。",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                val available = picked - tasks.busy
                Button(enabled = (docs || bank) && available.isNotEmpty(), onClick = {
                    NoteBatchWorker.enqueue(context, available.toList(), docs, bank)
                    selection = emptySet()
                    showBatch = false
                }) { Text(if (available.isEmpty()) "任务进行中" else "开始处理 ${available.size} 讲") }
            },
            dismissButton = { TextButton(onClick = { showBatch = false }) { Text("取消") } }
        )
    }
    var showSemesterMenu by remember { mutableStateOf(false) }
    var showManageMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Container),
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 单行精简顶栏：知识库 + 学期微胶囊 + 篇数 + [+] + [⋯ 库管理]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "知识库",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val effectiveSemId = selectedSemesterFilterId.ifBlank { activeSemester.id }
                    val currentSemLabel = if (effectiveSemId == "ALL") {
                        "全部学期"
                    } else {
                        val sem = semesters.firstOrNull { it.id == effectiveSemId } ?: activeSemester
                        sem.name
                    }
                    Box {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
                            modifier = Modifier.clickable { showSemesterMenu = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = currentSemLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "切换学期",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showSemesterMenu,
                            onDismissRequest = { showSemesterMenu = false }
                        ) {
                            semesters.forEach { sem ->
                                DropdownMenuItem(
                                    text = {
                                        Text(if (sem.id == activeSemester.id) "${sem.name}（当前学期）" else sem.name)
                                    },
                                    onClick = {
                                        onSelectSemester(sem.id)
                                        showSemesterMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("全部学期") },
                                onClick = {
                                    onSelectSemester("ALL")
                                    showSemesterMenu = false
                                }
                            )
                        }
                    }
                    Text(
                        text = "${filteredEntries.size}篇",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenManualDialog, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "贴入文稿新建笔记",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box {
                        IconButton(onClick = { showManageMenu = true }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Default.MoreHoriz,
                                contentDescription = "知识库管理",
                                tint = if (hasTrashEntries) keJiColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showManageMenu,
                            onDismissRequest = { showManageMenu = false }
                        ) {
                            if (scopedEntries.size >= 2) {
                                DropdownMenuItem(
                                    text = { Text("合并同课分段") },
                                    leadingIcon = { Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        showManageMenu = false
                                        onOpenMergeDialog()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("导出全库备份 (.json)") },
                                leadingIcon = { Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showManageMenu = false
                                    onBackupAll()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("从备份 JSON 恢复") },
                                leadingIcon = { Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showManageMenu = false
                                    onOpenRestoreBackup()
                                }
                            )
                            HorizontalDivider()
                            val effTrashLabel = when {
                                trashCount > 0 -> "回收站 ($trashCount)"
                                hasTrashEntries -> "回收站 (有待清理)"
                                else -> "回收站"
                            }
                            DropdownMenuItem(
                                text = { Text(effTrashLabel) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                        tint = if (hasTrashEntries || trashCount > 0) keJiColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showManageMenu = false
                                    onOpenRecycleBin()
                                }
                            )
                        }
                    }
                }

                var searchFocused by remember { mutableStateOf(false) }
                val searchStroke by androidx.compose.animation.animateColorAsState(
                    if (searchFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    tween(145), label = "searchFocus")
                // 36dp 扁平紧凑搜索槽（支持一键清除）
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, searchStroke),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "搜索课程、考点、关键词…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { searchFocused = it.isFocused; onSearchFocusChanged(it.isFocused) }
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清除搜索",
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .clickable { onSearchQueryChange("") },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box {
                        androidx.compose.material3.FilterChip(filterCourse!="全部",{menu=true},{
                            Text((if(filterCourse=="全部") "全部科目" else filterCourse.take(7))+" ▾")
                        })
                        DropdownMenu(menu,{menu=false}) {
                            (listOf("全部")+scopedEntries.map { it.note.courseName }.distinct()).forEach { name ->
                                DropdownMenuItem({Text(name)}, {onSelectCourseFilter(name);menu=false})
                            }
                        }
                    }
                    com.kejipad.app.ui.DateScope(period,onPeriod)
                    TextButton(onClick=onSort){Text(if(newest) "最新 ↓" else "最早 ↑")}
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (picked.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Default.Close, "取消多选") }
                    Text("已选 ${picked.size}", Modifier.padding(end=4.dp), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { selection = if (picked == visible) emptySet() else visible }) {
                        Text(if (picked == visible) "清空" else "全选")
                    }
                    TextButton(onClick={onToggleJointStudy(picked);selection=emptySet()}) { Text("联合学习") }
                    Button(enabled = (picked - tasks.busy).isNotEmpty(), onClick = { showBatch = true }) {
                        Text(if ((picked - tasks.busy).isEmpty()) "处理中" else "批量处理")
                    }
                }
            }
            Box(Modifier.padding(horizontal=12.dp)) { TaskHistory(tasks) }
            if (filteredEntries.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "未找到匹配的知识点笔记",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val hasNarrowFilter = selectedSemesterFilterId != "ALL" ||
                            filterCourse != "全部" ||
                            period.from != null ||
                            period.weeks != null
                        if (searchQuery.isNotBlank() && hasNarrowFilter) {
                            TextButton(onClick = onClearAllFiltersForSearch) {
                                Text("在全部学期和时间里找")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(filteredEntries, key = { _,item -> item.note.id }) { index,entry ->
                        val note = entry.note
                        val day = note.createdAtText.take(10)
                        val previous = filteredEntries.getOrNull(index-1)
                        if(previous?.note?.createdAtText?.take(10)!=day) {
                            Text(day,Modifier.padding(start=14.dp,top=10.dp,bottom=4.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val active = if (picked.isEmpty()) note.id == currentNoteId else note.id in picked
                        val audioExists = audioExistsMap[note.id] == true
                        val hasPendingJob = pendingJobs.any { it.noteId == note.id && it.state != "FAILED" }
                        val hasStudyQuestions = note.id in studyNoteIds
                        val slideCount = note.attachments.size
                        val courseDotColor = courseAccentColor(note.courseName.hashCode())
                        val searchHit = remember(searchQuery, note.id, note.summaryMarkdown.length, note.lectureRecordMarkdown.length, note.transcript.size) {
                            if (searchQuery.isNotBlank()) findNoteSearchHit(note, searchQuery) else null
                        }

                        val selectionProgress = animateFloatAsState(
                            targetValue = if (active) 1f else 0f,
                            animationSpec = tween(180),
                            label = "noteSelection"
                        )
                        val selectedBackground = MaterialTheme.colorScheme.primaryContainer
                        val selectedAccent = MaterialTheme.colorScheme.primary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .drawBehind {
                                    val fraction = selectionProgress.value
                                    if (fraction > 0f) drawRect(selectedBackground, alpha = .36f * fraction)
                                }
                                .combinedClickable(
                                    onLongClickLabel = "多选课堂",
                                    onLongClick = { selection = picked + note.id },
                                    onClick = {
                                        if (picked.isEmpty()) {
                                            if (searchHit != null) onSelectNoteWithHit(note.id, searchHit, !isWide)
                                            else onSelectNote(note.id, !isWide)
                                        } else {
                                            selection = if (active) picked - note.id else picked + note.id
                                        }
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (picked.isNotEmpty()) {
                                Checkbox(active, null)
                            } else {
                                Canvas(Modifier.size(width = 6.dp, height = 30.dp)) {
                                    val fraction = selectionProgress.value
                                    val width = size.width * (1f - .5f * fraction)
                                    val height = size.width + (size.height - size.width) * fraction
                                    drawRoundRect(
                                        color = lerp(courseDotColor, selectedAccent, fraction),
                                        topLeft = Offset((size.width - width) / 2, (size.height - height) / 2),
                                        size = Size(width, height),
                                        cornerRadius = CornerRadius(width / 2)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                tasks.latest[note.id]?.let { task ->
                                    Text(task.short, color = if (task.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = if (searchHit != null) 1 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (searchHit != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = searchHit.sourceLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = searchHit.snippet,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${note.courseName} · ${note.createdAtText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasPendingJob) {
                                            Text(
                                                text = "处理中",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = keJiColors.warning.onTint(0.12f)
                                            )
                                        } else {
                                            if (audioExists) {
                                                val mins = (note.durationSec / 60).coerceAtLeast(1)
                                                Text(
                                                    text = "🎙${mins}m",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (slideCount > 0) {
                                                Text(
                                                    text = "🖼$slideCount",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (hasStudyQuestions) {
                                                val questionInk = keJiColors.success.onTint(0.12f)
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(KeJiAiGlyphs.Practice, null, Modifier.size(12.dp), tint = questionInk)
                                                    Text("题", style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold, color = questionInk)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}
