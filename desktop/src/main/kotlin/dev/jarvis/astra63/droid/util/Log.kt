package dev.jarvis.astra63.droid.util

import java.io.File
import java.io.IOException
import java.time.LocalDateTime

/** What went wrong inside, for finding out why something doesn't work on some PC. Nothing that the owner says is in it. */
internal object Log {
    /** Starts afresh each time Jarvis opens. */
    var file: File? = null
        set(value) {
            field = value
            value?.delete()
        }

    fun i(about: String, text: String) = write(about, text, null)
    fun w(about: String, text: String, problem: Throwable? = null) = write(about, text, problem)

    @Synchronized private fun write(about: String, text: String, problem: Throwable?): Int {
        val line = "${LocalDateTime.now().withNano(0)} $about: $text${problem?.let { "\n" + it.stackTraceToString() }.orEmpty()}\n"
        System.err.print(line)
        try {
            file?.takeIf { it.length() < MOST }?.appendText(line)
        } catch (_: IOException) {
            // Then it is only on the console.
        }
        return 0
    }

    private const val MOST = 500_000L
}
