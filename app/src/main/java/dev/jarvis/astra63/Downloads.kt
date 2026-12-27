package dev.jarvis.astra63

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import dev.jarvis.astra63.core.ConnectionLost
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What is downloading now. [total] is 0 when nobody knows how much there is. */
internal data class Downloading(val name: String, val bytes: Long = 0, val total: Long = 0) {
    val percent get() = if (total <= 0) null else (bytes * 100f / total).roundToInt().coerceIn(0, 100)
}

/**
 * Remembers what the owner wants downloaded until it is here, so that it goes on while Jarvis is closed, and starts again
 * after Android has ended Jarvis, the connection has gone or the phone has restarted. Only for the main thread.
 */
internal class Downloads(private val app: JarvisApp) {
    private val saved = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private val works = mutableListOf<Deferred<*>>()
    private var waiting = false
    private val current = MutableStateFlow<Downloading?>(null)
    private val running = MutableStateFlow(0)

    val now: StateFlow<Downloading?> = current.asStateFlow()

    /** The names of what isn't here yet. */
    val wanted: Set<String> get() = saved.getStringSet(WANTED, null).orEmpty().toSet()

    /** Forgets [names], because they are here or the owner no longer wants them. */
    fun forget(names: Collection<String>) = keep(wanted - names.toSet())

    private fun keep(names: Set<String>) = saved.edit().putStringSet(WANTED, names).apply()

    /** Shows how far it is, outside Jarvis as well. */
    fun report(name: String, bytes: Long, total: Long) = current.update { Downloading(name, bytes, total) }

    /**
     * Runs [work], which downloads [names], and keeps the phone at it when the owner leaves or closes Jarvis.
     * [names] are remembered while the connection is to blame. Any other end, such as the owner's cancel, forgets them.
     */
    suspend fun <T> during(title: String, names: Set<String>, work: suspend () -> T): T {
        val free = onFreeConnection()
        if (wanted.isEmpty() || !free) saved.edit().putBoolean(FREE_ONLY, free).apply()
        keep(wanted + names)
        current.value = Downloading(title)
        running.update { it + 1 }
        if (DownloadJob.running?.lasting != true) DownloadJob.start(app, freeOnly).let { if (!it) DownloadService.start(app) }
        try {
            val result = coroutineScope {
                val watch = if (names.isEmpty()) null else launch { DownloadWatch.keep(app) }
                val task = async { work() }
                if (names.isNotEmpty()) works += task
                try {
                    task.await()
                } finally {
                    works -= task
                    watch?.cancel()
                }
            }
            forget(names)
            if (names.isNotEmpty()) tell("$title is ready", "The download has finished.")
            return result
        } catch (stopped: CancellationException) {
            if (waiting) throw ConnectionLost("Waiting for Wi-Fi. The download carries on by itself.")
            forget(names)
            throw stopped
        } catch (lost: ConnectionLost) {
            throw lost
        } catch (error: Throwable) {
            forget(names)
            tell("$title stopped downloading", "Open ${BuildConfig.APP_LABEL} to see why.")
            throw error
        } finally {
            running.update { it - 1 }
            if (running.value == 0) {
                waiting = false
                current.value = null
                DownloadWatch.cancel(app)
                if (wanted.isEmpty()) DownloadJob.stop(app)
            }
        }
    }

    private val freeOnly get() = saved.getBoolean(FREE_ONLY, false)
    private fun onFreeConnection() = app.getSystemService(ConnectivityManager::class.java).let { it.activeNetwork != null && !it.isActiveNetworkMetered }

    /** Goes on with everything that is still wanted, and returns once nothing is downloading. */
    suspend fun carryOn() {
        val connected = app.getSystemService(ConnectivityManager::class.java).activeNetwork != null
        // What began on Wi-Fi never goes on with the owner's mobile data unless the owner asks for it.
        if (wanted.isNotEmpty() && connected && (!freeOnly || onFreeConnection())) coroutineScope {
            launch { app.setup.carryOn() }
            launch { app.settings.carryOn() }
        }
        running.first { it == 0 }
    }

    /** Starts again what ended together with Jarvis. Returns as soon as it runs, or when it can't. */
    suspend fun revive() {
        if (wanted.isEmpty() || running.value > 0) return
        MainScope().launch { carryOn() }
        withTimeoutOrNull(START_MS) { running.first { it > 0 } }
    }

    /** Stops before mobile data is used for what began on Wi-Fi. It stays wanted. */
    fun waitForWifi() {
        if (!freeOnly || onFreeConnection() || works.isEmpty()) return
        waiting = true
        works.toList().forEach { it.cancel() }
    }

    /** Calls [show] with every change, but not more often than the owner can read. */
    suspend fun follow(show: (Downloading) -> Unit) = now.filterNotNull().conflate().collect {
        show(it)
        delay(1_000)
    }

    private fun tell(title: String, text: String) {
        if (app.visible) return
        channel()
        try {
            notifications.notify(DONE, builder().setContentTitle(title).setContentText(text).setAutoCancel(true).build())
        } catch (_: SecurityException) {
            // The owner doesn't want notifications.
        }
    }

    /** What Android shows for as long as something downloads. */
    fun notification(): Notification {
        channel()
        val now = current.value
        val percent = now?.percent
        return builder().setContentTitle("Downloading ${now?.name ?: "for ${BuildConfig.APP_LABEL}"}")
            .setContentText(if (percent == null) "It carries on when you close the app." else "$percent %. It carries on when you close the app.")
            .setOngoing(true).setOnlyAlertOnce(true).setProgress(100, percent ?: 0, percent == null).build()
    }

    private val notifications get() = app.getSystemService(NotificationManager::class.java)

    private fun builder() = Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.jarvis_mark)
        .setContentIntent(PendingIntent.getActivity(app, ONGOING, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))

    private fun channel() = notifications.createNotificationChannel(
        NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows while Saraswati downloads a model, a voice or Wikipedia." }
    )

    companion object {
        const val ONGOING = 7
        private const val DONE = 8
        private const val CHANNEL = "downloads"
        private const val WANTED = "wanted"
        private const val FREE_ONLY = "free_only"

        /** Android gives an alarm ten seconds. */
        private const val START_MS = 8_000L

        /** Keeps the Wi-Fi awake with the screen off. */
        fun holdWifi(context: Context): WifiManager.WifiLock? {
            @Suppress("DEPRECATION") // Its replacement only works with the screen on.
            return context.applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "jarvis:download")?.apply { acquire() }
        }
    }
}
