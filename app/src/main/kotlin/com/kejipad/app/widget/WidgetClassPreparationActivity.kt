package com.kejipad.app.widget

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kejipad.app.MainActivity
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.components.KeJiAlertDialog
import com.kejipad.app.ui.theme.KeJiPadTheme
import java.time.LocalDateTime

/** The existing scheduled reminder has a countdown. Widget taps use this manual-only preparation. */
class WidgetClassPreparationActivity : ComponentActivity() {
    private var key = ""
    private var awaitingPermission = false
    private var launching = false

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val explicitlyConfirmed = awaitingPermission
        awaitingPermission = false
        if (!explicitlyConfirmed) return@registerForActivityResult
        if (granted) startConfirmed()
        else Toast.makeText(this, "没有麦克风权限，未开始录音", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = intent.data
        key = if (intent.action == WIDGET_CLASS_ACTION && uri?.scheme == WIDGET_CLASS_SCHEME &&
            uri.host == WIDGET_CLASS_HOST) uri.pathSegments.singleOrNull().orEmpty() else ""
        awaitingPermission = savedInstanceState?.getBoolean(STATE_CONFIRMED_MIC) == true
        if (!isWidgetClassKey(key)) { returnToApp(); return }
        AppRepository.ensureInitialized(this)
        val now = LocalDateTime.now()
        val lesson = freshTarget(now)
        if (lesson == null) { returnToApp(showChanged = true); return }
        if (RecordingSessionManager.state.value.isRecording) { returnToApp(recorder = true); return }
        val canStartToday = canStartWidgetClass(lesson, now)
        val hhmm = agendaTime(lesson.start) + (lesson.end?.let { "–" + agendaTime(it) } ?: "")
        val date = "${lesson.start.monthValue} 月 ${lesson.start.dayOfMonth} 日"
        setContent {
            KeJiPadTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                KeJiAlertDialog(
                    onDismissRequest = ::finish,
                    title = { Text("上课准备", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(lesson.title.ifBlank { if (lesson.lecture == null) "课程" else "临时讲座" },
                                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("$date · $hhmm", style = MaterialTheme.typography.bodyMedium)
                            Text(if (canStartToday) "点「开始录音」后才会启用麦克风。" else "到上课当天再开始录音。",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    dismissButton = { TextButton(::finish) { Text(if (canStartToday) "取消" else "关闭") } },
                    confirmButton = {
                        if (canStartToday) Button(::confirm) { Text("开始录音") }
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_CONFIRMED_MIC, awaitingPermission)
        super.onSaveInstanceState(outState)
    }

    private fun freshTarget(now: LocalDateTime = LocalDateTime.now()) =
        resolveWidgetClassTarget(AppRepository.activeSemester.value, key, now)

    private fun confirm() {
        if (awaitingPermission || launching) return
        val now = LocalDateTime.now()
        val lesson = freshTarget(now)
        if (lesson == null || !canStartWidgetClass(lesson, now)) { returnToApp(showChanged = true); return }
        if (RecordingSessionManager.state.value.isRecording) { returnToApp(recorder = true); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startConfirmed()
        } else {
            awaitingPermission = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startConfirmed() {
        if (launching) return
        val now = LocalDateTime.now()
        val lesson = freshTarget(now)
        if (lesson == null || !canStartWidgetClass(lesson, now)) { returnToApp(showChanged = true); return }
        if (RecordingSessionManager.state.value.isRecording) { returnToApp(recorder = true); return }
        launching = true
        val course = lesson.course
        val success = ClassRecordingService.startRecording(this, lesson.stableId, lesson.title,
            course?.teacher.orEmpty(), course?.room ?: "临时讲座",
            course?.endTime.orEmpty(), "桌面课表确认 · " + agendaTime(lesson.start))
        if (success) returnToApp(recorder = true)
        else launching = false
    }

    private fun returnToApp(recorder: Boolean = false, showChanged: Boolean = false) {
        if (showChanged) Toast.makeText(this, "课次已变化，已打开课表", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, MainActivity::class.java)
            .setAction(if (recorder) MainActivity.ACTION_OPEN_WIDGET_RECORDER else MainActivity.ACTION_OPEN_WIDGET_AGENDA)
            .putExtra(MainActivity.EXTRA_INITIAL_TAB, if (recorder) 2 else 0))
        finish()
    }

    companion object {
        private const val STATE_CONFIRMED_MIC = "state_confirmed_mic"
    }
}
