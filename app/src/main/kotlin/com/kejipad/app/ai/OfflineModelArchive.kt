package com.kejipad.app.ai

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.security.MessageDigest

internal object OfflineModelArchive {
    const val MAINLAND_SENSEVOICE_URL = "http://124.221.70.20/models/sensevoice-int8.tar.bz2"
    const val MAINLAND_PUNCT_URL = "http://124.221.70.20/models/punct-ct-int8.tar.bz2"

    const val MAX_DOWNLOAD_BYTES = 384L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024
    private const val MAX_EXPANDED_BYTES = 1024L * 1024 * 1024
    private const val MAX_ENTRIES = 2048

    // Exact Sherpa upstream int8 assets. Keep these pinned for external HTTPS mirrors too.
    const val SENSEVOICE_SHA256 = "7d1efa2138a65b0b488df37f8b89e3d91a60676e416f515b952358d83dfd347e"
    const val PUNCT_SHA256 = "c0d5aa5f8eeb686032345e180bedf39319dc2e0556781c6264bcadba8328a6e1"

    // Independently taken from the exact upstream archive after its published SHA-256 matched.
    fun senseVoiceMirrorPins(): Map<String, String> = mapOf(
        "model.int8.onnx" to "c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51",
        "tokens.txt" to "f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc"
    )

    fun checkedUrl(value: String, pinnedHttpUrl: String? = null): HttpUrl {
        val url = value.toHttpUrlOrNull()
        val isPinnedMirror = pinnedHttpUrl in setOf(MAINLAND_SENSEVOICE_URL, MAINLAND_PUNCT_URL) && value == pinnedHttpUrl &&
            url?.host == "124.221.70.20" && url.port == 80 && url.encodedQuery == null && url.fragment == null
        require(url != null && (url.isHttps || isPinnedMirror) && url.username.isEmpty() && url.password.isEmpty()) {
            "模型下载地址须使用 HTTPS，或选择内置的固定镜像"
        }
        return url
    }

    fun checkedRedirect(initial: HttpUrl, current: HttpUrl, location: String): HttpUrl {
        require(initial.isHttps) { "内置模型镜像不允许重定向" }
        val next = checkedUrl(current.resolve(location)?.toString().orEmpty())
        val isSameOrigin = next.host == initial.host && next.port == initial.port
        val isOfficialReleaseCdn = initial.host == "github.com" && initial.port == 443 &&
            initial.encodedPath.startsWith("/k2-fsa/sherpa-onnx/releases/download/") &&
            next.port == 443 && next.host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com")
        require(isSameOrigin || isOfficialReleaseCdn) { "模型下载重定向到了不受信任的站点" }
        return next
    }

