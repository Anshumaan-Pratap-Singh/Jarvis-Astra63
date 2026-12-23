package dev.jarvis.astra63.droid.os

internal object SystemClock {
    fun elapsedRealtime() = System.nanoTime() / 1_000_000
}

internal object Build {
    object VERSION {
        const val SDK_INT = 36
    }
}
