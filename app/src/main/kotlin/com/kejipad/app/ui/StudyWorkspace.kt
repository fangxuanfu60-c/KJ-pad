package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import com.kejipad.app.ui.notes.*

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.sp
import com.kejipad.app.ui.StudyAiQuestionGenerator.computeNoteSourceHash
import com.kejipad.app.ui.components.rememberKeJiHaptics
import com.kejipad.app.ui.theme.keJiColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudyRating
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.ui.components.KeJiEmptyState
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.showSmart
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private data class StudyUndoEntry(
    val module: StudyQuestionType,
    val previousTrack: StudyTrack,
    val ratedQuestionId: String,
    val prevReviewLevel: Int,
    val prevNextDueDay: Long,
    val prevUpdatedAt: Long,
    val prevMisses: Set<String>
)

@Composable
internal fun StudyWorkspace(
    semesterName: String,
    notes: List<ClassNote>,
    store: StudyStore,
    settings: AppSettings,
    today: LocalDate,
    active: Boolean,
    openNote: (String) -> Unit,
    openNoteAt: (StudyNoteSource, String) -> Unit,
    jumpCourse: String = "",
    jumpNoteId: String = "",
    jumpQuestionId: String = "",
    jumpNonce: Int = 0,
    openLibrary: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val haptics = rememberKeJiHaptics()
    val coroutineScope = rememberCoroutineScope()

    var examOpen by remember(store, jumpNonce) { mutableStateOf(false) }
    var selectedModule by remember(store) { mutableStateOf(store.lastModule()) }
    val tracks = remember(store, today) {
        mutableStateMapOf<StudyQuestionType, StudyTrack>().apply {
            StudyQuestionType.entries.forEach { type -> store.readTrack(type, today)?.let { put(type, it) } }
        }
    }
    var sample by remember { mutableStateOf<StudyQuestionType?>(null) }
    var sampleFinished by remember { mutableStateOf(false) }
    val demo = sample != null
    val module = sample ?: selectedModule
    var focus by rememberSaveable { mutableStateOf(false) }
    val example = if (demo) remember {
        try {
            principleExample()
        } catch (error: Exception) {
            android.util.Log.e("StudyWorkspace", "Could not load built-in example", error)
            emptyList()
        }
    } else emptyList()
    val answers = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var topMenu by remember { mutableIntStateOf(0) } // 1=course, 2=lesson, 3=more

    var showBankManager by rememberSaveable { mutableStateOf(false) }
    var showPreferences by rememberSaveable { mutableStateOf(false) }

    var mobileShowStage by rememberSaveable { mutableStateOf(false) }
    val tasks = rememberLectureTasks()
    val undoStack = remember(store) { mutableStateListOf<StudyUndoEntry>() }

    val validNotes = remember(notes) {
        notes.filter { it.deletedAtMillis == 0L && (it.transcript.any { t -> t.text.isNotBlank() } || it.summaryMarkdown.isNotBlank() ||
                it.lectureRecordMarkdown.isNotBlank() || it.attachments.any { a -> a.visionAnalysis.isNotBlank() }) }
    }
    val noteById = remember(validNotes) { validNotes.associateBy { it.id } }
    fun sourceFor(question: StudyBankQuestion): StudyNoteSource? =
        resolveStudyNoteSource(question, noteById[question.noteId], store.semester)
    fun openStudySource(question: StudyBankQuestion) {
        val source = sourceFor(question)
        if (source == null) {
            feedback.showSmart(context, "这道题没有可定位的课堂来源", android.widget.Toast.LENGTH_SHORT)
            return
        }
        if (source.recordStartOnly) feedback.showSmart(context, "这道题没有段落锚点，已打开同课正文", android.widget.Toast.LENGTH_SHORT)
        openNoteAt(source, question.conceptName.ifBlank { "课堂来源" })
    }

    val courses = validNotes.map { it.courseName }.distinct()
    val rawTrack = tracks[selectedModule] ?: StudyTrack()
    val track = when {
        rawTrack.course.isNotEmpty() && rawTrack.course !in courses -> StudyTrack()
        rawTrack.lesson.isNotEmpty() && (rawTrack.lesson !in noteById ||
            (rawTrack.course.isNotEmpty() && noteById[rawTrack.lesson]?.courseName != rawTrack.course)) -> StudyTrack(rawTrack.course)
        else -> rawTrack
    }
    val courseFilter = track.course
    val lessonFilter = track.lesson
    val queueMode = track.filter
    var period by remember(store.semester,jumpNonce) { mutableStateOf(LectureRange()) }
    val termStart = com.kejipad.app.data.AppRepository.semesters.value.find { it.id==store.semester }?.startDate.orEmpty()
    val scopedNotes = validNotes.filter { (courseFilter.isEmpty() || it.courseName == courseFilter) && period.contains(it,termStart) }
    val visible = scopedNotes.filter { lessonFilter.isEmpty() || it.id == lessonFilter }
    val byLecture = store.bankQuestions.filter { it.noteId in noteById }.groupBy { it.noteId }
    val all = visible.flatMap { byLecture[it.id].orEmpty().sortedWith(compareBy({ q -> q.priority }, { q -> q.conceptName }, { q -> q.id })) }
    val typedQuestions = all.filter { it.questionType == selectedModule }
    fun hasMisses(item: StudyBankQuestion) = store.misses(item).isNotEmpty()
    val displayQueue = track.queue(typedQuestions, selectedModule, today, ::hasMisses)
    val pending = displayQueue.filter { it.id !in track.results }
    val showCovers = queueMode == 0 && track.retry.isEmpty()
    val currentNote = visible.find { n -> n.id == track.note &&
        (pending.any { it.noteId == n.id } || (showCovers && displayQueue.none { it.noteId == n.id })) }
        ?: noteById[pending.firstOrNull()?.noteId] ?: visible.firstOrNull()
    val current = pending.filter { it.noteId == currentNote?.id }
    val realQuestion = current.find { it.id == track.question } ?: current.firstOrNull()
    val q = if (demo) example.firstOrNull { it.questionType == module } else realQuestion
    val sessionFinished = track.finished || (track.results.isNotEmpty() && pending.isEmpty())
    val cursor = if (sessionFinished) track.copy(finished = true) else
        track.copy(note = currentNote?.id.orEmpty(), question = realQuestion?.id.orEmpty())
    LaunchedEffect(active, module, demo, cursor, today) {
        if (active && notes.isNotEmpty() && !demo) store.saveTrack(module, cursor, today)
    }
    var handledJumpNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(jumpNonce, jumpNoteId, jumpQuestionId, validNotes) {
        if (jumpNonce <= 0 || jumpNonce == handledJumpNonce || jumpNoteId.isBlank()) return@LaunchedEffect
        val targetNote = noteById[jumpNoteId] ?: return@LaunchedEffect
        handledJumpNonce = jumpNonce
        val targetCourse = targetNote.courseName.ifBlank { jumpCourse }
        val noteQuestions = byLecture[targetNote.id].orEmpty()
            .sortedWith(compareBy({ q -> q.priority }, { q -> q.conceptName }, { q -> q.id }))
        val exactQuestion = noteQuestions.firstOrNull { it.id == jumpQuestionId }
        val targetModule = exactQuestion?.questionType ?: StudyQuestionType.entries.firstOrNull { type ->
            noteQuestions.any { it.questionType == type }
        } ?: selectedModule
        StudyQuestionType.entries.forEach { type ->
            val existingTrack = tracks[type]
            val preservedResults = if (existingTrack != null && existingTrack.note == targetNote.id && !existingTrack.finished) {
                existingTrack.results - jumpQuestionId
            } else {
                emptyMap()
            }
            val firstPendingId = if (exactQuestion != null && exactQuestion.questionType == type) {
                exactQuestion.id
            } else {
                noteQuestions
                    .firstOrNull { it.questionType == type && it.id !in preservedResults }
                    ?.id
                    ?: noteQuestions.firstOrNull { it.questionType == type }?.id.orEmpty()
            }
            tracks[type] = StudyTrack(
                course = targetCourse,
                lesson = targetNote.id,
                filter = 0,
                note = targetNote.id,
                question = firstPendingId,
                results = preservedResults,
                finished = false
            )
        }
        selectedModule = targetModule
        sample = null
        mobileShowStage = true
        topMenu = 0
    }
    val switchModule: (StudyQuestionType) -> Unit = { type ->
        if (sample != null) {
            haptics.tick()
            sample = type
            sampleFinished = false
        } else if (type != selectedModule) {
            haptics.tick()
            // First visit follows this concept. Never overwrite an existing cursor on departure.
            if (tracks[type] == null) {
                val sibling = all.find { it.questionType == type && it.noteId == currentNote?.id &&
                    it.conceptName == realQuestion?.conceptName }
                tracks[type] = StudyTrack(courseFilter, lessonFilter, note = sibling?.noteId.orEmpty(),
                    question = sibling?.id.orEmpty())
            }
            selectedModule = type
        }
    }
    fun start(next: StudyTrack) {
        sample = null
        tracks[selectedModule] = next
        topMenu = 0
    }
    fun select(id: String, questionId: String = "") {
        val target = questionId.ifEmpty { displayQueue.firstOrNull { it.noteId == id }?.id.orEmpty() }
        start(cursor.choose(id, target))
        mobileShowStage = true
    }
    fun changeMode(mode: Int) = start(StudyTrack(courseFilter, lessonFilter, mode))
    fun stepQueue(delta: Int) {
        if (demo) return
        val stepped = cursor.stepPending(displayQueue, realQuestion, delta) ?: return
        tracks[selectedModule] = stepped
    }
    fun performUndo() {
        if (demo) return
        val idx = undoStack.indexOfLast { it.module == selectedModule }
        if (idx < 0) return
        val entry = undoStack.removeAt(idx)
        val targetQ = store.bankQuestions.find { it.id == entry.ratedQuestionId }
        store.restoreQuestionReview(
            qId = entry.ratedQuestionId,
            prevReviewLevel = entry.prevReviewLevel,
            prevNextDueDay = entry.prevNextDueDay,
            prevUpdatedAt = entry.prevUpdatedAt,
            missesQuestion = targetQ,
            prevMisses = entry.prevMisses,
            isLocalFallback = targetQ?.isLocalFallback == true
        )
        answers.removeState(entry.module.wire)
        tracks[entry.module] = entry.previousTrack
        sample = null
        mobileShowStage = true
        feedback?.show("已撤回上题评分，可重新作答", KeJiStatusTone.NEUTRAL)
    }
    fun preview() {
        sample = selectedModule; sampleFinished = false; mobileShowStage = true
    }
    fun generate(targets: List<ClassNote>) {
        val available = targets.filterNot { it.id in tasks.busy }.take(5)
        if (available.isNotEmpty()) NoteBatchWorker.enqueue(context,available.map { it.id },docs=false,bank=true)
    }

    var paper by remember { mutableStateOf(false) }
    if(paper) PaperOptions(
        current = selectedModule,
        pool = all.groupBy { it.questionType }.flatMap { (type,items) ->
            if(type==selectedModule) displayQueue else StudyTrack(courseFilter,lessonFilter,queueMode).queue(items,type,today,::hasMisses)
        },
        dismiss = { paper = false },
        isWeakOrMissed = { it.isWeak || hasMisses(it) }
    ) { targets, pdf, parts, space, separate, onlyWeak ->
        paper=false
        val title=targets.map { it.courseName }.distinct().singleOrNull() ?: courseFilter.ifBlank { "多科综合" }
        val baseRange = if (period.from != null) "${period.from}至${period.to}" else period.label
        val examRange = if (onlyWeak) "$baseRange·错题收藏" else baseRange
        val examScope = "$semesterName · $examRange · ${targets.map { it.noteId }.distinct().size} 课次"
        val mime=if(pdf) "application/pdf" else "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        coroutineScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val file=CourseStorageManager.createExportFile(context,semesterName,title,ReviewPaper.filename(title,examRange,parts),if(pdf) "pdf" else "docx")
                    ReviewPaper.write(file,title,targets,pdf,parts,space,separate,examScope)
                    CourseStorageManager.publishExport(context,file,semesterName,title,mime)
                    file
                }
            }.onSuccess { CourseStorageManager.shareFile(context,it,mime) }
             .onFailure { feedback?.show("导出失败：${it.message}",KeJiStatusTone.ERROR) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(cs.background)) {
        // 一体化标准顶栏：左筛选 + 中分段练习模式胶囊（口径随筛选同步）+ 右工具区，省去冗余二层横栏
        BoxWithConstraints(Modifier.fillMaxWidth().background(cs.surface)) {
            val narrowHeader = maxWidth < 1150.dp
            val scrollHeader = maxWidth < 760.dp
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if(scrollHeader) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "学习台",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )

                    if (demo) {
                        Text(
                            text = "指标体系六项原则 · 试练不入库",
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { sample = null }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                            Text("退出示例")
                        }
                    } else {
                        Box {
                            CompactFilterPill(
                                label = courseFilter.ifBlank { "全部课程" },
                                onClick = { topMenu = 1 }
                            )
                            DropdownMenu(topMenu == 1, { topMenu = 0 }, Modifier.heightIn(max = 320.dp)) {
                                (listOf("") + courses).forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name.ifBlank { "全部课程" }) },
                                        onClick = { start(StudyTrack(course = name)) }
                                    )
                                }
                            }
                        }

                        DateScope(period) {
                            period=it
                            tracks.keys.toList().forEach { type -> tracks[type]=StudyTrack(tracks[type]?.course.orEmpty()) }
                            start(StudyTrack(courseFilter))
                        }
                        Box {
                            CompactFilterPill(
                                label = scopedNotes.find { it.id == lessonFilter }?.title?.take(12) ?: "全部讲次",
                                onClick = { topMenu = 2 }
                            )
                            DropdownMenu(topMenu == 2, { topMenu = 0 }, Modifier.heightIn(max = 320.dp)) {
                                DropdownMenuItem(text = { Text("全部讲次") }, onClick = { start(StudyTrack(courseFilter)) })
                                scopedNotes.forEach { n ->
                                    DropdownMenuItem(
                                        text = { Text(n.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = { start(StudyTrack(courseFilter, n.id)) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        if (!narrowHeader) {
                            StudyModuleSegmentedPill(
                                selected = module,
                                scopedBank = all,
                                demo = false,
                                compact = false,
                                onSelect = switchModule
                            )
                            Spacer(Modifier.weight(1f))
                        }

                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (focus) cs.primary.copy(alpha = 0.12f) else cs.background,
                            border = BorderStroke(1.dp, if (focus) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant),
                            modifier = Modifier.clickable {
                                haptics.tick()
                                focus = !focus
                                mobileShowStage = true
                            }
                        ) {
                            Text(
                                text = if (focus) "显示目录" else "专注",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (focus) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (focus) cs.primary else cs.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = cs.background,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier.clickable { showBankManager = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.primary)
                                Text(
                                    text = (if (narrowHeader) "题库" else "题库管理") + if (tasks.busy.isNotEmpty()) " · 处理中" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = cs.background,
                                border = BorderStroke(1.dp, cs.outlineVariant),
                                modifier = Modifier.clickable { topMenu = 3 }
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "更多选项", modifier = Modifier.size(18.dp))
                                }
                            }
                            DropdownMenu(expanded = topMenu == 3, onDismissRequest = { topMenu = 0 }) {
                                DropdownMenuItem(
                                    text = { Text("学习偏好设置") },
                                    leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(17.dp)) },
                                    onClick = { topMenu = 0; showPreferences = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("导出自测卷 · PDF / Word") },
                                    leadingIcon = { Icon(Icons.Default.IosShare, null, Modifier.size(17.dp)) },
                                    onClick = { topMenu = 0; paper=true }
                                )
                                DropdownMenuItem(
                                    text = { Text("试练示例 · 指标体系六项原则") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(17.dp)) },
                                    onClick = { topMenu = 0; preview() }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("刷新题库") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, null, Modifier.size(17.dp)) },
                                    onClick = {
                                        topMenu = 0
                                        store.reloadBank()
                                        feedback?.show("已刷新题库状态", KeJiStatusTone.NEUTRAL)
                                    }
                                )
                            }
                        }
                    }
                }
                if (narrowHeader) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        StudyModuleSegmentedPill(
                            selected = module,
                            scopedBank = all,
                            demo = demo,
                            compact = true,
                            onSelect = switchModule
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = cs.outlineVariant)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= KeJiLayout.WideContentMin
            val showStage = wide || mobileShowStage || demo
            if (active && (focus || demo || (!wide && mobileShowStage))) BackHandler {
                when { demo -> sample = null; focus -> focus = false; else -> mobileShowStage = false }
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (wide) 14.dp else 8.dp, vertical = if (wide) 14.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!demo && ((!focus && wide) || !showStage)) {
                    Surface(
                        modifier = Modifier.weight(if (wide) .275f else 1f).fillMaxHeight(),
                        shape = RoundedCornerShape(KeJiRadius.Container),
                        color = cs.surface,
                        border = BorderStroke(1.dp, cs.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (examOpen) "考前复习" else "复习导航",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("共 ${visible.size} 讲", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = { examOpen = !examOpen }) {
                                    Text(if (examOpen) "返回导航" else "考前复习")
                                }
                            }
                            if (examOpen) {
                                ExamOverview(all, today, visible.associate { it.id to it.title }, launch = { target ->
                                    val type = target.questionType
                                    val prior = tracks[type]
                                    val validIds = all.filter { it.questionType == type && it.id != target.id }.mapTo(hashSetOf()) { it.id }
                                    val retained = prior?.results.orEmpty().filterKeys { it in validIds }
                                    tracks[type] = StudyTrack(courseFilter, lessonFilter, note = target.noteId,
                                        question = target.id, results = retained)
                                    selectedModule = type
                                    mobileShowStage = true
                                    examOpen = false
                                }, source = { openStudySource(it) })
                            } else {
                                // 按复习紧迫度排序的 2x3 胶囊矩阵：到期、薄弱、新学优先
                                val orderedModes = listOf(
                                    2 to "到期",
                                    3 to "薄弱",
                                    1 to "新学",
                                    0 to "全部",
                                    4 to "收藏",
                                    5 to "掌握"
                                )
                                if (all.isEmpty() && showCovers) {
                                    Text(
                                        text = "选择一讲，查看课程讲义并生成考点。",
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                } else Column(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (rowIdx in 0..1) Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        for (colIdx in 0..2) {
                                            val (modeIdx, label) = orderedModes[rowIdx * 3 + colIdx]
                                            val count = typedQuestions.count { it.inStudyFilter(modeIdx, today, ::hasMisses) }
                                            val selected = track.retry.isEmpty() && queueMode == modeIdx
                                            val urgentDot = (modeIdx == 2 || modeIdx == 3) && count > 0
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = when {
                                                    selected -> cs.primary.copy(alpha = 0.12f)
                                                    else -> cs.background
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (selected) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.75f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(KeJiRadius.Control))
                                                    .clickable {
                                                        haptics.tick()
                                                        changeMode(modeIdx)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selected) cs.primary else cs.onSurface,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = count.toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (urgentDot || selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = when {
                                                            selected -> cs.primary
                                                            modeIdx == 3 && count > 0 -> keJiColors.warning
                                                            modeIdx == 2 && count > 0 -> cs.primary
                                                            else -> cs.onSurfaceVariant
                                                        },
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(color = cs.outlineVariant)
                                if (typedQuestions.isNotEmpty()) {
                                    MasteryMosaicStrip(
                                        questions = typedQuestions,
                                        currentQuestionId = realQuestion?.id,
                                        hasMisses = ::hasMisses,
                                        onTickHaptic = { haptics.tick() },
                                        onSelectQuestion = { chosenQ ->
                                            haptics.confirm()
                                            select(chosenQ.noteId, chosenQ.id)
                                        }
                                    )
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.7f))
                                }
                                if (track.retry.isNotEmpty()) TextButton(onClick = { changeMode(0) },
                                    shape = RoundedCornerShape(KeJiRadius.Control)) { Text("本轮薄弱重练 · 返回全部") }
                                val listing = visible.filter { n -> showCovers || displayQueue.any { it.noteId == n.id } }
                                if (listing.isEmpty()) Text("当前筛选没有考点", Modifier.padding(vertical = 16.dp), color = cs.onSurfaceVariant)
                                val directory = key(selectedModule, courseFilter, lessonFilter, queueMode) {
                                    androidx.compose.foundation.lazy.rememberLazyListState()
                                }
                                LaunchedEffect(currentNote?.id, directory, active) {
                                    val index = listing.indexOfFirst { it.id == currentNote?.id }
                                    if (active && index >= 0 && directory.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                                        directory.scrollToItem(index)
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    state = directory,
                                    contentPadding = PaddingValues(vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    itemsIndexed(listing, key = { _, n -> n.id }) { _, n ->
                                        val chosen = currentNote?.id == n.id && !sessionFinished
                                        val groups = displayQueue.filter { it.noteId == n.id }.groupBy { it.conceptName }
                                        var expanded by remember(n.id, chosen) { mutableStateOf(chosen) }
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Card),
                                            color = if (chosen) cs.background else Color.Transparent,
                                            border = if (chosen) BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)) else null,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            expanded = !expanded
                                                            if (!chosen || !wide || sessionFinished) select(n.id)
                                                        }
                                                        .padding(horizontal = 11.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    val metaLeft = if (courseFilter.isNotBlank()) {
                                                        if (groups.isEmpty()) (if (byLecture[n.id].isNullOrEmpty()) "待生成" else "本模块暂无题")
                                                        else (if (expanded) "▾ " else "▸ ") + "${groups.size} 个考点"
                                                    } else {
                                                        n.courseName + " · " + if (groups.isEmpty()) (if (byLecture[n.id].isNullOrEmpty()) "待生成" else "本模块暂无题") else (if (expanded) "▾ " else "▸ ") + "${groups.size} 个考点"
                                                    }
                                                    Text(
                                                        text = metaLeft,
                                                        fontSize = 12.sp,
                                                        color = if (chosen) cs.primary else cs.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = n.title.replace(n.courseName, "").trim(' ', '·', '「', '」').replace("「", "  "),
                                                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                                                        fontSize = 14.5.sp,
                                                        lineHeight = 20.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (expanded) groups.forEach { (title, list) ->
                                                    val here = chosen && q?.conceptName == title
                                                    Text(
                                                        text = (if (here) "●  " else if (list.any { it.isWeak }) "◐  " else if (list.all { it.isPracticed }) "✓  " else "○  ") + title,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { select(n.id, list.first().id) }
                                                            .background(if (here) cs.primary.copy(.09f) else Color.Transparent)
                                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                                        color = if (here) cs.primary else cs.onSurfaceVariant,
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 19.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (byLecture.values.flatten().isEmpty()) {
                                    TextButton(onClick = { preview() }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                        Text("试练示例 · 指标体系六项原则")
                                    }
                                }
                            }
                        }
                    }
                }
                if (showStage) Surface(
                    modifier = Modifier
                        .weight(if (wide && !focus && !demo) .725f else 1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(KeJiRadius.Container),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 1024.dp).fillMaxSize()) {
                        when {
                            demo && q == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                KeJiEmptyState(illustration = com.kejipad.app.R.drawable.kj_pages,
                                    title = "示例暂时无法加载", description = "可以继续使用自己的题库。",
                                    actionLabel = "返回正式练习", onAction = { sample = null })
                            }
                            demo && sampleFinished -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                KeJiEmptyState(illustration = com.kejipad.app.R.drawable.kj_pages,
                                    title = module.label + "示例完成",
                                    description = "示例不计入学习进度。可在上方选择另一种练法。",
                                    actionLabel = "返回正式练习", onAction = { sample = null })
                            }
                            !demo && sessionFinished -> StudySessionSummaryStage(
                                moduleLabel = selectedModule.label,
                                scopeTitle = courseFilter.ifBlank { semesterName },
                                completedCount = track.graded.size,
                                masteredCount = track.graded.count { it == StudyRating.MASTERED },
                                partialCount = track.graded.count { it == StudyRating.PARTIAL },
                                forgotCount = track.graded.count { it == StudyRating.FORGOT },
                                skippedCount = track.results.size - track.graded.size,
                                hasWeakToRetry = typedQuestions.any { it.id in track.weakIds },
                                onRetryWeak = { start(track.retryWeak(typedQuestions)) },
                                onRestartAll = { changeMode(0) }
                            )
                            q != null -> {
                                fun advance(rating: StudyRating?, missing: Set<String> = emptySet()) {
                                    if (demo) {
                                        sampleFinished = true
                                        return
                                    }
                                    // Ignore stale double taps and delayed choice callbacks after navigation.
                                    if (selectedModule != module || sample != null || (tracks[module] ?: StudyTrack()) != rawTrack) return
                                    undoStack.add(
                                        StudyUndoEntry(
                                            module = module,
                                            previousTrack = rawTrack,
                                            ratedQuestionId = q.id,
                                            prevReviewLevel = q.reviewLevel,
                                            prevNextDueDay = q.nextDueDay,
                                            prevUpdatedAt = q.updatedAt,
                                            prevMisses = store.misses(q)
                                        )
                                    )
                                    while (undoStack.size > 20) {
                                        undoStack.removeAt(0)
                                    }
                                    val next = track.advance(displayQueue, q, rating)
                                    if (rating != null) {
                                        store.rateBankQuestion(q, rating, today)
                                        if (q.rubricPoints.isNotEmpty()) store.rememberMisses(q, missing)
                                    }
                                    if (next.finished) answers.removeState(module.wire)
                                    tracks[module] = next
                                }
                                val viewQuestion = remember(q, noteById[q.noteId], demo) {
                                    if (demo) q else {
                                        val source = sourceFor(q)
                                        q.copy(matchedSec = source?.transcriptSec, sourceQuote = source?.takeUnless { it.recordHeadingOnly }?.quote.orEmpty())
                                    }
                                }
                                val stage: @Composable () -> Unit = {
                                    StudyPracticeStage(viewQuestion, if (demo) "区域分析与规划" else currentNote?.title.orEmpty(),
                                        if (demo) 1 else track.results.size + 1, if (demo) 1 else track.total(displayQueue),
                                        settings.studyClozeWordBankDefault, settings.studyShowClozeHint,
                                        settings.studyAutoAdvanceChoice && !demo && active && !showBankManager && !showPreferences && topMenu == 0,
                                        q.noteId in tasks.busy, !wide,
                                        { mobileShowStage = false; focus = false; sample = null },
                                        { if (demo) sample = null else openStudySource(q) },
                                        { showBankManager = true }, { if (!demo) store.toggleStar(q) },
                                        if (demo) null else ({
                                            if ((tracks[module] ?: StudyTrack()) == rawTrack && store.bankQuestions.any { it.id == q.id }) {
                                                store.archiveOrDelete(q)
                                                feedback?.show("已屏蔽此题", actionLabel = "撤销") {
                                                    store.restoreArchived(q)
                                                }
                                            }
                                        }),
                                        demo, if (demo) emptySet() else store.misses(q),
                                        { rating, missing -> advance(rating, missing) }, { advance(it) },
                                        note = if (demo) null else noteById[q.noteId],
                                        settings = settings,
                                        isActiveScreen = active && !showBankManager && !showPreferences && topMenu == 0,
                                        canUndo = !demo && undoStack.any { it.module == selectedModule },
                                        onUndo = ::performUndo,
                                        canStepQueue = !demo && pending.size > 1,
                                        onStepPrev = { stepQueue(-1) },
                                        onStepNext = { stepQueue(1) },
                                        onOpenSourceAt = { _, _ ->
                                            if (demo) sample = null else openStudySource(q)
                                        })
                                }
                                // A single draft slot per module; the question key invalidates it on navigation.
                                if (demo) key(module, q.id) { stage() }
                                else answers.SaveableStateProvider(module.wire) {
                                    key(q.id) { stage() }
                                }
                            }
                            currentNote != null && byLecture[currentNote.id].isNullOrEmpty() && showCovers ->
                                LectureCover(currentNote, currentNote.id.takeIf { it in tasks.busy }, { generate(listOf(currentNote)) },
                                    { openNote(currentNote.id) }, ::preview, if (!wide) ({ mobileShowStage = false; focus = false }) else null)
                            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                val emptyLecture = showCovers && currentNote != null
                                val otherLecture = displayQueue.firstOrNull()
                                KeJiEmptyState(illustration = com.kejipad.app.R.drawable.kj_pages,
                                    title = when {
                                        visible.isEmpty() -> "还没有课堂材料"
                                        emptyLecture -> "本讲暂无" + selectedModule.label + "题"
                                        else -> "当前筛选下暂无" + selectedModule.label + "题"
                                    },
                                    description = when {
                                        visible.isEmpty() -> "在知识库整理一节课，再来生成考点。"
                                        emptyLecture -> "可以换一讲，或在题库管理中重新编题。"
                                        else -> "回到本模块的全部题目，或更改课程与讲次。"
                                    },
                                    actionLabel = when {
                                        visible.isEmpty() -> "打开知识库"
                                        !emptyLecture -> "查看本模块全部题目"
                                        otherLecture != null -> "继续练习" + selectedModule.label
                                        else -> "题库管理"
                                    },
                                    onAction = {
                                        when {
                                            visible.isEmpty() -> openLibrary()
                                            !emptyLecture -> changeMode(0)
                                            otherLecture != null -> select(otherLecture.noteId, otherLecture.id)
                                            else -> showBankManager = true
                                        }
                                    })
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    if (active && showPreferences) {
        StudyPreferencesDialog(
            settings = settings,
            onClose = { showPreferences = false },
            onUpdate = { next ->
                AppRepository.updateSettings(context, next, reschedule = false)
            }
        )
    }

    // 题库管理弹窗
    if (active && showBankManager) {
        StudyBankManagerDialog(
            notes = visible.sortedByDescending { it.id == currentNote?.id },
            bankQuestions = store.bankQuestions,
            tasks = tasks,
            onClose = { showBankManager = false },
            onGenerateSingle = { generate(listOf(it)) },
            onBatchGenerateMissing = { generate(it) },
            onOpenNote = { noteId ->
                showBankManager = false
                openNote(noteId)
            }
        )
    }

}

@Composable
private fun CompactFilterPill(label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = cs.background,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp)
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun StudyPreferencesDialog(
    settings: AppSettings,
    onClose: () -> Unit,
    onUpdate: (AppSettings) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "学习偏好",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                HorizontalDivider(color = cs.outlineVariant)

                PrefSwitchRow("课后自动生成复习题", "仅处理开启后新完成的课堂。将课堂文字、课件识别内容与追问发给已配置模型，长课可能分多次计费。",
                    settings.studyAutoGenerate) { onUpdate(settings.copy(studyAutoGenerate = it)) }
                PrefSwitchRow(
                    title = "理解填空默认开启「词卡填空」",
                    subtitle = "点选任意空位后选词，也可以直接把词卡拖到空位。关闭后点按揭晓。",
                    checked = settings.studyClozeWordBankDefault,
                    onCheckedChange = { onUpdate(settings.copy(studyClozeWordBankDefault = it)) }
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                PrefSwitchRow(
                    title = "挖空默认显示简短语义提示",
                    subtitle = "关闭时题干仅保留纯净空括号（　　　），更接近真实试卷体验",
                    checked = settings.studyShowClozeHint,
                    onCheckedChange = { onUpdate(settings.copy(studyShowClozeHint = it)) }
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                PrefSwitchRow(
                    title = "辨析选择答对自动切下一题",
                    subtitle = "答对后只进入下一道选择题，最后一题进入结算；答错停留查看解析",
                    checked = settings.studyAutoAdvanceChoice,
                    onCheckedChange = { onUpdate(settings.copy(studyAutoAdvanceChoice = it)) }
                )
                Text(
                    text = "外接键盘快捷键：Space 揭晓/下一题 · 1-4 选词与自评 · P 听原声 · S 收藏。",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Text(
                    text = "如需自定义 AI 命题风格，可前往「设置 → Prompt 工作台 → 学习台命题」单独调整。",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PrefSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StudyBankManagerDialog(
    notes: List<ClassNote>,
    bankQuestions: List<StudyBankQuestion>,
    tasks: LectureTasks,
    onClose: () -> Unit,
    onGenerateSingle: (ClassNote) -> Unit,
    onBatchGenerateMissing: (List<ClassNote>) -> Unit,
    onOpenNote: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val byNote = remember(bankQuestions.toList()) { bankQuestions.groupBy { it.noteId } }
    val pendingNotes = remember(notes, byNote, tasks.busy) {
        notes.filter { n ->
            val existing = byNote[n.id].orEmpty()
            val hash = computeNoteSourceHash(n)
            n.id !in tasks.busy && (existing.isEmpty() || existing.none { it.sourceHash == hash })
        }
    }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "题库管理",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                TaskHistory(tasks)
                Text(
                    text = "按讲次发送课堂转写、课件文字、记录、课程讲义和相关追问至已配置模型。长课分段调用，可能产生多次费用；每批最多 5 讲。重编保留收藏和同名同题型进度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        enabled = pendingNotes.isNotEmpty(),
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        onClick = { onBatchGenerateMissing(pendingNotes) }
                    ) {
                        if (pendingNotes.isEmpty() && notes.any { it.id in tasks.busy }) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("正在增量构建…")
                        } else {
                            Icon(KeJiAiGlyphs.Practice, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("生成或更新 (${pendingNotes.size.coerceAtMost(5)} 讲)")
                        }
                    }

                }

                HorizontalDivider(color = cs.outlineVariant)

                LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 380.dp)) {
                    itemsIndexed(notes, key = { _, it -> it.id }) { _, note ->
                        val itemsForNote = byNote[note.id].orEmpty()
                        val currentHash = remember(note) {
                            StudyAiQuestionGenerator.computeNoteSourceHash(note)
                        }
                        val isOutdated = itemsForNote.isNotEmpty() && itemsForNote.none { it.sourceHash == currentHash }
                        val isBusy = note.id in tasks.busy

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).clickable { onOpenNote(note.id) },
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = note.courseName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                    when {
                                        isBusy -> KeJiStatusTag(tasks.latest[note.id]?.short ?: "处理中", KeJiStatusTone.NEUTRAL)
                                        tasks.latest[note.id]?.failed == true -> KeJiStatusTag("未完成", KeJiStatusTone.WARNING)
                                        itemsForNote.isEmpty() -> KeJiStatusTag("待生成", KeJiStatusTone.NEUTRAL)
                                        isOutdated -> KeJiStatusTag("题库可更新", KeJiStatusTone.WARNING)
                                        else -> KeJiStatusTag("已精编 ${itemsForNote.size} 题", KeJiStatusTone.SUCCESS)
                                    }
                                }
                            }
                            OutlinedButton(
                                enabled = !isBusy,
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                onClick = { onGenerateSingle(note) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(if (itemsForNote.isEmpty()) "AI 生成" else "重编", style = MaterialTheme.typography.labelMedium)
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


@Composable
private fun LectureCover(n: ClassNote, busy: String?, generate: () -> Unit, open: () -> Unit,
                         preview: () -> Unit, back: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val titles = remember(n) {
        val source = n.summaryMarkdown.ifBlank { n.lectureRecordMarkdown }
        source.lineSequence().map { it.trim() }.filter { it.startsWith("##") }
            .map { it.trimStart('#',' ').replace("**","").trim()
                .replace(Regex("""^[(（]?[一二三四五六七八九十0-9]+[.、．）)]\s*"""), "") }
            .filter { it.length in 3..55 && !Regex("作业|通知|课堂记录暂未|总结失败|签到|考勤|考核提醒|考试安排").containsMatchIn(it) }
            .distinct().take(5).toList()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (back != null) TextButton(onClick = back, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("‹  返回讲次目录") }
        Text(n.courseName + "    /    课堂复习", fontWeight = FontWeight.Bold, color = cs.primary, fontSize = 15.sp)
        Text(n.title.replace(n.courseName, "").trim(' ','·','「','」').replace("「","  ").ifBlank { n.title },
            fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Text(listOfNotNull(if (n.transcript.isNotEmpty()) "课堂转写" else null,
            if (n.attachments.any { it.visionAnalysis.isNotBlank() }) "课件文字" else null,
            if (n.lectureRecordMarkdown.isNotBlank()) "课堂记录" else null, if(n.summaryMarkdown.isNotBlank()) "课程讲义" else null)
            .joinToString("   ·   "), color = cs.onSurfaceVariant)
        HorizontalDivider(color = cs.outlineVariant)
        if (titles.isNotEmpty()) {
            Text("课程讲义", color = cs.primary, fontWeight = FontWeight.Bold)
            titles.forEachIndexed { i, title ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text((i+1).toString().padStart(2,'0'), color = cs.primary, fontWeight = FontWeight.Bold)
                    Text(title, fontSize = 17.sp, lineHeight = 25.sp)
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(cs.primary.copy(.055f), RoundedCornerShape(KeJiRadius.Container)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("从这节课开始复习", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("按完整考点保留成组的原则、分类和步骤。一次生成，挖空、选择、背诵可分开练习。",
                fontSize = 16.sp, lineHeight = 26.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(enabled = busy == null, onClick = generate, shape = RoundedCornerShape(KeJiRadius.Control)) { Text(if (busy == n.id) "正在整理本讲…" else "生成本讲考点") }
                TextButton(onClick = open, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("阅读课堂笔记") }
                TextButton(onClick = preview, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("先试练示例  ›") }
            }
            if (busy == n.id) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("生成时将课堂文字、课件识别内容和相关追问发送给已配置的 AI。长课分段处理，可能产生多次调用费用。", color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp)
        }
    }
}

internal fun principleExample(): List<StudyBankQuestion> {
    val source = "指标体系应围绕区域评价的核心目标设定。"
    val note = ClassNote("__example", "区域分析与规划", "示例", "", "", summaryMarkdown = source)
    return StudyAiQuestionGenerator.parseConcepts("""
        [{"conceptName":"区域综合评价指标体系的构建原则",
        "chapterTitle":"复习示例","sourceQuote":"指标体系应围绕区域评价的核心目标设定。",
        "stem":"构建区域综合评价指标体系时，应遵循哪六项原则？请分别说明其含义。",
        "points":[
        {"term":"目的性","meaning":"选取指标时，应围绕评价所要解决的核心问题。"},
        {"term":"完备性","meaning":"覆盖评价对象的主要方面，不遗漏关键维度。"},
        {"term":"可操作性","meaning":"所需数据能够取得，计算和实际应用可行。"},
        {"term":"独立性","meaning":"减少指标之间的信息重叠，避免重复计量。"},
        {"term":"显著性","meaning":"能有效区分不同区域，反映关键差异。"},
        {"term":"动态性","meaning":"能反映评价对象随时间发生的变化。"}],
        "explanation":"构建指标时先确定评价目的和覆盖范围，再核实数据取得与比较条件。漏掉维度会削弱完备性，重复计量则使某项权重失真，两者的判断方向相反。",
        "cloze":{"template":"评价方案已覆盖全部重要维度，但部分指标没有可靠的数据来源，首先需要改善指标的{{1|可操作性|}}。","distractors":["完备性","独立性"],"explanation":"指标缺少可获得的数据，就无法实际计算，直接影响可操作性。题中已说明覆盖全面，可以排除完备性，也没有指标重复计量的证据。"},
        "choice":{"stem":"某市同时选取多个衡量同一特征、信息高度重复的评价指标，主要违背了哪项原则？",
        "options":["完备性","独立性","动态性","可操作性"],"correctIndex":1,"correctAnswer":"独立性","explanation":"同一特征被多次计量，相当于额外提高这一维度的权重，因此违反独立性。完备性考查是否遗漏重要方面，增加同义指标并不能补足缺失的维度。",
        "optionReasons":["强调覆盖范围，不是增加重复指标。","重复计量会放大同一特征的权重。","关注随时间发生的变化。","关注获取数据和实施计算的可行性。"]}}]
    """.trimIndent(), "preview", note, source).sortedBy { it.questionType.ordinal }
}

/** Scoped segmented mode pill integrated directly in the Study Desk header. */
@Composable
private fun StudyModuleSegmentedPill(
    selected: StudyQuestionType,
    scopedBank: List<StudyBankQuestion>,
    demo: Boolean,
    compact: Boolean,
    onSelect: (StudyQuestionType) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = cs.background,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .padding(3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudyQuestionType.entries.forEach { type ->
                val chosen = type == selected
                val questions = scopedBank.filter { it.questionType == type }
                val countSuffix = if (!demo && !compact) {
                    " ${questions.count { it.isPracticed }}/${questions.size}"
                } else ""
                Surface(
                    modifier = Modifier.selectable(
                        selected = chosen,
                        role = Role.Tab,
                        onClick = { onSelect(type) }
                    ),
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (chosen) cs.primary else Color.Transparent
                ) {
                    Text(
                        text = type.label + countSuffix,
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (chosen) cs.onPrimary else cs.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 10.dp else 12.dp,
                            vertical = if (compact) 5.dp else 6.dp
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasteryMosaicStrip(
    questions: List<StudyBankQuestion>,
    currentQuestionId: String?,
    hasMisses: (StudyBankQuestion) -> Boolean,
    onTickHaptic: () -> Unit,
    onSelectQuestion: (StudyBankQuestion) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val visibleCells = remember(questions) { questions.take(64) }
    val masteredCount = remember(questions) {
        questions.count { it.isPracticed && !it.isWeak && !hasMisses(it) }
    }
    val cellBounds = remember(visibleCells) { mutableStateMapOf<Int, Rect>() }
    var scrubbingIdx by remember(visibleCells) { mutableIntStateOf(-1) }
    val previewQ = visibleCells.getOrNull(scrubbingIdx) ?: visibleCells.firstOrNull { it.id == currentQuestionId }

    fun findCellAt(pos: androidx.compose.ui.geometry.Offset): Int {
        cellBounds.entries.forEach { (idx, rect) ->
            if (pos.x in (rect.left - 3f)..(rect.right + 3f) &&
                pos.y in (rect.top - 3f)..(rect.bottom + 3f)
            ) {
                return idx
            }
        }
        return -1
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (scrubbingIdx >= 0 && previewQ != null) previewQ.conceptName else "掌握度卷轴",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (scrubbingIdx >= 0) FontWeight.SemiBold else FontWeight.Medium,
                color = if (scrubbingIdx >= 0) cs.primary else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$masteredCount/${questions.size}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (masteredCount == questions.size && questions.isNotEmpty()) keJiColors.success else cs.primary
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(visibleCells) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val hit = findCellAt(startOffset)
                            if (hit >= 0 && hit != scrubbingIdx) {
                                scrubbingIdx = hit
                                onTickHaptic()
                            }
                        },
                        onDrag = { change, _ ->
                            val hit = findCellAt(change.position)
                            if (hit >= 0 && hit != scrubbingIdx) {
                                scrubbingIdx = hit
                                onTickHaptic()
                            }
                        },
                        onDragEnd = {
                            visibleCells.getOrNull(scrubbingIdx)?.let(onSelectQuestion)
                            scrubbingIdx = -1
                        },
                        onDragCancel = {
                            scrubbingIdx = -1
                        }
                    )
                }
        ) {
            visibleCells.forEachIndexed { idx, q ->
                val isCurrent = q.id == currentQuestionId
                val isHover = idx == scrubbingIdx
                val cellColor = when {
                    q.isWeak || hasMisses(q) -> keJiColors.warning
                    q.isPracticed && q.reviewLevel >= 2 -> keJiColors.success
                    q.isPracticed -> cs.primary.copy(alpha = 0.72f)
                    else -> cs.outlineVariant.copy(alpha = 0.6f)
                }
                Box(
                    modifier = Modifier
                        .size(if (isHover) 13.dp else 11.dp)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) cellBounds[idx] = coords.boundsInParent()
                        }
                        .clip(RoundedCornerShape(3.dp))
                        .background(cellColor)
                        .then(
                            if (isCurrent || isHover) {
                                Modifier.border(
                                    width = 1.5.dp,
                                    color = if (isHover) cs.primary else cs.onSurface,
                                    shape = RoundedCornerShape(3.dp)
                                )
                            } else Modifier
                        )
                        .clickable { onSelectQuestion(q) }
                )
            }
        }
    }
}
