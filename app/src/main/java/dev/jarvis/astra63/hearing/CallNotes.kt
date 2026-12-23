package dev.jarvis.astra63.hearing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.jarvis.astra63.MainActivity
import dev.jarvis.astra63.R
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.look.Persona

/** What the owner sees of Jarvis outside the app while he listens for his name. */
internal class CallNotes(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(WAITS, "Listening for his name", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows for as long as Jarvis can be called by name."
                    setShowBadge(false)
                },
                // Jarvis says it aloud, so the note needn't make a sound.
                NotificationChannel(ANSWERS, "Answers to a call", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shows what Jarvis answered when you called him from somewhere else."
                    setSound(null, null)
                    enableVibration(false)
                },
            ),
        )
    }

    /** For as long as the service runs. */
    fun waiting(title: String, text: String): Notification = Notification.Builder(context, WAITS)
        .setSmallIcon(R.drawable.jarvis_mark)
        .setColor(context.getColor(R.color.line))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(Notification.BigTextStyle().bigText(text))
        .setOngoing(true)
        .setShowWhen(false)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_SERVICE)
        .setContentIntent(opens())
        .addAction(Notification.Action.Builder(null, "Stop listening", PendingIntent.getService(context, 0, CallService.off(context), PendingIntent.FLAG_IMMUTABLE)).build())
        .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
        .build()

    fun show(note: Notification) = manager.notify(WAITS_ID, note)

    fun answer(entry: ChatEntry) = manager.notify(
        ANSWER_ID,
        Notification.Builder(context, ANSWERS)
            .setSmallIcon(R.drawable.jarvis_mark)
            .setColor(context.getColor(R.color.line))
            .setContentTitle(entry.request)
            .setContentText(entry.reply)
            .setStyle(Notification.BigTextStyle().bigText(if (entry.picture != null) "${entry.reply}\n\nTap to see the picture." else entry.reply))
            // Follows the owner's choice about showing private notifications on the lock screen.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(opens())
            .setAutoCancel(true)
            .setTimeoutAfter(ANSWER_FOR_MS)
            .build(),
    )

    /** Android lets no app open the microphone unseen, so after a restart the owner has to open Jarvis once. */
    private fun askToOpen(who: Persona) {
        val text = "Android lets me listen for my name again once you have opened me. Tap here."
        manager.notify(
            ASKS_ID,
            Notification.Builder(context, WAITS)
                .setSmallIcon(R.drawable.jarvis_mark)
                .setColor(context.getColor(R.color.line))
                .setContentTitle("“Hey ${who.name}” doesn’t work yet")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(opens())
                .setAutoCancel(true)
                .build(),
        )
    }

    fun clearAsking() = manager.cancel(ASKS_ID)

    private fun opens() = PendingIntent.getActivity(context, OPENS, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val WAITS_ID = 6501
        private const val ANSWER_ID = 6502
        private const val ASKS_ID = 6503
        private const val WAITS = "calls"
        private const val ANSWERS = "calls-answers"
        private const val OPENS = 40
        private const val ANSWER_FOR_MS = 10 * 60_000L

        /** After a restart or an update. Does nothing unless the owner wants Jarvis to listen for his name. */
        fun askToOpen(context: Context) {
            val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            if (CallSettings(settings).now.value.on) CallNotes(context).askToOpen(Persona.saved(settings))
        }
    }
}
