package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.Brush
import dev.jarvis.astra63.core.images.Workshop
import dev.jarvis.astra63.core.visual.Pixels
import kotlin.math.max

/** A film that is ready to be written into a file: what is seen, and 16-bit [sound] at [Reel.RATE], left and right in turns. */
class Reel(val film: Footage, val sound: ShortArray) {
    companion object {
        const val RATE = Soundtrack.RATE
    }
}

/**
 * [film] with what is said in it, each from so many seconds on, over quiet [music].
 *
 * @param seed The same one makes the same music.
 */
fun reelOf(film: Footage, said: List<Pair<Float, Said>>, seed: Long, music: Boolean): Reel {
    val places = said.map { (from, words) -> Heard("", from, words.seconds, seed, words) }.ifEmpty { listOf(Heard("", 0f, film.seconds, seed)) }
    return Reel(film, Soundtrack(places, film.seconds, told = said.isNotEmpty(), music).make())
}

/**
 * Turns a script into a film.
 *
 * @param tell Says a sentence, or gives null when there is no voice for it.
 * @param letter Writes words as they are laid over the film from one second to another, or gives null when they can't be written.
 * @param together How many images are made at once, which takes less time and more memory.
 */
class Studio(
    private val brush: Brush, workshop: Workshop, private val together: Int, private val tell: suspend (String) -> Said?, private val letter: (words: String, from: Float, to: Float) -> Caption?,
) {
    private val distance = Distance(workshop)

    /** @param show Gets the number of the place that is being made, and its first image each time it has become clearer. */
    suspend fun make(script: Script, show: suspend (place: Int, image: Pixels) -> Unit): Reel {
        // What is told says how long each place is seen, so it comes first.
        val said = script.shots.map { shot -> shot.say?.let { tell(it) } }
        val takes = ArrayList<Take>()
        val heard = ArrayList<Heard>()
        val captions = ArrayList<Caption>()
        var from = 0f
        for ((n, shot) in script.shots.withIndex()) {
            val telling = said[n]?.seconds ?: shot.say?.let { secondsToRead(it) } ?: 0f
            val seconds = if (telling > 0) max(shot.seconds, BEFORE + telling + AFTER) else shot.seconds
            lateinit var near: FloatArray
            lateinit var moving: Moving
            val images = brush.film(shot.see, shot.seed, OTHERS, together, { image ->
                near = distance.of(image)
                moving = Moving.of(shot.see, image, near)
                if (moving.any) moving.motion(FAR) else null
            }) { image, _ -> show(n + 1, image) }
            val way = if (script.shots.size == 1) Way.Round else Way.entries[n % Way.entries.size]
            takes += Take(moving.even(images), near, moving, FAR, way, Air.of(shot.see), seconds, shot.seed)
            heard += Heard(shot.see, from, seconds, shot.seed, said[n], BEFORE)
            shot.say?.let { said -> glances(said, from + BEFORE, telling).mapNotNullTo(captions) { letter(it.words, it.from, it.to) } }
            from += seconds - Film.OVER
        }
        val film = Film(takes, captions)
        return Reel(film, Soundtrack(heard, film.seconds, script.told).make())
    }

    private companion object {
        /** So many images follow the first, and the clouds are so many cells further in each. */
        const val OTHERS = 4
        const val FAR = 1
        const val BEFORE = 0.7f
        const val AFTER = 0.9f
    }
}

/** About how long it takes to read [told]. */
fun secondsToRead(told: String) = told.length * 0.07f

/** As many [words] as can be read at a glance, and when they are said. */
class Glance(val words: String, val from: Float, val to: Float)

/** The subtitles for [told], which somebody begins to say at the second [from] and has said after so many [seconds]. */
fun glances(told: String, from: Float, seconds: Float): List<Glance> {
    val parts = glances(told)
    val letters = parts.sumOf { it.length }.toFloat()
    var at = from
    return parts.map { part ->
        val long = seconds * part.length / letters
        Glance(part, at, at + long).also { at += long }
    }
}

/** [told] in parts of at most [LINE] letters, rather cut where one would breathe. */
internal fun glances(told: String): List<String> {
    val parts = ArrayList<String>()
    var left = told.trim()
    while (left.length > LINE) {
        // The last one shouldn't be a word all alone.
        val most = if (left.length < LINE * 2) max(left.length / 2 + 6, left.length - LINE) else LINE
        val breath = left.take(LINE).indexOfLast { it in ",;:.!?" }.takeIf { it > LINE / 3 && left.length - it > LINE / 4 }
        val cut = breath?.plus(1) ?: left.take(most.coerceAtMost(LINE)).lastIndexOf(' ').takeIf { it > 0 } ?: LINE
        parts += left.take(cut).trim()
        left = left.drop(cut).trim()
    }
    if (left.isNotEmpty()) parts += left
    return parts
}

private const val LINE = 60
