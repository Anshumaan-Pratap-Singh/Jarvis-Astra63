package dev.jarvis.astra63.actions

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.look.Glass
import dev.jarvis.astra63.look.Palette
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.smooth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Everything on the full-screen alert: the time and what it is about in the middle of a stream, which every stroke of the bell runs
 * through, and two pieces of glass that a sleepy thumb can't miss. They stay in place, and only the words above them scroll.
 */
@SuppressLint("ViewConstructor", "SetTextI18n")
internal class AlertView(context: Context) : FrameLayout(context) {
    private val palette = Persona.saved(context).room.palette
    private val glass = Glass.of(palette, resources.displayMetrics.density)
    private val line = palette.ink.toArgb()
    private val time = TimeView(context, line)
    private val stream = StreamView(context, palette)
    private val kinds = text(17f, R.font.sans_medium, palette.second.toArgb())
    private val words = text(40f, R.font.sans_light, line)
    private val problem = text(17f, R.font.sans_semibold, line).apply { visibility = GONE }
    val snooze = button("Snooze ${AlertBook.SNOOZE.toMinutes()} minutes", 21f, R.font.sans_medium, live = false)
    val stop = button("Stop", 30f, R.font.sans_semibold, live = true)

    init {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        setBackgroundColor(palette.ground.toArgb())
        addView(stream, MATCH_PARENT, MATCH_PARENT)
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(time, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(SIDE * 2), dp(SIDE), dp(SIDE * 2), dp(28)) })
            addView(kinds, at(bottom = 6))
            addView(words, at())
            addView(problem, at(top = 16, bottom = 20))
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(24))
            addView(page, MATCH_PARENT, WRAP_CONTENT)
            setOnScrollChangeListener { _, _, _, _, _ -> follow() }
        }
        val plates = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(RIM), dp(RIM), dp(RIM), dp(RIM))
            addView(snooze, LinearLayout.LayoutParams(MATCH_PARENT, dp(SNOOZE)))
            addView(stop, LinearLayout.LayoutParams(MATCH_PARENT, dp(STOP)).apply { topMargin = dp(GAP) })
        }
        val both = LinearLayout(context).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            // Keeps clear of the status and navigation bars, which overlap apps from Android 15.
            fitsSystemWindows = true
            addView(scroll, if (wide) LinearLayout.LayoutParams(0, MATCH_PARENT, 1.4f) else LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(plates, if (wide) LinearLayout.LayoutParams(0, MATCH_PARENT, 1f) else LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        addView(both, MATCH_PARENT, MATCH_PARENT)
        page.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> follow() }
    }

    /** The lines part round the time and the words, wherever they are. */
    private fun follow() {
        val at = Rect(0, 0, time.width, time.height)
        offsetDescendantRectToMyCoords(time, at)
        val last = Rect(0, 0, words.width, if (problem.visibility == VISIBLE) problem.bottom - words.top else words.height)
        offsetDescendantRectToMyCoords(words, last)
        val middle = (at.top + last.bottom) / 2f
        // The corners of the words are inside too, which takes a wider and a higher round than the words themselves.
        stream.round(at.exactCenterX(), middle, at.width() * 0.86f, (last.bottom - at.top) * 0.66f + dp(20))
    }

    fun show(alerts: List<Alert>) {
        val said = alerts.inWords()
        kinds.text = said.kinds
        kinds.visibility = if (said.kinds.isEmpty()) GONE else VISIBLE
        words.text = said.words
        words.textSize = when {
            said.words.length <= 40 -> 40f
            said.words.length <= 110 -> 28f
            else -> 21f
        }
        time.set(alerts.first().dueMs)
    }

    fun problem(text: String) {
        problem.text = text
        problem.visibility = if (text.isEmpty()) GONE else VISIBLE
    }

    private fun text(size: Float, font: Int, colour: Int) = TextView(context).apply {
        textSize = size
        typeface = resources.getFont(font)
        setTextColor(colour)
        gravity = Gravity.CENTER_HORIZONTAL
        letterSpacing = if (size > 30) -0.03f else 0f
        includeFontPadding = false
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun button(name: String, size: Float, font: Int, live: Boolean) = Button(context).apply {
        text = name
        textSize = size
        isAllCaps = false
        typeface = resources.getFont(font)
        letterSpacing = -0.015f
        setTextColor(line)
        stateListAnimator = null
        background = GlassDrawable(glass, resources.displayMetrics.density, live)
    }

    private fun at(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(SIDE), dp(top), dp(SIDE), dp(bottom)) }

    private fun dp(size: Int) = (size * resources.displayMetrics.density).toInt()

    private companion object {
        const val SIDE = 24
        const val RIM = 14
        const val GAP = 14
        const val SNOOZE = 72
        const val STOP = 112
    }
}

