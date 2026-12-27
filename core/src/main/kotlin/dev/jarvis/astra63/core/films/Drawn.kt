package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.ZOOM
import kotlin.math.max
import kotlin.math.min

/**
 * What a film of a drawing is made from.
 *
 * @property told What somebody says about it, or null.
 * @property seconds How long it should be, if the owner said so.
 */
class Drawn(val picture: Picture, val told: String?, val seconds: Int?)

/**
 * What happens when in the film of a [picture]: it is drawn, somebody tells what it shows, and then it is pointed at. What
 * can be turned goes round from the beginning to the end.
 *
 * @param stops See [Frame.stops].
 * @param telling How long it takes to say what it shows, or 0.
 * @param asked How long the film should be, if the owner said so.
 */
class Course(private val picture: Picture, stops: Int, telling: Float, asked: Int?) {
    /** Whether there is time to say it. */
    val tells = telling > 0 && (asked == null || asked >= BEFORE + telling + AFTER)

    /** Everything that has to be said and drawn first is over by then. */
    private val quiet = if (tells) max(DRAWN, BEFORE + telling + AFTER) else DRAWN

    /** Whether a finger goes along everything there is. */
    val points = stops > 0 && !picture.moves && !picture.turns && picture.sliders.isEmpty()

    /** How long the film is. */
    val seconds: Float = asked?.toFloat() ?: min(
        LONGEST.toFloat(),
        when {
            points -> quiet + (stops * EACH).coerceIn(LEAST_POINTING, MOST_POINTING) + END
            ZOOM in picture.tour(1.0) -> max(DIVING, quiet + END)
            picture.moves || picture.turns || picture.sliders.isNotEmpty() -> max(USUAL, quiet + END)
            else -> max(DRAWN + 2 * END, quiet + END)
        },
    )

    /** What the picture is set to. */
    fun values(second: Float): Map<String, Double> = picture.tour(((second - BEFORE) / (seconds - BEFORE - END / 2)).toDouble().coerceIn(0.0, 1.0))

    /** How far a finger has come that goes along everything there is, from 0 to 1, or null when it isn't there. */
    fun pointing(second: Float): Double? {
        val from = if (seconds - END - quiet >= LEAST_POINTING / 2) quiet else min(DRAWN, seconds / 3)
        return if (points && second >= from && second <= seconds - END) ((second - from) / (seconds - END - from)).toDouble() else null
    }

    /** How much of it is drawn, from 0 to 1. */
    fun drawn(second: Float) = (second / min(DRAWN, seconds / 2)).coerceIn(0f, 1f)

    companion object {
        /** Somebody begins to speak after so many seconds. */
        const val BEFORE = 0.8f
        private const val AFTER = 0.5f

        /** So long it takes to draw everything, if there is time. */
        private const val DRAWN = 3f

        /** The end can be seen for so long. */
        private const val END = 1.5f
        private const val EACH = 1.7f
        private const val LEAST_POINTING = 5f
        private const val MOST_POINTING = 18f
        private const val USUAL = 12f
        private const val DIVING = 18f
    }
}
