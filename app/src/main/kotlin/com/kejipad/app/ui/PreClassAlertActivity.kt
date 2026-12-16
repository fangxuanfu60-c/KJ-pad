package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiRadius
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kejipad.app.MainActivity
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.CourseItem
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.theme.KeJiPadTheme
import kotlinx.coroutines.delay

class PreClassAlertActivity : ComponentActivity() {

    private var currentCourseState by mutableStateOf<CourseItem?>(null)
    private var alertSeqState by mutableIntStateOf(0)
    private var pendingStartCourse: CourseItem? = null
    private var isRequestingPermission by mutableStateOf(false)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isRequestingPermission = false
        val pending = pendingStartCourse
        pendingStartCourse = null
        if (granted && pending != null) {
            launchRecordingService(pending, isAuto = false)
        } else {
            RecordingSessionManager.setError("未授予麦克风权限，无法开启课堂录音")
            Toast.makeText(this, "请授予麦克风权限后再开录", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        AppRepository.ensureInitialized(this)
        val resolved = resolveCourseFromIntent(intent)
        if (resolved == null && !intent.getStringExtra(ClassAlarmScheduler.EXTRA_COURSE_ID).isNullOrBlank()) {
            finish()
            return
        }
        currentCourseState = resolved
        val settings = AppRepository.settings.value

        setContent {
            KeJiPadTheme {
                val course = currentCourseState
                PreClassAlertDialogContent(
                    course = course,
                    alertSeq = alertSeqState,
                    isRequestingPermission = isRequestingPermission,
                    totalSeconds = settings.alertCountdownSec,
                    leadMinutes = settings.leadMinutes,
                    onStartNow = { isAuto ->
                        startCourseRecording(course, isAuto)
                    },
                    onDelay = {
                        if (course != null) {
                            ClassAlarmScheduler.scheduleDelayedAlert(this, course.id, 3)
                        }
                        Toast.makeText(this, "已延后 3 分钟提醒", Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onCancelToday = {
                        if (course != null) {
                            ClassAlarmScheduler.markCourseSkippedForDate(this, course.id)
                            ClassAlarmScheduler.rescheduleAll(this)
                        }
                        Toast.makeText(this, "已取消今天这节课的自动录音", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppRepository.ensureInitialized(this)
        val resolved = resolveCourseFromIntent(intent)
        if (resolved == null && !intent.getStringExtra(ClassAlarmScheduler.EXTRA_COURSE_ID).isNullOrBlank()) {
            finish()
            return
        }
        currentCourseState = resolved
        alertSeqState++
    }

    private fun resolveCourseFromIntent(intent: Intent?): CourseItem? {
        val courseId = intent?.getStringExtra(ClassAlarmScheduler.EXTRA_COURSE_ID).orEmpty()
        val courses = AppRepository.courses.value
        return if (courseId.isNotBlank()) {
            courses.find { it.id == courseId }
        } else {
            courses.firstOrNull()
        }
    }

    private fun startCourseRecording(course: CourseItem?, isAuto: Boolean) {
        val target = course ?: run {
            finish()
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            if (isAuto) {
                RecordingSessionManager.setError("未授予麦克风权限，课前自动录音已取消，请在设置中授权")
                Toast.makeText(this, "未授予麦克风权限，无法自动开始课堂录音", Toast.LENGTH_LONG).show()
                finish()
            } else {
                pendingStartCourse = target
                isRequestingPermission = true
                runCatching {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }.onFailure {
                    isRequestingPermission = false
                    pendingStartCourse = null
                }
            }
            return
        }
        launchRecordingService(target, isAuto)
    }

    private var launching = false
    private fun launchRecordingService(target: CourseItem, isAuto: Boolean) {
        if (launching) return
        if (RecordingSessionManager.state.value.isRecording) { finish(); return }
        launching = true
        val settings = AppRepository.settings.value
        val mergedEnd = ClassAlarmScheduler.resolveMergedEndTime(
            course = target,
            allCourses = AppRepository.courses.value,
            currentWeek = AppRepository.activeSemester.value.currentWeek,
            mergeEnabled = settings.mergeConsecutiveClasses
        )
        val mergedNote = if (mergedEnd != target.endTime) "连堂已自动合并至 $mergedEnd" else "下课自动停止"
        val submitted = ClassRecordingService.startRecording(
            context = this,
            courseId = target.id,
            courseName = target.name,
            teacher = target.teacher,
            room = target.room,
            endTime = mergedEnd,
            scheduleDesc = "授课教师：${target.teacher} · 定时：${target.startTime}-$mergedEnd（$mergedNote）"
        )
        if (submitted && !isAuto) {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_INITIAL_TAB, 2)
                }
            )
        }
        // Keep the visible activity until Android has promoted the microphone service.
        lifecycleScope.launch {
            if (submitted) kotlinx.coroutines.withTimeoutOrNull(8000L) {
                RecordingSessionManager.state.first { it.isRecording || it.lastError != null }
            }
            finish()
        }
    }
}

@Composable
fun PreClassAlertDialogContent(
    course: CourseItem?,
    alertSeq: Int = 0,
    isRequestingPermission: Boolean = false,
    totalSeconds: Int,
    leadMinutes: Int,
    onStartNow: (Boolean) -> Unit,
    onDelay: () -> Unit,
    onCancelToday: () -> Unit
) {
    var secondsLeft by remember(course?.id, totalSeconds, alertSeq) {
        mutableIntStateOf(totalSeconds.coerceAtLeast(3))
    }

    LaunchedEffect(course?.id, totalSeconds, alertSeq, isRequestingPermission) {
        if (isRequestingPermission) return@LaunchedEffect
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
        onStartNow(true)
    }

    Surface(
        modifier = Modifier
            .widthIn(max = 500.dp)
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(KeJiRadius.Container),
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "即将上课（提前 $leadMinutes 分钟提醒）",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                Text(
                    text = course?.startTime?.let { "开课 $it" } ?: "即将开始",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.outlineVariant
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(84.dp)) {
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 14f, cap = StrokeCap.Round)
                        )
                        val sweep = 360f * (secondsLeft.toFloat() / totalSeconds.coerceAtLeast(1).toFloat())
                        drawArc(
                            color = primaryColor,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            style = Stroke(width = 14f, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = secondsLeft.toString(),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "《${course?.name ?: "课堂录音"}》",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${course?.startTime ?: ""}-${course?.endTime ?: ""} · ${course?.room ?: ""} · ${course?.teacher ?: ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "若无操作，将在 $secondsLeft 秒后自动开启后台录音",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onStartNow(false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) {
                    Text("立即开始", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onDelay,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) {
                    Text("延后 3 分钟")
                }
                OutlinedButton(
                    onClick = onCancelToday,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("取消本次")
                }
            }
        }
    }
}
