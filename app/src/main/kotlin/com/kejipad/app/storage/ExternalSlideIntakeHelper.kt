package com.kejipad.app.storage

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat

/**
 * 统一解析外部来源传入的课件/板书图片 URI：
 * 1) Android 跨应用拖拽（ZUI 中转站 / 相册 / 文件管理 / 浏览器 / WPS）
 * 2) 系统分享直达（ACTION_SEND / ACTION_SEND_MULTIPLE）
 * 3) 系统剪贴板一键粘图
 */
object ExternalSlideIntakeHelper {

    private val NON_IMAGE_PREFIXES = listOf("video/", "audio/")
    private val NON_IMAGE_EXACT_MIMES = setOf(
        "text/plain",
        "text/html",
        "application/pdf",
        "application/zip",
        "application/x-zip-compressed"
    )

    fun isSupportedExternalDragDescription(clipDescription: ClipDescription?): Boolean {
        if (clipDescription == null) return false
        val mimes = (0 until clipDescription.mimeTypeCount).mapNotNull { clipDescription.getMimeType(it) }
        return isSupportedDragMimeList(mimes)
    }

    internal fun isSupportedDragMimeList(mimeTypes: List<String>): Boolean {
        for (raw in mimeTypes) {
            val mime = raw.trim().lowercase()
            if (mime.isBlank()) continue
            if (mime.startsWith("image/")) return true
            if (mime == "*/*" ||
                mime == "application/octet-stream" ||
                mime == ClipDescription.MIMETYPE_TEXT_URILIST ||
                mime == "text/uri-list" ||
                mime.startsWith("vnd.android.cursor.item/")
            ) {
                return true
            }
        }
        return false
    }

    fun isSupportedExternalImageMime(mimeType: String?): Boolean {
        val m = mimeType?.trim()?.lowercase().orEmpty()
        if (m.isBlank() || m == "*/*" || m == "application/octet-stream") return true
        if (m.startsWith("image/")) return true
        if (NON_IMAGE_PREFIXES.any { m.startsWith(it) }) return false
        if (m in NON_IMAGE_EXACT_MIMES) return false
        return false
    }

    fun extractImageUrisFromClipData(
        clipData: ClipData?,
        mimeResolver: (Uri) -> String?
    ): List<Uri> {
        if (clipData == null || clipData.itemCount <= 0) return emptyList()
        val collected = LinkedHashSet<Uri>()
        for (i in 0 until clipData.itemCount) {
            val uri = clipData.getItemAt(i)?.uri ?: continue
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "content" && scheme != "file") continue
            val resolvedMime = mimeResolver(uri)
            if (isSupportedExternalImageMime(resolvedMime)) {
                collected.add(uri)
            }
        }
        return collected.toList()
    }

    fun extractSharedImageUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return emptyList()
        }
        val out = LinkedHashSet<Uri>()
        when (action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    if (isLocalReadableUri(it)) out.add(it)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.forEach { uri ->
                        if (isLocalReadableUri(uri)) out.add(uri)
                    }
            }
        }
        if (out.isEmpty()) {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    val uri = clip.getItemAt(i)?.uri ?: continue
                    if (isLocalReadableUri(uri)) out.add(uri)
                }
            }
        }
        return out.toList()
    }

    fun extractClipboardImageUris(context: Context): List<Uri> {
        val cm = ContextCompat.getSystemService(context, ClipboardManager::class.java) ?: return emptyList()
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return emptyList()
        return extractImageUrisFromClipData(clip) { uri ->
            runCatching { context.contentResolver.getType(uri) }.getOrNull()
        }
    }

    private fun isLocalReadableUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        return scheme == "content" || scheme == "file"
    }

    fun formatIntakeResultMessage(
        savedCount: Int,
        lastAnchorSec: Int,
        hasVisionKey: Boolean,
        errorMsg: String?,
        sourceLabel: String
    ): String {
        if (savedCount <= 0) {
            return errorMsg ?: "${sourceLabel}失败：未能读取有效图片"
        }
        val stamp = RecordedSpanMapper.formatAudioSec(lastAnchorSec)
        val partialNote = if (!errorMsg.isNullOrBlank()) "（部分非图片项已跳过）" else ""
        return if (hasVisionKey) {
            "已通过$sourceLabel 导入 $savedCount 张课件图至 [$stamp]，正在后台识图并缓存给 AI 助教$partialNote"
        } else {
            "已通过$sourceLabel 导入 $savedCount 张课件图至 [$stamp]$partialNote"
        }
    }
}
