package com.kejipad.app.storage

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID

/**
 * 课堂分段录音与笔记合并引擎：
 * 1. 基于 MediaExtractor + MediaMuxer 实现零重编码 M4A/AAC 音轨拼接；
 * 2. 按各分段时长累加时间戳偏移，精确对齐合并后的逐字稿、重点锚点与陪学记录。
 */
object AudioSegmentMerger {

    /**
     * 将同堂课的多个分段笔记按顺序合并为一篇完整课堂笔记（纯 Kotlin 函数，不依赖 Android 框架）。
     */
    internal fun mergeClassNotesPure(
        orderedNotes: List<ClassNote>,
        newId: String = "n_${UUID.randomUUID().toString().take(8)}",
        mergedAudioPath: String = "",
        mergedSizeMb: String = "纯笔记已合并",
        mergedSummaryOverride: String? = null
    ): ClassNote {
        require(orderedNotes.size >= 2) { "至少需要 2 篇笔记才能合并" }
        val first = orderedNotes.first()

        val mergedAnchors = mutableListOf<BookmarkAnchor>()
        val mergedTranscript = mutableListOf<TranscriptSegment>()
        val mergedQaRecords = mutableListOf<InClassQaEntry>()
        val mergedSessions = mutableListOf<AiStudySession>()
        val mergedAttachments = mutableListOf<SlideAttachment>()
        val summarySections = mutableListOf<String>()

        var timeOffsetSec = 0
        orderedNotes.forEachIndexed { idx, part ->
            val segNo = idx + 1
            part.anchors.forEach { a ->
                mergedAnchors.add(BookmarkAnchor(timeSec = (timeOffsetSec + a.timeSec).coerceAtLeast(0), label = a.label))
            }
            part.transcript.forEach { t ->
                val clean = t.text.trim()
                if (clean.isNotBlank()) {
                    mergedTranscript.add(TranscriptSegment(timeSec = (timeOffsetSec + t.timeSec).coerceAtLeast(0), text = clean))
                }
            }
            part.aiQaRecords.forEach { qa ->
                mergedQaRecords.add(qa.copy(timeSec = (timeOffsetSec + qa.timeSec).coerceAtLeast(0)))
            }
            part.aiStudySessions.forEach { sess ->
                mergedSessions.add(sess)
            }
            part.attachments.forEach { att ->
                mergedAttachments.add(att.copy(timeSec = (timeOffsetSec + att.timeSec).coerceAtLeast(0)))
            }
            val body = part.summaryMarkdown.trim()
            if (body.isNotBlank()) {
                summarySections.add("## 第 $segNo 段（${part.createdAtText}）\n\n$body")
            }
            timeOffsetSec += part.durationSec.coerceAtLeast(0)
        }

        val totalSec = orderedNotes.sumOf { it.durationSec.coerceAtLeast(0) }.coerceAtLeast(1)
        val combinedSummary = mergedSummaryOverride?.takeIf { it.isNotBlank() }
            ?: summarySections.joinToString("\n\n---\n\n")

        val baseTitle = first.title
            .replace(Regex("""\s*阶段笔记.*$"""), "")
            .replace(Regex("""（含\d+段合并）$"""), "")
            .replace(Regex("""\s*课堂笔记$"""), "")
            .trim()
            .ifBlank { first.courseName }

        return ClassNote(
            id = newId,
            courseName = first.courseName,
            title = baseTitle,
            createdAtText = first.createdAtText,
            room = first.room.ifBlank { orderedNotes.firstNotNullOfOrNull { it.room.takeIf(String::isNotBlank) }.orEmpty() },
            audioPath = mergedAudioPath,
            durationSec = totalSec,
            sizeMb = mergedSizeMb,
            status = if (mergedSummaryOverride != null) "已合并并重构提纲" else "已合并 ${orderedNotes.size} 段记录",
            metricsText = "由 ${orderedNotes.size} 段同课记录合并 · 总时长 ${formatDurationLabel(totalSec)} · $mergedSizeMb",
            summaryMarkdown = combinedSummary,
            classAffairsMarkdown = orderedNotes.map { it.classAffairsMarkdown.trim() }.filter { it.isNotBlank() }
                .distinct().joinToString("\n\n"),
            scheduleCourseId = first.scheduleCourseId,
            lessonDate = first.lessonDate,
            lectureRecordMarkdown = orderedNotes.mapIndexedNotNull { i, part ->
                part.lectureRecordMarkdown.trim().takeIf { it.isNotEmpty() }?.let { "## 第 ${i+1} 段\n\n$it" }
            }.joinToString("\n\n"),
            anchors = mergedAnchors.sortedBy { it.timeSec },
            transcript = mergedTranscript.sortedBy { it.timeSec },
            aiQaRecords = mergedQaRecords,
            aiStudySessions = mergedSessions,
            attachments = mergedAttachments.sortedBy { it.timeSec },
            recordedSpans = RecordedSpanMapper.mergeRecordedSpans(orderedNotes)
        )
    }

