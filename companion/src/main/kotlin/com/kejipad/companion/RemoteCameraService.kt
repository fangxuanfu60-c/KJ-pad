package com.kejipad.companion

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.kejipad.remotecam.protocol.CompanionHttpServer
import com.kejipad.remotecam.protocol.SecureLanGrants
import org.json.JSONObject
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import com.kejipad.remotecam.protocol.RemoteCaptureSession
import com.kejipad.remotecam.protocol.RemoteCaptureSessionStore
import com.kejipad.remotecam.protocol.RemoteCaptureState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class CompanionUiSnapshot(
    val serviceRunning: Boolean = false,
    val httpPort: Int = RemoteCameraProtocol.DEFAULT_HTTP_PORT,
    val localIps: List<String> = emptyList(),
    val pin: String = "",
    val deviceName: String = "",
    val bluetoothFastMode: Boolean = true,
    val autoOpenCamera: Boolean = true,
    val bluetoothStatus: BluetoothServerStatus = BluetoothServerStatus(
        listening = false,
        adapterEnabled = false,
        missingPermission = false
    ),
    val activeSession: RemoteCaptureSession? = null,
    val lastStatusBanner: String = ""
)

/**
 * Single-process coordinator bridging [RemoteCameraService], notifications, [MainActivity],
 * and [RemoteCaptureSessionStore].
 */
object RemoteCameraCoordinator {
    const val CHANNEL_SERVICE = "companion_service"
    const val CHANNEL_REQUESTS = "companion_requests_v2"
    const val NOTIF_SERVICE_ID = 2001
    const val NOTIF_REQUEST_ID = 2002

    const val EXTRA_APPROVE_REQUEST_ID = "extra_approve_request_id"
    const val ACTION_REJECT_CAPTURE = "com.kejipad.companion.ACTION_REJECT_CAPTURE"
    const val EXTRA_REQUEST_ID = "extra_request_id"

    @Volatile
    var isMainActivityForeground: Boolean = false

    @Volatile
    var isShotActivityActive: Boolean = false

    private val _state = MutableStateFlow(CompanionUiSnapshot())
    val state: StateFlow<CompanionUiSnapshot> = _state.asStateFlow()

    private val _autoCameraRequests = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val autoCameraRequests: SharedFlow<String> = _autoCameraRequests.asSharedFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var store: RemoteCaptureSessionStore? = null

    fun attachAndGetStore(context: Context): RemoteCaptureSessionStore {
        val app = context.applicationContext
        appContext = app
        store?.let { return it }
        val created = RemoteCaptureSessionStore(
            pinProvider = { CompanionPrefs.getPin(app) },
            onIncomingRequest = { session ->
                vibrateNotice(app)
                cleanupStaleCaptureCache(app)
                if (locked(app)) {
                    postCaptureRequestNotification(app, session)
                } else if (CompanionPrefs.isAutoOpenCamera(app)) {
                    FloatingCapturePrompt.dismiss(app)
                    if (isMainActivityForeground) {
                        _autoCameraRequests.tryEmit(session.requestId)
                    } else {
                        postDirectCameraNotificationAndLaunch(app, session)
                    }
                } else {
                    postCaptureRequestNotification(app, session)
                    triggerBackgroundPromptIfNeeded(app, session)
                }
            },
            onSessionChanged = { session ->
                updateSnapshot { it.copy(activeSession = session) }
                if (session == null ||
                    session.state == RemoteCaptureState.READY ||
                    session.state == RemoteCaptureState.REJECTED ||
                    session.state == RemoteCaptureState.CANCELLED ||
                    session.state == RemoteCaptureState.FAILED ||
                    session.state == RemoteCaptureState.EXPIRED
                ) {
                    cancelCaptureRequestNotification(app)
                    FloatingCapturePrompt.dismiss(app)
                }
                val banner = when (session?.state) {
                    RemoteCaptureState.PENDING_CONFIRM -> "收到来自「${session.requesterName}」的拍照请求"
                    RemoteCaptureState.CAPTURING -> "已允许拍照，正在调用系统相机…"
                    RemoteCaptureState.READY -> {
                        val mb = session.imageSizeBytes / (1024f * 1024f)
                        String.format(java.util.Locale.US, "已拍好原图（%.2f MB），正在回传平板…", mb)
                    }
                    RemoteCaptureState.REJECTED -> "已拒绝本次拍照请求"
                    RemoteCaptureState.CANCELLED -> "请求已取消"
                    RemoteCaptureState.FAILED -> session.errorMessage.ifBlank { "拍照失败" }
                    RemoteCaptureState.EXPIRED -> "上一条拍照请求已超时"
                    null -> if (_state.value.lastStatusBanner.contains("回传")) "上次照片处理完毕，等待下一次连接" else _state.value.lastStatusBanner
                }
                if (banner.isNotBlank()) {
                    updateSnapshot { it.copy(lastStatusBanner = banner) }
                }
            }
        )
        created.phoneLocked = { locked(app) }
        created.notificationsAvailable = { androidx.core.app.NotificationManagerCompat.from(app).areNotificationsEnabled() }
        store = created
        refreshPrefs(app)
        return created
    }

