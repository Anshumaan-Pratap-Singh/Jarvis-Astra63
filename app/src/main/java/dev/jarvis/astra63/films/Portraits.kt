package dev.jarvis.astra63.films

import dev.jarvis.astra63.core.films.Caption
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.films.Footage
import dev.jarvis.astra63.core.films.Said
import dev.jarvis.astra63.core.films.glances
import dev.jarvis.astra63.core.speaking.Recital
import dev.jarvis.astra63.look.HisLook
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.dress
import dev.jarvis.astra63.look.figure.Files
import dev.jarvis.astra63.look.figure.Hand
import dev.jarvis.astra63.look.figure.HandGl
import dev.jarvis.astra63.look.figure.House
import dev.jarvis.astra63.look.figure.Theatre
import dev.jarvis.astra63.look.figure.Wishes
import dev.jarvis.astra63.look.room
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** What [who] says in a film, and how he looks. */
internal class Part(val who: Persona, val look: HisLook, val words: String, val recital: Recital)

/**
 * The characters themselves while they speak, one after another, each before his own colours. The processor draws them, so
 * that the app can go on moving its own on the graphics chip.
 *
 * Its frames have to be asked for in their order, and from one thread, which also has to close it.
 *
 * @param files What the characters are made of.
 * @param write Writes words over the film, from one second to another.
 */
internal class Portraits(
    private val files: Files, private val parts: List<Part>, private val threads: Int, override val size: Int = SIZE, write: (words: String, from: Float, to: Float) -> Caption,
) : Footage, AutoCloseable {
    /** When each of them begins to speak. */
    private val starts = parts.runningFold(BEFORE) { at, part -> at + part.recital.seconds + BETWEEN }
    override val seconds = starts.last() - BETWEEN + AFTER

    /** What is to be heard, and from when on. */
    val said get() = parts.mapIndexed { n, part -> starts[n] to Said(part.recital.samples, part.recital.samplesPerSecond) }
    private val captions = parts.flatMapIndexed { n, part -> glances(part.words, starts[n], part.recital.seconds).map { write(it.words, it.from, it.to) } }

    private val wishes = Wishes().apply {
        area = floatArrayOf(WIDE * MIDDLE, WIDE * REACH, WIDE * FLOOR, 0f)
        words = floatArrayOf(0f, WIDE * WORDS)
        looks = parts.associate { it.who.name to it.look }
    }

    /** How far the voice of the one who speaks has come. */
    private var speaking: Recital? = null
    private var second = 0f

    private val house = object : House {
        override val loudness get() = speaking?.loudness(second) ?: 0f
        override val mouth get() = speaking?.mouth(second)
        override val alone get() = true
        override fun tapped() = Unit
    }

    private val drawer = lazy { HandGl(threads) }
    private val theatre by lazy { Theatre(drawer.value, files, wishes, house).apply { size(size, size, WIDE, WIDE) } }
    private val image = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.BIG_ENDIAN)
    private var shown = -1
    private var ms = 0.0

    override fun draw(frame: Int, into: IntArray) {
        val now = frame / Film.RATE.toFloat()
        // The next one is there a moment before he begins.
        val n = starts.indexOfLast { now >= it - BETWEEN / 2 }.coerceIn(parts.indices)
        if (n != shown) {
            shown = n
            appear(parts[n])
        }
        second = now - starts[n]
        speaking = parts[n].recital.takeIf { second in 0f..it.seconds }
        wishes.pose = if (speaking != null) "speak" else "idle"
        step()
        image.clear()
        Hand.pixels(drawer.value.self, image)
        image.asIntBuffer().get(into)
        // From red, green, blue and how much, to how much, red, green and blue.
        for (i in into.indices) into[i] = into[i] ushr 8 or (0xFF shl 24)
        for (caption in captions) caption.lay(now, size, into)
    }

    /** He doesn't come in, he is there. */
    private fun appear(part: Part) {
        wishes.dress(part.who, part.who.room(part.look))
        wishes.pose = "idle"
        speaking = null
        repeat(COMING) { step() }
    }

    private fun step() {
        ms += 1000.0 / Film.RATE
        theatre.enter()
        theatre.frame(ms)
    }

    override fun close() {
        if (drawer.isInitialized()) drawer.value.close()
    }

    companion object {
        const val SIZE = 1080

        /** How wide the film is in dp, about as wide as a phone. */
        private const val WIDE = 360f

        /** Where his middle is, how far he reaches from it, and where he fades out, as shares of that. */
        private const val MIDDLE = 0.425f
        private const val REACH = 0.325f
        private const val FLOOR = 0.93f

        /** The lines behind him keep quiet below this, where the subtitles are. */
        private const val WORDS = 0.82f

        private const val BEFORE = 0.6f
        private const val BETWEEN = 0.6f
        private const val AFTER = 1f

        /** After so many frames he has come in and taken his place. */
        private const val COMING = 75
    }
}
