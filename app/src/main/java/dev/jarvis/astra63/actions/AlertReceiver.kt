package dev.jarvis.astra63.actions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.hearing.CallNotes

/** Hears from Android when an alert is due, and when its alarms must be set again. Works with the app closed. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FIRE -> fire(context, intent.data?.schemeSpecificPart?.toLongOrNull() ?: return)
            // If a change can't be saved, the alert keeps ringing and the owner can try again.
            STOP -> quietly { JarvisAlerts.book(context).stop() }
            SNOOZE -> quietly { JarvisAlerts.book(context).snooze() }
            // The manifest limits everything else to restarts, updates, clock changes and new permission.
            else -> {
                quietly { JarvisAlerts.restore(context)?.let { AlertNotifications(context).showMissed(it) } }
                if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) CallNotes.askToOpen(context)
            }
        }
    }

    private fun fire(context: Context, id: Long) {
        val due = try {
            JarvisAlerts.book(context).fire(id)
        } catch (_: PartFailure) {
            AlertNotifications(context).showMissed("Something was due just now, but I couldn’t read what it was. Open Saraswati to check.")
            return
        }
        if (due) AlertService.start(context)
    }

    private fun quietly(change: () -> Unit) {
        try {
            change()
        } catch (_: PartFailure) {
        }
    }

    internal companion object {
        const val FIRE = "dev.jarvis.astra63.actions.FIRE"
        const val STOP = "dev.jarvis.astra63.actions.STOP"
        const val SNOOZE = "dev.jarvis.astra63.actions.SNOOZE"
    }
}
