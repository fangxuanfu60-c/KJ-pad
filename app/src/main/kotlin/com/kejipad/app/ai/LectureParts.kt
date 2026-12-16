package com.kejipad.app.ai

import java.io.File
import java.security.MessageDigest

internal fun lectureParts(text: String, limit: Int = 14000): List<String> {
    if (text.length <= limit) return listOf(text)
    val parts = mutableListOf<String>()
    var start = 0
    while (text.length - start > limit) {
        val end = start + limit
        val boundary = text.lastIndexOfAny(charArrayOf('\n','。','！','？'),end-1)
        val cut = when {
            boundary >= start + limit * 2 / 3 -> boundary + 1
            text[end-1].isHighSurrogate() -> end-1
            else -> end
        }
        parts.add(text.substring(start,cut))
        start = cut
    }
    if (text.length-start < 512) parts[parts.lastIndex] += text.substring(start)
    else parts.add(text.substring(start))
    return parts
}

internal class LectureParts(private val dir: File) {
    fun loadOrGenerate(system: String, user: String, model: String, acceptEmpty: Boolean = false, generate: () -> String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (field in listOf(system, user, model)) {
            digest.update(field.toByteArray())
            digest.update(0.toByte())
        }
        val key = java.math.BigInteger(1,digest.digest()).toString(16)
        dir.mkdirs()
        val file = File(dir,key)
        if (file.isFile && System.currentTimeMillis()-file.lastModified() in 0L..604800000L)
            file.readText().takeIf { it.isNotBlank() }?.let { return it }
        val text = generate()
        if (text.isBlank() && acceptEmpty) return ""
        check(text.isNotBlank()) { "模型输出不完整" }
        val tmp = File.createTempFile("part", ".tmp", dir)
        try {
            tmp.writeText(text)
            check(tmp.renameTo(file)) { "无法保存分段" }
        } finally { tmp.delete() }
        return text
    }
}

internal fun assembleLecture(parts: List<String>): String {
    if (parts.size == 1) return parts.single()
    val blocks = parts.map { com.kejipad.app.model.splitAffairs(it) }
    val affairs = blocks.map { it.second }.filter { it.isNotBlank() }.distinct()
    return blocks.mapIndexed { i, block ->
        "## 第 ${i+1} 部分\n\n" + block.first.trim().replace(Regex("(?m)^# "), "### ")
    }.joinToString("\n\n") + if (affairs.isEmpty()) "" else
        "\n\n<!-- CLASS_AFFAIRS_START -->\n" + affairs.joinToString("\n\n") + "\n<!-- CLASS_AFFAIRS_END -->"
}

internal fun audioFingerprint(audio: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    audio.inputStream().buffered().use { input ->
        val bytes = ByteArray(65536)
        while (true) {
            val n = input.read(bytes)
            if (n < 0) break
            digest.update(bytes,0,n)
        }
    }
    return java.math.BigInteger(1,digest.digest()).toString(16)
}
