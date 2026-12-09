package com.kejipad.companion

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import com.kejipad.remotecam.protocol.RemoteCaptureSession
import com.kejipad.remotecam.protocol.RemoteCaptureState
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class MainActivity : ComponentActivity() {
    private val pendingAutoApproveRequestId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RemoteCameraCoordinator.attachAndGetStore(this)
        RemoteCameraService.start(this)
        handleIncomingIntent(intent)

        setContent {
            val isDark = isSystemInDarkTheme()
            val scheme = if (isDark) {
                darkColorScheme(
                    primary = Color(0xFF60A5FA),
                    onPrimary = Color(0xFF0B1120),
                    secondary = Color(0xFF34D399),
                    background = Color(0xFF0B1120),
                    surface = Color(0xFF131C2E),
                    surfaceVariant = Color(0xFF1C2740),
                    onSurface = Color(0xFFF1F5F9),
                    onSurfaceVariant = Color(0xFF94A3B8),
                    outlineVariant = Color(0xFF25324D)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF2563EB),
                    onPrimary = Color.White,
                    secondary = Color(0xFF059669),
                    background = Color(0xFFF1F5F9),
                    surface = Color.White,
                    surfaceVariant = Color(0xFFE8EEF7),
                    onSurface = Color(0xFF0F172A),
                    onSurfaceVariant = Color(0xFF64748B),
                    outlineVariant = Color(0xFFE2E8F0)
                )
            }

            MaterialTheme(colorScheme = scheme) {
                val autoApproveId by pendingAutoApproveRequestId.collectAsState()
                CompanionHomeScreen(
                    isDark = isDark,
                    autoApproveRequestId = autoApproveId,
                    onConsumeAutoApprove = { pendingAutoApproveRequestId.value = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RemoteCameraCoordinator.isMainActivityForeground = true
        FloatingCapturePrompt.dismiss(this)
    }

    override fun onPause() {
        RemoteCameraCoordinator.isMainActivityForeground = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val approveId = intent?.getStringExtra(RemoteCameraCoordinator.EXTRA_APPROVE_REQUEST_ID)?.trim().orEmpty()
        if (approveId.isNotBlank()) {
            pendingAutoApproveRequestId.value = approveId
            intent?.removeExtra(RemoteCameraCoordinator.EXTRA_APPROVE_REQUEST_ID)
        }
    }
}

@Composable
private fun CompanionHomeScreen(
    isDark: Boolean,
    autoApproveRequestId: String?,
    onConsumeAutoApprove: () -> Unit
) {
    val context = LocalContext.current
    val snap by RemoteCameraCoordinator.state.collectAsState()

    var pendingCaptureRequestId by remember { mutableStateOf<String?>(null) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var lastLaunchedRequestId by remember { mutableStateOf<String?>(null) }
    var showEditPinDialog by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var permRefreshTick by remember { mutableIntStateOf(0) }
    var expandPermCard by remember { mutableStateOf(false) }
    var isActivityResumed by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isActivityResumed = true
                    permRefreshTick++
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isActivityResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasNotifPerm = remember(permRefreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val hasBtPerm = remember(permRefreshTick) {
        BluetoothCompanionServer.hasBluetoothConnectPermission(context)
    }
    val canOverlay = remember(permRefreshTick) {
        Settings.canDrawOverlays(context)
    }
    val canFullScreen = remember(permRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
            }.getOrDefault(true)
        } else {
            true
        }
    }
    val ignoringBattery = remember(permRefreshTick) {
        runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permRefreshTick++
        RemoteCameraService.refresh(context)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val reqId = pendingCaptureRequestId
        val file = pendingCaptureFile
        pendingCaptureRequestId = null
        pendingCaptureFile = null
        if (reqId.isNullOrBlank()) return@rememberLauncherForActivityResult
        if (ok && file != null && file.exists() && file.length() > 0L) {
            RemoteCameraCoordinator.submitCapturedPhoto(
                requestId = reqId,
                file = file,
                takenWallMillis = System.currentTimeMillis()
            )
            Toast.makeText(context, "拍照完成，正在回传给平板", Toast.LENGTH_SHORT).show()
        } else {
            runCatching { file?.delete() }
            RemoteCameraCoordinator.failRequest(reqId, "手机端取消了拍照或未保存图片")
            Toast.makeText(context, "已取消拍照", Toast.LENGTH_SHORT).show()
        }
    }

    fun approveAndOpenSystemCamera(session: RemoteCaptureSession) {
        if (lastLaunchedRequestId == session.requestId || pendingCaptureRequestId == session.requestId) return
        val approved = RemoteCameraCoordinator.approveRequest(session.requestId) ?: return
        if (approved.state != RemoteCaptureState.CAPTURING) return
        lastLaunchedRequestId = approved.requestId
        RemoteCameraCoordinator.markCameraLaunched(context)
        runCatching {
            val dir = File(context.cacheDir, "companion_captures").apply { mkdirs() }
            val outFile = File(dir, "phone_${approved.requestId}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            pendingCaptureRequestId = approved.requestId
            pendingCaptureFile = outFile
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingCaptureRequestId = null
            pendingCaptureFile = null
            RemoteCameraCoordinator.failRequest(approved.requestId, "无法拉起系统相机：${err.message}")
            Toast.makeText(context, "无法启动相机：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        RemoteCameraCoordinator.autoCameraRequests.collect { reqId ->
            val cur = RemoteCameraCoordinator.state.value.activeSession
            if (isActivityResumed && cur != null && cur.requestId == reqId &&
                (cur.state == RemoteCaptureState.PENDING_CONFIRM || cur.state == RemoteCaptureState.CAPTURING)
            ) {
                approveAndOpenSystemCamera(cur)
            }
        }
    }

    LaunchedEffect(snap.activeSession?.requestId, snap.activeSession?.state, snap.autoOpenCamera, isActivityResumed) {
        val cur = snap.activeSession ?: return@LaunchedEffect
        if (isActivityResumed && snap.autoOpenCamera &&
            (cur.state == RemoteCaptureState.PENDING_CONFIRM || cur.state == RemoteCaptureState.CAPTURING)
        ) {
            approveAndOpenSystemCamera(cur)
        }
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBtPerm) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(autoApproveRequestId, snap.activeSession?.requestId, snap.activeSession?.state) {
        val targetId = autoApproveRequestId ?: return@LaunchedEffect
        val cur = snap.activeSession
        if (cur != null && cur.requestId == targetId &&
            (cur.state == RemoteCaptureState.PENDING_CONFIRM || cur.state == RemoteCaptureState.CAPTURING)
        ) {
            onConsumeAutoApprove()
            approveAndOpenSystemCamera(cur)
        }
    }

    val activeSession = snap.activeSession
    val accentGreen = MaterialTheme.colorScheme.secondary
    val primaryIp = snap.localIps.firstOrNull()
    val btStatus = snap.bluetoothStatus

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Minimal App Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "课记拍照助手",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (snap.serviceRunning) accentGreen else Color(0xFF94A3B8))
                            )
                            Text(
                                text = if (snap.serviceRunning) "待命 · 需本人允许才拍照" else "监听已暂停",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = { RemoteCameraService.refresh(context) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "刷新",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (snap.serviceRunning) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = {
                                if (snap.serviceRunning) RemoteCameraService.stop(context) else RemoteCameraService.start(context)
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Default.PowerSettingsNew,
                                contentDescription = if (snap.serviceRunning) "暂停服务" else "开启服务",
                                modifier = Modifier.size(18.dp),
                                tint = if (snap.serviceRunning) accentGreen else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Background Popup Readiness Card (crucial so phone pops dialog on desktop/other apps)
            val allPopupPermsOk = hasNotifPerm && hasBtPerm && canOverlay && canFullScreen && ignoringBattery
            if (!allPopupPermsOk || expandPermCard) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (allPopupPermsOk) MaterialTheme.colorScheme.surface else if (isDark) Color(0xFF2B2111) else Color(0xFFFFFBEB),
                    border = BorderStroke(
                        1.dp,
                        if (allPopupPermsOk) MaterialTheme.colorScheme.outlineVariant else Color(0xFFF59E0B).copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (allPopupPermsOk) "后台随时弹窗权限已就绪" else "切出软件也能秒弹窗（必开下方未开启项）",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "国产系统默认拦截后台弹窗，授予「悬浮窗」后在微信/桌面都能直接弹窗",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (allPopupPermsOk) {
                                TextButton(onClick = { expandPermCard = false }) { Text("收起", style = MaterialTheme.typography.labelSmall) }
                            }
                        }

                        PermissionActionRow(
                            title = "悬浮窗（显示在其他应用上层）",
                            desc = "在微信、桌面或看课件时直接顶部弹窗询问",
                            granted = canOverlay,
                            onAction = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    )
                                }.onFailure { openAppSettings(context) }
                            }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            PermissionActionRow(
                                title = "锁屏全屏弹窗权限",
                                desc = "息屏/锁屏时自动亮屏弹出确认框",
                                granted = canFullScreen,
                                onAction = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                        )
                                    }.onFailure { openAppSettings(context) }
                                }
                            )
                        }
                        PermissionActionRow(
                            title = "通知与蓝牙连接权限",
                            desc = "横幅通知提示 + 校园网断连自动切蓝牙",
                            granted = hasNotifPerm && hasBtPerm,
                            onAction = {
                                val list = buildList {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) add(Manifest.permission.POST_NOTIFICATIONS)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBtPerm) add(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                                if (list.isNotEmpty()) permLauncher.launch(list.toTypedArray()) else openAppSettings(context)
                            }
                        )
                        PermissionActionRow(
                            title = "电池优化白名单（后台保活）",
                            desc = "防止退到后台几分钟后系统断网断蓝牙",
                            granted = ignoringBattery,
                            onAction = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }.onFailure { openAppSettings(context) }
                            }
                        )
                        PermissionActionRow(
                            title = "后台弹出界面（小米/vivo/OPPO 必开）",
                            desc = "开启后手机切在桌面/微信时才能直接跳进系统相机",
                            granted = false,
                            actionLabel = "去设置",
                            onAction = { openOemBackgroundPopupSettings(context) }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentGreen.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, accentGreen.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth().clickable { expandPermCard = true }
                ) {
                    Text(
                        text = "✓ 悬浮窗 · 锁屏弹窗 · 蓝牙 · 后台保活已就绪（点此复查）",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = accentGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Hero Dark Viewfinder PIN Card
            val heroBrush = if (isDark) {
                Brush.linearGradient(listOf(Color(0xFF172554), Color(0xFF0F172A)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBrush)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "平板配对授权码",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = snap.deviceName.ifBlank { "我的手机" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF93C5FD)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.clickable { showEditPinDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("自定", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.clickable {
                                    CompanionPrefs.regeneratePin(context)
                                    RemoteCameraCoordinator.refreshPrefs(context)
                                    RemoteCameraService.refresh(context)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("换码", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }

                    // Individual PIN digit tiles
                    val pinChars = snap.pin.ifBlank { "----" }.toList()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pinChars.forEach { ch ->
                            Surface(
                                modifier = Modifier.weight(1f).height(64.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = ch.toString(),
                                        fontSize = 28.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Quick Copy Pairing Chip
                    if (primaryIp != null) {
                        val pairingUri = RemoteCameraProtocol.formatPairingUri(primaryIp, snap.httpPort, snap.pin)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(context, pairingUri)
                                    Toast.makeText(context, "已复制配对串，可直接粘贴到平板", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "热点 / 局域网地址",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                    Text(
                                        text = "$primaryIp:${snap.httpPort}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF3B82F6)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Text("复制配对码", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dual Channel Cards Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ChannelStatusTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Wifi,
                    title = "热点 / Wi-Fi",
                    active = snap.serviceRunning && primaryIp != null,
                    accent = MaterialTheme.colorScheme.primary,
                    subtitle = if (primaryIp != null) "原图直传 · ${snap.localIps.size} 个地址" else "未连 Wi-Fi/热点"
                )
                ChannelStatusTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Bluetooth,
                    title = "蓝牙通道",
                    active = btStatus.listening,
                    accent = accentGreen,
                    subtitle = when {
                        btStatus.listening -> "已监听 · 校园网直用"
                        btStatus.missingPermission -> "点击上方去开启授权"
                        !btStatus.adapterEnabled -> "系统蓝牙未开启"
                        else -> btStatus.error.ifBlank { "准备中" }
                    }
                )
            }

            // Direct Camera & Bluetooth Speed Switches Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("免确认直接进相机", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (snap.autoOpenCamera) "平板发起拍照后不弹确认框，直接打开手机系统相机" else "每次拍照前先弹出授权确认框",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = snap.autoOpenCamera,
                            onCheckedChange = { checked ->
                                CompanionPrefs.setAutoOpenCamera(context, checked)
                                RemoteCameraCoordinator.refreshPrefs(context)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("蓝牙高清加速（2400px / Q90）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (snap.bluetoothFastMode) "蓝牙传图约 5 秒（热点/Wi-Fi 仍传满像素原图）" else "蓝牙也强制传满像素原图（约 20 秒）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = snap.bluetoothFastMode,
                            onCheckedChange = { checked ->
                                CompanionPrefs.setBluetoothFastMode(context, checked)
                                RemoteCameraCoordinator.refreshPrefs(context)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }

            // Subtle Status Banner (when non-empty)
            AnimatedVisibility(visible = snap.lastStatusBanner.isNotBlank(), enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = snap.lastStatusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Minimal expandable usage hint
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TextButton(onClick = { showGuideSheet = !showGuideSheet }) {
                    Text(
                        text = if (showGuideSheet) "收起连接说明" else "连接方式与校园网说明 ▾",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AnimatedVisibility(visible = showGuideSheet) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("1. 连热点 / 同 Wi-Fi：平板选「热点 / Wi-Fi」即 0.5 秒原图直传。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("2. 教学楼校园网环境：平板直接选「蓝牙直连」，先在系统蓝牙配对一次即可绕开校园网隔离。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (snap.localIps.size > 1) {
                                Text("全部本机 IP：${snap.localIps.joinToString(" · ")}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        // Full-focus modal scrim when tablet asks to take a photo (only ONE clean overlay, never double cards)
        if (activeSession != null && activeSession.state == RemoteCaptureState.PENDING_CONFIRM) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "平板请求借用相机",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("来源平板：${activeSession.requesterName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("当前课程：《${activeSession.courseName}》", style = MaterialTheme.typography.bodyMedium)
                                if (activeSession.note.isNotBlank()) {
                                    Text("备注：${activeSession.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { RemoteCameraCoordinator.rejectRequest(activeSession.requestId) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("拒绝", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { approveAndOpenSystemCamera(activeSession) },
                                modifier = Modifier.weight(1.4f).height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("允许并拍照", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditPinDialog) {
        var pinInput by remember { mutableStateOf(snap.pin) }
        AlertDialog(
            onDismissRequest = { showEditPinDialog = false },
            title = { Text("自定义 4~8 位配对码") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { ch -> ch.isDigit() || ch.isLetter() }.take(8) },
                    label = { Text("配对码（建议 4 位数字）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.trim().length < 4) {
                            Toast.makeText(context, "至少填写 4 位字符", Toast.LENGTH_SHORT).show()
                        } else {
                            CompanionPrefs.setPin(context, pinInput.trim())
                            RemoteCameraCoordinator.refreshPrefs(context)
                            RemoteCameraService.refresh(context)
                            showEditPinDialog = false
                        }
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showEditPinDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ChannelStatusTile(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    active: Boolean,
    accent: Color,
    subtitle: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (active) accent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (active) accent else Color(0xFF94A3B8))
                )
            }
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionActionRow(
    title: String,
    desc: String,
    granted: Boolean,
    actionLabel: String = "去开启",
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Text(
                    text = "已开启",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onAction)
                ) {
                    Text(
                        text = actionLabel,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

private fun openOemBackgroundPopupSettings(context: Context) {
    val candidates = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", context.packageName)
        },
        Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            component = ComponentName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            putExtra("extra_pkgname", context.packageName)
        },
        Intent().apply {
            component = ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        },
        Intent().apply {
            component = ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
        }
    )
    for (intent in candidates) {
        val ok = runCatching {
            val resolved = context.packageManager.resolveActivity(intent, 0) ?: return@runCatching false
            if (!resolved.activityInfo.exported) return@runCatching false
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (ok) return
    }
    openAppSettings(context)
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("KeJiPad Pairing", text))
}
