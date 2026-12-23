package dev.jarvis.astra63.hearing

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Small sounds that tell an owner who can't see the screen what goes on. [notes] are in hertz. */
internal enum class Chime(private vararg val notes: Float) {
    /** He was called, and now it is the owner's turn. */
    Yes(587f, 880f),

    /** He has heard the request. */
    Got(740f);

    /** Returns when it has faded. Stays silent if the phone can't play it. */
    suspend fun play() {
        val samples = ShortArray(RATE * NOTE_MS / 1000 * notes.size + RATE * TAIL_MS / 1000)
        for ((i, note) in notes.withIndex()) {
            val from = RATE * NOTE_MS / 1000 * i
            for (at in from until samples.size) {
                val s = (at - from).toFloat() / RATE
                val value = sin(2 * PI.toFloat() * note * s) * min(1f, s * 200) * exp(-s * 18) * LOUDNESS
                samples[at] = (samples[at] + (value * Short.MAX_VALUE).toInt()).toShort()
            }
        }
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            delay(samples.size * 1000L / RATE)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // He still answers.
        } finally {
            track?.release()
        }
    }

    private companion object {
        const val RATE = 24_000
        const val NOTE_MS = 110
        const val TAIL_MS = 260
        const val LOUDNESS = 0.22f
    }
}
