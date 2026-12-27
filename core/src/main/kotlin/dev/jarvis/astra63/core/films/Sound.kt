package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.pattern
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh

// What is heard in a film. Every sound is worked out here, so that nothing has to be downloaded and nobody else owns it.

/** Something that was said, as 16-bit sound on one channel. */
class Said(val samples: ShortArray, val samplesPerSecond: Int) {
    val seconds get() = samples.size / samplesPerSecond.toFloat()
}

/** A place in a film as the ear knows it. [said] begins [before] seconds after the place comes into view. */
class Heard(val see: String, val from: Float, val seconds: Float, val seed: Long, val said: Said? = null, val before: Float = 0f)

/** What makes a sound in a place. */
internal enum class Noise(words: String, unless: String? = null) {
    Rain("rain(?!bow)\\w*|drizzle|downpour|monsoon|thunder\\w*|(?:rain ?)?storm\\w*|tempest|hurricane", "snow\\w*|sand ?storm|dust storm"),
    Thunder("thunder\\w*|lightning|storm\\w*|tempest|hurricane", "snow\\w*|sand ?storm|dust storm"),
    Wind("winds?|windy|snow\\w*|blizzard|storm\\w*|mountains?|deserts?|sky|flying|balloon|cliffs?|hills?|arctic|antarctic\\w*|ruins?|tundra|mars|sails?", "under ?water|indoors|room|library"),
    Waves("sea|seas|ocean|waves?|beach|coast|shore|bay|surf\\w*|ship|ships|boat|sailing|harbou?r|island|lighthouse|pier|pirate", "under ?water|space ?ship|reef"),
    River("rivers?|stream|brook|waterfalls?|fountain|cascade|canal"),
    Fire("fire|camp ?fire|bonfire|fireplace|flames?|burning|torch(?:es)?|lava|volcan\\w+|forge|dragons?"),
    Birds("forests?|woods?|garden|meadow|park|fields?|jungle|trees?|farm|village|blossoms?|spring", "night|snow\\w*|winter|storm\\w*|dark|moon\\w*|under ?water|burning|volcan\\w+"),
    Crickets("night|moonlight|moonlit|stars|starry", "snow\\w*|winter|city|street|sea|ocean|storm\\w*|space|moon(?!l)|under ?water|room|rain\\w*|volcan\\w+|astronaut|arctic|ship"),
    Deep("under ?water|coral|reef|aquarium|submarine|deep sea|seabed"),
    Street("street|city|traffic|market|neon|downtown|crowd\\w*|station|cars?");

    private val words = Regex("\\b(?:$words)\\b", RegexOption.IGNORE_CASE)
    private val unless = unless?.let { Regex("\\b(?:$it)\\b", RegexOption.IGNORE_CASE) }

    companion object {
        fun of(description: String) = entries.filter { it.words.containsMatchIn(description) && it.unless?.containsMatchIn(description) != true }
    }
}

/**
 * The sound of a whole film, on two channels.
 *
 * @param told Whether it has a story, and so music as well.
 * @param plays Whether there may be music at all.
 */
internal class Soundtrack(private val places: List<Heard>, private val seconds: Float, private val told: Boolean, private val plays: Boolean = true) {
    private val length = (seconds * RATE).toInt()
    private val sides = Array(2) { FloatArray(length) }

    /** 16-bit sound, left and right in turns. */
    fun make(): ShortArray {
        val quiet = places.all { Noise.of(it.see).isEmpty() }
        for (place in places) for (noise in Noise.of(place.see)) add(noise, place)
        if (plays && (told || quiet)) music(if (told) 0.75f else 1f)
        duck()
        for (place in places) place.said?.let { say(it, place.from + place.before) }
        val all = ShortArray(length * 2)
        for (at in 0 until length) {
            val fade = smooth(0f, 0.6f, at / RATE.toFloat()) * smooth(0f, 1.2f, (length - at) / RATE.toFloat())
            for (side in 0..1) all[at * 2 + side] = (tanh(sides[side][at] * 1.1f) * fade * 32_000).toInt().toShort()
        }
        return all
    }

