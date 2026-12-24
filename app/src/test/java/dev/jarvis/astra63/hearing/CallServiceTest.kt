package dev.jarvis.astra63.hearing

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.actions.AlertReceiver
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.CallEase
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import dev.jarvis.astra63.core.hearing.WhenLocked
import dev.jarvis.astra63.look.Persona
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class CallServiceTest {
    private val app = ApplicationProvider.getApplicationContext<JarvisApp>()
    private val calls = app.parts.calls
    private val notes get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private fun wants(on: Boolean) = calls.change(calls.now.value.copy(on = on))
    private fun titles() = notes.allNotifications.map { it.extras.getCharSequence("android.title").toString() }

    @Test fun runsOnlyWhenTheOwnerWantsItAndAllowsTheMicrophone() {
        for ((on, allowed) in listOf(false to true, true to false)) {
            wants(on)
            if (allowed) shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO) else shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
            val service = Robolectric.buildService(CallService::class.java).create()
            assertEquals(Service.START_NOT_STICKY, service.get().onStartCommand(Intent(), 0, 1))
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
        }
    }

    @Test fun saysThatItListensAndCanBeStoppedThere() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        wants(true)
        val service = Robolectric.buildService(CallService::class.java).create()
        assertEquals(Service.START_STICKY, service.get().onStartCommand(Intent(), 0, 1))
        ShadowLooper.idleMainLooper()
        val note = shadowOf(service.get()).lastForegroundNotification
        assertNotNull(note)
        assertEquals("Stop listening", note.actions.single().title)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        service.get().onStartCommand(CallService.off(app), 0, 2)
        ShadowLooper.idleMainLooper()
        assertFalse(calls.now.value.on)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test fun asksToBeOpenedAfterARestart() {
        val boot = Intent(Intent.ACTION_BOOT_COMPLETED)
        AlertReceiver().onReceive(app, boot)
        assertTrue("Nobody asked for it", titles().none { "Hey" in it })
        wants(true)
        Persona.Plato.save(app.parts.settings)
        AlertReceiver().onReceive(app, boot)
        assertEquals(listOf("“Hey Plato” doesn’t work yet"), titles().filter { "Hey" in it })
    }

    @Test fun keepsWhatTheOwnerChose() {
        val chosen = CallChoices(true, false, CallEase.Easy, WhenLocked.Nothing, false, false, mapOf(Callee.Brahma to listOf("▁HE Y ▁BRO M ▁HA", "▁HE Y ▁B RU M")))
        calls.change(chosen)
        calls.took(5_000, 40)
        calls.took(5_000, 2)
        val again = CallSettings(app.getSharedPreferences("settings", Context.MODE_PRIVATE))
        assertEquals(chosen, again.now.value)
        assertEquals(10_000L to 42L, again.effort)
        calls.change(chosen.copy(own = emptyMap()))
        assertTrue(CallSettings(app.parts.settings).now.value.own.isEmpty())
    }

    /** Counts up, one window after another, and then the microphone is gone. */
    private class Counting(private var next: Int, private val last: Int) : Sound {
        var ended = 0
        override suspend fun read(samples: ShortArray) {
            delay(1)
            if (next > last) throw PartFailure("Gone")
            samples.fill((next++).toShort())
        }
        override suspend fun end() { ended++ }
    }

    @Test fun nothingIsLostWhileTheEarsLoad() = runBlocking {
        val microphone = Counting(3, 60)
        val sound = CalledSound(microphone, listOf(1, 2).map { ShortArray(WINDOW_SAMPLES) { _ -> it.toShort() } })
        // The ears take a while, and the owner goes on talking.
        delay(300)
        val window = ShortArray(WINDOW_SAMPLES)
        for (i in 1..60) {
            sound.read(window)
            assertEquals(i.toShort(), window[0])
        }
        assertEquals("Gone", runCatching { sound.read(window) }.exceptionOrNull()?.message)
        sound.end()
        sound.end()
        assertEquals("The microphone is free again", 1, microphone.ended)
    }

    @Test fun endingItFreesTheMicrophoneAtOnce() = runBlocking {
        val microphone = Counting(0, Int.MAX_VALUE)
        val sound = CalledSound(microphone, emptyList())
        delay(20)
        sound.end()
        assertEquals(1, microphone.ended)
    }

    @Test fun aSecondCharacterCanTakeOver() {
        app.become(Persona.Iris)
        app.become(Persona.Brahma)
        assertEquals(Persona.Brahma, app.persona.value)
        assertEquals(Persona.Brahma, Persona.saved(app.parts.settings))
        assertNull(app.chat.state.value.form)
    }
}
