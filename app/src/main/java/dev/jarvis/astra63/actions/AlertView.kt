package dev.jarvis.astra63.actions

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Everything on the full-screen alert: the time and what it is about in the middle of a large cell, whose arms every stroke of the
 * bell runs along, and two buttons that a sleepy thumb can't miss. They stay in place, and only the words above them scroll.
 */
@SuppressLint("ViewConstructor", "SetTextI18n")
internal class AlertView(context: Context) : FrameLayout(context) {
    private val palette = Persona.saved(context).room.palette
    private val glass = Glass.of(palette, resources.displayMetrics.density)
    private val line = palette.ink.toArgb()
    private val time = TimeView(context, line)
    private val arms = ArmsView(context, palette)
    private val kinds = text(17f, R.font.sans_medium, palette.second.toArgb())
    private val words = text(34f, R.font.sans_display, line)
    private val problem = text(17f, R.font.sans_semibold, line).apply { visibility = GONE }
    val snooze = button("Snooze ${AlertBook.SNOOZE.toMinutes()} minutes", 21f, R.font.sans_medium, live = false)
    val stop = button("Stop", 30f, R.font.sans_semibold, live = true)

    init {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        setBackgroundColor(palette.ground.toArgb())
        addView(arms, MATCH_PARENT, MATCH_PARENT)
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

    /** The arms begin round the time and the words, wherever they are. */
    private fun follow() {
        val at = Rect(0, 0, time.width, time.height)
        offsetDescendantRectToMyCoords(time, at)
        val last = Rect(0, 0, words.width, if (problem.visibility == VISIBLE) problem.bottom - words.top else words.height)
        offsetDescendantRectToMyCoords(words, last)
        val middle = (at.top + last.bottom) / 2f
        // The corners of the words are inside too, which takes a wider and a higher round than the words themselves.
        arms.round(at.exactCenterX(), middle, at.width() * 0.60f, (last.bottom - at.top) * 0.62f + dp(28))
    }

    fun show(alerts: List<Alert>) {
        val said = alerts.inWords()
        kinds.text = said.kinds
        kinds.visibility = if (said.kinds.isEmpty()) GONE else VISIBLE
        words.text = said.words
        words.textSize = when {
            said.words.length <= 40 -> 34f
            said.words.length <= 110 -> 26f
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
        letterSpacing = if (size > 30) -0.018f else 0f
        includeFontPadding = false
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun button(name: String, size: Float, font: Int, live: Boolean) = Button(context).apply {
        text = name
        textSize = size
        isAllCaps = false
        typeface = resources.getFont(font)
        letterSpacing = -0.015f
        setTextColor(if (live) glass.words(heated = true, cell = true).toArgb() else line)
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

/** The arms of a large cell that reach from the words to the edges of the screen. Every stroke of the bell runs outwards along them. */
@SuppressLint("ViewConstructor")
private class ArmsView(context: Context, private val palette: Palette) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val back = Paint()
    private val still = !ValueAnimator.areAnimatorsEnabled()
    private val at = FloatArray((PIECES + 1) * 2)
    private var x = 0f
    private var y = 0f
    private var across = 1f
    private var up = 1f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** What the arms grow from: its middle, and how far it reaches to the sides and up. */
    fun round(x: Float, y: Float, across: Float, up: Float) {
        this.x = x
        this.y = y
        this.across = across.coerceAtLeast(1f)
        this.up = up.coerceAtLeast(1f)
        back.shader = RadialGradient(
            x, y, max(width, height) * 0.62f, intArrayOf(palette.deep.toArgb(), lerp(palette.ground, palette.deep, 0.30f).toArgb(), palette.ground.toArgb()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), back)
        val now = if (still) 0.35f else drawingTime / 1000f
        val stroke = if (still) 0.35f else now % STROKE / STROKE
        for (i in 0 until ARMS) {
            val angle = (i + 0.5f + (luck(i, 1) - 0.5f) * 0.5f) / ARMS * 2 * PI.toFloat()
            reach(i, angle, cos(angle) * across * 0.97f, sin(angle) * up * 0.97f, max(width, height) * (0.20f + 0.10f * luck(i, 2)), (11 + 6 * luck(i, 3)) * density, now)
            arm(canvas, 0f, stroke, (11 + 6 * luck(i, 3)) * density)
            // One branch leaves it halfway.
            val fork = PIECES / 2
            val thin = (5 + 3 * luck(i, 4)) * density
            reach(i + ARMS, angle + if (luck(i, 5) > 0.5f) 0.75f else -0.75f, at[fork * 2] - x, at[fork * 2 + 1] - y, max(width, height) * 0.13f, thin, now)
            arm(canvas, 0.5f, stroke, thin)
        }
        // The cell itself, with a skin that lights up when the bell strikes.
        val lit = exp(-stroke * 5)
        paint.alpha = 255
        paint.style = Paint.Style.FILL
        paint.color = lerp(palette.ground, palette.main, 0.14f + 0.05f * lit).toArgb()
        canvas.drawOval(x - across, y - up, x + across, y + up, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3 * density
        paint.color = lerp(palette.main, palette.ink, 0.6f * lit).toArgb()
        canvas.drawOval(x - across, y - up, x + across, y + up, paint)
        if (!still) postInvalidateOnAnimation()
    }

    /** Works out where an arm runs that starts [dx], [dy] from the middle and goes [long] to the side of [angle]. It bends and sways. */
    private fun reach(seed: Int, angle: Float, dx: Float, dy: Float, long: Float, thick: Float, now: Float) {
        at[0] = x + dx
        at[1] = y + dy
        for (k in 1..PIECES) {
            val s = k / PIECES.toFloat()
            val turned = angle + sin(s * 5 + luck(seed, 6) * 6) * 0.75f * s + 0.10f * s * sin(now * 0.9f + seed)
            at[k * 2] = at[k * 2 - 2] + cos(turned) * long / PIECES
            at[k * 2 + 1] = at[k * 2 - 1] + sin(turned) * long / PIECES
        }
    }

    /** Draws it, first its dark side and then the light on it, thinner and thinner. It begins [from] of the way that the strokes take. */
    private fun arm(canvas: Canvas, from: Float, stroke: Float, thick: Float) {
        for (layer in 0..2) for (k in 0 until PIECES) {
            val s = k / PIECES.toFloat()
            val way = from + s * 0.6f
            var lit = 0f
            for (last in 0..1) {
                val off = (stroke + last) * 1.3f - way
                lit += exp(-off * off * 40) * (1 - way * 0.5f)
            }
            val colour = when (layer) {
                0 -> lerp(palette.ground, palette.main, 0.34f)
                1 -> lerp(lerp(palette.ground, palette.main, 0.62f), palette.main, lit.coerceAtMost(1f))
                else -> lerp(palette.main, palette.ink, 0.35f + 0.6f * lit.coerceAtMost(1f))
            }
            paint.color = colour.toArgb()
            paint.alpha = (255 * (1 - smooth(0.6f, 1f, way)) * if (layer == 2) 0.55f + 0.4f * lit.coerceAtMost(1f) else 1f).toInt()
            val wide = thick * (1 - 0.8f * s)
            paint.strokeWidth = wide * WIDTHS[layer]
            val aside = -wide * ASIDES[layer]
            canvas.drawLine(at[k * 2] + aside, at[k * 2 + 1] + aside, at[k * 2 + 2] + aside, at[k * 2 + 3] + aside, paint)
        }
    }

    private companion object {
        const val STROKE = 1.6f
        const val ARMS = 13
        const val PIECES = 18

        /** How wide the dark side, the arm itself and the light on it are, and how far these lie towards the light. */
        val WIDTHS = floatArrayOf(1f, 0.72f, 0.18f)
        val ASIDES = floatArrayOf(0f, 0.08f, 0.18f)

        fun luck(i: Int, n: Int) = (sin(i * 12.9898f + n * 78.233f) * 43758.547f).let { it - floor(it) }
    }
}