    /** What is told has to be understood, so everything else becomes quieter for as long. */
    private fun duck() {
        val spoken = places.mapNotNull { place -> place.said?.let { (place.from + place.before) to (place.from + place.before + it.seconds) } }
        if (spoken.isEmpty()) return
        for (at in 0 until length) {
            val second = at / RATE.toFloat()
            var share = 0f
            for ((from, to) in spoken) share = max(share, smooth(from - 0.35f, from, second) * (1 - smooth(to, to + 0.6f, second)))
            for (side in sides) side[at] *= 1 - 0.6f * share
        }
    }

    private fun say(said: Said, from: Float) {
        // As loud as a voice should be, however loud it was made.
        val loud = said.samples.maxOfOrNull { abs(it.toInt()) }?.coerceAtLeast(1) ?: return
        val gain = 0.72f / loud
        val start = (from * RATE).toInt()
        val step = said.samplesPerSecond / RATE.toFloat()
        for (at in 0 until min((said.samples.size / step).toInt() - 1, length - start)) {
            val place = at * step
            val one = place.toInt()
            val value = (said.samples[one] + (said.samples[min(one + 1, said.samples.size - 1)] - said.samples[one]) * (place - one)) * gain
            for (side in sides) side[start + at] += value
        }
    }

    // ---- Noises ----

    private fun add(noise: Noise, place: Heard) {
        val start = (place.from * RATE).toInt()
        val count = min((place.seconds * RATE).toInt(), length - start)
        val into = Array(2) { FloatArray(count.coerceAtLeast(0)) }
        val random = Random(place.seed * 31 + noise.ordinal)
        when (noise) {
            Noise.Rain -> rain(into, random)
            Noise.Thunder -> for (strike in Air.strikes(place.seed)) thunder(into, random, strike + 0.35f)
            Noise.Wind -> wind(into, random)
            Noise.Waves -> waves(into, random)
            Noise.River -> river(into, random)
            Noise.Fire -> fire(into, random)
            Noise.Birds -> birds(into, random)
            Noise.Crickets -> crickets(into)
            Noise.Deep -> deep(into, random)
            Noise.Street -> street(into, random)
        }
        for (at in 0 until count) {
            // One place is heard to go while the next one comes, as it is seen.
            val here = smooth(0f, Film.OVER, at / RATE.toFloat()) * smooth(0f, Film.OVER, (count - at) / RATE.toFloat())
            for (side in 0..1) sides[side][start + at] += into[side][at] * here
        }
    }

    private fun rain(into: Array<FloatArray>, random: Random) {
        for (side in into) {
            val low = Low(7_000f)
            val high = Low(900f)
            for (at in side.indices) {
                val fine = low.next(random.white())
                side[at] += (fine - high.next(fine)) * 0.16f
            }
        }
        pings(into, random, perSecond = 45f) { side, at, share -> ping(side, at, 1_800f + 3_200f * random.nextFloat(), 0.006f, 0.05f * share) }
    }

    private fun thunder(into: Array<FloatArray>, random: Random, from: Float) {
        val start = (from * RATE).toInt()
        val claps = List(6) { it * 0.28f + 0.3f * random.nextFloat() to 1f - it * 0.13f }
        for (side in into) {
            val low = Low(140f)
            val lower = Low(220f)
            for (at in start until min(side.size, start + RATE * 5)) {
                val second = (at - start) / RATE.toFloat()
                var loud = 0f
                for ((begins, much) in claps) if (second > begins) loud += much * smooth(0f, 0.05f, second - begins) * exp(-(second - begins) * 1.7f)
                side[at] += lower.next(low.next(random.white())) * loud * 2.8f
            }
        }
    }

    private fun wind(into: Array<FloatArray>, random: Random) {
        val shift = random.nextFloat() * 50
        for ((n, side) in into.withIndex()) {
            val band = Band()
            val low = Low(1_200f)
            for (at in side.indices) {
                val second = at / RATE.toFloat() + shift + n * 0.4f
                val gust = 0.5f + 0.28f * sin(second * 0.83f) + 0.22f * sin(second * 1.91f + 1)
                if (at % 32 == 0) band.at(260f + 520f * gust, 2.2f)
                side[at] += band.next(low.next(random.white())) * (0.15f + 0.85f * gust * gust) * 0.55f
            }
        }
    }