/** A drop of glass that glows, or a clear piece of it, behind a button of the old kind. It lights up under a finger. */
private class GlassDrawable(private val glass: Glass, density: Float, private val live: Boolean) : Drawable() {
    private val scale = Density(density)
    private val scope = CanvasDrawScope()
    private var light = 0f
    private var pressed = false

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val now = android.R.attr.state_pressed in state || android.R.attr.state_focused in state
        if (now == pressed) return false
        pressed = now
        return true
    }

    override fun draw(canvas: Canvas) {
        val goal = if (pressed) 1f else 0f
        light += (goal - light) * if (pressed) 0.6f else 0.14f
        val size = Size(bounds.width().toFloat(), bounds.height().toFloat())
        scope.draw(scale, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), size) {
            with(glass) { if (live) drop(center, size.width / 2, size.height / 2, heated = true, light = light) else sheet(corner = size.height / 2, light = light) }
        }
        if (abs(goal - light) > 0.01f) invalidateSelf()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Android no longer asks for it.")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** The time that has come, as wide as there is room for. */
@SuppressLint("ViewConstructor")
private class TimeView(context: Context, colour: Int) : View(context) {
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        typeface = resources.getFont(R.font.sans_display)
        letterSpacing = -0.045f
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        typeface = resources.getFont(R.font.sans_semibold)
    }
    private var time = ""
    private var half = ""

    fun set(atMs: Long) {
        val whole = DateFormat.is24HourFormat(context)
        time = SimpleDateFormat(if (whole) "HH:mm" else "h:mm", Locale.UK).format(Date(atMs))
        half = if (whole) "" else SimpleDateFormat("a", Locale.UK).format(Date(atMs)).lowercase()
        contentDescription = "Set for $time $half".trim()
        requestLayout()
        invalidate()
    }

    override fun onMeasure(width: Int, height: Int) {
        val wide = MeasureSpec.getSize(width)
        // Four digits always have the same size, so 7:30 isn't larger than 10:30.
        letters.textSize = 100f
        letters.textSize = (100f * wide / letters.measureText("00:00") * if (half.isEmpty()) 1f else 0.84f).coerceAtMost(210 * resources.displayMetrics.density)
        small.textSize = letters.textSize * 0.16f
        setMeasuredDimension(wide, (letters.textSize * TALL).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val line = height * 0.97f
        val apart = small.textSize * 0.35f
        val wide = letters.measureText(time) + if (half.isEmpty()) 0f else apart + small.measureText(half)
        val x = (width - wide) / 2
        canvas.drawText(time, x, line, letters)
        if (half.isNotEmpty()) canvas.drawText(half, x + letters.measureText(time) + apart, line, small)
    }

    private companion object {
        /** Digits are so tall, compared with the size of the letters. */
        const val TALL = 0.76f
    }
}

/**
 * Fine shining lines that stream from side to side and part round the words. Every stroke of the bell runs outwards through them and
 * dies away.
 */