    fun verifyAndExtract(archive: File, destination: File, expectedSha256: String,
        repackedSenseVoicePins: Map<String, String>? = null, checkActive: () -> Unit = {}) {
        require(archive.length() in 1..MAX_DOWNLOAD_BYTES) { "模型压缩包大小无效" }
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        archive.inputStream().buffered().use { input ->
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        val wholeArchiveMatches = hash.equals(expectedSha256, ignoreCase = true)
        require(wholeArchiveMatches || repackedSenseVoicePins?.keys == setOf("model.int8.onnx", "tokens.txt")) {
            "模型校验失败：文件与指定版本不一致，请改用官方源"
        }
        check(!destination.exists() && destination.mkdirs()) { "无法创建模型临时目录" }
        val root = destination.canonicalFile
        if (!wholeArchiveMatches) {
            extractPinnedSenseVoice(archive, root, requireNotNull(repackedSenseVoicePins), checkActive)
            return
        }
        var expanded = 0L
        var entries = 0
        archive.inputStream().buffered().use { bytes ->
            BZip2CompressorInputStream(bytes).use { bzip ->
                TarArchiveInputStream(bzip).use { tar ->
                    while (true) {
                        checkActive()
                        val entry = tar.nextEntry ?: break
                        require(++entries <= MAX_ENTRIES && entry.isCheckSumOK &&
                            !entry.isSymbolicLink && !entry.isLink && !entry.isSparse &&
                            (entry.isDirectory || entry.isFile) && tar.canReadEntryData(entry)) {
                            "模型压缩包含不受支持的项目"
                        }
                        val name = entry.name.removePrefix("./").trimEnd('/')
                        if (name.isEmpty() && entry.isDirectory && entry.name in setOf(".", "./")) continue
                        require(name.isNotEmpty() && !name.startsWith('/') && '\\' !in name && ':' !in name &&
                            '\u0000' !in name && name.split('/').none { it == ".." || it == "." || it.isEmpty() }) {
                            "模型压缩包路径不安全"
                        }
                        val file = File(root, name).canonicalFile
                        require(file.path.startsWith(root.path + File.separator)) { "模型压缩包路径不安全" }
                        if (entry.isDirectory) {
                            require(entry.size == 0L && (file.isDirectory || file.mkdirs())) { "模型包目录无效" }
                            continue
                        }
                        val length = entry.size
                        require(length in 0..MAX_ENTRY_BYTES && expanded <= MAX_EXPANDED_BYTES - length && !file.exists()) {
                            "模型解压大小超限或文件重复"
                        }
                        expanded += length
                        val parent = requireNotNull(file.parentFile)
                        check(parent.isDirectory || parent.mkdirs()) { "无法创建模型子目录" }
                        file.outputStream().use { output ->
                            var read = 0L
                            while (read < length) {
                                checkActive()
                                val count = tar.read(buffer, 0, minOf(buffer.size.toLong(), length - read).toInt())
                                check(count > 0) { "模型压缩包不完整" }
                                output.write(buffer, 0, count)
                                read += count
                            }
                        }
                    }
                }
            }
        }
        check(entries > 0) { "模型压缩包为空" }
    }

    /** Narrow reader for the re-packed HTTP mirror: no GNU/PAX extension, no special entries,
     * no extra files written. The installed model and vocabulary must each match upstream bytes. */
    private fun extractPinnedSenseVoice(
        archive: File,
        root: File,
        pins: Map<String, String>,
        checkActive: () -> Unit
    ) {
        val seen = mutableSetOf<String>()
        var commonParent: String? = null
        var expanded = 0L
        var entries = 0
        val header = ByteArray(512)
        val buffer = ByteArray(64 * 1024)
        archive.inputStream().buffered().use { source ->
            java.io.DataInputStream(BZip2CompressorInputStream(source)).use { stream ->
                while (true) {
                    checkActive()
                    stream.readFully(header)
                    if (header.all { it == 0.toByte() }) {
                        stream.readFully(header)
                        require(header.all { it == 0.toByte() }) { "镜像压缩包结束标志无效" }
                        break
                    }
                    val type = header[156].toInt()
                    require(++entries <= MAX_ENTRIES && type in setOf(0, '0'.code, '5'.code)) {
                        "镜像压缩包含不受支持的项目，请换用 GitHub"
                    }
                    val meta = org.apache.commons.compress.archivers.tar.TarArchiveEntry(header)
                    require(meta.isCheckSumOK) { "镜像压缩包头校验失败" }
                    val name = meta.name.removePrefix("./").trimEnd('/')
                    if (type == '5'.code && name.isEmpty() && meta.name in setOf(".", "./")) {
                        require(meta.size == 0L) { "镜像目录项目无效" }
                        continue
                    }
                    require(name.isNotEmpty() && !name.startsWith('/') && '\\' !in name && ':' !in name &&
                        '\u0000' !in name && name.split('/').none { it == ".." || it == "." || it.isEmpty() }) {
                        "镜像压缩包路径不安全"
                    }
                    val length = meta.size
                    require(length in 0..MAX_ENTRY_BYTES && expanded <= MAX_EXPANDED_BYTES - length) { "镜像解压大小超限" }
                    expanded += length
                    if (type == '5'.code) {
                        require(length == 0L) { "镜像目录项目无效" }
                        continue
                    }
                    val basename = name.substringAfterLast('/')
                    val pin = pins[basename]
                    val file = if (pin == null) null else {
                        require(seen.add(basename)) { "镜像模型文件重复" }
                        val parent = name.substringBeforeLast('/', "")
                        if (commonParent == null) commonParent = parent
                        require(commonParent == parent) { "镜像模型与词表不在同一目录" }
                        File(root, basename)
                    }
                    if (file == null) {
                        consumeTarBytes(stream, buffer, length, checkActive) { _, _ -> }
                    } else {
                        val digest = MessageDigest.getInstance("SHA-256")
                        file.outputStream().use { out ->
                            consumeTarBytes(stream, buffer, length, checkActive) { bytes, n ->
                                digest.update(bytes, 0, n)
                                out.write(bytes, 0, n)
                            }
                        }
                        require(digest.digest().joinToString("") { "%02x".format(it) }.equals(pin, ignoreCase = true)) {
                            "镜像里的模型或词表与官方版本不一致，请换用 GitHub"
                        }
                    }
                    val padding = (512 - length % 512) % 512
                    if (padding > 0) stream.readFully(buffer, 0, padding.toInt())
                }
            }
        }
        require(seen == pins.keys) { "镜像缺少官方模型或词表，请换用 GitHub" }
    }

    private fun consumeTarBytes(
        stream: java.io.DataInputStream,
        buffer: ByteArray,
        length: Long,
        checkActive: () -> Unit,
        write: (ByteArray, Int) -> Unit
    ) {
        var remaining = length
        while (remaining > 0) {
            checkActive()
            val count = minOf(remaining, buffer.size.toLong()).toInt()
            stream.readFully(buffer, 0, count)
            write(buffer, count)
            remaining -= count
        }
    }
}
