package dev.jarvis.astra63.actions

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind

internal class AlertNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannels(
            listOf(
                // The alert service makes the sound, so that it can loop and stop.
                NotificationChannel(RINGING, "Timers and alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shows a timer, alarm or reminder while it rings."
                    setSound(null, null)
                    enableVibration(false)
                },
                NotificationChannel(BACKUP, "Backup alarm sound", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Rings if Android stops Saraswati from playing its own alarm."
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                    enableVibration(true)
                },
                NotificationChannel(MISSED, "Missed timers and alarms", NotificationManager.IMPORTANCE_DEFAULT),
            )
        )
    }

    fun blocked(): Boolean = !manager.areNotificationsEnabled()

    fun ringingIsOff(): Boolean = manager.getNotificationChannel(RINGING)?.importance == NotificationManager.IMPORTANCE_NONE

    fun canFillTheScreen(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()

    fun ringing(alerts: List<Alert>, channel: String = RINGING): Notification {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, AlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val title = alerts.firstOrNull()?.title() ?: "Saraswati"
        return Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.jarvis_mark)
            .setContentTitle(title)
            .setContentText(alerts.joinToString(", ") { it.detail(context) })
            .setColor(context.getColor(R.color.main))
            .setCategory(Notification.CATEGORY_ALARM)
            // Follows the owner's choice about showing private notifications on the lock screen.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(context, channel).setSmallIcon(R.drawable.jarvis_mark).setContentTitle(title).build()
            )
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(action("Stop", AlertReceiver.STOP))
            .addAction(action("Snooze 10 minutes", AlertReceiver.SNOOZE))
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
    }

    /** Used only if Android refuses to start the alert service. The sound repeats until the owner responds. */
    fun ringWithoutService(alerts: List<Alert>) {
        manager.notify(RINGING_ID, ringing(alerts, BACKUP).apply { flags = flags or Notification.FLAG_INSISTENT })
    }

    fun cancelRinging() = manager.cancel(RINGING_ID)

    fun showMissed(text: String) {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, 1, it, PendingIntent.FLAG_IMMUTABLE) }
        manager.notify(
            MISSED_ID,
            Notification.Builder(context, MISSED)
                .setSmallIcon(R.drawable.jarvis_mark)
                .setContentTitle("Missed")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build(),
        )
    }

    fun cancelMissed() = manager.cancel(MISSED_ID)

    private fun action(name: String, action: String) = Notification.Action.Builder(
        null, name,
        PendingIntent.getBroadcast(context, 0, Intent(context, AlertReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE),
    ).build()

    companion object {
        const val RINGING = "alerts"
        const val RINGING_ID = 6301
        private const val BACKUP = "alerts-backup"
        private const val MISSED = "alerts-missed"
        private const val MISSED_ID = 6302
    }
}

internal fun Alert.title() = when (kind) {
    AlertKind.Timer -> "Time’s up"
    AlertKind.Alarm -> "Alarm"
    AlertKind.Reminder -> "Reminder"
}

/** What is ringing, in small words for the kinds and large ones for what they are about. */
internal class AlertWords(val kinds: String, val words: String)

internal fun List<Alert>.inWords(): AlertWords {
    val kinds = map { it.title() }.distinct().let { if (it.size == 1) it.single() else "Ringing now" }
    // An alert without words of its own still has to be named beside the others.
    val words = map { it.label ?: if (it.labelLocked && it.kind == AlertKind.Reminder) UNREAD else it.title() }.distinct()
    return AlertWords(if (words == listOf(kinds)) "" else kinds, words.joinToString("\n"))
}

private const val UNREAD = "Unlock your phone and open Saraswati to read it."

/** The owner's wording, or the time when there is none. */
internal fun Alert.detail(context: Context): String = when {
    label != null -> label!!
    labelLocked && kind == AlertKind.Reminder -> UNREAD
    else -> android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(dueMs))
}
