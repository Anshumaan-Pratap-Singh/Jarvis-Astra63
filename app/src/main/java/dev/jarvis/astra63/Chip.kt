package dev.jarvis.astra63

import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger

/**
 * Who has the graphics chip. A language model keeps it busy for so long at a time that everything else on it jerks, so
 * while one works the character stays away. The rest of the time the chip is free, and draws him far faster than the
 * processor can.
 */
internal object Chip {
    /** Models take breaks between two steps. */
    private const val QUIET_MS = 500
    private val works = AtomicInteger()
    @Volatile private var ended = 0L
    private var thinking = 0
    private var thinksSince = 0L
    private var thought = 0L

    /** For how many ms a language model has worked on it since the app opened. It leaves next to no breaks meanwhile. */
    @get:Synchronized val thoughtMs get() = thought + if (thinking > 0) SystemClock.elapsedRealtime() - thinksSince else 0

    val free get() = works.get() == 0 && SystemClock.elapsedRealtime() - ended > QUIET_MS

    /** A model may use the chip during [work]. */
    inline fun <T> busy(work: () -> T): T {
        begin()
        try {
            return work()
        } finally {
            end()
        }
    }

    /** The same for a language model that is loaded already. */
    inline fun <T> thinks(work: () -> T): T = busy {
        think(1)
        try {
            work()
        } finally {
            think(-1)
        }
    }

    @Synchronized fun think(more: Int) {
        val now = SystemClock.elapsedRealtime()
        if (thinking > 0) thought += now - thinksSince
        thinksSince = now
        thinking += more
    }

    fun begin() {
        works.incrementAndGet()
    }

    fun end() {
        ended = SystemClock.elapsedRealtime()
        works.decrementAndGet()
    }
}

/** What the owner lets a part of the app work on. */
internal enum class WorksOn {
    /** Whichever does it best at that moment. */
    Automatic, Processor, Chip;

    companion object {
        fun named(name: String?) = entries.find { it.name == name } ?: Automatic
    }
}
