package com.kejipad.app.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val LIBRARY_BATCH_LIMIT = 100
internal const val LIBRARY_ZIP_MAX_BYTES = 2L * 1024 * 1024 * 1024

internal enum class LibraryBatchIssue {
    EMPTY, TOO_MANY, OUTSIDE_LIBRARY, MISSING, MODIFIED, TOO_LARGE
}

internal class LibraryBatchException(val issue: LibraryBatchIssue) : IOException()

internal data class LibraryBatchEntry(val source: File, val name: String, val bytes: Long, val modified: Long)

internal fun visibleLibrarySelection(selected: Set<String>, visible: List<String>): List<String> =
    visible.distinct().filter(selected::contains)

internal fun planLibraryBatch(
    root: File,
    sources: List<File>,
    maxFiles: Int = LIBRARY_BATCH_LIMIT,
    maxBytes: Long = Long.MAX_VALUE
): List<LibraryBatchEntry> {
    if (sources.isEmpty()) throw LibraryBatchException(LibraryBatchIssue.EMPTY)
    if (sources.size > maxFiles) throw LibraryBatchException(LibraryBatchIssue.TOO_MANY)
    val rootPath = root.canonicalFile.toPath()
    val usedNames = mutableSetOf<String>()
    val usedSources = mutableSetOf<File>()
    var total = 0L
    val entries = sources.mapNotNull { input ->
        val source = input.canonicalFile
        val path = source.toPath()
        if (path == rootPath || !path.startsWith(rootPath) || rootPath.relativize(path).getName(0).toString() == LIBRARY_TRASH_FOLDER)
            throw LibraryBatchException(LibraryBatchIssue.OUTSIDE_LIBRARY)
        if (!source.isFile || !source.canRead()) throw LibraryBatchException(LibraryBatchIssue.MISSING)
        if (!usedSources.add(source)) return@mapNotNull null
        val bytes = source.length()
        if (bytes > maxBytes - total) throw LibraryBatchException(LibraryBatchIssue.TOO_LARGE)
        total += bytes
        val cleaned = buildString {
            for (character in source.name) {
                append(if (character in "/\\:\"<>|?*" || character.isISOControl()) '_' else character)
            }
        }.trim(' ', '.').take(180).ifBlank { "文件" }
        val splitAt = cleaned.lastIndexOf('.').takeIf { it > 0 } ?: cleaned.length
        val rawBase = cleaned.substring(0, splitAt)
        val reserved = Regex("(?i)^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])$")
        val base = if (reserved.matches(rawBase.substringBefore('.'))) "_$rawBase" else rawBase
        val extension = cleaned.substring(splitAt)
        var name = "$base$extension"
        var ordinal = 2
        while (!usedNames.add(name.lowercase(Locale.ROOT))) {
            name = "$base (${ordinal++})$extension"
        }
        LibraryBatchEntry(source, name, bytes, source.lastModified())
    }
    if (entries.isEmpty()) throw LibraryBatchException(LibraryBatchIssue.EMPTY)
    return entries
}

internal fun writeLibraryZip(
    entries: List<LibraryBatchEntry>,
    output: OutputStream,
    checkCancellation: () -> Unit = {}
) {
    ZipOutputStream(output.buffered()).use { zip ->
        val buffer = ByteArray(64 * 1024)
        entries.forEach { entry ->
            checkCancellation()
            entry.recheck()
            zip.putNextEntry(ZipEntry(entry.name).apply {
                if (entry.modified > 0) time = entry.modified
            })
            entry.source.inputStream().use { stream ->
                var written = 0L
                while (true) {
                    checkCancellation()
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (count > entry.bytes - written) throw LibraryBatchException(LibraryBatchIssue.MODIFIED)
                    zip.write(buffer, 0, count)
                    written += count
                }
                if (written != entry.bytes) throw LibraryBatchException(LibraryBatchIssue.MODIFIED)
            }
            entry.recheck()
            zip.closeEntry()
        }
    }
}

private fun LibraryBatchEntry.recheck() {
    if (source.canonicalFile != source || !source.isFile || !source.canRead())
        throw LibraryBatchException(LibraryBatchIssue.MISSING)
    if (source.length() != bytes || source.lastModified() != modified)
        throw LibraryBatchException(LibraryBatchIssue.MODIFIED)
}

internal fun libraryBatchShareIntent(context: Context, entries: List<LibraryBatchEntry>): Intent {
    require(entries.isNotEmpty())
    val authority = "${context.packageName}.fileprovider"
    val uris: ArrayList<Uri> = ArrayList(entries.map {
        it.recheck()
        FileProvider.getUriForFile(context, authority, it.source)
    })
    val types = entries.map { CourseStorageManager.guessMimeType(it.source) }.distinct()
    val clip = ClipData.newUri(context.contentResolver, "课记Pad 文件", uris.first())
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = types.singleOrNull() ?: "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, "分享选中的文件")
}
