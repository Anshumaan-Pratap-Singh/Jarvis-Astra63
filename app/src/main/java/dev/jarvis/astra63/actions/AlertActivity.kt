package dev.jarvis.astra63.actions

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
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
        val view = AlertView(this)
        view.stop.setOnClickListener { view.change { book.stop() } }
        view.snooze.setOnClickListener { view.change { book.snooze() } }
        setContentView(view)
        scope.launch {
            book.ringing.collect { alerts -> if (alerts.isEmpty()) finishAndRemoveTask() else view.show(alerts) }
        }
    }

    private fun AlertView.change(change: () -> List<Alert>) {
        try {
            change()
        } catch (failure: PartFailure) {
            problem(failure.message.orEmpty())
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
