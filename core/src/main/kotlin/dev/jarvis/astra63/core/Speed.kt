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
         * @param late Which of them came too late.
         */
        fun of(gaps: List<Double>, works: List<Double>, late: List<Boolean>): Frames? {
            if (gaps.size < ENOUGH) return null
            return Frames(gaps.size * 1000 / gaps.sum(), works.middle(), gaps.max(), late.count { it }.toDouble() / gaps.size)
        }

        /**
         * The same for something that isn't always moving. A long gap before a picture that came in time was a pause, in
         * which there was nothing to draw. The longest wait is then for a picture that was being made.
         */
        fun moving(gaps: List<Double>, works: List<Double>, late: List<Boolean>): Frames? {
            val pause = gaps.middle() * 1.5
            val kept = gaps.indices.filter { late[it] || gaps[it] <= pause }
            return of(kept.map(gaps::get), kept.map(works::get), kept.map(late::get))?.copy(worst = works.max())
        }
    }
}

/**
 * The fewest pictures a second there were in any half of a second or so. An average hides a moment in which everything
 * stood still. Null when there were too few to say.
 */
fun lowest(gaps: List<Double>, among: Int = 30): Double? = if (gaps.size < among) null else among * 1000 / gaps.windowed(among).maxOf { it.sum() }

/** What something had to wait for. [ms] is the longest that it did, and it did so [times] times. */
data class Delay(val what: String, val ms: Double, val times: Int)

/** Sorts out what held up the pictures that came late, the one that cost most in all first. */
fun delays(late: List<Pair<String, Double>>): List<Delay> =
    late.groupBy({ it.first }, { it.second }).map { (what, all) -> Delay(what, all.max(), all.size) to all.sum() }.sortedByDescending { it.second }.map { it.first }

private fun List<Double>.middle() = if (isEmpty()) 0.0 else sorted()[size / 2]

/**
 * What the speed test saw in one place of the app.
 *
 * @property ball The character and the nerves, which have a layer of the screen to themselves.
 * @property onProcessor The processor drew them, and not the graphics chip.
 * @property chipWork How many ms of the graphics chip one picture of them took. Null when it can't tell.
 * @property pageChip How many ms of the graphics chip one picture of [page] took, with waiting for whatever else is on the chip.
 * @property page Everything else: words, plates and lists. Null where nothing of that moved.
 * @property cores How many processor cores were busy with Jarvis.
 * @property chip How busy the graphics chip was, from 0 to 1. Null when the phone doesn't say.
 * @property chipGuessed [chip] was put together from what the app itself had on it, because the phone doesn't say.
 * @property lowest The fewest pictures of him a second in any half of a second.
 * @property fine How finely he was drawn, as a share of all points in each direction.
 * @property delays What held up the pictures that came late.
 * @property shared The share of his pictures that the graphics chip drew.
 * @property found What else there is to say about it, such as how long it took.
 * @property words How many words a second the language model wrote meanwhile. Null when it had nothing to do.
 */
data class Stretch(
    val name: String, val ball: Frames?, val onProcessor: Boolean, val chipWork: Double?, val page: Frames?, val cores: Double, val chip: Double?, val words: Double? = null,
    val pageChip: Double? = null, val found: String? = null, val chipGuessed: Boolean = false, val lowest: Double? = null, val fine: Double? = null, val delays: List<Delay>? = null, val shared: Double? = null,
) {
    /** It didn't keep to 60 pictures a second, which is what the owner wants everywhere and always. */
    val jerks get() = listOfNotNull(ball, page).any { it.perSecond < ENOUGH || it.late > LATE }

    /** What most likely held it up. */
    val because get() = delays?.firstOrNull()?.said ?: when {
        chip != null && chip > 0.85 -> "the graphics chip seems to have too much to do"
        onProcessor && ball != null && ball.work > 14 -> "the processor needs ${ball.work.roundToInt()} ms to draw me"
        page != null && page.late > LATE -> "the page takes ${page.work.roundToInt()} ms to draw"
        else -> "something else holds it up"
    }

    private companion object {
        const val LATE = 0.05
        const val ENOUGH = 57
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

private val Delay.said get() = "$what, $times times, for up to ${ms.roundToInt()} ms"

/** One of the steps between a question and its answer. */
data class Step(val what: String, val seconds: Double)

/** The result in a sentence or a few, the most important one first. [steps] are those between the end of a question and the first word of the answer. */
fun verdict(seen: List<Stretch>, hindrances: Hindrances, steps: List<Step> = emptyList()): String {
    val jerky = seen.filter { it.jerks }
    return listOfNotNull(
        when {
            seen.isEmpty() -> "I couldn’t measure anything."
            jerky.isEmpty() -> "Everything kept to 60 pictures a second."
            else -> "${jerky.dropLast(1).joinToString { it.name }}${if (jerky.size > 1) " and " else ""}${jerky.last().name} fell below 60 pictures a second."
        },
        steps.takeIf { it.isNotEmpty() }?.let { all -> "I began to answer ${all.sumOf(Step::seconds).said} s after a question. Most of that went into ${all.maxBy(Step::seconds).what}." },
        "This is a developer build, which is many times slower. Install the one from GitHub.".takeIf { hindrances.developer },
        "The battery saver is on and slows the phone down.".takeIf { hindrances.saving },
        "The phone is warm and holds itself back.".takeIf { hindrances.hot },
    ).joinToString(" ")
}

/** Where the time between a question and its answer went. */
fun List<Step>.said() = filter { it.seconds >= 0.05 }.joinToString(prefix = "From question to answer: ", postfix = ".") { "${it.seconds.said} s ${it.what}" }

/** The small print of one place: what a picture costs. The graphics chip draws the ball where it doesn't say that the processor does. */
val Stretch.details get() = listOfNotNull(
    found?.takeIf(String::isNotEmpty)?.replaceFirstChar(Char::uppercase),
    ball?.let { if (onProcessor) "ball ${it.work.said} ms on the processor" else "ball ${(chipWork ?: it.work).said} ms" },
    // Only where they took turns.
    shared?.takeIf { it in 0.05..0.95 }?.let { "${(it * 100).roundToInt()}% of the time on the chip" },
    page?.let { "page ${it.work.said} ms${pageChip?.let { chip -> ", ${chip.said} on the chip" }.orEmpty()}" },
    words?.let { "${it.roundToInt()} words/s" },
    fine?.takeIf { it < 0.99 }?.let { "at ${(it * 100).roundToInt()}% sharpness" },
    lowest?.takeIf { it < 57 }?.let { "lowest ${it.roundToInt()}/s" },
    if (jerks) "slow because $because" else delays?.firstOrNull()?.let { "late: ${it.said}" },
).joinToString(", ")

private val Double.said get() = String.format(Locale.UK, "%.1f", this)
