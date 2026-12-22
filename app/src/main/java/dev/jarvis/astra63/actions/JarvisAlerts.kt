package dev.jarvis.astra63.actions

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.core.actions.AlertFiles
import dev.jarvis.astra63.core.actions.AlertScheduler
import dev.jarvis.astra63.core.actions.JarvisActions
import dev.jarvis.astra63.core.actions.Moment
import dev.jarvis.astra63.core.actions.PhoneClock
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.io.File
import java.time.ZoneId

/**
 * Jarvis's timers, alarms and reminders on this phone. The screen, the receiver and the alert service share one
 * [AlertBook], so stopping an alert in one place stops it everywhere.
 */
object JarvisAlerts {
    @Volatile private var shared: AlertBook? = null

    fun book(context: Context): AlertBook = shared ?: synchronized(this) {
        shared ?: create(context.applicationContext).also { shared = it }
    }

    /** Everything Jarvis can do without the language model. Keep one instance, because it remembers its last question. */
    fun actions(context: Context): JarvisActions {
        val app = context.applicationContext
        return JarvisActions(book(app), AndroidScheduler(app), AndroidPhone(app), AndroidClock(app))
    }

    /**
     * Sets every alert with Android again. Call it off the main thread whenever the app opens, because a force stop
     * or a phone cleaner can remove them. Returns what the owner missed, to show and say, or null.
     */
    fun restore(context: Context): String? {
        val book = book(context)
        try {
            book.restore()
        } catch (_: PartFailure) {
            // The setup screen says what is not allowed. Alerts stay saved and are tried again next time.
        }
        return try {
            book.missedReport()
        } catch (unreadable: PartFailure) {
            unreadable.message
        }
    }

    /** Call it once the owner has seen or heard the text from [restore]. */
    fun clearMissed(context: Context) {
        book(context).clearMissed()
        AlertNotifications(context).cancelMissed()
    }

    private fun create(app: Context): AlertBook {
        // Times must be readable before the first unlock after a restart. The owner's wording must not be.
        val unlocked = app.getSystemService(UserManager::class.java)
        val times = File(app.createDeviceProtectedStorageContext().noBackupFilesDir, "alert-times")
        val files = AlertFiles(times) { if (unlocked.isUserUnlocked) File(app.noBackupFilesDir, "alert-labels") else null }
        val book = AlertBook(files, AndroidScheduler(app), AndroidClock(app))
        // The service removes its own notification. This removes the backup one, however the alert was stopped.
        MainScope().launch { book.ringing.collect { if (it.isEmpty()) AlertNotifications(app).cancelRinging() } }
        return book
    }
}

internal class AndroidClock(private val context: Context) : PhoneClock {
    override fun now() = Moment(
        System.currentTimeMillis(), SystemClock.elapsedRealtime(),
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0), ZoneId.systemDefault(),
    )
}

internal class AndroidScheduler(private val context: Context) : AlertScheduler {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override fun blocked(): String? = ActionSetup(context).missing().firstOrNull { it.essential }?.explanation

    override fun warning(): String? {
        val volume = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM)
        return if (volume == 0) "Your alarm volume is at zero, so it will only vibrate." else null
    }

    /**
     * Uses alarm-clock alarms for everything. They are the only kind that a sleeping phone never delays, and Android
     * lets them start the alert service from the background.
     */
    @SuppressLint("MissingPermission", "ScheduleExactAlarm") // Checked in canBeExact and caught below.
    override fun schedule(id: Long, atMs: Long) {
        if (!canBeExact()) throw PartFailure(SetupNeed.ExactAlarms.explanation)
        val open = PendingIntent.getActivity(
            context, 0, context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent(), PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, open), fire(id))
        } catch (_: SecurityException) {
            throw PartFailure(SetupNeed.ExactAlarms.explanation)
        } catch (_: IllegalStateException) {
            throw PartFailure("Android has no room for another alarm. Cancel one first.")
        }
    }

    override fun cancel(id: Long) = alarms.cancel(fire(id))

    fun canBeExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /** The id is in the address, which makes each alert's PendingIntent distinct. Nothing private leaves the app. */
    private fun fire(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, AlertReceiver::class.java).setAction(AlertReceiver.FIRE).setData(Uri.fromParts("jarvis-alert", id.toString(), null)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
