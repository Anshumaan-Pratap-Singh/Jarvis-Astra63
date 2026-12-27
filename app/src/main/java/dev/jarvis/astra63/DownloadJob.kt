package dev.jarvis.astra63

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Android runs this until everything wanted is here, and starts it again when it, the phone or the connection was cut off. */
class DownloadJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wifi: WifiManager.WifiLock? = null

    /** Android lets this run for as long as the download takes, rather than about ten minutes. */
    internal var lasting = false
        private set

    override fun onStartJob(job: JobParameters): Boolean {
        val downloads = (application as JarvisApp).downloads
        lasting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && job.isUserInitiatedJob
        running = this
        if (wifi == null) wifi = Downloads.holdWifi(this)
        if (lasting) {
            show(job, downloads)
            scope.launch { downloads.follow { show(job, downloads) } }
        }
        scope.launch {
            downloads.carryOn()
            finish()
            jobFinished(job, downloads.wanted.isNotEmpty())
        }
        return true
    }

    private fun show(job: JobParameters, downloads: Downloads) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            setNotification(job, Downloads.ONGOING, downloads.notification(), JOB_END_NOTIFICATION_POLICY_REMOVE)
        }
    }

    /** The download itself goes on for as long as Android lets it, and this comes back for the rest. */
    override fun onStopJob(job: JobParameters): Boolean {
        val downloads = (application as JarvisApp).downloads
        finish()
        downloads.waitForWifi()
        return downloads.wanted.isNotEmpty()
    }

    private fun finish() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.cancel() }
        if (running === this) running = null
        wifi?.takeIf { it.isHeld }?.release()
        wifi = null
    }

    override fun onDestroy() {
        finish()
        scope.cancel()
        super.onDestroy()
    }

    internal companion object {
        private const val ID = 64

        /** How soon Android starts it again the first time that it was cut off. Shorter isn't allowed. */
        private const val SOON_MS = 10_000L

        /** Only touched on the main thread. */
        var running: DownloadJob? = null
            private set

        /** Asks Android to run this. False when it may stop after about ten minutes, so that something else must keep Jarvis awake. */
        fun start(context: Context, freeOnly: Boolean): Boolean {
            val jobs = context.getSystemService(JobScheduler::class.java)
            fun plan() = JobInfo.Builder(ID, ComponentName(context, DownloadJob::class.java))
                .setRequiredNetworkType(if (freeOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
                .setBackoffCriteria(SOON_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    if (jobs.schedule(plan().setUserInitiated(true).build()) == JobScheduler.RESULT_SUCCESS) return true
                } catch (_: RuntimeException) {
                    // Only allowed while the owner is looking at Jarvis.
                }
            }
            if (running == null) jobs.schedule(plan().build())
            return false
        }

        fun stop(context: Context) {
            // The one that is running sees for itself that nothing is left.
            if (running == null) context.getSystemService(JobScheduler::class.java).cancel(ID)
        }
    }
}
