package dev.jarvis.astra63

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/** Keeps Android from pausing Jarvis, or putting the Wi-Fi to sleep, while something large downloads and the screen is off. */
class DownloadService : Service() {
    private var awake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, notification())
        } catch (_: RuntimeException) {
            // Android has had enough of this for today. The download goes on while Jarvis is open.
            stopSelf()
            return START_NOT_STICKY
        }
        running = this
        // It may have ended before Android got this far.
        if (count == 0) finish() else hold()
        return START_NOT_STICKY
    }

    private fun hold() {
        if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:download").apply { acquire(LONGEST_MS) }
        @Suppress("DEPRECATION") // Its replacement only works with the screen on.
        if (wifi == null) wifi = applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "jarvis:download")?.apply { acquire() }
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android allows six hours of this in a day. */
    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() {
        if (running === this) running = null
        awake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows while Jarvis downloads a model, a voice or Wikipedia." }
        )
        val open = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.jarvis_mark).setContentTitle("Downloading for ${BuildConfig.APP_LABEL}")
            .setContentText("It carries on with the screen off.").setContentIntent(open).setOngoing(true).setProgress(0, 0, true).build()
    }

    internal companion object {
        private const val CHANNEL = "downloads"
        private const val ID = 7
        private const val LONGEST_MS = 6 * 60 * 60 * 1000L
        private val main = Handler(Looper.getMainLooper())

        // Only touched on the main thread.
        private var running: DownloadService? = null
        private var count = 0

        /** Runs [download], and keeps the phone at it even when the owner leaves Jarvis or locks the phone. Call on the main thread. */
        suspend fun <T> during(context: Context, download: suspend () -> T): T {
            if (count++ == 0) {
                try {
                    context.startForegroundService(Intent(context, DownloadService::class.java))
                } catch (_: RuntimeException) {
                    // Not allowed just now, so it only downloads while Jarvis is open.
                }
            }
            try {
                return download()
            } finally {
                main.post { if (--count == 0) running?.finish() }
            }
        }
    }
}
