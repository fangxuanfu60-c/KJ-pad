package com.kejipad.app.edu

import okhttp3.OkHttpClient
import java.net.Socket
import java.net.URI
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

/**
 * B5：校园教务 HTTPS 证书作用域信任管理器。
 * 默认强制走系统标准证书链校验；仅对用户在浏览器弹窗中显式信任的域名放行校内自签/过期证书。
 */
object EduTlsTrustManager {

    fun extractHost(urlOrHost: String?): String {
        val raw = urlOrHost?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val host = runCatching {
            val withScheme = if (raw.contains("://")) raw else "https://$raw"
            URI(withScheme).host
        }.getOrNull()
        return (host ?: raw.substringBefore("/").substringBefore(":")).lowercase(Locale.US)
    }

    fun isHostTrusted(urlOrHost: String?, trustedHosts: Set<String>): Boolean {
        val targetHost = extractHost(urlOrHost)
        if (targetHost.isBlank() || trustedHosts.isEmpty()) return false
        return trustedHosts.any { allowed ->
            val clean = extractHost(allowed)
            clean.isNotBlank() && (targetHost == clean || targetHost.endsWith(".$clean"))
        }
    }

    fun buildScopedClient(trustedHosts: Set<String>, targetUrl: String = ""): OkHttpClient {
        val normalizedTrusted = trustedHosts.mapNotNull { extractHost(it).takeIf { h -> h.isNotBlank() } }.toSet()
        val systemTm = loadSystemDefaultTrustManager()

        // 若目标地址本身不在受信任域名白名单内，完全走系统原生 HTTPS 严格校验
        if (systemTm == null || (targetUrl.isNotBlank() && !isHostTrusted(targetUrl, normalizedTrusted))) {
            return OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }

        val scopedTm = object : X509ExtendedTrustManager() {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                systemTm.checkClientTrusted(chain, authType)
            }

            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {
                systemTm.checkClientTrusted(chain, authType)
            }

            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {
                systemTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    systemTm.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    if (normalizedTrusted.isEmpty()) throw e
                }
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {
                verifyWithScopedHost(chain, authType, socket?.inetAddress?.hostName)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {
                verifyWithScopedHost(chain, authType, engine?.peerHost)
            }

            private fun verifyWithScopedHost(
                chain: Array<out X509Certificate>?,
                authType: String?,
                peerHost: String?
            ) {
                try {
                    systemTm.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    if (!isHostTrusted(peerHost, normalizedTrusted)) {
                        throw e
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = systemTm.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(scopedTm), null)
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, scopedTm)
            .hostnameVerifier { hostname, session ->
                isHostTrusted(hostname, normalizedTrusted) ||
                    javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
            }
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun loadSystemDefaultTrustManager(): javax.net.ssl.X509TrustManager? {
        return runCatching {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            tmf.trustManagers.filterIsInstance<javax.net.ssl.X509TrustManager>().firstOrNull()
        }.getOrNull()
    }
}
