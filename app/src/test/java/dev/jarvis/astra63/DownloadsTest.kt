package dev.jarvis.astra63

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.net.ConnectivityManager
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.core.ConnectionLost
import dev.jarvis.astra63.core.DownloadFailure
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = JarvisApp::class)
class DownloadsTest {
    private val app = ApplicationProvider.getApplicationContext<JarvisApp>()
    private val downloads = app.downloads
    private val jobs = app.getSystemService(JobScheduler::class.java)
    private val connections = app.getSystemService(ConnectivityManager::class.java)
    private var failure: Throwable? = null

    private fun download(work: suspend () -> Unit): Job = CoroutineScope(Dispatchers.Main.immediate).launch {
        try {
            downloads.during("Gemma", setOf("model:gemma"), work)
        } catch (error: Throwable) {
            failure = error
        }
    }.also { ShadowLooper.idleMainLooper() }

    private fun metered(yes: Boolean) = shadowOf(connections).setActiveNetworkInfo(
        ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, if (yes) ConnectivityManager.TYPE_MOBILE else ConnectivityManager.TYPE_WIFI, 0, true, NetworkInfo.State.CONNECTED),
    )
    private fun planned(): JobInfo? = jobs.allPendingJobs.singleOrNull()

    @Test fun androidIsAskedToRunItForAsLongAsItTakes() {
        val end = CompletableDeferred<Unit>()
        download { end.await() }
        val job = checkNotNull(planned())
        assertTrue(job.isUserInitiated)
        assertTrue("It must come back after a restart", job.isPersisted)
        assertEquals(setOf("model:gemma"), downloads.wanted)
        end.complete(Unit)
        ShadowLooper.idleMainLooper()
        assertEquals(emptySet<String>(), downloads.wanted)
        assertNull(downloads.now.value)
        assertNull(planned())
    }

    @Test fun anAlarmWatchesOverItWhileItRuns() {
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val end = CompletableDeferred<Unit>()
        download { end.await() }
        val first = checkNotNull(alarms.peekNextScheduledAlarm()).triggerAtMs
        ShadowLooper.idleMainLooper(45, TimeUnit.SECONDS)
        assertTrue("It is put off for as long as the download runs", checkNotNull(alarms.peekNextScheduledAlarm()).triggerAtMs > first)
        end.complete(Unit)
        ShadowLooper.idleMainLooper()
        assertNull(alarms.peekNextScheduledAlarm())
    }

    @Test fun whatTheConnectionStoppedIsStillWanted() {
        download { throw ConnectionLost("Gone") }
        assertEquals(setOf("model:gemma"), downloads.wanted)
        assertNotNull(planned())
        assertEquals("A new start of Saraswati still knows it", setOf("model:gemma"), Downloads(app).wanted)
    }

    @Test fun whatTheOwnerOrAnErrorStoppedIsForgotten() {
        download { CompletableDeferred<Unit>().await() }.cancel()
        ShadowLooper.idleMainLooper()
        assertEquals(emptySet<String>(), downloads.wanted)
        assertNull(planned())
        download { throw DownloadFailure("No space") }
        assertEquals(emptySet<String>(), downloads.wanted)
        assertNull(planned())
    }

    @Test fun whatBeganOnWifiNeverUsesMobileData() {
        metered(false)
        val task = download { CompletableDeferred<Unit>().await() }
        downloads.waitForWifi()
        ShadowLooper.idleMainLooper()
        assertTrue("Still on Wi-Fi", task.isActive)
        metered(true)
        downloads.waitForWifi()
        ShadowLooper.idleMainLooper()
        assertTrue(failure is ConnectionLost)
        assertEquals(setOf("model:gemma"), downloads.wanted)
    }

    @Test fun whatTheOwnerStartsOnMobileDataGoesOnThere() {
        metered(true)
        val task = download { CompletableDeferred<Unit>().await() }
        downloads.waitForWifi()
        ShadowLooper.idleMainLooper()
        assertTrue(task.isActive)
    }

    @Test fun saysThatItIsReadyOnlyWhenJarvisIsClosed() {
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        app.visible = true
        download { }
        assertEquals(0, shown.allNotifications.size)
        app.visible = false
        download { }
        assertEquals("Gemma is ready", shown.allNotifications.single().extras.getString("android.title"))
    }

    @Test fun percentIsOnlyShownWhenTheSizeIsKnown() {
        assertNull(Downloading("a", 5).percent)
        assertEquals(50, Downloading("a", 5, 10).percent)
        assertEquals(100, Downloading("a", 20, 10).percent)
    }
}
