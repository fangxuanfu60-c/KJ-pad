package com.kejipad.app.remotecam

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.kejipad.app.model.AppSettings
import com.kejipad.remotecam.protocol.DiscoveredRemoteCamera
import com.kejipad.remotecam.protocol.FramedRpcCodec
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import com.kejipad.remotecam.protocol.RemoteCaptureState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit

data class BondedBluetoothPhone(
    val name: String,
    val address: String
)

data class RemoteDiscoveryResult(
    val lanCameras: List<DiscoveredRemoteCamera>,
    val bondedBluetoothDevices: List<BondedBluetoothPhone>,
    val missingBluetoothPermission: Boolean,
    val gatewayIp: String?
)

enum class RemoteCapturePhase {
    RESOLVING,
    WAITING_CONFIRM,
    CAPTURING,
    DOWNLOADING,
    COMPLETED,
    REJECTED,
    CANCELLED,
    ERROR
}

data class RemoteCaptureProgress(
    val phase: RemoteCapturePhase,
    val channelLabel: String,
    val message: String
)

data class RemoteCaptureSuccess(
    val file: File,
    val takenWallMillis: Long,
    val deviceName: String,
    val channelLabel: String
)

object RemoteCameraClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val fastProbeHttp = OkHttpClient.Builder()
        .connectTimeout(1200, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .build()

    private val transferHttp = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(15000, TimeUnit.MILLISECONDS)
        .writeTimeout(5000, TimeUnit.MILLISECONDS)
        .build()

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getBondedBluetoothDevices(context: Context): Pair<List<BondedBluetoothPhone>, Boolean> {
        if (!hasBluetoothConnectPermission(context)) {
            return emptyList<BondedBluetoothPhone>() to true
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return emptyList<BondedBluetoothPhone>() to false
        if (!adapter.isEnabled) return emptyList<BondedBluetoothPhone>() to false

        @Suppress("MissingPermission")
        val list = adapter.bondedDevices.orEmpty()
            .filter { dev -> !dev.address.isNullOrBlank() }
            .map { dev ->
                @Suppress("MissingPermission")
                val name = dev.name?.trim().orEmpty().ifBlank { "已配对设备 (${dev.address.takeLast(5)})" }
                BondedBluetoothPhone(name = name, address = dev.address)
            }
            .sortedBy { it.name.lowercase() }
        return list to false
    }

    fun resolveGatewayIpv4(context: Context): String? {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            val active = cm.activeNetwork
            val lp = active?.let { cm.getLinkProperties(it) }
            val gw = lp?.routes.orEmpty()
                .firstOrNull { route -> route.isDefaultRoute && route.gateway is Inet4Address }
                ?.gateway
                ?.hostAddress
            if (!gw.isNullOrBlank() && gw != "0.0.0.0") return gw
        }
        @Suppress("DEPRECATION")
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val gwInt = wm?.dhcpInfo?.gateway ?: 0
        if (gwInt != 0) {
            val ip = String.format(
                java.util.Locale.US,
                "%d.%d.%d.%d",
                gwInt and 0xff,
                gwInt shr 8 and 0xff,
                gwInt shr 16 and 0xff,
                gwInt shr 24 and 0xff
            )
            if (ip != "0.0.0.0") return ip
        }
        return null
    }

    suspend fun discoverNearbyPhones(
        context: Context,
        scanLan: Boolean = true,
        scanDurationMs: Long = 2000L
    ): RemoteDiscoveryResult = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, DiscoveredRemoteCamera>()
        val gatewayIp = if (scanLan) resolveGatewayIpv4(context) else null

        if (scanLan) {
            // 1. Fast probe hotspot/Wi-Fi gateway IP immediately
            if (!gatewayIp.isNullOrBlank()) {
                pingHttpTarget(gatewayIp, RemoteCameraProtocol.DEFAULT_HTTP_PORT, "热点直连")?.let { cam ->
                    found["${cam.host}:${cam.port}"] = cam
                }
            }

            // 2. NsdManager + UDP multicast/broadcast scan
            val nsdMgr = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
            var nsdListener: NsdManager.DiscoveryListener? = null
            if (nsdMgr != null) {
                runCatching {
                    val listener = object : NsdManager.DiscoveryListener {
                        override fun onDiscoveryStarted(regType: String) = Unit
                        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                            if (serviceInfo.serviceType?.contains("kejipadcam") != true) return
                            @Suppress("DEPRECATION")
                            nsdMgr.resolveService(
                                serviceInfo,
                                object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                                    override fun onServiceResolved(info: NsdServiceInfo) {
                                        @Suppress("DEPRECATION")
                                        val host = info.host?.hostAddress ?: return
                                        val port = info.port.takeIf { it in 1..65535 } ?: RemoteCameraProtocol.DEFAULT_HTTP_PORT
                                        val cleanName = info.serviceName
                                            .removePrefix(RemoteCameraProtocol.NSD_SERVICE_NAME_PREFIX)
                                            .ifBlank { "手机副摄" }
                                        synchronized(found) {
                                            found.putIfAbsent(
                                                "$host:$port",
                                                DiscoveredRemoteCamera(host, port, cleanName, "局域网")
                                            )
                                        }
                                    }
                                }
                            )
                        }
                        override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                        override fun onDiscoveryStopped(serviceType: String) = Unit
                        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    }
                    nsdListener = listener
                    nsdMgr.discoverServices(RemoteCameraProtocol.NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
                }
            }

            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = runCatching {
                wm?.createMulticastLock("kejipad_tablet_scan")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            val udpThread = Thread({
                listenUdpBeacons(found, scanDurationMs)
            }, "KeJiPad-UdpScan").apply {
                isDaemon = true
                start()
            }

            runCatching { udpThread.join(scanDurationMs + 250L) }
            runCatching { nsdListener?.let { nsdMgr?.stopServiceDiscovery(it) } }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }

        val (bondedBt, missingBt) = getBondedBluetoothDevices(context)
        val lanList = synchronized(found) { found.values.toList() }
        RemoteDiscoveryResult(
            lanCameras = lanList,
            bondedBluetoothDevices = bondedBt,
            missingBluetoothPermission = missingBt,
            gatewayIp = gatewayIp
        )
    }

    private fun listenUdpBeacons(
        found: MutableMap<String, DiscoveredRemoteCamera>,
        durationMs: Long
    ) {
        val deadline = System.currentTimeMillis() + durationMs
        val group = runCatching { InetAddress.getByName(RemoteCameraProtocol.UDP_MULTICAST_GROUP) }.getOrNull()
        val socket = runCatching {
            MulticastSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(RemoteCameraProtocol.UDP_DISCOVERY_PORT))
                soTimeout = 450
                if (group != null) runCatching { joinGroup(group) }
            }
        }.getOrNull() ?: runCatching {
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(RemoteCameraProtocol.UDP_DISCOVERY_PORT))
                soTimeout = 450
            }
        }.getOrNull() ?: return

        socket.use { sock ->
            val buf = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(packet)
                    val senderIp = packet.address?.hostAddress.orEmpty()
                    val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                    val cam = RemoteCameraProtocol.parseBeaconPayload(text, senderIp, "局域网广播") ?: continue
                    synchronized(found) {
                        found["${cam.host}:${cam.port}"] = cam
                    }
                } catch (_: Throwable) {
                    // Timeout or socket stop
                }
            }
        }
    }

    fun pingHttpTarget(host: String, port: Int, viaLabel: String = "HTTP"): DiscoveredRemoteCamera? {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return null
        val url = "http://$cleanHost:$port${RemoteCameraProtocol.PATH_PING}"
        return runCatching {
            fastProbeHttp.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = JSONObject(resp.body?.string().orEmpty())
                if (obj.optString("app") != RemoteCameraProtocol.APP_ID) return@use null
                DiscoveredRemoteCamera(
                    host = cleanHost,
                    port = obj.optInt("port", port),
                    deviceName = obj.optString("deviceName", "手机副摄").ifBlank { "手机副摄" },
                    viaLabel = viaLabel
                )
            }
        }.getOrNull()
    }

    suspend fun testPairedConnection(
        context: Context,
        settings: AppSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        val pin = settings.remoteCameraPin.trim()
        if (pin.length < 4) return@withContext Result.failure(IllegalArgumentException("请先填写手机端显示的 4 位配对码"))

        val useBluetooth = settings.remoteCameraMode.equals("bluetooth", ignoreCase = true)
        if (useBluetooth) {
            if (settings.remoteCameraBtAddress.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("请先点选一台已配对的蓝牙手机"))
            }
            val btAttempt = tryConnectBluetoothChannel(context, settings.remoteCameraBtAddress, pin)
            return@withContext btAttempt.map { ch ->
                ch.close()
                "✓ 蓝牙直连成功：${ch.deviceName}"
            }
        }

        val httpAttempt = tryConnectHttpChannel(context, settings, pin)
        httpAttempt.map { ch ->
            ch.close()
            "✓ 热点/Wi-Fi 连通：${ch.deviceName}（${ch.channelLabel}）"
        }
    }

    /**
     * Connects strictly via the user's selected mode ("wifi" or "bluetooth") with zero fallback delay:
     * 1) Connect & verify PIN on chosen channel
     * 2) Request capture -> phone pops permission dialog
     * 3) Poll status until phone confirms & shoots via system camera
     * 4) Stream JPEG to local cache file & ack phone
     */
    suspend fun capturePhotoWithBestChannel(
        context: Context,
        settings: AppSettings,
        courseName: String,
        note: String = "",
        onProgress: (RemoteCaptureProgress) -> Unit
    ): Result<RemoteCaptureSuccess> = withContext(Dispatchers.IO) {
        val pin = settings.remoteCameraPin.trim()
        if (pin.length < 4) {
            return@withContext Result.failure(IllegalArgumentException("请先填写手机上的 4 位配对码"))
        }

        val useBluetooth = settings.remoteCameraMode.equals("bluetooth", ignoreCase = true)
        onProgress(
            RemoteCaptureProgress(
                phase = RemoteCapturePhase.RESOLVING,
                channelLabel = if (useBluetooth) "蓝牙直连" else "热点 / Wi-Fi",
                message = if (useBluetooth) "正在通过蓝牙连接手机…" else "正在连接手机热点 / Wi-Fi…"
            )
        )

        val channelResult = if (useBluetooth) {
            if (settings.remoteCameraBtAddress.isBlank()) {
                Result.failure(IllegalArgumentException("请先选择一台已配对的蓝牙手机"))
            } else {
                tryConnectBluetoothChannel(context, settings.remoteCameraBtAddress, pin)
            }
        } else {
            tryConnectHttpChannel(context, settings, pin)
        }

        var activeChannel = channelResult.getOrElse { err ->
            return@withContext Result.failure(err)
        }
        var activeRequestId: String? = null
        try {
            val createJson = activeChannel.createCaptureRequest(
                pin = pin,
                requesterName = Build.MODEL?.ifBlank { "KeJiPad 平板" } ?: "KeJiPad 平板",
                courseName = courseName,
                note = note
            ).getOrThrow()
            val reqId = createJson.getString("requestId")
            activeRequestId = reqId

            val deadline = android.os.SystemClock.elapsedRealtime() + RemoteCameraProtocol.DEFAULT_REQUEST_TTL_MS
            val peer = activeChannel.deviceName
            suspend fun <T> retryTransfer(action: (TransportSession) -> Result<T>): T {
                var count = 0
                while (currentCoroutineContext().isActive) {
                    val attempt = action(activeChannel)
                    if (attempt.isSuccess) return attempt.getOrThrow()
                    val err = attempt.exceptionOrNull()!!
                    if (err is kotlinx.coroutines.CancellationException || err is SecurityException ||
                        listOf("配对码","已取消","找不到","不存在","已过期","已拒绝").any { err.message.orEmpty().contains(it) }) throw err
                    if (android.os.SystemClock.elapsedRealtime() >= deadline || ++count > 12)
                        throw IllegalStateException("手机连接未恢复，请检查手机伴侣和网络",err)
                    onProgress(RemoteCaptureProgress(RemoteCapturePhase.RESOLVING,activeChannel.channelLabel,
                        "正在恢复连接，将继续接收本次照片（第 $count 次）"))
                    delay(minOf(3000L, 500L * count))
                    if (useBluetooth) {
                        activeChannel.close()
                        tryConnectBluetoothChannel(context, settings.remoteCameraBtAddress, pin).getOrNull()?.let { ch ->
                            if (ch.deviceName == peer) activeChannel = ch else ch.close()
                        }
                    }
                }
                throw kotlinx.coroutines.CancellationException("已取消拍照")
            }
            var lastState: RemoteCaptureState? = null
            var lastLocked: Boolean? = null
            if (RemoteCaptureState.fromWire(createJson.optString("state")) != RemoteCaptureState.READY) {
                while (currentCoroutineContext().isActive) {
                    delay(650L)
                    val statusObj = retryTransfer { it.pollStatus(reqId, pin) }
                    val locked = statusObj.optBoolean("phoneLocked",false)
                    val st = RemoteCaptureState.fromWire(statusObj.optString("state"))
                    if (st != lastState || locked != lastLocked) {
                        lastLocked = locked
                        lastState = st
                        when (st) {
                            RemoteCaptureState.CAPTURING -> onProgress(
                                RemoteCaptureProgress(
                                    phase = RemoteCapturePhase.CAPTURING,
                                    channelLabel = activeChannel.channelLabel,
                                    message = "手机系统相机已打开，请拍摄并点对勾确认…"
                                )
                            )
                            RemoteCaptureState.READY -> break
                            RemoteCaptureState.REJECTED -> {
                                activeRequestId = null
                                return@withContext Result.failure(IllegalStateException("手机端已拒绝本次拍照请求"))
                            }
                            RemoteCaptureState.CANCELLED -> {
                                activeRequestId = null
                                return@withContext Result.failure(IllegalStateException("拍照请求已取消"))
                            }
                            RemoteCaptureState.FAILED -> {
                                activeRequestId = null
                                return@withContext Result.failure(
                                    IllegalStateException(statusObj.optString("errorMessage").ifBlank { "手机端拍照失败" })
                                )
                            }
                            RemoteCaptureState.EXPIRED -> {
                                activeRequestId = null
                                return@withContext Result.failure(IllegalStateException("等待拍照超时，请重试"))
                            }
                            RemoteCaptureState.PENDING_CONFIRM -> onProgress(RemoteCaptureProgress(
                                RemoteCapturePhase.WAITING_CONFIRM,activeChannel.channelLabel,
                                when {
                                    !statusObj.optBoolean("notificationsAvailable",true) -> "请解锁并打开手机伴侣，通知权限未开启"
                                    locked -> "手机已锁屏，请解锁后点拍照通知，或打开手机伴侣"
                                    else -> "请在手机上点拍照通知，或打开手机伴侣"
                                }))
                        }
                    } else if (st == RemoteCaptureState.READY) {
                        break
                    }
                }
            }

            if (!currentCoroutineContext().isActive) {
                activeRequestId?.let { runCatching { activeChannel.cancelRequest(it, pin) } }
                return@withContext Result.failure(kotlinx.coroutines.CancellationException("已取消请求"))
            }

            onProgress(
                RemoteCaptureProgress(
                    phase = RemoteCapturePhase.DOWNLOADING,
                    channelLabel = activeChannel.channelLabel,
                    message = if (activeChannel is BluetoothTransportSession) {
                        "拍照完成，正通过蓝牙传回高清照片（约 4~20 秒）…"
                    } else {
                        "拍照完成，正通过热点/Wi-Fi 极速传回原图…"
                    }
                )
            )

            val outDir = File(context.filesDir, "remote_captures").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 15 * 60 * 1000L
            outDir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach {
                runCatching { it.delete() }
            }
            val outFile = File(outDir, "remote_${reqId}_${System.currentTimeMillis()}.jpg")
            val partial = File(outDir, outFile.name + ".part")
            val dl = retryTransfer { transport ->
                transport.downloadImage(reqId, pin, partial).mapCatching { meta ->
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(partial.absolutePath, opts)
                    check(opts.outWidth > 0 && opts.outHeight > 0) { "图片校验失败" }
                    java.io.RandomAccessFile(partial, "rw").use { it.fd.sync() }
                    check(partial.renameTo(outFile)) { "照片保存失败" }
                    meta
                }
            }
            runCatching { activeChannel.ackImage(reqId, pin) }
            activeRequestId = null

            onProgress(
                RemoteCaptureProgress(
                    phase = RemoteCapturePhase.COMPLETED,
                    channelLabel = activeChannel.channelLabel,
                    message = "接收完成（${activeChannel.channelLabel}）"
                )
            )
            Result.success(
                RemoteCaptureSuccess(
                    file = outFile,
                    takenWallMillis = dl.takenWallMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    deviceName = activeChannel.deviceName,
                    channelLabel = activeChannel.channelLabel
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            activeRequestId?.let { runCatching { activeChannel.cancelRequest(it, pin) } }
            Result.failure(ce)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            activeChannel.close()
        }
    }

    private fun tryConnectHttpChannel(
        context: Context,
        settings: AppSettings,
        pin: String
    ): Result<HttpTransportSession> {
        val candidates = linkedSetOf<Pair<String, Int>>()
        val configuredHost = settings.remoteCameraHost.trim()
        val configuredPort = settings.remoteCameraPort.takeIf { it in 1..65535 } ?: RemoteCameraProtocol.DEFAULT_HTTP_PORT
        if (configuredHost.isNotBlank()) {
            candidates.add(configuredHost to configuredPort)
        }
        val gw = resolveGatewayIpv4(context)
        if (!gw.isNullOrBlank()) {
            candidates.add(gw to configuredPort)
            if (configuredPort != RemoteCameraProtocol.DEFAULT_HTTP_PORT) {
                candidates.add(gw to RemoteCameraProtocol.DEFAULT_HTTP_PORT)
            }
        }
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("未填写手机局域网 IP 且未连手机热点"))
        }

        var lastError: Throwable? = null
        for ((host, port) in candidates) {
            val base = "http://$host:$port"
            val ping = pingHttpTarget(host, port) ?: continue
            val verifyReq = Request.Builder()
                .url("$base${RemoteCameraProtocol.PATH_VERIFY_PIN}")
                .post(JSONObject().put("pin", pin).toString().toRequestBody(jsonMedia))
                .build()
            val verified = runCatching {
                fastProbeHttp.newCall(verifyReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.code == 401) {
                        return Result.failure(SecurityException("配对码错误，请核对手机端当前 PIN"))
                    }
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}: ${raw.take(120)}")
                    }
                    true
                }
            }
            if (verified.isSuccess) {
                return Result.success(
                    HttpTransportSession(
                        baseUrl = base,
                        deviceName = ping.deviceName,
                        channelLabel = if (host == gw) "手机热点直连 ($host)" else "局域网 Wi-Fi ($host)"
                    )
                )
            } else {
                lastError = verified.exceptionOrNull()
            }
        }
        return Result.failure(lastError ?: IllegalStateException("热点/Wi-Fi 无法访问手机服务（可能被校园网隔离）"))
    }

    @Suppress("MissingPermission")
    private fun tryConnectBluetoothChannel(
        context: Context,
        btAddress: String,
        pin: String
    ): Result<BluetoothTransportSession> {
        if (!hasBluetoothConnectPermission(context)) {
            return Result.failure(SecurityException("平板缺少「附近设备 / 蓝牙连接」权限"))
        }
        val adapter: BluetoothAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return Result.failure(IllegalStateException("平板无蓝牙适配器"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("平板蓝牙未开启"))
        }
        val device: BluetoothDevice = runCatching { adapter.getRemoteDevice(btAddress.trim()) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("无效蓝牙地址：$btAddress"))

        runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }

        val uuid = UUID.fromString(RemoteCameraProtocol.BLUETOOTH_SERVICE_UUID)
        val socket: BluetoothSocket = run {
            var primarySocket: BluetoothSocket? = null
            try {
                val s = device.createRfcommSocketToServiceRecord(uuid)
                primarySocket = s
                s.connect()
                s
            } catch (primaryErr: Throwable) {
                runCatching { primarySocket?.close() }
                var insecureSocket: BluetoothSocket? = null
                try {
                    val s2 = device.createInsecureRfcommSocketToServiceRecord(uuid)
                    insecureSocket = s2
                    s2.connect()
                    s2
                } catch (fallbackErr: Throwable) {
                    runCatching { insecureSocket?.close() }
                    return Result.failure(
                        IllegalStateException(
                            "蓝牙连接手机失败，请确认手机端「课记随拍」已运行并已授予蓝牙权限（${fallbackErr.message ?: primaryErr.message}）"
                        )
                    )
                }
            }
        }

        val session = BluetoothTransportSession(
            socket = socket,
            fallbackDeviceName = device.name?.ifBlank { "蓝牙手机" } ?: "蓝牙手机"
        )
        return try {
            val verified = session.verifyPin(pin)
            if (verified.isFailure) {
                session.close()
                Result.failure(verified.exceptionOrNull() ?: SecurityException("配对码验证失败"))
            } else {
                Result.success(session.copyWithDeviceName(verified.getOrThrow()))
            }
        } catch (t: Throwable) {
            session.close()
            Result.failure(t)
        }
    }

    private data class DownloadedImageMeta(
        val takenWallMillis: Long
    )

    private sealed interface TransportSession : Closeable {
        val deviceName: String
        val channelLabel: String
        fun createCaptureRequest(pin: String, requesterName: String, courseName: String, note: String): Result<JSONObject>
        fun pollStatus(requestId: String, pin: String): Result<JSONObject>
        fun cancelRequest(requestId: String, pin: String)
        fun downloadImage(requestId: String, pin: String, destFile: File): Result<DownloadedImageMeta>
        fun ackImage(requestId: String, pin: String)
    }

    private class HttpTransportSession(
        private val baseUrl: String,
        override val deviceName: String,
        override val channelLabel: String
    ) : TransportSession {
        override fun createCaptureRequest(pin: String, requesterName: String, courseName: String, note: String): Result<JSONObject> =
            runCatching {
                val payload = JSONObject()
                    .put("pin", pin)
                    .put("requesterName", requesterName)
                    .put("courseName", courseName)
                    .put("note", note)
                    .toString()
                val req = Request.Builder()
                    .url("$baseUrl${RemoteCameraProtocol.PATH_CAPTURE_REQUEST}")
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                transferHttp.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErr(raw, resp.code))
                    JSONObject(raw)
                }
            }

        override fun pollStatus(requestId: String, pin: String): Result<JSONObject> = runCatching {
            val url = "$baseUrl${RemoteCameraProtocol.PATH_CAPTURE_STATUS}?requestId=${
                RemoteCameraProtocol.urlEncode(requestId)
            }&pin=${RemoteCameraProtocol.urlEncode(pin)}"
            transferHttp.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErr(raw, resp.code))
                JSONObject(raw)
            }
        }

        override fun cancelRequest(requestId: String, pin: String) {
            runCatching {
                val body = JSONObject().put("requestId", requestId).put("pin", pin).toString()
                val req = Request.Builder()
                    .url("$baseUrl${RemoteCameraProtocol.PATH_CAPTURE_CANCEL}")
                    .post(body.toRequestBody(jsonMedia))
                    .build()
                fastProbeHttp.newCall(req).execute().close()
            }
        }

        override fun downloadImage(requestId: String, pin: String, destFile: File): Result<DownloadedImageMeta> = runCatching {
            val url = "$baseUrl${RemoteCameraProtocol.PATH_CAPTURE_IMAGE}?requestId=${
                RemoteCameraProtocol.urlEncode(requestId)
            }&pin=${RemoteCameraProtocol.urlEncode(pin)}"
            transferHttp.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error(parseErr(resp.body?.string().orEmpty(), resp.code))
                }
                val takenMs = resp.header(RemoteCameraProtocol.HEADER_TAKEN_MILLIS)?.toLongOrNull() ?: 0L
                val inp = resp.body?.byteStream() ?: error("空响应体")
                destFile.parentFile?.mkdirs()
                FileOutputStream(destFile).use { fos -> inp.copyTo(fos) }
                if (!destFile.exists() || destFile.length() <= 0L) error("接收图片文件为空")
                DownloadedImageMeta(takenWallMillis = takenMs)
            }
        }

        override fun ackImage(requestId: String, pin: String) {
            runCatching {
                val body = JSONObject().put("requestId", requestId).put("pin", pin).toString()
                val req = Request.Builder()
                    .url("$baseUrl${RemoteCameraProtocol.PATH_CAPTURE_ACK}")
                    .post(body.toRequestBody(jsonMedia))
                    .build()
                fastProbeHttp.newCall(req).execute().close()
            }
        }

        override fun close() = Unit

        private fun parseErr(raw: String, code: Int): String =
            runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty().ifBlank { "HTTP $code" }
    }

    private class BluetoothTransportSession(
        private val socket: BluetoothSocket,
        private val fallbackDeviceName: String
    ) : TransportSession {
        private val inp = BufferedInputStream(socket.inputStream, 16 * 1024)
        private val out = BufferedOutputStream(socket.outputStream, 16 * 1024)
        private val ioLock = Any()

        override var deviceName: String = fallbackDeviceName
            private set
        override val channelLabel: String = "经典蓝牙直连"

        fun copyWithDeviceName(resolvedName: String): BluetoothTransportSession {
            if (resolvedName.isNotBlank()) deviceName = resolvedName
            return this
        }

        fun verifyPin(pin: String): Result<String> = runCatching {
            val resp = callJson(
                JSONObject()
                    .put("action", RemoteCameraProtocol.ACTION_VERIFY_PIN)
                    .put("pin", pin)
            )
            resp.optString("deviceName", fallbackDeviceName)
        }

        override fun createCaptureRequest(pin: String, requesterName: String, courseName: String, note: String): Result<JSONObject> =
            runCatching {
                callJson(
                    JSONObject()
                        .put("action", RemoteCameraProtocol.ACTION_CAPTURE_REQUEST)
                        .put("pin", pin)
                        .put("requesterName", requesterName)
                        .put("courseName", courseName)
                        .put("note", note)
                )
            }

        override fun pollStatus(requestId: String, pin: String): Result<JSONObject> = runCatching {
            callJson(
                JSONObject()
                    .put("action", RemoteCameraProtocol.ACTION_CAPTURE_STATUS)
                    .put("pin", pin)
                    .put("requestId", requestId)
            )
        }

        override fun cancelRequest(requestId: String, pin: String) {
            runCatching {
                callJson(
                    JSONObject()
                        .put("action", RemoteCameraProtocol.ACTION_CAPTURE_CANCEL)
                        .put("pin", pin)
                        .put("requestId", requestId)
                )
            }
        }

        override fun downloadImage(requestId: String, pin: String, destFile: File): Result<DownloadedImageMeta> =
            runCatching {
                synchronized(ioLock) {
                    FramedRpcCodec.writeFrame(
                        out,
                        JSONObject()
                            .put("action", RemoteCameraProtocol.ACTION_CAPTURE_IMAGE)
                            .put("pin", pin)
                            .put("requestId", requestId)
                    )
                    val meta = FramedRpcCodec.readFrameToFile(inp, destFile)
                        ?: error("蓝牙连接已断开")
                    val code = meta.optInt("status", 500)
                    if (code !in 200..299) {
                        runCatching { destFile.delete() }
                        error(meta.optString("error").ifBlank { "蓝牙传图失败 ($code)" })
                    }
                    if (!destFile.exists() || destFile.length() <= 0L) error("蓝牙未接收到有效图片")
                    DownloadedImageMeta(takenWallMillis = meta.optLong("takenWallMillis", 0L))
                }
            }

        override fun ackImage(requestId: String, pin: String) {
            runCatching {
                callJson(
                    JSONObject()
                        .put("action", RemoteCameraProtocol.ACTION_CAPTURE_ACK)
                        .put("pin", pin)
                        .put("requestId", requestId)
                )
            }
        }

        private fun callJson(req: JSONObject): JSONObject = synchronized(ioLock) {
            FramedRpcCodec.writeFrame(out, req)
            val resp = FramedRpcCodec.readFrame(inp) ?: error("蓝牙连接已关闭")
            val code = resp.meta.optInt("status", 500)
            if (code !in 200..299) {
                val msg = resp.meta.optString("error").ifBlank { "请求失败 ($code)" }
                if (code == 401) throw SecurityException(msg)
                error(msg)
            }
            resp.meta
        }

        override fun close() {
            runCatching { socket.close() }
        }
    }
}
