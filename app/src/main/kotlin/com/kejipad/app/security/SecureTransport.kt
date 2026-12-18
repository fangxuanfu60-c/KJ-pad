package com.kejipad.app.security

import okhttp3.ConnectionSpec
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException

/** Only the system TLS trust chain and OkHttp's normal hostname verification are installed. */
internal object SecureTransport {
    fun isSecure(url: HttpUrl): Boolean =
        url.isHttps && url.host.isNotBlank() && url.username.isEmpty() && url.password.isEmpty()

    fun parseHttps(value: String?): HttpUrl? {
        val text = value?.trim() ?: return null
        if (!text.startsWith("https://", ignoreCase = true)) return null
        return text.toHttpUrlOrNull()?.takeIf(::isSecure)
    }

    fun sameHttpsOrigin(first: HttpUrl?, second: HttpUrl?): Boolean =
        first != null && second != null && isSecure(first) && isSecure(second) &&
            first.host == second.host && first.port == second.port

    fun onlyHttps(builder: OkHttpClient.Builder, rejectedMessage: String): OkHttpClient.Builder =
        builder.connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                if (!isSecure(chain.request().url)) throw IOException(rejectedMessage)
                chain.proceed(chain.request())
            }
}
