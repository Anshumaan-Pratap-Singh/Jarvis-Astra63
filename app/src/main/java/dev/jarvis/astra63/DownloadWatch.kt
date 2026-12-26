package dev.jarvis.astra63

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * An alarm that is put off for as long as a download runs. When Android ends Jarvis in the middle of one, it rings and
 * starts the download again, because Android can take half an hour to start [DownloadJob] again by itself.
 */
class DownloadWatch : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val downloads = (context.applicationContext as JarvisApp).downloads
        val hold = goAsync()
        MainScope().launch {
            try {
                downloads.revive()
            } finally {
                hold.finish()
            }
        }
    }

    internal companion object {
        private const val AFTER_MS = 60_000L

        /** Puts it off again and again, until it is cancelled. */
        suspend fun keep(context: Context): Nothing {
            while (true) {
                set(context)
                delay(AFTER_MS / 2)
            }
        }

        fun cancel(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(ring(context))

        @SuppressLint("MissingPermission", "ScheduleExactAlarm") // Checked, and only an exact one may start a download from the background.
        private fun set(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val at = SystemClock.elapsedRealtime() + AFTER_MS
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
            try {
                if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, ring(context))
                else alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, ring(context))
            } catch (_: SecurityException) {
                // Taken away a moment ago. The job still comes back, only later.
            }
        }

        private fun ring(context: Context) = PendingIntent.getBroadcast(context, 0, Intent(context, DownloadWatch::class.java), PendingIntent.FLAG_IMMUTABLE)
    }
}
