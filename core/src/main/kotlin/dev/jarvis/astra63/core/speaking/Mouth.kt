package dev.jarvis.astra63.core.speaking

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.min

/** How a face looks while it says something. */
enum class Feeling { Calm, Happy, Sad, Surprised, Serious, Curious }

private fun said(words: String) = Regex(words, RegexOption.IGNORE_CASE)

/**
 * Only words that show how the speaker feels about what he says. A subject is no reason: he can explain a war or a
 * million stars with a calm face.
 */
private val FEELINGS = listOf(
    Feeling.Sad to said("\\b(?:I['’]?m (?:so |very |really |truly )?sorry|(?:so|very) sorry|sorry to hear|sorry for your loss|unfortunately|sadly|I['’]?m afraid|I couldn['’]?t|I can['’]?t|that must (?:be|have been|feel) (?:\\w+ )?(?:hard|difficult|awful|painful|tough|upsetting))\\b"),
    Feeling.Serious to said("^\\W*(?:never|do not|don['’]?t|warning)\\b|\\b(?:be (?:very )?careful|call (?:999|112|911|an ambulance|a doctor|the emergency)|see a doctor|get medical help|seek medical|is (?:very |extremely )?(?:dangerous|poisonous|toxic)|can (?:kill|poison) you|in danger)\\b"),
    Feeling.Surprised to said("^\\W*(?:wow|whoa|goodness)\\b|\\b(?:surprisingly|astonishingly|amazingly|incredibly|remarkably|believe it or not)\\b"),
    Feeling.Happy to said("^\\W*(?:hello|hi|hey|welcome|good (?:morning|afternoon|evening)|thank you|thanks|well done|congratulations|happy \\w+)\\b|^\\W*great(?: job| news| idea| question)?!|\\b(?:congratulations|well done|good news|you['’]?re (?:very |most )?welcome|(?:I['’]?m|so) (?:so |very |really )?(?:glad|happy|delighted|proud)|happy to help|haha|that['’]?s (?:great|wonderful|lovely|brilliant|fantastic))\\b"),
)
private val TO_YOU = said("\\b(?:you|your|you['’]\\w+|shall (?:I|we)|we|should I)\\b")

/** How someone looks who means this [sentence]. Most sentences are said with a calm face. */
fun feelingOf(sentence: String): Feeling {
    FEELINGS.firstOrNull { (_, words) -> words.containsMatchIn(sentence) }?.let { return it.first }
    val asks = sentence.trimEnd('"', '\'', '”', '’', ')', '*', '_', ' ', '\n').endsWith('?')
    return if (asks && TO_YOU.containsMatchIn(sentence)) Feeling.Curious else Feeling.Calm
}

/**
 * The mouth of whoever is speaking, moment by moment. The narrator fills it in as the sound is made, and a face reads it
 * for every frame it draws, from any thread.
 */
open class Mouth {
    /** @property at When the mouth has this shape, in samples from the start of the reply. */
    private class Cue(val at: Long, val shape: FloatArray)
    private class Stress(val from: Long, val to: Long)
    private class Mood(val from: Long, val feeling: Feeling)

    /** Never changed once it is here, so that it can be read without waiting. */
    private class Score(val cues: List<Cue>, val stresses: List<Stress>, val moods: List<Mood>)
    private class Clock(val sample: Long, val rate: Int, val nanos: Long)

    private val score = AtomicReference(EMPTY)
    @Volatile private var clock: Clock? = null
    private class Loud(val steps: FloatArray, val each: Int)
    @Volatile private var loud: Loud? = null

    internal fun begin(from: Long, sentence: String) {
        score.updateAndGet { Score(it.cues, it.stresses, it.moods + Mood(from, feelingOf(sentence))) }
    }

