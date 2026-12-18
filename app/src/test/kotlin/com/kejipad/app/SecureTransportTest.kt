package com.kejipad.app

import com.kejipad.app.ai.AiHttpSupport
import com.kejipad.app.ai.DashScopeRealtimeAsrStream
import com.kejipad.app.edu.EduTlsTrustManager
import com.kejipad.app.security.SecureTransport
import okhttp3.OkHttpClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSession

class SecureTransportTest {
    @Test
    fun onlyAcceptsCleanHttpsAndExactHostPort() {
        val source = SecureTransport.parseHttps("https://portal.example.invalid/login")
        assertNotNull(source)
        assertTrue(SecureTransport.sameHttpsOrigin(source, SecureTransport.parseHttps("https://portal.example.invalid:443/courses")))
        assertFalse(SecureTransport.sameHttpsOrigin(source, SecureTransport.parseHttps("https://sso.portal.example.invalid/courses")))
        assertFalse(SecureTransport.sameHttpsOrigin(source, SecureTransport.parseHttps("https://portal.example.invalid:8443/courses")))
        assertNull(SecureTransport.parseHttps(null))
        assertNull(SecureTransport.parseHttps("http://portal.example.invalid"))
        assertNull(SecureTransport.parseHttps("https://placeholder@portal.example.invalid"))
    }

    @Test
    fun educationAndAiUseDefaultVerifierNoCleartextNoRedirects() {
        val endpoint = "https://portal.example.invalid/jsxsd/"
        val standard = OkHttpClient().hostnameVerifier
        val session = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SSLSession::class.java)) { _, method, _ ->
            if (method.name == "getPeerCertificates") throw SSLPeerUnverifiedException("No verified peer")
            if (method.name == "getPeerHost") "portal.example.invalid" else null
        } as SSLSession
        for (client in listOf(EduTlsTrustManager.buildScopedClient(endpoint, endpoint), AiHttpSupport.client)) {
            assertFalse(client.followRedirects)
            assertFalse(client.followSslRedirects)
            assertTrue(client.connectionSpecs.all { it.isTls })
            assertSame(standard, client.hostnameVerifier)
            assertFalse(client.hostnameVerifier.verify("portal.example.invalid", session))
        }
    }

    @Test
    fun realtimeNeverProducesAnUnencryptedSocket() {
        assertTrue(runCatching { DashScopeRealtimeAsrStream.resolveRealtimeWsUrl("http://asr.example.invalid") }.isFailure)
        assertTrue(runCatching { DashScopeRealtimeAsrStream.resolveRealtimeWsUrl("") }.isFailure)
        assertTrue(DashScopeRealtimeAsrStream.resolveRealtimeWsUrl("https://asr.example.invalid").startsWith("wss://"))
    }
}
