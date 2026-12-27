package dev.jarvis.astra63.speaking

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.speaking.Loudspeaker
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/** Plays 16-bit sound on one channel without a break, as long as more arrives in time, on what the PC uses for all its sound. */
internal class PcSpeaker(samplesPerSecond: Int) : Loudspeaker {
    private val queue = LinkedBlockingQueue<ShortArray>()
    @Volatile private var closed = false

    private val line: SourceDataLine = try {
        val format = AudioFormat(samplesPerSecond.toFloat(), 16, 1, true, false)
        (AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, format)) as SourceDataLine).apply {
            // A quarter of a second of two-byte samples, so that a busy PC doesn't make the sound stutter.
            open(format, samplesPerSecond / 4 * 2)
            start()
        }
    } catch (none: IllegalArgumentException) {
        throw PartFailure(NONE, none)
    } catch (busy: LineUnavailableException) {
        throw PartFailure(NONE, busy)
    }

    init {
        thread(name = "jarvis-speaker", isDaemon = true, priority = Thread.MAX_PRIORITY) {
            try {
                while (!closed) {
                    val samples = queue.poll(100, TimeUnit.MILLISECONDS) ?: continue
                    val bytes = ByteArray(samples.size * 2) { (samples[it / 2].toInt() shr (it % 2 * 8)).toByte() }
                    var from = 0
                    while (from < bytes.size && !closed) {
                        // The narrator notices when nothing more is heard.
                        val written = line.write(bytes, from, bytes.size - from)
                        if (written <= 0) break
                        from += written
                    }
                }
            } finally {
                line.close()
            }
        }
    }

    override fun play(samples: ShortArray) {
        queue += samples
    }

    override fun heard(): Long = line.longFramePosition

    override fun close() {
        if (closed) return
        closed = true
        // Also wakes the other thread from a write.
        line.stop()
        line.flush()
    }

    private companion object {
        const val NONE = "This PC has nothing to play my voice with just now. The reply is on your screen."
    }
}
