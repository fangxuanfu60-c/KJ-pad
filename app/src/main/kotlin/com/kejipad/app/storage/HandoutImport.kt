package com.kejipad.app.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.nio.file.Files

internal object HandoutImport {
    val types = mapOf(
        "pdf" to "application/pdf", "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "txt" to "text/plain", "md" to "text/markdown", "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg", "png" to "image/png"
    )

    fun copy(context: Context, uri: Uri, semester: String, course: String) {
        require(uri.scheme == "content")
        val resolver = context.contentResolver
        val title = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: error("缺少文件名")
        val directory = CourseStorageManager.getCourseDir(context, semester, course)
        val file = resolver.openInputStream(uri)?.use { store(it, directory, title) } ?: error("无法读取")
        CourseStorageManager.rememberFileImport(context, file)
    }

    // Stage next to the course folder; the library never lists a partial copy.
    internal fun store(input: InputStream, directory: File, title: String): File {
        val suffix = title.substringAfterLast('.', "").lowercase()
        require(suffix in types) { "不支持的文件类型" }
        val base = CourseStorageManager.sanitizeSegment(title.substringBeforeLast('.'), "课件")
        val temp = File.createTempFile("import-", ".part", directory.parentFile)
        try {
            temp.outputStream().buffered().use { out ->
                val buffer = ByteArray(65536)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= 100L * 1024 * 1024) { "文件超过 100 MB" }
                    out.write(buffer, 0, n)
                }
                require(total > 0) { "空文件" }
            }
            var file = File(directory, "$base.$suffix")
            var index = 2
            while (file.exists()) file = File(directory, "$base (${index++}).$suffix")
            Files.move(temp.toPath(), file.toPath())
            return file
        } finally {
            temp.delete()
        }
    }

    fun open(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, types[file.extension.lowercase()] ?: CourseStorageManager.guessMimeType(file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}
