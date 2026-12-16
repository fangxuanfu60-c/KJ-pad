package com.kejipad.app.service

import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import com.kejipad.app.storage.CourseStorageManager
import java.io.*
import java.nio.ByteBuffer

/** A private frame log survives a process death before MediaMuxer writes the moov atom. */
internal class AudioRescue(private val target: File) {
    private val log = File(target.path + ".kjframes")
    private var frames = 0
    private var out: DataOutputStream? = null
    private var disabled = false

    fun append(buffer: ByteBuffer) {
        if (disabled) return
        try {
            if (out == null) {
                if (log.exists() || log.parentFile!!.usableSpace < 256L*1024*1024) { disabled = true; return }
                active.add(log.absolutePath)
                out = DataOutputStream(log.outputStream().buffered())
            }
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            out!!.writeInt(bytes.size)
            out!!.write(bytes)
            if (++frames % 16 == 0) out!!.flush()
        } catch (_: IOException) {
            disabled = true
            runCatching { out?.close() }
        }
    }
    fun finish(sealed: Boolean) {
        runCatching { out?.close() }
        if (sealed && target.length() > 0) log.delete()
        active.remove(log.absolutePath)
    }

    companion object {
        private val active = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        // Called only once per process; snapshot the old files before any new recording.
        fun pending(ctx: Context): List<File> = CourseStorageManager.getRootDir(ctx).walkTopDown()
            .maxDepth(3).filter { it.isFile && it.name.endsWith(".m4a.kjframes") }.toList()

        @Synchronized fun restore(log: File): File? {
            if (log.absolutePath in active || !log.isFile || log.length() == 0L) return null
            val final = File(log.parentFile,log.name.removeSuffix(".m4a.kjframes")+"_中断恢复.m4a")
            if (final.exists()) {
                log.delete()
                return null
            }
            val temp = File(final.path+".partial")
            try {
                val mux = MediaMuxer(temp.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                var frames = 0L
                try {
                    val format = MediaFormat.createAudioFormat("audio/mp4a-latm",16000,1)
                    format.setByteBuffer("csd-0",ByteBuffer.wrap(byteArrayOf(0x14,0x08)))
                    val track = mux.addTrack(format)
                    mux.start()
                    val info = MediaCodec.BufferInfo()
                    DataInputStream(log.inputStream().buffered()).use { stream ->
                        while (true) {
                            val bytes = try {
                                val size = stream.readInt()
                                require(size in 1..65536)
                                ByteArray(size).also { stream.readFully(it) }
                            } catch (_: EOFException) { break }
                            info.set(0,bytes.size,frames*64000L,MediaCodec.BUFFER_FLAG_KEY_FRAME)
                            mux.writeSampleData(track,ByteBuffer.wrap(bytes),info)
                            frames++
                        }
                    }
                    if (frames == 0L) return null
                    mux.stop()
                } finally { mux.release() }
                check(temp.length() > 0 && temp.renameTo(final))
                log.delete()
                return final
            } finally { temp.delete() }
        }
    }
}
