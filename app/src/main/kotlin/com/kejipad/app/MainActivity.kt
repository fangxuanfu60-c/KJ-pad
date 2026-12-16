package com.kejipad.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.storage.ExternalSlideIntakeHelper
import com.kejipad.app.ui.MainAppScreen
import com.kejipad.app.ui.theme.KeJiPadTheme

class MainActivity : ComponentActivity() {

    private var initialTabState by mutableIntStateOf(0)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        ClassAlarmScheduler.rescheduleAll(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestMaxDisplayRefreshRate()

        AppRepository.ensureInitialized(this)
        if (checkedRecovery.compareAndSet(false,true)) {
            val ctx = applicationContext
            val files = runCatching { com.kejipad.app.service.AudioRescue.pending(ctx) }.getOrDefault(emptyList())
            if (files.isNotEmpty()) kotlin.concurrent.thread(name = "audio-recovery") {
                val count = files.count { runCatching { com.kejipad.app.service.AudioRescue.restore(it) }.getOrNull() != null }
                runOnUiThread {
                    android.widget.Toast.makeText(ctx,if (count > 0) "已找回 $count 段中断录音，请在文件库查看" else "录音有未恢复片段，请保留原文件",android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        ClassAlarmScheduler.rescheduleAll(this)
        val restoredTab = savedInstanceState?.getInt(STATE_SELECTED_TAB, -1) ?: -1
        val incomingTab = takeInitialTab(intent)
        initialTabState = incomingTab ?: restoredTab.takeIf { it in 0..5 } ?: 5
        if (intent.action != ACTION_OPEN_WIDGET_AGENDA && intent.action != ACTION_OPEN_WIDGET_RECORDER) {
            requestBasicPermissions()
        }
        handleIncomingShareIntent(intent)

        setContent {
            KeJiPadTheme {
                MainAppScreen(
                    initialTab = initialTabState,
                    onTabChanged = { initialTabState = it },
                    onRequestMicAndNotif = ::requestBasicPermissions
                )
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        if (intent.action == android.content.Intent.ACTION_MAIN &&
            com.kejipad.app.service.RecordingRecovery.resume(this)) initialTabState = 2
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        if (RecordingSessionManager.state.value.isRecording) {
            com.kejipad.app.widget.RecorderWidget.refresh(this)
            return
        }
        val prefs = AppRepository.settings.value
        val home = if (prefs.matchHomeIcon) com.kejipad.app.ui.theme.accents.keys.indexOf(prefs.uiAccent).coerceAtLeast(0) else 0
        runCatching {
            val pm = packageManager
            fun alias(i: Int) = android.content.ComponentName(this, "$packageName.Home$i")
            fun active(i: Int) = when (pm.getComponentEnabledSetting(alias(i))) {
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> i == 0
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
            if (!active(home)) pm.setComponentEnabledSetting(alias(home), 1, android.content.pm.PackageManager.DONT_KILL_APP)
            for (i in 0..7) if (i != home && active(i)) pm.setComponentEnabledSetting(alias(i), 2, android.content.pm.PackageManager.DONT_KILL_APP)
        }
        com.kejipad.app.widget.RecorderWidget.refresh(this)
        com.kejipad.app.widget.TimetableWidgetProvider.requestUpdate(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SELECTED_TAB, initialTabState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeInitialTab(intent)?.let { initialTabState = it }
        handleIncomingShareIntent(intent)
    }

    private fun takeInitialTab(incoming: Intent): Int? {
        val tab = incoming.getIntExtra(EXTRA_INITIAL_TAB, -1)
        incoming.removeExtra(EXTRA_INITIAL_TAB)
        return tab.takeIf { it in 0..5 }
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming == null || incoming.getBooleanExtra(EXTRA_SHARE_CONSUMED, false)) return
        val sharedUris = ExternalSlideIntakeHelper.extractSharedImageUris(incoming)
        if (sharedUris.isEmpty()) return
        incoming.putExtra(EXTRA_SHARE_CONSUMED, true)
        initialTabState = 2
        val hasVisionKey = AppRepository.settings.value.deepseekApiKey.isNotBlank()
        RecordingSessionManager.ingestExternalSlideUris(
            context = this,
            uris = sharedUris,
            defaultSourceTag = "系统分享",
            onCompleted = { savedCount, lastSec, errMsg ->
                val msg = ExternalSlideIntakeHelper.formatIntakeResultMessage(
                    savedCount = savedCount,
                    lastAnchorSec = lastSec,
                    hasVisionKey = hasVisionKey,
                    errorMsg = errMsg,
                    sourceLabel = "分享"
                )
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun requestBasicPermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun requestMaxDisplayRefreshRate() {
        runCatching {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val currentMode = currentDisplay.mode ?: return
            val bestMode = currentDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (bestMode.refreshRate > currentMode.refreshRate || window.attributes.preferredDisplayModeId != bestMode.modeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                    preferredRefreshRate = bestMode.refreshRate
                }
            }
        }
    }

    companion object {
        private val checkedRecovery = java.util.concurrent.atomic.AtomicBoolean(false)
        const val ACTION_OPEN_WIDGET_AGENDA = "com.kejipad.app.OPEN_WIDGET_AGENDA"
        const val ACTION_OPEN_WIDGET_RECORDER = "com.kejipad.app.OPEN_WIDGET_RECORDER"
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        private const val STATE_SELECTED_TAB = "state_selected_tab"
        private const val EXTRA_SHARE_CONSUMED = "extra_share_consumed"
    }
}
