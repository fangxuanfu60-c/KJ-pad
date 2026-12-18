package com.kejipad.remotecam.protocol

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

data class RpcFrame(
    val meta: JSONObject,
    val binaryPayload: ByteArray = ByteArray(0)
)

/**
 * Length-prefixed binary-safe framing codec for Classic Bluetooth RFCOMM [BluetoothSocket] streams
 * (or any byte stream). Shares the exact same state machine semantics as [CompanionHttpServer].
 *
 * Frame layout:
 * - 4-byte big-endian int: `metaLen` (1..65536)
 * - `metaLen` bytes: UTF-8 JSON object
 * - 8-byte big-endian long: `payloadLen` (0..64MB)
 * - `payloadLen` bytes: raw binary payload (e.g., JPEG bytes)
 */
object FramedRpcCodec {
    private const val MAX_META_BYTES = 64 * 1024
    private const val MAX_PAYLOAD_BYTES = 64L * 1024L * 1024L

    fun writeFrame(out: OutputStream, meta: JSONObject, payload: ByteArray = ByteArray(0)) {
        val metaBytes = meta.toString().toByteArray(StandardCharsets.UTF_8)
        require(metaBytes.size in 1..MAX_META_BYTES) { "Invalid meta frame length: ${metaBytes.size}" }
        require(payload.size.toLong() <= MAX_PAYLOAD_BYTES) { "Payload too large: ${payload.size}" }

        val dos = DataOutputStream(BufferedOutputStream(out, 16 * 1024))
        dos.writeInt(metaBytes.size)
        dos.write(metaBytes)
        dos.writeLong(payload.size.toLong())
        if (payload.isNotEmpty()) {
            dos.write(payload)
        }
        dos.flush()
    }

    fun writeFileFrame(out: OutputStream, meta: JSONObject, file: File) {
        val metaBytes = meta.toString().toByteArray(StandardCharsets.UTF_8)
        val fileLen = file.length()
        require(metaBytes.size in 1..MAX_META_BYTES) { "Invalid meta frame length: ${metaBytes.size}" }
        require(fileLen in 1..MAX_PAYLOAD_BYTES) { "Invalid payload file length: $fileLen" }

        val bos = BufferedOutputStream(out, 16 * 1024)
        val dos = DataOutputStream(bos)
        dos.writeInt(metaBytes.size)
        dos.write(metaBytes)
        dos.writeLong(fileLen)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var remaining = fileLen
            while (remaining > 0L) {
                val read = fis.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (read < 0) throw EOFException("File ended early while streaming RPC frame")
                dos.write(buf, 0, read)
                remaining -= read
            }
        }
        dos.flush()
    }

    fun readFrame(inp: InputStream): RpcFrame? {
        val dis = DataInputStream(if (inp is BufferedInputStream) inp else BufferedInputStream(inp, 16 * 1024))
        val metaLen = try {
            dis.readInt()
        } catch (_: EOFException) {
            return null
        }
        if (metaLen !in 1..MAX_META_BYTES) {
            throw IllegalArgumentException("Corrupted RPC meta length: $metaLen")
        }
        val metaBytes = ByteArray(metaLen)
        dis.readFully(metaBytes)
        val meta = JSONObject(String(metaBytes, StandardCharsets.UTF_8))

        val payloadLen = dis.readLong()
        if (payloadLen !in 0L..MAX_PAYLOAD_BYTES) {
            throw IllegalArgumentException("Invalid RPC payload length: $payloadLen")
        }
        val payload = if (payloadLen > 0L) {
            ByteArray(payloadLen.toInt()).also { dis.readFully(it) }
        } else {
            ByteArray(0)
        }
        return RpcFrame(meta = meta, binaryPayload = payload)
    }

    /**
     * Streams incoming payload bytes directly to [targetFile] without buffering the whole photo in RAM.
     */
    fun readFrameToFile(inp: InputStream, targetFile: File): JSONObject? {
        val dis = DataInputStream(if (inp is BufferedInputStream) inp else BufferedInputStream(inp, 16 * 1024))
        val metaLen = try {
            dis.readInt()
        } catch (_: EOFException) {
            return null
        }
        if (metaLen !in 1..MAX_META_BYTES) {
            throw IllegalArgumentException("Corrupted RPC meta length: $metaLen")
        }
        val metaBytes = ByteArray(metaLen)
        dis.readFully(metaBytes)
        val meta = JSONObject(String(metaBytes, StandardCharsets.UTF_8))

        val payloadLen = dis.readLong()
        if (payloadLen !in 0L..MAX_PAYLOAD_BYTES) {
            throw IllegalArgumentException("Invalid RPC payload length: $payloadLen")
        }
        if (payloadLen > 0L) {
            targetFile.parentFile?.mkdirs()
            targetFile.outputStream().use { fos ->
                val bos = BufferedOutputStream(fos, 16 * 1024)
                val buf = ByteArray(16 * 1024)
                var remaining = payloadLen
                while (remaining > 0L) {
                    val read = dis.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                    if (read < 0) throw EOFException("Unexpected EOF while reading binary payload")
                    bos.write(buf, 0, read)
                    remaining -= read
                }
                bos.flush()
            }
        }
        return meta
    }
}