    /** Adds the sounds of [words], which begin [from] samples into the reply. Everything heard before [past] is forgotten. */
    internal fun add(from: Long, words: List<String>, sounds: List<Said>, past: Long) {
        val cues = ArrayList<Cue>()
        for (said in sounds) {
            if (said.phone == Phone.Rest && said.to == said.from) continue
            val long = said.to - said.from
            val held = said.phone == Phone.M || said.phone == Phone.P || said.phone == Phone.F || said.phone == Phone.Rest
            // Lips stay shut for the whole of an M, but only pass through the shape of a vowel.
            if (held) { cues += Cue(from + said.from + long / 5, said.phone.mouth); cues += Cue(from + said.to - long / 5, said.phone.mouth) }
            else cues += Cue(from + said.from + long / 2, said.phone.mouth)
        }
        sounds.lastOrNull()?.let { cues += Cue(from + it.to + (it.to - it.from) / 2, Phone.Rest.mouth) }
        // Longer words and numbers carry the meaning, and people nod or lift their brows on those.
        val stresses = sounds.groupBy { it.word }.filter { (word, _) -> words[word].count(Char::isLetterOrDigit) >= 6 || words[word].any(Char::isDigit) }
            .map { (_, said) -> Stress(from + said.first().from, from + said.last().to) }
        score.updateAndGet { old ->
            Score(old.cues.filter { it.at > past } + cues, old.stresses.filter { it.to > past } + stresses, old.moods.dropWhile { mood -> old.moods.any { it.from > mood.from && it.from < past } })
        }
    }

    internal fun heard(sample: Long, rate: Int) { clock = Clock(sample, rate, System.nanoTime()) }

    /** How loud the reply is, as far as it was made: one of [steps] for [each] samples, from 0 to 1. */
    internal fun sounds(steps: FloatArray, each: Int) { loud = Loud(steps, each) }

    /** How loud the voice is [ahead] ns after [nanos]. Null when nobody speaks. */
    fun loudness(ahead: Long, nanos: Long = System.nanoTime()): Float? {
        val loud = loud ?: return null
        val sample = clock?.sample(nanos, ahead) ?: return null
        return loud.steps.getOrElse((sample / loud.each).toInt()) { 0f }
    }

    internal open fun rest() {
        clock = null
        loud = null
        score.set(EMPTY)
    }

    /**
     * The mouth now: the jaw, wide, round, pressed, bitten and tongue, each from 0 to 1, then how much this word is
     * stressed, and then the number of the [Feeling]. Null when nobody speaks or the sounds aren't known yet. With [ahead] it is
     * the mouth so many ns later, for a picture that is drawn before its time.
     */
    fun now(nanos: Long = System.nanoTime(), ahead: Long = 0): FloatArray? {
        val clock = clock ?: return null
        return at(clock.sample(nanos, ahead), clock.rate)
    }

    /** The narrator looks only 25 times a second, so this goes on from there. */
    private fun Clock.sample(now: Long, ahead: Long) = sample + (min(now - nanos, LONGEST_GUESS).coerceAtLeast(0) + ahead) * rate / 1_000_000_000

    /** The mouth at one [sample] of the reply, which has [rate] of them in a second. See [now]. */
    internal fun at(sample: Long, rate: Int): FloatArray? {
        val score = score.get()
        // Lips move a little ahead of the sound.
        val at = sample + AHEAD * rate / 1_000_000_000
        val cues = score.cues
        var low = 0
        var high = cues.size
        while (low < high) { val middle = (low + high) / 2; if (cues[middle].at <= at) low = middle + 1 else high = middle }
        if (low == 0 && cues.isEmpty()) return null
        val out = FloatArray(8)
        val before = cues.getOrNull(low - 1); val after = cues.getOrNull(low)
        if (before != null && after != null) {
            val share = ((at - before.at).toFloat() / max(1, after.at - before.at)).coerceIn(0f, 1f)
            val eased = share * share * (3 - 2 * share)
            for (i in 0 until 6) out[i] = before.shape[i] + (after.shape[i] - before.shape[i]) * eased
        }
        score.stresses.firstOrNull { at in it.from..it.to }?.let { word ->
            val seconds = (at - word.from).toFloat() / rate
            out[6] = (seconds / 0.08f).coerceAtMost(1f) * (1 - (seconds - 0.12f) / 0.3f).coerceIn(0f, 1f)
        }
        out[7] = (score.moods.lastOrNull { it.from <= at }?.feeling ?: Feeling.Calm).ordinal.toFloat()
        return out
    }

    private companion object {
        val EMPTY = Score(emptyList(), emptyList(), emptyList())
        const val AHEAD = 45_000_000L
        const val LONGEST_GUESS = 120_000_000L
    }
}
