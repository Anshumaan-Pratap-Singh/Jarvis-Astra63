package dev.jarvis.astra63.look

import android.content.Context
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.ui.graphics.toArgb
import com.google.gson.Gson
import dev.jarvis.astra63.benchmark.toJson
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.notes.brief
import dev.jarvis.astra63.core.notes.nameOf
import java.util.Locale
import kotlinx.coroutines.flow.map

/**
 * What Jarvis keeps, in 3D. Each ball is one saved memory or note, and nothing else is drawn. A few make a web, and hundreds make a brain.
 * The page gets the first words of each and says which was tapped.
 */
internal class MemoryStage(context: Context) : PageStage(context, "memory.html", "memory") {
    var picked: (String?) -> Unit = {}
    var failed: () -> Unit = {}

    fun load(map: NoteMap) = wish("load", Gson().toJson(memoryJson(map)))
    fun open(id: String?) = wish("open", Gson().toJson(id.orEmpty()))
    fun still(still: Boolean) = wish("still", "$still")

    /** Its glass and lines get the colours of the room. */
    fun dress(palette: Palette) = wish("dress", Gson().toJson(Gson().toJson(palette.run { listOf(ink, main, second, hot, ground, deep) }.map { "#%06x".format(it.toArgb() and 0xFFFFFF) })))

    /** Everything that isn't of this kind steps back, or nothing does when it is null. */
    fun only(kind: Kind?) = wish("only", "${kind?.ordinal ?: -1}")

    /** The room between the buttons above and the panel below, in dp. */
    fun area(top: Float, floor: Float) = wish("area", String.format(Locale.ROOT, "%.1f,%.1f", top, floor))

    override fun listen(page: WebView, name: String) = page.addJavascriptInterface(Bridge(), name)
    override fun gone() = failed()

    inner class Bridge {
        @JavascriptInterface fun picked(id: String) = onMain { this@MemoryStage.picked(id.ifEmpty { null }) }
        @JavascriptInterface fun ready() = onMain(::isReady)
        @JavascriptInterface fun failed(why: String) {
            Log.w("Memory", why)
            onMain { this@MemoryStage.failed() }
        }
    }
}

/** The nodes as id, name and kind: 0 for what Jarvis learned, 1 for a note and 2 for a reply that was kept. Links and what is near are pairs of ids. */
internal fun memoryJson(map: NoteMap): String = Gson().toJson(
    mapOf(
        "nodes" to map.notes.takeLast(MOST_NODES).map { listOf(it.id, title(nameOf(it), 26), it.kind.ordinal) },
        "links" to map.links.map { listOf(it.first, it.second) },
        "near" to map.related.map { listOf(it.first, it.second) },
    ),
)

/** More than this would be slow to draw, and nobody could tell them apart. The list has them all. */
internal const val MOST_NODES = 1_000

internal enum class Kind {
    Fact, Own, Reply;

    /** @param name Who the owner talks to. */
    fun words(name: String) = when (this) {
        Fact -> "$name learned this from you"
        Own -> "Your note"
        Reply -> "A reply you kept"
    }
}

internal val Note.kind get() = if (fact) Kind.Fact else if (byJarvis) Kind.Reply else Kind.Own

/** The colour of its ball. */
internal fun Kind.colour(palette: Palette) = when (this) {
    Kind.Fact -> palette.main
    Kind.Own -> palette.second
    Kind.Reply -> palette.hot
}

/** The start of a note, with the same apostrophes as the rest of the app. */
internal fun title(text: String, most: Int) = brief(text, most).replace('\'', '’')
