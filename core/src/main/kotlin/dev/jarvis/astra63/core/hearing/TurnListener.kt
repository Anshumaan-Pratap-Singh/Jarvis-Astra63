package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.language.languageOf
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.FutureTask

/** Scores each window of [WINDOW_SAMPLES] from 0 (no speech) to 1 (speech). */
interface SpeechDetector {
    fun probability(window: FloatArray): Float
    fun reset()
}

/** Turns one spoken turn into words as the audio arrives. */
interface Recogniser {
    /** Forgets the previous turn. */
    fun start()

    /** Returns the words so far. */
    fun accept(samples: FloatArray): String

    /** Uses up the audio still waiting and returns the final words. */
    fun finish(): String
}

/** Hears a whole turn again once it is over. Slower than a [Recogniser], and makes fewer mistakes. */
fun interface SecondHearing {
    fun hear(samples: FloatArray): String

    /** The same for a turn in which the first hearing found no words at all: nothing, unless this one is sure of its own. */
    fun hearIfSure(samples: FloatArray) = hear(samples)

    /** Whether it can leave out what somebody else said, which a [Recogniser] writes down as well. */
    val knowsTheOwner: Boolean get() = false

    /** A turn has begun. */
    fun begin() = Unit

    /** The next part of the turn, so that there is less to do when it is over. */
    fun follow(samples: FloatArray) = Unit
}

/**
 * Turns microphone windows into [HearingEvent]s. Keeps a short pre-roll in memory so the first word
 * is not clipped, and gives the recogniser nothing at all while nobody is speaking.
 *
 * With a [second] hearing, the words that appear while the owner speaks are the quick ones, and [HearingEvent.Heard] has
 * the careful ones. That takes a moment. With somewhere [aside] to do it, it begins as soon as the owner pauses, and is
 * usually done when the pause turns out to be the end. Only there does [second] do anything then.
 *
 * A turn that was only noise ends with an empty [HearingEvent.Partial] instead of a [HearingEvent.Heard].
 */
