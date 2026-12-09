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

        AppRepository.ensureInitialized(this)
        ClassAlarmScheduler.rescheduleAll(this)
        val restoredTab = savedInstanceState?.getInt(STATE_SELECTED_TAB, -1) ?: -1
        initialTabState = if (restoredTab in 0..4) {
            restoredTab
        } else {
            intent.getIntExtra(EXTRA_INITIAL_TAB, 0).coerceIn(0, 4)
        }
        requestBasicPermissions()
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SELECTED_TAB, initialTabState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = intent.getIntExtra(EXTRA_INITIAL_TAB, -1)
        if (tab in 0..4) {
            initialTabState = tab
        }
        handleIncomingShareIntent(intent)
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

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        private const val STATE_SELECTED_TAB = "state_selected_tab"
        private const val EXTRA_SHARE_CONSUMED = "extra_share_consumed"
    }
}
