package dev.jarvis.astra63.core.visual

// What one line of the picture language says, before its names are looked up.

/** Words with formulas inside, as in "{n} teeth". */
internal class Label(val parts: List<Any>) {
    val plain get() = parts.joinToString("") { it as? String ?: "" }

    companion object {
        fun of(text: String, known: Set<String>): Label {
            val parts = ArrayList<Any>()
            var at = 0
            while (at < text.length && parts.size < 20) {
                val open = text.indexOf('{', at)
                val close = if (open < 0) -1 else text.indexOf('}', open)
                if (close < 0) break
                if (open > at) parts += text.substring(at, open)
                val node = try {
                    // Models add Python's way of rounding, as in {x:.2f}.
                    FormulaReader(tokens(text.substring(open + 1, close).substringBefore(':')), known).read()
                } catch (e: Puzzled) { null }
                parts += node ?: text.substring(open, close + 1)
                at = close + 1
            }
            if (at < text.length || parts.isEmpty()) parts += text.substring(at)
            return Label(parts)
        }
    }
}

/** How something looks. A null [ink] leaves the choice to the picture. */
internal class Look(
    val ink: Ink? = null, val label: Label? = null, val size: Node? = null, val weight: Float = 1f, val dashed: Boolean = false,
    val hollow: Boolean = false, val faint: Boolean = false, val shown: Node? = null, val turn: Node? = null,
)

/** Do something for every value of [name]. */
internal class Loop(val name: String, val from: Node, val to: Node, val step: Node?)

internal sealed interface Item

internal class TitleItem(val text: String) : Item
internal class SayItem(val text: String) : Item
internal class SliderItem(val slider: Slider) : Item
internal class LetItem(val let: Binder.Let) : Item
internal class ViewItem(val x: Pair<Node, Node>?, val y: Pair<Node, Node>?) : Item
internal class AxesItem(val x: String, val y: String, val z: String = "") : Item

/** Everything is in three dimensions. Where the owner looks from at first is in radians, and [spins] turns it slowly by itself. */
internal class SpaceItem(val turn: Node? = null, val tilt: Node? = null, val zoom: Node? = null, val spins: Boolean = false) : Item

/** Drawn shapes stay flat. */
internal object FlatItem : Item

internal enum class Solid(val least: Int, val most: Int, val said: String, val help: String) {
    Ball(3, 4, "balls", "ball needs x, y, z and a radius, such as ball 0, 0, 0, 2 blue \"Sun\""),
    Block(4, 6, "blocks", "block needs x, y, z, width, depth and height, such as block 0, 0, 0, 4, 2, 1"),
    Rod(6, 200, "rods", "rod needs x1, y1, z1, x2, y2, z2, such as rod 0, 0, 0, 3, 4, 5"),
    Arrow(6, 200, "arrows", "vector needs x1, y1, z1, x2, y2, z2, such as vector 0, 0, 0, 3, 4, 5"),
    Cylinder(5, 5, "a cylinder", "cylinder needs x, y, z, a radius and a height, such as cylinder 0, 0, 0, 2, 5"),
    Cone(5, 5, "a cone", "cone needs x, y, z of the middle of its foot, a radius and a height, such as cone 0, 0, 0, 2, 5"),
    Torus(4, 5, "a ring", "torus needs x, y, z and two radii, such as torus 0, 0, 0, 3, 1"),
    Pyramid(5, 5, "a pyramid", "pyramid needs x, y, z of the middle of its foot, a width and a height, such as pyramid 0, 0, 0, 4, 5"),
    Ring(4, 4, "a ring", "ring needs x, y, z and a radius, such as ring 0, 0, 0, 5"),
    Disc(4, 4, "a disc", "disc needs x, y, z and a radius, such as disc 0, 0, 0, 5"),
    Patch(9, 200, "faces", "face needs at least three corners, such as face 0, 0, 0, 4, 0, 0, 2, 3, 1"),
    Note(3, 3, "words", "note needs x, y, z and words, such as note 0, 0, 3 \"Hello\""),
}

internal class SolidItem(val solid: Solid, val of: List<Node>, val look: Look, val loops: List<Loop>) : Item

/** z over a square of ground. */
internal class SurfaceItem(val z: Node, val x: Pair<Node, Node>?, val y: Pair<Node, Node>?, val look: Look, val loops: List<Loop>, val written: String) : Item

/** A well-known shape, solid or flat, that has a name instead of numbers. */
internal class SculptureItem(val sculpture: Sculpture, val look: Look) : Item
internal class FractalItem(val kind: FractalKind) : Item

/** An image that the phone has made of what [shows] says. */
/** A line that is only kept with the picture. */
internal data object KeptItem : Item

internal class PaintingItem(val pixels: Pixels, val shows: String) : Item

