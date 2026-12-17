package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.components.KeJiAlertDialog
import android.media.MediaPlayer
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AudioFile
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import androidx.compose.runtime.LaunchedEffect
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
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.StoredFileItem
import com.kejipad.app.model.RecordingKnowledge
import com.kejipad.app.model.formatLibraryDateTime
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.libraryTime
import com.kejipad.app.model.recordedDurationSec
import com.kejipad.app.model.prepareFileRecordingNote
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.LibraryBatchException
import com.kejipad.app.storage.LibraryBatchIssue
import com.kejipad.app.storage.LibraryFileTrash
import com.kejipad.app.storage.LibraryTrashContents
import com.kejipad.app.storage.LibraryTrashResult
import com.kejipad.app.storage.LibraryTrashStatus
import com.kejipad.app.storage.LIBRARY_BATCH_LIMIT
import com.kejipad.app.storage.LIBRARY_ZIP_MAX_BYTES
import com.kejipad.app.storage.libraryBatchShareIntent
import com.kejipad.app.storage.planLibraryBatch
import com.kejipad.app.storage.visibleLibrarySelection
import com.kejipad.app.storage.writeLibraryZip
import com.kejipad.app.ui.components.KeJiEmptyState
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.theme.KeJiRadius
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesScreen(
    requestedFolder: String = "",
    onFolderConsumed: () -> Unit = {},
    onOpenNote: (String) -> Unit,
    onOpenRecorder: () -> Unit = {},
    isActiveTab: Boolean = true
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = LocalKeJiFeedback.current
    val semesters by AppRepository.semesters.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(true) }
    val linkedNotes = remember(semesters) {
        semesters.flatMap { it.notes }.filter { it.audioPath.isNotBlank() }.associateBy { it.audioPath }
    }
    val linkedNoteMap = remember(linkedNotes) { linkedNotes.mapValues { it.value.id } }
    val pendingJobs by AppRepository.pendingJobs.collectAsState()
    val pendingById = remember(pendingJobs) { pendingJobs.associateBy { it.noteId } }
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
    var fileSort by rememberSaveable { mutableStateOf("time") } // time / size
    var mobileShowFiles by rememberSaveable { mutableStateOf(false) }
    val availableSpaceText = remember(refreshTick) {
        val gb = context.filesDir.usableSpace / 1024.0 / 1024.0 / 1024.0
        String.format(Locale.US, "可用 %.1f GB", gb)
    }
    androidx.compose.runtime.LaunchedEffect(requestedFolder, isActiveTab) {
        if (isActiveTab && requestedFolder.isNotEmpty()) {
            selectedFolder = requestedFolder
            fileSearchQuery = ""
            fileTypeFilter = "all"
            mobileShowFiles = true
            refreshTick++
            onFolderConsumed()
        }
    }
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
    val shownFiles = remember(typeFilteredAllFiles, selectedFolder, fileSearchQuery, fileSort, linkedNotes) {
        val folderFiltered = if (selectedFolder == "全部文件") typeFilteredAllFiles
        else typeFilteredAllFiles.filter { "${it.semesterName} / ${it.courseName}" == selectedFolder }
        val q = fileSearchQuery.trim().lowercase(Locale.getDefault())
        val matched = if (q.isBlank()) folderFiltered
        else folderFiltered.filter {
            it.file.name.lowercase(Locale.getDefault()).contains(q) ||
                it.courseName.lowercase(Locale.getDefault()).contains(q)
        }
        when (fileSort) {
            "size" -> matched.sortedByDescending { it.sizeBytes }
            "modified" -> matched.sortedByDescending { it.lastModified }
            else -> matched.sortedByDescending {
                libraryTime(linkedNotes[it.file.absolutePath], it.importedAtMillis, it.lastModified)?.millis ?: 0L
            }
        }
    }

    var batchMode by rememberSaveable { mutableStateOf(false) }
    var selectedBatchPaths by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var pendingZipPaths by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var batchBusy by remember { mutableStateOf(false) }
    val visibleBatchPaths = remember(shownFiles) { shownFiles.map { it.file.absolutePath }.distinct() }
    val chosenBatchPaths = remember(selectedBatchPaths, visibleBatchPaths) {
        visibleLibrarySelection(selectedBatchPaths.toSet(), visibleBatchPaths)
    }

    fun batchMessage(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    fun clearBatchMode() {
        batchMode = false
        selectedBatchPaths = arrayListOf()
    }

    fun toggleBatchPath(path: String) {
        if (batchBusy || path !in visibleBatchPaths) return
        val selectedNow = visibleLibrarySelection(selectedBatchPaths.toSet(), visibleBatchPaths)
        if (path in selectedNow) selectedBatchPaths = ArrayList(selectedNow - path)
        else if (selectedNow.size >= LIBRARY_BATCH_LIMIT)
            batchMessage("一次最多选择 $LIBRARY_BATCH_LIMIT 个文件。")
        else selectedBatchPaths = ArrayList(selectedNow + path)
    }

    fun batchError(error: Exception): String = when ((error as? LibraryBatchException)?.issue) {
        LibraryBatchIssue.TOO_MANY -> "一次最多处理 $LIBRARY_BATCH_LIMIT 个文件。"
        LibraryBatchIssue.TOO_LARGE -> "选中文件超过 2 GB，请分几次导出。"
        LibraryBatchIssue.MISSING, LibraryBatchIssue.MODIFIED, LibraryBatchIssue.OUTSIDE_LIBRARY ->
            "所选文件已变动或不在文件库中，请刷新后重试。"
        LibraryBatchIssue.EMPTY -> "请先选择文件。"
        null -> "操作未完成，请检查可用空间或换一个保存位置。"
    }

    val createBatchZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val paths = pendingZipPaths.toList()
        pendingZipPaths = arrayListOf()
        if (uri == null || paths.isEmpty()) return@rememberLauncherForActivityResult
        if (uri.scheme != "content" || uri.authority == "${context.packageName}.fileprovider" ||
            !DocumentsContract.isDocumentUri(context, uri)) {
            batchMessage("这个位置不支持保存 ZIP，请换一个位置。")
            return@rememberLauncherForActivityResult
        }
        batchBusy = true
        scope.launch {
            var destinationOpened = false
            suspend fun removePartial(): Boolean = withContext(NonCancellable + Dispatchers.IO) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
            }
            try {
                withContext(Dispatchers.IO) {
                    val entries = planLibraryBatch(CourseStorageManager.getRootDir(context),
                        paths.map(::File), maxBytes = LIBRARY_ZIP_MAX_BYTES)
                    val cancellation = currentCoroutineContext()
                    val output = context.contentResolver.openOutputStream(uri, "w")
                        ?: throw java.io.IOException()
                    destinationOpened = true
                    output.use { writeLibraryZip(entries, it) { cancellation.ensureActive() } }
                }
                batchMessage("已导出 ZIP，原文件保留。")
            } catch (cancelled: CancellationException) {
                removePartial()
                throw cancelled
            } catch (error: Exception) {
                val hadPartial = destinationOpened
                val removed = removePartial()
                batchMessage(batchError(error) + if (hadPartial && !removed) " 保存位置可能留有不完整 ZIP。" else "")
            } finally {
                batchBusy = false
            }
        }
    }

    fun preflightBatch(export: Boolean) {
        if (batchBusy || pendingZipPaths.isNotEmpty() || chosenBatchPaths.isEmpty()) return
        val paths = chosenBatchPaths
        batchBusy = true
        scope.launch {
            try {
                val entries = withContext(Dispatchers.IO) {
                    planLibraryBatch(CourseStorageManager.getRootDir(context),
                        paths.map(::File), maxBytes = if (export) LIBRARY_ZIP_MAX_BYTES else Long.MAX_VALUE)
                }
                if (export) {
                    pendingZipPaths = ArrayList(entries.map { it.source.absolutePath })
                    createBatchZip.launch("课记Pad文件_${java.time.LocalDate.now()}.zip")
                } else {
                    val chooser = withContext(Dispatchers.IO) { libraryBatchShareIntent(context, entries) }
                    context.startActivity(chooser)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                pendingZipPaths = arrayListOf()
                batchMessage(batchError(error))
            } finally {
                batchBusy = false
            }
        }
    }

    LaunchedEffect(visibleBatchPaths, isScanning, isActiveTab) {
        if (!isActiveTab) clearBatchMode()
        else if (!isScanning) {
            selectedBatchPaths = ArrayList(visibleLibrarySelection(selectedBatchPaths.toSet(), visibleBatchPaths))
        }
    }

    var playingPath by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var renameTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var summarizeTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var manualTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    var organizingPath by remember { mutableStateOf("") }
    var sortExpanded by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<StoredFileItem?>(null) }
    val fileTasks = com.kejipad.app.ui.notes.rememberLectureTasks()

    var batchTrashRequest by remember { mutableStateOf<List<String>?>(null) }
    var batchTrashReport by remember { mutableStateOf<List<LibraryTrashResult>?>(null) }
    var fileTrashOpen by rememberSaveable { mutableStateOf(false) }
    var fileTrashRefresh by remember { mutableIntStateOf(0) }
    var fileTrashContents by remember { mutableStateOf<LibraryTrashContents?>(null) }
    var fileTrashLoadFailed by remember { mutableStateOf(false) }
    var fileTrashLastResult by remember { mutableStateOf<LibraryTrashResult?>(null) }

    LaunchedEffect(fileTrashOpen, fileTrashRefresh) {
        if (fileTrashOpen) {
            fileTrashLoadFailed = false
            fileTrashContents = try {
                withContext(Dispatchers.IO) {
                    LibraryFileTrash(CourseStorageManager.getRootDir(context)).contents()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fileTrashLoadFailed = true
                null
            }
        }
    }

    fun openFileTrash() {
        batchTrashReport = null
        fileTrashLastResult = null
        fileTrashContents = null
        fileTrashOpen = true
    }

    fun moveSelectedToTrash(paths: List<String>) {
        batchTrashRequest = null
        if (batchBusy || pendingZipPaths.isNotEmpty()) return
        val visibleNow = paths.filter(visibleBatchPaths::contains)
        val candidates = visibleNow.filterNot { it == organizingPath }
        val busyFile = if (organizingPath in visibleNow)
            listOf(LibraryTrashResult(File(organizingPath).name, LibraryTrashStatus.PROTECTED)) else emptyList()
        val disappeared = paths.filterNot(visibleNow::contains).map { LibraryTrashResult(File(it).name, LibraryTrashStatus.MISSING) }
        if (playingPath in visibleNow) {
            runCatching { player?.release() }
            player = null
            playingPath = ""
        }
        batchBusy = true
        scope.launch {
            try {
                batchTrashReport = withContext(Dispatchers.IO) {
                    AppRepository.moveLibraryFilesToTrash(context, candidates.map(::File))
                } + busyFile + disappeared
                refreshTick++
                clearBatchMode()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                batchMessage("操作未完成。请刷新列表，已移走的文件可到回收站查看。")
                refreshTick++
            } finally {
                batchBusy = false
            }
        }
    }

    batchTrashRequest?.let { paths ->
        KeJiAlertDialog(
            onDismissRequest = { batchTrashRequest = null },
            title = { Text("把选中的 ${paths.size} 项移到回收站？") },
            text = { Text("不会永久删除，也不会立即释放存储空间。仍被课堂笔记引用、等待整理或在录音中的文件会跳过。历史录音目录、链接和已失效文件也不会移动。") },
            confirmButton = { Button(onClick = { moveSelectedToTrash(paths) }) { Text("移到回收站") } },
            dismissButton = { TextButton(onClick = { batchTrashRequest = null }) { Text("取消") } }
        )
    }
    batchTrashReport?.let { report ->
        LibraryTrashReport(report, onClose = { batchTrashReport = null }, onOpenTrash = ::openFileTrash)
    }
    if (fileTrashOpen) LibraryTrashDialog(fileTrashContents, batchBusy, fileTrashLoadFailed, fileTrashLastResult,
        onRestore = { entry ->
            if (!batchBusy) {
                batchBusy = true
                scope.launch {
                    try {
                        fileTrashLastResult = withContext(Dispatchers.IO) {
                            AppRepository.restoreLibraryFileFromTrash(context, entry.id)
                        }
                        fileTrashRefresh++
                        refreshTick++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        fileTrashLastResult = LibraryTrashResult(entry.name, LibraryTrashStatus.FAILED)
                    } finally {
                        batchBusy = false
                    }
                }
            }
        }, onClose = { fileTrashOpen = false })

    val courseNameCandidates = remember(allCourses) {
        allCourses.map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
    }

    fun organizeAudio(item: StoredFileItem, course: String, move: Boolean, manualMemo: String? = null) {
        if (organizingPath.isNotBlank()) return
        organizingPath = item.file.absolutePath
        scope.launch {
            try {
                val note = withContext(Dispatchers.IO) {
                    val effectiveCourse = course.trim().ifBlank { item.courseName }
                    val activeFile = if (move && effectiveCourse != item.courseName) {
                        CourseStorageManager.renameOrMoveFile(context, item.file, item.semesterName, effectiveCourse,
                            item.file.nameWithoutExtension.replace(item.courseName, effectiveCourse)).getOrThrow().also {
                            AppRepository.updateNoteAudioPath(context, item.file.absolutePath, it.absolutePath, effectiveCourse)
                        }
                    } else item.file
                    check(activeFile.isFile) { "找不到原录音" }
                    val path = activeFile.absolutePath
                    val sem = AppRepository.semesters.value.firstOrNull { s ->
                        s.notes.any { it.audioPath == path } || s.name == item.semesterName ||
                            CourseStorageManager.sanitizeSegment(s.name, "默认学期") == item.semesterName
                    } ?: AppRepository.activeSemester.value
                    val millis = System.currentTimeMillis()
                    val measuredSec = if (manualMemo == null) readAudioDuration(activeFile) else 0
                    AppRepository.organizeFileRecording(context, sem.id, path) { previous ->
                        prepareFileRecordingNote(previous, path, effectiveCourse, activeFile.nameWithoutExtension,
                            CourseStorageManager.formatSize(activeFile.length()), measuredSec, millis,
                            "n_" + UUID.randomUUID(), manualMemo)
                    }.also { if (manualMemo == null) com.kejipad.app.work.TranscribeAndSummarizeWorker.fromExisting(context, it) }
                }
                refreshTick++
                Toast.makeText(context, if (manualMemo == null) "已加入后台整理，可在任务记录查看进度"
                    else "已手动收录，原音保留", Toast.LENGTH_SHORT).show()
                if (manualMemo != null || note.isKnowledgeNote()) onOpenNote(note.id)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Exception) {
                refreshTick++
                snackbarHostState.showSnackbar(error.message ?: "未能整理录音")
            } finally {
                organizingPath = ""
            }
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
                    feedback?.show("音频播放失败或文件已损坏", KeJiStatusTone.ERROR)
                        ?: Toast.makeText(context, "音频播放失败或文件已损坏", Toast.LENGTH_SHORT).show()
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
            feedback?.show("播放失败：${err.message}", KeJiStatusTone.ERROR)
                ?: Toast.makeText(context, "播放失败：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { scaffoldPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
        val isWide = maxWidth >= 720.dp
        if (isActiveTab && (batchMode || (!isWide && mobileShowFiles))) {
            BackHandler(enabled = !batchBusy) {
                if (batchMode) clearBatchMode() else mobileShowFiles = false
            }
        }
        val showFolderPane = isWide || !mobileShowFiles
        val showFilesPane = isWide || mobileShowFiles

        Row(modifier = Modifier.fillMaxSize().padding(if (isWide) 14.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 左侧文件夹目录树
            if (showFolderPane) {
                Surface(
                    modifier = Modifier
                        .let { if (isWide) it.width(262.dp) else it.fillMaxWidth() }
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(KeJiRadius.Container),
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
                                Text("文件库", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新文件")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("all" to "全部", "doc" to "资料", "audio" to "录音").forEach { (key, label) ->
                                    val selected = fileTypeFilter == key
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Control),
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

                    }
                }
            }

            // 右侧文件列表
            if (showFilesPane) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(KeJiRadius.Container))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(KeJiRadius.Container))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isWide) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { if (batchMode) clearBatchMode() else mobileShowFiles = false }, shape = RoundedCornerShape(KeJiRadius.Control)) {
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
                                text = "${shownFiles.size} 个文件 · $availableSpaceText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box {
                                val options = mapOf("time" to "按显示日期", "modified" to "按文件修改", "size" to "按大小")
                                TextButton(onClick = { sortExpanded = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                    Text(options.getValue(fileSort) + " ▾", style = MaterialTheme.typography.bodySmall)
                                }
                                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                                    options.forEach { (key, label) ->
                                        DropdownMenuItem(text = { Text(label) }, onClick = {
                                            fileSort = key
                                            sortExpanded = false
                                        })
                                    }
                                }
                            }
                            if (!batchMode) {
                                TextButton(onClick = { batchMode = true }, enabled = !isScanning && shownFiles.isNotEmpty()) {
                                    Text("多选")
                                }
                            }
                            IconButton(onClick = { refreshTick++ }, enabled = !batchBusy) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新文件")
                            }
                        }
                    }

                    if (batchMode) LibraryBatchActions(
                        count = chosenBatchPaths.size,
                        allVisibleSelected = visibleBatchPaths.isNotEmpty() && chosenBatchPaths.size == visibleBatchPaths.size,
                        hasVisibleFiles = !isScanning && visibleBatchPaths.isNotEmpty(),
                        busy = batchBusy || pendingZipPaths.isNotEmpty(),
                        onToggleVisible = {
                            if (chosenBatchPaths.size == visibleBatchPaths.size) selectedBatchPaths = arrayListOf()
                            else if (visibleBatchPaths.size > LIBRARY_BATCH_LIMIT)
                                batchMessage("当前列表超过 $LIBRARY_BATCH_LIMIT 个文件，请先缩小筛选范围。")
                            else selectedBatchPaths = ArrayList(visibleBatchPaths)
                        },
                        onShare = { preflightBatch(export = false) },
                        onExport = { preflightBatch(export = true) },
                        onClose = ::clearBatchMode,
                        onTrash = { batchTrashRequest = chosenBatchPaths.takeIf { it.isNotEmpty() } }
                    )

                    Row(Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent),
                            value = fileSearchQuery,
                            onValueChange = { fileSearchQuery = it },
                            placeholder = { Text("搜索文件或课程", style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = if (fileSearchQuery.isNotBlank()) {
                                {
                                    IconButton(onClick = { fileSearchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(KeJiRadius.Card),
                            modifier = Modifier.weight(1f)
                        )
                        if (!batchMode) {
                            TextButton(onClick = ::openFileTrash, enabled = !batchBusy) { Text("回收站") }
                        }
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
                                val hasFilter = fileSearchQuery.isNotBlank() || fileTypeFilter != "all"
                                KeJiEmptyState(
                                    illustration = com.kejipad.app.R.drawable.kj_archive,
                                    title = if (hasFilter) "没有匹配的文件" else "当前目录下暂无文件",
                                    description = if (hasFilter) {
                                        "当前搜索或类型筛选下没有结果，可一键清空筛选条件。"
                                    } else {
                                        "开始录制一节课或导出任意 AI 笔记后，会自动按「课记Pad/学期/课程/」整理到这里。"
                                    },
                                    actionLabel = if (hasFilter) "清除筛选" else "前往录音台",
                                    onAction = {
                                        if (hasFilter) {
                                            fileSearchQuery = ""
                                            fileTypeFilter = "all"
                                        } else {
                                            onOpenRecorder()
                                        }
                                    }
                                )
                            }
                        }
                    } else {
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
                                    if (batchMode) {
                                        val path = item.file.absolutePath
                                        LibraryBatchFileRow(
                                            title = item.file.name,
                                            detail = "${item.courseName} · ${CourseStorageManager.formatSize(item.sizeBytes)}",
                                            checked = path in chosenBatchPaths,
                                            enabled = !batchBusy && !isScanning,
                                            onToggle = { toggleBatchPath(path) }
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                        return@itemsIndexed
                                    }
                                    val isPlaying = playingPath == item.file.absolutePath
                                    val note = linkedNotes[item.file.absolutePath]
                                    val job = note?.id?.let(pendingById::get)
                                    val isArchived = note?.isKnowledgeNote() == true
                                    val isProcessing = note?.id?.let { it in fileTasks.busy } == true ||
                                        organizingPath == item.file.absolutePath
                                    val displayTime = libraryTime(note, item.importedAtMillis, item.lastModified)
                                    val dateLabel = displayTime?.let { "${it.kind.label} ${formatLibraryDateTime(it.millis)}" } ?: "日期未知"
                                    val modifiedLabel = if (fileSort == "modified" && item.lastModified > 0 &&
                                        displayTime?.kind != com.kejipad.app.model.LibraryTimeKind.MODIFIED)
                                        "文件修改于 ${formatLibraryDateTime(item.lastModified)}" else null
                                    val rowBg = when {
                                        isPlaying || isProcessing -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                    Column(modifier = Modifier.animateItem().fillMaxWidth().background(rowBg)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            val typeAccent = if (item.isAudio) MaterialTheme.colorScheme.primary else keJiColors.success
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
                                                        tint = typeAccent.onTint(0.11f)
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
                                                        isPlaying -> KeJiStatusTag("播放中", KeJiStatusTone.PRIMARY)
                                                        job?.state == "RETRYING" -> KeJiStatusTag("等待重试", KeJiStatusTone.WARNING)
                                                        isProcessing -> KeJiStatusTag("整理中", KeJiStatusTone.PRIMARY)
                                                        note?.recordingKnowledge == RecordingKnowledge.MANUAL -> KeJiStatusTag("手动收录", KeJiStatusTone.SUCCESS)
                                                        isArchived -> KeJiStatusTag("已收录", KeJiStatusTone.SUCCESS)
                                                        note?.recordingKnowledge == RecordingKnowledge.NO_SPEECH -> KeJiStatusTag("未识别到内容", KeJiStatusTone.NEUTRAL)
                                                        job?.state == "FAILED" || note?.recordingKnowledge == RecordingKnowledge.RETRY -> KeJiStatusTag("可重试", KeJiStatusTone.WARNING)
                                                        job != null -> KeJiStatusTag("待整理", KeJiStatusTone.WARNING)
                                                        item.isAudio -> KeJiStatusTag("仅录音", KeJiStatusTone.NEUTRAL)
                                                    }
                                                }
                                                Text(
                                                    text = listOfNotNull(dateLabel, note?.recordedDurationSec()?.let {
                                                        if (it >= 60) "${it / 60} 分 ${it % 60} 秒" else "$it 秒"
                                                    }).joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(modifiedLabel ?: "$extLabel · ${item.courseName} · ${CourseStorageManager.formatSize(item.sizeBytes)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }

                                            var menuExpanded by remember(item.file.absolutePath) { mutableStateOf(false) }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (item.isAudio) {
                                                    TextButton(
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
                                                TextButton(
                                                    onClick = {
                                                        runCatching {
                                                            com.kejipad.app.storage.HandoutImport.open(context, item.file)
                                                        }.onFailure {
                                                            feedback?.show("无法打开，请检查文件或安装对应的阅读器", KeJiStatusTone.ERROR)
                                                        }
                                                    }
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("打开", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }

                                            Box {
                                                if (item.isAudio && !isArchived) {
                                                    TextButton(onClick = { menuExpanded = true },
                                                        contentPadding = PaddingValues(horizontal = 4.dp)) {
                                                        Text("整理", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                } else {
                                                    IconButton(onClick = { menuExpanded = true }) {
                                                        Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                                                    }
                                                }
                                                DropdownMenu(
                                                    expanded = menuExpanded,
                                                    onDismissRequest = { menuExpanded = false }
                                                ) {
                                                    if (isArchived) {
                                                        DropdownMenuItem(
                                                            text = { Text("查看关联笔记") },
                                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                            onClick = {
                                                                menuExpanded = false
                                                                onOpenNote(note.id)
                                                            }
                                                        )
                                                    }
                                                    if (item.isAudio) {
                                                        if (!isArchived) {
                                                            DropdownMenuItem(
                                                                text = { Text("手动收录到知识库") },
                                                                enabled = !isProcessing,
                                                                onClick = { menuExpanded = false; manualTarget = item }
                                                            )
                                                        }
                                                        DropdownMenuItem(
                                                            text = { Text(if (isProcessing) "处理中…" else "转写整理") },
                                                            leadingIcon = { Icon(KeJiAiGlyphs.Transcript, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                            enabled = !isProcessing,
                                                            onClick = {
                                                                menuExpanded = false
                                                                summarizeTarget = item
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("改名 / 改课程") },
                                                        enabled = !isProcessing,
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
                                                            if (!CourseStorageManager.syncToPublicDocuments(context,item.file,item.semesterName,item.courseName,mime))
                                                                Toast.makeText(context,"公共目录写入失败，仍可分享应用内副本",Toast.LENGTH_LONG).show()
                                                            CourseStorageManager.shareFile(context, item.file, mime)
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("删除文件", color = MaterialTheme.colorScheme.error) },
                                                        enabled = !isProcessing,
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

    manualTarget?.let { target ->
        var memo by remember(target) { mutableStateOf("") }
        val linked = linkedNotes[target.file.absolutePath]
        KeJiAlertDialog(
            onDismissRequest = { manualTarget = null },
            title = { Text("手动收录录音") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("保留原音并添加一条知识笔记，不会发起 AI 转写。可附一句重点，方便日后查找。",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = memo, onValueChange = { memo = it },
                        label = { Text("随手记（可选）") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                }
            },
            confirmButton = { Button(onClick = {
                manualTarget = null
                organizeAudio(target, linked?.courseName ?: target.courseName, move = false, manualMemo = memo)
            }) { Text("收录") } },
            dismissButton = { TextButton(onClick = { manualTarget = null }) { Text("取消") } }
        )
    }

    summarizeTarget?.let { target ->
        var chosenCourse by remember(target) { mutableStateOf(linkedNotes[target.file.absolutePath]?.courseName ?: target.courseName) }
        var syncFolderMove by remember(target) { mutableStateOf(true) }
        KeJiAlertDialog(
            onDismissRequest = { summarizeTarget = null },
            title = { Text("确认课程归属并 AI 总结", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "文件：${target.file.name}\n识别到有效内容才会收录；短句会保留逐字稿。也可返回选择「手动收录」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = chosenCourse,
                        onValueChange = { chosenCourse = it },
                        label = { Text("目标课程名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    if (courseNameCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseNameCandidates.take(12).forEach { cname ->
                                val selected = chosenCourse.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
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
                    organizeAudio(target, c, move = syncFolderMove)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("开始转写与总结") }
            },
            dismissButton = {
                TextButton(onClick = { summarizeTarget = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.file.nameWithoutExtension) }
        var targetCourse by remember(target) { mutableStateOf(target.courseName) }
        KeJiAlertDialog(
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = targetCourse,
                        onValueChange = { targetCourse = it },
                        label = { Text("归属课程文件夹（录错课时直接改课）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    if (courseNameCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseNameCandidates.take(12).forEach { cname ->
                                val selected = targetCourse.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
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
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存更改") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    deleteTarget?.let { target ->
        KeJiAlertDialog(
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
                        if (!AppRepository.deleteUnsharedFile(target.file)) {
                            Toast.makeText(context, "未删除，请检查录音状态、共享引用或文件权限", Toast.LENGTH_LONG).show()
                            deleteTarget = null
                            return@Button
                        }
                        CourseStorageManager.forgetFileImport(context, target.file)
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
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }
}

private fun readAudioDuration(file: File): Int = runCatching {
    val probe = android.media.MediaMetadataRetriever()
    try {
        val millis = probe.apply { setDataSource(file.absolutePath) }
            .extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        (millis / 1000L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    } finally { probe.release() }
}.getOrDefault(0)

@Composable
private fun FolderTreeRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else androidx.compose.ui.graphics.Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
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
                Text(title, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
