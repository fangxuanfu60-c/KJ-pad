package com.kejipad.app.ui

import com.kejipad.app.ui.components.keJiPressScale
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.derivedStateOf
import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.components.KeJiAlertDialog
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.produceState
import com.kejipad.app.ui.components.rememberKeJiHaptics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.UploadFile
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.showSmart
import com.kejipad.app.ui.components.showWeekMondayDatePicker
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.TimetableLook
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.excel.ExcelScheduleCodec
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.model.ExcelSheetSummary
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.ui.theme.courseAccentColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private val DAY_NAMES = TimetableLook.weekDays
private val NODE_HEIGHT: Dp = 60.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(
    onOpenRecorder: () -> Unit,
    onOpenNoteById: (String) -> Unit,
    onOpenNoteForCourse: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onTestAlert: () -> Unit
) {
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val haptics = rememberKeJiHaptics()
    val scope = rememberCoroutineScope()
    val semesters by AppRepository.semesters.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val unscheduled by AppRepository.unscheduled.collectAsState()
    val slots by AppRepository.slots.collectAsState()
    val effectiveSlots = remember(slots, courses) {
        resolveEffectiveScheduleSlots(slots, courses)
    }
    val settings by AppRepository.settings.collectAsState()
    val notes by AppRepository.notes.collectAsState()

    var showWeekend by rememberSaveable { mutableStateOf(false) }
    var onlyCurrentWeek by rememberSaveable { mutableStateOf(true) }
    var selectedCourseId by rememberSaveable { mutableStateOf("") }
    var activeDetailSlotCourses by remember { mutableStateOf<List<CourseItem>>(emptyList()) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var showPeriodTemplate by remember(activeSemester.id) { mutableStateOf(false) }
    var lectureEditor by remember(activeSemester.id) { mutableStateOf<com.kejipad.app.model.OneTimeLecture?>(null) }
    val lectureRecording by com.kejipad.app.service.RecordingSessionManager.state
        .let { track -> remember(track) { track.map { it.isRecording }.distinctUntilChanged() } }
        .collectAsState(com.kejipad.app.service.RecordingSessionManager.state.value.isRecording)
    var showTasksDialog by rememberSaveable { mutableStateOf(false) }
    val taskStore = remember(activeSemester.id) { ScheduleTaskStore(context, activeSemester.id) }
    ObserveScheduleTaskStore(taskStore)
    val pendingTaskCount = taskStore.tasks.values.count { !it.done }
    LaunchedEffect(activeSemester.id) {
        selectedCourseId = ""
        activeDetailSlotCourses = emptyList()
    }

    var importPreview by remember { mutableStateOf<ExcelImportResult?>(null) }
    var multiSheetWizard by remember { mutableStateOf<Triple<ByteArray, String, List<ExcelSheetSummary>>?>(null) }
    var skipWeeksCourse by remember { mutableStateOf<CourseItem?>(null) }
    var isAiParsing by remember { mutableStateOf(false) }
    var showSemesterDialog by remember { mutableStateOf(false) }
    var showWeekCalibrationDialog by remember { mutableStateOf(false) }
    val realWeek = remember(activeSemester.id, activeSemester.startDate, activeSemester.currentWeek) {
        AppRepository.resolveEffectiveWeek(activeSemester)
    }
    val weekPager = androidx.compose.runtime.key(activeSemester.id, realWeek) {
        rememberPagerState(initialPage = realWeek.coerceIn(1, 26) - 1) { 26 }
    }
    val displayWeek by remember(weekPager) { derivedStateOf { weekPager.currentPage + 1 } }
    var lastPageChange by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    fun showWeek(week: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        val duration = if (now - lastPageChange < 250L) 100 else 210
        lastPageChange = now
        scope.launch {
            weekPager.animateScrollToPage(week.coerceIn(1, 26) - 1, animationSpec = tween(duration))
        }
    }
    var courseOrigin by remember { mutableStateOf<Rect?>(null) }
    var editingCourse by remember { mutableStateOf<CourseItem?>(null) }
    var newSlot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showCreateCourseDialog by remember { mutableStateOf(false) }
    var pendingRecordAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingRecordAction
        pendingRecordAction = null
        if (granted) {
            action?.invoke()
        } else {
            feedback.showSmart(context, "未授予麦克风权限，无法开启课堂录音", Toast.LENGTH_SHORT)
        }
    }

    fun startRecordWithMicPermission(action: () -> Unit) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            action()
        } else {
            pendingRecordAction = action
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val clockMinute by produceState(initialValue = System.currentTimeMillis() / 60000L) {
        while (true) {
            val now = System.currentTimeMillis()
            value = now / 60000L
            kotlinx.coroutines.delay(60000L - now % 60000L)
        }
    }
    val nextUpcoming = remember(courses, realWeek, settings.leadMinutes, settings.holidayDates,
        settings.mergeConsecutiveClasses, clockMinute) {
        val skips = ClassAlarmScheduler.loadSkippedCourseDates(context)
        val now = clockMinute * 60000L
        val fmt = java.text.SimpleDateFormat("HH:mm", Locale.CHINA)
        courses.mapNotNull { course ->
            val start = ClassAlarmScheduler.computeRescheduledTriggerMillis(
                course, realWeek, 0, now, settings.holidayDates, settings.mergeConsecutiveClasses,
                courses, skips[course.id]) ?: return@mapNotNull null
            val reminder = start - settings.leadMinutes * 60000L
            com.kejipad.app.model.UpcomingCourseInfo(course, start, fmt.format(java.util.Date(reminder)),
                DAY_NAMES.getOrElse(course.dayOfWeek) { "" })
        }.minByOrNull { it.triggerTimeMillis }
    }
    val openExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val fileName = queryDisplayName(context, uri) ?: "schedule.xls"
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("无法读取所选 Excel 文件")
                        val sheets = ExcelScheduleCodec.listExcelSheets(bytes, fileName, slots)
                        if (sheets.size > 1) {
                            Triple(bytes, fileName, sheets) to null
                        } else {
                            null to ExcelScheduleCodec.parseExcelSheetByIndex(bytes, fileName, 0, slots)
                        }
                    }
                }
                loaded.onSuccess { (wizard, singleRes) ->
                    if (wizard != null) {
                        multiSheetWizard = wizard
                    } else if (singleRes != null) {
                        importPreview = singleRes
                    }
                }.onFailure { err ->
                    feedback.showSmart(context, "读取 Excel 失败：${err.message}", Toast.LENGTH_LONG)
                }
            }
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ExcelScheduleCodec.exportCoursesToXlsx(out, courses, unscheduled)
                        }
                    }
                }
                res.onSuccess {
                    feedback.showSmart(context, "已导出标准 .xlsx 个人课表", Toast.LENGTH_SHORT)
                }.onFailure { err ->
                    feedback.showSmart(context, "导出失败：${err.message}", Toast.LENGTH_LONG)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部精简高级操作栏（窄屏/手机自动折行，防止左侧学期与周次选择器被挤成 0 宽度）
        Surface(color = MaterialTheme.colorScheme.surface) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactHeader = maxWidth < KeJiLayout.ScheduleHeaderCompactMax

                @Composable
                fun UpcomingCoursePill(modifier: Modifier = Modifier) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = modifier.clickable(enabled = nextUpcoming != null) {
                            nextUpcoming?.let {
                                courseOrigin = null
                                val days = ChronoUnit.DAYS.between(LocalDate.now(),
                                    java.time.Instant.ofEpochMilli(it.triggerTimeMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
                                showWeek(realWeek + ((LocalDate.now().dayOfWeek.value - 1 + days) / 7).toInt())
                                selectedCourseId = it.course.id
                                activeDetailSlotCourses = listOf(it.course)
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (nextUpcoming != null) keJiColors.success else MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Text(
                                text = if (nextUpcoming != null) {
                                    val minutes = nextUpcoming.triggerTimeMillis / 60000L - clockMinute
                                    if (minutes in 1L..30L) "还有 $minutes 分钟 · ${nextUpcoming.course.name}  ${nextUpcoming.course.room}"
                                    else "下一节   ${nextUpcoming.dayLabel} ${nextUpcoming.course.startTime}   ${nextUpcoming.course.name}   ·   ${nextUpcoming.triggerTimeText} 提醒"
                                } else {
                                    "本周暂无待触发课程"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                @Composable
                fun HeaderContextBar(modifier: Modifier = Modifier, includeUpcoming: Boolean = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Card),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.clickable { showSemesterDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(activeSemester.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Card),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { haptics.tick(); showWeek(weekPager.targetPage) },
                                    modifier = Modifier.size(34.dp)
                                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一周") }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(KeJiRadius.Control))
                                        .clickable { showWeekCalibrationDialog = true }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = displayWeek,
                                        transitionSpec = {
                                            val direction = if (targetState > initialState) 1 else -1
                                            (slideInHorizontally(tween(190)) { direction * it / 4 } + fadeIn(tween(150))) togetherWith
                                                (slideOutHorizontally(tween(135)) { -direction * it / 4 } + fadeOut(tween(105)))
                                        },
                                        label = "weekNumber"
                                    ) { week ->
                                        Text(
                                            text = "第 $week 周",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = "设置第一周周一与教学周",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { haptics.tick(); showWeek(weekPager.targetPage + 2) },
                                    modifier = Modifier.size(34.dp)
                                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一周") }
                                AnimatedVisibility(
                                    visible = displayWeek != realWeek,
                                    enter = fadeIn(tween(180)) + slideInHorizontally(tween(180)) { if (displayWeek < realWeek) -it / 2 else it / 2 },
                                    exit = fadeOut(tween(140)) + slideOutHorizontally(tween(140)) { if (displayWeek < realWeek) -it / 2 else it / 2 }
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .clickable {
                                                haptics.confirm()
                                                showWeek(realWeek)
                                            }
                                    ) {
                                        Text(
                                            text = if (displayWeek < realWeek) "回本周($realWeek) →" else "← 回本周($realWeek)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (includeUpcoming) {
                            UpcomingCoursePill()
                        }
                    }
                }

                @Composable
                fun HeaderActionsBar(modifier: Modifier = Modifier) {
                    Row(
                        modifier = modifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (pendingTaskCount > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (pendingTaskCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.clickable { showTasksDialog = true }
                        ) {
                            Text(
                                text = if (pendingTaskCount > 0) "待办 $pendingTaskCount" else "待办",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pendingTaskCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable { showActionsMenu = true }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "课表功能菜单",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        DropdownMenu(
                            expanded = showActionsMenu,
                            onDismissRequest = { showActionsMenu = false }
                        ) {
                            DropdownMenuItem(text = { Text("新增临时讲座") }, onClick = {
                                showActionsMenu = false
                                val today = LocalDate.now()
                                val firstDay = runCatching { LocalDate.parse(activeSemester.startDate)
                                    .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                                    .plusWeeks((displayWeek - 1).toLong()) }.getOrDefault(today)
                                val date = if (today >= firstDay && today < firstDay.plusDays(7)) today else firstDay
                                lectureEditor = com.kejipad.app.model.OneTimeLecture(
                                    com.kejipad.app.model.LECTURE_ID_PREFIX + UUID.randomUUID().toString().take(10), "", date.toString(), "")
                            })
                            DropdownMenuItem(text = { Text("编辑本学期节次") }, onClick = {
                                showActionsMenu = false
                                showPeriodTemplate = true
                            })
                            DropdownMenuItem(
                                text = { Text(if (onlyCurrentWeek) "仅显示本周课程" else "只看本周课程") },
                                leadingIcon = {
                                    if (onlyCurrentWeek) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                onClick = {
                                    onlyCurrentWeek = !onlyCurrentWeek
                                    showActionsMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (showWeekend) "显示周末（含周六日）" else "包含周末") },
                                leadingIcon = {
                                    if (showWeekend) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                onClick = {
                                    showWeekend = !showWeekend
                                    showActionsMenu = false
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("教务系统直抓导入", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                                leadingIcon = {
                                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                },
                                onClick = {
                                    showActionsMenu = false
                                    context.startActivity(Intent(context, EduWebImportActivity::class.java))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("手动添加课程") },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showActionsMenu = false
                                    showCreateCourseDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("从 Excel 导入课表") },
                                leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showActionsMenu = false
                                    openExcelLauncher.launch(
                                        arrayOf("application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "*/*")
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("导出个人课表 (.xlsx)") },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showActionsMenu = false
                                    exportExcelLauncher.launch("${activeSemester.name}_第${displayWeek}周课表.xlsx")
                                }
                            )
                        }
                    }
                    }
                }

                if (isCompactHeader) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeaderContextBar(modifier = Modifier.weight(1f), includeUpcoming = false)
                            Spacer(Modifier.width(8.dp))
                            HeaderActionsBar()
                        }
                        UpcomingCoursePill(modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderContextBar(modifier = Modifier.weight(1f), includeUpcoming = true)
                        Spacer(Modifier.width(8.dp))
                        HeaderActionsBar()
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 全幅主课表视图（点击课程卡片按需弹出详情浮层，释放 100% 横向视野）
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= KeJiLayout.WideContentMin
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(if (isWide) 16.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (isWide) 14.dp else 12.dp)
            ) {
                LectureWeekSection(com.kejipad.app.model.lecturesInWeek(activeSemester, displayWeek)) { lectureEditor = it }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val canPage = maxWidth >= 520.dp
                    HorizontalPager(
                        state = weekPager,
                        userScrollEnabled = canPage,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val targetWeek = page + 1
                        SingleNodeTimetableCard(
                            courses = courses,
                            slots = effectiveSlots,
                            semesterStartDate = activeSemester.startDate,
                            currentWeek = targetWeek,
                            onlyCurrentWeek = onlyCurrentWeek,
                            showWeekend = showWeekend,
                            selectedCourseId = selectedCourseId,
                            courseHasNotes = { item -> com.kejipad.app.model.lessonNotes(notes, courses, activeSemester.startDate, targetWeek, item).isNotEmpty() },
                            onEmptySlot = { day, node ->
                                newSlot = day to node
                                showCreateCourseDialog = true
                            },
                            onSelectSlot = { slotList, origin ->
                                courseOrigin = origin
                                selectedCourseId = slotList.firstOrNull()?.id.orEmpty()
                                activeDetailSlotCourses = slotList
                            }
                        )
                    }
                }
                UnscheduledCoursesSection(
                    list = unscheduled,
                    onManualRecord = { u ->
                        startRecordWithMicPermission {
                            ClassRecordingService.startRecording(
                                context = context,
                                courseId = u.id,
                                courseName = u.name,
                                teacher = u.teacher,
                                room = "实践教学",
                                endTime = "",
                                scheduleDesc = "教师：${u.teacher} · 无固定时间实践课手动开录"
                            )
                            onOpenRecorder()
                        }
                    }
                )
            }
        }
    }

    if (showPeriodTemplate) PeriodTemplateDialog(slots, { showPeriodTemplate = false }) { updated ->
        AppRepository.updateSlots(context, updated)
        showPeriodTemplate = false
    }
    lectureEditor?.let { lecture ->
        LectureEditor(
            item = lecture, existing = activeSemester.lectures.any { it.id == lecture.id }, recording = lectureRecording,
            now = java.time.LocalDateTime.now(), close = { lectureEditor = null },
            save = { AppRepository.saveLecture(context, it); lectureEditor = null },
            remove = { AppRepository.removeLecture(context, lecture.id); lectureEditor = null },
            record = { chosen -> startRecordWithMicPermission {
                if (!com.kejipad.app.service.RecordingSessionManager.state.value.isRecording) {
                    val started = ClassRecordingService.startRecording(context, chosen.id, chosen.title, "", "临时讲座", "",
                        "临时讲座 · ${chosen.date} ${chosen.startTime} · 手动结束")
                    if (started) { lectureEditor = null; onOpenRecorder() }
                }
            } }
        )
    }

    if (activeDetailSlotCourses.isNotEmpty()) {
        val liveSlotCourses = activeDetailSlotCourses.mapNotNull { candidate ->
            courses.find { it.id == candidate.id }
        }
        val activeCourse = liveSlotCourses.find { it.id == selectedCourseId } ?: liveSlotCourses.firstOrNull()
        if (activeCourse == null) {
            LaunchedEffect(Unit) { activeDetailSlotCourses = emptyList() }
        } else {
            val matches = com.kejipad.app.model.lessonNotes(notes, courses, activeSemester.startDate, displayWeek, activeCourse)
            CourseDetailDialog(
                origin = courseOrigin,
                slotCourses = liveSlotCourses,
                course = activeCourse,
                leadMinutes = settings.leadMinutes,
                currentWeek = displayWeek,
                lessonNotes = matches,
                openLesson = { activeDetailSlotCourses = emptyList(); onOpenNoteById(it) },
                linkNote = { id ->
                    notes.find { it.id == id }?.let { note ->
                        val day = LocalDate.parse(activeSemester.startDate).plusWeeks(displayWeek - 1L).plusDays(activeCourse.dayOfWeek.toLong())
                        AppRepository.updateNoteAcrossSemesters(context, note.copy(scheduleCourseId = activeCourse.id, lessonDate = day.toString()))
                    }
                },
                unlinked = notes.filter { it.courseName == activeCourse.name && it.scheduleCourseId.isBlank() && it !in matches },
                onSelectCourse = { c -> selectedCourseId = c.id },
                onDismiss = { activeDetailSlotCourses = emptyList() },
                onToggleAuto = { c -> AppRepository.updateCourse(context, c.copy(autoRecord = !c.autoRecord)) },
                lecturePromptPresets = com.kejipad.app.model.PromptDefaults.allPresets(settings.customPromptPresets),
                onChangeLecturePrompt = { presetId, onlyWeek ->
                    AppRepository.setCourseLecturePrompt(context, activeSemester.id, activeCourse.id, presetId, onlyWeek)
                },
                onToggleSkipWeek = { c -> skipWeeksCourse = c },
                onEdit = { c ->
                    activeDetailSlotCourses = emptyList()
                    editingCourse = c
                },
                onDelete = { c ->
                    AppRepository.deleteCourse(context, c.id)
                    activeDetailSlotCourses = activeDetailSlotCourses.filterNot { it.id == c.id }
                    val semesterId = activeSemester.id
                    feedback?.show("已删除《${c.name}》", actionLabel = "撤销") {
                        val latest = AppRepository.semesters.value.find { it.id == semesterId }
                        if (AppRepository.activeSemester.value.id == semesterId && latest != null && latest.courses.none { it.id == c.id }) {
                            AppRepository.addOrUpdateCourse(context, c)
                        } else feedback.show("学期或课程已变化，未覆盖现有课程")
                    }
                },
                onStartRecordNow = { c ->
                    activeDetailSlotCourses = emptyList()
                    startRecordWithMicPermission {
                        ClassRecordingService.startRecording(
                            context = context,
                            courseId = c.id,
                            courseName = c.name,
                            teacher = c.teacher,
                            room = c.room,
                            endTime = c.endTime,
                            promptSemesterId = activeSemester.id,
                            promptWeek = displayWeek,
                            scheduleDesc = "教师：${c.teacher} · 课表：${c.startTime}-${c.endTime}"
                        )
                        onOpenRecorder()
                    }
                },
                onViewNotes = { c ->
                    activeDetailSlotCourses = emptyList()
                    onOpenNoteForCourse(c.name)
                }
            )
        }
    }

    if (showTasksDialog) {
        ScheduleTasksDialog(
            store = taskStore,
            courseNames = (courses.map { it.name } + unscheduled.map { it.name }).distinct(),
            onOpenNoteById = onOpenNoteById,
            onClose = { showTasksDialog = false }
        )
    }

    if (showSemesterDialog) {
        SemesterManagerDialog(
            semesters = semesters,
            activeSemester = activeSemester,
            onDismiss = { showSemesterDialog = false },
            onSwitch = { id -> AppRepository.switchSemester(context, id); showSemesterDialog = false },
            onCreate = { name, code, startDate -> AppRepository.createSemester(context, name, code, startDate); showSemesterDialog = false },
            onRename = { id, name -> AppRepository.renameSemester(context, id, name) },
            onDelete = { id -> AppRepository.deleteSemester(context, id) },
            onUpdateStartDate = { dateStr ->
                AppRepository.setSemesterStartDateAndRecalc(context, dateStr)
                    .onSuccess { (monday, week) ->
                        feedback.showSmart(context, "第1周周一已设为 $monday，当前自动计算为第 $week 周", Toast.LENGTH_SHORT)
                    }
                    .onFailure { err ->
                        feedback.showSmart(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT)
                    }
            }
        )
    }

    if (showWeekCalibrationDialog) {
        WeekCalibrationDialog(
            semesterName = activeSemester.name,
            currentWeek = displayWeek,
            currentStartDate = activeSemester.startDate,
            onDismiss = { showWeekCalibrationDialog = false },
            onApplyStartDate = { dateStr ->
                AppRepository.setSemesterStartDateAndRecalc(context, dateStr)
                    .onSuccess { (monday, week) ->
                        showWeek(week)
                        showWeekCalibrationDialog = false
                        feedback.showSmart(context, "第1周周一已设为 $monday，当前为第 $week 周", Toast.LENGTH_SHORT)
                    }
                    .onFailure { err ->
                        feedback.showSmart(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT)
                    }
            },
            onCalibrateWeekAsToday = { targetWeek ->
                val (monday, week) = AppRepository.calibrateWeekAsToday(context, targetWeek)
                showWeek(week)
                showWeekCalibrationDialog = false
                feedback.showSmart(context, "已锁定本周为第 $week 周（第1周周一自动校准为 $monday）", Toast.LENGTH_LONG)
            },
            onJumpWeekPreview = { targetWeek ->
                showWeek(targetWeek)
                showWeekCalibrationDialog = false
            }
        )
    }

    if (showCreateCourseDialog || editingCourse != null) {
        CourseEditDialog(
            existingCourses = courses, currentWeek = displayWeek,
            initial = editingCourse,
            newSlot = newSlot,
            slots = effectiveSlots,
            onDismiss = { newSlot = null; showCreateCourseDialog = false; editingCourse = null },
            onSave = { item ->
                AppRepository.addOrUpdateCourse(context, item)
                selectedCourseId = item.id
                newSlot = null
                showCreateCourseDialog = false
                editingCourse = null
                feedback.showSmart(context, "已保存课程《${item.name}》", Toast.LENGTH_SHORT)
            }
        )
    }

    skipWeeksCourse?.let { target ->
        MultiWeekSkipDialog(
            course = target,
            currentWeek = activeSemester.currentWeek,
            onDismiss = { skipWeeksCourse = null },
            onSave = { updatedWeeks ->
                AppRepository.updateCourseSkippedWeeks(context, target.id, updatedWeeks)
                skipWeeksCourse = null
                feedback.showSmart(context, if (updatedWeeks.isEmpty()) "已取消《${target.name}》的跳过周次"
                    else "已保存跳过周次：第 ${updatedWeeks.sorted().joinToString(",")} 周", Toast.LENGTH_SHORT)
            }
        )
    }

    multiSheetWizard?.let { (bytes, fileName, sheets) ->
        MultiSheetImportDialog(
            fileName = fileName,
            sheets = sheets,
            onDismiss = { multiSheetWizard = null },
            onImportSinglePreview = { sheetIdx ->
                multiSheetWizard = null
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching { ExcelScheduleCodec.parseExcelSheetByIndex(bytes, fileName, sheetIdx, slots) }
                    }
                    res.onSuccess { importPreview = it }
                        .onFailure { feedback.showSmart(context, "解析工作表失败：${it.message}", Toast.LENGTH_LONG) }
                }
            },
            onBatchImport = { selectedIndices ->
                multiSheetWizard = null
                scope.launch {
                    val count = withContext(Dispatchers.IO) {
                        var importedSemesters = 0
                        selectedIndices.forEach { (sIdx, monday) ->
                            val meta = sheets.find { it.index == sIdx } ?: return@forEach
                            val res = ExcelScheduleCodec.parseExcelSheetByIndex(bytes, fileName, sIdx, slots)
                            if (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()) {
                                val semTitle = meta.name
                                AppRepository.importIntoSemester(context, res, createNewSemesterName = semTitle, newSemesterStart = monday)
                                importedSemesters++
                            }
                        }
                        importedSemesters
                    }
                    feedback.showSmart(context, "已批量导入 $count 个工作表并自动建立对应学期", Toast.LENGTH_LONG)
                }
            }
        )
    }

    importPreview?.let { res ->
        var importMonday by remember(res) { mutableStateOf("") }
        var newSemName by remember(res) {
            mutableStateOf(res.detectedSemesterName?.let { "学期 $it" } ?: "新学期课表")
        }
        KeJiAlertDialog(
            onDismissRequest = { if (!isAiParsing) importPreview = null },
            title = { Text("课表导入预览", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(res.diagnosticMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    if (res.detectedSlots.isNotEmpty()) {
                        Text(
                            text = "已提取 ${res.detectedSlots.size} 节精准作息（第1节 ${res.detectedSlots.first().startTime} 起）",
                            style = MaterialTheme.typography.bodySmall,
                            color = keJiColors.success
                        )
                    }
                    res.scheduledCourses.take(6).forEach { c ->
                        Text("• ${DAY_NAMES[c.dayOfWeek]} 第${c.startNode}-${c.startNode + c.step - 1}节 (${c.startTime}-${c.endTime}) ${c.name}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (res.unscheduledCourses.isNotEmpty()) {
                        Text("实践/无固定时间课 ${res.unscheduledCourses.size} 门", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedTextField(
                        value = newSemName,
                        onValueChange = { newSemName = it },
                        label = { Text("若“新建学期并导入”，新学期名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    ImportWeekButton(importMonday) { importMonday = it }
                }
            },
            confirmButton = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (res.scheduledCourses.isEmpty() && res.rawTablePreview.isNotBlank()) {
                        OutlinedButton(
                            enabled = !isAiParsing,
                            onClick = {
                                scope.launch {
                                    isAiParsing = true
                                    val aiRes = DeepSeekAndAsrClient.parseScheduleWithDeepSeek(res.rawTablePreview, slots, settings)
                                    isAiParsing = false
                                    aiRes.onSuccess { list ->
                                        AppRepository.updateCourses(context, list)
                                        importPreview = null
                                        feedback.showSmart(context, "大模型已解析并导入 ${list.size} 门课程", Toast.LENGTH_SHORT)
                                    }.onFailure { err ->
                                        feedback.showSmart(context, "AI 解析失败：${err.message}", Toast.LENGTH_LONG)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text(if (isAiParsing) "解析中..." else "AI 智能解析") }
                    }
                    OutlinedButton(
                        enabled = !isAiParsing && (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()),
                        onClick = {
                            AppRepository.importIntoSemester(context, res, createNewSemesterName = null)
                            importPreview = null
                            feedback.showSmart(context, "已导入到当前学期「${activeSemester.name}」", Toast.LENGTH_SHORT)
                        },
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("导入当前学期") }
                    Button(
                        enabled = importMonday.isNotBlank() && newSemName.isNotBlank() && !isAiParsing && (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()),
                        onClick = {
                            AppRepository.importIntoSemester(context, res, createNewSemesterName = newSemName, newSemesterStart = importMonday)
                            importPreview = null
                            feedback.showSmart(context, "已新建学期「$newSemName」并完成导入", Toast.LENGTH_SHORT)
                        },
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("新建学期导入") }
                }
            },
            dismissButton = {
                TextButton(enabled = !isAiParsing, onClick = { importPreview = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SingleNodeTimetableCard(
    courses: List<CourseItem>,
    slots: List<PeriodSlot>,
    semesterStartDate: String,
    currentWeek: Int,
    onlyCurrentWeek: Boolean,
    showWeekend: Boolean,
    selectedCourseId: String,
    courseHasNotes: (CourseItem) -> Boolean,
    onEmptySlot: (Int, Int) -> Unit,
    onSelectSlot: (List<CourseItem>, Rect?) -> Unit
) {
    val visibleDays = if (showWeekend) 7 else 5
    val effectiveSlots = slots
    val nodeCount = effectiveSlots.size.coerceAtLeast(1)
    val totalGridHeight = NODE_HEIGHT * nodeCount
    val weekStart = remember(semesterStartDate, currentWeek) {
        runCatching { LocalDate.parse(semesterStartDate.trim()).plusWeeks((currentWeek - 1).coerceAtLeast(0).toLong()) }.getOrNull()
    }
    val todayDayIndex = weekStart?.let { ChronoUnit.DAYS.between(it, LocalDate.now()).toInt() }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val nowTime: LocalTime by produceState(LocalTime.now()) {
        while (true) {
            value = LocalTime.now()
            kotlinx.coroutines.delay(30_000L)
        }
    }
    val needleNodeOffset = remember(nowTime, effectiveSlots, nodeCount) {
        computeTimetableNeedleNodeOffset(nowTime, effectiveSlots.take(nodeCount))
    }
    val axisDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = TimetableLook.timeAxisGridAlpha)
    val gridDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = TimetableLook.gridAlpha)

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val needHorizontalScroll = maxWidth < 520.dp
            val timeAxisWidth = if (needHorizontalScroll) 46.dp else 68.dp
            val gridContentWidth = if (needHorizontalScroll) timeAxisWidth + 86.dp * visibleDays else maxWidth

            Column(modifier = Modifier.fillMaxWidth()) {
                if (needHorizontalScroll) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "左右滑动查看完整周课表",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "点击课程卡片查看详情",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Column(
                    modifier = if (needHorizontalScroll) {
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                ) {
                // 星期表头
                Row(
                    modifier = Modifier
                        .width(gridContentWidth)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                        .padding(vertical = 10.dp)
                ) {
                    Box(modifier = Modifier.width(timeAxisWidth), contentAlignment = Alignment.Center) {
                        Text("节次", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    for (d in 0 until visibleDays) {
                        val isTodayCol = todayDayIndex == d
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = DAY_NAMES[d],
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTodayCol) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (!needHorizontalScroll) {
                                    weekStart?.plusDays(d.toLong())?.let { date ->
                                        Text("${date.monthValue}/${date.dayOfMonth}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (isTodayCol && !needHorizontalScroll) KeJiStatusTag("今天", KeJiStatusTone.PRIMARY)
                            }
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.width(gridContentWidth), color = MaterialTheme.colorScheme.outlineVariant)

                // 单节跨行网格主体（分割线零占位绘制，确保卡片与网格像素对齐、底部不截断）
                Row(modifier = Modifier.width(gridContentWidth).height(totalGridHeight)) {
                    // 左侧 1~N 节时间轴（完整显示每节上课与下课时间，如 21:10 - 21:55）
                    Column(
                        modifier = Modifier
                            .width(timeAxisWidth)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.4f))
                    ) {
                        effectiveSlots.take(nodeCount).forEachIndexed { idx, slot ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(NODE_HEIGHT)
                                    .drawBehind {
                                        if (idx < nodeCount - 1) {
                                            drawLine(
                                                color = axisDividerColor,
                                                start = Offset(0f, size.height - 0.5f),
                                                end = Offset(size.width, size.height - 0.5f),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 15.sp
                                    )
                                    Text(
                                        slot.startTime,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (slot.endTime.isNotBlank()) {
                                        Text(
                                            slot.endTime,
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                // 右侧每天一列，按 startNode 与 step 绝对定位铺展
                for (d in 0 until visibleDays) {
                    val isTodayCol = todayDayIndex == d
                    val dayCourses = remember(courses, d, onlyCurrentWeek, currentWeek) {
                        courses.filter { c ->
                            c.dayOfWeek == d && (!onlyCurrentWeek || c.isActiveInWeek(currentWeek))
                        }.sortedWith(compareByDescending<CourseItem> { it.isActiveInWeek(currentWeek) }.thenBy { it.startNode })
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (isTodayCol) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = TimetableLook.todayColumnAlpha))
                                else Modifier
                            )
                    ) {
                        // 淡雅背景网格线（零占位绘制，消除累计偏移）
                        Column(modifier = Modifier.fillMaxSize()) {
                            repeat(nodeCount) { idx ->
                                val occupied = dayCourses.any { idx + 1 in it.startNode until (it.startNode + it.step) }
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(NODE_HEIGHT)
                                        .drawBehind {
                                            if (idx < nodeCount - 1) {
                                                drawLine(
                                                    color = gridDividerColor,
                                                    start = Offset(0f, size.height - 0.5f),
                                                    end = Offset(size.width, size.height - 0.5f),
                                                    strokeWidth = 1.dp.toPx()
                                                )
                                            }
                                        }
                                        .then(
                                            if (!occupied && idx < effectiveSlots.size) Modifier.clickable(
                                                onClickLabel = "在${DAY_NAMES[d]}第${idx + 1}节添加课程"
                                            ) { onEmptySlot(d, idx + 1) } else Modifier
                                        )
                                )
                            }
                        }

                        // 按起始节次分组，避免同节重叠遮挡
                        val groupedByNode = dayCourses.groupBy { it.startNode.coerceIn(1, nodeCount) }
                        groupedByNode.forEach { (node, list) ->
                            val topOffset = NODE_HEIGHT * (node - 1)
                            val primary = list.first()
                            val blockHeight = (NODE_HEIGHT * primary.step.coerceIn(1, nodeCount - node + 1)) - 4.dp
                            val accent = courseAccentColor(primary.colorIndex)
                            val isSel = list.any { it.id == selectedCourseId }
                            val activeWeek = primary.isActiveInWeek(currentWeek)
                            val skipped = primary.isSkippedInWeek(currentWeek)
                            val hasNote = courseHasNotes(primary)
                            val progress = if (isTodayCol && activeWeek && !skipped)
                                lessonProgress(primary.startTime, primary.endTime, nowTime) else null
                            val isOngoing = progress != null
                            var bounds by remember(primary.id) { mutableStateOf<Rect?>(null) }
                            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = topOffset + 2.dp)
                                    .height(blockHeight)
                                    .padding(horizontal = 3.dp)
                                    .onGloballyPositioned { bounds = it.boundsInWindow() }
                                    .keJiPressScale(.982f, press)
                                    .drawWithContent {
                                        drawContent()
                                        if (progress != null) {
                                            val inset = 10.dp.toPx()
                                            val y = size.height - 2.dp.toPx()
                                            drawLine(accent, Offset(inset, y),
                                                Offset(inset + (size.width - 2 * inset).coerceAtLeast(0f) * progress, y),
                                                2.dp.toPx())
                                        }
                                    }
                                    .clickable(interactionSource = press, indication = null) { onSelectSlot(list, bounds) },
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = accent.copy(alpha = TimetableLook.cardAlpha(dark, activeWeek))
                                    .compositeOver(MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    width = when {
                                        isSel -> 2.dp
                                        isOngoing -> 1.5.dp
                                        else -> 1.dp
                                    },
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.primary
                                        isOngoing -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        else -> androidx.compose.ui.graphics.Color.Transparent
                                    }
                                )
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(TimetableLook.stripeDp.dp)
                                            .fillMaxHeight()
                                            .background(accent.copy(alpha = if (activeWeek) 1f else 0.35f))
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = if (needHorizontalScroll) 5.dp else 11.dp, vertical = if (primary.step == 1) 3.dp else 9.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = primary.name,
                                                style = if (needHorizontalScroll) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (activeWeek) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = if (primary.step == 1) 1 else if (primary.step >= 3) 3 else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = primary.room.replace("(观澜湖)", ""),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (primary.step >= 3) {
                                                Text(
                                                    text = "${primary.startTime}-${primary.endTime}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Clip
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val (stTxt, stCol) = when {
                                                isOngoing -> "上课中" to MaterialTheme.colorScheme.primary
                                                !activeWeek -> "非本周" to MaterialTheme.colorScheme.onSurfaceVariant
                                                !primary.autoRecord -> "手动录音" to MaterialTheme.colorScheme.onSurfaceVariant
                                                skipped -> "跳过" to keJiColors.warning.onTint(0.10f)
                                                else -> "自动录音" to MaterialTheme.colorScheme.primary
                                            }
                                            Text(
                                                text = stTxt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = stCol,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (list.size > 1) {
                                                Text(
                                                    text = "+${list.size - 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            if (hasNote) {
                                                Text(
                                                    text = "有笔记",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (isTodayCol && needleNodeOffset != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = NODE_HEIGHT * needleNodeOffset - 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.5.dp)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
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

internal fun resolveEffectiveScheduleSlots(
    slots: List<PeriodSlot>,
    courses: List<CourseItem>
): List<PeriodSlot> {
    val maxCourseNode = courses.maxOfOrNull {
        (it.startNode + it.step - 1).coerceAtLeast(it.startNode)
    } ?: 0
    val targetCount = maxOf(slots.size, maxCourseNode, 1).coerceAtMost(20)
    if (slots.size >= targetCount) return slots
    val result = slots.toMutableList()
    var lastEndMin = result.lastOrNull()?.endTime?.let {
        runCatching { LocalTime.parse(it.trim()) }.getOrNull()?.let { t -> t.hour * 60 + t.minute }
    } ?: (21 * 60 + 55)
    for (node in (result.size + 1)..targetCount) {
        val startMin = (lastEndMin + 10).coerceAtMost(23 * 60 + 40)
        val endMin = (startMin + 45).coerceAtMost(23 * 60 + 59)
        result.add(
            PeriodSlot(
                id = node.toString(),
                label = "第 $node 节",
                startTime = String.format(Locale.US, "%02d:%02d", startMin / 60, startMin % 60),
                endTime = String.format(Locale.US, "%02d:%02d", endMin / 60, endMin % 60)
            )
        )
        lastEndMin = endMin
    }
    return result
}

internal fun computeTimetableNeedleNodeOffset(
    now: LocalTime,
    slots: List<PeriodSlot>
): Float? {
    if (slots.isEmpty()) return null
    val parsed = slots.mapNotNull { slot ->
        val s = runCatching { LocalTime.parse(slot.startTime.trim()) }.getOrNull() ?: return@mapNotNull null
        val e = runCatching { LocalTime.parse(slot.endTime.trim()) }.getOrNull() ?: return@mapNotNull null
        val sMin = s.hour * 60 + s.minute
        val eMin = e.hour * 60 + e.minute
        if (eMin > sMin) sMin to eMin else null
    }
    if (parsed.size != slots.size) return null
    val nowMin = now.hour * 60 + now.minute
    val firstStart = parsed.first().first
    val lastEnd = parsed.last().second
    if (nowMin < firstStart - 20 || nowMin > lastEnd + 20) return null
    if (nowMin < firstStart) return 0.04f
    if (nowMin >= lastEnd) return (parsed.size - 0.04f).coerceAtLeast(0f)

    for (i in parsed.indices) {
        val (sMin, eMin) = parsed[i]
        if (nowMin in sMin..eMin) {
            val frac = (nowMin - sMin).toFloat() / (eMin - sMin).coerceAtLeast(1)
            return (i + frac).coerceIn(0f, parsed.size.toFloat())
        }
        val nextStart = parsed.getOrNull(i + 1)?.first
        if (nextStart != null && nowMin in (eMin + 1) until nextStart) {
            return (i + 1).toFloat()
        }
    }
    return null
}

@Composable
private fun UnscheduledCoursesSection(
    list: List<com.kejipad.app.model.UnscheduledCourse>,
    onManualRecord: (com.kejipad.app.model.UnscheduledCourse) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("无固定排课时间实践课", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Surface(shape = RoundedCornerShape(999.dp), color = keJiColors.warning.copy(alpha = 0.14f)) {
                        Text("随时手动开录", style = MaterialTheme.typography.labelSmall, color = keJiColors.warning.onTint(0.14f), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Text("共 ${list.size} 门", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (list.isEmpty()) {
                Text("暂无无固定排课实践课程。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                list.forEach { u ->
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Card),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (u.code.isNotBlank()) "${u.name} (${u.code})" else u.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "教师：${u.teacher} · ${u.className} ${u.groupInfo}".trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = { onManualRecord(u) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("开录")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoursePanel(onDismiss: () -> Unit, origin: Rect? = null, content: @Composable (close: () -> Unit) -> Unit) {
    val entrance = remember { androidx.compose.animation.core.Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val close = { closing = true }
    LaunchedEffect(closing) {
        if (closing) {
            entrance.animateTo(0f, tween(135))
            onDismiss()
        } else entrance.animateTo(1f, tween(210))
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val wide = maxWidth >= 760.dp
            var panelBounds by remember { mutableStateOf<Rect?>(null) }
            Box(Modifier.fillMaxSize().clickable(onClickLabel = "取消", onClick = close))
            Surface(
                modifier = Modifier.align(Alignment.CenterEnd)
                    .width(if (wide) 480.dp else maxWidth).fillMaxHeight()
                    .onGloballyPositioned { panelBounds = it.boundsInWindow() }
                    .graphicsLayer {
                        val remaining = 1f - entrance.value
                        val box = panelBounds
                        if (origin != null && box != null && box.width > 0 && box.height > 0) {
                            val scale = (origin.width / box.width).coerceIn(.28f, .85f)
                            scaleX = 1f - remaining * (1f - scale)
                            scaleY = scaleX
                            translationX = remaining * (origin.center.x - box.center.x)
                            translationY = remaining * (origin.center.y - box.center.y)
                        } else if (wide) translationX = remaining * 100.dp.toPx()
                        alpha = 1f - remaining * remaining
                    },
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = if (wide) KeJiRadius.Container else 0.dp, bottomStart = if (wide) KeJiRadius.Container else 0.dp)
            ) {
                content(close)
            }
        }
    }
}

@Composable
private fun CourseDetailDialog(
    origin: Rect?,
    slotCourses: List<CourseItem>,
    course: CourseItem,
    leadMinutes: Int,
    currentWeek: Int,
    lessonNotes: List<com.kejipad.app.model.ClassNote>,
    unlinked: List<com.kejipad.app.model.ClassNote>,
    linkNote: (String) -> Unit,
    openLesson: (String) -> Unit,
    onSelectCourse: (CourseItem) -> Unit,
    onDismiss: () -> Unit,
    onToggleAuto: (CourseItem) -> Unit,
    lecturePromptPresets: List<com.kejipad.app.model.PromptPreset>,
    onChangeLecturePrompt: (String?, Int?) -> Unit,
    onToggleSkipWeek: (CourseItem) -> Unit,
    onEdit: (CourseItem) -> Unit,
    onDelete: (CourseItem) -> Unit,
    onStartRecordNow: (CourseItem) -> Unit,
    onViewNotes: (CourseItem) -> Unit
) {
    val accent = courseAccentColor(course.colorIndex)
    val skipped = course.isSkippedInWeek(currentWeek)
    val triggerText = remember(course.startTime, leadMinutes) {
        val parts = course.startTime.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val total = (h * 60 + m - leadMinutes).coerceAtLeast(0)
        String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    var confirmDelete by remember(course.id) { mutableStateOf(false) }
    if (confirmDelete) {
        KeJiAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("从课表删除这门课？") },
            text = { Text("《${course.name}》的所有上课周次都会从当前学期移除。已有笔记和录音会保留。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(course) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                    Text("删除课程", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") } }
        )
    }
    CoursePanel(onDismiss, origin) { closePanel ->
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (slotCourses.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slotCourses.forEach { candidate ->
                            val isCur = candidate.id == course.id
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = if (isCur) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable { onSelectCourse(candidate) }
                            ) {
                                Text(
                                    text = candidate.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
                            Text(course.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Row {
                            IconButton(onClick = { onEdit(course) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "编辑课程", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = closePanel, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        text = "${DAY_NAMES[course.dayOfWeek]} 第${course.startNode}-${course.startNode + course.step - 1}节 (${course.startTime}-${course.endTime}) · ${course.room}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "教师：${course.teacher} · 周次：${course.weeksText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("自动定时录音", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Switch(checked = course.autoRecord, onCheckedChange = { onToggleAuto(course) })
                        }
                        CourseLecturePromptSelector(
                            courseId = course.id,
                            week = currentWeek,
                            recurringId = course.lecturePromptPresetId,
                            overrideId = course.lecturePromptOverrides[currentWeek],
                            presets = lecturePromptPresets,
                            onSelect = onChangeLecturePrompt
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val skippedSet = remember(course.skippedWeeks, course.skipWeekNumber) {
                                buildSet {
                                    addAll(course.skippedWeeks)
                                    if (course.skipWeekNumber > 0) add(course.skipWeekNumber)
                                }.sorted()
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (skipped) "第 $currentWeek 周已设置跳过" else "节假日/多周跳过管理",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                if (skippedSet.isNotEmpty()) {
                                    Text(
                                        text = "已跳过周次：第 ${skippedSet.joinToString(",")} 周",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            OutlinedButton(onClick = { onToggleSkipWeek(course) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("设置跳过周")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "课前 $leadMinutes 分钟提醒  ·  $triggerText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartRecordNow(course) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("开始录制本课")
                    }
                    lessonNotes.forEach { note ->
                        Button(onClick = { openLesson(note.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (lessonNotes.size == 1) "查看本节笔记" else note.title + " · " + note.createdAtText)
                        }
                    }
                    if (unlinked.isNotEmpty() && course.isActiveInWeek(currentWeek) && !course.isSkippedInWeek(currentWeek)) {
                        var picking by remember(course.id) { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { picking = true }) { Text("关联已有笔记") }
                            androidx.compose.material3.DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                                unlinked.forEach { note ->
                                    androidx.compose.material3.DropdownMenuItem(text = { Text(note.title + " · " + note.createdAtText) },
                                        onClick = { picking = false; linkNote(note.id) })
                                }
                            }
                        }
                    }
                    run {
                        OutlinedButton(
                            onClick = { onViewNotes(course) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text("查看本科目全部笔记") }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.End), shape = RoundedCornerShape(KeJiRadius.Control)) {
                Text("删除课程", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun SemesterManagerDialog(
    semesters: List<com.kejipad.app.model.SemesterData>,
    activeSemester: com.kejipad.app.model.SemesterData,
    onDismiss: () -> Unit,
    onSwitch: (String) -> Unit,
    onCreate: (String, String, String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onUpdateStartDate: (String) -> Unit
) {
    val context = LocalContext.current
    var newName by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    var newStart by rememberSaveable { mutableStateOf("") }
    val validMonday = runCatching { LocalDate.parse(newStart.trim()).dayOfWeek.value == 1 }.getOrDefault(false)
    var startDateDraft by remember(activeSemester.id, activeSemester.startDate) { mutableStateOf(activeSemester.startDate) }
    var renameTargetId by remember { mutableStateOf("") }
    var renameText by remember { mutableStateOf("") }

    KeJiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("多学期管理与自动算周", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("每个学期独立保存课表、录音文件夹与 AI 笔记：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                semesters.forEach { sem ->
                    val isCur = sem.id == activeSemester.id
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Card),
                        color = if (isCur) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clickable { onSwitch(sem.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sem.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Text("${sem.courses.size} 门课 · ${sem.notes.size} 篇笔记 · 第 ${sem.currentWeek} 周", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                IconButton(onClick = { renameTargetId = sem.id; renameText = sem.name }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "重命名", modifier = Modifier.size(16.dp))
                                }
                                if (semesters.size > 1) {
                                    IconButton(onClick = { onDelete(sem.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                if (renameTargetId.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("修改学期名") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                        Button(onClick = { onRename(renameTargetId, renameText); renameTargetId = "" }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存") }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("当前学期开学第 1 周周一（选择任意日期自动对齐周一并算周）：", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = startDateDraft,
                        onValueChange = { startDateDraft = it },
                        placeholder = { Text("yyyy-MM-dd") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedButton(onClick = {
                        showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                            startDateDraft = pickedMonday
                        }
                    }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("日历")
                    }
                    Button(onClick = { onUpdateStartDate(startDateDraft) }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("应用") }
                }
                Text(
                    text = "按 $startDateDraft 推算本周为第 ${AppRepository.calculateWeekFromDate(startDateDraft)} 周",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("新建学期：", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("名称（如 大三下）") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                    OutlinedTextField(value = newCode, onValueChange = { newCode = it }, label = { Text("代码（选填）") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                }
                OutlinedTextField(value = newStart, onValueChange = { newStart = it },
                    label = { Text("第一周周一（YYYY-MM-DD）") }, singleLine = true,
                    isError = newStart.isNotBlank() && !validMonday,
                    supportingText = { if (newStart.isNotBlank() && !validMonday) Text("请填写有效的周一日期，如 2026-09-07") },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(KeJiRadius.Card))
                Button(enabled = newName.isNotBlank() && validMonday, onClick = { onCreate(newName, newCode, newStart.trim()) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(KeJiRadius.Control)) {
                    Text("新建并切换至该学期")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseEditDialog(
    existingCourses: List<CourseItem>, currentWeek: Int,
    initial: CourseItem?,
    newSlot: Pair<Int, Int>?,
    slots: List<PeriodSlot>,
    onDismiss: () -> Unit,
    onSave: (CourseItem) -> Unit
) {
    var templateId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var teacher by rememberSaveable { mutableStateOf(initial?.teacher.orEmpty()) }
    var room by rememberSaveable { mutableStateOf(initial?.room.orEmpty()) }
    var dayIdx by rememberSaveable { mutableIntStateOf(initial?.dayOfWeek ?: newSlot?.first ?: 0) }
    var startNode by rememberSaveable { mutableIntStateOf(initial?.startNode?.coerceIn(1, slots.size.coerceAtLeast(1)) ?: newSlot?.second ?: 1) }
    var step by rememberSaveable { mutableIntStateOf(initial?.step?.coerceIn(1, 8) ?: minOf(2, (slots.size - startNode + 1).coerceAtLeast(1))) }
    var weeksText by rememberSaveable { mutableStateOf(initial?.weeksText ?: "1-16周") }

    val startSlot = slots.find { it.id == startNode.toString() } ?: slots.firstOrNull()
    val endNode = (startNode + step - 1).coerceAtMost(slots.size.coerceAtLeast(1))
    val endSlot = slots.find { it.id == endNode.toString() } ?: startSlot

    var useOwnTime by rememberSaveable(initial?.id) {
        val first = slots.find { it.id == initial?.startNode?.toString() }
        val last = slots.find { it.id == initial?.let { c -> c.startNode + c.step - 1 }?.toString() }
        mutableStateOf(initial != null && (initial.startTime != first?.startTime || initial.endTime != last?.endTime))
    }
    var ownStart by rememberSaveable(initial?.id) { mutableStateOf(initial?.startTime ?: startSlot?.startTime.orEmpty()) }
    var ownEnd by rememberSaveable(initial?.id) { mutableStateOf(initial?.endTime ?: endSlot?.endTime.orEmpty()) }
    val chosenStart = if (useOwnTime) ownStart.trim() else startSlot?.startTime.orEmpty()
    val chosenEnd = if (useOwnTime) ownEnd.trim() else endSlot?.endTime.orEmpty()
    val startClock = com.kejipad.app.model.parseScheduleClock(chosenStart)
    val endClock = com.kejipad.app.model.parseScheduleClock(chosenEnd)
    val timesValid = startClock != null && endClock != null && startClock != endClock &&
        (endClock > startClock || initial?.let { it.startTime == chosenStart && it.endTime == chosenEnd } == true)
    val activeWeeks = remember(weeksText) { ExcelScheduleCodec.parseActiveWeeks(weeksText) }
    CoursePanel(onDismiss) { closePanel ->
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (initial == null) "添加课程" else "编辑课程",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("${DAY_NAMES.getOrNull(dayIdx).orEmpty()}   ·   第${startNode}节起   ·   $chosenStart – $chosenEnd",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (initial == null && existingCourses.isNotEmpty()) {
                    Text("从本学期导入", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            name = ""; teacher = ""; room = ""; weeksText = "1-16周"; templateId = null
                            step = minOf(2, (slots.size-startNode+1).coerceAtLeast(1))
                        }) { Text("＋ 独立新课") }
                        existingCourses.distinctBy { it.name to it.teacher }.forEach { item ->
                            androidx.compose.material3.FilterChip(selected = templateId == item.id, onClick = {
                                templateId = item.id
                                name = item.name; teacher = item.teacher; room = item.room
                                step = item.step.coerceIn(1, minOf(8, slots.size-startNode+1).coerceAtLeast(1))
                                weeksText = "${currentWeek}周"
                            }, label = { Text(item.name) })
                        }
                    }
                    Row {
                        val last = maxOf(currentWeek, existingCourses.maxOf { it.endWeek })
                        TextButton(onClick = { weeksText = "${currentWeek}周" }) { Text("仅第${currentWeek}周") }
                        TextButton(onClick = { weeksText = "$currentWeek-${last}周" }) { Text("剩余周次") }
                        TextButton(onClick = { weeksText = "1-${last}周" }) { Text("全学期") }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("课程名称") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(KeJiRadius.Card))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = teacher, onValueChange = { teacher = it }, label = { Text("教师") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                    OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text("教室") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                }
                Text("星期", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_NAMES.forEachIndexed { idx, label ->
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (dayIdx == idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { dayIdx = idx }
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (dayIdx == idx) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp))
                        }
                    }
                }
                if (initial != null && (dayIdx != initial.dayOfWeek || startNode != initial.startNode || step != initial.step)) {
                    val before = DAY_NAMES.getOrNull(initial.dayOfWeek).orEmpty() + " " + initial.startTime + "–" + initial.endTime
                    val after = DAY_NAMES.getOrNull(dayIdx).orEmpty() + " $chosenStart–$chosenEnd"
                    androidx.compose.animation.Crossfade(after, animationSpec = tween(160), label = "timeChange") { target ->
                        Text("$before  →  $target", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text("起始节次", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..slots.size).forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (startNode == n) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { startNode = n; if (n + step - 1 > slots.size) step = 1 }
                        ) {
                            Text("第${n}节", style = MaterialTheme.typography.labelLarge, color = if (startNode == n) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 9.dp, vertical = 11.dp))
                        }
                    }
                }
                Text("连续节数", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..minOf(8, slots.size - startNode + 1)).forEach { st ->
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (step == st) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { step = st }
                        ) {
                            Text("${st}节", style = MaterialTheme.typography.labelLarge, color = if (step == st) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("自定上课时间", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useOwnTime, onCheckedChange = { custom ->
                        if (custom && !useOwnTime) {
                            ownStart = startSlot?.startTime.orEmpty()
                            ownEnd = endSlot?.endTime.orEmpty()
                        }
                        useOwnTime = custom
                    })
                }
                if (useOwnTime) {
                    Text("节次决定课表位置；提醒和显示按实际时刻。", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(ownStart, { ownStart = it }, Modifier.weight(1f),
                            label = { Text("开始（如 12:30）") }, singleLine = true, isError = !timesValid)
                        OutlinedTextField(ownEnd, { ownEnd = it }, Modifier.weight(1f),
                            label = { Text("结束") }, singleLine = true, isError = !timesValid)
                    }
                    if (!timesValid) Text("需填写有效的当日起止时刻，且结束晚于开始。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(
                    value = weeksText,
                    onValueChange = { weeksText = it },
                    label = { Text("上课周次（如 1-5,7-10）") },
                    isError = activeWeeks.isEmpty(),
                    supportingText = { if (activeWeeks.isEmpty()) Text("请填写 1 至 30 周内的有效周次") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(KeJiRadius.Card)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = closePanel, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
                Spacer(Modifier.width(12.dp))
                Button(
                    enabled = timesValid && name.isNotBlank() && activeWeeks.isNotEmpty() && startSlot != null && startNode + step - 1 <= slots.size,
                    onClick = {
                        val aw = activeWeeks
                        val (sw, ew, wt) = ExcelScheduleCodec.parseWeeksRange(weeksText)
                        val item = (initial ?: CourseItem(
                            id = "c_${UUID.randomUUID().toString().take(8)}",
                            name = name,
                            teacher = teacher,
                            room = room,
                            dayOfWeek = dayIdx,
                            slotId = startNode.toString(),
                            startNode = startNode,
                            step = step,
                            startTime = startSlot?.startTime ?: "07:40",
                            endTime = endSlot?.endTime ?: "09:20",
                            colorIndex = existingCourses.find { it.id == templateId }?.colorIndex ?: kotlin.math.abs(name.hashCode() % 8),
                            keywords = existingCourses.find { it.id == templateId }?.keywords.orEmpty()
                        )).copy(
                            name = name.trim(),
                            teacher = teacher.trim().ifBlank { "授课教师" },
                            room = room.trim().ifBlank { "教室" },
                            dayOfWeek = dayIdx,
                            slotId = startNode.toString(),
                            startNode = startNode,
                            step = step,
                            startTime = startClock?.let { com.kejipad.app.model.scheduleClockText(it) } ?: chosenStart,
                            endTime = endClock?.let { com.kejipad.app.model.scheduleClockText(it) } ?: chosenEnd,
                            weeksText = weeksText.trim(),
                            startWeek = sw,
                            endWeek = ew,
                            weekType = wt,
                            activeWeeks = aw,
                            spanSlots = step
                        )
                        onSave(item)
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("保存") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiWeekSkipDialog(
    course: CourseItem,
    currentWeek: Int,
    onDismiss: () -> Unit,
    onSave: (Set<Int>) -> Unit
) {
    val initial = remember(course.id) {
        buildSet {
            addAll(course.skippedWeeks)
            if (course.skipWeekNumber > 0) add(course.skipWeekNumber)
        }
    }
    var selectedWeeks by remember(course.id) { mutableStateOf(initial) }

    KeJiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("跳过周次设置 · ${course.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "勾选调休、法定节假日或停课周次，对应周次将不会自动弹出录音提醒（当前第 $currentWeek 周）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..20).forEach { w ->
                        val active = selectedWeeks.contains(w)
                        val isCur = w == currentWeek
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedWeeks = if (active) selectedWeeks - w else selectedWeeks + w
                            },
                            label = {
                                Text(if (isCur) "第${w}周(本)" else "第${w}周")
                            }
                        )
                    }
                }
                if (selectedWeeks.isNotEmpty()) {
                    Text(
                        text = "已选择跳过：第 ${selectedWeeks.sorted().joinToString("、")} 周",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selectedWeeks.isNotEmpty()) {
                    TextButton(onClick = { selectedWeeks = emptySet() }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("全部清空") }
                }
                Button(onClick = { onSave(selectedWeeks) }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存设置") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
        }
    )
}

@Composable
private fun MultiSheetImportDialog(
    fileName: String,
    sheets: List<ExcelSheetSummary>,
    onDismiss: () -> Unit,
    onImportSinglePreview: (Int) -> Unit,
    onBatchImport: (Map<Int, String>) -> Unit
) {
    val starts = remember(sheets) { androidx.compose.runtime.mutableStateMapOf<Int, String>() }
    var checkedIndices by remember(sheets) {
        mutableStateOf(sheets.filter { it.courseCount > 0 }.map { it.index }.toSet())
    }

    KeJiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检测到多工作表 Excel ($fileName)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "可勾选需要导入的工作表批量新建学期，或点击右侧「预览」单独查看某一张：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                sheets.forEach { s ->
                    val checked = checkedIndices.contains(s.index)
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    checkedIndices = if (checked) checkedIndices - s.index else checkedIndices + s.index
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    checkedIndices = if (c) checkedIndices + s.index else checkedIndices - s.index
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "约 ${s.courseCount} 门课程 · ${s.rowCount} 行数据",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (s.courseCount > 0) keJiColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onImportSinglePreview(s.index) }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("预览") }
                        }
                    }
                    if (checked) ImportWeekButton(starts[s.index].orEmpty()) { starts[s.index] = it }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = checkedIndices.isNotEmpty() && checkedIndices.all { !starts[it].isNullOrBlank() },
                onClick = { onBatchImport(checkedIndices.associateWith { starts.getValue(it) }) },
                shape = RoundedCornerShape(KeJiRadius.Control)
            ) { Text("批量导入 (${checkedIndices.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
        }
    )
}

@Composable
private fun WeekCalibrationDialog(
    semesterName: String,
    currentWeek: Int,
    currentStartDate: String,
    onDismiss: () -> Unit,
    onApplyStartDate: (String) -> Unit,
    onCalibrateWeekAsToday: (Int) -> Unit,
    onJumpWeekPreview: (Int) -> Unit
) {
    val context = LocalContext.current
    var startDateDraft by remember(currentStartDate) { mutableStateOf(currentStartDate) }
    var targetTodayWeek by remember(currentWeek) { mutableIntStateOf(currentWeek.coerceIn(1, 26)) }
    val previewCalculatedWeek = remember(startDateDraft) {
        AppRepository.calculateWeekFromDate(startDateDraft)
    }
    val inferredMonday = remember(targetTodayWeek) {
        AppRepository.inferStartDateFromCurrentWeek(targetTodayWeek)
    }

    KeJiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置第 1 周周一与教学周", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "当前学期：$semesterName · 当前显示第 $currentWeek 周（第 1 周周一：$currentStartDate）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("方式一：设定开学第 1 周周一（选任意天自动对齐周一）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = startDateDraft,
                                onValueChange = { startDateDraft = it },
                                placeholder = { Text("yyyy-MM-dd") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedButton(onClick = {
                                showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                                    startDateDraft = pickedMonday
                                }
                            }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("日历")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "推算本周：第 $previewCalculatedWeek 周",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(onClick = { onApplyStartDate(startDateDraft) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("按此周一算周")
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("方式二：直接告诉我「本周实际是第几周」（一键反推第 1 周周一）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { targetTodayWeek = (targetTodayWeek - 1).coerceIn(1, 26) },
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) { Text("-1") }
                                Text(
                                    text = "第 $targetTodayWeek 周",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                OutlinedButton(
                                    onClick = { targetTodayWeek = (targetTodayWeek + 1).coerceIn(1, 26) },
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) { Text("+1") }
                            }
                            Button(onClick = { onCalibrateWeekAsToday(targetTodayWeek) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("校准本周")
                            }
                        }
                        Text(
                            text = "确认后将自动把第 1 周周一设为 $inferredMonday，每日 00:05 跨周也不会再弹回。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("或仅切换当前预览周次：", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..20).forEach { w ->
                            FilterChip(
                                selected = w == currentWeek,
                                onClick = { onJumpWeekPreview(w) },
                                label = { Text("${w}周") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") }
        }
    )
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx)
        }
    }
    return uri.lastPathSegment
}

@Composable
internal fun ImportWeekButton(monday: String, select: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
        com.kejipad.app.ui.components.showWeekMondayDatePicker(ctx, monday, select)
    }, shape = RoundedCornerShape(KeJiRadius.Control)) {
        Text(if (monday.isBlank()) "新学期 · 选择第一周周一" else "第一周周一 · $monday")
    }
}
