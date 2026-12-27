package dev.jarvis.astra63

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.paintingIn
import dev.jarvis.astra63.look.Persona
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps Jarvis at what the owner asked for while the owner uses another app or the screen is off. Without it Android stops him
 * a few seconds after he has left the screen, and a film takes minutes.
 */
class AwayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as JarvisApp
    private val notes by lazy { AwayNotes(this) }
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            app.chat.stop()
            if (awake == null) stopSelf()
            return START_NOT_STICKY
        }
        try {
            val note = notes.working(Persona.NAME, app.chat.state.value.errand())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(AwayNotes.WORKING, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(AwayNotes.WORKING, note)
        } catch (_: RuntimeException) {
            // Android has had enough of this for today, so he only gets as far as it lets him.
            stopSelf()
            return START_NOT_STICKY
        }
        if (awake != null) return START_NOT_STICKY
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:away").apply { acquire(LONGEST_MS) }
        scope.launch {
            combine(app.chat.state, app.onScreen) { chat, seen -> if (seen || !chat.busy) null else chat.errand() }.distinctUntilChanged().collect { errand ->
                if (errand != null) return@collect notes.show(notes.working(Persona.NAME, errand))
                if (!app.onScreen.value) app.chat.state.value.news()?.let(notes::tell)
                finish()
            }
        }
        return START_NOT_STICKY
    }

    private fun finish() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android allows six hours of this in a day. */
    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    internal companion object {
        private const val STOP = "dev.jarvis.astra63.AWAY_STOP"

        /** Longer than the longest film may take. */
        private const val LONGEST_MS = 65 * 60_000L

        fun stop(context: Context): Intent = Intent(context, AwayService::class.java).setAction(STOP)

        /** Call when the owner leaves Jarvis, because Android allows it only then. Does nothing while he isn't busy. */
        fun start(app: JarvisApp) {
            if (!app.chat.state.value.busy) return
            try {
                app.startForegroundService(Intent(app, AwayService::class.java))
            } catch (_: RuntimeException) {
                // Not allowed just now.
            }
        }
    }
}

/** What the owner sees of Jarvis outside the app while he works for the owner, and when that is done. */
internal class AwayNotes(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun working(name: String, errand: Errand): Notification {
        manager.createNotificationChannel(
            NotificationChannel(BUSY, "Busy while you’re elsewhere", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while Saraswati goes on with what you asked for."
                setShowBadge(false)
            },
        )
        return builder(BUSY)
            .setContentTitle("$name is ${errand.what}")
            .setContentText(errand.far)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .addAction(Notification.Action.Builder(null, "Stop", PendingIntent.getService(context, 0, AwayService.stop(context), PendingIntent.FLAG_IMMUTABLE)).build())
            .build()
    }

    fun show(note: Notification) = manager.notify(WORKING, note)

    fun tell(news: News) {
        manager.createNotificationChannel(
            NotificationChannel(DONE, "Images and films", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Tells you when one is ready while you’re elsewhere." },
        )
        manager.notify(NEWS, builder(DONE).setContentTitle(news.title).setContentText(news.text).setStyle(Notification.BigTextStyle().bigText(news.text)).setAutoCancel(true).build())
    }

    private fun builder(channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.jarvis_mark)
        .setColor(context.getColor(R.color.main))
        .setContentIntent(PendingIntent.getActivity(context, WORKING, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))

    companion object {
        const val WORKING = 6601
        private const val NEWS = 6602
        private const val BUSY = "away"
        private const val DONE = "away-ready"

        /** The owner is here and sees it. */
        fun clear(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(NEWS)
    }
}

/** What Jarvis is busy with. [far] says how far he is, if there is anything to say about that. */
internal data class Errand(val what: String, val far: String? = null)

internal fun ChatState.errand(): Errand {
    val source = picture?.source
    return when {
        filmIn(source) != null -> Errand("making your film", picture?.title)
        paintingIn(source) != null -> Errand("painting your image")
        else -> Errand("busy with what you asked for")
    }
}

/** How something ended that the owner didn't wait for. */
internal data class News(val title: String, val text: String)

/** Null when it was nothing to come back for. */
internal fun ChatState.news(): News? {
    val made = entries.lastOrNull()?.picture
    val what = if (filmIn(made) != null) "film" else if (paintingIn(made) != null) "image" else return null
    return when (val end = outcome) {
        // An answer about the image that was there before has none of its own.
        is Outcome.Answered -> News("Your $what is ready", "Tap to see it.").takeIf { end.picture == made }
        is Outcome.Failed, is Outcome.TimedOut -> News("Your $what isn’t finished", end.text)
        else -> null
    }
}
