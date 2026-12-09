package com.kejipad.app.ai

import com.kejipad.app.model.AppSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class RealtimeAsrEvent {
    data object TaskStarted : RealtimeAsrEvent()
    data class ResultGenerated(
        val beginTimeMs: Long,
        val endTimeMs: Long,
        val text: String,
        val sentenceEnd: Boolean
    ) : RealtimeAsrEvent()
    data object TaskFinished : RealtimeAsrEvent()
    data class TaskFailed(val code: String, val message: String) : RealtimeAsrEvent()
}

/**
 * 阿里云百炼 DashScope 实时流式语音识别客户端（WebSocket /api-ws/v1/inference）。
 * 专责课中低延迟实时字幕（0.5~2s 出字），与课后高精度 FileTrans + DeepSeek 总结轨彻底解耦。
 */
class DashScopeRealtimeAsrStream(
    private val settingsProvider: () -> AppSettings,
    private val elapsedSecProvider: () -> Int,
    private val onPartialSentence: (timeSec: Int, text: String) -> Unit,
    private val onFinalSentence: (timeSec: Int, text: String) -> Unit,
    private val onStatusHint: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    // 有界丢旧队列，确保网络波动绝不阻塞底层 AudioRecord 写盘线程
    private val frameChannel = Channel<ByteArray>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private var workerJob: Job? = null
    @Volatile
    private var activeSocket: WebSocket? = null
    @Volatile
    private var activeTaskId: String = ""
    @Volatile
    private var sessionBaseSec: Int = 0
    @Volatile
    private var startedDeferred: CompletableDeferred<Boolean>? = null
    @Volatile
    private var taskReady = false
    @Volatile
    private var closed = false
    @Volatile
    private var lastPartialEmitMs = 0L

    fun start() {
        if (workerJob != null) return
        closed = false
        workerJob = scope.launch {
            while (isActive && !closed) {
                val frame = frameChannel.receiveCatching().getOrNull() ?: break
                val settings = settingsProvider()
                val key = settings.asrApiKey.trim()
                if (key.isBlank()) {
                    delay(1000L)
                    continue
                }
                if (!taskReady || activeSocket == null) {
                    val ok = openSocketSession(settings, key)
                    if (!ok) {
                        delay(3000L)
                        continue
                    }
                }
                activeSocket?.send(ByteString.of(*frame))
            }
        }
    }

    fun offerPcmFrame(pcmBytes: ByteArray, length: Int) {
        if (closed || length <= 0) return
        frameChannel.trySend(pcmBytes.copyOf(length))
    }

    fun stop() {
        closed = true
        frameChannel.close()
        val ws = activeSocket
        val tid = activeTaskId
        if (ws != null && tid.isNotBlank() && taskReady) {
            runCatching {
                ws.send(buildFinishTaskJson(tid))
                ws.close(1000, "recording_stopped")
            }
        } else {
            runCatching { ws?.cancel() }
        }
        activeSocket = null
        taskReady = false
        workerJob?.cancel()
        workerJob = null
        scope.cancel()
    }

    private suspend fun openSocketSession(settings: AppSettings, apiKey: String): Boolean {
        runCatching { activeSocket?.cancel() }
        activeSocket = null
        taskReady = false

        val wsUrl = resolveRealtimeWsUrl(settings.asrBaseUrl)
        val model = settings.liveAsrModel.trim().ifBlank { "paraformer-realtime-v2" }
        val taskId = UUID.randomUUID().toString()
        val readySignal = CompletableDeferred<Boolean>()
        activeTaskId = taskId
        sessionBaseSec = elapsedSecProvider().coerceAtLeast(0)
        startedDeferred = readySignal

        onStatusHint("正在连接极速流式识别（$model）...")

        val req = Request.Builder()
            .url(wsUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .build()

        val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(buildRunTaskJson(taskId, model))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                when (val evt = parseRealtimeEvent(text)) {
                    is RealtimeAsrEvent.TaskStarted -> {
                        taskReady = true
                        readySignal.complete(true)
                        onStatusHint("极速流式听讲已连接（$model · 秒级字幕）")
                    }

                    is RealtimeAsrEvent.ResultGenerated -> {
                        val absSec = (sessionBaseSec + (evt.beginTimeMs / 1000L).toInt()).coerceAtLeast(0)
                        if (evt.sentenceEnd) {
                            if (evt.text.isNotBlank()) {
                                onFinalSentence(absSec, evt.text)
                            }
                        } else if (evt.text.isNotBlank()) {
                            val now = System.currentTimeMillis()
                            if (now - lastPartialEmitMs >= 220L) {
                                lastPartialEmitMs = now
                                onPartialSentence(absSec, evt.text)
                            }
                        }
                    }

                    is RealtimeAsrEvent.TaskFinished -> {
                        taskReady = false
                        activeSocket = null
                        readySignal.complete(false)
                    }

                    is RealtimeAsrEvent.TaskFailed -> {
                        taskReady = false
                        activeSocket = null
                        readySignal.complete(false)
                        onStatusHint("流式识别重连中：${evt.message.take(28)}")
                    }

                    null -> Unit
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                taskReady = false
                activeSocket = null
                readySignal.complete(false)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                taskReady = false
                activeSocket = null
                readySignal.complete(false)
                if (!closed) {
                    onStatusHint("流式连线波动，正在自动重连...")
                }
            }
        })

        activeSocket = ws
        val started = withTimeoutOrNull(8_000L) { readySignal.await() } == true
        if (!started) {
            runCatching { ws.cancel() }
            activeSocket = null
            taskReady = false
        }
        return started
    }

    companion object {
        fun isDashScopeCompatible(baseUrl: String): Boolean =
            baseUrl.trim().contains("dashscope", ignoreCase = true)

        fun resolveRealtimeWsUrl(baseUrl: String): String {
            val origin = DeepSeekAndAsrClient.resolveDashScopeOrigin(baseUrl)
            val wsOrigin = when {
                origin.startsWith("https://", ignoreCase = true) ->
                    "wss://" + origin.substringAfter("://")
                origin.startsWith("http://", ignoreCase = true) ->
                    "ws://" + origin.substringAfter("://")
                else -> "wss://dashscope.aliyuncs.com"
            }
            return "$wsOrigin/api-ws/v1/inference"
        }

        internal fun buildRunTaskJson(taskId: String, model: String): String {
            return JSONObject().apply {
                put("header", JSONObject().apply {
                    put("action", "run-task")
                    put("task_id", taskId)
                    put("streaming", "duplex")
                })
                put("payload", JSONObject().apply {
                    put("task_group", "audio")
                    put("task", "asr")
                    put("function", "recognition")
                    put("model", model)
                    put("parameters", JSONObject().apply {
                        put("format", "pcm")
                        put("sample_rate", 16000)
                        put("disfluency_removal_enabled", false)
                        put("language_hints", JSONArray().apply {
                            put("zh")
                            put("en")
                        })
                    })
                    put("input", JSONObject())
                })
            }.toString()
        }

        internal fun buildFinishTaskJson(taskId: String): String {
            return JSONObject().apply {
                put("header", JSONObject().apply {
                    put("action", "finish-task")
                    put("task_id", taskId)
                    put("streaming", "duplex")
                })
                put("payload", JSONObject().apply {
                    put("input", JSONObject())
                })
            }.toString()
        }

        internal fun parseRealtimeEvent(rawJson: String): RealtimeAsrEvent? {
            if (rawJson.isBlank()) return null
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            val header = root.optJSONObject("header") ?: return null
            return when (header.optString("event")) {
                "task-started" -> RealtimeAsrEvent.TaskStarted
                "task-finished" -> RealtimeAsrEvent.TaskFinished
                "task-failed" -> RealtimeAsrEvent.TaskFailed(
                    code = header.optString("error_code", "ERR"),
                    message = header.optString("error_message", "实时识别异常")
                )
                "result-generated" -> {
                    val sentence = root.optJSONObject("payload")
                        ?.optJSONObject("output")
                        ?.optJSONObject("sentence")
                        ?: return null
                    val text = sentence.optString("text").trim()
                    val begin = sentence.optLong("begin_time", 0L)
                    val end = sentence.optLong("end_time", begin)
                    val isEnd = sentence.optBoolean("sentence_end", false)
                    RealtimeAsrEvent.ResultGenerated(begin, end, text, isEnd)
                }
                else -> null
            }
        }
    }
}
