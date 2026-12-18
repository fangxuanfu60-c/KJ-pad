package com.kejipad.app.remotecam

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.kejipad.app.model.AppSettings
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
import java.util.UUID
import java.util.concurrent.TimeUnit

data class BondedBluetoothPhone(
    val name: String,
    val address: String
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

        val httpAttempt = tryConnectSecureLanChannel(context, settings, pin)
        httpAttempt.map { ch ->
            ch.close()
            "✓ Wi-Fi 加密连接成功：${ch.deviceName}（${ch.channelLabel}）"
        }
    }

    /**
     * Connects strictly via the user's selected mode ("wifi" or "bluetooth") with zero fallback delay:
     * 1) Verify the PIN on secure bonded Bluetooth; for Wi-Fi fetch a fresh TLS identity and token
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
                channelLabel = if (useBluetooth) "蓝牙直连" else "Wi-Fi 加密连接",
                message = if (useBluetooth) "正在通过蓝牙连接手机…" else "正在通过已配对手机验证 Wi-Fi 加密连接…"
            )
        )

        val channelResult = if (useBluetooth) {
            if (settings.remoteCameraBtAddress.isBlank()) {
                Result.failure(IllegalArgumentException("请先选择一台已配对的蓝牙手机"))
            } else {
                tryConnectBluetoothChannel(context, settings.remoteCameraBtAddress, pin)
            }
        } else {
            tryConnectSecureLanChannel(context, settings, pin)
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

    private fun tryConnectSecureLanChannel(
        context: Context,
        settings: AppSettings,
        pin: String
    ): Result<SecureLanTransportSession> {
        if (settings.remoteCameraBtAddress.isBlank()) {
            return Result.failure(IllegalArgumentException("请先在系统蓝牙配对，并在随拍里选定手机"))
        }
        return tryConnectBluetoothChannel(context, settings.remoteCameraBtAddress, pin, requestLan = true).mapCatching { bt ->
            val name = bt.deviceName
            val bootstrap = bt.use { it.secureLan }
                ?: throw SecurityException("手机未提供加密 Wi-Fi 连接。请更新两端并确认手机已连私有 Wi-Fi，或选蓝牙直连")
            val channel = SecureLanTransportSession(bootstrap, name)
            try {
                channel.ping().getOrThrow()
                channel
            } catch (error: Exception) {
                channel.close()
                throw error
            }
        }
    }

    @Suppress("MissingPermission")
    private fun tryConnectBluetoothChannel(
        context: Context,
        btAddress: String,
        pin: String,
        requestLan: Boolean = false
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
            ?: return Result.failure(IllegalArgumentException("无效蓝牙地址"))
        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            return Result.failure(SecurityException("请先在系统蓝牙中完成配对"))
        }

        runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }

        val uuid = UUID.fromString(RemoteCameraProtocol.BLUETOOTH_SERVICE_UUID)
        val socket = try {
            val link = device.createRfcommSocketToServiceRecord(uuid)
            try {
                withBluetoothDeadline(link, 10) { link.connect() }
                link
            } catch (error: Exception) {
                runCatching { link.close() }
                return Result.failure(IllegalStateException("无法建立安全蓝牙连接，请确认手机端在运行并检查两端系统配对", error))
            }
        } catch (error: Exception) {
            return Result.failure(IllegalStateException("无法打开安全蓝牙通道", error))
        }

        val session = BluetoothTransportSession(
            socket = socket,
            fallbackDeviceName = device.name?.ifBlank { "蓝牙手机" } ?: "蓝牙手机"
        )
        return try {
            val verified = session.verifyPin(pin, requestLan)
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

    private class SecureLanTransportSession(
        private val offer: SecureLanBootstrap,
        override val deviceName: String
    ) : TransportSession {
        private val client: OkHttpClient = offer.client()
        override val channelLabel: String = "Wi-Fi 加密随拍"

        private fun request(path: String, id: String? = null) = Request.Builder()
            .url(offer.url(path, id)).header("Authorization", offer.authorizationHeader())

        private fun post(path: String, body: JSONObject): Request =
            request(path).post(body.toString().toRequestBody(jsonMedia)).build()

        private fun checkStatus(response: okhttp3.Response) {
            if (response.code == 401 || response.code == 403) throw SecurityException("手机随拍会话已过期，请重新连接")
            if (!response.isSuccessful) throw java.io.IOException("手机随拍请求未完成（HTTP ${response.code}）")
        }

        private fun json(req: Request): Result<JSONObject> = runCatching {
            client.newCall(req).execute().use { response ->
                checkStatus(response)
                val body = response.body ?: error("手机响应为空")
                val output = java.io.ByteArrayOutputStream()
                body.byteStream().use { it.copyBounded(output, 64L * 1024) }
                JSONObject(output.toString("UTF-8"))
            }
        }

        fun ping(): Result<Unit> = json(request(RemoteCameraProtocol.PATH_PING).get().build()).mapCatching {
            check(it.optString("app") == RemoteCameraProtocol.APP_ID) { "设备不是已配对的课记随拍手机" }
        }

        override fun createCaptureRequest(pin: String, requesterName: String, courseName: String, note: String): Result<JSONObject> =
            json(post(RemoteCameraProtocol.PATH_CAPTURE_REQUEST,
                JSONObject().put("requesterName", requesterName).put("courseName", courseName).put("note", note)))

        override fun pollStatus(requestId: String, pin: String): Result<JSONObject> =
            json(request(RemoteCameraProtocol.PATH_CAPTURE_STATUS, requestId).get().build())

        override fun cancelRequest(requestId: String, pin: String) {
            json(post(RemoteCameraProtocol.PATH_CAPTURE_CANCEL, JSONObject().put("requestId", requestId)))
        }

        override fun downloadImage(requestId: String, pin: String, destFile: File): Result<DownloadedImageMeta> = runCatching {
            client.newCall(request(RemoteCameraProtocol.PATH_CAPTURE_IMAGE, requestId).get().build()).execute().use { response ->
                checkStatus(response)
                val taken = response.header(RemoteCameraProtocol.HEADER_TAKEN_MILLIS)?.toLongOrNull() ?: 0L
                val data = response.body ?: error("图片响应为空")
                destFile.parentFile?.mkdirs()
                try {
                    data.byteStream().use { input ->
                        FileOutputStream(destFile).use { output ->
                            check(input.copyBounded(output, 24L * 1024 * 1024) > 0L) { "接收图片为空" }
                        }
                    }
                } catch (error: Exception) {
                    runCatching { destFile.delete() }
                    throw error
                }
                DownloadedImageMeta(taken)
            }
        }

        override fun ackImage(requestId: String, pin: String) {
            json(post(RemoteCameraProtocol.PATH_CAPTURE_ACK, JSONObject().put("requestId", requestId)))
        }

        override fun close() {
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
        }

        private fun java.io.InputStream.copyBounded(out: java.io.OutputStream, maxBytes: Long): Long {
            val buffer = ByteArray(16 * 1024)
            var count = 0L
            while (true) {
                val read = read(buffer)
                if (read < 0) return count
                count += read
                if (count > maxBytes) throw java.io.IOException("手机返回内容超过大小限制")
                out.write(buffer, 0, read)
            }
        }
    }

    private val bluetoothTimeouts = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { run ->
        Thread(run, "kejipad-bt-deadline").apply { isDaemon = true }
    }

    private fun <T> withBluetoothDeadline(socket: BluetoothSocket, seconds: Long, block: () -> T): T {
        val deadline = bluetoothTimeouts.schedule({ runCatching { socket.close() } }, seconds, TimeUnit.SECONDS)
        return try { block() } finally { deadline.cancel(false) }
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

        var secureLan: SecureLanBootstrap? = null
            private set

        fun verifyPin(pin: String, requestLan: Boolean): Result<String> = runCatching {
            val resp = withBluetoothDeadline(socket, 8) {
                callJson(
                    JSONObject()
                        .put("action", RemoteCameraProtocol.ACTION_VERIFY_PIN)
                        .put("pin", pin)
                        .put("wantLanTls", requestLan)
                )
            }
            secureLan = if (requestLan) SecureLanBootstrap.fromBondedBluetooth(resp.optJSONObject("lanTls")) else null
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