    fun refreshPrefs(context: Context) {
        val app = context.applicationContext
        updateSnapshot {
            it.copy(
                pin = CompanionPrefs.getPin(app),
                deviceName = CompanionPrefs.getDeviceName(app),
                bluetoothFastMode = CompanionPrefs.isBluetoothFastMode(app),
                autoOpenCamera = CompanionPrefs.isAutoOpenCamera(app),
                localIps = emptyList()
            )
        }
    }

    fun markCameraLaunched(context: Context) {
        cancelCaptureRequestNotification(context.applicationContext)
        FloatingCapturePrompt.dismiss(context.applicationContext)
    }

    fun cleanupStaleCaptureCache(context: Context) {
        val cutoff = System.currentTimeMillis() - 15 * 60 * 1000L
        listOf("companion_captures", "bt_fast_tmp").forEach { sub ->
            val dir = File(context.cacheDir, sub)
            dir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach {
                runCatching { it.delete() }
            }
        }
    }

    private fun locked(context: Context) =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager)?.isKeyguardLocked == true

    fun isScreenLocked(context: Context): Boolean = locked(context)

    @Synchronized fun approveRequest(requestId: String): RemoteCaptureSession? {
        if (appContext?.let { locked(it) } == true) return null
        val current = store?.currentActiveSession() ?: return null
        if (current.requestId != requestId || current.state != RemoteCaptureState.PENDING_CONFIRM) return null
        return store?.approveRequest(requestId)
    }

    fun rejectRequest(requestId: String) {
        store?.rejectRequest(requestId)
    }

    fun submitCapturedPhoto(requestId: String, file: File, takenWallMillis: Long): Boolean {
        return store?.completeWithImageFile(requestId, file, takenWallMillis)?.state == RemoteCaptureState.READY
    }

    fun failRequest(requestId: String, message: String) {
        store?.failRequest(requestId, message)
    }

    fun updateServiceState(
        running: Boolean,
        httpPort: Int,
        localIps: List<String>
    ) {
        updateSnapshot {
            it.copy(
                serviceRunning = running,
                httpPort = httpPort,
                localIps = localIps
            )
        }
    }

    fun updateBluetoothStatus(status: BluetoothServerStatus) {
        updateSnapshot { it.copy(bluetoothStatus = status) }
    }

    fun setLastBanner(text: String) {
        updateSnapshot { it.copy(lastStatusBanner = text) }
    }

    private fun updateSnapshot(transform: (CompanionUiSnapshot) -> CompanionUiSnapshot) {
        _state.value = transform(_state.value)
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "伴侣后台监听",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "保持手机副摄 HTTP 与蓝牙服务就绪"
        }
        val requestChannel = NotificationChannel(
            CHANNEL_REQUESTS,
            "平板拍照授权请求",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "当平板请求通过手机拍照时弹窗提示确认"
            enableVibration(true)
        }
        nm.createNotificationChannel(serviceChannel)
        nm.createNotificationChannel(requestChannel)
    }

    private fun vibrateNotice(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120), -1))
        }
    }

    private fun postCaptureRequestNotification(context: Context, session: RemoteCaptureSession) {
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REQUEST_ID, session.requestId)
        }
        val openPi = PendingIntent.getActivity(
            context,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val approveIntent = RemoteCameraShotActivity.createLaunchIntent(context, session.requestId)
        val approvePi = PendingIntent.getActivity(
            context,
            202,
            approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rejectIntent = Intent(context, CaptureActionReceiver::class.java).apply {
            action = ACTION_REJECT_CAPTURE
            putExtra(EXTRA_REQUEST_ID, session.requestId)
        }
        val rejectPi = PendingIntent.getBroadcast(
            context,
            203,
            rejectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = "「${session.requesterName}」请求拍一张《${session.courseName}》板书"
        val notif = NotificationCompat.Builder(context, CHANNEL_REQUESTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("平板请求拍照，是否允许？")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(if (CompanionPrefs.isAutoOpenCamera(context)) approvePi else openPi)
            .addAction(android.R.drawable.ic_menu_camera, "允许并拍照", approvePi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "拒绝", rejectPi)
            .build()

        runCatching { nm.notify(NOTIF_REQUEST_ID, notif) }
    }

    private fun triggerBackgroundPromptIfNeeded(context: Context, session: RemoteCaptureSession) {
        if (isMainActivityForeground) return
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val locked = km?.isKeyguardLocked == true
        val canOverlay = Settings.canDrawOverlays(context)

        if (canOverlay && !locked) {
            FloatingCapturePrompt.show(context, session)
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REQUEST_ID, session.requestId)
        }
        runCatching { context.startActivity(openIntent) }
    }

    private fun postDirectCameraNotificationAndLaunch(context: Context, session: RemoteCaptureSession) {
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val approveIntent = RemoteCameraShotActivity.createLaunchIntent(context, session.requestId)
        val approvePi = PendingIntent.getActivity(
            context,
            204,
            approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = "「${session.requesterName}」请求拍《${session.courseName}》，点此直接打开系统相机"
        val notif = NotificationCompat.Builder(context, CHANNEL_REQUESTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("平板呼叫拍照 · 正在打开相机")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(approvePi)
            .setFullScreenIntent(approvePi, true)
            .addAction(android.R.drawable.ic_menu_camera, "打开相机", approvePi)
            .build()
        runCatching { nm.notify(NOTIF_REQUEST_ID, notif) }
        runCatching { context.startActivity(approveIntent) }

        // If Chinese OEM blocked silent background startActivity(), fall back in 280ms to a 1-tap camera chip
        Handler(Looper.getMainLooper()).postDelayed({
            val active = store?.getSession(session.requestId)
            if (!isMainActivityForeground &&
                !isShotActivityActive &&
                active != null &&
                active.state == RemoteCaptureState.PENDING_CONFIRM &&
                Settings.canDrawOverlays(context)
            ) {
                FloatingCapturePrompt.showDirectCameraChip(context, active)
            }
        }, 280L)
    }

    private fun cancelCaptureRequestNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(NOTIF_REQUEST_ID)
    }
}

class RemoteCameraService : Service() {
    private var httpServer: CompanionHttpServer? = null
    private val lanGrants = SecureLanGrants()
    private var lanIdentity: CompanionLanTls? = null
    private var serviceActive = false
    private var bluetoothServer: BluetoothCompanionServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_NETWORK -> {
                startOrRefreshListeners()
                updateForegroundNotification()
                return START_STICKY
            }
            else -> {
                RemoteCameraCoordinator.ensureNotificationChannels(this)
                startForeground(
                    RemoteCameraCoordinator.NOTIF_SERVICE_ID,
                    buildPersistentNotification()
                )
                startOrRefreshListeners()
                updateForegroundNotification()
                return START_STICKY
            }
        }
    }

    private fun startOrRefreshListeners() {
        val store = RemoteCameraCoordinator.attachAndGetStore(this)
        RemoteCameraCoordinator.refreshPrefs(this)

        synchronized(this) { serviceActive = true }
        RemoteCameraCoordinator.updateServiceState(running = true, httpPort = 0, localIps = emptyList())

        val bt = bluetoothServer ?: BluetoothCompanionServer(
            context = this,
            deviceNameProvider = { CompanionPrefs.getDeviceName(this) },
            store = store,
            onStatusChanged = { st -> RemoteCameraCoordinator.updateBluetoothStatus(st) },
            lanBootstrap = { peer -> bootstrapLan(peer, store) }
        ).also { bluetoothServer = it }
        bt.start()
    }

    @Synchronized private fun bootstrapLan(peer: String, store: RemoteCaptureSessionStore): JSONObject? {
        if (!serviceActive) return null
        return runCatching {
            val current = lanIdentity
            val binding = CompanionLanTls.wifiBinding(this)
            if (binding == null) {
                httpServer?.stop()
                httpServer = null
                lanIdentity = null
                lanGrants.revokeAll()
                RemoteCameraCoordinator.updateServiceState(running = true, httpPort = 0, localIps = emptyList())
                return null
            }
            if (httpServer?.isRunning != true || current == null ||
                current.address != binding.address || current.prefix != binding.prefix) {
                httpServer?.stop()
                lanGrants.revokeAll()
                val tls = CompanionLanTls.create(binding)
                val listener = CompanionHttpServer(
                    requestedPort = 0, deviceNameProvider = { CompanionPrefs.getDeviceName(this) },
                    store = store, tlsListener = tls::open, canAcceptPeer = tls::accepts,
                    authorizeLan = lanGrants::authorizeHeader
                )
                listener.start()
                lanIdentity = tls
                httpServer = listener
                RemoteCameraCoordinator.updateServiceState(
                    running = true, httpPort = listener.boundPort,
                    localIps = listOfNotNull(tls.address.hostAddress)
                )
            }
            val tls = checkNotNull(lanIdentity)
            JSONObject().put("version", 1).put("host", tls.address.hostAddress)
                .put("port", checkNotNull(httpServer).boundPort)
                .put("certificateSha256", tls.certificateSha256)
                .put("token", lanGrants.issueForBondedPeer(peer))
        }.getOrNull()
    }

    private fun updateForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(RemoteCameraCoordinator.NOTIF_SERVICE_ID, buildPersistentNotification()) }
    }

    private fun buildPersistentNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this,
            100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, RemoteCameraService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, RemoteCameraCoordinator.CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("课记随拍服务")
            .setContentText("等待已配对设备；Wi-Fi 连接经蓝牙验证")
            .setOngoing(true)
            .setContentIntent(pi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止监听", stopPi)
            .build()
    }

    @Synchronized private fun stopAll() {
        serviceActive = false
        lanGrants.revokeAll()
        lanIdentity = null
        runCatching { httpServer?.stop() }
        httpServer = null
        runCatching { bluetoothServer?.stop() }
        bluetoothServer = null
        RemoteCameraCoordinator.updateServiceState(
            running = false,
            httpPort = RemoteCameraProtocol.DEFAULT_HTTP_PORT,
            localIps = emptyList()
        )
    }

    override fun onDestroy() {
        stopAll()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.kejipad.companion.START"
        const val ACTION_REFRESH_NETWORK = "com.kejipad.companion.REFRESH_NETWORK"
        const val ACTION_STOP = "com.kejipad.companion.STOP"

        fun start(context: Context) {
            val intent = Intent(context, RemoteCameraService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun refresh(context: Context) {
            val intent = Intent(context, RemoteCameraService::class.java).apply { action = ACTION_REFRESH_NETWORK }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RemoteCameraService::class.java).apply { action = ACTION_STOP })
        }
    }
}
