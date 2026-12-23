package dev.jarvis.astra63.core.visual

import kotlin.math.max
import kotlin.math.min

// Images that the phone has made point by point. The language model can't write one: a line only names it.

/** An image: [colours] has its rows from the top, as 0xAARRGGBB. */
class Pixels(val columns: Int, val rows: Int, val colours: IntArray)

/** Finds the images that the phone has made by their names. The app says how, before it reads any picture. */
object Paintings {
    @Volatile var find: (name: String) -> Pixels? = { null }
}

/** What an image made from [seed] is called. The seed is part of it, so that a change can start from the same one. */
internal fun paintingName(seed: Long) = "${System.currentTimeMillis()}-$seed"

internal fun seedOf(name: String?): Long? = name?.substringAfter('-', "")?.toLongOrNull()

/** The lines that show the image called [name], which was made from [description]. */
fun painting(name: String, description: String): String =
    "painting \"$name\" \"${description.replace('"', '\'')}\"\ntitle \"${description.replace('"', '\'').replaceFirstChar { it.uppercaseChar() }}\""

private val PAINTING = Regex("""^painting "([^"]+)" "([^"]*)"""", RegexOption.MULTILINE)

/** The name of the image that [source] shows, or null when it is another kind of picture. */
fun paintingIn(source: String?): String? = source?.let { PAINTING.find(it)?.groupValues?.get(1) }

/** What the image in [source] was made from. */
fun paintedFrom(source: String?): String? = source?.let { PAINTING.find(it)?.groupValues?.get(2) }

/** The lines that show the film called [name], which was made from [description]. Until there is one, the [title] says how far it is. */
fun film(name: String, description: String, told: Boolean, title: String? = null): String =
    "film \"$name\" \"${description.replace('"', '\'')}\"${if (told) " told" else ""}\ntitle \"${(title ?: description).replace('"', '\'').replaceFirstChar { it.uppercaseChar() }}\""

private val FILM = Regex("""^film "([^"]+)" "([^"]*)"( told)?""", RegexOption.MULTILINE)

/** The name of the film that [source] shows, or null when it is another kind of picture. An image from it has the same name. */
fun filmIn(source: String?): String? = source?.let { FILM.find(it)?.groupValues?.get(1) }

/** What the film in [source] was made from, and whether somebody tells it. */
fun filmedFrom(source: String?): Pair<String, Boolean>? = source?.let { FILM.find(it) }?.let { it.groupValues[2] to it.groupValues[3].isNotEmpty() }

/** The name of the image or film that [source] shows. */
fun madeIn(source: String?): String? = paintingIn(source) ?: filmIn(source)

/** An image as large as the picture is wide. Two fingers come closer, and one moves it then. */
internal class Painting(private val part: Int, private val pixels: Pixels, private val shows: String) : Block() {
    override val turns get() = true

    override fun height(width: Float, type: Lettering) = min(width * pixels.rows / pixels.columns, 560f)

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val wide = min(sheet.width, height * pixels.columns / pixels.rows)
        val left = (sheet.width - wide) / 2
        // How much of it there is to see, and where the middle of that is, both as shares of the whole.
        val share = 1 / max(1.0, sheet.values[ZOOM] ?: 1.0)
        val reach = 0.5 - share / 2
        val x = (sheet.values[TURNED] ?: 0.0).coerceIn(-reach, reach)
        val y = (sheet.values[TILTED] ?: 0.0).coerceIn(-reach, reach)
        val from = floatArrayOf((0.5 + x - share / 2).toFloat() * pixels.columns, (0.5 - y - share / 2).toFloat() * pixels.rows)
        sheet.add(Raster(part, left, top, wide, height, pixels.columns, pixels.rows, pixels.colours, from[0], from[1], share.toFloat()))
        if (share < 1) sheet.grabs += Grab(Rect(left, top, left + wide, top + height), x, y, -reach..reach, -reach..reach, slide = share / wide)
    }

    override fun describe(slots: DoubleArray) = "An image that I made: $shows."
}
