package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.droid.util.Log
import java.io.File
import java.io.IOException

/**
 * Remembers whether Jarvis got as far as an open window. A graphics driver or a virus scanner can end him without a word, so the
 * next start does without what may have done it: first the graphics card for the window, then also the character.
 *
 * @param version Of the app. A new one tries everything again.
 */
internal class Start(folder: File, private val version: String) {
    private val note = File(folder, "start.txt")

    /** The last start of this version never got to an open window. */
    val died: Boolean

    /** What he does without: 0 nothing, 1 the graphics card for the window, 2 also the character. */
    val careful: Int

    init {
        val (before, level, how) = (read() + listOf("", "", "")).take(3)
        val last = if (before == version) level.toIntOrNull()?.coerceIn(0, 2) else null
        died = last != null && how != OPEN
        careful = if (died) (last!! + 1).coerceAtMost(2) else last ?: 0
        write("starting")
    }

    /** The window has been there for a while, or the owner closed it himself. */
    fun opened() = write(OPEN)

    private fun read() = try {
        note.takeIf { it.isFile }?.readText()?.trim()?.split(' ').orEmpty()
    } catch (_: IOException) {
        emptyList()
    }

    private fun write(how: String) = try {
        note.writeText("$version $careful $how")
    } catch (failure: IOException) {
        Log.w("Start", "Can't note how the start goes", failure)
        Unit
    }

    private companion object {
        const val OPEN = "open"
    }
}

/** What Java wrote when it crashed: the first lines of its newest report from the last day, which name the part that did it. */
internal fun crashReport(places: List<File>, now: Long = System.currentTimeMillis()): String? = places.distinct()
    .flatMap { it.listFiles { file -> file.name.startsWith("hs_err_pid") && now - file.lastModified() < 24 * 60 * 60 * 1000L }.orEmpty().toList() }
    .maxByOrNull { it.lastModified() }
    ?.let { file ->
        try {
            file.useLines { lines -> lines.take(120).filter { it.isNotBlank() }.joinToString("\n") }
        } catch (_: IOException) {
            null
        }
    }
