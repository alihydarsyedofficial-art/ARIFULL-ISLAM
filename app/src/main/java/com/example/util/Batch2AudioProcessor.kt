package com.example.util

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real-time PCM AudioProcessor for Media3 / ExoPlayer:
 * - True stereo-to-mono downmix ((L + R) / 2)
 * - True Left / Right stereo balance attenuation
 */
@OptIn(UnstableApi::class)
class StereoBalanceMonoAudioProcessor : BaseAudioProcessor() {

    private val monoEnabled = AtomicBoolean(false)
    // Stored as integer milliparts [-1000 .. +1000] for lock-free reads from audio render thread
    private val balanceMilli = AtomicInteger(0)
    // #68 Real high-pass filter cutoff frequency in Hz (0 = off, 80 / 100 / 120)
    private val rumbleCutHz = AtomicInteger(0)
    @Volatile
    private var sampleRateHz: Int = 48_000
    private var hpPrevInL = 0f
    private var hpPrevOutL = 0f
    private var hpPrevInR = 0f
    private var hpPrevOutR = 0f

    fun setMonoEnabled(enabled: Boolean) {
        monoEnabled.set(enabled)
    }

    fun setStereoBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        balanceMilli.set((clamped * 1000f).toInt())
    }

    fun setRumbleCutHz(cutoffHz: Int) {
        rumbleCutHz.set(if (cutoffHz in 60..200) cutoffHz else 0)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Operate cleanly on 16-bit PCM stereo output
        return if (
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount == 2
        ) {
            sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
            hpPrevInL = 0f
            hpPrevOutL = 0f
            hpPrevInR = 0f
            hpPrevOutR = 0f
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onFlush() {
        hpPrevInL = 0f
        hpPrevOutL = 0f
        hpPrevInR = 0f
        hpPrevOutR = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val mono = monoEnabled.get()
        val pan = balanceMilli.get() / 1000f
        val cutHz = rumbleCutHz.get()
        val useHp = cutHz > 0
        val alpha = if (useHp) {
            val rc = 1.0 / (2.0 * Math.PI * cutHz.toDouble())
            val dt = 1.0 / sampleRateHz.toDouble()
            (rc / (rc + dt)).toFloat().coerceIn(0.5f, 0.999f)
        } else {
            0f
        }
        val leftGain = if (pan > 0f) (1f - pan).coerceIn(0f, 1f) else 1f
        val rightGain = if (pan < 0f) (1f + pan).coerceIn(0f, 1f) else 1f

        val out = replaceOutputBuffer(remaining)
        val frameCount = remaining / 4 // 2 channels * 2 bytes (PCM 16-bit)

        if (!mono && !useHp && leftGain >= 0.999f && rightGain >= 0.999f) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        for (i in 0 until frameCount) {
            var lVal = inputBuffer.short.toFloat()
            var rVal = inputBuffer.short.toFloat()
            if (useHp) {
                val outL = alpha * (hpPrevOutL + lVal - hpPrevInL)
                hpPrevInL = lVal
                hpPrevOutL = outL
                lVal = outL

                val outR = alpha * (hpPrevOutR + rVal - hpPrevInR)
                hpPrevInR = rVal
                hpPrevOutR = outR
                rVal = outR
            }
            val (lBase, rBase) = if (mono) {
                val mixed = (lVal + rVal) * 0.5f
                mixed to mixed
            } else {
                lVal to rVal
            }
            val lOut = (lBase * leftGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val rOut = (rBase * rightGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out.putShort(lOut)
            out.putShort(rOut)
        }
        // Copy any trailing byte defensively (should not occur for aligned PCM frames)
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }
}
