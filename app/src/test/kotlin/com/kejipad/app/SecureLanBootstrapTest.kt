package com.kejipad.app

import com.kejipad.app.remotecam.SecureLanBootstrap
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class SecureLanBootstrapTest {
    private val certBytes = "synthetic paired device identity".toByteArray()
    private val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        .joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun bootstrap(host: String = "192.168.10.5", version: Int = 1, token: String = "c".repeat(64)) =
        JSONObject().put("version", version).put("host", host).put("port", 9443)
            .put("certificateSha256", digest).put("token", token)

    @Test fun acceptsOnlyCanonicalPrivateAddressesAndTheNewPairingFormat() {
        for (host in listOf("10.1.1.1", "172.16.1.1", "172.31.1.1", "192.168.0.1")) {
            assertNotNull(SecureLanBootstrap.fromBondedBluetooth(bootstrap(host)))
        }
        for (host in listOf("172.32.1.1", "127.0.0.1", "192.168.03.5", "example.invalid", "::1", "169.254.1.1")) {
            assertNull(SecureLanBootstrap.fromBondedBluetooth(bootstrap(host)))
        }
        assertNull(SecureLanBootstrap.fromBondedBluetooth(null))
        assertNull(SecureLanBootstrap.fromBondedBluetooth(bootstrap(version = 0)))
        assertNull(SecureLanBootstrap.fromBondedBluetooth(bootstrap(token = "1234")))
    }

    @Test fun pairingPinsIdentityAndNeverAddsTheSecretToTheUrl() {
        val p = requireNotNull(SecureLanBootstrap.fromBondedBluetooth(bootstrap()))
        assertTrue(p.matchesPeer("192.168.10.5", certBytes))
        assertFalse(p.matchesPeer("192.168.10.6", certBytes))
        assertFalse(p.matchesPeer("192.168.10.5", "different synthetic identity".toByteArray()))
        val request = p.url("/capture/status", "synthetic-request")
        assertTrue(request.isHttps)
        assertEquals("synthetic-request", request.queryParameter("requestId"))
        assertFalse(request.toString().contains(p.authorizationHeader().substringAfter(' ')))
        assertFalse(p.client().followRedirects)
        assertFalse(p.client().followSslRedirects)
    }
}
