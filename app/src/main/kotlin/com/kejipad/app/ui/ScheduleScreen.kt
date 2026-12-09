package com.kejipad.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.kejipad.app.ui.components.showWeekMondayDatePicker
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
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
import com.kejipad.app.ui.theme.CourseAccents
import com.kejipad.app.ui.theme.SuccessGreen
import com.kejipad.app.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val NODE_HEIGHT: Dp = 56.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(
    onOpenRecorder: () -> Unit,
    onOpenNoteForCourse: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onTestAlert: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semesters by AppRepository.semesters.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val unscheduled by AppRepository.unscheduled.collectAsState()
    val slots by AppRepository.slots.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val notes by AppRepository.notes.collectAsState()

    var showWeekend by rememberSaveable { mutableStateOf(false) }
    var onlyCurrentWeek by rememberSaveable { mutableStateOf(true) }
    var selectedCourseId by rememberSaveable { mutableStateOf("") }
    var activeDetailSlotCourses by remember { mutableStateOf<List<CourseItem>>(emptyList()) }
    var showActionsMenu by remember { mutableStateOf(false) }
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
    var editingCourse by remember { mutableStateOf<CourseItem?>(null) }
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
            Toast.makeText(context, "未授予麦克风权限，无法开启课堂录音", Toast.LENGTH_SHORT).show()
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

    val nextUpcoming = remember(courses, activeSemester.currentWeek, settings.leadMinutes) {
        ClassAlarmScheduler.getNextUpcomingCourse(courses, activeSemester.currentWeek, settings.leadMinutes)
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
                    Toast.makeText(context, "读取 Excel 失败：${err.message}", Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, "已导出标准 .xlsx 个人课表", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "导出失败：${err.message}", Toast.LENGTH_LONG).show()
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
                        modifier = modifier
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
                                    .background(if (nextUpcoming != null) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Text(
                                text = if (nextUpcoming != null) {
                                    "下节：${nextUpcoming.dayLabel} ${nextUpcoming.course.startTime}《${nextUpcoming.course.name}》(${nextUpcoming.triggerTimeText}弹窗)"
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
                                    onClick = { AppRepository.setSemesterWeek(context, activeSemester.currentWeek - 1) },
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
                                    Text(
                                        text = "第 ${activeSemester.currentWeek} 周",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = "设置第一周周一与教学周",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { AppRepository.setSemesterWeek(context, activeSemester.currentWeek + 1) },
                                    modifier = Modifier.size(34.dp)
                                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一周") }
                            }
                        }

                        if (includeUpcoming) {
                            UpcomingCoursePill()
                        }
                    }
                }

                @Composable
                fun HeaderActionsBar(modifier: Modifier = Modifier) {
                    Box(modifier = modifier) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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
                                    exportExcelLauncher.launch("${activeSemester.name}_第${activeSemester.currentWeek}周课表.xlsx")
                                }
                            )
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
                SingleNodeTimetableCard(
                    courses = courses,
                    slots = slots,
                    semesterStartDate = activeSemester.startDate,
                    currentWeek = activeSemester.currentWeek,
                    onlyCurrentWeek = onlyCurrentWeek,
                    showWeekend = showWeekend,
                    selectedCourseId = selectedCourseId,
                    courseHasNotes = { name -> notes.any { it.courseName == name } },
                    onSelectSlot = { slotList ->
                        selectedCourseId = slotList.firstOrNull()?.id.orEmpty()
                        activeDetailSlotCourses = slotList
                    }
                )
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

    if (activeDetailSlotCourses.isNotEmpty()) {
        val liveSlotCourses = activeDetailSlotCourses.mapNotNull { candidate ->
            courses.find { it.id == candidate.id }
        }
        val activeCourse = liveSlotCourses.find { it.id == selectedCourseId } ?: liveSlotCourses.firstOrNull()
        if (activeCourse == null) {
            LaunchedEffect(Unit) { activeDetailSlotCourses = emptyList() }
        } else {
            CourseDetailDialog(
                slotCourses = liveSlotCourses,
                course = activeCourse,
                leadMinutes = settings.leadMinutes,
                currentWeek = activeSemester.currentWeek,
                hasNotes = notes.any { it.courseName == activeCourse.name },
                onSelectCourse = { c -> selectedCourseId = c.id },
                onDismiss = { activeDetailSlotCourses = emptyList() },
                onToggleAuto = { c -> AppRepository.updateCourse(context, c.copy(autoRecord = !c.autoRecord)) },
                onToggleSkipWeek = { c -> skipWeeksCourse = c },
                onEdit = { c ->
                    activeDetailSlotCourses = emptyList()
                    editingCourse = c
                },
                onDelete = { c ->
                    AppRepository.deleteCourse(context, c.id)
                    activeDetailSlotCourses = activeDetailSlotCourses.filterNot { it.id == c.id }
                    Toast.makeText(context, "已删除《${c.name}》", Toast.LENGTH_SHORT).show()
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
                            scheduleDesc = "教师：${c.teacher} · 定时：${c.startTime}-${c.endTime}"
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
                        Toast.makeText(context, "第1周周一已设为 $monday，当前自动计算为第 $week 周", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT).show()
                    }
            }
        )
    }

    if (showWeekCalibrationDialog) {
        WeekCalibrationDialog(
            semesterName = activeSemester.name,
            currentWeek = activeSemester.currentWeek,
            currentStartDate = activeSemester.startDate,
            onDismiss = { showWeekCalibrationDialog = false },
            onApplyStartDate = { dateStr ->
                AppRepository.setSemesterStartDateAndRecalc(context, dateStr)
                    .onSuccess { (monday, week) ->
                        showWeekCalibrationDialog = false
                        Toast.makeText(context, "第1周周一已设为 $monday，当前为第 $week 周", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT).show()
                    }
            },
            onCalibrateWeekAsToday = { targetWeek ->
                val (monday, week) = AppRepository.calibrateWeekAsToday(context, targetWeek)
                showWeekCalibrationDialog = false
                Toast.makeText(context, "已锁定本周为第 $week 周（第1周周一自动校准为 $monday）", Toast.LENGTH_LONG).show()
            },
            onJumpWeekPreview = { targetWeek ->
                AppRepository.setSemesterWeek(context, targetWeek)
                showWeekCalibrationDialog = false
            }
        )
    }

    if (showCreateCourseDialog || editingCourse != null) {
        CourseEditDialog(
            initial = editingCourse,
            slots = slots,
            onDismiss = { showCreateCourseDialog = false; editingCourse = null },
            onSave = { item ->
                AppRepository.addOrUpdateCourse(context, item)
                selectedCourseId = item.id
                showCreateCourseDialog = false
                editingCourse = null
                Toast.makeText(context, "已保存课程《${item.name}》", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(
                    context,
                    if (updatedWeeks.isEmpty()) "已取消《${target.name}》的跳过周次"
                    else "已保存跳过周次：第 ${updatedWeeks.sorted().joinToString(",")} 周",
                    Toast.LENGTH_SHORT
                ).show()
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
                        .onFailure { Toast.makeText(context, "解析工作表失败：${it.message}", Toast.LENGTH_LONG).show() }
                }
            },
            onBatchImport = { selectedIndices ->
                multiSheetWizard = null
                scope.launch {
                    val count = withContext(Dispatchers.IO) {
                        var importedSemesters = 0
                        selectedIndices.forEach { sIdx ->
                            val meta = sheets.find { it.index == sIdx } ?: return@forEach
                            val res = ExcelScheduleCodec.parseExcelSheetByIndex(bytes, fileName, sIdx, slots)
                            if (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()) {
                                val semTitle = meta.name
                                AppRepository.importIntoSemester(context, res, createNewSemesterName = semTitle)
                                importedSemesters++
                            }
                        }
                        importedSemesters
                    }
                    Toast.makeText(context, "已批量导入 $count 个工作表并自动建立对应学期", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    importPreview?.let { res ->
        var newSemName by remember(res) {
            mutableStateOf(res.detectedSemesterName?.let { "学期 $it" } ?: "新学期课表")
        }
        AlertDialog(
            onDismissRequest = { if (!isAiParsing) importPreview = null },
            title = { Text("课表导入预览", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(res.diagnosticMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    if (res.detectedSlots.isNotEmpty()) {
                        Text(
                            text = "已提取 ${res.detectedSlots.size} 节精准作息（第1节 ${res.detectedSlots.first().startTime} 起）",
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessGreen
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
                        modifier = Modifier.fillMaxWidth()
                    )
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
                                        Toast.makeText(context, "大模型已解析并导入 ${list.size} 门课程", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "AI 解析失败：${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        ) { Text(if (isAiParsing) "解析中..." else "AI 智能解析") }
                    }
                    OutlinedButton(
                        enabled = !isAiParsing && (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()),
                        onClick = {
                            AppRepository.importIntoSemester(context, res, createNewSemesterName = null)
                            importPreview = null
                            Toast.makeText(context, "已导入到当前学期「${activeSemester.name}」", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("导入当前学期") }
                    Button(
                        enabled = !isAiParsing && (res.scheduledCourses.isNotEmpty() || res.unscheduledCourses.isNotEmpty()),
                        onClick = {
                            AppRepository.importIntoSemester(context, res, createNewSemesterName = newSemName)
                            importPreview = null
                            Toast.makeText(context, "已新建学期「$newSemName」并完成导入", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("新建学期导入") }
                }
            },
            dismissButton = {
                TextButton(enabled = !isAiParsing, onClick = { importPreview = null }) { Text("取消") }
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
    courseHasNotes: (String) -> Boolean,
    onSelectSlot: (List<CourseItem>) -> Unit
) {
    val visibleDays = if (showWeekend) 7 else 5
    val nodeCount = slots.size.coerceAtLeast(11)
    val totalGridHeight = NODE_HEIGHT * nodeCount
    val todayDayIndex: Int? = remember(semesterStartDate, currentWeek) {
        runCatching {
            val semMonday = LocalDate.parse(semesterStartDate.trim())
            val weekStart = semMonday.plusDays(((currentWeek - 1).coerceAtLeast(0)) * 7L)
            val today = LocalDate.now()
            val diff = ChronoUnit.DAYS.between(weekStart, today).toInt()
            if (diff in 0..6) diff else null
        }.getOrNull()
    }
    val nowTime: LocalTime = remember(todayDayIndex) { LocalTime.now() }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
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
                                if (isTodayCol) {
                                    KeJiStatusTag("今天", KeJiStatusTone.PRIMARY)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.width(gridContentWidth), color = MaterialTheme.colorScheme.outlineVariant)

                // 单节跨行网格主体
                Row(modifier = Modifier.width(gridContentWidth).height(totalGridHeight)) {
                    // 左侧 1~11 节时间轴
                    Column(
                        modifier = Modifier
                            .width(timeAxisWidth)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.4f))
                    ) {
                    slots.take(nodeCount).forEachIndexed { idx, slot ->
                        Box(
                            modifier = Modifier.fillMaxWidth().height(NODE_HEIGHT),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(slot.startTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (idx < nodeCount - 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }

                // 右侧每天一列，按 startNode 与 step 绝对定位铺展
                for (d in 0 until visibleDays) {
                    val isTodayCol = todayDayIndex == d
                    val dayCourses = courses.filter { c ->
                        c.dayOfWeek == d && (!onlyCurrentWeek || c.isActiveInWeek(currentWeek))
                    }.sortedWith(compareByDescending<CourseItem> { it.isActiveInWeek(currentWeek) }.thenBy { it.startNode })

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (isTodayCol) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.035f))
                                else Modifier
                            )
                    ) {
                        // 淡雅背景网格线
                        Column(modifier = Modifier.fillMaxSize()) {
                            repeat(nodeCount) { idx ->
                                Spacer(modifier = Modifier.fillMaxWidth().height(NODE_HEIGHT))
                                if (idx < nodeCount - 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                                }
                            }
                        }

                        // 按起始节次分组，避免同节重叠遮挡
                        val groupedByNode = dayCourses.groupBy { it.startNode.coerceIn(1, nodeCount) }
                        groupedByNode.forEach { (node, list) ->
                            val topOffset = NODE_HEIGHT * (node - 1)
                            val primary = list.first()
                            val blockHeight = (NODE_HEIGHT * primary.step.coerceIn(1, nodeCount - node + 1)) - 4.dp
                            val accent = CourseAccents[primary.colorIndex % CourseAccents.size]
                            val isSel = list.any { it.id == selectedCourseId }
                            val activeWeek = primary.isActiveInWeek(currentWeek)
                            val skipped = primary.isSkippedInWeek(currentWeek)
                            val hasNote = courseHasNotes(primary.name)
                            val isOngoing = isTodayCol && activeWeek && !skipped && runCatching {
                                val st = LocalTime.parse(primary.startTime)
                                val et = LocalTime.parse(primary.endTime)
                                !nowTime.isBefore(st) && !nowTime.isAfter(et)
                            }.getOrDefault(false)

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = topOffset + 2.dp)
                                    .height(blockHeight)
                                    .padding(horizontal = 3.dp)
                                    .clickable { onSelectSlot(list) },
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = accent.copy(alpha = if (activeWeek) 0.14f else 0.05f),
                                border = BorderStroke(
                                    width = when {
                                        isSel -> 2.dp
                                        isOngoing -> 1.5.dp
                                        else -> 1.dp
                                    },
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.primary
                                        isOngoing -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        else -> accent.copy(alpha = 0.25f)
                                    }
                                )
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .background(accent.copy(alpha = if (activeWeek) 1f else 0.35f))
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 7.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = primary.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (activeWeek) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = if (primary.step >= 3) 3 else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = primary.room.replace("(观澜湖)", ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (primary.step >= 3) {
                                                Text(
                                                    text = "${primary.startTime}-${primary.endTime}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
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
                                                !primary.autoRecord -> "手动" to MaterialTheme.colorScheme.onSurfaceVariant
                                                skipped -> "跳过" to WarningAmber
                                                else -> "自动录" to SuccessGreen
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
                                                    text = "笔记",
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
                    }
                }
            }
            }
            }
        }
    }
}

@Composable
private fun UnscheduledCoursesSection(
    list: List<com.kejipad.app.model.UnscheduledCourse>,
    onManualRecord: (com.kejipad.app.model.UnscheduledCourse) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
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
                    Surface(shape = RoundedCornerShape(999.dp), color = WarningAmber.copy(alpha = 0.14f)) {
                        Text("随时手动开录", style = MaterialTheme.typography.labelSmall, color = WarningAmber, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Text("共 ${list.size} 门", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (list.isEmpty()) {
                Text("暂无无固定排课实践课程。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                list.forEach { u ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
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
                            Button(onClick = { onManualRecord(u) }, shape = RoundedCornerShape(10.dp)) {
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
private fun CourseDetailDialog(
    slotCourses: List<CourseItem>,
    course: CourseItem,
    leadMinutes: Int,
    currentWeek: Int,
    hasNotes: Boolean,
    onSelectCourse: (CourseItem) -> Unit,
    onDismiss: () -> Unit,
    onToggleAuto: (CourseItem) -> Unit,
    onToggleSkipWeek: (CourseItem) -> Unit,
    onEdit: (CourseItem) -> Unit,
    onDelete: (CourseItem) -> Unit,
    onStartRecordNow: (CourseItem) -> Unit,
    onViewNotes: (CourseItem) -> Unit
) {
    val accent = CourseAccents[course.colorIndex % CourseAccents.size]
    val skipped = course.isSkippedInWeek(currentWeek)
    val triggerText = remember(course.startTime, leadMinutes) {
        val parts = course.startTime.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val total = (h * 60 + m - leadMinutes).coerceAtLeast(0)
        String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (slotCourses.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slotCourses.forEach { candidate ->
                            val isCur = candidate.id == course.id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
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
                            Text(course.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Row {
                            IconButton(onClick = { onEdit(course) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "编辑课程", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDelete(course) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "删除课程", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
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
                    shape = RoundedCornerShape(14.dp),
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
                            OutlinedButton(onClick = { onToggleSkipWeek(course) }, shape = RoundedCornerShape(8.dp)) {
                                Text("设置跳过周")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "触发时刻：$triggerText（提前 $leadMinutes 分钟弹窗开录）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartRecordNow(course) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("立即进入录音台录制本课")
                    }
                    if (hasNotes) {
                        OutlinedButton(
                            onClick = { onViewNotes(course) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("查看该课程 AI 课堂笔记 →") }
                    }
                }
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
    var startDateDraft by remember(activeSemester.id, activeSemester.startDate) { mutableStateOf(activeSemester.startDate) }
    var renameTargetId by remember { mutableStateOf("") }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("多学期管理与自动算周", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("每个学期独立保存课表、录音文件夹与 AI 笔记：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                semesters.forEach { sem ->
                    val isCur = sem.id == activeSemester.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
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
                        OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("修改学期名") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { onRename(renameTargetId, renameText); renameTargetId = "" }) { Text("保存") }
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
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                            startDateDraft = pickedMonday
                        }
                    }) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("日历")
                    }
                    Button(onClick = { onUpdateStartDate(startDateDraft) }) { Text("应用") }
                }
                Text(
                    text = "按 $startDateDraft 推算本周为第 ${AppRepository.calculateWeekFromDate(startDateDraft)} 周",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("新建学期：", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("名称（如 大三下）") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newCode, onValueChange = { newCode = it }, label = { Text("代码（选填）") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Button(enabled = newName.isNotBlank(), onClick = { onCreate(newName, newCode, "2027-03-01") }, modifier = Modifier.fillMaxWidth()) {
                    Text("新建并切换至该学期")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun CourseEditDialog(
    initial: CourseItem?,
    slots: List<PeriodSlot>,
    onDismiss: () -> Unit,
    onSave: (CourseItem) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var teacher by remember { mutableStateOf(initial?.teacher.orEmpty()) }
    var room by remember { mutableStateOf(initial?.room.orEmpty()) }
    var dayIdx by remember { mutableIntStateOf(initial?.dayOfWeek ?: 0) }
    var startNode by remember { mutableIntStateOf(initial?.startNode?.coerceIn(1, slots.size.coerceAtLeast(1)) ?: 1) }
    var step by remember { mutableIntStateOf(initial?.step?.coerceIn(1, 8) ?: 2) }
    var weeksText by remember { mutableStateOf(initial?.weeksText ?: "1-16周") }

    val startSlot = slots.find { it.id == startNode.toString() } ?: slots.firstOrNull()
    val endNode = (startNode + step - 1).coerceAtMost(slots.size.coerceAtLeast(1))
    val endSlot = slots.find { it.id == endNode.toString() } ?: startSlot

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加新课程" else "编辑课程", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("课程名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = teacher, onValueChange = { teacher = it }, label = { Text("教师") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text("教室") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("星期：", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_NAMES.forEachIndexed { idx, label ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (dayIdx == idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { dayIdx = idx }
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = if (dayIdx == idx) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("起始节次（共 ${slots.size} 节，当前时间：${startSlot?.startTime ?: "07:40"} - ${endSlot?.endTime ?: "09:20"}）：", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..slots.size.coerceAtLeast(11)).forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (startNode == n) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { startNode = n }
                        ) {
                            Text("第${n}节", style = MaterialTheme.typography.labelSmall, color = if (startNode == n) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("连上节数：", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4, 8).forEach { st ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (step == st) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { step = st }
                        ) {
                            Text("${st}节", style = MaterialTheme.typography.labelSmall, color = if (step == st) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                OutlinedTextField(
                    value = weeksText,
                    onValueChange = { weeksText = it },
                    label = { Text("上课周次（支持 1-5,7-10(周)）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val aw = ExcelScheduleCodec.parseActiveWeeks(weeksText)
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
                        colorIndex = kotlin.math.abs(name.hashCode()) % 8
                    )).copy(
                        name = name.trim(),
                        teacher = teacher.trim().ifBlank { "授课教师" },
                        room = room.trim().ifBlank { "教室" },
                        dayOfWeek = dayIdx,
                        slotId = startNode.toString(),
                        startNode = startNode,
                        step = step,
                        startTime = startSlot?.startTime ?: "07:40",
                        endTime = endSlot?.endTime ?: "09:20",
                        weeksText = weeksText.trim(),
                        startWeek = sw,
                        endWeek = ew,
                        weekType = wt,
                        activeWeeks = aw,
                        spanSlots = step
                    )
                    onSave(item)
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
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

    AlertDialog(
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
                    TextButton(onClick = { selectedWeeks = emptySet() }) { Text("全部清空") }
                }
                Button(onClick = { onSave(selectedWeeks) }) { Text("保存设置") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun MultiSheetImportDialog(
    fileName: String,
    sheets: List<ExcelSheetSummary>,
    onDismiss: () -> Unit,
    onImportSinglePreview: (Int) -> Unit,
    onBatchImport: (Set<Int>) -> Unit
) {
    var checkedIndices by remember(sheets) {
        mutableStateOf(sheets.filter { it.courseCount > 0 }.map { it.index }.toSet())
    }

    AlertDialog(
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
                        shape = RoundedCornerShape(10.dp),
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
                                    color = if (s.courseCount > 0) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onImportSinglePreview(s.index) }) { Text("预览") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = checkedIndices.isNotEmpty(),
                onClick = { onBatchImport(checkedIndices) }
            ) { Text("批量导入 (${checkedIndices.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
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

    AlertDialog(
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
                    shape = RoundedCornerShape(12.dp),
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
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                                    startDateDraft = pickedMonday
                                }
                            }) {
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
                            Button(onClick = { onApplyStartDate(startDateDraft) }) {
                                Text("按此周一算周")
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                                    shape = RoundedCornerShape(8.dp)
                                ) { Text("-1") }
                                Text(
                                    text = "第 $targetTodayWeek 周",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                OutlinedButton(
                                    onClick = { targetTodayWeek = (targetTodayWeek + 1).coerceIn(1, 26) },
                                    shape = RoundedCornerShape(8.dp)
                                ) { Text("+1") }
                            }
                            Button(onClick = { onCalibrateWeekAsToday(targetTodayWeek) }) {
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
            TextButton(onClick = onDismiss) { Text("关闭") }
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
