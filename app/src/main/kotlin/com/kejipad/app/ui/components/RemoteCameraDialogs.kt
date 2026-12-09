package com.kejipad.app.ui.components

import android.Manifest
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AppSettings
import com.kejipad.app.remotecam.BondedBluetoothPhone
import com.kejipad.app.remotecam.RemoteCameraClient
import com.kejipad.app.remotecam.RemoteCapturePhase
import com.kejipad.app.remotecam.RemoteCaptureProgress
import com.kejipad.app.remotecam.RemoteCaptureSuccess
import com.kejipad.app.ui.theme.SuccessGreen
import com.kejipad.remotecam.protocol.DiscoveredRemoteCamera
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteCameraConfigPanel(
    settings: AppSettings,
    onSaveSettings: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "保存并测试连接",
    onActionSuccessAfterSave: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember(settings.remoteCameraMode) {
        mutableStateOf(if (settings.remoteCameraMode == "bluetooth") "bluetooth" else "wifi")
    }
    var host by remember(settings.remoteCameraHost) { mutableStateOf(settings.remoteCameraHost) }
    var portText by remember(settings.remoteCameraPort) { mutableStateOf(settings.remoteCameraPort.toString()) }
    var pin by remember(settings.remoteCameraPin) { mutableStateOf(settings.remoteCameraPin) }
    var deviceName by remember(settings.remoteCameraDeviceName) { mutableStateOf(settings.remoteCameraDeviceName) }
    var btAddress by remember(settings.remoteCameraBtAddress) { mutableStateOf(settings.remoteCameraBtAddress) }
    var btName by remember(settings.remoteCameraBtName) { mutableStateOf(settings.remoteCameraBtName) }
    var showAdvancedWifi by remember { mutableStateOf(false) }
    var quickPaste by remember { mutableStateOf("") }

    var scanning by remember { mutableStateOf(false) }
    var lanFound by remember { mutableStateOf<List<DiscoveredRemoteCamera>>(emptyList()) }
    var btPhones by remember { mutableStateOf<List<BondedBluetoothPhone>>(emptyList()) }
    var missingBtPerm by remember { mutableStateOf(!RemoteCameraClient.hasBluetoothConnectPermission(context)) }
    var gatewayHint by remember { mutableStateOf<String?>(null) }

    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun buildUpdatedSettings(): AppSettings = settings.copy(
        remoteCameraMode = mode,
        remoteCameraHost = host.trim(),
        remoteCameraPort = portText.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: RemoteCameraProtocol.DEFAULT_HTTP_PORT,
        remoteCameraPin = pin.trim(),
        remoteCameraDeviceName = deviceName.trim(),
        remoteCameraBtAddress = btAddress.trim(),
        remoteCameraBtName = btName.trim()
    )

    fun refreshDiscovery(targetMode: String = mode) {
        scope.launch {
            scanning = true
            val res = RemoteCameraClient.discoverNearbyPhones(
                context = context,
                scanLan = (targetMode == "wifi")
            )
            if (targetMode == "wifi") {
                lanFound = res.lanCameras
                gatewayHint = res.gatewayIp
            }
            btPhones = res.bondedBluetoothDevices
            missingBtPerm = res.missingBluetoothPermission
            scanning = false
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        missingBtPerm = !granted
        if (granted) refreshDiscovery(mode)
    }

    LaunchedEffect(mode) {
        statusMessage = null
        refreshDiscovery(mode)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("手机联动拍照", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "点一下选择连接方式，填好手机上的 4 位数字码即可",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = { refreshDiscovery(mode) },
                    enabled = !scanning,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.size(4.dp))
                    Text(if (scanning) "刷新中" else "刷新设备", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Step 1: Direct Mode Selector (Zero fallback wait)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("1. 选择连接方式", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ModeChoiceCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Wifi,
                        title = "热点 / Wi-Fi",
                        subtitle = "0.5 秒原图，不压画质",
                        selected = mode == "wifi",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { mode = "wifi" }
                    )
                    ModeChoiceCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Bluetooth,
                        title = "蓝牙直连",
                        subtitle = "教学楼校园网可用 · 免探测直连",
                        selected = mode == "bluetooth",
                        accent = SuccessGreen,
                        onClick = { mode = "bluetooth" }
                    )
                }
            }

            // Step 2: Select Device + Enter 4-digit PIN (strictly tailored to selected mode)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. 选择手机并输入配对码", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

                if (mode == "wifi") {
                    if (lanFound.isEmpty()) {
                        Text(
                            text = if (scanning) {
                                "正在查找热点/局域网内的手机…"
                            } else {
                                "暂未搜到局域网手机（可让平板连手机热点后点「刷新设备」，或展开下方手动填 IP/粘贴配对串）。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            lanFound.forEach { cam ->
                                val selected = host.trim() == cam.host && portText.trim() == cam.port.toString()
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        host = cam.host
                                        portText = cam.port.toString()
                                        deviceName = cam.deviceName
                                    }
                                ) {
                                    Text(
                                        text = "${if (selected) "✓ " else ""}${cam.deviceName}（${cam.viaLabel}）",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    TextButton(onClick = { showAdvancedWifi = !showAdvancedWifi }) {
                        Text(
                            text = if (showAdvancedWifi) "收起手动 IP / 配对码粘贴 ▴" else "手动填 IP 或粘贴手机配对串 ▾",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    AnimatedVisibility(visible = showAdvancedWifi) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = quickPaste,
                                onValueChange = { raw ->
                                    quickPaste = raw
                                    RemoteCameraProtocol.parsePairingInput(raw)?.let { parsed ->
                                        host = parsed.host
                                        portText = parsed.port.toString()
                                        if (parsed.pin.isNotBlank()) pin = parsed.pin
                                        statusMessage = true to "已识别地址 ${parsed.host}:${parsed.port}"
                                    }
                                },
                                label = { Text("粘贴手机端复制的字符串（kejipad-cam://...）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = host,
                                    onValueChange = { host = it },
                                    label = { Text("手机 IP（默认热点网关可留空）") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.5f)
                                )
                                OutlinedTextField(
                                    value = portText,
                                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                                    label = { Text("端口") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.65f)
                                )
                            }
                        }
                    }
                } else {
                    if (missingBtPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OutlinedButton(
                            onClick = { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("授权平板蓝牙权限以列出已配对手机") }
                    } else if (btPhones.isEmpty()) {
                        Text(
                            "暂无已配对蓝牙设备：请先在平板和手机的系统「设置 → 蓝牙」完成一次蓝牙配对，然后点右上角「刷新设备」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            btPhones.forEach { dev ->
                                val selected = btAddress.equals(dev.address, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) SuccessGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (selected) SuccessGreen else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        btAddress = dev.address
                                        btName = dev.name
                                    }
                                ) {
                                    Text(
                                        text = "${if (selected) "✓ " else ""}${dev.name}",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) SuccessGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Single simple 4-digit PIN input
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.trim().take(8) },
                    label = { Text("手机端显示的 4 位配对码（PIN）") },
                    placeholder = { Text("例如 4829") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (statusMessage != null) {
                val (ok, msg) = statusMessage!!
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ok) SuccessGreen else MaterialTheme.colorScheme.error
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val updated = buildUpdatedSettings()
                        onSaveSettings(updated)
                        Toast.makeText(context, "已保存配置", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("保存") }

                Button(
                    onClick = {
                        val updated = buildUpdatedSettings()
                        onSaveSettings(updated)
                        scope.launch {
                            testing = true
                            statusMessage = null
                            val res = RemoteCameraClient.testPairedConnection(context, updated)
                            testing = false
                            res.onSuccess { msg ->
                                statusMessage = true to msg
                                onActionSuccessAfterSave?.invoke()
                            }.onFailure { err ->
                                statusMessage = false to (err.message ?: "连接失败")
                            }
                        }
                    },
                    enabled = !testing,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.size(6.dp))
                    }
                    Text(if (testing) "检测中…" else actionLabel)
                }
            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Self-contained remote capture modal using the explicitly selected mode (Wi-Fi or Bluetooth).
 */
@Composable
fun RemoteCameraCaptureDialog(
    courseName: String,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onPhotoReceived: (RemoteCaptureSuccess, Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isBtMode = settings.remoteCameraMode == "bluetooth"
    val needsSetup = settings.remoteCameraPin.trim().length < 4 ||
        (isBtMode && settings.remoteCameraBtAddress.isBlank()) ||
        (!isBtMode && settings.remoteCameraHost.isBlank() && RemoteCameraClient.resolveGatewayIpv4(context).isNullOrBlank())

    var showPairingEditor by remember(needsSetup) { mutableStateOf(needsSetup) }
    var progress by remember {
        mutableStateOf(
            RemoteCaptureProgress(
                phase = RemoteCapturePhase.RESOLVING,
                channelLabel = if (isBtMode) "蓝牙直连" else "热点 / Wi-Fi",
                message = "准备向手机发起拍照请求…"
            )
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var captureJob by remember { mutableStateOf<Job?>(null) }

    fun startCapture(effectiveSettings: AppSettings) {
        captureJob?.cancel()
        errorMsg = null
        showPairingEditor = false
        captureJob = scope.launch {
            val res = RemoteCameraClient.capturePhotoWithBestChannel(
                context = context,
                settings = effectiveSettings,
                courseName = courseName,
                note = "KeJiPad 课堂拍摄",
                onProgress = { progress = it }
            )
            res.onSuccess { success ->
                onPhotoReceived(success, Uri.fromFile(success.file))
            }.onFailure { err ->
                if (err !is CancellationException) {
                    errorMsg = err.message ?: "远程拍照失败"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!needsSetup) {
            startCapture(settings)
        }
    }

    if (showPairingEditor) {
        val editedReady = settings.remoteCameraPin.trim().length >= 4 &&
            ((settings.remoteCameraMode == "bluetooth" && settings.remoteCameraBtAddress.isNotBlank()) ||
                (settings.remoteCameraMode != "bluetooth" &&
                    (settings.remoteCameraHost.isNotBlank() || RemoteCameraClient.resolveGatewayIpv4(context) != null)))
        AlertDialog(
            onDismissRequest = {
                captureJob?.cancel()
                onDismiss()
            },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("设置手机联动拍照") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    RemoteCameraConfigPanel(
                        settings = settings,
                        onSaveSettings = { AppRepository.updateSettings(context, it, reschedule = false) },
                        actionLabel = "测通并立即拍照",
                        onActionSuccessAfterSave = {
                            startCapture(AppRepository.settings.value)
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { startCapture(settings) },
                    enabled = editedReady
                ) {
                    Text("直接发起拍照")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    captureJob?.cancel()
                    onDismiss()
                }) { Text("取消") }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = {
                captureJob?.cancel()
                onDismiss()
            },
            properties = DialogProperties(dismissOnClickOutside = false),
            icon = {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(if (errorMsg != null) "手机拍照未完成" else "手机联动拍照中")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = "当前方式：${progress.channelLabel}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (errorMsg == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Text(progress.message, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                if (errorMsg != null) {
                    Button(onClick = { startCapture(settings) }) { Text("重试") }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        captureJob?.cancel()
                        showPairingEditor = true
                    }) {
                        Text("切换方式 / 配对")
                    }
                    TextButton(onClick = {
                        captureJob?.cancel()
                        onDismiss()
                    }) {
                        Text("取消")
                    }
                }
            }
        )
    }
}