internal enum class Shape(val least: Int, val most: Int, val help: String) {
    Circle(2, 3, "circle needs x, y and a radius, such as circle 0, 0, 2 blue \"Sun\""),
    Ring(2, 3, "ring needs x, y and a radius, such as ring 0, 0, 5"),
    Ellipse(3, 4, "ellipse needs x, y, half its width and half its height, such as ellipse 0, 0, 3, 2"),
    Box(3, 4, "box needs x, y, width and height, such as box 0, 0, 4, 2. x, y is its middle"),
    Line(4, 200, "line needs x1, y1, x2, y2, such as line 0, 0, 3, 4"),
    Arrow(4, 200, "arrow needs x1, y1, x2, y2, such as arrow 0, 0, 3, 4"),
    Polygon(6, 200, "polygon needs at least three corners, such as polygon 0, 0, 4, 0, 2, 3"),
    Text(2, 3, "text needs x, y and words, such as text 0, 3 \"Hello\""),
    Arc(5, 5, "arc needs x, y, a radius and two angles, such as arc 0, 0, 2, 0, pi/2"),
    Wedge(5, 5, "wedge needs x, y, a radius and two angles, such as wedge 0, 0, 2, 0, pi/2"),
    Star(3, 4, "star needs x, y and a radius, such as star 0, 0, 2"),
    Heart(3, 3, "heart needs x, y and a radius, such as heart 0, 0, 2"),
    Sides(3, 3, "this shape needs x, y and a radius, such as hexagon 0, 0, 2"),
    Gear(3, 4, "gear needs x, y, a radius and how many teeth, such as gear 0, 0, 3, 12 turn t"),
    Spring(4, 4, "spring needs x1, y1, x2, y2, such as spring 0, 5, 0, 1"),
}

/** @property sides How many sides a [Shape.Sides] has. */
internal class ShapeItem(val shape: Shape, val of: List<Node>, val look: Look, val loops: List<Loop>, val sides: Int = 0) : Item

/** A path given by formulas, in space when there is a [z]. [name] is null when the line does not say what they work on. */
internal class CurveItem(val x: Node, val y: Node, val name: String?, val from: Node?, val to: Node?, val look: Look, val loops: List<Loop>, val z: Node? = null) : Item

/** A graph, or the area under it, or between it and [other]. */
internal class PlotItem(
    val y: Node, val shade: Boolean, val other: Node?, val name: String?, val from: Node?, val to: Node?, val look: Look, val loops: List<Loop>,
) : Item

internal enum class Chart { Bars, Trend, Pie, Points }

/** One bar, slice or point. [x] is only for points. */
internal class Entry(val label: Label?, val value: Node?, val ink: Ink? = null, val x: Node? = null)

/** @property loop Makes the entries from one formula, as in bars k^2 for k from 1 to 5. */
internal class ChartItem(val chart: Chart, val entries: List<Entry>, val unit: String, val look: Look, val loop: Loop? = null) : Item

internal class Step(val text: Label, val more: Label? = null, val ink: Ink? = null)
internal class StepsItem(val steps: List<Step>, val ring: Boolean) : Item
internal class LinkItem(val from: Step, val to: Step, val label: Label?, val ink: Ink?, val both: Boolean) : Item

/** @property at Where it is in time, as a year, or null when the words do not say. */
internal class Event(val time: String, val at: Double?, val text: Label, val ink: Ink? = null)
internal class TimelineItem(val events: List<Event>) : Item
internal class CompareItem(val columns: List<String>) : Item
internal class RowItem(val cells: List<Label>) : Item
internal class ReadoutItem(val label: Label?, val value: Node, val unit: String, val written: String) : Item

/**
 * One line of a picture.
 *
 * @property part Its [Mark.part].
 * @property where How a problem names it.
 */
internal class PictureLine(val part: Int, val text: String, val items: List<Item>, val where: String)

private val COLOUR_WORDS = mapOf(
    Ink.Line to "line default maroon burgundy", Ink.Quiet to "quiet muted dim", Ink.Red to "red crimson scarlet ruby", Ink.Orange to "orange amber coral",
    Ink.Yellow to "yellow gold golden", Ink.Green to "green lime olive emerald", Ink.Teal to "teal turquoise cyan aqua", Ink.Blue to "blue navy skyblue indigo azure",
    Ink.Purple to "purple violet lilac lavender", Ink.Pink to "pink magenta rose", Ink.Brown to "brown beige sand", Ink.Grey to "grey gray silver", Ink.White to "white",
    Ink.Black to "black",
)

internal val COLOURS: Map<String, Ink> = buildMap {
    for ((ink, words) in COLOUR_WORDS) for (word in words.split(' ')) for (shade in listOf("", "light", "dark", "deep", "bright")) put(shade + word, ink)
}

/** The nearest named colour to one such as #ff8800. */
internal fun inkOf(hex: String): Ink? {
    val full = when (hex.length) { 3, 4 -> hex.take(3).map { "$it$it" }.joinToString(""); 6, 8 -> hex.take(6); else -> return null }
    val rgb = full.toIntOrNull(16) ?: return null
    val r = rgb shr 16; val g = rgb shr 8 and 255; val b = rgb and 255
    val high = maxOf(r, g, b); val low = minOf(r, g, b)
    if (high - low < 32) return if (high > 230) Ink.White else if (high < 40) Ink.Black else Ink.Grey
    val hue = when (high) { r -> (g - b) * 60.0 / (high - low); g -> 120 + (b - r) * 60.0 / (high - low); else -> 240 + (r - g) * 60.0 / (high - low) }.let { (it + 360) % 360 }
    return when {
        hue in 15.0..45.0 && high < 170 -> Ink.Brown
        hue < 15 || hue >= 345 -> Ink.Red
        hue < 42 -> Ink.Orange
        hue < 70 -> Ink.Yellow
        hue < 160 -> Ink.Green
        hue < 195 -> Ink.Teal
        hue < 255 -> Ink.Blue
        hue < 290 -> Ink.Purple
        else -> Ink.Pink
    }
}
