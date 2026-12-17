package com.kejipad.app.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.kejipad.app.model.StoredFileItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object CourseStorageManager {

    private const val ROOT_FOLDER = "课记Pad"

    fun sanitizeSegment(raw: String, fallback: String = "未命名"): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F]+"), "_")
            .trim('_', ' ', '.')
            .take(48)
            .trim('_', ' ', '.')
        return cleaned.ifBlank { fallback }
    }

    fun getRootDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, ROOT_FOLDER).apply { mkdirs() }
    }

    fun getCourseDir(context: Context, semesterName: String, courseName: String): File {
        val semDir = File(getRootDir(context), sanitizeSegment(semesterName, "默认学期"))
        return File(semDir, sanitizeSegment(courseName, "未分类课程")).apply { mkdirs() }
    }

    fun createRecordingFile(
        context: Context,
        semesterName: String,
        courseName: String,
        week: Int
    ): File {
        val dir = getCourseDir(context, semesterName, courseName)
        val safeCourse = sanitizeSegment(courseName, "课堂")
        val stamp = SimpleDateFormat("MMdd_HHmm", Locale.getDefault()).format(Date())
        var candidate = File(dir, "${safeCourse}_第${week}周课程录音_${stamp}.m4a")
        var idx = 2
        while (candidate.exists()) {
            candidate = File(dir, "${safeCourse}_第${week}周课程录音_${stamp}_$idx.m4a")
            idx++
        }
        return candidate
    }

    fun createExportFile(
        context: Context,
        semesterName: String,
        courseName: String,
        baseTitle: String,
        ext: String
    ): File {
        val dir = getCourseDir(context, semesterName, courseName)
        val safeTitle = sanitizeSegment(baseTitle, "课堂笔记")
        val cleanExt = ext.trimStart('.')
        var suffix = 0
        while (true) {
            val stem = if (suffix == 0) safeTitle else "$safeTitle ($suffix)"
            val file = File(dir,"$stem.$cleanExt")
            if (file.createNewFile()) return file
            suffix++
        }
    }

    fun publishExport(context: Context, sourceFile: File, semesterName: String, courseName: String, mimeType: String) {
        if (!syncToPublicDocuments(context,sourceFile,semesterName,courseName,mimeType))
            throw java.io.IOException("无法写入公共文档，应用内文件库仍保留 ${sourceFile.name}")
    }

    fun syncToPublicDocuments(
        context: Context,
        sourceFile: File,
        semesterName: String,
        courseName: String,
        mimeType: String
    ): Boolean {
        if (!sourceFile.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val safeSem = sanitizeSegment(semesterName, "默认学期")
            val safeCourse = sanitizeSegment(courseName, "未分类课程")
            val relPath = "${Environment.DIRECTORY_DOCUMENTS}/$ROOT_FOLDER/$safeSem/$safeCourse"
            val resolver = context.contentResolver
            val collection = MediaStore.Files.getContentUri("external")

            // Insert a fresh pending item. Never truncate the last published copy.
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: return@runCatching false
            try {
                val out = resolver.openOutputStream(uri)
                    ?: error("无法打开 MediaStore 输出流")
                out.use { o ->
                    sourceFile.inputStream().use { inp -> inp.copyTo(o) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                check(resolver.update(uri, values, null, null) > 0)
                true
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }.getOrDefault(false)
    }

    fun scanAllFiles(
        context: Context,
        linkedNoteMap: Map<String, String>
    ): List<StoredFileItem> {
        val root = getRootDir(context)
        val items = mutableListOf<StoredFileItem>()
        val importDates = fileDates(context).all

        // 扫描层级目录：课记Pad / {学期} / {课程} / 文件
        root.listFiles()?.filter { it.name != LIBRARY_TRASH_FOLDER && it.isDirectory && !java.nio.file.Files.isSymbolicLink(it.toPath()) }?.forEach { semDir ->
            semDir.listFiles()?.filter { it.isDirectory && !java.nio.file.Files.isSymbolicLink(it.toPath()) }?.forEach { courseDir ->
                courseDir.listFiles()?.filter { it.isFile && !java.nio.file.Files.isSymbolicLink(it.toPath()) }?.forEach { f ->
                    val ext = f.extension.lowercase()
                    if (ext == "kjframes" || ext == "partial") return@forEach
                    val isAudio = ext in setOf("m4a", "mp3", "wav", "aac", "ogg")
                    items.add(
                        StoredFileItem(
                            file = f,
                            semesterName = semDir.name,
                            courseName = courseDir.name,
                            sizeBytes = f.length(),
                            lastModified = f.lastModified(),
                            isAudio = isAudio,
                            linkedNoteId = linkedNoteMap[f.absolutePath],
                            importedAtMillis = importDates[f.absolutePath] as? Long
                        )
                    )
                }
            }
        }

        // 兼容扫描旧版 filesDir/recordings 下的历史录音
        val legacyDir = File(context.filesDir, "recordings")
        if (legacyDir.exists()) {
            legacyDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                items.add(
                    StoredFileItem(
                        file = f,
                        semesterName = "历史录音",
                        courseName = "未归档",
                        sizeBytes = f.length(),
                        lastModified = f.lastModified(),
                        isAudio = true,
                        linkedNoteId = linkedNoteMap[f.absolutePath]
                    )
                )
            }
        }

        return items.sortedByDescending { it.lastModified }
    }

    fun getCourseAttachmentsDir(context: Context, semesterName: String, courseName: String): File {
        return File(getCourseDir(context, semesterName, courseName), "attachments").apply { mkdirs() }
    }

    data class SavedSlideResult(
        val file: File,
        val wallTakenMillis: Long,
        val timeSourceTag: String
    )

    fun readImageTakenMetadata(context: Context, sourceUri: Uri): Pair<Long, String> {
        val exifPatterns = listOf("yyyy:MM:dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                val exif = ExifInterface(inp)
                val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!rawDate.isNullOrBlank()) {
                    for (pat in exifPatterns) {
                        val ms = runCatching {
                            SimpleDateFormat(pat, Locale.US).apply { isLenient = false }.parse(rawDate.trim())?.time
                        }.getOrNull()
                        if (ms != null && ms > 1_450_000_000_000L) {
                            return ms to "EXIF"
                        }
                    }
                }
            }
        }
        runCatching {
            context.contentResolver.query(
                sourceUri,
                arrayOf(MediaStore.Images.Media.DATE_TAKEN),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                    if (idx >= 0) {
                        val ms = cursor.getLong(idx)
                        if (ms > 1_450_000_000_000L) {
                            return ms to "相册时间"
                        }
                    }
                }
            }
        }
        return 0L to ""
    }

    /**
     * 将用户选择的课件/板书截图智能压缩（最长边 ≤ 1600px，JPEG 84%）存入课程私有附件目录，
     * 并在压缩重编码前读取原始 EXIF / 媒体库拍摄时间，避免时间戳被压缩过程抹除。
     */
    fun saveAttachmentImage(
        context: Context,
        sourceUri: Uri,
        semesterName: String,
        courseName: String
    ): Result<File> = saveAttachmentImageAndMeta(context, sourceUri, semesterName, courseName).map { it.file }

    fun saveAttachmentImageAndMeta(
        context: Context,
        sourceUri: Uri,
        semesterName: String,
        courseName: String
    ): Result<SavedSlideResult> = runCatching {
        val (takenMillis, timeSource) = readImageTakenMetadata(context, sourceUri)
        val orientation = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                ExifInterface(inp).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val dir = getCourseAttachmentsDir(context, semesterName, courseName)
        val stamp = SimpleDateFormat("MMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "slide_${stamp}_${UUID.randomUUID().toString().take(4)}.jpg")

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use { inp ->
            BitmapFactory.decodeStream(inp, null, boundsOpts)
        }
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        val mime = boundsOpts.outMimeType.orEmpty().lowercase(Locale.US)
        val isNormalOrientation = orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED

        // Already <= 2048px, upright EXIF, and JPEG -> copy raw stream bit-for-bit without lossy re-encode
        if (mime == "image/jpeg" && isNormalOrientation && maxSide in 2..2048) {
            val copied = runCatching {
                context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                    FileOutputStream(outFile).use { fos -> inp.copyTo(fos) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (copied && outFile.exists() && outFile.length() > 0L) {
                return@runCatching SavedSlideResult(outFile, takenMillis, timeSource)
            }
        }

        var sample = 1
        while (maxSide / (sample * 2) >= 2048) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val rawBmp = context.contentResolver.openInputStream(sourceUri)?.use { inp ->
            BitmapFactory.decodeStream(inp, null, decodeOpts)
        } ?: error("无法读取所选图片文件")

        val orientedBmp = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> rotateBitmap(rawBmp, 90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> rotateBitmap(rawBmp, 180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> rotateBitmap(rawBmp, 270f)
            else -> rawBmp
        }

        val scaledBmp = if (maxOf(orientedBmp.width, orientedBmp.height) > 2048) {
            val scale = 2048f / maxOf(orientedBmp.width, orientedBmp.height).toFloat()
            Bitmap.createScaledBitmap(
                orientedBmp,
                (orientedBmp.width * scale).toInt().coerceAtLeast(1),
                (orientedBmp.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== orientedBmp) orientedBmp.recycle() }
        } else {
            orientedBmp
        }
        try {
            FileOutputStream(outFile).use { fos ->
                scaledBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
        } finally {
            scaledBmp.recycle()
        }
        SavedSlideResult(outFile, takenMillis, timeSource)
    }

    private fun rotateBitmap(bmp: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
            if (it !== bmp) bmp.recycle()
        }
    }

    fun createTempCameraImageUri(context: Context): Pair<File, Uri> {
        val cacheDir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun renameOrMoveFile(
        context: Context,
        sourceFile: File,
        semesterName: String,
        targetCourseName: String,
        newBaseName: String
    ): Result<File> = runCatching {
        if (!sourceFile.exists()) error("原文件不存在或已被移除")
        val ext = sourceFile.extension
        val safeBase = sanitizeSegment(newBaseName, sourceFile.nameWithoutExtension)
        val fileName = if (ext.isNotBlank()) "$safeBase.$ext" else safeBase
        val destDir = if (semesterName == "历史录音" && targetCourseName == "未归档") {
            sourceFile.parentFile ?: getCourseDir(context, "默认学期", targetCourseName)
        } else {
            getCourseDir(context, semesterName.ifBlank { "默认学期" }, targetCourseName)
        }
        val dest = File(destDir, fileName)
        if (dest.absolutePath == sourceFile.absolutePath) {
            return@runCatching dest
        }
        if (dest.exists()) {
            error("目标目录已存在同名文件：${dest.name}")
        }
        val moved = sourceFile.renameTo(dest) || runCatching {
            sourceFile.copyTo(dest, overwrite = false)
            if (!sourceFile.delete()) {
                runCatching { dest.delete() }
                false
            } else {
                true
            }
        }.getOrDefault(false)
        if (!moved) {
            error("重命名或移动文件失败，请检查文件名是否合法")
        }
        val dates = fileDates(context)
        (dates.all[sourceFile.absolutePath] as? Long)?.let { millis ->
            dates.edit().remove(sourceFile.absolutePath).putLong(dest.absolutePath, millis).apply()
        }
        dest
    }

    // A file's import date is written by the importer, not guessed from its mtime.
    private fun fileDates(context: Context) = context.getSharedPreferences("keji_file_import_dates", Context.MODE_PRIVATE)

    internal fun rememberFileImport(context: Context, file: File, atMillis: Long = System.currentTimeMillis()) {
        fileDates(context).edit().putLong(file.absolutePath, atMillis).apply()
    }

    internal fun forgetFileImport(context: Context, file: File) {
        fileDates(context).edit().remove(file.absolutePath).apply()
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享 ${file.name}"))
    }

    fun guessMimeType(file: File): String = when (file.extension.lowercase()) {
        "m4a", "aac", "mp4" -> "audio/mp4"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        else -> "application/octet-stream"
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024f * 1024f))
        }
    }
}