    private fun waves(into: Array<FloatArray>, random: Random) {
        val shift = random.nextFloat() * 6
        for ((n, side) in into.withIndex()) {
            val low = Low(500f)
            val deep = Low(180f)
            for (at in side.indices) {
                val second = at / RATE.toFloat() + shift + n * 0.35f
                var loud = 0f
                for ((every, begins) in listOf(6.7f to 0f, 9.1f to 3.8f)) {
                    // It gathers, breaks, and runs out over the sand.
                    val part = ((second + begins) % every) / every
                    loud += if (part < 0.35f) (part / 0.35f).pow(2.2f) else exp(-(part - 0.35f) * 4.2f)
                }
                if (at % 32 == 0) low.at(350f + 2_600f * min(1f, loud))
                val white = random.white()
                side[at] += low.next(white) * (0.05f + 0.26f * loud) + deep.next(white) * 0.5f * (0.3f + 0.4f * loud)
            }
        }
    }

    private fun river(into: Array<FloatArray>, random: Random) {
        for (side in into) {
            val low = Low(3_200f)
            val high = Low(500f)
            val band = Band()
            var now = 900f
            for (at in side.indices) {
                if (at % 900 == 0) now += ((500f + 1_500f * random.nextFloat()) - now) * 0.4f
                if (at % 32 == 0) band.at(now, 6f)
                val white = random.white()
                val fine = low.next(white)
                side[at] += (fine - high.next(fine)) * 0.12f + band.next(white) * 0.05f
            }
        }
    }

    private fun fire(into: Array<FloatArray>, random: Random) {
        for (side in into) {
            val low = Low(160f)
            for (at in side.indices) side[at] += low.next(random.white()) * 0.75f * (0.75f + 0.25f * sin(at / RATE.toFloat() * 2.3f))
        }
        pings(into, random, perSecond = 11f) { side, at, share ->
            val long = 0.002f + 0.012f * random.nextFloat()
            val loud = 0.5f * share * share * share
            for (n in 0 until min((long * 5 * RATE).toInt(), side.size - at)) side[at + n] += random.white() * loud * exp(-n / (long * RATE))
        }
    }

    private fun birds(into: Array<FloatArray>, random: Random) {
        for (side in into) {
            // The leaves around them.
            val low = Low(1_500f)
            for (at in side.indices) side[at] += low.next(random.white()) * 0.035f * (1 + 0.5f * sin(at / RATE.toFloat() * 0.7f))
        }
        var second = 0.4f + random.nextFloat()
        while (second * RATE < into[0].size) {
            val height = 2_600f + 1_900f * random.nextFloat()
            val aside = 0.15f + 0.7f * random.nextFloat()
            val loud = 0.08f + 0.10f * random.nextFloat()
            val rises = 300f * (random.nextFloat() * 2 - 0.7f)
            repeat(2 + random.nextInt(5)) { n ->
                val long = 0.05f + 0.07f * random.nextFloat()
                val from = (second * RATE).toInt()
                var turn = 0f
                for (at in 0 until min((long * RATE).toInt(), into[0].size - from)) {
                    val share = at / (long * RATE)
                    turn += 2 * PI.toFloat() * (height + rises * n + 700f * sin(share * PI.toFloat()) * if (n % 2 == 0) 1 else -1) / RATE
                    val value = sin(turn) * sin(share * PI.toFloat()).pow(1.5f) * loud
                    into[0][from + at] += value * (1 - aside)
                    into[1][from + at] += value * aside
                }
                second += long + 0.03f + 0.05f * random.nextFloat()
            }
            second += 0.9f + 2.2f * random.nextFloat()
        }
    }

    private fun crickets(into: Array<FloatArray>) {
        for ((n, side) in into.withIndex()) for (at in side.indices) {
            val second = at / RATE.toFloat() + n * 0.31f
            val chirp = second % (0.62f + n * 0.05f)
            val pulse = if (chirp < 0.16f) sin(chirp / 0.16f * 3 * PI.toFloat()).pow(2) else 0f
            side[at] += sin(2 * PI.toFloat() * (4_300f + n * 260f) * (second % 1f)) * pulse * 0.04f
        }
    }

