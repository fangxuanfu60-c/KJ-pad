package com.kejipad.companion

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.kejipad.remotecam.protocol.RemoteCaptureState
import java.io.File

/**
 * Translucent transient camera trampoline in an isolated, Recents-excluded task.
 * Launches the system camera immediately and removes its own task right after capture,
 * returning the phone straight back to whatever app/screen was originally open (WeChat, Home, etc.)
 * instead of locking the phone onto Companion's UI.
 */
class RemoteCameraShotActivity : ComponentActivity() {
    private var pendingRequestId: String? = null
    private var pendingPhotoPath: String? = null

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val reqId = pendingRequestId
        val path = pendingPhotoPath
        pendingRequestId = null
        pendingPhotoPath = null
        RemoteCameraCoordinator.isShotActivityActive = false

        if (!reqId.isNullOrBlank()) {
            val file = path?.let { File(it) }
            if (ok && file != null && file.exists() && file.length() > 0L) {
                val accepted = RemoteCameraCoordinator.submitCapturedPhoto(
                    requestId = reqId,
                    file = file,
                    takenWallMillis = System.currentTimeMillis()
                )
                Toast.makeText(this, if (accepted) "✓ 已拍好，正在传回平板" else "本次拍照请求已失效", Toast.LENGTH_SHORT).show()
            } else {
                runCatching { file?.delete() }
                RemoteCameraCoordinator.failRequest(reqId, "手机端取消了拍照或未保存图片")
            }
        }
        finishTransient()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RemoteCameraCoordinator.attachAndGetStore(this)
        RemoteCameraCoordinator.isShotActivityActive = true

        if (savedInstanceState != null) {
            pendingRequestId = savedInstanceState.getString(KEY_REQ_ID)
            pendingPhotoPath = savedInstanceState.getString(KEY_PHOTO_PATH)
            val savedReq = pendingRequestId
            val active = RemoteCameraCoordinator.state.value.activeSession
            if (savedReq.isNullOrBlank() || active == null || active.requestId != savedReq ||
                active.state != RemoteCaptureState.CAPTURING
            ) {
                pendingRequestId = null
                pendingPhotoPath = null
                RemoteCameraCoordinator.isShotActivityActive = false
                Toast.makeText(this, "拍照已中断，请回到平板重新点拍照", Toast.LENGTH_SHORT).show()
                finishTransient()
            }
            return
        }

        val reqId = intent?.getStringExtra(RemoteCameraCoordinator.EXTRA_APPROVE_REQUEST_ID)?.trim().orEmpty()
        if (reqId.isBlank()) {
            RemoteCameraCoordinator.isShotActivityActive = false
            Toast.makeText(this, "未找到拍照请求，请在平板重新发起", Toast.LENGTH_SHORT).show()
            finishTransient()
            return
        }

        if (RemoteCameraCoordinator.isScreenLocked(this)) {
            RemoteCameraCoordinator.isShotActivityActive = false
            Toast.makeText(this, "请先解锁手机，再点一下通知拍照", Toast.LENGTH_LONG).show()
            finishTransient()
            return
        }

        val session = RemoteCameraCoordinator.state.value.activeSession
        if (session == null || session.requestId != reqId ||
            (session.state != RemoteCaptureState.PENDING_CONFIRM && session.state != RemoteCaptureState.CAPTURING)
        ) {
            RemoteCameraCoordinator.isShotActivityActive = false
            Toast.makeText(this, "拍照请求已过期，请回到平板重新点拍照", Toast.LENGTH_SHORT).show()
            finishTransient()
            return
        }

        val approved = if (session.state == RemoteCaptureState.CAPTURING) {
            session
        } else {
            RemoteCameraCoordinator.approveRequest(reqId)
        }
        if (approved == null || approved.state != RemoteCaptureState.CAPTURING) {
            RemoteCameraCoordinator.isShotActivityActive = false
            Toast.makeText(this, "没连上这次拍照请求，请回到平板重试", Toast.LENGTH_SHORT).show()
            finishTransient()
            return
        }

        RemoteCameraCoordinator.markCameraLaunched(this)
        runCatching {
            val dir = File(cacheDir, "companion_captures").apply { mkdirs() }
            val outFile = File(dir, "phone_${reqId}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", outFile)
            pendingRequestId = reqId
            pendingPhotoPath = outFile.absolutePath
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            RemoteCameraCoordinator.isShotActivityActive = false
            RemoteCameraCoordinator.failRequest(reqId, "无法拉起系统相机：${err.message}")
            Toast.makeText(this, "无法启动相机：${err.message}", Toast.LENGTH_LONG).show()
            finishTransient()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_REQ_ID, pendingRequestId)
        outState.putString(KEY_PHOTO_PATH, pendingPhotoPath)
    }

    override fun onDestroy() {
        RemoteCameraCoordinator.isShotActivityActive = false
        super.onDestroy()
    }

    private fun finishTransient() {
        runCatching { finishAndRemoveTask() }.onFailure { finish() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private const val KEY_REQ_ID = "req_id"
        private const val KEY_PHOTO_PATH = "photo_path"

        fun createLaunchIntent(context: android.content.Context, requestId: String): Intent {
            return Intent(context, RemoteCameraShotActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(RemoteCameraCoordinator.EXTRA_APPROVE_REQUEST_ID, requestId)
            }
        }
    }
}
