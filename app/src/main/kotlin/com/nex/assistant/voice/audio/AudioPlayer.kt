package com.nex.assistant.voice.audio

import android.media.AudioAttributes
import android.media.AudioFormat
// AudioManager not required for MODE_STREAM playback
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Streams PCM16 24kHz mono model audio through Android AudioTrack (MODE_STREAM).
 * Supports immediate interruption (barge-in) via [stop].
 */
class AudioPlayer {

    companion object {
        const val SAMPLE_RATE_HZ = 24000
    }

    private var audioTrack: AudioTrack? = null
    private val lock = Any()

    fun ensureStarted() {
        synchronized(lock) {
            if (audioTrack != null) return
            val minBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuffer, SAMPLE_RATE_HZ)) // ~0.5s headroom
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.play()
            audioTrack = track
        }
    }

    suspend fun write(pcm: ByteArray, length: Int = pcm.size) = withContext(Dispatchers.IO) {
        ensureStarted()
        synchronized(lock) {
            audioTrack?.write(pcm, 0, length)
        }
    }

    /** Immediate barge-in: drop any queued audio. */
    fun stop() {
        synchronized(lock) {
            val track = audioTrack ?: return
            try {
                track.pause()
                track.flush()
                track.stop()
            } catch (_: Throwable) {
            }
            try {
                track.release()
            } catch (_: Throwable) {
            }
            audioTrack = null
        }
    }

    fun release() = stop()
}
