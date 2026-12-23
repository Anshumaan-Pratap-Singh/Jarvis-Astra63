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
