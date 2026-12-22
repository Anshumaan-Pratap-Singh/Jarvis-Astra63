package dev.jarvis.astra63.core.chat

/**
 * With thinking off, LFM3 can answer, write a stray closing tag and then answer again.
 * This keeps the first answer and drops the repeat.
 */
class RepeatGuard {
    private val tail = StringBuilder()
    private var answered = false
    var finished = false
        private set

    /** Returns what may be shown now. A piece that could be the start of the tag is held back. */
    fun filter(piece: String): String {
        if (finished) return ""
        tail.append(piece)
        val at = tail.indexOf(TAG)
        val show = if (at >= 0) {
            val before = tail.substring(0, at)
            finished = answered || before.isNotBlank()
            val after = if (finished) "" else tail.substring(at + TAG.length)
            tail.clear()
            before + after
        } else {
            val held = (minOf(TAG.length - 1, tail.length) downTo 1).firstOrNull { TAG.startsWith(tail.takeLast(it)) } ?: 0
            tail.substring(0, tail.length - held).also { tail.delete(0, it.length) }
        }
        if (show.isNotBlank()) answered = true
        return show
    }

    private companion object {
        const val TAG = "</think>"
    }
}