/**
 * Shared RPC request dispatcher used by the Bluetooth RFCOMM server (and any framed transport).
 * Optional [imagePreparer] lets the phone companion downscale only over slow Bluetooth when configured,
 * while keeping HTTP/Wi-Fi 100% untouched original JPEG.
 */
class CompanionRpcDispatcher(
    private val deviceNameProvider: () -> String,
    private val store: RemoteCaptureSessionStore,
    private val imagePreparer: (File) -> File = { it },
    private val lanBootstrap: ((String) -> JSONObject?)? = null
) {
    fun handleFrame(
        requestMeta: JSONObject,
        out: OutputStream,
        bondedPeerId: String? = null
    ) {
        val action = requestMeta.optString("action", "").trim()
        when (action) {
            RemoteCameraProtocol.ACTION_PING -> {
                FramedRpcCodec.writeFrame(
                    out,
                    JSONObject().apply {
                        put("status", 200)
                        put("app", RemoteCameraProtocol.APP_ID)
                        put("version", RemoteCameraProtocol.PROTOCOL_VERSION)
                        put("deviceName", deviceNameProvider())
                        put("requiresPin", true)
                    }
                )
            }

            RemoteCameraProtocol.ACTION_VERIFY_PIN -> {
                val pin = requestMeta.optString("pin", "")
                if (!store.verifyPin(pin)) {
                    writeError(out, 401, "配对码错误")
                    return
                }
                FramedRpcCodec.writeFrame(
                    out,
                    JSONObject().apply {
                        put("status", 200)
                        put("ok", true)
                        put("deviceName", deviceNameProvider())
                        put("version", RemoteCameraProtocol.PROTOCOL_VERSION)
                        if (bondedPeerId != null && requestMeta.optBoolean("wantLanTls", false)) {
                            lanBootstrap?.invoke(bondedPeerId)?.let { put("lanTls", it) }
                        }
                    }
                )
            }

            RemoteCameraProtocol.ACTION_CAPTURE_REQUEST -> {
                val res = store.createRequest(
                    pin = requestMeta.optString("pin", ""),
                    requesterName = requestMeta.optString("requesterName", "KeJiPad 平板"),
                    courseName = requestMeta.optString("courseName", "课堂板书"),
                    note = requestMeta.optString("note", ""),
                    requestedId = requestMeta.optString("requestId", "")
                )
                res.onSuccess { session ->
                    FramedRpcCodec.writeFrame(out, sessionJson(session).put("status", 200))
                }.onFailure { err ->
                    writeError(out, if (err is SecurityException) 401 else 400, err.message ?: "请求被拒绝")
                }
            }

            RemoteCameraProtocol.ACTION_CAPTURE_STATUS -> {
                val pin = requestMeta.optString("pin", "")
                if (!store.verifyPin(pin)) {
                    writeError(out, 401, "配对码错误")
                    return
                }
                val session = store.getSession(requestMeta.optString("requestId", ""))
                if (session == null) {
                    writeError(out, 404, "拍照会话不存在或已清理")
                    return
                }
                FramedRpcCodec.writeFrame(out, sessionJson(session).put("status", 200))
            }

            RemoteCameraProtocol.ACTION_CAPTURE_CANCEL -> {
                val res = store.cancelFromClient(
                    requestId = requestMeta.optString("requestId", ""),
                    pin = requestMeta.optString("pin", "")
                )
                res.onSuccess { session ->
                    val json = session?.let(::sessionJson) ?: JSONObject().put("ok", true).put("state", RemoteCaptureState.CANCELLED.wireValue)
                    FramedRpcCodec.writeFrame(out, json.put("status", 200))
                }.onFailure { err ->
                    writeError(out, 401, err.message ?: "Unauthorized")
                }
            }

            RemoteCameraProtocol.ACTION_CAPTURE_IMAGE -> {
                val pin = requestMeta.optString("pin", "")
                if (!store.verifyPin(pin)) {
                    writeError(out, 401, "配对码错误")
                    return
                }
                val session = store.getSession(requestMeta.optString("requestId", ""))
                if (session == null) {
                    writeError(out, 404, "拍照会话不存在")
                    return
                }
                val rawFile = session.imageFile
                if (session.state != RemoteCaptureState.READY || rawFile == null || !rawFile.exists() || rawFile.length() <= 0L) {
                    writeError(out, 409, "图片尚未就绪（当前状态：${session.state.wireValue}）")
                    return
                }
                val transferFile = runCatching { imagePreparer(rawFile) }.getOrDefault(rawFile)
                val isDerivedTemp = transferFile.absolutePath != rawFile.absolutePath
                try {
                    val meta = JSONObject().apply {
                        put("status", 200)
                        put("takenWallMillis", session.takenWallMillis)
                        put("originalFilename", rawFile.name)
                        put("deviceName", deviceNameProvider())
                        put("sizeBytes", transferFile.length())
                    }
                    FramedRpcCodec.writeFileFrame(out, meta, transferFile)
                } finally {
                    if (isDerivedTemp) {
                        runCatching { transferFile.delete() }
                    }
                }
            }

            RemoteCameraProtocol.ACTION_CAPTURE_ACK -> {
                val res = store.acknowledgeImageReceived(
                    requestId = requestMeta.optString("requestId", ""),
                    pin = requestMeta.optString("pin", "")
                )
                res.onSuccess { acked ->
                    FramedRpcCodec.writeFrame(out, JSONObject().put("status", 200).put("ok", acked))
                }.onFailure { err ->
                    writeError(out, 401, err.message ?: "Unauthorized")
                }
            }

            else -> writeError(out, 404, "Unknown action: $action")
        }
    }

    private fun sessionJson(s: RemoteCaptureSession): JSONObject = JSONObject().apply {
        put("requestId", s.requestId)
        put("state", s.state.wireValue)
        put("phoneLocked", store.phoneLocked())
        put("notificationsAvailable", store.notificationsAvailable())
        put("deviceName", deviceNameProvider())
        put("courseName", s.courseName)
        put("createdAtMillis", s.createdAtMillis)
        put("updatedAtMillis", s.updatedAtMillis)
        put("sizeBytes", s.imageSizeBytes)
        put("takenWallMillis", s.takenWallMillis)
        put("originalFilename", s.imageFile?.name.orEmpty())
        put("errorMessage", s.errorMessage)
    }

    private fun writeError(out: OutputStream, status: Int, msg: String) {
        FramedRpcCodec.writeFrame(
            out,
            JSONObject().put("status", status).put("error", msg)
        )
    }
}