    /**
     * 使用 Android 原生 MediaExtractor + MediaMuxer 无损拼接多个 M4A/MP4 AAC 音频文件。
     */
    suspend fun mergeM4aFiles(sourceFiles: List<File>, outputFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val validFiles = sourceFiles.filter { it.exists() && it.length() > 0L }
            require(validFiles.isNotEmpty()) { "没有可合并的有效录音文件" }
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()

            if (validFiles.size == 1) {
                validFiles.first().copyTo(outputFile, overwrite = true)
                return@runCatching outputFile
            }

            var muxer: MediaMuxer? = null
            var muxerStarted = false
            var outTrackIndex = -1
            var timeOffsetUs = 0L
            val bufferSize = 512 * 1024
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            try {
                for (file in validFiles) {
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(file.absolutePath)
                        val audioTrackIdx = (0 until extractor.trackCount).firstOrNull { idx ->
                            extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                        } ?: error("文件 ${file.name} 不包含音轨")

                        extractor.selectTrack(audioTrackIdx)
                        val format = extractor.getTrackFormat(audioTrackIdx)
                        val trackDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                            format.getLong(MediaFormat.KEY_DURATION)
                        } else {
                            0L
                        }

                        if (muxer == null) {
                            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                            outTrackIndex = muxer.addTrack(format)
                            muxer.start()
                            muxerStarted = true
                        }

                        var firstSamplePtsUs = -1L
                        var lastRelativePtsUs = 0L
                        var lastStepUs = 23_220L // ~1024 samples @ 44.1kHz 兜底步长
                        while (true) {
                            buffer.clear()
                            val sampleSize = extractor.readSampleData(buffer, 0)
                            if (sampleSize < 0) break
                            val samplePts = extractor.sampleTime
                            if (samplePts >= 0L) {
                                if (firstSamplePtsUs < 0L) firstSamplePtsUs = samplePts
                                val relPts = (samplePts - firstSamplePtsUs).coerceAtLeast(0L)
                                if (relPts > lastRelativePtsUs) {
                                    lastStepUs = (relPts - lastRelativePtsUs).coerceIn(5_000L, 100_000L)
                                    lastRelativePtsUs = relPts
                                }
                                bufferInfo.offset = 0
                                bufferInfo.size = sampleSize
                                bufferInfo.presentationTimeUs = timeOffsetUs + relPts
                                val sampleFlags = extractor.sampleFlags
                                var codecFlags = 0
                                if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                    codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                                }
                                if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                                    codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                                }
                                bufferInfo.flags = codecFlags
                                muxer.writeSampleData(outTrackIndex, buffer, bufferInfo)
                            }
                            extractor.advance()
                        }
                        timeOffsetUs += maxOf(trackDurationUs, lastRelativePtsUs + lastStepUs)
                    } finally {
                        runCatching { extractor.release() }
                    }
                }
                outputFile
            } catch (t: Throwable) {
                runCatching { if (outputFile.exists()) outputFile.delete() }
                throw t
            } finally {
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
            }
        }
    }

    private fun formatDurationLabel(sec: Int): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }
}
