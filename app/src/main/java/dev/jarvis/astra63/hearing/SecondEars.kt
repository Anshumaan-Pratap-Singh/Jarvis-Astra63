package dev.jarvis.astra63.hearing

import dev.jarvis.astra63.core.hearing.CarefulHearing
import dev.jarvis.astra63.core.hearing.CheckingFiles
import dev.jarvis.astra63.core.hearing.FilterFiles
import dev.jarvis.astra63.core.hearing.HearingModel
import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.OwnerVoice
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.SecondHearing
import dev.jarvis.astra63.core.hearing.SecondHearingFiles
import dev.jarvis.astra63.core.hearing.SpeechDetector
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import java.io.File

/**
 * What the owner has downloaded to hear a turn again with.
 *
 * @property voice What [filter] has learned of the owner's voice. Without it the filter can't do anything.
 */
internal class SecondEarsFiles(val first: SecondHearingFiles, val checking: CheckingFiles?, val filter: FilterFiles?, val voice: OwnerVoice?, val detector: File)

/** The models of [CarefulHearing] in memory. One caller waits for the other, and nothing is heard once it is closed. */
internal class SecondEars(files: SecondEarsFiles) : SecondHearing, AutoCloseable {
    private val open = ArrayList<AutoCloseable>()
    private var closed = false
    private val careful = try {
        val first = Parakeet(files.first, THREADS).also(open::add)
        val checker = files.checking?.let { CohereTranscribe(it, THREADS) }?.also(open::add)
        val filter = files.voice?.let { voice -> files.filter?.let { OwnerFilter(it, voice, FILTER_THREADS) } }?.also(open::add)
        CarefulHearing(evened(first), checker?.let(::evened), filter, filter?.let { SpeechFinder(files.detector) }?.also(open::add))
    } catch (error: Throwable) {
        open.forEach(AutoCloseable::close)
        throw error
    }

    /** What it took for the last turn, in milliseconds, and how much of that turn's length the filter took meanwhile. */
    @Volatile var lastMs = 0L
        private set
    @Volatile var filterShare = 0f
        private set
    private var followedNs = 0L
    private var followed = 0

    override val knowsTheOwner get() = careful.knowsTheOwner

    @Synchronized override fun begin() {
        followedNs = 0
        followed = 0
        if (!closed) careful.begin()
    }

    @Synchronized override fun follow(samples: FloatArray) {
        if (closed || !knowsTheOwner) return
        val started = System.nanoTime()
        careful.follow(samples)
        followedNs += System.nanoTime() - started
        followed += samples.size
    }

    override fun hear(samples: FloatArray) = timed { careful.hear(samples) }

    override fun hearIfSure(samples: FloatArray) = timed { careful.hearIfSure(samples) }

    @Synchronized private fun timed(work: () -> String): String {
        if (closed) return ""
        val started = System.nanoTime()
        if (followed > 0) filterShare = followedNs / 1e9f / (followed.toFloat() / SAMPLE_RATE)
        return work().also { lastMs = (System.nanoTime() - started) / 1_000_000 }
    }

    @Synchronized override fun close() {
        if (!closed) open.forEach(AutoCloseable::close)
        closed = true
    }

    /** At the loudness that the models know, and with some quiet around it: they miss words that touch the edge of the sound. */
    private fun evened(model: HearingModel) = HearingModel { model.hear(FloatArray(SAMPLE_RATE / 2) + Loudness.even(it) + FloatArray(SAMPLE_RATE / 4)) }

    private companion object {
        const val THREADS = 4

        /** It works while the owner speaks, next to the quick hearing. */
        const val FILTER_THREADS = 2
    }
}

/** Silero's detector once more, because the one that listens to the microphone must not be interrupted. */
internal class SpeechFinder(file: File) : SpeechDetector, AutoCloseable {
    private val model = OnnxModel(file, 1)
    private var state = FloatArray(STATE)
    private var before = FloatArray(CONTEXT)

    override fun reset() {
        state = FloatArray(STATE)
        before = FloatArray(CONTEXT)
    }

    override fun probability(window: FloatArray): Float {
        val given = mapOf(
            "input" to tensor(before + window, 1, (CONTEXT + WINDOW_SAMPLES).toLong()), "state" to tensor(state, 2, 1, STATE / 2L),
            "sr" to tensor(longArrayOf(SAMPLE_RATE.toLong())),
        )
        before = window.copyOfRange(WINDOW_SAMPLES - CONTEXT, WINDOW_SAMPLES)
        try {
            return model.run(given) { results ->
                state = results("stateN").floats()
                results("output").floats()[0]
            }
        } finally {
            given.values.forEach { it.close() }
        }
    }

    override fun close() = model.close()

    private companion object {
        const val CONTEXT = 64
        const val STATE = 256
    }
}
