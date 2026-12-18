package com.kejipad.companion

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.security.auth.x500.X500Principal

internal class CompanionLanTls private constructor(
    val address: Inet4Address, val prefix: Int, val certificateSha256: String,
    private val context: SSLContext
) {
    fun open(): SSLServerSocket {
        val sock = context.serverSocketFactory.createServerSocket() as SSLServerSocket
        try {
            sock.enabledProtocols = sock.supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
            check(sock.enabledProtocols.isNotEmpty())
            sock.bind(InetSocketAddress(address, 0), 16)
            return sock
        } catch (e: Exception) { sock.close(); throw e }
    }
    fun accepts(peer: InetAddress): Boolean {
        if (peer !is Inet4Address || !privateAddress(peer) || prefix !in 1..32) return false
        val a = address.address
        val b = peer.address
        return (0 until prefix).all { bit ->
            ((a[bit / 8].toInt() xor b[bit / 8].toInt()) and (0x80 shr (bit % 8))) == 0
        }
    }

    companion object {
        private const val ALIAS = "kejipad-companion-lan-tls-v1"
        private fun privateAddress(a: Inet4Address): Boolean {
            val x = a.address[0].toInt() and 255
            val y = a.address[1].toInt() and 255
            return x == 10 || x == 172 && y in 16..31 || x == 192 && y == 168
        }
        data class Binding(val address: Inet4Address, val prefix: Int)

        fun wifiBinding(context: Context): Binding? {
            fun eligible(row: LinkAddress): Binding? {
                val ip = row.address as? Inet4Address ?: return null
                return if (privateAddress(ip) && row.prefixLength in 8..30) Binding(ip, row.prefixLength) else null
            }
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val active = manager?.activeNetwork
            val wifi = manager?.allNetworks.orEmpty().sortedBy { it != active }
            for (network in wifi) {
                val caps = manager?.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                manager.getLinkProperties(network)?.linkAddresses.orEmpty()
                    .firstNotNullOfOrNull(::eligible)?.let { return it }
            }
            // Some hotspot implementations do not expose a Network to the app. Accept only
            // conventional Wi-Fi/AP interfaces here, never arbitrary private cellular/VPN addresses.
            return NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual && isWifiInterface(it.name) }
                .flatMap { it.interfaceAddresses }
                .firstNotNullOfOrNull { row ->
                    val ip = row.address as? Inet4Address
                    val prefix = row.networkPrefixLength.toInt()
                    if (ip != null && privateAddress(ip) && prefix in 8..30) Binding(ip, prefix) else null
                }
        }

        private fun isWifiInterface(name: String): Boolean =
            Regex("(?:wlan|swlan|wifi|ap|softap)[0-9]+", RegexOption.IGNORE_CASE).matches(name)

        fun create(binding: Binding): CompanionLanTls {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!store.containsAlias(ALIAS)) {
                val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                val now = System.currentTimeMillis()
                generator.initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(X500Principal("CN=KeJiPad Companion LAN"))
                    .setCertificateNotBefore(java.util.Date(now - 86_400_000L))
                    .setCertificateNotAfter(java.util.Date(now + 10L * 365 * 86_400_000L))
                    .build())
                generator.generateKeyPair()
            }
            val entry = store.getEntry(ALIAS, null) as KeyStore.PrivateKeyEntry
            val cert = entry.certificate as X509Certificate
            cert.checkValidity()
            val ssl = SSLContext.getInstance("TLS").apply { init(arrayOf(Identity(entry.privateKey, cert)), null, null) }
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return CompanionLanTls(binding.address, binding.prefix, digest, ssl)
        }
    }
    private class Identity(private val key: PrivateKey, private val certificate: X509Certificate) : X509ExtendedKeyManager() {
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) : Array<String>? = null
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
            if (keyType == "EC" || keyType?.startsWith("EC_") == true) arrayOf(ALIAS) else null
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? =
            getServerAliases(keyType, issuers)?.firstOrNull()
        override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?): String? =
            getServerAliases(keyType, issuers)?.firstOrNull()
        override fun getCertificateChain(alias: String?): Array<X509Certificate>? = if (alias == ALIAS) arrayOf(certificate) else null
        override fun getPrivateKey(alias: String?): PrivateKey? = if (alias == ALIAS) key else null
    }
}
