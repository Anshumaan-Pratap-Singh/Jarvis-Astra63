package dev.jarvis.astra63.actions

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.look.Persona
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** Everything on the full-screen alert. The buttons stay in place, and only the words above them scroll. */
@SuppressLint("ViewConstructor", "SetTextI18n")
internal class AlertView(context: Context) : LinearLayout(context) {
    private val look = Persona.saved(context).field
    private val line = look.line.toArgb()
    private val kinds = text(17f, 400, look.quiet.toArgb())
    private val words = text(44f, 600, line)
    private val problem = text(17f, 600, line).apply { visibility = GONE }
    private val bell = BellView(context, line, look.main.toArgb())
    val snooze = button("Snooze ${AlertBook.SNOOZE.toMinutes()} minutes", filled = false, tall = 64, size = 18f)
    val stop = button("Stop", filled = true, tall = 72, size = 22f)

    init {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        orientation = if (wide) HORIZONTAL else VERTICAL
        setBackgroundColor(look.ground.toArgb())
        // Keeps clear of the status and navigation bars, which overlap apps from Android 15.
        fitsSystemWindows = true
        val page = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, dp(32), 0, 0)
            addView(kinds, at(bottom = 8))
            addView(words, at())
            addView(problem, at(top = 16))
            addView(bell, LayoutParams(MATCH_PARENT, 0, 1f))
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(page, MATCH_PARENT, WRAP_CONTENT)
        }
        val buttons = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            addView(snooze, at())
            addView(stop, at(top = 14, bottom = 20))
        }
        addView(scroll, if (wide) LayoutParams(0, MATCH_PARENT, 1.2f) else LayoutParams(MATCH_PARENT, 0, 1f))
        addView(buttons, if (wide) LayoutParams(0, MATCH_PARENT, 1f) else LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun show(alerts: List<Alert>) {
        val said = alerts.inWords()
        kinds.text = said.kinds
        kinds.visibility = if (said.kinds.isEmpty()) GONE else VISIBLE
        words.text = said.words
        words.textSize = when {
            said.words.length <= 40 -> 44f
            said.words.length <= 110 -> 30f
            else -> 22f
        }
        bell.setTime(alerts.first().dueMs)
    }

    fun problem(text: String) {
        problem.text = text
        problem.visibility = if (text.isEmpty()) GONE else VISIBLE
    }

    private fun text(size: Float, weight: Int, colour: Int) = TextView(context).apply {
        textSize = size
        figtree(weight)
        setTextColor(colour)
        letterSpacing = if (size > 30) -0.025f else 0f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun button(name: String, filled: Boolean, tall: Int, size: Float) = Button(context).apply {
        text = name
        textSize = size
        isAllCaps = false
        figtree(700)
        minHeight = dp(tall)
        setPadding(dp(20), dp(10), dp(20), dp(10))
        setTextColor(if (filled) look.on.toArgb() else line)
        background = GradientDrawable().apply {
            cornerRadius = dp(42).toFloat()
            if (filled) setColor(look.main.toArgb()) else setStroke(dp(2), line)
        }
        val states = StateListAnimator()
        states.addState(intArrayOf(android.R.attr.state_pressed), sized(0.97f, 90))
        states.addState(intArrayOf(), sized(1f, 180))
        stateListAnimator = states
    }

    /** Buttons give way a little under the finger, as everywhere in the app. */
    private fun View.sized(to: Float, ms: Long) = ObjectAnimator.ofPropertyValuesHolder(
        this, PropertyValuesHolder.ofFloat(View.SCALE_X, to), PropertyValuesHolder.ofFloat(View.SCALE_Y, to),
    ).setDuration(ms)

    private fun at(top: Int = 0, bottom: Int = 0) =
        LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(24), dp(top), dp(24), dp(bottom)) }

    private fun dp(size: Int) = (size * resources.displayMetrics.density).toInt()
}

private fun TextView.figtree(weight: Int) {
    typeface = resources.getFont(
        when {
            weight >= 700 -> R.font.figtree_bold
            weight >= 600 -> R.font.figtree_semibold
            weight >= 500 -> R.font.figtree_medium
            else -> R.font.figtree_regular
        },
    )
}

/** The time that has come, with rings that spread from it like the sound of a bell. */
@SuppressLint("ViewConstructor")
private class BellView(context: Context, line: Int, main: Int) : View(context) {
    private val density = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = main
        style = Paint.Style.STROKE
    }
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = line
        typeface = resources.getFont(R.font.figtree_bold)
        textAlign = Paint.Align.CENTER
        letterSpacing = -0.035f
        fontFeatureSettings = "tnum"
    }
    private val still = !ValueAnimator.areAnimatorsEnabled()
    private var time = ""
    private var half = ""

    init {
        minimumHeight = (250 * density).toInt()
    }

    fun setTime(atMs: Long) {
        val whole = DateFormat.is24HourFormat(context)
        time = SimpleDateFormat(if (whole) "HH:mm" else "h:mm", Locale.UK).format(Date(atMs))
        half = if (whole) "" else SimpleDateFormat("a", Locale.UK).format(Date(atMs)).lowercase()
        contentDescription = "Set for $time $half".trim()
        invalidate()
    }

    override fun onMeasure(width: Int, height: Int) {
        val given = MeasureSpec.getSize(height)
        val tall = if (MeasureSpec.getMode(height) == MeasureSpec.EXACTLY) maxOf(given, minimumHeight) else minimumHeight
        setMeasuredDimension(MeasureSpec.getSize(width), tall)
    }

    override fun onDraw(canvas: Canvas) {
        val middle = height / 2f
        val r = min(120 * min(1f, height / density / 380), width / density * 0.30f) * density
        ring.strokeWidth = 5 * density
        ring.alpha = 255
        canvas.drawCircle(width / 2f, middle, r, ring)
        if (!still) {
            // Three rings are always on their way out, each fainter as it grows.
            for (i in 0..2) {
                val out = (drawingTime % RING_MS / RING_MS.toFloat() + i / 3f) % 1f
                ring.strokeWidth = (5 - 3.5f * out) * density
                ring.alpha = ((1 - out) * (1 - out) * 190).toInt()
                canvas.drawCircle(width / 2f, middle, r * (1 + 0.62f * out), ring)
            }
            postInvalidateOnAnimation()
        }
        letters.textSize = r * 0.6f
        val shift = if (half.isEmpty()) 0f else r * 0.1f
        canvas.drawText(time, width / 2f, middle - (letters.ascent() + letters.descent()) / 2 - shift, letters)
        if (half.isNotEmpty()) {
            letters.textSize = r * 0.2f
            canvas.drawText(half, width / 2f, middle + r * 0.46f, letters)
        }
    }

    private companion object {
        const val RING_MS = 2_400L
    }
}