    private fun deep(into: Array<FloatArray>, random: Random) {
        for (side in into) {
            val low = Low(220f)
            val lower = Low(300f)
            for (at in side.indices) side[at] += lower.next(low.next(random.white())) * 0.9f
        }
        pings(into, random, perSecond = 3f) { side, at, share ->
            repeat(1 + random.nextInt(4)) { n ->
                val from = at + (n * 0.07f * RATE).toInt()
                val height = 280f + 500f * random.nextFloat()
                var turn = 0f
                for (k in 0 until min((0.09f * RATE).toInt(), side.size - from)) {
                    val part = k / (0.09f * RATE)
                    turn += 2 * PI.toFloat() * height * (1 + 1.1f * part) / RATE
                    side[from + k] += sin(turn) * exp(-part * 4f) * min(1f, part * 20) * 0.10f * share
                }
            }
        }
    }

    private fun street(into: Array<FloatArray>, random: Random) {
        val shift = random.nextFloat() * 20
        for ((n, side) in into.withIndex()) {
            val low = Low(260f)
            val passing = Low(900f)
            for (at in side.indices) {
                val second = at / RATE.toFloat() + shift
                // A car goes from one ear to the other.
                val car = exp(-(((second % 5.3f) - 2.6f + (n - 0.5f) * 0.8f) / 0.8f).pow(2))
                val white = random.white()
                side[at] += low.next(white) * 0.55f + passing.next(white) * 0.10f * car
            }
        }
    }

    /** Calls [act] at random moments, with how loud it should be then. */
    private inline fun pings(into: Array<FloatArray>, random: Random, perSecond: Float, act: (side: FloatArray, at: Int, share: Float) -> Unit) {
        repeat((into[0].size / RATE.toFloat() * perSecond).toInt()) { act(into[random.nextInt(2)], random.nextInt(into[0].size), random.nextFloat()) }
    }

    private fun ping(side: FloatArray, at: Int, height: Float, long: Float, loud: Float) {
        for (n in 0 until min((long * 6 * RATE).toInt(), side.size - at)) side[at + n] += sin(2 * PI.toFloat() * height * n / RATE) * exp(-n / (long * RATE)) * loud
    }

    // ---- Music ----

    /** Slow chords, and a few notes that wander through them. */
    private fun music(loud: Float) {
        val dark = places.any { gloomy.containsMatchIn("${it.see} ") }
        val random = Random(places.first().seed)
        val key = (if (dark) 45 else 48) + random.nextInt(5)
        val chords = if (dark) listOf(listOf(0, 7, 12, 15), listOf(-4, 3, 8, 15), listOf(3, 10, 15, 19), listOf(-2, 5, 10, 14)) else listOf(listOf(0, 7, 14, 16), listOf(-3, 4, 12, 16), listOf(5, 9, 12, 19), listOf(-5, 7, 11, 14))
        val dry = Array(2) { FloatArray(length) }
        val beats = (seconds / BEAT).toInt() + 1
        for (n in 0..beats / BEATS) {
            val chord = chords[n % chords.size]
            for ((voice, tone) in chord.withIndex()) pad(dry, pitch(key + tone), n * BEATS * BEAT, voice)
        }
        for (beat in 0 until beats * 2) {
            // Not every note is played, or it would be a machine.
            if (beat % 8 != 0 && random.nextFloat() < 0.42f) continue
            val chord = chords[beat / (2 * BEATS) % chords.size]
            pluck(dry, pitch(key + 24 + chord[random.nextInt(chord.size)] - if (random.nextFloat() < 0.3f) 12 else 0), beat * BEAT / 2, 0.3f + 0.4f * random.nextFloat(), 0.07f + 0.05f * random.nextFloat())
        }
        for (side in 0..1) hall(dry[side], side).forEachIndexed { at, value -> sides[side][at] += value * loud }
    }

