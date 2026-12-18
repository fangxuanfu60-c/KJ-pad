package com.kejipad.remotecam.protocol

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.InetAddress
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dependency-free embedded HTTP/1.1 server built directly on [ServerSocket].
 * Streams raw JPEG files directly from disk with zero re-compression or full-file RAM buffering.
 */
class CompanionHttpServer(
    private val requestedPort: Int = RemoteCameraProtocol.DEFAULT_HTTP_PORT,
    private val deviceNameProvider: () -> String,
    private val store: RemoteCaptureSessionStore,
    private val tlsListener: (() -> SSLServerSocket)? = null,
    private val canAcceptPeer: (InetAddress) -> Boolean = { false },
    private val authorizeLan: ((String) -> SecureLanGrant?)? = null
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null
    private val activeSockets = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()

    val boundPort: Int
        get() = serverSocket?.localPort ?: requestedPort

    val isRunning: Boolean
        get() = running.get()

    fun start(): Int {
        if (running.get()) return boundPort
        // The plain constructor is restricted to local protocol tests, never LAN.
        check((tlsListener == null) == (authorizeLan == null))
        val ss = tlsListener?.invoke() ?: ServerSocket().apply {
            bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), requestedPort))
        }
        serverSocket = ss
        running.set(true)
        val pool = java.util.concurrent.ThreadPoolExecutor(
            3, 3, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            java.util.concurrent.ArrayBlockingQueue(8),
            { r -> Thread(r, "KeJiCam-Worker").apply { isDaemon = true } },
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )
        workerPool = pool
        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = ss.accept()
                    if (tlsListener != null && (client !is SSLSocket || !canAcceptPeer(client.inetAddress))) {
                        client.close()
                        continue
                    }
                    activeSockets.add(client)
                    try {
                        pool.execute {
                            try { runCatching { handleClient(client) } }
                            finally { activeSockets.remove(client) }
                        }
                    } catch (_: java.util.concurrent.RejectedExecutionException) {
                        activeSockets.remove(client)
                        client.close()
                    }
                } catch (_: SocketException) {
                    break
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "KeJiCam-Accept").apply {
            isDaemon = true
            start()
        }
        return ss.localPort
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { acceptThread?.interrupt() }
        acceptThread = null
        activeSockets.forEach { runCatching { it.close() } }
        activeSockets.clear()
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 15_000
            if (tlsListener != null) (sock as SSLSocket).startHandshake()
            val inp = BufferedInputStream(sock.getInputStream())
            val out = sock.getOutputStream()
            val req = readHttpRequest(inp) ?: run {
                writeJson(out, 400, "Bad Request", JSONObject().put("error", "Malformed HTTP request"))
                return
            }
            val auth = authorizeLan
            val grant = if (auth == null) null else req.headers["authorization"]?.let(auth)
            if (auth != null && grant == null) {
                writeJson(out, 401, "Unauthorized", JSONObject().put("error", "Secure pairing required"))
                return
            }
            routeRequest(req, out, grant)
        }
    }

    private fun routeRequest(req: ParsedHttpRequest, out: OutputStream, grant: SecureLanGrant?) {
        val rawPath = req.target.substringBefore('?')
        val query = RemoteCameraProtocol.parseQueryParams(req.target.substringAfter('?', ""))

        when {
            req.method == "GET" && rawPath == RemoteCameraProtocol.PATH_PING -> {
                writeJson(
                    out,
                    200,
                    "OK",
                    JSONObject().apply {
                        put("app", RemoteCameraProtocol.APP_ID)
                        put("version", RemoteCameraProtocol.PROTOCOL_VERSION)
                        put("deviceName", deviceNameProvider())
                        put("port", boundPort)
                        put("requiresPin", true)
                    }
                )
            }

            req.method == "POST" && rawPath == RemoteCameraProtocol.PATH_VERIFY_PIN -> {
                val json = parseJsonBody(req.bodyBytes) ?: run {
                    writeJson(out, 400, "Bad Request", JSONObject().put("error", "JSON body required"))
                    return
                }
                val pin = json.optString("pin", "")
                if (grant == null && !store.verifyPin(pin)) {
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", "配对码错误"))
                    return
                }
                writeJson(
                    out,
                    200,
                    "OK",
                    JSONObject().apply {
                        put("ok", true)
                        put("deviceName", deviceNameProvider())
                        put("version", RemoteCameraProtocol.PROTOCOL_VERSION)
                    }
                )
            }

            req.method == "POST" && rawPath == RemoteCameraProtocol.PATH_CAPTURE_REQUEST -> {
                val json = parseJsonBody(req.bodyBytes) ?: run {
                    writeJson(out, 400, "Bad Request", JSONObject().put("error", "JSON body required"))
                    return
                }
                val requester = json.optString("requesterName", "KeJiPad")
                val course = json.optString("courseName", "")
                val note = json.optString("note", "")
                val id = json.optString("requestId", "")
                val res = if (grant == null) store.createRequest(json.optString("pin", ""), requester, course, note, id)
                    else grant.createCapture(store, id, requester, course, note)
                res.onSuccess { session ->
                    writeJson(out, 200, "OK", sessionToStatusJson(session))
                }.onFailure { err ->
                    val code = if (err is SecurityException) 401 else 400
                    val status = if (code == 401) "Unauthorized" else "Bad Request"
                    writeJson(out, code, status, JSONObject().put("error", err.message ?: "请求被拒绝"))
                }
            }

            req.method == "GET" && rawPath == RemoteCameraProtocol.PATH_CAPTURE_STATUS -> {
                val pin = query["pin"].orEmpty()
                if (grant == null && !store.verifyPin(pin)) {
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", "配对码错误"))
                    return
                }
                val requestId = query["requestId"].orEmpty()
                val session = store.getSession(requestId).takeIf { grant == null || grant.owns(requestId) }
                if (session == null) {
                    writeJson(out, 404, "Not Found", JSONObject().put("error", "拍照会话不存在或已清理"))
                    return
                }
                writeJson(out, 200, "OK", sessionToStatusJson(session))
            }

            req.method == "POST" && rawPath == RemoteCameraProtocol.PATH_CAPTURE_CANCEL -> {
                val json = parseJsonBody(req.bodyBytes) ?: run {
                    writeJson(out, 400, "Bad Request", JSONObject().put("error", "JSON body required"))
                    return
                }
                val id = json.optString("requestId", "")
                if (grant != null && !grant.owns(id)) {
                    writeJson(out, 404, "Not Found", JSONObject().put("error", "Unknown capture"))
                    return
                }
                val res = if (grant == null) store.cancelFromClient(id, json.optString("pin", ""))
                    else store.cancelAuthenticatedRequest(id)
                res.onSuccess { session ->
                    val body = session?.let(::sessionToStatusJson)
                        ?: JSONObject().put("ok", true).put("state", RemoteCaptureState.CANCELLED.wireValue)
                    writeJson(out, 200, "OK", body)
                }.onFailure { err ->
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", err.message ?: "Unauthorized"))
                }
            }

            req.method == "GET" && rawPath == RemoteCameraProtocol.PATH_CAPTURE_IMAGE -> {
                val pin = query["pin"].orEmpty()
                if (grant == null && !store.verifyPin(pin)) {
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", "配对码错误"))
                    return
                }
                val requestId = query["requestId"].orEmpty()
                val session = store.getSession(requestId).takeIf { grant == null || grant.owns(requestId) }
                if (session == null) {
                    writeJson(out, 404, "Not Found", JSONObject().put("error", "拍照会话不存在"))
                    return
                }
                val img = session.imageFile
                if (session.state != RemoteCaptureState.READY || img == null || !img.exists() || img.length() <= 0L) {
                    writeJson(out, 409, "Conflict", JSONObject().put("error", "图片尚未就绪（当前状态：${session.state.wireValue}）"))
                    return
                }
                streamFile(out, img, session.takenWallMillis, deviceNameProvider())
            }

            req.method == "POST" && rawPath == RemoteCameraProtocol.PATH_CAPTURE_ACK -> {
                val json = parseJsonBody(req.bodyBytes) ?: run {
                    writeJson(out, 400, "Bad Request", JSONObject().put("error", "JSON body required"))
                    return
                }
                val id = json.optString("requestId", "")
                if (grant != null && !grant.owns(id)) {
                    writeJson(out, 404, "Not Found", JSONObject().put("error", "Unknown capture"))
                    return
                }
                val res = if (grant == null) store.acknowledgeImageReceived(id, json.optString("pin", ""))
                    else store.acknowledgeAuthenticatedRequest(id)
                res.onSuccess { acked ->
                    writeJson(out, 200, "OK", JSONObject().put("ok", acked))
                }.onFailure { err ->
                    writeJson(out, 401, "Unauthorized", JSONObject().put("error", err.message ?: "Unauthorized"))
                }
            }

            else -> {
                writeJson(out, 404, "Not Found", JSONObject().put("error", "Unknown endpoint: $rawPath"))
            }
        }
    }

    private fun sessionToStatusJson(s: RemoteCaptureSession): JSONObject = JSONObject().apply {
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

    private fun parseJsonBody(bytes: ByteArray): JSONObject? {
        if (bytes.isEmpty()) return null
        return runCatching {
            JSONObject(String(bytes, StandardCharsets.UTF_8))
        }.getOrNull()
    }

    private fun writeJson(out: OutputStream, statusCode: Int, statusText: String, payload: JSONObject) {
        val body = payload.toString().toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        out.write(headers)
        out.write(body)
        out.flush()
    }

    private fun streamFile(out: OutputStream, file: File, takenWallMillis: Long, deviceName: String) {
        val length = file.length()
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: image/jpeg\r\n")
            append("Content-Length: ").append(length).append("\r\n")
            append(RemoteCameraProtocol.HEADER_TAKEN_MILLIS).append(": ").append(takenWallMillis).append("\r\n")
            append(RemoteCameraProtocol.HEADER_ORIGINAL_FILENAME).append(": ").append(sanitizeHeaderValue(file.name)).append("\r\n")
            append(RemoteCameraProtocol.HEADER_DEVICE_NAME).append(": ").append(sanitizeHeaderValue(deviceName)).append("\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)
        out.write(headers)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read < 0) break
                out.write(buf, 0, read)
            }
        }
        out.flush()
    }

    private fun sanitizeHeaderValue(raw: String): String =
        raw.replace("\r", "").replace("\n", "").trim().ifBlank { "photo.jpg" }

    private data class ParsedHttpRequest(
        val method: String,
        val target: String,
        val headers: Map<String, String>,
        val bodyBytes: ByteArray
    )

    private fun readHttpRequest(inp: InputStream): ParsedHttpRequest? {
        val requestLine = readAsciiLine(inp) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val method = parts[0].trim().uppercase(Locale.US)
        val target = parts[1].trim()

        val headers = LinkedHashMap<String, String>()
        var lineCount = 0
        while (lineCount++ < 64) {
            val line = readAsciiLine(inp) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val k = line.substring(0, colon).trim().lowercase(Locale.US)
                val v = line.substring(colon + 1).trim()
                headers[k] = v
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 64 * 1024) ?: 0
        val body = if (contentLength > 0) {
            readExactBytes(inp, contentLength)
        } else {
            ByteArray(0)
        }
        return ParsedHttpRequest(method, target, headers, body)
    }

    private fun readAsciiLine(inp: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var prev = -1
        while (baos.size() < 8192) {
            val b = inp.read()
            if (b == -1) {
                if (baos.size() == 0) return null
                break
            }
            if (b == '\n'.code) {
                val raw = baos.toByteArray()
                val len = if (prev == '\r'.code && raw.isNotEmpty()) raw.size - 1 else raw.size
                return String(raw, 0, len, StandardCharsets.UTF_8)
            }
            baos.write(b)
            prev = b
        }
        return String(baos.toByteArray(), StandardCharsets.UTF_8)
    }

    private fun readExactBytes(inp: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = inp.read(out, offset, count - offset)
            if (n < 0) throw EOFException("Unexpected EOF while reading HTTP body")
            offset += n
        }
        return out
    }
}
