package com.kejipad.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.kejipad.app.model.AppSettings
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal object CredentialSlots {
    private fun profile(target: String, id: String, field: String) =
        "profile:${target.length}:$target:${id.length}:$id:$field"

    fun of(s: AppSettings): Map<String, String> = buildMap {
        put("chat", s.deepseekApiKey)
        put("vision", s.visionApiKey)
        put("search", s.tavilyApiKey)
        put("asr-key", s.asrApiKey)
        put("asr-secret", s.asrApiSecret)
        put("camera-pin", s.remoteCameraPin)
        s.savedModelProfiles.forEach {
            check(!containsKey(profile(it.targetType, it.id, "key"))) { "Duplicate model profile identity" }
            put(profile(it.targetType, it.id, "key"), it.apiKey)
            put(profile(it.targetType, it.id, "secret"), it.apiSecret)
        }
    }.filterValues { it.isNotBlank() }

    // A vault write can advance before SQLite/JSON metadata reaches disk. Match the entire
    // endpoint/config generation, never a feature's unqualified key.
    private fun prefix(s: AppSettings): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        fun field(value: String) {
            val raw = value.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(raw.size).array())
            digest.update(raw)
        }
        listOf(s.deepseekBaseUrl.trim(), s.visionBaseUrl.trim(), s.asrBaseUrl.trim(),
            s.asrAppId, s.asrProvider, s.asrEngineMode, s.liveAsrMode, "https://api.tavily.com",
            s.remoteCameraMode, s.remoteCameraHost.trim(), s.remoteCameraPort.toString(),
            s.remoteCameraBtAddress.trim()).forEach(::field)
        s.savedModelProfiles.sortedWith(compareBy({ it.targetType }, { it.id })).forEach {
            listOf(it.targetType, it.id, it.baseUrl.trim(), it.appId, it.liveAsrMode).forEach(::field)
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } + ":"
    }

    fun bind(existing: Map<String, String>, settings: AppSettings): Map<String, String> {
        val scope = prefix(settings)
        return existing.filterKeys { !it.startsWith(scope) } +
            of(settings).mapKeys { scope + it.key } + (scope + "_scope" to "1")
    }

    fun forConfig(encrypted: Map<String, String>, settings: AppSettings): Map<String, String> {
        val scope = prefix(settings)
        check(encrypted[scope + "_scope"] == "1") { "Credential settings generation unavailable" }
        return encrypted.filterKeys { it.startsWith(scope) && it != scope + "_scope" }
            .mapKeys { it.key.removePrefix(scope) }
    }

    fun apply(s: AppSettings, values: Map<String, String>): AppSettings = s.copy(
        deepseekApiKey = values["chat"].orEmpty(), visionApiKey = values["vision"].orEmpty(),
        tavilyApiKey = values["search"].orEmpty(), asrApiKey = values["asr-key"].orEmpty(),
        asrApiSecret = values["asr-secret"].orEmpty(), remoteCameraPin = values["camera-pin"].orEmpty(),
        savedModelProfiles = s.savedModelProfiles.map {
            it.copy(
                apiKey = values[profile(it.targetType, it.id, "key")].orEmpty(),
                apiSecret = values[profile(it.targetType, it.id, "secret")].orEmpty()
            )
        }
    )
}

internal data class CredentialLoadPlan(
    val active: Map<String, String>,
    val needsVerifiedWrite: Boolean
)

internal fun credentialLoadPlan(
    legacy: Map<String, String>, encrypted: Map<String, String>?, required: Boolean
): CredentialLoadPlan {
    check(encrypted != null || !required) { "Required credential vault missing" }
    return if (encrypted != null) CredentialLoadPlan(encrypted, false)
    else CredentialLoadPlan(legacy, legacy.isNotEmpty())
}

internal class CredentialVault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "model_credentials_v1"))
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null)
        if (existing is SecretKey) return existing
        check(existing == null && create) { "Credential key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }

    fun load(): Map<String, String>? {
        val data = try {
            file.openRead().use { stream ->
                val result = stream.readNBytesCompat()
                check(result.size <= LIMIT)
                result
            }
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) throw error
            return null
        }
        check(data.size >= 29 && data[0] == 1.toByte()) { "Credential vault format invalid" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, data, 1, 12))
        cipher.updateAAD(AAD)
        val json = JSONObject(cipher.doFinal(data, 13, data.size - 13).toString(Charsets.UTF_8))
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun saveVerified(values: Map<String, String>, existing: Map<String, String>?) {
        if (existing == values || existing == null && values.isEmpty()) return
        val payload = JSONObject(values).toString().toByteArray(Charsets.UTF_8)
        check(payload.size <= LIMIT - 29) { "Credential vault capacity exceeded" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(create = existing == null))
        check(cipher.iv.size == 12)
        cipher.updateAAD(AAD)
        val ciphertext = cipher.doFinal(payload)
        val output = file.startWrite()
        try {
            output.write(1)
            output.write(cipher.iv)
            output.write(ciphertext)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
        check(load() == values) { "Credential vault write could not be verified" }
    }

    private fun java.io.InputStream.readNBytesCompat(): ByteArray {
        val sink = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (sink.size() <= LIMIT) {
            val n = read(buffer)
            if (n < 0) break
            sink.write(buffer, 0, n)
        }
        return sink.toByteArray()
    }

    private companion object {
        const val ALIAS = "kejipad.model_credentials.v1"
        const val LIMIT = 512 * 1024
        val AAD = "KeJiPad credential vault v1".toByteArray(Charsets.US_ASCII)
    }
}
