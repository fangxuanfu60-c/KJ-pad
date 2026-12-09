package com.kejipad.app.service

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 端侧轻量教室收音增强管线（16kHz 16-bit Little-Endian 单声道 PCM）：
 * 1. 90Hz 一阶 IIR 高通滤波：滤除直流偏置、空调低频轰鸣、风声与桌面敲击共振；
 * 2. 噪底保护平滑软件 AGC：远场微弱人声平稳拉升（最高 4.5x / +13dB），纯静默底噪不盲目放大；
 * 3. 平滑软限幅器（Soft Limiter）：近距离拍桌或突响平缓压缩至 32767 以内防止削波破音。
 */
internal class ClassroomAudioProcessor(
    sampleRateHz: Int = 16_000,
    cutoffHz: Float = 90f
) {
    data class FrameStats(
        val peak: Int,
        val rmsAfter: Float,
        val gain: Float
    )

    private val hpAlpha: Float = run {
        val rc = 1.0f / (2.0f * kotlin.math.PI.toFloat() * cutoffHz.coerceAtLeast(10f))
        val dt = 1.0f / sampleRateHz.coerceAtLeast(8000)
        rc / (rc + dt)
    }

    private var prevIn = 0f
    private var prevOut = 0f
    private var smoothedGain = 1.0f

    // 使用预分配工作缓冲避免音频线程 GC 抖动
    private var workSamples = FloatArray(1024)

    fun reset() {
        prevIn = 0f
        prevOut = 0f
        smoothedGain = 1.0f
    }

    fun processInPlace(pcmBytes: ByteArray, length: Int, applyAgcAndLimiter: Boolean = true): FrameStats {
        val sampleCount = length / 2
        if (sampleCount <= 0) return FrameStats(0, 0f, smoothedGain)

        if (workSamples.size < sampleCount) {
            workSamples = FloatArray(sampleCount)
        }

        // 1) 90Hz 一阶高通滤波 + 统计高通后 RMS（不被低频风噪欺骗增益计算）
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val raw = ((hi shl 8) or lo).toFloat()

            val hp = hpAlpha * (prevOut + raw - prevIn)
            prevIn = raw
            prevOut = hp
            workSamples[i] = hp
            sumSq += hp * hp
        }
        val rmsHp = sqrt(sumSq / sampleCount).toFloat()

        // 2) 自适应平滑 AGC（纯安静底噪 rmsHp < 28 时温和维持/回落至 1.0，检测到远场人声时平滑拉升至目标响度）
        val targetGain = if (!applyAgcAndLimiter) {
            1.0f
        } else if (rmsHp < 28f) {
            1.0f
        } else {
            val targetRms = 4_200f
            (targetRms / rmsHp).coerceIn(1.0f, 4.5f)
        }

        // 非对称平滑：响度突增/防爆音快速收窄，远场轻声慢起抬升无抽吸感
        val alpha = if (targetGain < smoothedGain) 0.35f else 0.06f
        smoothedGain += alpha * (targetGain - smoothedGain)

        val gainToUse = if (applyAgcAndLimiter) smoothedGain else 1.0f
        var peakOut = 0
        var sumSqOut = 0.0

        // 3) 软拐点限幅 + 回写 16-bit LE PCM
        val softKnee = 26_000f
        val headRoom = 6_767f
        for (i in 0 until sampleCount) {
            var v = workSamples[i] * gainToUse
            if (applyAgcAndLimiter) {
                val absV = abs(v)
                if (absV > softKnee) {
                    val excess = absV - softKnee
                    val compressed = softKnee + headRoom * tanh(excess / headRoom)
                    v = if (v >= 0f) compressed else -compressed
                }
            }
            val clamped = v.toInt().coerceIn(-32_767, 32_767)
            val absClamped = abs(clamped)
            if (absClamped > peakOut) peakOut = absClamped
            sumSqOut += clamped.toDouble() * clamped.toDouble()

            pcmBytes[i * 2] = (clamped and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((clamped shr 8) and 0xFF).toByte()
        }

        val rmsAfter = sqrt(sumSqOut / sampleCount).toFloat()
        return FrameStats(peakOut, rmsAfter, gainToUse)
    }
}
