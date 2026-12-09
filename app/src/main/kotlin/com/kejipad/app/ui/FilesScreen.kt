package com.kejipad.app.ui

import android.media.MediaPlayer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.StoredFileItem
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.ui.components.KeJiEmptyState
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesScreen(
    onOpenNote: () -> Unit,
    isActiveTab: Boolean = true
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val semesters by AppRepository.semesters.collectAsState()
    val settings by AppRepository.settings.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(true) }
    val linkedNoteMap = remember(semesters) {
        semesters.flatMap { it.notes }
            .filter { it.audioPath.isNotBlank() }
            .associate { it.audioPath to it.id }
    }
    val allCourses = remember(semesters) {
        semesters.flatMap { it.courses }
    }
    // 在 Dispatchers.IO 异步扫描全量课程文档目录，避免文件多时阻塞主线程
    val allFiles by produceState(
        initialValue = emptyList<StoredFileItem>(),
        key1 = refreshTick,
        key2 = linkedNoteMap
    ) {
        isScanning = true
        value = withContext(Dispatchers.IO) {
            CourseStorageManager.scanAllFiles(context, linkedNoteMap)
        }
        isScanning = false
    }

    var selectedFolder by rememberSaveable { mutableStateOf("全部文件") }
    var fileSearchQuery by rememberSaveable { mutableStateOf("") }
    var fileTypeFilter by rememberSaveable { mutableStateOf("all") } // all / audio / doc
    var mobileShowFiles by rememberSaveable { mutableStateOf(false) }
    val typeFilteredAllFiles = remember(allFiles, fileTypeFilter) {
        when (fileTypeFilter) {
            "audio" -> allFiles.filter { it.isAudio }
            "doc" -> allFiles.filter { !it.isAudio }
            else -> allFiles
        }
    }
    val folderGroups = remember(typeFilteredAllFiles) {
        typeFilteredAllFiles.groupBy { "${it.semesterName} / ${it.courseName}" }
    }
    val shownFiles = remember(typeFilteredAllFiles, selectedFolder, fileSearchQuery) {
        val folderFiltered = if (selectedFolder == "全部文件") typeFilteredAllFiles
        else typeFilteredAllFiles.filter { "${it.semesterName} / ${it.courseName}" == selectedFolder }
        val q = fileSearchQuery.trim().lowercase(Locale.getDefault())
        if (q.isBlank()) folderFiltered
        else folderFiltered.filter {
            it.file.name.lowercase(Locale.getDefault()).contains(q) ||
                it.courseName.lowercase(Locale.getDefault()).contains(q)
        }
    }

    var playingPath by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var renameTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var summarizeTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var processingPath by remember { mutableStateOf("") }

    val courseNameCandidates = remember(allCourses) {
        allCourses.map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
    }

    fun launchAiSummarizeForFile(item: StoredFileItem, chosenCourseName: String, moveToCourseFolder: Boolean) {
        scope.launch {
            var activeFile = item.file
            val effectiveCourse = chosenCourseName.trim().ifBlank { item.courseName }
            if (moveToCourseFolder && effectiveCourse != item.courseName) {
                val oldPath = activeFile.absolutePath
                val newBase = if (activeFile.nameWithoutExtension.contains(item.courseName)) {
                    activeFile.nameWithoutExtension.replace(item.courseName, effectiveCourse)
                } else {
                    activeFile.nameWithoutExtension
                }
                CourseStorageManager.renameOrMoveFile(
                    context = context,
                    sourceFile = activeFile,
                    semesterName = item.semesterName,
                    targetCourseName = effectiveCourse,
                    newBaseName = newBase
                ).onSuccess { moved ->
                    activeFile = moved
                    AppRepository.updateNoteAudioPath(context, oldPath, moved.absolutePath, effectiveCourse)
                    refreshTick++
                }
            }
            processingPath = activeFile.absolutePath
            val kw = allCourses.find { it.name == effectiveCourse }?.keywords.orEmpty()
            val asr = DeepSeekAndAsrClient.transcribeAudio(activeFile, settings, kw)
            if (asr.isFailure) {
                processingPath = ""
                snackbarHostState.showSnackbar("转写失败：${asr.exceptionOrNull()?.message}")
                return@launch
            }
            val segs = asr.getOrDefault(emptyList())
            val rawTxt = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segs)
            val existingNote = item.linkedNoteId?.let { id ->
                semesters.flatMap { it.notes }.find { it.id == id }
            }
            val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(existingNote?.attachments.orEmpty())
            val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                courseName = effectiveCourse,
                keywords = kw,
                transcriptText = rawTxt,
                bookmarks = existingNote?.anchors.orEmpty(),
                settings = settings,
                ocrNotesBlock = ocrBlock
            )
            processingPath = ""
            val sum = dual.summaryResult
            val rec = dual.recordResult
            val md = sum.getOrElse { "转写文本：\n$rawTxt\n\n（背诵提纲失败：${it.message}）" }
            val recMd = rec.getOrElse { existingNote?.lectureRecordMarkdown.orEmpty() }
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            val note = (existingNote ?: ClassNote(
                id = item.linkedNoteId ?: "n_${UUID.randomUUID().toString().take(8)}",
                courseName = effectiveCourse,
                title = activeFile.nameWithoutExtension,
                createdAtText = dateFmt.format(Date(activeFile.lastModified())),
                room = "文件库导入",
                audioPath = activeFile.absolutePath,
                durationSec = 1200,
                sizeMb = CourseStorageManager.formatSize(activeFile.length())
            )).copy(
                courseName = effectiveCourse,
                title = if (existingNote != null && effectiveCourse != existingNote.courseName && existingNote.title.contains(existingNote.courseName)) {
                    existingNote.title.replace(existingNote.courseName, effectiveCourse)
                } else {
                    existingNote?.title ?: activeFile.nameWithoutExtension
                },
                audioPath = activeFile.absolutePath,
                status = when {
                    sum.isSuccess && rec.isSuccess -> "双文档已总结"
                    sum.isSuccess -> "背诵提纲已总结"
                    rec.isSuccess -> "课堂记录已总结"
                    else -> "ASR 已转写"
                },
                metricsText = "文件库按《$effectiveCourse》双文档生成完成",
                summaryMarkdown = md,
                lectureRecordMarkdown = recMd,
                transcript = segs.ifEmpty { listOf(TranscriptSegment(0, rawTxt)) }
            )
            AppRepository.addOrUpdateNoteInSemester(context, item.semesterName, note)
            refreshTick++
            Toast.makeText(context, "已按《$effectiveCourse》生成并保存课堂笔记", Toast.LENGTH_SHORT).show()
            onOpenNote()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    fun togglePreviewAudio(item: StoredFileItem) {
        val path = item.file.absolutePath
        if (playingPath == path) {
            runCatching { player?.release() }
            player = null
            playingPath = ""
            return
        }
        runCatching {
            runCatching { player?.release() }
            player = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener { mp ->
                    playingPath = ""
                    runCatching { mp.release() }
                    player = null
                }
                setOnErrorListener { mp, _, _ ->
                    playingPath = ""
                    runCatching { mp.release() }
                    player = null
                    Toast.makeText(context, "音频播放失败或文件已损坏", Toast.LENGTH_SHORT).show()
                    true
                }
                prepare()
                start()
            }
            playingPath = path
        }.onFailure { err ->
            runCatching { player?.release() }
            player = null
            playingPath = ""
            Toast.makeText(context, "播放失败：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { scaffoldPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
        val isWide = maxWidth >= 720.dp
        if (isActiveTab && !isWide && mobileShowFiles) {
            BackHandler { mobileShowFiles = false }
        }
        val showFolderPane = isWide || !mobileShowFiles
        val showFilesPane = isWide || mobileShowFiles

        Row(modifier = Modifier.fillMaxSize()) {
            // 左侧文件夹目录树
            if (showFolderPane) {
                Surface(
                    modifier = Modifier
                        .let { if (isWide) it.width(280.dp) else it.fillMaxWidth() }
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("本地文件库", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("学期 / 课程层级目录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新文件")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("all" to "全部", "doc" to "笔记", "audio" to "录音").forEach { (key, label) ->
                                    val selected = fileTypeFilter == key
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { fileTypeFilter = key }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FolderTreeRow(
                                title = "全部文件",
                                subtitle = "${typeFilteredAllFiles.size} 个文件 · ${CourseStorageManager.formatSize(typeFilteredAllFiles.sumOf { it.sizeBytes })}",
                                selected = selectedFolder == "全部文件",
                                onClick = {
                                    selectedFolder = "全部文件"
                                    if (!isWide) mobileShowFiles = true
                                }
                            )
                            folderGroups.forEach { (folderKey, list) ->
                                FolderTreeRow(
                                    title = folderKey,
                                    subtitle = "${list.size} 项 · ${CourseStorageManager.formatSize(list.sumOf { it.sizeBytes })}",
                                    selected = selectedFolder == folderKey,
                                    onClick = {
                                        selectedFolder = folderKey
                                        if (!isWide) mobileShowFiles = true
                                    }
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(10.dp).fillMaxWidth()
                        ) {
                            Text(
                                text = "平板「文件管理 → 文档 → 课记Pad」内可直接查看同步后的录音与笔记。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // 右侧文件列表
            if (showFilesPane) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isWide) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { mobileShowFiles = false }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("返回目录")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedFolder, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "共 ${shownFiles.size} 个本地文件（支持试听、分享、重命名与补跑 AI 总结）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = { refreshTick++ }, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重新扫描")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = fileSearchQuery,
                            onValueChange = { fileSearchQuery = it },
                            placeholder = { Text("搜索文件名或课程名...", style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = if (fileSearchQuery.isNotBlank()) {
                                {
                                    IconButton(onClick = { fileSearchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isScanning && allFiles.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("正在扫描本地课程文件...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else if (shownFiles.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Container),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                                KeJiEmptyState(
                                    icon = Icons.Default.Folder,
                                    title = "当前目录下暂无文件",
                                    description = "开始录制一节课或导出任意 AI 笔记后，会自动按「课记Pad/学期/课程/」整理到这里。"
                                )
                            }
                        }
                    } else {
                        val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Container),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                itemsIndexed(shownFiles, key = { _, it -> it.file.absolutePath }) { idx, item ->
                                    val isPlaying = playingPath == item.file.absolutePath
                                    val isProcessing = processingPath == item.file.absolutePath
                                    val rowBg = when {
                                        isPlaying || isProcessing -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                    Column(modifier = Modifier.fillMaxWidth().background(rowBg)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            val typeAccent = if (item.isAudio) MaterialTheme.colorScheme.primary else SuccessGreen
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = typeAccent.copy(alpha = 0.11f),
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (item.isAudio) Icons.Default.AudioFile else Icons.Default.Description,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(19.dp),
                                                        tint = typeAccent
                                                    )
                                                }
                                            }

                                            val extLabel = item.file.extension.uppercase(Locale.getDefault()).ifBlank { if (item.isAudio) "AUDIO" else "DOC" }
                                            val cleanTitle = item.file.name
                                                .removePrefix("${item.courseName}_")
                                                .ifBlank { item.file.name }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = cleanTitle,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    when {
                                                        isProcessing -> KeJiStatusTag("总结中", KeJiStatusTone.PRIMARY)
                                                        isPlaying -> KeJiStatusTag("播放中", KeJiStatusTone.PRIMARY)
                                                        !item.linkedNoteId.isNullOrBlank() -> KeJiStatusTag("已关联笔记", KeJiStatusTone.SUCCESS)
                                                        item.isAudio -> KeJiStatusTag("未整理", KeJiStatusTone.NEUTRAL)
                                                    }
                                                }
                                                Text(
                                                    text = "$extLabel · ${item.courseName} · ${CourseStorageManager.formatSize(item.sizeBytes)} · ${dateFmt.format(Date(item.lastModified))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            var menuExpanded by remember(item.file.absolutePath) { mutableStateOf(false) }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (item.isAudio) {
                                                    OutlinedButton(
                                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    onClick = { togglePreviewAudio(item) }
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (isPlaying) "暂停" else "试听", style = MaterialTheme.typography.labelMedium)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    onClick = {
                                                        val mime = CourseStorageManager.guessMimeType(item.file)
                                                        CourseStorageManager.syncToPublicDocuments(context, item.file, item.semesterName, item.courseName, mime)
                                                        CourseStorageManager.shareFile(context, item.file, mime)
                                                    }
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("分享", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }

                                            Box {
                                                IconButton(onClick = { menuExpanded = true }) {
                                                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                                                }
                                                DropdownMenu(
                                                    expanded = menuExpanded,
                                                    onDismissRequest = { menuExpanded = false }
                                                ) {
                                                    if (item.isAudio) {
                                                        DropdownMenuItem(
                                                            text = { Text(if (isProcessing) "处理中..." else "补跑 AI 总结") },
                                                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                            enabled = !isProcessing,
                                                            onClick = {
                                                                menuExpanded = false
                                                                summarizeTarget = item
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("改名 / 改课程") },
                                                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            menuExpanded = false
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            renameTarget = item
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("分享导出") },
                                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            menuExpanded = false
                                                            val mime = CourseStorageManager.guessMimeType(item.file)
                                                            CourseStorageManager.syncToPublicDocuments(context, item.file, item.semesterName, item.courseName, mime)
                                                            CourseStorageManager.shareFile(context, item.file, mime)
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("删除文件", color = MaterialTheme.colorScheme.error) },
                                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            menuExpanded = false
                                                            deleteTarget = item
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (idx < shownFiles.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.padding(start = 66.dp)
                                        )
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    summarizeTarget?.let { target ->
        var chosenCourse by remember(target) { mutableStateOf(target.courseName) }
        var syncFolderMove by remember(target) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { summarizeTarget = null },
            title = { Text("确认课程归属并 AI 总结", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "文件：${target.file.name}\n如果录错了课，直接点选下方正确课程名再总结，AI 会按正确课程与术语词表整理提纲。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = chosenCourse,
                        onValueChange = { chosenCourse = it },
                        label = { Text("目标课程名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (courseNameCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseNameCandidates.take(12).forEach { cname ->
                                val selected = chosenCourse.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable { chosenCourse = cname }
                                ) {
                                    Text(
                                        text = cname,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (chosenCourse.trim() != target.courseName) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { syncFolderMove = !syncFolderMove }
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = syncFolderMove,
                                onCheckedChange = { syncFolderMove = it }
                            )
                            Text("同时将音频移动并归档到「${chosenCourse.trim()}」目录", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val c = chosenCourse.trim().ifBlank { target.courseName }
                    summarizeTarget = null
                    launchAiSummarizeForFile(target, c, moveToCourseFolder = syncFolderMove)
                }) { Text("开始转写与总结") }
            },
            dismissButton = {
                TextButton(onClick = { summarizeTarget = null }) { Text("取消") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.file.nameWithoutExtension) }
        var targetCourse by remember(target) { mutableStateOf(target.courseName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名与调整归属课程", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("新文件名（自动保留 .${target.file.extension} 后缀）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetCourse,
                        onValueChange = { targetCourse = it },
                        label = { Text("归属课程文件夹（录错课时直接改课）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (courseNameCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseNameCandidates.take(12).forEach { cname ->
                                val selected = targetCourse.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        val prev = targetCourse.trim()
                                        targetCourse = cname
                                        if (prev.isNotBlank() && newName.contains(prev)) {
                                            newName = newName.replace(prev, cname)
                                        }
                                    }
                                ) {
                                    Text(
                                        text = cname,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanCourse = targetCourse.trim().ifBlank { target.courseName }
                    val oldPath = target.file.absolutePath
                    if (playingPath == oldPath) {
                        runCatching { player?.release() }
                        player = null
                        playingPath = ""
                    }
                    CourseStorageManager.renameOrMoveFile(
                        context = context,
                        sourceFile = target.file,
                        semesterName = target.semesterName,
                        targetCourseName = cleanCourse,
                        newBaseName = newName
                    ).onSuccess { dest ->
                        AppRepository.updateNoteAudioPath(context, oldPath, dest.absolutePath, cleanCourse)
                        if (selectedFolder != "全部文件" && cleanCourse != target.courseName) {
                            selectedFolder = "${target.semesterName} / $cleanCourse"
                        }
                        refreshTick++
                        scope.launch {
                            snackbarHostState.showSnackbar("已更新为「$cleanCourse / ${dest.name}」")
                        }
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.message ?: "重命名失败")
                        }
                    }
                    renameTarget = null
                }) { Text("保存更改") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("确认删除本地文件？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (target.isAudio) {
                        "即将删除「${target.file.name}」以释放存储空间。\n\n安心提示：已经生成的结构化 AI 背诵笔记和逐字稿会永久保留在「知识库」中，不会因为删除录音而消失。"
                    } else {
                        "确认从本地文件夹移除「${target.file.name}」？"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val path = target.file.absolutePath
                        if (playingPath == path) {
                            runCatching { player?.release() }
                            player = null
                            playingPath = ""
                        }
                        target.file.delete()
                        if (target.isAudio) {
                            AppRepository.detachNoteAudioByPath(context, path)
                        }
                        refreshTick++
                        Toast.makeText(
                            context,
                            if (target.isAudio) "已删除录音释放空间，对应知识库笔记已保留" else "已删除 ${target.file.name}",
                            Toast.LENGTH_LONG
                        ).show()
                        deleteTarget = null
                    }
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun FolderTreeRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
