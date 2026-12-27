package dev.jarvis.astra63.memory

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.core.PartFailure
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Looks after the memory in the background: other AIs see a change within seconds while Jarvis is open and within about a
 * quarter of an hour otherwise, and while the phone charges the language model links and groups what is new.
 */
internal class Tending(private val app: JarvisApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watching: Job? = null
    private var sorting: Job? = null

    /** The language model is sorting memories just now. */
    val sorts get() = sorting?.isActive == true

    /** Jarvis came on screen. */
    fun appear() {
        schedule()
        // The owner may want the language model at any moment now.
        sorting?.cancel()
        watching?.cancel()
        watching = scope.launch {
            attempt {
                app.parts.cloud.comeBack()
                snapshot()
            }
            var known = -1L
            var asked = 0L
            while (isActive) {
                attempt {
                    app.parts.cloud.comeBack()
                    val now = app.parts.memory.changes() + app.parts.notes.changes()
                    val waited = SystemClock.elapsedRealtime() - asked
                    if (now != known || waited > NEWS_MS) {
                        asked = SystemClock.elapsedRealtime()
                        if (now != known) {
                            app.parts.memory.catchUp()
                            app.parts.notes.catchUp()
                            ring()
                        }
                        attempt { app.parts.cloud.keep() }
                        app.parts.sharing.sync()
                        // Placing and taking over are changes too, but there is nothing in them to send.
                        known = app.parts.memory.changes() + app.parts.notes.changes()
                    }
                }
                delay(LOOK_MS)
            }
        }
    }

    /** Sets a reminder for every task, birthday and deadline that is due next, and takes away those that no longer are. */
    suspend fun ring() = attempt { app.parts.bells.sync(app.parts.notes.bells(), JarvisAlerts.book(app), ZonedDateTime.now()) }

    /** Jarvis left the screen. What changed in the last few seconds still goes out. */
    fun disappear() {
        watching?.cancel()
        scope.launch { ring() }
        update()
    }

    /** Something was forgotten, so what was written from it goes too, here and on the server. */
    fun forgot() {
        scope.launch {
            attempt { app.parts.notes.tidyUp() }
            attempt { app.parts.snapshots.rememberOnly(app.parts.memory.search("", Int.MAX_VALUE).mapTo(HashSet()) { it.id }) }
        }
        update()
    }

    fun update() {
        scope.launch { shareOnce() }
    }

    suspend fun shareOnce() {
        share()
        ring()
    }

    /** The server mustn't be told what there is before that is all back, see [dev.jarvis.astra63.settings.CloudCopy]. */
    private suspend fun share() {
        attempt {
            app.parts.cloud.comeBack()
            app.parts.sharing.sync()
        }
        attempt { app.parts.cloud.keep() }
    }

    private suspend fun snapshot() = app.parts.backup.snapshot(app.parts.snapshots)

    /** Links and groups what is new, for as long as Android allows and the owner stays away. */
    suspend fun sort() {
        attempt { snapshot() }
        ring()
        if (app.visible) return
        val job = scope.launch {
            attempt {
                val parts = app.parts
                try {
                    parts.startMeaning()
                } catch (_: PartFailure) {
                    // Words alone still suggest links.
                }
                val loaded = parts.loadBrain() ?: return@attempt
                try {
                    parts.organiser.work()
                } finally {
                    if (loaded && !app.visible) parts.brain.unload()
                }
            }
        }
        sorting = job
        try {
            withTimeoutOrNull(RUN_MS) { job.join() }
        } finally {
            job.cancelAndJoin()
        }
        share()
    }

    fun charging() = app.getSystemService(BatteryManager::class.java)?.isCharging == true

    /** Android keeps these through restarts. Asking again changes nothing. */
    private fun schedule() {
        val jobs = app.getSystemService(JobScheduler::class.java)
        fun every(ms: Long, id: Int, wants: JobInfo.Builder.() -> Unit) {
            if (jobs.getPendingJob(id) == null) jobs.schedule(JobInfo.Builder(id, ComponentName(app, TendingJob::class.java)).setPeriodic(ms).setPersisted(true).apply(wants).build())
        }
        every(SORT_EVERY_MS, SORT) { setRequiresCharging(true).setRequiresBatteryNotLow(true) }
        if (app.parts.sharing.isOn) every(JobInfo.getMinPeriodMillis(), SHARE) { setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY) } else jobs.cancel(SHARE)
    }

    private suspend fun attempt(work: suspend () -> Unit) {
        try {
            work()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // No connection, most often. Nobody waits for this, and the next time does what fails now.
            Log.w("Memory", "Stopped by ${error.javaClass.simpleName}")
        }
    }

    companion object {
        const val SHARE = 64
        const val SORT = 65
        private const val LOOK_MS = 3_000L

        /** How often to ask for what other AIs added while Jarvis is open. */
        private const val NEWS_MS = 20_000L
        private const val SORT_EVERY_MS = 30 * 60_000L

        /** Android gives a job about ten minutes. */
        private const val RUN_MS = 8 * 60_000L
    }
}

class TendingJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var run: Job? = null

    override fun onStartJob(job: JobParameters): Boolean {
        val app = application as JarvisApp
        run = scope.launch {
            if (job.jobId == Tending.SORT) app.tending.sort() else app.tending.shareOnce()
            jobFinished(job, false)
        }
        return true
    }

    override fun onStopJob(job: JobParameters): Boolean {
        run?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
