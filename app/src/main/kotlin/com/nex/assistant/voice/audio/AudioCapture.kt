package com.nex.assistant.voice.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Captures microphone audio as PCM16 16kHz mono and emits fixed-size chunks.
 * Requires RECORD_AUDIO; checks at start. Releases AudioRecord on completion.
 */
class AudioCapture(private val context: Context) {

    companion object {
        const val SAMPLE_RATE_HZ = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

        /** ~100ms of audio per chunk at 16kHz 16-bit mono. */
        const val CHUNK_BYTES = 3200

        fun hasPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
    }

    @Volatile
    private var recording = false

    /**
     * Runs until the calling coroutine is cancelled or [stop] is called.
     * [onChunk] receives a reused buffer; use `length` valid bytes. Must copy if retained.
     */
    suspend fun captureLoop(onChunk: suspend (ByteArray, Int) -> Unit) = withContext(Dispatchers.IO) {
        require(hasPermission(context)) { "RECORD_AUDIO permission not granted" }

        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE_HZ, CHANNEL_CONFIG, AUDIO_FORMAT)
        val bufferSize = maxOf(minBuffer, CHUNK_BYTES * 4)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE_HZ,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize,
        )

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            error("AudioRecord failed to initialize")
        }

        recording = true
        val buffer = ByteArray(CHUNK_BYTES)

        try {
            audioRecord.startRecording()
            while (coroutineContext.isActive && recording) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    onChunk(buffer, read)
                } else if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                    break
                }
            }
        } finally {
            recording = false
            try {
                audioRecord.stop()
            } catch (_: Throwable) {
            }
            audioRecord.release()
        }
    }

    fun stop() {
        recording = false
    }
}
