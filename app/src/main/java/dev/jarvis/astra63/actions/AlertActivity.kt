package dev.jarvis.astra63.actions

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The full-screen alert, shown over the lock screen. It uses plain views and none of Jarvis's other parts, so it
 * opens quickly even before the phone has been unlocked.
 */
class AlertActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val book = JarvisAlerts.book(this)
        val title = text(40f)
        val detail = text(24f)
        val problem = text(18f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(48), dp(24), dp(48))
            addView(title)
            addView(detail)
            addView(problem)
            addView(button("Stop") { change(problem) { book.stop() } })
            addView(button("Snooze 10 minutes") { change(problem) { book.snooze() } })
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(0x15, 0x21, 0x1C))
            isFillViewport = true
            // Keeps clear of the status and navigation bars, which overlap apps from Android 15.
            fitsSystemWindows = true
            addView(column, MATCH_PARENT, MATCH_PARENT)
        })
        scope.launch {
            book.ringing.collect { alerts ->
                if (alerts.isEmpty()) return@collect finishAndRemoveTask()
                title.text = alerts.map { it.title() }.distinct().joinToString(" and ")
                detail.text = alerts.joinToString("\n") { it.detail(this@AlertActivity) }
            }
        }
    }

    private fun change(problem: TextView, change: () -> List<Alert>) {
        try {
            change()
        } catch (failure: PartFailure) {
            problem.text = failure.message
        }
    }

    private fun text(size: Float) = TextView(this).apply {
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(0xEC, 0xF3, 0xEA))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun button(name: String, press: () -> Unit) = Button(this).apply {
        text = name
        textSize = 22f
        isAllCaps = false
        minHeight = dp(72)
        setOnClickListener { press() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(24) }
    }

    private fun dp(size: Int) = (size * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
