package dev.jarvis.astra63.chat

import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Trial
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.systemText
import dev.jarvis.astra63.core.fastest
import dev.jarvis.astra63.look.Pace
import dev.jarvis.astra63.visual.watch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How far the search for the fastest setup is, and in the end what came of it. */
internal data class Tuning(
    /** What draws the character just now. Null once the search is over. */
    val draws: WorksOn? = null,
    /** What the language model works on meanwhile, or null when there is none. */
    val thinks: WorksOn? = null,
    /** The language model still loads, so nothing is measured yet. */
    val loading: Boolean = false,
    val step: Int = 0,
    val steps: Int = 1,
    val tried: List<Trial> = emptyList(),
    val best: Trial? = null,
) {
    val running get() = draws != null
}

/** What to set so that everything goes on as it did in this trial. */
internal val Trial.thinks get() = if (thinksOnChip) WorksOn.Chip else WorksOn.Processor
internal val Trial.draws
    get() = when {
        words == null && !drawsOnChip -> WorksOn.Processor
        words != null && drawsOnChip && thinksOnChip -> WorksOn.Chip
        // As long as the language model doesn't use it, the chip is the best place for the characters.
        else -> WorksOn.Automatic
    }

/** Tries the graphics chip and the processor for a few seconds each, with the character on the screen and the language model at work. */
internal class Tuner(private val brain: LiteRtBrain) {
    private class Way(val draws: WorksOn, val thinks: WorksOn, val eased: Boolean = false)

    /**
     * Tells [show] how far it is, and returns the result.
     *
     * @param model The one that the owner uses, with its file, if there is one.
     */
    suspend fun run(model: Pair<LocalModel, File>?, show: (Tuning) -> Unit): Tuning {
        val ways = if (model == null) listOf(Way(WorksOn.Processor, WorksOn.Chip), Way(WorksOn.Chip, WorksOn.Chip)) else {
            // Loading takes longest, so it starts with whatever is loaded already.
            listOf(Way(WorksOn.Processor, WorksOn.Chip), Way(WorksOn.Processor, WorksOn.Chip, eased = true), Way(WorksOn.Chip, WorksOn.Chip), Way(WorksOn.Chip, WorksOn.Processor)).sortedByDescending { brain.fits(it.thinks) }
        }
        val tried = ArrayList<Trial>()
        try {
            for ((step, way) in ways.withIndex()) {
                val now = Tuning(way.draws, way.thinks.takeIf { model != null }, model != null, step, ways.size, tried.toList())
                show(now)
                if (model != null) {
                    brain.load(model.first, model.second, way.thinks)
                    val ready = brain.state.value as? BrainState.Ready ?: continue
                    // The chip refused the model, so there is nothing to compare.
                    if ((ready.backend == "GPU") != (way.thinks == WorksOn.Chip)) continue
                    show(now.copy(loading = false))
                }
                brain.sparing?.force(way.eased)
                measure(way, model != null)?.let { tried += it }
            }
        } finally {
            brain.sparing?.force(null)
        }
        val best = fastest(tried)
        // The other ways say nothing about the pace, so then he goes on finding that out by himself.
        if (model != null && best != null && best.thinksOnChip && !best.drawsOnChip) brain.sparing?.settle(model.first.id, best.eased)
        return Tuning(step = ways.size, steps = ways.size, tried = tried, best = best)
    }

    private suspend fun measure(way: Way, talks: Boolean): Trial? = coroutineScope {
        val words = AtomicInteger()
        // The first answer after loading is always slow, and isn't what the owner waits for later.
        if (talks) try {
            withTimeoutOrNull(FIRST_WORDS_MS) { ask().takeWhile { ' ' !in it }.collect() }
        } catch (_: PartFailure) {
            return@coroutineScope null
        }
        val began = System.nanoTime()
        val first = AtomicLong()
        val writing = if (!talks) null else launch {
            try {
                // A reply that ends too soon is followed by another one, because he must have company until the end.
                while (isActive) ask().collect { piece ->
                    first.compareAndSet(0, System.nanoTime() - began)
                    words.addAndGet(piece.count { it == ' ' })
                }
            } catch (_: PartFailure) {
                // Then there are no words, and the trial doesn't count.
            }
        }
        // The first moments are always slow: he moves over, and the model reads what it was asked.
        if (writing != null) withTimeoutOrNull(FIRST_WORDS_MS) { while (words.get() < 3 && writing.isActive) delay(50) }
        delay(WARMING_MS)
        val before = words.get()
        Pace.watch()
        delay(TRIED_MS)
        val seen = Pace.watched()
        val wrote = (words.get() - before) * 1000.0 / TRIED_MS
        writing?.cancelAndJoin()
        if (seen == null || talks && wrote == 0.0) null
        else Trial(way.draws == WorksOn.Chip, way.thinks == WorksOn.Chip, seen.first, seen.second, wrote.takeIf { talks }, first.get() / 1e9, way.eased)
    }

    /** As long as what the model has to read for an ordinary question when it doesn't know the chat yet. */
    private fun ask() = brain.reply(Prompt(System.nanoTime(), systemText("Thursday", ""), emptyList(), TASK))

    private companion object {
        const val WARMING_MS = 1_500L
        const val TRIED_MS = 5_000L
        const val FIRST_WORDS_MS = 15_000L
        const val TASK = "Tell me a long, calm story about a lighthouse keeper, in at least six hundred words."
    }
}