@SuppressLint("ViewConstructor")
private class StreamView(context: Context, private val palette: Palette) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val back = Paint()
    private val still = !ValueAnimator.areAnimatorsEnabled()
    private val path = Path()
    private val heights = FloatArray(PIECES + 1)
    private var x = 0f
    private var y = 0f
    private var across = 1f
    private var up = 1f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** What the lines go round: its middle, and how far it reaches to the sides and up. */
    fun round(x: Float, y: Float, across: Float, up: Float) {
        this.x = x
        this.y = y
        this.across = across.coerceAtLeast(1f)
        this.up = up.coerceAtLeast(1f)
        back.shader = RadialGradient(
            x, y, max(width, height) * 0.62f, intArrayOf(lerp(palette.ground, palette.deep, 0.95f).toArgb(), lerp(palette.ground, palette.deep, 0.30f).toArgb(), palette.ground.toArgb()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), back)
        val now = if (still) 0.35f else drawingTime / 1000f
        val stroke = if (still) 0.35f else now % STROKE / STROKE
        val middle = (LINES - 1) / 2f
        for (i in 0 until LINES) {
            val part = (i - middle) / middle
            val side = if (part < 0) -1f else 1f
            val from = abs(part).pow(1.15f) * REACH + 0.02f
            val luck = (sin(i * 12.9898f) * 43758.547f).let { it - floor(it) }
            path.rewind()
            for (k in 0..PIECES) {
                val along = width * k / PIECES.toFloat()
                val a = (along - x) / across
                val high = from + 0.05f * sin(a * 1.7f - now * 0.9f + i * 0.21f)
                // The way of water round a stone, found in a few steps.
                var v = max(high, sqrt(max(0f, 1 - a * a))) + 0.02f
                repeat(4) {
                    val r = a * a + v * v
                    val off = v * (1 - 1 / r) - high
                    v = max(v - off / max(1 - 1 / r + 2 * v * v / (r * r), 0.05f), sqrt(max(0f, 1 - a * a)) + 0.001f)
                }
                val far = sqrt(a * a + v * v) - 1
                var rings = 0f
                for (back in 0..1) {
                    val since = stroke + back - far * 0.42f
                    if (since > 0) rings += exp(-since * 3.4f - far * 0.5f) * sin(since * 9 * PI.toFloat())
                }
                heights[k] = y + side * (v + rings * 0.085f) * up
                if (k == 0) path.moveTo(along, heights[k]) else path.lineTo(along, heights[k])
            }
            val fades = 1 - smooth(0.55f, 1f, abs(part))
            val colour = if (luck > 0.90f) palette.hot else if (luck > 0.55f) palette.second else palette.main
            paint.color = colour.toArgb()
            paint.alpha = (255 * fades * (0.26f + 0.34f * luck)).toInt()
            paint.strokeWidth = density * if (luck > 0.82f) 2.4f else 1.1f
            canvas.drawPath(path, paint)
            // A light runs along some of them.
            if (i % 3 == 0) {
                val at = ((now * (0.16f + 0.10f * luck) + luck * 7) % 1.3f * PIECES).toInt()
                for (step in 0 until TAIL) {
                    val piece = at - step
                    if (piece !in 0 until PIECES) continue
                    paint.color = palette.ink.toArgb()
                    paint.alpha = (230 * fades * (1 - step / TAIL.toFloat()).pow(1.6f)).toInt()
                    canvas.drawLine(width * piece / PIECES.toFloat(), heights[piece], width * (piece + 1) / PIECES.toFloat(), heights[piece + 1], paint)
                }
            }
        }
        if (!still) postInvalidateOnAnimation()
    }

    private companion object {
        const val STROKE = 1.6f
        const val LINES = 44
        const val PIECES = 56
        const val TAIL = 14

        /** How far the outermost lines run from the words, compared with how high their own space is. */
        const val REACH = 2.2f
    }
}