    private fun pitch(key: Int) = 440f * 2f.pow((key - 69) / 12f)

    private fun pad(into: Array<FloatArray>, height: Float, from: Float, voice: Int) {
        val start = (from * RATE).toInt()
        val long = BEATS * BEAT + 1.6f
        for ((n, side) in into.withIndex()) {
            val one = height * (1 + 0.0016f * (n * 2 - 1)) / RATE
            val two = height * (1 - 0.0021f * (n * 2 - 1)) / RATE
            for (at in 0 until min((long * RATE).toInt(), length - start)) {
                val second = at / RATE.toFloat()
                val share = smooth(0f, 1.5f, second) * smooth(0f, 1.5f, long - second)
                val bright = 0.30f + 0.12f * sin(second * 0.9f + voice)
                side[start + at] += (soft(at * one, bright) + soft(at * two, bright)) * share * 0.022f
            }
        }
    }

    /** One round of a tone with a few overtones. */
    private fun soft(rounds: Float, bright: Float): Float {
        val turn = (rounds - rounds.toInt()) * 2 * PI.toFloat()
        return sin(turn) + bright * sin(2 * turn) + bright * bright * sin(3 * turn)
    }

    private fun pluck(into: Array<FloatArray>, height: Float, from: Float, aside: Float, loud: Float) {
        val start = (from * RATE).toInt()
        for (at in 0 until min(RATE * 3, length - start)) {
            val second = at / RATE.toFloat()
            val turn = 2 * PI.toFloat() * ((height * second) % 1f)
            val value = (sin(turn) * exp(-second * 2.2f) + 0.4f * sin(2 * turn) * exp(-second * 4.5f) + 0.12f * sin(3 * turn) * exp(-second * 8f)) * min(1f, second * 250) * loud
            into[0][start + at] += value * (1 - aside)
            into[1][start + at] += value * aside
        }
    }

    /** What comes back from the walls of a large room. */
    private fun hall(dry: FloatArray, side: Int): FloatArray {
        val wet = FloatArray(dry.size)
        for (delay in intArrayOf(1_687, 1_931, 2_053, 2_251)) {
            val back = FloatArray(delay + side * 37)
            var dull = 0f
            for (at in dry.indices) {
                val place = at % back.size
                val old = back[place]
                dull += (old - dull) * 0.55f
                back[place] = dry[at] + dull * 0.84f
                wet[at] += old * 0.25f
            }
        }
        for (delay in intArrayOf(347, 113)) {
            val back = FloatArray(delay)
            for (at in wet.indices) {
                val place = at % delay
                val old = back[place]
                val now = wet[at] + old * 0.6f
                back[place] = now
                wet[at] = old - now * 0.6f
            }
        }
        return FloatArray(dry.size) { dry[it] + wet[it] * 0.5f }
    }

    companion object {
        const val RATE = 44_100
        private const val BEAT = 0.9f
        private const val BEATS = 4
        private val gloomy = pattern("""\b(?:scary|dark|storm\w*|empty|ghosts?|haunted|night|war|battle|lonely|alone|horror|eerie|shadows?|ruins?|volcan\w+|cold|fog|mist)\b""")
    }
}

private fun Random.white() = nextFloat() * 2 - 1

/** Lets only what is lower than a height through. */
private class Low(height: Float) {
    private var share = 0f
    private var now = 0f

    init {
        at(height)
    }

    fun at(height: Float) {
        share = 1 - exp(-2 * PI.toFloat() * height / Soundtrack.RATE)
    }

    fun next(value: Float): Float {
        now += (value - now) * share
        return now
    }
}

/** Lets only what is near a height through. */
private class Band {
    private var g = 0f
    private var k = 0f
    private var one = 0f
    private var two = 0f

    fun at(height: Float, narrow: Float) {
        g = tan(PI.toFloat() * height / Soundtrack.RATE)
        k = 1 / narrow
    }

    fun next(value: Float): Float {
        val a = 1 / (1 + g * (g + k))
        val high = (value - two) * g
        val band = a * (one + high)
        val low = two + g * band
        one = 2 * band - one
        two = 2 * low - two
        return band
    }
}
