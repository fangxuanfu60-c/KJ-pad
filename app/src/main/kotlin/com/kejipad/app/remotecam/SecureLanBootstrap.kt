package com.kejipad.app.remotecam

import com.kejipad.app.security.SecureTransport
import okhttp3.ConnectionPool
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.IOException
import java.net.Proxy
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** A private, ephemeral identity received only from the selected bonded Bluetooth device. */
internal class SecureLanBootstrap private constructor(
    val host: String,
    val port: Int,
    private val certificateSha256: ByteArray,
    private val token: String
) {
    private val endpoint = HttpUrl.Builder().scheme("https").host(host).port(port).build()

    fun url(path: String, requestId: String? = null): HttpUrl = endpoint.newBuilder()
        .encodedPath(path)
        .apply { requestId?.let { addQueryParameter("requestId", it) } }
        .build()

    internal fun matchesPeer(identityHost: String, certificateDer: ByteArray): Boolean =
        identityHost == host && MessageDigest.isEqual(
            certificateSha256, MessageDigest.getInstance("SHA-256").digest(certificateDer)
        )

    fun authorizationHeader(): String = "Bearer $token"

    fun client(): OkHttpClient {
        // The expected TLS identity is the DER fingerprint conveyed by secure OS-bonded RFCOMM,
        // not a self-asserted certificate name or a user-entered/advertised IP.
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                throw CertificateException("Client certificates are not used")
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("Missing paired peer certificate")
                if (!matchesPeer(host, leaf.encoded)) throw CertificateException("Paired peer certificate does not match")
                leaf.checkValidity()
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        return SecureTransport.onlyHttps(OkHttpClient.Builder(), "随拍只允许加密连接")
            .sslSocketFactory(tls.socketFactory, trust)
            .hostnameVerifier { name, handshake ->
                val leaf = runCatching { handshake.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
                leaf != null && matchesPeer(name, leaf.encoded)
            }
            .addInterceptor { chain ->
                if (!SecureTransport.sameHttpsOrigin(endpoint, chain.request().url)) {
                    throw IOException("拒绝不属于已配对手机的随拍地址")
                }
                chain.proceed(chain.request())
            }
            .retryOnConnectionFailure(false)
            .proxy(Proxy.NO_PROXY)
            .cookieJar(okhttp3.CookieJar.NO_COOKIES)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .build()
    }

    companion object {
        private val hex = Regex("[0-9a-f]{64}")
        internal fun privateIpv4(host: String): Boolean {
            val parts = host.split('.')
            if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || it.any { c -> c !in '0'..'9' } ||
                    (it.length > 1 && it.startsWith('0')) }) return false
            val octets = parts.map { it.toInt() }
            if (octets.any { it !in 0..255 }) return false
            return octets[0] == 10 || (octets[0] == 172 && octets[1] in 16..31) ||
                (octets[0] == 192 && octets[1] == 168)
        }

        fun fromBondedBluetooth(offer: JSONObject?): SecureLanBootstrap? {
            if (offer == null || offer.optInt("version") != 1) return null
            val host = offer.optString("host")
            val port = offer.optInt("port")
            val pin = offer.optString("certificateSha256")
            val token = offer.optString("token")
            if (!privateIpv4(host) || port !in 1..65535 || !hex.matches(pin) || !hex.matches(token)) return null
            return SecureLanBootstrap(host, port, pin.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), token)
        }
    }
}
