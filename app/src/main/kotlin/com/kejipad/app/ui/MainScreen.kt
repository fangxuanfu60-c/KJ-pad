package com.kejipad.app.ui

import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.toSize
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.components.KeJiAlertDialog
import android.content.Intent
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.kejipad.app.ui.components.keJiPressScale
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.ui.components.CommandPaletteDialog
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.rememberKeJiHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.kejipad.app.ui.components.KeJiFeedbackController
import com.kejipad.app.ui.components.KeJiSnackbarHost
import com.kejipad.app.ui.components.LocalKeJiMotionAllowed
import com.kejipad.app.ui.components.rememberKeJiMotionAllowed
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.LocalSelectionClearController
import com.kejipad.app.ui.components.SelectionClearController
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kejipad.app.R
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.LocalKeJiUnobscuredWindowHeight
import com.kejipad.app.ui.theme.KeJiRadius

@Composable
fun MainAppScreen(
    initialTab: Int = 0,
    onTabChanged: (Int) -> Unit = {},
    onRequestMicAndNotif: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberKeJiHaptics()
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var lastTabChange by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var quickTabChange by remember { mutableStateOf(false) }
    fun selectFromBar(index: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        quickTabChange = now - lastTabChange < 240L
        lastTabChange = now
        selectedTab = index
    }
    LaunchedEffect(selectedTab, quickTabChange) {
        if (quickTabChange) {
            kotlinx.coroutines.delay(245L)
            quickTabChange = false
        }
    }
    var showCommandPalette by rememberSaveable { mutableStateOf(false) }
    var notesCourseFilter by rememberSaveable { mutableStateOf("全部") }
    var notesFilterNonce by rememberSaveable { mutableIntStateOf(0) }
    var notesTargetNoteId by rememberSaveable { mutableStateOf("") }
    var notesTargetSeekSec by rememberSaveable { mutableStateOf<Int?>(null) }
    var notesTargetQuote by rememberSaveable { mutableStateOf("") }
    var notesTargetSemesterId by rememberSaveable { mutableStateOf("") }
    var notesTargetRecordBlock by rememberSaveable { mutableStateOf<Int?>(null) }
    var notesFromStudyConcept by rememberSaveable { mutableStateOf("") }
    var notesTargetNonce by rememberSaveable { mutableIntStateOf(0) }
    var studyTargetCourse by rememberSaveable { mutableStateOf("") }
    var studyTargetNoteId by rememberSaveable { mutableStateOf("") }
    var studyTargetQuestionId by rememberSaveable { mutableStateOf("") }
    var studyTargetNonce by rememberSaveable { mutableIntStateOf(0) }
    var folderRequest by rememberSaveable { mutableStateOf("") }
    val visitedTabs = remember { mutableStateMapOf<Int, Boolean>().apply { put(initialTab.coerceIn(0, 5), true) } }
    LaunchedEffect(selectedTab) {
        visitedTabs[selectedTab.coerceIn(0, 5)] = true
    }
    val studyRevision by AppRepository.studyRevision.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val notes by AppRepository.notes.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val loadErrorMsg by AppRepository.loadErrorMessage.collectAsState()
    val storageErrorMsg by AppRepository.storageErrorMessage.collectAsState()
    val paletteStudyQuestions by androidx.compose.runtime.produceState(
        initialValue = emptyList<StudyBankQuestion>(),
        key1 = activeSemester.id,
        key2 = studyRevision,
        key3 = showCommandPalette
    ) {
        if (showCommandPalette) {
            value = withContext(Dispatchers.IO) {
                AppRepository.loadStudyBankQuestions(context, activeSemester.id)
            }
        }
    }

    LaunchedEffect(initialTab) {
        if (initialTab in 0..5) {
            selectedTab = initialTab
        }
    }
    LaunchedEffect(selectedTab) {
        onTabChanged(selectedTab)
    }

    loadErrorMsg?.let { msg ->
        KeJiAlertDialog(
            onDismissRequest = { AppRepository.clearLoadErrorMessage() },
            title = { Text("数据文件保护提示", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { AppRepository.clearLoadErrorMessage() }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("我知道了") }
            }
        )
    }

    storageErrorMsg?.let { msg ->
        KeJiAlertDialog(
            onDismissRequest = { AppRepository.clearStorageErrorMessage() },
            title = { Text("本地保存异常警告", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { AppRepository.clearStorageErrorMessage() }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("我知道了") }
            }
        )
    }

    val navItems = listOf(
        Triple(5, "学习台", com.kejipad.app.R.drawable.kj_study),
        Triple(0, "课表", com.kejipad.app.R.drawable.kj_calendar),
        Triple(1, "知识库", com.kejipad.app.R.drawable.kj_book),
        Triple(2, "录音台", com.kejipad.app.R.drawable.kj_mic),
        Triple(3, "文件库", com.kejipad.app.R.drawable.kj_folder)
    )

    fun launchAlertPreview() {
        val target = ClassAlarmScheduler.resolveNextAlertCourse(
            courses = courses,
            currentWeek = AppRepository.resolveEffectiveWeek(activeSemester),
            leadMinutes = settings.leadMinutes
        )
        val targetId = target?.id.orEmpty()
        context.startActivity(
            Intent(context, PreClassAlertActivity::class.java).apply {
                putExtra(ClassAlarmScheduler.EXTRA_COURSE_ID, targetId)
            }
        )
    }

    val selectionClearController = remember { SelectionClearController() }
    val snackbarHostState = remember { SnackbarHostState() }
    val feedbackScope = rememberCoroutineScope()
    val feedbackController = remember(snackbarHostState, feedbackScope) {
        KeJiFeedbackController(snackbarHostState, feedbackScope)
    }
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    LaunchedEffect(selectedTab) {
        selectionClearController.clearIfActive()
        focusManager.clearFocus(force = true)
    }

    val motionAllowed by rememberKeJiMotionAllowed()
    val safeSystemBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    CompositionLocalProvider(
        LocalSelectionClearController provides selectionClearController,
        LocalKeJiFeedback provides feedbackController,
        LocalKeJiMotionAllowed provides motionAllowed
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(safeSystemBars.only(WindowInsetsSides.Horizontal))
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown &&
                        (ev.isCtrlPressed || ev.isMetaPressed) &&
                        ev.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_K
                    ) {
                        showCommandPalette = !showCommandPalette
                        true
                    } else false
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) rootCoords = coords
                }
                .pointerInput(selectionClearController, density) {
                    val handleMarginPx = with(density) { 40.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val activeCoords = selectionClearController.activeCoords
                        val rCoords = rootCoords
                        if (selectionClearController.activeSession != null) {
                            val insideActive = if (activeCoords != null && activeCoords.isAttached && rCoords != null && rCoords.isAttached) {
                                val winPos = rCoords.localToWindow(down.position)
                                val rect = activeCoords.boundsInWindow()
                                winPos.x >= rect.left - handleMarginPx &&
                                    winPos.x <= rect.right + handleMarginPx &&
                                    winPos.y >= rect.top - handleMarginPx &&
                                    winPos.y <= rect.bottom + handleMarginPx
                            } else false
                            if (!insideActive) {
                                selectionClearController.clearIfActive()
                                focusManager.clearFocus(force = true)
                            }
                        }
                    }
                }
        ) {
        val isTabletWide = KeJiLayout.useNavigationRail(maxWidth)

        CompositionLocalProvider(LocalKeJiUnobscuredWindowHeight provides maxHeight) {
        if (isTabletWide) {
            Row(modifier = Modifier.fillMaxSize().imePadding()) {
                NavigationRail(
                    modifier = Modifier.width(KeJiLayout.NavigationRailWidth),
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = safeSystemBars.only(WindowInsetsSides.Vertical),
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(KeJiRadius.Card))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.78f))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = "课记 Pad",
                                    modifier = Modifier.size(64.dp)
                                )
                            }
                            IconButton(onClick = { showCommandPalette = true }) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "快速跳转 (Ctrl+K)",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                ) {
                    val navBounds = remember { mutableStateMapOf<Int, Rect>() }
                    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = .09f)
                    val destination = navBounds[selectedTab]
                    val railRect = if (destination != null) androidx.compose.animation.core.animateRectAsState(
                        destination, tween(if (quickTabChange) 96 else 195, easing = FastOutSlowInEasing), label = "railSelection"
                    ) else null
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).drawBehind {
                            railRect?.value?.let { rect ->
                                drawRoundRect(highlight, rect.topLeft, rect.size, CornerRadius(14.dp.toPx()))
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Top)
                    ) {
                        navItems.forEach { (idx, label, icon) ->
                            val selected = selectedTab == idx
                            val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                modifier = Modifier
                                    .width(60.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .onPlaced { navBounds[idx] = Rect(it.positionInParent(), it.size.toSize()) }
                                    .selectable(selected, role = androidx.compose.ui.semantics.Role.Tab) {
                                        if (!selected) {
                                            selectFromBar(idx)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val emphasis = animateFloatAsState(if (selected) 1.08f else 1f,
                                    androidx.compose.animation.core.spring(dampingRatio = .82f, stiffness = 570f), label = "railIcon")
                                Icon(painterResource(icon), null, Modifier.size(24.dp).graphicsLayer {
                                    scaleX = emphasis.value
                                    scaleY = emphasis.value
                                }, tint = ink)
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ink,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    AmbientPipelineCapsule(
                        isSettingsSelected = selectedTab == 4,
                        onOpenRecorder = { selectedTab = 2 },
                        onOpenNotes = { selectedTab = 1 },
                        onOpenSettings = { selectedTab = 4 },
                        onOpenCommandPalette = { showCommandPalette = true }
                    )
                }
                VerticalDivider(thickness = KeJiLayout.NavigationDividerWidth, color = MaterialTheme.colorScheme.outlineVariant)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(safeSystemBars.only(WindowInsetsSides.Vertical))
                ) {
                    KeepAliveTabHost(
                        selectedTab = selectedTab, quick = quickTabChange,
                        visitedTabs = visitedTabs,
                        onNavigate = { selectedTab = it },
                        folderRequest = folderRequest,
                        requestFolder = { folderRequest = it },
                        onOpenRecorder = { selectedTab = 2 },
                        onOpenNoteForCourse = { name ->
                            notesCourseFilter = name
                            notesFilterNonce++
                            selectedTab = 1
                        },
                        onNotesToDefault = {
                            notesCourseFilter = "全部"
                            selectedTab = 1
                        },
                        onOpenNoteById = { noteId ->
                            if (noteId.isNotBlank()) {
                                notesTargetNoteId = noteId
                                notesTargetSeekSec = null
                                notesTargetQuote = ""
                                notesFromStudyConcept = ""
                                notesTargetNonce++
                            } else {
                                notesCourseFilter = "全部"
                            }
                            selectedTab = 1
                        },
                        onOpenNoteAt = { source, concept ->
                            notesTargetNoteId = source.noteId
                            notesTargetSemesterId = source.semesterId
                            notesTargetRecordBlock = source.recordBlockIdx
                            notesTargetSeekSec = source.transcriptSec
                            notesTargetQuote = source.quote
                            notesFromStudyConcept = concept
                            notesTargetNonce++
                            selectedTab = 1
                        },
                        onReturnToStudy = {
                            notesFromStudyConcept = ""
                            selectedTab = 5
                        },
                        onOpenStudyForNote = { courseName, noteId ->
                            studyTargetCourse = courseName
                            studyTargetNoteId = noteId
                            studyTargetQuestionId = ""
                            studyTargetNonce++
                            notesFromStudyConcept = ""
                            selectedTab = 5
                        },
                        notesCourseFilter = notesCourseFilter,
                        notesFilterNonce = notesFilterNonce,
                        notesTargetNoteId = notesTargetNoteId,
                        notesTargetSeekSec = notesTargetSeekSec,
                        notesTargetQuote = notesTargetQuote,
                        notesTargetSemesterId = notesTargetSemesterId,
                        notesTargetRecordBlock = notesTargetRecordBlock,
                        notesFromStudyConcept = notesFromStudyConcept,
                        notesTargetNonce = notesTargetNonce,
                        studyTargetCourse = studyTargetCourse,
                        studyTargetNoteId = studyTargetNoteId,
                        studyTargetQuestionId = studyTargetQuestionId,
                        studyTargetNonce = studyTargetNonce,
                        onRequestMicAndNotif = onRequestMicAndNotif,
                        onTestAlert = ::launchAlertPreview
                    )
                    KeJiSnackbarHost(
                        controller = feedbackController,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.imePadding(),
                contentWindowInsets = safeSystemBars.only(WindowInsetsSides.Vertical),
                snackbarHost = { KeJiSnackbarHost(controller = feedbackController) },
                topBar = {
                    NarrowUtilityTopBar(
                        isSettingsSelected = selectedTab == 4,
                        onOpenRecorder = { selectedTab = 2 },
                        onOpenNotes = { selectedTab = 1 },
                        onOpenSettings = { selectedTab = 4 },
                        onOpenCommandPalette = { showCommandPalette = true }
                    )
                },
                bottomBar = {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = safeSystemBars.only(WindowInsetsSides.Bottom)
                        ) {
                            val barColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            navItems.forEach { (idx, label, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = {
                                        if (selectedTab != idx) {
                                            selectFromBar(idx)
                                        }
                                    },
                                    colors = barColors,
                                    icon = { Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = label) },
                                    label = { Text(label, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
                    KeepAliveTabHost(
                        selectedTab = selectedTab, quick = quickTabChange,
                        visitedTabs = visitedTabs,
                        onNavigate = { selectedTab = it },
                        folderRequest = folderRequest,
                        requestFolder = { folderRequest = it },
                        onOpenRecorder = { selectedTab = 2 },
                        onOpenNoteForCourse = { name ->
                            notesCourseFilter = name
                            notesFilterNonce++
                            selectedTab = 1
                        },
                        onNotesToDefault = {
                            notesCourseFilter = "全部"
                            selectedTab = 1
                        },
                        onOpenNoteById = { noteId ->
                            if (noteId.isNotBlank()) {
                                notesTargetNoteId = noteId
                                notesTargetSeekSec = null
                                notesTargetQuote = ""
                                notesFromStudyConcept = ""
                                notesTargetNonce++
                            } else {
                                notesCourseFilter = "全部"
                            }
                            selectedTab = 1
                        },
                        onOpenNoteAt = { source, concept ->
                            notesTargetNoteId = source.noteId
                            notesTargetSemesterId = source.semesterId
                            notesTargetRecordBlock = source.recordBlockIdx
                            notesTargetSeekSec = source.transcriptSec
                            notesTargetQuote = source.quote
                            notesFromStudyConcept = concept
                            notesTargetNonce++
                            selectedTab = 1
                        },
                        onReturnToStudy = {
                            notesFromStudyConcept = ""
                            selectedTab = 5
                        },
                        onOpenStudyForNote = { courseName, noteId ->
                            studyTargetCourse = courseName
                            studyTargetNoteId = noteId
                            studyTargetQuestionId = ""
                            studyTargetNonce++
                            notesFromStudyConcept = ""
                            selectedTab = 5
                        },
                        notesCourseFilter = notesCourseFilter,
                        notesFilterNonce = notesFilterNonce,
                        notesTargetNoteId = notesTargetNoteId,
                        notesTargetSeekSec = notesTargetSeekSec,
                        notesTargetQuote = notesTargetQuote,
                        notesTargetSemesterId = notesTargetSemesterId,
                        notesTargetRecordBlock = notesTargetRecordBlock,
                        notesFromStudyConcept = notesFromStudyConcept,
                        notesTargetNonce = notesTargetNonce,
                        studyTargetCourse = studyTargetCourse,
                        studyTargetNoteId = studyTargetNoteId,
                        studyTargetQuestionId = studyTargetQuestionId,
                        studyTargetNonce = studyTargetNonce,
                        onRequestMicAndNotif = onRequestMicAndNotif,
                        onTestAlert = ::launchAlertPreview
                    )
                }
            }
        }
        }
        if (showCommandPalette) {
            val paletteRecState by RecordingSessionManager.state.collectAsState()
            CommandPaletteDialog(
                courses = courses,
                notes = notes,
                studyQuestions = paletteStudyQuestions,
                isRecording = paletteRecState.isRecording,
                onDismiss = { showCommandPalette = false },
                onNavigateTab = { selectedTab = it },
                onOpenNote = { noteId ->
                    notesTargetNoteId = noteId
                    notesTargetSeekSec = null
                    notesTargetQuote = ""
                    notesFromStudyConcept = ""
                    notesTargetNonce++
                    selectedTab = 1
                },
                onOpenCourseNotes = { courseName ->
                    notesCourseFilter = courseName
                    notesFilterNonce++
                    selectedTab = 1
                },
                onOpenStudyQuestion = { courseName, noteId, questionId ->
                    studyTargetCourse = courseName
                    studyTargetNoteId = noteId
                    studyTargetQuestionId = questionId
                    studyTargetNonce++
                    notesFromStudyConcept = ""
                    selectedTab = 5
                }
            )
        }
    }
    }
}

@Composable
private fun AmbientPipelineCapsule(
    isSettingsSelected: Boolean,
    onOpenRecorder: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCommandPalette: () -> Unit
) {
    val recState by RecordingSessionManager.state.collectAsState()
    val pendingJobs by AppRepository.pendingJobs.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activeJobs = remember(pendingJobs) { pendingJobs.filter { it.state != "FAILED" } }
    val hasJobs = activeJobs.isNotEmpty() || !recState.pipelineStatus.isNullOrBlank()
    val isLiveRecording = recState.isRecording && !recState.isPaused
    val stage = ambientPipelineStage(recState.isRecording, recState.isPaused, recState.pipelineStatus,
        (activeJobs.firstOrNull() ?: pendingJobs.firstOrNull())?.state, activeJobs.size)
    val timerText = remember(recState.elapsedSec) {
        val m = recState.elapsedSec / 60
        val s = recState.elapsedSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)) {
        Surface(
            modifier = Modifier.width(68.dp).padding(vertical = 10.dp),
            shape = RoundedCornerShape(KeJiRadius.Card),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(
                1.dp,
                when {
                    isSettingsSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    isLiveRecording || hasJobs -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = true }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AmbientStatusIndicator(
                        isLiveRecording = isLiveRecording,
                        isRecording = recState.isRecording,
                        hasJobs = hasJobs,
                        isFailed = stage == "待重试"
                    )
                    PipelineStageLabel(stage, timerText, compact = false)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSettingsSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else Color.Transparent
                        )
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "设置",
                        tint = if (isSettingsSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "设置",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (isSettingsSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSettingsSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        PipelineStatusDropdownMenu(
            expanded = expanded,
            onDismiss = { expanded = false },
            recState = recState,
            pendingJobs = pendingJobs,
            timerText = timerText,
            onOpenRecorder = onOpenRecorder,
            onOpenNotes = onOpenNotes,
            onDismissPendingJob = { nid -> AppRepository.removePendingJob(context, nid) },
            onOpenCommandPalette = onOpenCommandPalette
        )
    }
}

@Composable
private fun NarrowUtilityTopBar(
    isSettingsSelected: Boolean,
    onOpenRecorder: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCommandPalette: () -> Unit
) {
    val recState by RecordingSessionManager.state.collectAsState()
    val pendingJobs by AppRepository.pendingJobs.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activeJobs = remember(pendingJobs) { pendingJobs.filter { it.state != "FAILED" } }
    val hasJobs = activeJobs.isNotEmpty() || !recState.pipelineStatus.isNullOrBlank()
    val isLiveRecording = recState.isRecording && !recState.isPaused
    val stage = ambientPipelineStage(recState.isRecording, recState.isPaused, recState.pipelineStatus,
        (activeJobs.firstOrNull() ?: pendingJobs.firstOrNull())?.state, activeJobs.size)
    val timerText = remember(recState.elapsedSec) {
        String.format(Locale.US, "%02d:%02d", recState.elapsedSec / 60, recState.elapsedSec % 60)
    }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().windowInsetsPadding(
            WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
        )) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "课记 Pad",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            1.dp,
                            if (recState.isRecording || hasJobs) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.clickable { expanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            AmbientStatusIndicator(
                                isLiveRecording = isLiveRecording,
                                isRecording = recState.isRecording,
                                hasJobs = hasJobs,
                                isFailed = stage == "待重试"
                            )
                            PipelineStageLabel(stage, timerText, compact = true)
                        }
                    }
                    PipelineStatusDropdownMenu(
                        expanded = expanded,
                        onDismiss = { expanded = false },
                        recState = recState,
                        pendingJobs = pendingJobs,
                        timerText = timerText,
                        onOpenRecorder = onOpenRecorder,
                        onOpenNotes = onOpenNotes,
                        onDismissPendingJob = { nid -> AppRepository.removePendingJob(context, nid) },
                        onOpenCommandPalette = onOpenCommandPalette
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.clickable(onClick = onOpenCommandPalette)
                ) {
                    Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "极速跳转",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (isSettingsSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.background,
                    border = BorderStroke(
                        1.dp,
                        if (isSettingsSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.clickable(onClick = onOpenSettings)
                ) {
                    Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "设置",
                            tint = if (isSettingsSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun PipelineStageLabel(stage: String, timerText: String, compact: Boolean) {
    val motionAllowed = LocalKeJiMotionAllowed.current
    val accessibleStage = ambientPipelineDisplay(stage, timerText, compact = true)
    // Expose only the current stage, not both copies during the visual transition.
    Box(Modifier.clearAndSetSemantics { text = AnnotatedString(accessibleStage) }) {
        val label: @Composable (String) -> Unit = { visibleStage ->
            Text(
                text = ambientPipelineDisplay(visibleStage, timerText, compact),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = when (visibleStage) {
                    "待重试" -> MaterialTheme.colorScheme.error
                    "已暂停" -> keJiColors.warning
                    "就绪" -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        }
        if (motionAllowed) {
            AnimatedContent(
                targetState = stage, // A changing clock/message does not replay the transition.
                modifier = Modifier.clipToBounds(),
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    (fadeIn(tween(155)) + slideInVertically(tween(155, easing = FastOutSlowInEasing)) { it / 3 } togetherWith
                        (fadeOut(tween(105)) + slideOutVertically(tween(105)) { -it / 4 }))
                        .using(SizeTransform(clip = true) { _, _ -> snap() })
                },
                label = "ambientPipelineStage"
            ) { label(it) }
        } else {
            label(stage)
        }
    }
}

@Composable
private fun AmbientStatusIndicator(
    isLiveRecording: Boolean,
    isRecording: Boolean,
    hasJobs: Boolean,
    isFailed: Boolean
) {
    val motionAllowed = LocalKeJiMotionAllowed.current
    Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
        if (motionAllowed && hasJobs && !isRecording && !isFailed) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.8.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else if (motionAllowed && isLiveRecording) {
            val breathTransition = rememberInfiniteTransition(label = "liveDotBreath")
            val breathAlpha = breathTransition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "dotAlpha"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = breathAlpha.value }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        } else {
            val dotColor = when {
                isFailed -> MaterialTheme.colorScheme.error
                isLiveRecording || hasJobs -> MaterialTheme.colorScheme.primary
                isRecording -> keJiColors.warning
                else -> keJiColors.success
            }
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        }
    }
}

@Composable
private fun PipelineStatusDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    recState: com.kejipad.app.service.RecordingUiState,
    pendingJobs: List<com.kejipad.app.model.PendingTranscriptionJob>,
    timerText: String,
    onOpenRecorder: () -> Unit,
    onOpenNotes: () -> Unit,
    onDismissPendingJob: (String) -> Unit,
    onOpenCommandPalette: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 240.dp, max = 320.dp)
    ) {
        DropdownMenuItem(
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (recState.isRecording) {
                            "录音台 · ${recState.courseName} ($timerText)"
                        } else {
                            "课堂录音台 · 当前就绪"
                        },
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (recState.isRecording) "点击回到实时转写与板书抓拍" else "随时开始课堂收音与双文档整理",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            trailingIcon = {
                KeJiStatusTag(
                    text = if (recState.isRecording) "进行中" else "打开",
                    tone = if (recState.isRecording) KeJiStatusTone.PRIMARY else KeJiStatusTone.NEUTRAL
                )
            },
            onClick = {
                onDismiss()
                onOpenRecorder()
            }
        )
        if (pendingJobs.isNotEmpty() || !recState.pipelineStatus.isNullOrBlank()) {
            HorizontalDivider()
            recState.pipelineStatus?.takeIf { it.isNotBlank() }?.let { statusMsg ->
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("实时处理管线", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(statusMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    trailingIcon = { KeJiStatusTag("${(recState.pipelineProgress * 100).toInt()}%", KeJiStatusTone.PRIMARY) },
                    onClick = {
                        onDismiss()
                        onOpenRecorder()
                    }
                )
            }
            pendingJobs.take(3).forEach { job ->
                val isFailed = job.state == "FAILED"
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("第 ${job.week} 周 · ${job.courseName.ifBlank { "后台任务" }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (isFailed) job.lastError.ifBlank { "转写失败，可前往知识库重试" }
                                else "正在异步转写与整理双文档 (${job.durationSec / 60} 分钟)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            KeJiStatusTag(
                                text = if (isFailed) "失败" else "查看",
                                tone = if (isFailed) KeJiStatusTone.WARNING else KeJiStatusTone.PRIMARY
                            )
                            if (isFailed) {
                                IconButton(
                                    onClick = { onDismissPendingJob(job.noteId) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "清除失败记录",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        onDismiss()
                        onOpenNotes()
                    }
                )
            }
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("极速命令面板 (Ctrl + K)") },
            leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
            onClick = {
                onDismiss()
                onOpenCommandPalette()
            }
        )
    }
}

/**
 * 首访常驻保活页面槽位：各主 Tab 首次访问后保留在 Compose 树中，切换时通过自定义布局隐藏非活动页面（零像素绘制、零触摸分发、零销毁重建）。
 */
@Composable
private fun KeepAliveTabHost(
    selectedTab: Int, quick: Boolean,
    visitedTabs: Map<Int, Boolean>,
    onNavigate: (Int) -> Unit,
    folderRequest: String,
    requestFolder: (String) -> Unit,
    onOpenRecorder: () -> Unit,
    onOpenNoteForCourse: (String) -> Unit,
    onNotesToDefault: () -> Unit,
    onOpenNoteById: (String) -> Unit,
    onOpenNoteAt: (StudyNoteSource, String) -> Unit,
    onReturnToStudy: () -> Unit,
    onOpenStudyForNote: (String, String) -> Unit,
    notesCourseFilter: String,
    notesFilterNonce: Int,
    notesTargetNoteId: String,
    notesTargetSeekSec: Int?,
    notesTargetQuote: String,
    notesTargetSemesterId: String,
    notesTargetRecordBlock: Int?,
    notesFromStudyConcept: String,
    notesTargetNonce: Int,
    studyTargetCourse: String,
    studyTargetNoteId: String,
    studyTargetQuestionId: String,
    studyTargetNonce: Int,
    onRequestMicAndNotif: () -> Unit,
    onTestAlert: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        for (tab in 0..5) {
            if (visitedTabs[tab] == true || selectedTab == tab) {
                val isSelected = selectedTab == tab
                val tabAlpha by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = tween(durationMillis = if (quick) 90 else if (isSelected) 165 else 115, easing = FastOutSlowInEasing),
                    label = "tabFade_$tab"
                )
                val renderTab by remember(isSelected) { androidx.compose.runtime.derivedStateOf { isSelected || tabAlpha > 0f } }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (isSelected) 1f else 0f)
                        .graphicsLayer { alpha = tabAlpha }
                        .layout { measurable, constraints ->
                            if (!renderTab) {
                                layout(0, 0) {}
                            } else {
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    placeable.placeRelative(0, 0)
                                }
                            }
                        }
                ) {
                    when (tab) {
                        0 -> ScheduleScreen(
                            onOpenRecorder = onOpenRecorder,
                            onOpenNoteForCourse = onOpenNoteForCourse,
                            onOpenNoteById = onOpenNoteById,
                            onTestAlert = onTestAlert
                        )
                        1 -> NotesScreen(
                            initialCourseFilter = notesCourseFilter,
                            courseFilterNonce = notesFilterNonce,
                            initialNoteId = notesTargetNoteId,
                            initialSeekSec = notesTargetSeekSec,
                            initialQuote = notesTargetQuote,
                            initialStudySemesterId = notesTargetSemesterId,
                            initialRecordBlockIdx = notesTargetRecordBlock,
                            fromStudyConcept = notesFromStudyConcept,
                            noteIdNonce = notesTargetNonce,
                            isActiveTab = isSelected,
                            onReturnToStudy = onReturnToStudy,
                            onOpenStudyForNote = onOpenStudyForNote
                        )
                        2 -> RecorderScreen(onFinishedToNotes = onNotesToDefault, isActiveTab = isSelected)
                        3 -> FilesScreen(
                            requestedFolder = folderRequest,
                            onFolderConsumed = { requestFolder("") },
                            onOpenNote = onOpenNoteById,
                            onOpenRecorder = onOpenRecorder,
                            isActiveTab = isSelected
                        )
                        5 -> StudyDesk(
                            active = isSelected,
                            openNote = onOpenNoteById,
                            openNoteAt = onOpenNoteAt,
                            jumpCourse = studyTargetCourse,
                            jumpNoteId = studyTargetNoteId,
                            jumpQuestionId = studyTargetQuestionId,
                            jumpNonce = studyTargetNonce,
                            openFolder = { requestFolder(it); onNavigate(3) },
                            navigate = onNavigate
                        )
                        else -> SettingsScreen(
                            onRequestMicAndNotif = onRequestMicAndNotif,
                            onTestAlert = onTestAlert
                        )
                    }
                }
            }
        }
    }
}
