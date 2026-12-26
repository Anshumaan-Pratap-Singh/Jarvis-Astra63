package dev.jarvis.astra63

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Keeps Android from pausing a download where [DownloadJob] can't do that for long enough, which is before Android 14. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var awake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloads = (application as JarvisApp).downloads
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(Downloads.ONGOING, downloads.notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(Downloads.ONGOING, downloads.notification())
        } catch (_: RuntimeException) {
            // Android has had enough of this for today. The job carries on, a few minutes at a time.
            stopSelf()
            return START_NOT_STICKY
        }
        if (awake != null) return START_NOT_STICKY
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:download").apply { acquire(LONGEST_MS) }
        wifi = Downloads.holdWifi(this)
        scope.launch { downloads.follow { getSystemService(NotificationManager::class.java).notify(Downloads.ONGOING, downloads.notification()) } }
        scope.launch {
            // It may have ended before Android got this far.
            downloads.now.first { it == null }
            finish()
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
        wifi?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    internal companion object {
        private const val LONGEST_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, DownloadService::class.java))
            } catch (_: RuntimeException) {
                // Not allowed just now, so the job does what it can.
            }
        }
    }
}
