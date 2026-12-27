package dev.jarvis.astra63.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.droid.LocalContext
import dev.jarvis.astra63.look.Glass
import dev.jarvis.astra63.core.speaking.ChosenVoice
import java.io.File
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test

/** Builds the whole window in memory. The pictures are in build/screens, to look at. */
class ScreenTest {
    @Test fun `every place can be drawn`() {
        Glass.atOnce = true
        val out = File("build/screens").apply { mkdirs() }
        for ((voice, place, chat) in listOf(
            Triple(ChosenVoice.Plato, Place.Voice, false),
            Triple(ChosenVoice.Iris, Place.Models, false), Triple(ChosenVoice.Iris, Place.Images, false), Triple(ChosenVoice.Iris, Place.Chat, true), Triple(ChosenVoice.Plato, Place.Phone, false),
            Triple(ChosenVoice.Brahma, Place.Memories, false), Triple(ChosenVoice.Brahma, Place.Chat, false),
        )) {
            val folder = Files.createTempDirectory("jarvis").toFile()
            if (chat) HistoryFile(File(folder, "chat/history.json")).apply {
                add(ChatEntry(1, "Why is the sky blue?", "Sunlight holds every colour. Air scatters the short blue waves far more than the long red ones, so blue reaches you from every direction.", "Gemma 4 E4B", 1_766_500_000_000))
                add(ChatEntry(2, "Draw a triangle", "Here it is.", "Gemma 4 E4B", 1_766_500_100_000, picture = TRIANGLE))
                add(ChatEntry(3, "And at sunset?", "Then the light crosses much more air. Most of the blue is scattered away before it arrives, and the reds and oranges are left.", "Gemma 4 E4B", 1_766_500_200_000))
                save()
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val jarvis = Jarvis(folder, scope).apply { choose(voice) }
            val phones = Phones(jarvis, scope, alone = true, port = 0)
            if (place == Place.Memories) for (said in listOf("Remember that my sister Priya is allergic to nuts", "Note this: Birthday cake idea, lemon drizzle with almonds")) {
                jarvis.send(said)
                val until = System.nanoTime() + 10_000_000_000
                while (jarvis.state.value.busy && System.nanoTime() < until) Thread.sleep(20)
            }
            if (place == Place.Phone) {
                phones.invite()
                val until = System.nanoTime() + 10_000_000_000
                while (phones.state.value.code == null && System.nanoTime() < until) Thread.sleep(50)
                assertTrue("No code: ${phones.state.value.problem}", phones.state.value.code != null)
            }
            val stage = Stage()
            // As in a window, everything about the screen happens on one thread.
            val scene = onScreen {
                ImageComposeScene(1240, 840, Density(1f), coroutineContext = Dispatchers.Swing) {
                    CompositionLocalProvider(LocalContext provides jarvis.context) { Screen(jarvis, phones, stage, {}, {}, place) }
                }
            }
            try {
                var time = 0L
                repeat(45) {
                    onScreen { scene.render(time).close() }
                    time += 33_000_000
                    Thread.sleep(33)
                }
                val picture = onScreen { scene.render(time) }
                File(out, "${place.name}${if (chat) "-long" else ""}.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                if (place == Place.Memories) {
                    onScreen {
                        scene.sendPointerEvent(PointerEventType.Press, LOOK_BACK)
                        scene.sendPointerEvent(PointerEventType.Release, LOOK_BACK)
                    }
                    repeat(30) {
                        time += 33_000_000
                        onScreen { scene.render(time).close() }
                        Thread.sleep(33)
                    }
                    File(out, "LookBack.png").writeBytes(onScreen { scene.render(time) }.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
                println("${place.name}: he takes ${"%.1f".format(stage.cost)} ms")
                assertTrue("He was never drawn", stage.cost > 0)
            } finally {
                onScreen { scene.close() }
                stage.close()
                scope.cancel()
                folder.deleteRecursively()
            }
        }
    }

    private fun <T> onScreen(what: () -> T): T {
        var made: Result<T>? = null
        SwingUtilities.invokeAndWait { made = runCatching(what) }
        return made!!.getOrThrow()
    }

    private companion object {
        /** Where the plate "Look back" lies. */
        val LOOK_BACK = Offset(1063f, 283f)
        val TRIANGLE = File("src/test/resources/picture.txt").readText()
    }
}
