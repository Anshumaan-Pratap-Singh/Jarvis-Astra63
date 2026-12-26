package dev.jarvis.astra63.core.visual

// The seam between the picture language and the screen. The language model writes short lines of text, PictureReader
// turns them into a Picture, a Picture works out what one moment of it looks like, and the app only draws marks.

/**
 * A colour by meaning. The app picks the exact shade for light and dark, so every picture suits the design.
 * [Ground] is the colour behind the picture: it is for words on filled shapes and for gaps between them.
 */
enum class Ink { Line, Quiet, Red, Orange, Yellow, Green, Teal, Blue, Purple, Pink, Brown, Grey, White, Black, Ground }

/** Something the owner can change. [name] is the name used in the picture's formulas. */
data class Slider(val name: String, val label: String, val from: Double, val to: Double, val start: Double, val step: Double, val unit: String = "")

/**
 * One thing to draw. Positions are in dp from the top left of the picture.
 *
 * @property part Which line of the picture it came from. It stays the same from frame to frame, so the app can draw a
 * new part in when it arrives, and make a tapped part stand out.
 */
sealed interface Mark {
    val part: Int
    val ink: Ink
}

/** A line through the points x0, y0, x1, y1 and so on. Gaps are separate strokes. [light] is for the function lit. */
class Stroke(
    override val part: Int, override val ink: Ink, val points: FloatArray, val width: Float,
    val dashed: Boolean = false, val arrow: Boolean = false, val closed: Boolean = false, val alpha: Float = 1f, val light: Float = 0f,
) : Mark

/** A filled shape. [round] rounds its corners by that many dp. [light] is for the function lit. */
class Fill(
    override val part: Int, override val ink: Ink, val points: FloatArray, val round: Float = 0f, val alpha: Float = 1f, val light: Float = 0f,
) : Mark

/**
 * A filled circle, or a ring when [ring] is the width of its line. A [handle] invites a finger, so make it easy to see.
 *
 * @property ball It is round like a ball, so the light makes its upper left bright and its edge dark.
 */
class Disc(
    override val part: Int, override val ink: Ink, val x: Float, val y: Float, val radius: Float,
    val ring: Float = 0f, val handle: Boolean = false, val alpha: Float = 1f, val ball: Boolean = false,
) : Mark

/**
 * A surface with light on it, made of triangles that lie over each other in their order. Every triangle has three
 * corners of its own, and its colours run smoothly from corner to corner. Ask [colours] for them.
 *
 * @property points Three corners for each triangle: x0, y0, x1, y1, x2, y2 and so on.
 */
class Mesh internal constructor(
    override val part: Int, val points: FloatArray, private val from: ByteArray, private val to: ByteArray, private val mix: FloatArray,
    private val light: FloatArray, val alpha: Float = 1f,
) : Mark {
    override val ink get() = Ink.entries[from[0].toInt()]

    /** How many corners it has. */
    val corners get() = light.size

    /** The colour of every corner, as 0xAARRGGBB, into [into]. [inks] has the shade of each [Ink], in its order. [share] fades them all. */
    fun colours(inks: IntArray, into: IntArray, share: Float = 1f) {
        val see = (255 * (alpha * share).coerceIn(0f, 1f)).toInt() shl 24
        for (i in light.indices) {
            val ink = inks[from[i].toInt()]
            into[i] = see or (lit(if (mix[i] == 0f) ink else blend(ink, inks[to[i].toInt()], mix[i]), light[i]) and 0xFFFFFF)
        }
    }

    internal fun moved(points: FloatArray) = Mesh(part, points, from, to, mix, light, alpha)
}

/**
 * A small image, worked out point by point, that fills a place. [colours] has its rows from the top, as 0xAARRGGBB, and
 * is the same array as long as nothing in it changes.
 *
 * @property fromX The point of it that lies in the upper left corner of the place, with [fromY], when only a [share] of it is seen.
 */
class Raster(
    override val part: Int, val left: Float, val top: Float, val width: Float, val height: Float, val columns: Int, val rows: Int, val colours: IntArray,
    val fromX: Float = 0f, val fromY: Float = 0f, val share: Float = 1f,
) : Mark {
    override val ink get() = Ink.Blue
}

/** Words centred on [y]. [align] is -1 when [x] is their left edge, 0 for their middle and 1 for their right edge. */
class Words(
    override val part: Int, override val ink: Ink, val x: Float, val y: Float, val text: String, val size: Float,
    val align: Int = 0, val bold: Boolean = false, val alpha: Float = 1f,
) : Mark

/**
 * What the app knows when it asks for a frame.
 *
 * @property values The sliders, and whatever [Frame.touch] returned so far. Missing sliders use their start.
 * @property seconds Time since the picture started moving, for the parts that use it.
 * @property textWidth How wide some text is in dp at a size in sp, so labels can keep clear of each other.
 * @property deep Drawn shapes get a thickness, light and a view that a finger can turn. Graphs and charts stay flat.
 */
class Moment(
    val width: Float, val height: Float, val values: Map<String, Double> = emptyMap(), val seconds: Double = 0.0,
    val textScale: Float = 1f, val deep: Boolean = false, val textWidth: (text: String, size: Float, bold: Boolean) -> Float,
)

/** One moment of a picture. */
interface Frame {
    /** In drawing order. */
    val marks: List<Mark>

    /** A short sentence about what the owner is pointing at or has set, such as "At x = 1.5 the slope is 3.75." */
    val readout: String?

    /**
     * What a finger at this point changes, to merge into [Moment.values]. Empty when nothing there reacts, so the page
     * can scroll. A drag calls it again for every move, with [down] true only the first time.
     */
    fun touch(x: Float, y: Float, down: Boolean): Map<String, Double>

    /** How many things there are to point at, one after another. A graph to follow counts as several. */
    val stops: Int get() = 0

    /** What a finger chooses that goes from the first of them to the last, when it has come so far, from 0 to 1. */
    fun point(share: Double): Map<String, Double> = emptyMap()
}

/** Something Jarvis drew. Immutable, and safe to use on any thread. */
interface Picture {
    val title: String

    /** The text it was read from. It is saved with the chat, and the model edits it when the owner asks for a change. */
    val source: String
    val sliders: List<Slider>

    /** Whether anything moves by itself, so the app can offer pause. */
    val moves: Boolean

    /** Whether a finger can turn it, when it is drawn [Moment.deep]. */
    val turns: Boolean get() = false

    /** The height it would like for this width, in dp. */
    fun height(width: Float): Float

    /** The same for larger text, which needs more room. */
    fun height(width: Float, textScale: Float): Float = height(width)

    /** Quick enough to call for every screen refresh. */
    fun frame(moment: Moment): Frame

    /**
     * What a film changes when so much of its time has passed, from 0 to 1, to merge into [Moment.values]: it goes round
     * what is solid, comes closer to what never ends, and moves the sliders.
     */
    fun tour(share: Double): Map<String, Double> = emptyMap()

    /** What it shows, in words, for a screen reader. */
    fun describe(values: Map<String, Double> = emptyMap()): String
}

/** Reads a picture while the model is still writing it, so each part shows as soon as its line is finished. */
interface PictureReader {
    /** Adds what the model wrote next. Returns true when [picture] or [say] changed. */
    fun add(piece: String): Boolean

    /** Reads the last line, which may have no line break. */
    fun finish()

    /** What to show and speak: the picture's own words, growing as they arrive. */
    val say: String

    /** The picture so far, or null while there is nothing to draw. */
    val picture: Picture?

    /** Lines that made no sense, each with a reason that would help the model fix it. */
    val problems: List<String>
}
