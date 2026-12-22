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
import android.graphics.Path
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
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.look.LineMode
import dev.jarvis.astra63.look.LineMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** Everything on the full-screen alert. The buttons stay in place, and only the words above them scroll. */
@SuppressLint("ViewConstructor", "SetTextI18n")
internal class AlertView(context: Context) : LinearLayout(context) {
    private val kinds = text(17f, 400, R.color.quiet)
    private val words = text(44f, 600, R.color.line)
    private val problem = text(17f, 600, R.color.line).apply { visibility = GONE }
    private val bell = BellView(context)
    val snooze = button("Snooze ${AlertBook.SNOOZE.toMinutes()} minutes", filled = false, tall = 64, size = 18f)
    val stop = button("Stop", filled = true, tall = 84, size = 22f)

    init {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        orientation = if (wide) HORIZONTAL else VERTICAL
        setBackgroundColor(context.getColor(R.color.ground))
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
        setTextColor(context.getColor(colour))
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
        setTextColor(context.getColor(if (filled) R.color.ground else R.color.line))
        background = GradientDrawable().apply {
            cornerRadius = dp(42).toFloat()
            if (filled) setColor(context.getColor(R.color.line)) else setStroke(dp(2), context.getColor(R.color.line))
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

/** The line as a bell around the time that has come, drawn with the same shapes as on the main screen. */
@SuppressLint("ViewConstructor")
private class BellView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val motion = LineMotion()
    private val path = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.line)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.line)
        typeface = resources.getFont(R.font.figtree_bold)
        textAlign = Paint.Align.CENTER
        letterSpacing = -0.035f
        fontFeatureSettings = "tnum"
    }
    private val still = !ValueAnimator.areAnimatorsEnabled()
    private var time = ""
    private var half = ""
    private var last = 0L

    init {
        minimumHeight = (230 * density).toInt()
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
        val wide = width / density
        val tall = height / density
        if (still) {
            motion.settle(LineMode.Ringing, 0f, wide, 0f, tall)
        } else {
            val now = drawingTime
            motion.step(if (last == 0L) 16f else (now - last).toFloat(), LineMode.Ringing, 0f, wide, 0f, tall)
            last = now
            postInvalidateOnAnimation()
        }
        val middle = motion.middle * density
        line.strokeWidth = motion.weight * density
        path.rewind()
        for (i in 0 until LineMotion.COUNT) {
            val x = motion.x[i] * density
            val y = middle + motion.y[i] * density
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, line)
        val r = min(128 * min(1f, tall / 380), wide * 0.33f) * density
        letters.textSize = r * 0.6f
        val shift = if (half.isEmpty()) 0f else r * 0.1f
        canvas.drawText(time, width / 2f, middle - (letters.ascent() + letters.descent()) / 2 - shift, letters)
        if (half.isNotEmpty()) {
            letters.textSize = r * 0.2f
            canvas.drawText(half, width / 2f, middle + r * 0.46f, letters)
        }
    }
}
