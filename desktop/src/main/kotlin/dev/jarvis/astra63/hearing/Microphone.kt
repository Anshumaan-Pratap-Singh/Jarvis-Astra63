package dev.jarvis.astra63.hearing

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.MicrophoneWatch
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.droid.content.Context
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine
import kotlinx.coroutines.delay

/** The microphone that the PC uses for everything. Its sound only ever lives in memory. */
internal class Microphone private constructor(private val line: TargetDataLine) : Sound, AutoCloseable {
    private val watch = MicrophoneWatch(now())
    private var bytes = ByteArray(0)

    /** Fills [samples], waiting without blocking a thread so that cancelling takes effect at once. */
    override suspend fun read(samples: ShortArray) {
        if (bytes.size < samples.size * 2) bytes = ByteArray(samples.size * 2)
        var filled = 0
        while (filled < samples.size) {
            val ready = minOf(line.available() / 2, samples.size - filled)
            val count = if (!line.isOpen) -1 else if (ready <= 0) 0 else line.read(bytes, 0, ready * 2) / 2
            for (i in 0 until count) samples[filled + i] = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
            watch.onRead(count, (filled until filled + count).any { samples[it].toInt() != 0 }, now())
            filled += count.coerceAtLeast(0)
            if (filled < samples.size) delay(10)
        }
    }

    override suspend fun end() = close()

    override fun close() {
        line.stop()
        line.close()
    }

    companion object {
        private fun now() = System.nanoTime() / 1_000_000

        /** Long enough to lose nothing while the recogniser catches up. */
        private const val BUFFER_BYTES = 4 * SAMPLE_RATE * Short.SIZE_BYTES
        private val FORMAT = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)

        /** A PC has nothing that takes echo or his own voice out of the sound, so the rest makes no difference here. */
        @Suppress("UNUSED_PARAMETER")
        fun open(context: Context, effects: Boolean = true, duringSpeech: Boolean = false): Microphone {
            val line = try {
                (AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, FORMAT)) as TargetDataLine).apply { open(FORMAT, BUFFER_BYTES) }
            } catch (none: IllegalArgumentException) {
                throw PartFailure(NONE, none)
            } catch (busy: LineUnavailableException) {
                throw PartFailure(MicrophoneWatch.BUSY, busy)
            } catch (forbidden: SecurityException) {
                throw PartFailure(MicrophoneWatch.BUSY, forbidden)
            }
            line.start()
            return Microphone(line)
        }

        private const val NONE = "I can’t find a microphone on this PC. Connect one, and try again."
    }
}
