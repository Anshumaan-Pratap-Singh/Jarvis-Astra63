package dev.jarvis.astra63.films

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.jarvis.astra63.core.films.Course
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.films.Footage
import dev.jarvis.astra63.core.films.glances
import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.look.FilmWords
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.visual.Arrivals
import dev.jarvis.astra63.visual.EaseInOut
import dev.jarvis.astra63.visual.Glide
import dev.jarvis.astra63.visual.Pen
import kotlin.math.max

/**
 * A drawing that draws itself and shows all it has, with its title above it and what is said about it below, before the
 * colours of [room].
 *
 * @param telling How long it takes to say what [Drawn.told] has, or how long to read it when nobody can say it.
 */
internal class DrawnFootage(context: Context, drawn: Drawn, telling: Float, room: Room, override val size: Int = SIZE) : Footage {
    private val picture = drawn.picture
    private val wide: Float
    private val density: Density
    private val measurer: TextMeasurer
    private val pen: Pen
    private val behind = room.palette.sheet
    private val line = room.field.line
    private val quiet = room.field.quiet
    private val title: TextLayoutResult?

    /** The room for the drawing begins so far from the top and is so high, in dp. */
    private val top: Float
    private val high: Float

    /** How high the drawing is. When that is more than its room, the film goes along it from its top to its end. */
    private val whole: Float
    private val course: Course

    private val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(android.graphics.Canvas(bitmap))
    private val scope = CanvasDrawScope()
    private val arrivals = Arrivals()
    private val glide = Glide()

    /** Words below the drawing, and when they are there. */
    private class Told(val from: Float, val to: Float, val words: TextLayoutResult)
    private val told: List<Told>
    private var said: String? = null
    private var pointed: TextLayoutResult? = null

    init {
        val first = picture.frame(Moment(WIDTHS.first(), WIDTHS.first(), deep = true) { text, size, _ -> text.length * size * 0.55f })
        course = Course(picture, first.stops, if (drawn.told == null) 0f else telling, drawn.seconds)
        val head = if (picture.title.isEmpty()) EDGE else HEAD
        val foot = if (course.tells || course.points || picture.moves && first.readout != null) FOOT else EDGE
        // The smaller everything is drawn, the more of it there is room for. What moves has to be seen all at once, and
        // may shrink for that. What there is to read stays large, and the film goes along it.
        val moves = picture.moves || picture.turns || picture.sliders.isNotEmpty()
        val tight = if (moves) 1.5f else 1.3f
        wide = WIDTHS.firstOrNull { picture.height(it) <= (it - head - foot) * tight } ?: if (moves) WIDTHS.last() else WIDTHS.first()
        density = Density(size / wide)
        measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, 0)
        pen = Pen(measurer, FilmWords.bodyLarge, density, behind, line, quiet)
        title = picture.title.ifEmpty { null }?.let { measured(it, FilmWords.headlineMedium, 1) }
        top = head
        high = wide - head - foot
        whole = if (!moves && picture.height(wide) > high * tight) picture.height(wide) else high
        told = drawn.told?.takeIf { course.tells }?.let { glances(it, Course.BEFORE, telling) }.orEmpty().map { Told(it.from, it.to, measured(it.words, FilmWords.titleLarge, 2)) }
        arrivals.expect(emptyList())
        arrivals.begin(frame(0f, course.values(0f)).marks, 0L)
    }

    override val seconds = course.seconds

    /** Whether what it shows is told. */
    val tells get() = course.tells

    private fun measured(text: String, style: TextStyle, lines: Int) =
        measurer.measure(text, style, maxLines = lines, constraints = Constraints(maxWidth = ((wide - 2 * EDGE) * density.density).toInt()))

    private fun frame(second: Float, values: Map<String, Double>): Frame =
        picture.frame(Moment(wide, whole, values, second.toDouble(), 1f, deep = true, pen.textWidth))

    override fun draw(frame: Int, into: IntArray) {
        val second = frame / Film.RATE.toFloat()
        val values = course.values(second)
        val plain = frame(second, values)
        val shown = course.pointing(second)?.let { share -> frame(second, values + plain.point(share)) } ?: plain
        val now = (course.drawn(second) * ARRIVING_NS).toLong()
        if (now >= ARRIVING_NS) arrivals.know(shown.marks)
        arrivals.tidy(now)
        scope.draw(density, LayoutDirection.Ltr, canvas, Size(size.toFloat(), size.toFloat())) {
            drawRect(behind)
            title?.let { drawText(it, line, Offset(EDGE.toPx(), (top.toPx() - it.size.height) * 0.62f), alpha = soft(second / SOFT)) }
            clipRect(0f, max(0f, top - SPARE).toPx(), size.width, (top + high + SPARE).toPx()) {
                translate(0f, (top - (whole - high) * along(second)).toPx()) {
                    clipRect(0f, -SPARE.toPx(), size.width, (whole + SPARE).toPx()) {
                        pen.draw(this, shown.marks, arrivals, glide, now, 0f, -1, 0f)
                    }
                }
            }
            below(second, shown.readout.takeIf { shown !== plain || picture.moves })
        }
        bitmap.getPixels(into, 0, size, 0, 0, size, size)
    }

    /** How far the film has gone along a drawing that is higher than its room, from 0 to 1. */
    private fun along(second: Float) = EaseInOut.transform(((second - REST) / max(1f, seconds - 2 * REST)).coerceIn(0f, 1f))

    /** What is said now, or else the [readout] of what is pointed at. */
    private fun DrawScope.below(second: Float, readout: String?) {
        told.find { second >= it.from && second < it.to }?.let {
            write(it.words, line, soft((second - it.from) / SOFT) * soft((it.to - second) / SOFT))
            return
        }
        if (readout == null) return
        if (readout != said) {
            said = readout
            pointed = measured(readout, FilmWords.titleSmall, 2)
        }
        pointed?.let { write(it, quiet, 1f) }
    }

    private fun DrawScope.write(words: TextLayoutResult, colour: Color, alpha: Float) =
        drawText(words, colour, Offset(EDGE.toPx(), (top + high + ABOVE).toPx()), alpha = alpha)

    private fun Float.toPx() = this * density.density
    private fun soft(share: Float) = share.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        const val SIZE = 1080

        /** How wide the film is in dp, from large letters to small ones. */
        val WIDTHS = listOf(400f, 440f, 480f, 530f, 580f)
        const val HEAD = 76f
        const val FOOT = 84f
        const val EDGE = 26f

        /** So far below the drawing the words begin. */
        const val ABOVE = 12f

        /** Lines may go so far beyond their room. */
        const val SPARE = 6f
        const val SOFT = 0.3f
        const val REST = 2f

        /** So long it takes on the screen until everything is drawn. */
        const val ARRIVING_NS = 1.4e9f
    }
}
