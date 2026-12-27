package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.images.LargeImageModels
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.droid.content.SharedPreferences
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

/** The real program is a script here, which Windows can't run. There, `Jarvis check image` tries the real one. */
class PaintingTest {
    private val folder = Files.createTempDirectory("jarvis").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val script = File(folder, "sd-cli")
    private val card = "echo 'Vulkan0\tA card'"

    @Before fun begin() = assumeFalse(onWindows)

    @After fun end() {
        scope.cancel()
        folder.deleteRecursively()
    }

    private fun png(colour: Int): ByteArray = Surface.makeRasterN32Premul(64, 64).run {
        canvas.clear(Color.WHITE)
        canvas.drawRect(Rect(16f, 16f, 48f, 48f), Paint().apply { color = colour })
        makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    /** Files of the right length, which is what is looked at after the download. They take no room. */
    private fun downloaded() = LargeImageModels.files.forEach { file ->
        val place = File(folder, "images-model").apply { mkdirs() }
        RandomAccessFile(File(place, "${file.sha256}-${file.name}"), "rw").use { it.setLength(file.bytes) }
    }

    private fun painting(does: String, devices: String = card): Painting {
        File(folder, "rough").writeBytes(png(Color.GREEN))
        File(folder, "done").writeBytes(png(Color.RED))
        File(folder, "empty").writeBytes(png(Color.WHITE))
        script.writeText("#!/bin/sh\nif [ \"${"$"}1\" = --list-devices ]; then $devices; exit; fi\necho \"${"$"}@\" >> ../asked\ncat desk/wish.txt >> ../asked\n$does\n")
        script.setExecutable(true)
        downloaded()
        val painting = Painting(folder, SharedPreferences(File(folder, "settings.json")), scope, {}, program = { script })
        runBlocking { withTimeout(20_000) { painting.state.first { it.card != null } } }
        return painting
    }

    private fun Pixels.middle() = colours[rows / 2 * columns + columns / 2]

    @Test fun `an image is shown while it is made, and kept`() = runBlocking {
        val painting = painting("cp ../rough desk/rough.png; sleep 1; cp ../done desk/done.png")
        assertEquals("A card", painting.state.value.card)
        painting.finish(Finish.Quick)
        val seen = mutableListOf<Int>()
        painting.paint("1-5", "a “red” square — लाल", Long.MAX_VALUE) { seen += painting.images.find("1-5")!!.middle() }
        assertEquals(listOf(Color.GREEN, Color.RED), seen)
        val asked = File(folder, "asked").readText()
        assertTrue(asked, "a “red” square — लाल" in asked)
        assertTrue(asked, "--steps 8 -W 768 -H 768 --seed 2147483647" in asked)
        assertFalse("Nothing of the wish stays", File(folder, "images-model/desk").exists())
        assertFalse(painting.state.value.busy)
        assertNotNull(painting.state.value.seconds)

        val again = PcImages(File(folder, "images"))
        assertEquals(Color.RED, again.find("1-5")!!.middle())
        assertNull(again.find("../asked"))
        val pictures = File(folder, "Pictures")
        assertTrue(PcKeeping(again) { pictures }.save("1-5"))
        assertEquals(1, File(pictures, "Saraswati").list()!!.size)
        again.keepOnly(emptySet())
        assertNull(again.find("1-5"))
    }

    @Test fun `a phone gets a smaller file, and nothing stays here`() = runBlocking {
        val files = mutableListOf<ByteArray>()
        painting("cp ../done desk/done.png").paint("a square", 3) { files += it }
        assertEquals("JPEG", 0xD8.toByte(), files.single()[1])
        assertFalse(File(folder, "images").exists())
    }

    @Test fun `with too little room it is made in pieces`() = runBlocking {
        val painting = painting("case \"${"$"}*\" in *max-vram*) cp ../done desk/done.png;; *) echo '[E] failed to allocate buffer'; exit 1;; esac")
        painting.paint("1-5", "a square", 3) { }
        assertEquals(Color.RED, painting.images.find("1-5")!!.middle())
    }

    @Test fun `what goes wrong is said in plain words`() {
        fun failure(does: String, devices: String = card) = assertThrows(PartFailure::class.java) { runBlocking { painting(does, devices).paint("1-5", "a square", 3) { } } }.message!!
        assertTrue(failure("exit 3").startsWith("The part of me that makes images stopped"))
        assertTrue(failure("echo '[E] out of memory'; exit 1").startsWith("Your graphics card has too little free memory"))
        assertTrue(failure("cp ../empty desk/done.png").startsWith("The image came out blank"))
        assertEquals(Painting.NO_CARD, failure("exit 0", "echo 'CPU\tA processor'"))
    }

    @Test fun `stopping ends the program, and keeps what there is`() = runBlocking {
        val painting = painting("cp ../rough desk/rough.png; echo ${"$"}${"$"} > ../number; exec sleep 60")
        val job = scope.launch { painting.paint("1-5", "a square", 3) { } }
        withTimeout(10_000) { while (painting.images.find("1-5") == null) delay(20) }
        withTimeout(10_000) { job.cancelAndJoin() }
        assertFalse(ProcessHandle.of(File(folder, "number").readText().trim().toLong()).map { it.isAlive }.orElse(false))
        assertEquals(Color.GREEN, PcImages(File(folder, "images")).find("1-5")!!.middle())
    }

    @Test fun `without the download he says what is missing`() = runBlocking {
        val painting = Painting(folder, SharedPreferences(File(folder, "settings.json")), scope, {}, program = { script })
        assertFalse(painting.ready())
        assertTrue(painting.unable()!!.contains("open “Images”"))
    }
}
