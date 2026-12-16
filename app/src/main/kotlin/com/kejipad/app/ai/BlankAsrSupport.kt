package com.kejipad.app.ai

import com.kejipad.app.model.TranscriptSegment
import java.io.File
import java.util.UUID
import kotlin.math.sqrt

/**
 * 语音识别空白/缺失区间。
 * @param silent true 表示由音频能量（RMS）判定为静音跳过；false 表示非静音空响应或大段缺失（待核对）。
 */
data class BlankAsrRange(
    val startSec: Int,
    val endSec: Int,
    val silent: Boolean = false
)

internal const val SILENCE_RMS_THRESHOLD = 0.0025f

internal fun computeSliceRms(samples: FloatArray): Float {
    if (samples.isEmpty()) return 0f
    var sumSq = 0.0
    for (v in samples) {
        val d = v.toDouble()
        sumSq += d * d
    }
    return sqrt(sumSq / samples.size).toFloat()
}

/**
 * 确定性 16 位十六进制内容指纹，结合 startSample 与 slice.size 消除 pauseBoundary 漂移导致的缓存误命中。
 */
internal fun sliceContentHash(samples: FloatArray): String {
    var h = -0x340d631b7bdddcdbL
    val prime = 0x100000001b3L
    val n = samples.size
    if (n == 0) return mixHex16(h)
    val step = if (n <= 4096) 1 else (n / 2048).coerceAtLeast(1)
    var i = 0
    while (i < n) {
        val bits = java.lang.Float.floatToRawIntBits(samples[i]).toLong() and 0xFFFFFFFFL
        h = (h xor bits) * prime
        i += step
    }
    h = (h xor n.toLong()) * prime
    h = (h xor (java.lang.Float.floatToRawIntBits(samples[0]).toLong() and 0xFFFFFFFFL)) * prime
    h = (h xor (java.lang.Float.floatToRawIntBits(samples[n - 1]).toLong() and 0xFFFFFFFFL)) * prime
    return mixHex16(h)
}

private fun mixHex16(v: Long): String {
    val x = v * -0x7a0e5ff4b1f2c3d5L
    return java.lang.Long.toHexString(x xor (x ushr 32)).padStart(16, '0').takeLast(16)
}

internal fun formatMmSs(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return "${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}"
}

/**
 * 格式化非静音疑似漏识别区间告警：展示全部区间（不再截断前 5 处），纯静音不触发告警。
 */
internal fun formatBlankRangesWarning(ranges: List<BlankAsrRange>): String {
    val suspects = ranges
        .filterNot { it.silent }
        .sortedWith(compareBy<BlankAsrRange> { it.startSec }.thenBy { it.endSec })
        .distinct()
    if (suspects.isEmpty()) return ""
    val joined = suspects.joinToString("、") { r ->
        if (r.endSec > r.startSec) "${formatMmSs(r.startSec)}-${formatMmSs(r.endSec)}" else formatMmSs(r.startSec)
    }
    return "空白分段 ${suspects.size} 处 · 请回听 $joined"
}

/**
 * 格式化纯静音跳过摘要（不触发“待核对”状态）。
 */
internal fun formatSilentRangesSummary(ranges: List<BlankAsrRange>): String {
    val silentList = ranges.filter { it.silent }
    if (silentList.isEmpty()) return ""
    val totalSec = silentList.sumOf { (it.endSec - it.startSec).coerceAtLeast(0) }
    return "静音跳过 ${silentList.size} 段（约 ${formatMmSs(totalSec)}）"
}

/**
 * 用于非分片云端转写路径的大段缺失检测：相邻转写段间隔或首尾空白达到 [minGapSec] 时标记为待核对区间。
 */
internal fun detectTranscriptGaps(
    segments: List<TranscriptSegment>,
    totalDurationSec: Int,
    minGapSec: Int = 120
): List<BlankAsrRange> {
    if (totalDurationSec <= 0 || minGapSec <= 0) return emptyList()
    if (segments.isEmpty()) {
        return if (totalDurationSec >= minGapSec) listOf(BlankAsrRange(0, totalDurationSec, silent = false)) else emptyList()
    }
    val sorted = segments.map { it.timeSec.coerceIn(0, totalDurationSec) }.sorted()
    val gaps = mutableListOf<BlankAsrRange>()
    if (sorted.first() >= minGapSec) {
        gaps.add(BlankAsrRange(0, sorted.first(), silent = false))
    }
    for (i in 0 until sorted.lastIndex) {
        val a = sorted[i]
        val b = sorted[i + 1]
        if (b - a >= minGapSec) {
            gaps.add(BlankAsrRange(a, b, silent = false))
        }
    }
    if (totalDurationSec - sorted.last() >= minGapSec) {
        gaps.add(BlankAsrRange(sorted.last(), totalDurationSec, silent = false))
    }
    return gaps
}

/**
 * 长课断点缓存优先存于 filesDir（免受系统清理 cacheDir 影响），并自动兼容迁移旧 cacheDir 缓存。
 */
internal fun resolveLectureCheckpointDir(filesDir: File, cacheDir: File, noteId: String): File {
    val id = UUID.nameUUIDFromBytes(noteId.toByteArray()).toString()
    val persistent = File(filesDir, "lecture-ckpt-$id")
    val legacy = File(cacheDir, "lecture-$id")
    if (legacy.isDirectory) {
        persistent.mkdirs()
        legacy.listFiles()?.forEach { f ->
            if (f.isFile) {
                val dst = File(persistent, f.name)
                if (!dst.exists()) {
                    val tmp = File(persistent, f.name + ".migrating")
                    runCatching {
                        f.copyTo(tmp, overwrite = true)
                        if (!tmp.renameTo(dst)) tmp.delete()
                    }.onFailure { tmp.delete() }
                }
            }
        }
    }
    return persistent
}

// 分片起点与整篇文本的占位时间都不是语句时间戳。
internal fun reviewAsrRanges(
    segments: List<TranscriptSegment>,
    durationSec: Int,
    explicit: List<BlankAsrRange>,
    timestamped: Boolean
): List<BlankAsrRange> {
    if (explicit.isNotEmpty() || !timestamped || durationSec < 180 ||
        segments.none { it.timeSec > 0 }) return explicit
    return detectTranscriptGaps(segments, durationSec)
}

internal fun asrSourceLabel(warning: String, silent: String, transcribed: Boolean): String =
    listOf(warning.ifBlank { if (transcribed) "完整转写" else "实时字幕兜底" }, silent)
        .filter { it.isNotBlank() }.joinToString(" · ")
