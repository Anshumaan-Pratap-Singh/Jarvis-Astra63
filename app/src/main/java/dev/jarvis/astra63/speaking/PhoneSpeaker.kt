package dev.jarvis.astra63.speaking

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Build
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.speaking.Loudspeaker
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Plays 16-bit sound on one channel without a break, as long as more arrives in time. */
internal class PhoneSpeaker(samplesPerSecond: Int, attributes: AudioAttributes) : Loudspeaker {
    private val queue = LinkedBlockingQueue<ShortArray>()
    @Volatile private var closed = false

    private val track = try {
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(samplesPerSecond).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val least = AudioTrack.getMinBufferSize(samplesPerSecond, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
            // A quarter of a second of two-byte samples, so that a busy phone doesn't make the sound stutter.
            .setBufferSizeInBytes(maxOf(least * 2, samplesPerSecond / 4 * 2)).build()
            .also {
                // Android otherwise waits for a full buffer before it makes any sound.
                if (Build.VERSION.SDK_INT >= 31) it.setStartThresholdInFrames(samplesPerSecond / 20)
                it.play()
            }
    } catch (error: RuntimeException) {
        throw PartFailure("Your phone couldn’t play Saraswati’s voice. The reply is on your screen.", error)
    }

    private val feeder = thread(name = "jarvis-speaker") {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
        try {
            while (!closed) {
                val samples = queue.poll(100, TimeUnit.MILLISECONDS) ?: continue
                var from = 0
                while (from < samples.size && !closed) {
                    val written = track.write(samples, from, samples.size - from)
                    if (written < 0) return@thread // The narrator notices that nothing more is heard.
                    from += written
                }
            }
        } catch (_: InterruptedException) {
            // Closed while waiting for more sound.
        } catch (_: IllegalStateException) {
            // Closed in the middle of a write.
        } finally {
            track.release()
        }
    }

    override fun play(samples: ShortArray) {
        queue += samples
    }

    override fun heard(): Long = try {
        track.playbackHeadPosition.toLong() and 0xffffffffL
    } catch (_: IllegalStateException) {
        0
    }

    private val stamp = AudioTimestamp()

    /** Android takes sound well before anyone hears it, above all with wireless headphones. */
    override fun sounding(): Long {
        val taken = heard()
        try {
            if (!track.getTimestamp(stamp)) return taken
        } catch (_: IllegalStateException) {
            return taken
        }
        val since = System.nanoTime() - stamp.nanoTime
        val now = stamp.framePosition + since * track.sampleRate / 1_000_000_000
        // Some phones report nonsense while the sound starts or after a pause.
        return if (since in 0..2_000_000_000L && now in taken - track.sampleRate..taken) now else taken
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            // Also wakes the feeder from a write.
            track.pause()
            track.flush()
        } catch (_: IllegalStateException) {
            // Already released.
        }
        feeder.interrupt()
    }
}
