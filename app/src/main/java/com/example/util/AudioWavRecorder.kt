package com.example.util

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioWavRecorder {
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val maxPcmBytes = sampleRate * 2 * 90 // Cap at 90 seconds (~2.88 MB, safely < 20 MB)

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private val pcmStream = ByteArrayOutputStream()

    @Volatile
    var isRecording: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onMaxDurationReached: () -> Unit = {}): Boolean {
        if (isRecording) return true
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) return false

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                minBuf * 2
            )
        } catch (_: Exception) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        pcmStream.reset()
        audioRecord = recorder
        isRecording = true
        recorder.startRecording()

        recordingJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(minBuf)
            while (isActive && isRecording) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var reachedMax = false
                    synchronized(pcmStream) {
                        if (pcmStream.size() + read <= maxPcmBytes) {
                            pcmStream.write(buffer, 0, read)
                        } else {
                            isRecording = false
                            reachedMax = true
                        }
                    }
                    if (reachedMax) {
                        scope.launch(Dispatchers.Main) {
                            onMaxDurationReached()
                        }
                        break
                    }
                }
            }
        }
        return true
    }

    fun stopAndBuildWav(): ByteArray? {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w("AudioWavRecorder", "AudioRecord cleanup failed: ${e.message}")
        }
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w("AudioWavRecorder", "AudioRecord cleanup failed: ${e.message}")
        }
        audioRecord = null

        val pcmData = synchronized(pcmStream) { pcmStream.toByteArray() }
        pcmStream.reset()
        if (pcmData.size < 1600) return null
        return wrapPcmAsWav(pcmData, sampleRate, 1, 16)
    }

    fun release() {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w("AudioWavRecorder", "AudioRecord cleanup failed: ${e.message}")
        }
        audioRecord = null
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return ByteArray(header.size + pcmData.size).apply {
            System.arraycopy(header, 0, this, 0, header.size)
            System.arraycopy(pcmData, 0, this, header.size, pcmData.size)
        }
    }
}
