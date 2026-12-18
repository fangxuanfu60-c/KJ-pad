package com.kejipad.remotecam.protocol

import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class RemoteCaptureSession(
    val requestId: String,
    val requesterName: String,
    val courseName: String,
    val note: String,
    val state: RemoteCaptureState,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val imageFile: File? = null,
    val takenWallMillis: Long = 0L,
    val errorMessage: String = ""
) {
    val imageSizeBytes: Long
        get() = imageFile?.takeIf { it.exists() }?.length() ?: 0L
}

/**
 * Thread-safe capture authorization & artifact store hosted on the phone companion.
 * Every capture request strictly starts in [RemoteCaptureState.PENDING_CONFIRM] and cannot
 * transition to [RemoteCaptureState.CAPTURING] without explicit phone-side user approval.
 */
class RemoteCaptureSessionStore(
    private val pinProvider: () -> String,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val ttlMillis: Long = RemoteCameraProtocol.DEFAULT_REQUEST_TTL_MS,
    private val onIncomingRequest: (RemoteCaptureSession) -> Unit = {},
    private val onSessionChanged: (RemoteCaptureSession?) -> Unit = {}
) {
    @Volatile var phoneLocked: () -> Boolean = { false }
    @Volatile var notificationsAvailable: () -> Boolean = { true }
    private val lock = Any()
    private val sessions = LinkedHashMap<String, RemoteCaptureSession>()
    private var activeRequestId: String? = null
    private var failedPinAttempts = 0
    private var pinLockedUntilMillis = 0L

    fun verifyPin(candidatePin: String): Boolean {
        val expected = pinProvider().trim()
        val actual = candidatePin.trim()
        synchronized(lock) {
            val now = clockMillis()
            if (pinLockedUntilMillis > now) {
                return false
            }
            if (expected.isEmpty() || actual.isEmpty()) {
                return false
            }
            val ok = MessageDigest.isEqual(
                expected.toByteArray(Charsets.UTF_8),
                actual.toByteArray(Charsets.UTF_8)
            )
            if (ok) {
                failedPinAttempts = 0
                pinLockedUntilMillis = 0L
            } else {
                failedPinAttempts++
                if (failedPinAttempts >= MAX_PIN_ATTEMPTS) {
                    pinLockedUntilMillis = now + PIN_LOCK_DURATION_MS
                    failedPinAttempts = 0
                }
            }
            return ok
        }
    }

    fun remainingPinLockSeconds(): Long = synchronized(lock) {
        val rem = pinLockedUntilMillis - clockMillis()
        if (rem > 0L) (rem + 999L) / 1000L else 0L
    }

    fun createRequest(
        pin: String,
        requesterName: String,
        courseName: String,
        note: String,
        requestedId: String = ""
    ): Result<RemoteCaptureSession> {
        if (!verifyPin(pin)) {
            val lockSec = remainingPinLockSeconds()
            val msg = if (lockSec > 0L) "配对码错误次数过多，请 ${lockSec} 秒后再试" else "配对码不正确"
            return Result.failure(SecurityException(msg))
        }
        return createAuthenticatedRequest(requesterName, courseName, note, requestedId)
    }

    internal fun createAuthenticatedRequest(
        requesterName: String, courseName: String, note: String, requestedId: String
    ): Result<RemoteCaptureSession> {
        val created: RemoteCaptureSession
        synchronized(lock) {
            pruneExpiredLocked()
            val now = clockMillis()
            val prevId = activeRequestId
            if (prevId != null) {
                val prev = sessions[prevId]
                if (prev != null && (prev.state == RemoteCaptureState.PENDING_CONFIRM || prev.state == RemoteCaptureState.CAPTURING)) {
                    deleteTempFileQuietly(prev.imageFile)
                    sessions[prevId] = prev.copy(
                        state = RemoteCaptureState.CANCELLED,
                        updatedAtMillis = now,
                        imageFile = null,
                        errorMessage = "被新的拍照请求替代"
                    )
                }
            }
            val safeId = requestedId.trim().take(64).ifBlank { "cap_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
            created = RemoteCaptureSession(
                requestId = safeId,
                requesterName = requesterName.trim().ifBlank { "KeJiPad 平板" },
                courseName = courseName.trim().ifBlank { "课堂板书" },
                note = note.trim(),
                state = RemoteCaptureState.PENDING_CONFIRM,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            sessions[safeId] = created
            activeRequestId = safeId
        }
        onIncomingRequest(created)
        val latest = getSession(created.requestId) ?: created
        onSessionChanged(latest)
        return Result.success(latest)
    }

    fun getSession(requestId: String): RemoteCaptureSession? {
        val updated: RemoteCaptureSession?
        var expiredChanged = false
        synchronized(lock) {
            expiredChanged = pruneExpiredLocked()
            updated = sessions[requestId]
        }
        if (expiredChanged) {
            onSessionChanged(currentActiveSession())
        }
        return updated
    }

    fun currentActiveSession(): RemoteCaptureSession? {
        synchronized(lock) {
            pruneExpiredLocked()
            return activeRequestId?.let { sessions[it] }
        }
    }

    fun approveRequest(requestId: String): RemoteCaptureSession? {
        val updated: RemoteCaptureSession?
        synchronized(lock) {
            pruneExpiredLocked()
            val cur = sessions[requestId] ?: return null
            if (cur.state != RemoteCaptureState.PENDING_CONFIRM) return cur
            updated = cur.copy(
                state = RemoteCaptureState.CAPTURING,
                updatedAtMillis = clockMillis()
            )
            sessions[requestId] = updated
        }
        onSessionChanged(updated)
        return updated
    }

    fun rejectRequest(requestId: String, reason: String = "手机端已拒绝本次拍照请求"): RemoteCaptureSession? {
        val updated: RemoteCaptureSession?
        synchronized(lock) {
            val cur = sessions[requestId] ?: return null
            deleteTempFileQuietly(cur.imageFile)
            updated = cur.copy(
                state = RemoteCaptureState.REJECTED,
                updatedAtMillis = clockMillis(),
                imageFile = null,
                errorMessage = reason
            )
            sessions[requestId] = updated
        }
        onSessionChanged(updated)
        return updated
    }

    fun completeWithImageFile(requestId: String, imageFile: File, takenWallMillis: Long): RemoteCaptureSession? {
        val updated: RemoteCaptureSession?
        synchronized(lock) {
            pruneExpiredLocked()
            val cur = sessions[requestId]
            if (cur == null || cur.state != RemoteCaptureState.CAPTURING || activeRequestId != requestId) {
                if (cur?.imageFile != imageFile) deleteTempFileQuietly(imageFile)
                return null
            }
            updated = cur.copy(
                state = RemoteCaptureState.READY,
                updatedAtMillis = clockMillis(),
                imageFile = imageFile,
                takenWallMillis = takenWallMillis,
                errorMessage = ""
            )
            sessions[requestId] = updated
        }
        onSessionChanged(updated)
        return updated
    }

    fun failRequest(requestId: String, errorMessage: String): RemoteCaptureSession? {
        val updated: RemoteCaptureSession?
        synchronized(lock) {
            pruneExpiredLocked()
            val cur = sessions[requestId] ?: return null
            if (cur.state != RemoteCaptureState.CAPTURING && cur.state != RemoteCaptureState.PENDING_CONFIRM) return cur
            deleteTempFileQuietly(cur.imageFile)
            updated = cur.copy(
                state = RemoteCaptureState.FAILED,
                updatedAtMillis = clockMillis(),
                imageFile = null,
                errorMessage = errorMessage.ifBlank { "手机端拍照失败" }
            )
            sessions[requestId] = updated
        }
        onSessionChanged(updated)
        return updated
    }

    fun cancelFromClient(requestId: String, pin: String): Result<RemoteCaptureSession?> {
        if (!verifyPin(pin)) return Result.failure(SecurityException("配对码不正确"))
        return cancelAuthenticatedRequest(requestId)
    }

    internal fun cancelAuthenticatedRequest(requestId: String): Result<RemoteCaptureSession?> {
        val updated: RemoteCaptureSession?
        synchronized(lock) {
            val cur = sessions[requestId] ?: return Result.success(null)
            deleteTempFileQuietly(cur.imageFile)
            updated = cur.copy(
                state = RemoteCaptureState.CANCELLED,
                updatedAtMillis = clockMillis(),
                imageFile = null,
                errorMessage = "平板端已取消请求"
            )
            sessions[requestId] = updated
        }
        onSessionChanged(updated)
        return Result.success(updated)
    }

    fun acknowledgeImageReceived(requestId: String, pin: String): Result<Boolean> {
        if (!verifyPin(pin)) return Result.failure(SecurityException("配对码不正确"))
        return acknowledgeAuthenticatedRequest(requestId)
    }

    internal fun acknowledgeAuthenticatedRequest(requestId: String): Result<Boolean> {
        val changed: Boolean
        synchronized(lock) {
            val cur = sessions[requestId]
            if (cur != null) {
                deleteTempFileQuietly(cur.imageFile)
                sessions[requestId] = cur.copy(imageFile = null, updatedAtMillis = clockMillis())
                if (activeRequestId == requestId) activeRequestId = null
                changed = true
            } else {
                changed = false
            }
        }
        if (changed) onSessionChanged(currentActiveSession())
        return Result.success(changed)
    }

    fun clearAll() {
        synchronized(lock) {
            sessions.values.forEach { deleteTempFileQuietly(it.imageFile) }
            sessions.clear()
            activeRequestId = null
        }
        onSessionChanged(null)
    }

    private fun pruneExpiredLocked(): Boolean {
        val now = clockMillis()
        var changed = false
        val iter = sessions.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val s = entry.value
            val isStale = (now - s.updatedAtMillis) > ttlMillis
            if (!isStale) continue
            if (s.state == RemoteCaptureState.PENDING_CONFIRM || s.state == RemoteCaptureState.CAPTURING || s.state == RemoteCaptureState.READY) {
                deleteTempFileQuietly(s.imageFile)
                entry.setValue(
                    s.copy(
                        state = RemoteCaptureState.EXPIRED,
                        updatedAtMillis = now,
                        imageFile = null,
                        errorMessage = "拍照请求已超时"
                    )
                )
                changed = true
            } else if ((now - s.updatedAtMillis) > ttlMillis * 2) {
                deleteTempFileQuietly(s.imageFile)
                iter.remove()
                if (activeRequestId == entry.key) activeRequestId = null
                changed = true
            }
        }
        return changed
    }

    private fun deleteTempFileQuietly(file: File?) {
        if (file == null) return
        runCatching { if (file.exists()) file.delete() }
    }

    companion object {
        const val MAX_PIN_ATTEMPTS = 5
        const val PIN_LOCK_DURATION_MS = 60_000L
    }
}
