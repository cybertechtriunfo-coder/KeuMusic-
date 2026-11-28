/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Original synthesized hologram startup sound
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * A short, locally synthesized cybernetic boot signature.
 * It has no network dependency and adds no bundled audio file to the APK.
 */
internal object KeuHologramStartupSound {
    private const val SAMPLE_RATE = 24_000
    private const val DURATION_MS = 2_250

    suspend fun play(context: Context) {
        withContext(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val samples = synthesize()
                val minBuffer = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(samples.size * 2)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuffer)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                if (written > 0) {
                    track.play()
                    delay(DURATION_MS.toLong())
                }
            } catch (_: Exception) {
                // A sound-device failure must never prevent the welcome message.
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.release()
                } catch (_: Exception) {
                    // Ignore cleanup failures during activity shutdown.
                }
            }
        }
    }

    private fun synthesize(): ShortArray {
        val count = SAMPLE_RATE * DURATION_MS / 1_000
        val output = ShortArray(count)
        val twoPi = 2.0 * PI
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val value = when {
                t < 0.72 -> {
                    val p = t / 0.72
                    val envelope = (sin(PI * p).coerceAtLeast(0.0)).toFloat()
                    val sweep = 92.0 + 78.0 * p
                    0.28 * envelope * sin(twoPi * sweep * t) +
                        0.12 * envelope * sin(twoPi * (sweep * 2.01) * t)
                }
                t < 1.58 -> {
                    val p = (t - 0.72) / 0.86
                    val envelope = (sin(PI * p).coerceAtLeast(0.0)).toFloat()
                    val rising = 310.0 + 520.0 * p
                    0.20 * envelope * sin(twoPi * rising * t) +
                        0.09 * envelope * sin(twoPi * (rising * 1.503) * t)
                }
                else -> {
                    val p = (t - 1.58) / 0.67
                    val envelope = (1.0 - p).coerceIn(0.0, 1.0)
                    val shimmer = sin(twoPi * 1_180.0 * t) +
                        0.48 * sin(twoPi * 1_770.0 * t) +
                        0.22 * sin(twoPi * 2_360.0 * t)
                    0.12 * envelope * shimmer
                }
            }
            val fadeIn = (t / 0.035).coerceIn(0.0, 1.0)
            val fadeOut = ((DURATION_MS / 1_000.0 - t) / 0.10).coerceIn(0.0, 1.0)
            output[i] = (value * fadeIn * fadeOut * 0.72 * Short.MAX_VALUE)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return output
    }
}
