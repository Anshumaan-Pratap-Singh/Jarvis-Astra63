package dev.jarvis.astra63.actions

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.Color as ComposeColour
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.look.Persona
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Everything on the full-screen alert: the time as large as the screen is wide, what it is about, and two tall plates that a
 * sleepy thumb can't miss. The plates stay in place, and only the words above them scroll.
 */
@SuppressLint("ViewConstructor", "SetTextI18n")
internal class AlertView(context: Context) : LinearLayout(context) {
    private val look = Persona.saved(context).field
    private val line = look.line.toArgb()
    private val time = TimeView(context, line)
    private val bell = BellView(context, look.main.toArgb())
    private val kinds = text(17f, R.font.sans_medium, look.quiet.toArgb())
    private val words = text(47f, R.font.sans_display, line)
    private val problem = text(17f, R.font.sans_semibold, line).apply { visibility = GONE }
    val snooze = plate("Snooze ${AlertBook.SNOOZE.toMinutes()} minutes", look.soft.toArgb(), line)
    val stop = plate("Stop", look.main.toArgb(), look.on.toArgb())

    init {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        orientation = if (wide) HORIZONTAL else VERTICAL
        setBackgroundColor(look.ground.toArgb())
        // Keeps clear of the status and navigation bars, which overlap apps from Android 15.
        fitsSystemWindows = true
        val said = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(kinds, at(top = 20, bottom = 4))
            addView(words, at())
            addView(problem, at(top = 16, bottom = 20))
        }
        val page = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(time, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(SIDE), dp(24), dp(SIDE), 0) })
            addView(bell, LayoutParams(MATCH_PARENT, dp(56)).apply { setMargins(dp(SIDE), dp(12), dp(SIDE), 0) })
            addView(said)
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(page, MATCH_PARENT, WRAP_CONTENT)
        }
        val plates = LinearLayout(context).apply {
            orientation = if (wide) VERTICAL else HORIZONTAL
            setPadding(dp(RIM), dp(RIM), dp(RIM), dp(RIM))
            addView(snooze, if (wide) LayoutParams(MATCH_PARENT, 0, 1f) else LayoutParams(0, MATCH_PARENT, 1f))
            addView(stop, (if (wide) LayoutParams(MATCH_PARENT, 0, 1.4f) else LayoutParams(0, MATCH_PARENT, 1.4f)).apply { if (wide) topMargin = dp(GAP) else leftMargin = dp(GAP) })
        }
        addView(scroll, if (wide) LayoutParams(0, MATCH_PARENT, 1.5f) else LayoutParams(MATCH_PARENT, 0, 1f))
        addView(plates, if (wide) LayoutParams(0, MATCH_PARENT, 1f) else LayoutParams(MATCH_PARENT, dp(PLATES)))
    }

    fun show(alerts: List<Alert>) {
        val said = alerts.inWords()
        kinds.text = said.kinds
        kinds.visibility = if (said.kinds.isEmpty()) GONE else VISIBLE
        words.text = said.words
        words.textSize = when {
            said.words.length <= 40 -> 47f
            said.words.length <= 110 -> 31f
            else -> 22f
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
        letterSpacing = if (size > 30) -0.03f else 0f
        includeFontPadding = false
        if (size > 30) setLineSpacing(0f, 0.96f)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun plate(name: String, ground: Int, colour: Int) = Button(context).apply {
        text = name
        textSize = 25f
        isAllCaps = false
        typeface = resources.getFont(R.font.sans_semibold)
        letterSpacing = -0.015f
        gravity = Gravity.START or Gravity.BOTTOM
        setPadding(dp(14), dp(12), dp(14), dp(16))
        setTextColor(colour)
        stateListAnimator = null
        fun cut(colour: Int) = GradientDrawable().apply {
            cornerRadius = dp(CORNER).toFloat()
            setColor(colour)
        }
        background = StateListDrawable().apply {
            setExitFadeDuration(220)
            addState(intArrayOf(android.R.attr.state_pressed), cut(ComposeColour(colour).copy(alpha = 0.16f).compositeOver(ComposeColour(ground)).toArgb()))
            addState(intArrayOf(), cut(ground))
        }
    }

    private fun at(top: Int = 0, bottom: Int = 0) =
        LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(SIDE), dp(top), dp(SIDE), dp(bottom)) }

    private fun dp(size: Int) = (size * resources.displayMetrics.density).toInt()

    private companion object {
        const val SIDE = 20
        const val RIM = 8
        const val GAP = 2
        const val CORNER = 7
        const val PLATES = 212
    }
}

/** The time that has come, as wide as there is room for. */
@SuppressLint("ViewConstructor")
private class TimeView(context: Context, colour: Int) : View(context) {
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        typeface = resources.getFont(R.font.sans_display)
        letterSpacing = -0.045f
        fontFeatureSettings = "tnum"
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
        letters.textSize = (100f * wide / letters.measureText("00:00") * if (half.isEmpty()) 1f else 0.86f).coerceAtMost(210 * resources.displayMetrics.density)
        small.textSize = letters.textSize * 0.16f
        setMeasuredDimension(wide, (letters.textSize * TALL).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val line = height * 0.97f
        // Digits have some room of their own at the left, which would look like a wrong margin at this size.
        val x = -letters.textSize * 0.055f
        canvas.drawText(time, x, line, letters)
        if (half.isNotEmpty()) canvas.drawText(half, x + letters.measureText(time) + small.textSize * 0.35f, line, small)
    }

    private companion object {
        /** Digits are so tall, compared with the size of the letters. */
        const val TALL = 0.76f
    }
}

/** The sound of the bell as a line of bars, which swell with every stroke and die away to the right. */
@SuppressLint("ViewConstructor")
private class BellView(context: Context, colour: Int) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint().apply { color = colour }
    private val still = !ValueAnimator.areAnimatorsEnabled()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val wide = 3 * density
        val apart = 5 * density
        val bars = ((width + apart - wide) / apart).toInt()
        val now = if (still) 0.42f else drawingTime % STROKE_MS / STROKE_MS.toFloat()
        for (i in 0 until bars) {
            // What was struck now is at the left, and what was struck before has got further.
            val at = i / bars.toFloat()
            var loud = 0f
            for (back in 0..1) {
                val since = now + back - at * REACH
                if (since > 0) loud += exp(-since * 3.2f) * (0.55f + 0.45f * sin(since * 11 * PI.toFloat() + i * 0.9f))
            }
            val high = (loud.coerceIn(0f, 1f) * (1 - 0.45f * at) * height).coerceAtLeast(wide)
            canvas.drawRect(i * apart, (height - high) / 2, i * apart + wide, (height + high) / 2, paint)
        }
        if (!still) postInvalidateOnAnimation()
    }

    private companion object {
        const val STROKE_MS = 1_600L

        /** So many strokes are on their way at once. */
        const val REACH = 0.85f
    }
}