class TurnListener(
    private val detector: SpeechDetector,
    private val recogniser: Recogniser,
    silenceMs: Int,
    private val second: SecondHearing? = null,
    /** Whether [recogniser] knows more languages than English. */
    private val anyLanguage: Boolean = false,
    private val aside: ExecutorService? = null,
    /** Writes names and words as the owner does. */
    private val names: ((String) -> String)? = null,
    /** The same for words that stay. It may take longer than there is time for while the quick ones appear. */
    private val lastNames: ((String) -> String)? = names,
    private val onEvent: (HearingEvent) -> Unit,
) {
    private val turns = TurnDetector(silenceMs)
    private val meter = LevelMeter()
    private val preRoll = ArrayDeque<FloatArray>()
    private val turn = ArrayList<FloatArray>()
    private var speaking = false
    private var latest = ""
    private var shown = ""

    /** The careful words for the turn so far, or null when the owner has gone on speaking. */
    private var early: Future<String>? = null

    /** The careful words up to the last pause, and how many of the quick ones they stand for. */
    private var settled = ""
    private var settledWords = 0
    private var told = ""

    /** What was told as a [HearingEvent.Likely] in this pause, or null. */
    private var likely: String? = null

    init {
        detector.reset()
    }

    /** Takes ownership of [window], which must hold exactly [WINDOW_SAMPLES]. */
    fun accept(window: FloatArray) {
        require(window.size == WINDOW_SAMPLES)
        onEvent(HearingEvent.Level(meter.accept(window)))
        val change = turns.accept(detector.probability(window), patient = speaking && soundsUnfinished(shown), complete = speaking && asksAll())
        if (!speaking) {
            preRoll.addLast(window)
            if (preRoll.size > PRE_ROLL_WINDOWS) preRoll.removeFirst()
        }
        when (change) {
            TurnChange.Started -> {
                speaking = true
                latest = ""
                shown = ""
                early = null
                settled = ""
                settledWords = 0
                told = ""
                likely = null
                onEvent(HearingEvent.SpeechStarted)
                recogniser.start()
                val opening = FloatArray(preRoll.size * WINDOW_SAMPLES)
                preRoll.forEachIndexed { index, part -> part.copyInto(opening, index * WINDOW_SAMPLES) }
                preRoll.clear()
                turn.clear()
                apart { it.begin() }
                keep(opening)
                show(recogniser.accept(opening))
            }
            TurnChange.None -> if (speaking) {
                keep(window)
                show(recogniser.accept(window))
                hearEarly()
                settle()
                hint()
            }
            TurnChange.Ended -> {
                speaking = false
                keep(window)
                val quietMs = turns.quietMs
                val began = System.nanoTime()
                val text = heardEarly() ?: recogniser.run {
                    accept(window)
                    checked(tidy(finish(), names = lastNames))
                }
                if (!Transcript.isMeaningful(text)) return onEvent(HearingEvent.Partial(""))
                onEvent(HearingEvent.Heard(text).also {
                    it.quietMs = quietMs
                    it.lateMs = ((System.nanoTime() - began) / 1_000_000).toInt()
                })
            }
        }
    }

    private fun keep(samples: FloatArray) {
        if (second == null) return
        turn += samples
        apart { it.follow(samples) }
    }

    /** Has the second hearing do [work] after what it was given before. */
    private fun apart(work: (SecondHearing) -> Unit) {
        if (second != null) aside?.execute { work(second) } ?: work(second)
    }

    private fun hearAgain(samples: FloatArray): Future<String> {
        val work = Callable { tidy(checkNotNull(second).hear(samples), anyLanguage = true, lastNames) }
        return aside?.submit(work) ?: FutureTask(work).also { it.run() }
    }

    /** The careful words for this turn, or the [quick] ones when there are none or many seem to be missing. */
    private fun checked(quick: String): String {
        if (second != null && quick.isBlank() && turns.spokenMs >= SHORTEST_MS) return missed().also { turn.clear() }
        // The careful hearing may only know English.
        if (second == null || !worthAgain(quick)) return quick.also { turn.clear() }
        val samples = wholeTurn()
        turn.clear()
        val careful = hearAgain(samples).get()
        return if (hasEnough(careful, quick)) careful else quick
    }

    /** What the quick hearing missed altogether, which happens with a single short word. */
    private fun missed(): String {
        val samples = wholeTurn()
        val work = Callable { tidy(checkNotNull(second).hearIfSure(samples), anyLanguage = true, lastNames) }
        return aside?.submit(work)?.get() ?: work.call()
    }

    private fun worthAgain(quick: String) = Transcript.isMeaningful(quick) && languageOf(quick) == null

    /** The quick words may be somebody else's. Who can tell the owner apart is believed, even if that leaves nothing. */
    private fun hasEnough(careful: String, quick: String) =
        second?.knowsTheOwner == true || languageOf(careful) != null || words(careful) * 5 >= words(quick) * 3

    private fun wholeTurn(): FloatArray {
        val samples = FloatArray(turn.sumOf { it.size })
        var at = 0
        for (part in turn) {
            part.copyInto(samples, at)
            at += part.size
        }
        return samples
    }

    /** Hears the turn again while nobody knows yet whether it is over. */
    private fun hearEarly() {
        if (turns.quietMs == 0) early = null
        if (early != null || aside == null || second == null || turns.quietMs < PAUSE_MS || !worthAgain(shown)) return
        early = hearAgain(wholeTurn())
    }

    /** Puts the careful words on the screen as soon as they are there. */
    private fun settle() {
        val careful = early?.takeIf { it.isDone }?.get() ?: return
        if (careful == settled || !Transcript.isMeaningful(careful) || !hasEnough(careful, shown)) return
        settled = careful
        settledWords = shown.split(' ').size
        tell()
    }

    /** Lets others get ready for the end of the turn while the owner pauses. */
    private fun hint() {
        if (turns.quietMs == 0) {
            if (likely != null) onEvent(HearingEvent.GoesOn)
            likely = null
        } else if (turns.quietMs >= PAUSE_MS && told != likely && Transcript.isMeaningful(told) && !soundsUnfinished(told)) {
            likely = told
            onEvent(HearingEvent.Likely(told))
        }
    }

    /** Says what to show: the careful words as far as there are any, and the quick ones from there. */
    private fun tell() {
        val rest = shown.split(' ').drop(settledWords)
        val text = if (settled.isEmpty()) shown else if (rest.isEmpty()) settled else "${settled.trimEnd('.', '?', '!')} ${rest.joinToString(" ")}"
        if (text != told) onEvent(HearingEvent.Partial(text))
        told = text
    }

    /** What was heard again in the pause that ended this turn, or null when that is of no use. The quick words then needn't be finished. */
    private fun heardEarly(): String? {
        val careful = early?.get() ?: return null
        early = null
        return careful.takeIf { (Transcript.isMeaningful(it) || second?.knowsTheOwner == true) && hasEnough(it, shown) }?.also { turn.clear() }
    }

    /** Whether the careful words are a whole question. Only they have marks that can be relied on. */
    private fun asksAll(): Boolean {
        val careful = early?.takeIf { it.isDone }?.get() ?: return false
        return careful.endsWith('?') && words(careful) >= FEWEST_ASKED && hasEnough(careful, shown) && !soundsUnfinished(careful.trimEnd('?'))
    }

    private fun tidy(raw: String, anyLanguage: Boolean = this.anyLanguage, names: ((String) -> String)? = this.names) =
        Transcript.tidy(raw, anyLanguage).let { names?.invoke(it) ?: it }

    private fun words(text: String) = text.split(' ').count { word -> word.any(Char::isLetterOrDigit) }

    private fun show(raw: String) {
        if (raw == latest) return
        latest = raw
        val text = tidy(raw)
        if (text.isEmpty() || text == shown) return
        shown = text
        tell()
    }

    private companion object {
        /** About 700 ms, because the turn detector notices one quiet beginning in fifty half a second late. */
        const val PRE_ROLL_WINDOWS = 22

        /** Anything shorter was no word. */
        const val SHORTEST_MS = 250

        /** Longer than the rests between words. */
        const val PAUSE_MS = 250
        const val FEWEST_ASKED = 4
    }
}
