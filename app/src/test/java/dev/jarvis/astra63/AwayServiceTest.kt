package dev.jarvis.astra63

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.core.visual.readPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = JarvisApp::class)
class AwayServiceTest {
    private val app = ApplicationProvider.getApplicationContext<JarvisApp>()

    @Test fun startsOnlyWhileHeIsBusy() {
        AwayService.start(app)
        assertNull(shadowOf(app).nextStartedService)
        app.chat.send("What is two and two?")
        AwayService.start(app)
        assertEquals(AwayService::class.java.name, shadowOf(app).nextStartedService.component?.className)
    }

    @Test fun staysUntilHeIsDone() {
        app.chat.send("What is two and two?")
        val service = Robolectric.buildService(AwayService::class.java).create()
        assertEquals(Service.START_NOT_STICKY, service.get().onStartCommand(Intent(), 0, 1))
        val note = shadowOf(service.get()).lastForegroundNotification
        assertEquals("${app.persona.value.name} is busy with what you asked for", note.extras.getCharSequence("android.title").toString())
        assertEquals("Stop", note.actions.single().title)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        service.get().onStartCommand(AwayService.stop(app), 0, 2)
        val until = System.currentTimeMillis() + 20_000
        while (app.chat.state.value.busy && System.currentTimeMillis() < until) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        ShadowLooper.idleMainLooper()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertTrue("Nobody has to come back for this", shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.none { "ready" in it.extras.getCharSequence("android.title").toString() })
        service.destroy()
    }

    @Test fun endsWhenTheOwnerComesBack() {
        app.chat.send("What is two and two?")
        val service = Robolectric.buildService(AwayService::class.java).create()
        app.visible = true
        service.get().onStartCommand(Intent(), 0, 1)
        ShadowLooper.idleMainLooper()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test fun saysWhatHeMakesAndHowFarHeIs() {
        Paintings.find = { Pixels(2, 2, IntArray(4)) }
        fun making(source: String) = ChatState(busy = true, picture = readPicture(source)).errand()
        assertEquals(Errand("making your film", "Scene 2 of 4"), making(film("1-1", "a lonely robot", told = true, title = "Scene 2 of 4")))
        assertEquals(Errand("painting your image"), making(painting("1-1", "a lighthouse")))
        assertEquals(Errand("busy with what you asked for"), ChatState(busy = true).errand())
    }

    @Test fun tellsHowItEnded() {
        fun after(outcome: Outcome, picture: String?) = ChatState(entries = listOf(ChatEntry(1, "Film it", outcome.text, null, 1, picture = picture)), outcome = outcome).news()
        val film = film("1-1", "a lonely robot", told = true)
        val image = painting("1-1", "a lighthouse")
        assertEquals("Your film is ready", after(Outcome.Answered("Here it is.", picture = film), film)?.title)
        assertEquals("Your image is ready", after(Outcome.Answered("Here it is.", picture = image), image)?.title)
        assertEquals(News("Your film isn’t finished", "Free some storage."), after(Outcome.Failed("Free some storage."), film))
        assertNull("The owner stopped it", after(Outcome.Cancelled("Stopped."), film))
        assertNull(after(Outcome.Answered("Four."), null))
    }
}
