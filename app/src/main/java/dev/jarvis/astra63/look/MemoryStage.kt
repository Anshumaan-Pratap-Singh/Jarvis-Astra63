package dev.jarvis.astra63.look

import android.content.Context
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.gson.Gson
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.notes.brief
import dev.jarvis.astra63.core.notes.nameOf
import java.util.Locale

/**
 * What Jarvis keeps, in 3D and drawn by the same code as the owner's page on the web. Each nerve cell is one saved memory or
 * note, in the colour of its category. They hang together as a web or lie on a brain, where small dots are the places that are
 * still free. The page gets the first words of each and says which was tapped.
 */
internal class MemoryStage(context: Context) : PageStage(context, "memory.html", "memory") {
    var picked: (String?) -> Unit = {}
    var failed: () -> Unit = {}

    /** Hears whether it is a brain now, and whether the owner can choose. */
    var formed: (brain: Boolean, either: Boolean) -> Unit = { _, _ -> }

    fun load(map: NoteMap) = wish("load", memoryJson(map))
    fun open(id: String?) = wish("open", Gson().toJson(id.orEmpty()))
    fun still(still: Boolean) = wish("still", "$still")

    /** Far cells sink into this colour. */
    fun ground(colour: Color) = wish("ground", "'${colour.hex()}'")

    /** Everything but these steps back, or nothing does when it is null. */
    fun only(ids: Set<String>?) = wish("only", ids?.let { "new Set(${Gson().toJson(it)})" } ?: "null")

    /** Shows a brain, or else a web. */
    fun form(brain: Boolean) = wish("form", "$brain")

    /** The room between the buttons above and the panel below, in dp. */
    fun area(top: Float, floor: Float) = wish("area", String.format(Locale.ROOT, "{x:0,y:%.1f,w:innerWidth,h:%.1f}", top, floor - top))

    override fun listen(page: WebView, name: String) = page.addJavascriptInterface(Bridge(), name)
    override fun gone() = failed()

    inner class Bridge {
        @JavascriptInterface fun picked(id: String) = onMain { this@MemoryStage.picked(id.ifEmpty { null }) }
        @JavascriptInterface fun formed(brain: Boolean, either: Boolean) = onMain { this@MemoryStage.formed(brain, either) }
        @JavascriptInterface fun ready() = onMain(::isReady)
        @JavascriptInterface fun failed(why: String) {
            Log.w("Memory", why)
            onMain { this@MemoryStage.failed() }
        }
    }
}

/** The cells, and pairs of ids for the links and for what lies close together: what is about the same thing or in one category. */
internal fun memoryJson(map: NoteMap): String {
    val tones = map.tones()
    val together = map.related + map.shelves.flatMap { it.members.zipWithNext() }
    return Gson().toJson(
        mapOf(
            "nodes" to map.notes.takeLast(MOST_NODES).map { mapOf("id" to it.id, "name" to title(nameOf(it), 26), "tone" to (tones[it.id] ?: LOOSE).hex()) },
            "links" to map.links.map { listOf(it.first, it.second) },
            "near" to together.distinct().map { listOf(it.first, it.second) },
        ),
    )
}

private fun Color.hex() = "#%06x".format(Locale.ROOT, toArgb() and 0xFFFFFF)

/** A colour for each category in their order, and one for what is in none. The page on the web has the same ones. */
private val TONES = listOf(0xFFFF4F98, 0xFFFFA233, 0xFF33BDFF, 0xFF62DB84, 0xFFA77BFF, 0xFFFF6F52, 0xFFE3DC4A, 0xFF3FDCC8).map(::Color)
internal val LOOSE = Color(0xFF93A5C4)

/** A category that isn't inside another, with its colour and everything in it. */
internal class Tissue(val shelf: Shelf, val tone: Color, val members: Set<String>)

/** The categories that hold something. An empty one keeps its colour for later. */
internal fun NoteMap.tissues(): List<Tissue> {
    val inside = shelves.groupBy { it.parent }
    fun within(shelf: Shelf, seen: Set<String>): Set<String> =
        if (shelf.id in seen) emptySet() else inside[shelf.id].orEmpty().fold(shelf.members.toSet()) { all, one -> all + within(one, seen + shelf.id) }
    return inside[null].orEmpty().mapIndexed { i, shelf -> Tissue(shelf, TONES[i % TONES.size], within(shelf, emptySet())) }.filter { it.members.isNotEmpty() }
}

/** The colour of each memory that is in a category. In several, the first shelf that holds it counts. */
internal fun NoteMap.tones(): Map<String, Color> {
    val byId = shelves.associateBy { it.id }
    val tops = shelves.filter { it.parent == null }.withIndex().associate { (i, shelf) -> shelf.id to TONES[i % TONES.size] }
    val tones = HashMap<String, Color>()
    for (shelf in shelves) {
        var top = shelf
        val seen = hashSetOf(top.id)
        while (true) top = byId[top.parent]?.takeIf { seen.add(it.id) } ?: break
        val tone = tops[top.id] ?: continue
        for (id in shelf.members) tones.putIfAbsent(id, tone)
    }
    return tones
}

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

/** The start of a note, with the same apostrophes as the rest of the app. */
internal fun title(text: String, most: Int) = brief(text, most).replace('\'', '’')
