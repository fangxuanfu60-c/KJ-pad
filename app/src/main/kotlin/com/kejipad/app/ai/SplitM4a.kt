
package com.kejipad.app.ai

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer

internal suspend fun splitM4a(
    audio: File,
    dir: File,
    consume: suspend (java.io.File, Long, Long) -> Unit
) {
    check(dir.isDirectory || dir.mkdirs())
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(audio.absolutePath)
        val trackIndex = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm"
        } ?: error("未找到 AAC 音轨")
        val format = extractor.getTrackFormat(trackIndex)
        extractor.selectTrack(trackIndex)
        val buffer = ByteBuffer.allocateDirect(256 * 1024)
        val info = MediaCodec.BufferInfo()
        val maxTimeUs = 150L * 1_000_000L
        val maxBytes = 4L * 1024L * 1024L
        while (extractor.sampleTrackIndex >= 0) {
            currentCoroutineContext().ensureActive()
            val start = extractor.sampleTime
            val out = File.createTempFile("asr-", ".m4a", dir)
            try {
                val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                var last = start
                try {
                    val track = muxer.addTrack(format)
                    muxer.start()
                    var size = 0L
                    while (extractor.sampleTrackIndex >= 0 && extractor.sampleTime-start < maxTimeUs && size < maxBytes) {
                        currentCoroutineContext().ensureActive()
                        buffer.clear()
                        val bytes = extractor.readSampleData(buffer,0)
                        check(bytes > 0) { "无法读取音频帧" }
                        last = extractor.sampleTime
                        info.set(0,bytes,last-start,extractor.sampleFlags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        muxer.writeSampleData(track,buffer,info)
                        size += bytes
                        if (!extractor.advance()) break
                    }
                    muxer.stop()
                } finally { muxer.release() }
                currentCoroutineContext().ensureActive()
                check(out.length() > 0)
                consume(out,start,if (extractor.sampleTrackIndex >= 0) extractor.sampleTime else last)
            } finally { out.delete() }
        }
    } finally { extractor.release() }
}
