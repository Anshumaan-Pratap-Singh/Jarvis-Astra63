package dev.jarvis.astra63.core.speaking

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Carries speech between two processes through a pipe. A pipe also ends when the other side crashes, so a reply is
 * only complete if it ends with [done]. Everything else throws [IOException].
 */
class SpeechWriter(private val output: DataOutputStream) {
    fun ready(pace: Float) {
        output.writeByte(READY)
        output.writeFloat(pace)
        output.flush()
    }

    fun say(utterance: Utterance) {
        when (utterance) {
            is Utterance.Word -> {
                output.writeByte(WORD)
                output.writeInt(utterance.at)
                output.writeInt(utterance.sample)
            }
            is Utterance.Sound -> {
                val bytes = ByteBuffer.allocate(utterance.samples.size * 2)
                bytes.asShortBuffer().put(utterance.samples)
                output.writeByte(SOUND)
                output.writeInt(utterance.samplesPerSecond)
                output.writeInt(utterance.samples.size)
                output.write(bytes.array())
            }
        }
        output.flush()
    }

    fun done() {
        output.writeByte(DONE)
        output.flush()
    }
}

class SpeechReader(private val input: DataInputStream) {
    /** How many seconds of speech the voice makes in one second. */
    fun ready(): Float {
        if (input.readByte().toInt() != READY) throw IOException("The voice sent something unexpected")
        return input.readFloat()
    }

    /** The next part, or null when the text is finished. */
    fun next(): Utterance? = when (input.readByte().toInt()) {
        WORD -> Utterance.Word(input.readInt(), input.readInt())
        SOUND -> {
            val rate = input.readInt()
            val count = input.readInt()
            if (rate !in 1..192_000 || count !in 0..rate * 120) throw IOException("The voice sent something unexpected")
            val bytes = ByteArray(count * 2)
            input.readFully(bytes)
            Utterance.Sound(ShortArray(count).also { ByteBuffer.wrap(bytes).asShortBuffer().get(it) }, rate)
        }
        DONE -> null
        else -> throw IOException("The voice sent something unexpected")
    }
}

private const val READY = 1
private const val WORD = 2
private const val SOUND = 3
private const val DONE = 4
