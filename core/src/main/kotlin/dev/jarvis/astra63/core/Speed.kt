package dev.jarvis.astra63.core

import java.util.Locale
import kotlin.math.roundToInt

/**
 * How evenly pictures followed each other.
 *
 * @property perSecond How many there were in a second.
 * @property work How many ms the one in the middle took to make.
 * @property worst The longest wait for one, in ms.
 * @property late The share of them that came later than they should have.
 */
data class Frames(val perSecond: Double, val work: Double, val worst: Double, val late: Double) {
    companion object {
        /** Fewer than this say nothing. */
        private const val ENOUGH = 10

        /**
         * @param gaps How many ms after the one before it each picture came.
         * @param works How many ms each took to make.
         * @param late How many came too late.
         */
        fun of(gaps: List<Double>, works: List<Double>, late: Int): Frames? {
            if (gaps.size < ENOUGH) return null
            return Frames(gaps.size * 1000 / gaps.sum(), works.middle(), gaps.max(), late.toDouble() / gaps.size)
        }
    }
}

private fun List<Double>.middle() = if (isEmpty()) 0.0 else sorted()[size / 2]

/**
 * What the speed test saw in one place of the app.
 *
 * @property ball The character and the nerves, which have a layer of the screen to themselves.
 * @property onProcessor The processor drew them, and not the graphics chip.
 * @property chipWork How many ms of the graphics chip one picture of them took. Null when it can't tell.
 * @property page Everything else: words, plates and lists. Null where nothing of that moved.
 * @property cores How many processor cores were busy with Jarvis.
 * @property chip How busy the graphics chip was, from 0 to 1. Null when the phone doesn't say.
 * @property words How many words a second the language model wrote meanwhile. Null when it had nothing to do.
 */
data class Stretch(
    val name: String, val ball: Frames?, val onProcessor: Boolean, val chipWork: Double?, val page: Frames?, val cores: Double, val chip: Double?, val words: Double? = null,
) {
    /** Somebody would see it jerk. An even 30 pictures a second are fine for the character, but not for a page under a finger. */
    val jerks get() = ball != null && (ball.perSecond < 27 || ball.late > LATE) || page != null && (page.perSecond < 50 || page.late > LATE)

    /** What most likely held it up. */
    val because get() = when {
        chip != null && chip > 0.85 -> "the graphics chip has too much to do"
        onProcessor && ball != null && ball.work > 14 -> "the processor needs ${ball.work.roundToInt()} ms to draw me"
        page != null && page.late > LATE -> "the page takes ${page.work.roundToInt()} ms to draw"
        else -> "something else holds it up"
    }

    private companion object {
        const val LATE = 0.12
    }
}

/**
 * Things about the phone that make everything slower, whatever Jarvis does.
 *
 * @property developer This copy of the app is one for looking for faults, which Android runs many times slower.
 * @property saving The battery saver is on.
 * @property hot The phone holds itself back because it is warm.
 */
data class Hindrances(val developer: Boolean = false, val saving: Boolean = false, val hot: Boolean = false)

/** The result in a sentence or a few, the most important one first. */
fun verdict(seen: List<Stretch>, hindrances: Hindrances): String {
    val jerky = seen.filter { it.jerks }
    return listOfNotNull(
        when {
            seen.isEmpty() -> "I couldn’t measure anything."
            jerky.isEmpty() -> "Everything ran smoothly."
            else -> jerky.groupBy { it.because }.entries.joinToString(" ") { (why, those) -> "${those.joinToString(" and ") { it.name }} jerked: $why." }
        },
        "This is a developer build, which is many times slower. Install the one from GitHub.".takeIf { hindrances.developer },
        "The battery saver is on and slows the phone down.".takeIf { hindrances.saving },
        "The phone is warm and holds itself back.".takeIf { hindrances.hot },
    ).joinToString(" ")
}

/** The small print of one place: what a picture costs, and where. */
val Stretch.details get() = listOfNotNull(
    ball?.let { "ball ${it.work.said} ms on the ${if (onProcessor) "processor" else "graphics chip"}".let { text -> if (onProcessor || chipWork == null) text else "ball ${chipWork.said} ms on the graphics chip" } },
    page?.let { "page ${it.work.said} ms" },
    words?.let { "${it.roundToInt()} words a second" },
).joinToString(", ")

private val Double.said get() = String.format(Locale.UK, "%.1f", this)
