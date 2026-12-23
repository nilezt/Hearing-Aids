package com.acoustitune.dsp.audiology

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Generates clinical pure tones (triple-pulsed beeps) strictly panned to Left or Right ear
 * for ISO 8253-1 style self-audiometry using Android AudioTrack.
 */
class PureToneGenerator {

    private val sampleRate = 48000
    @Volatile
    private var activeTrack: AudioTrack? = null

    fun playPulseTone(
        frequencyHz: Int,
        dBHL: Int,
        isLeftEar: Boolean,
        onComplete: () -> Unit = {}
    ) {
        stop()

        thread(name = "AcoustiTune-PureTone", isDaemon = true) {
            try {
                // Map 0..80 dB HL to safe digital amplitude (-55 dBFS .. -8 dBFS)
                val clampedDbHl = dBHL.coerceIn(0, 85)
                val dBFS = -55.0 + (clampedDbHl / 80.0) * 47.0
                val peakAmp = 10.0.pow(dBFS / 20.0).toFloat().coerceIn(0.0005f, 0.5f)

                val pulseSamples = (sampleRate * 0.22).toInt()
                val pauseSamples = (sampleRate * 0.12).toInt()
                val fadeSamples = (sampleRate * 0.015).toInt()
                val totalFrames = pulseSamples * 3 + pauseSamples * 2
                val pcm = FloatArray(totalFrames * 2)

                val angularStep = 2.0 * PI * frequencyHz / sampleRate
                val pulseStarts = intArrayOf(
                    0,
                    pulseSamples + pauseSamples,
                    (pulseSamples + pauseSamples) * 2
                )

                for (start in pulseStarts) {
                    for (i in 0 until pulseSamples) {
                        val env = when {
                            i < fadeSamples -> i.toFloat() / fadeSamples
                            i > pulseSamples - fadeSamples -> (pulseSamples - i).toFloat() / fadeSamples
                            else -> 1.0f
                        }
                        val sample = (sin(angularStep * i) * peakAmp * env).toFloat()
                        val frameIdx = (start + i) * 2
                        if (isLeftEar) {
                            pcm[frameIdx] = sample
                            pcm[frameIdx + 1] = 0.0f
                        } else {
                            pcm[frameIdx] = 0.0f
                            pcm[frameIdx + 1] = sample
                        }
                    }
                }

                val bufferSizeBytes = pcm.size * Float.SIZE_BYTES
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSizeBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                activeTrack = track
                track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                track.play()

                val durationMs = ((totalFrames.toDouble() / sampleRate) * 1000.0).toLong() + 40L
                Thread.sleep(durationMs)
            } catch (_: InterruptedException) {
                // Stopped early
            } catch (_: Throwable) {
                // Ignore AudioTrack teardown errors
            } finally {
                stop()
                onComplete()
            }
        }
    }

    fun stop() {
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            } catch (_: Throwable) {
                // Ignore release errors
            }
        }
    }
}
