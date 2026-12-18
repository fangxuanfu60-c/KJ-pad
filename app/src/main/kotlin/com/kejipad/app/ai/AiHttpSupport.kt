package com.kejipad.app.ai

import kotlinx.coroutines.CancellationException
import com.kejipad.app.security.SecureTransport
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * AI 与 ASR 网络请求共享基础组件：复用全局 OkHttp 连接池与端点/推理参数辅助方法。
 */
internal object AiHttpSupport {

    val client: OkHttpClient = SecureTransport.onlyHttps(
        OkHttpClient.Builder(), "模型接口只支持有效的 HTTPS 地址；不跟随重定向"
    )
        .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun streamingClient(enableThinking: Boolean): OkHttpClient = client.newBuilder()
        .readTimeout(if (enableThinking) 90L else 30L, TimeUnit.SECONDS)
        .build()

    inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun JSONObject.optNonNullString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "").let { if (it == "null") "" else it }
    }

    fun formatSec(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun isDeepRelayEndpoint(baseUrl: String): Boolean =
        baseUrl.contains("deeprelay.ai", ignoreCase = true)

    fun resolveDeepRelayReasoningEffort(model: String, enableThinking: Boolean): String {
        if (enableThinking) return "high"
        val m = model.trim().lowercase(Locale.US)
        return when {
            m.contains("deepseek-v4-pro") || m.contains("deepseek-pro") ||
                (m.contains("deepseek-v4") && !m.contains("flash")) ||
                (m.contains("glm-5.3") && !m.contains("flash")) ||
                m.contains("glm-5.4") ||
                m.contains("minimax-m3.1") ||
                m.contains("gpt-oss") -> "minimal"
            m.contains("qwen3.5-9b") -> "low"
            else -> "none"
        }
    }
}
