package dev.jarvis.astra63.knowledge

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.util.Log
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.learning.Learned
import dev.jarvis.astra63.core.learning.Learner
import dev.jarvis.astra63.core.learning.Library
import dev.jarvis.astra63.memory.openLibrary
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Learning by itself: off until the owner switches it on, and then only at night, while charging and on Wi-Fi. */
class Learning(private val context: Context) {
    private val saved: SharedPreferences = context.getSharedPreferences("learning", Context.MODE_PRIVATE)
    val library: Library = openLibrary(context)
    val learner = Learner(library)
    val learned = Learned(library) { on }

    var on: Boolean
        get() = saved.getBoolean(ON, false)
        set(value) {
            saved.edit().putBoolean(ON, value).apply()
            schedule()
        }

    /** The most that the library may take, in gigabytes. */
    var limit: Int
        get() = saved.getInt(LIMIT, DEFAULT_LIMIT)
        set(value) = saved.edit().putInt(LIMIT, value).apply()

    init {
        // Android forgets the job when the app's data moves to a new phone or the job itself has changed.
        if (on) schedule()
    }

    val limitBytes get() = limit * 1_000_000_000L

    /** Whether the phone is on Wi-Fi, or another connection that isn't paid for by the megabyte. */
    fun mayDownload() = context.getSystemService(ConnectivityManager::class.java).let { it.activeNetwork != null && !it.isActiveNetworkMetered }

    /** Keeps the nightly job in step with the switch. Safe to call at any time. */
    fun schedule() {
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (!on) return jobs.cancel(JOB)
        if (jobs.getPendingJob(JOB) != null) return
        jobs.schedule(
            JobInfo.Builder(JOB, ComponentName(context, LearningJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresCharging(true).setRequiresStorageNotLow(true).setPeriodic(EVERY_MS).setPersisted(true).build(),
        )
    }

    companion object {
        const val DEFAULT_LIMIT = 5
        val LIMITS = listOf(1, 2, 5, 10)
        private const val ON = "on"
        private const val LIMIT = "limit_gb"
        private const val JOB = 63

        /** Android gives each run about ten minutes, so there are many short ones in a night. */
        private const val EVERY_MS = 30 * 60_000L

        fun isNight(time: LocalTime) = time.hour >= 22 || time.hour < 7
    }
}

/** Learns until Android wants the phone back. What was learned by then is saved, and the next run carries on. */
class LearningJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var run: Job? = null

    override fun onStartJob(job: JobParameters): Boolean {
        val learning = (application as JarvisApp).parts.learning
        if (!learning.on || !Learning.isNight(LocalTime.now())) return false
        run = scope.launch {
            try {
                learning.learner.learn(learning.limitBytes)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Nobody is there to read it at night, and the next run tries again.
                Log.w("Learning", "Stopped by ${error.javaClass.simpleName}")
            }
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
