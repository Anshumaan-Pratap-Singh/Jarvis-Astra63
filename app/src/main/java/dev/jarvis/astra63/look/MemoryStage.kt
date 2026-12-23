package dev.jarvis.astra63.look

import android.content.Context
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import com.google.gson.Gson
import dev.jarvis.astra63.benchmark.toJson
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.notes.brief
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

    fun dress(who: Persona) = wish("dress", Gson().toJson(Gson().toJson(who.glass)))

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
        "nodes" to map.notes.takeLast(MOST_NODES).map { listOf(it.id, title(it.title ?: it.text, 26), it.kind.ordinal) },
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

/** Light, main, second, hot, ground and deep, which the glass and the lines are made of. */
internal val Persona.glass get() = when (this) {
    Persona.Iris -> listOf("#fff6ee", "#ff5416", "#ffc67a", "#1fe0cf", "#070309", "#3d0a38")
    Persona.Plato -> listOf("#f2f6ff", "#2458ff", "#8fd3ff", "#ff4a2b", "#03050b", "#071a66")
    Persona.Brahma -> listOf("#fff2e2", "#d8142a", "#ffb648", "#ff7a1c", "#080203", "#4d0312")
}

/** The colour of its ball. */
internal fun Kind.colour(who: Persona) = Color(who.glass[ordinal + 1].toColorInt())

/** The start of a note, with the same apostrophes as the rest of the app. */
internal fun title(text: String, most: Int) = brief(text, most).replace('\'', '’')
