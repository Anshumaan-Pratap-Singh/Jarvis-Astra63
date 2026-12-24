package dev.jarvis.astra63.droid.os

internal object SystemClock {
    fun elapsedRealtime() = System.nanoTime() / 1_000_000
}

internal object Build {
    object VERSION {
        const val SDK_INT = 36
    }
}

/** Windows and macOS share out a PC's many cores well enough by themselves. */
internal object Process {
    const val THREAD_PRIORITY_URGENT_DISPLAY = -8
    fun setThreadPriority(@Suppress("unused") priority: Int) = Unit
}
