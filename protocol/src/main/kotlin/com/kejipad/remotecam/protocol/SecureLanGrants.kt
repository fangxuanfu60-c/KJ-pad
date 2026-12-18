package com.kejipad.remotecam.protocol

import java.security.MessageDigest
import java.security.SecureRandom

class SecureLanGrant internal constructor(internal val token: String, internal val expiresAt: Long) {
    private val requests = linkedSetOf<String>()
    private val aliases = linkedMapOf<String, String>()
    @Synchronized internal fun owns(id: String): Boolean = id in requests
    @Synchronized internal fun createCapture(
        store: RemoteCaptureSessionStore, clientKey: String, requester: String, course: String, note: String
    ): Result<RemoteCaptureSession> {
        val key = clientKey.takeIf { it.length in 1..64 && it.all { ch -> ch.isLetterOrDigit() || ch in "-_" } }
        key?.let { aliases[it] }?.let(store::getSession)?.let { return Result.success(it) }
        val result = store.createAuthenticatedRequest(requester, course, note, "")
        result.onSuccess {
            if (requests.size >= 32) {
                val old = requests.first()
                requests.remove(old)
                aliases.entries.removeAll { entry -> entry.value == old }
            }
            requests.add(it.requestId)
            if (key != null) aliases[key] = it.requestId
        }
        return result
    }
}

class SecureLanGrants(private val clockNanos: () -> Long = System::nanoTime) {
    private val random = SecureRandom()
    private val grants = linkedMapOf<String, SecureLanGrant>()
    @Synchronized fun issueForBondedPeer(peerId: String): String {
        require(peerId.isNotBlank())
        val now = clockNanos()
        grants.entries.removeAll { now - it.value.expiresAt >= 0 }
        grants[peerId]?.let { return it.token }
        if (grants.size >= 8) grants.remove(grants.keys.first())
        val token = ByteArray(32).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        grants[peerId] = SecureLanGrant(token, now + 15L * 60L * 1_000_000_000L)
        return token
    }
    @Synchronized fun authorizeHeader(header: String): SecureLanGrant? {
        if (!header.startsWith("Bearer ") || header.length != 71) return null
        val bytes = header.substring(7).toByteArray(Charsets.US_ASCII)
        val now = clockNanos()
        return grants.values.firstOrNull {
            now - it.expiresAt < 0 && MessageDigest.isEqual(it.token.toByteArray(Charsets.US_ASCII), bytes)
        }
    }
    @Synchronized fun revokeAll() = grants.clear()
}
