package com.kejipad.app.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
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
import com.kejipad.app.ui.components.LocalSelectionClearController
import com.kejipad.app.ui.components.SelectionClearController
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kejipad.app.R
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.SuccessGreen

@Composable
fun MainAppScreen(
    initialTab: Int = 0,
    onTabChanged: (Int) -> Unit = {},
    onRequestMicAndNotif: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var notesCourseFilter by rememberSaveable { mutableStateOf("全部") }
    var notesFilterNonce by rememberSaveable { mutableIntStateOf(0) }
    val visitedTabs = remember { mutableStateMapOf<Int, Boolean>().apply { put(initialTab.coerceIn(0, 4), true) } }
    LaunchedEffect(selectedTab) {
        visitedTabs[selectedTab.coerceIn(0, 4)] = true
    }
    val recState by RecordingSessionManager.state.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val loadErrorMsg by AppRepository.loadErrorMessage.collectAsState()

    LaunchedEffect(initialTab) {
        if (initialTab in 0..4) {
            selectedTab = initialTab
        }
    }
    LaunchedEffect(selectedTab) {
        onTabChanged(selectedTab)
    }

    loadErrorMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { AppRepository.clearLoadErrorMessage() },
            title = { Text("数据文件保护提示", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { AppRepository.clearLoadErrorMessage() }) { Text("我知道了") }
            }
        )
    }

    val navItems = listOf(
        Triple(0, "课表", Icons.Default.CalendarMonth),
        Triple(1, "知识库", Icons.AutoMirrored.Filled.MenuBook),
        Triple(2, "录音台", Icons.Default.Mic),
        Triple(3, "文件库", Icons.Default.FolderOpen),
        Triple(4, "设置", Icons.Default.Settings)
    )

    fun launchAlertPreview() {
        val target = ClassAlarmScheduler.resolveNextAlertCourse(
            courses = courses,
            currentWeek = activeSemester.currentWeek,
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
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    LaunchedEffect(selectedTab) {
        selectionClearController.clearIfActive()
        focusManager.clearFocus(force = true)
    }

    CompositionLocalProvider(LocalSelectionClearController provides selectionClearController) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
                .imePadding()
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
        val isTabletWide = maxWidth >= KeJiLayout.NavigationRailWindowMin

        if (isTabletWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 12.dp, bottom = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(KeJiRadius.Card))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF1E3A8A), Color(0xFF2563EB), Color(0xFF0EA5E9))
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
                            Text(
                                text = "课记 Pad",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                ) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    navItems.forEach { (idx, label, icon) ->
                        NavigationRailItem(
                            selected = selectedTab == idx,
                            onClick = {
                                if (selectedTab != idx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = idx
                                }
                            },
                            colors = railColors,
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) }
                        )
                    }
                    Spacer(Modifier.weight(1f))

                    Surface(
                        onClick = { selectedTab = 4 },
                        shape = RoundedCornerShape(KeJiRadius.Card),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // 极简隐蔽状态指示点：避免张扬红点/声波引起课堂注视
                            val dotColor = if (recState.isRecording) MaterialTheme.colorScheme.primary else SuccessGreen
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            Text(
                                text = if (recState.isRecording) "专注中" else "就绪",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    KeepAliveTabHost(
                        selectedTab = selectedTab,
                        visitedTabs = visitedTabs,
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
                        notesCourseFilter = notesCourseFilter,
                        notesFilterNonce = notesFilterNonce,
                        onRequestMicAndNotif = onRequestMicAndNotif,
                        onTestAlert = ::launchAlertPreview
                    )
                }
            }
        } else {
            Scaffold(
                bottomBar = {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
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
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedTab = idx
                                        }
                                    },
                                    colors = barColors,
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    KeepAliveTabHost(
                        selectedTab = selectedTab,
                        visitedTabs = visitedTabs,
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
                        notesCourseFilter = notesCourseFilter,
                        notesFilterNonce = notesFilterNonce,
                        onRequestMicAndNotif = onRequestMicAndNotif,
                        onTestAlert = ::launchAlertPreview
                    )
                }
            }
        }
    }
    }
}

/**
 * 首访常驻保活页面槽位：各主 Tab 首次访问后保留在 Compose 树中，切换时通过自定义布局隐藏非活动页面（零像素绘制、零触摸分发、零销毁重建）。
 */
@Composable
private fun KeepAliveTabHost(
    selectedTab: Int,
    visitedTabs: Map<Int, Boolean>,
    onOpenRecorder: () -> Unit,
    onOpenNoteForCourse: (String) -> Unit,
    onNotesToDefault: () -> Unit,
    notesCourseFilter: String,
    notesFilterNonce: Int,
    onRequestMicAndNotif: () -> Unit,
    onTestAlert: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        for (tab in 0..4) {
            if (visitedTabs[tab] == true || selectedTab == tab) {
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (isSelected) 1f else 0f)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            if (isSelected) {
                                layout(placeable.width, placeable.height) {
                                    placeable.placeRelative(0, 0)
                                }
                            } else {
                                layout(0, 0) {}
                            }
                        }
                ) {
                    when (tab) {
                        0 -> ScheduleScreen(
                            onOpenRecorder = onOpenRecorder,
                            onOpenNoteForCourse = onOpenNoteForCourse,
                            onTestAlert = onTestAlert
                        )
                        1 -> NotesScreen(
                            initialCourseFilter = notesCourseFilter,
                            courseFilterNonce = notesFilterNonce,
                            isActiveTab = isSelected
                        )
                        2 -> RecorderScreen(onFinishedToNotes = onNotesToDefault)
                        3 -> FilesScreen(
                            onOpenNote = onNotesToDefault,
                            isActiveTab = isSelected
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
