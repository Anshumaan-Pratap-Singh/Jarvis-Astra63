package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.visual.Pixels
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImagesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun paint(steps: Int): Pair<List<ImitationWorkshop.Tried>, List<Pixels>> {
        val workshop = ImitationWorkshop()
        val shown = ArrayList<Pixels>()
        runBlocking { imitationBrush(folder.root, workshop).paint("Hi", 3, steps) { image, done -> shown += image; assertEquals(done, workshop.tried.count { it.file == "unet-1.tflite" } == steps) } }
        return workshop.tried to shown
    }

    @Test fun readsOnceAndLooksInEachStep() {
        val (tried, shown) = paint(4)
        assertEquals(1, tried.count { it.file == "clip0.tflite" })
        assertEquals(4, tried.count { it.file == "unet-0.tflite" })
        assertEquals(listOf(999f, 749f, 499f, 249f), tried.filter { it.file == "unet-0.tflite" }.map { (it.inputs.getValue("b") as FloatArray).single() })
        // What is only handed on isn't asked for, and arrives all the same.
        assertEquals(mapOf("p" to "a"), tried.first { it.file == "unet-0.tflite" }.same)
        assertTrue(tried.filter { it.file == "unet-1.tflite" }.all { (it.inputs.getValue("b") as FloatArray).size == 4 * 64 * 64 })
        assertEquals(512 * 512, shown.last().colours.size)
        assertEquals(0xFF0080FF.toInt(), shown.last().colours[0])
        assertTrue(shown.size in 2..4)
    }

    @Test fun theSameSeedStartsFromTheSameNoise() {
        fun first() = paint(1).first.first { it.file == "unet-0.tflite" }.inputs.getValue("a") as FloatArray
        val canvas = first()
        assertArrayEquals(canvas, first(), 0f)
        // The model expects numbers that spread about as far as one, however much noise there is.
        assertEquals(1.0, canvas.sumOf { it.toDouble() * it } / canvas.size, 0.05)
    }

    @Test fun whatFollowsAnImageBeginsHalfWay() {
        val workshop = ImitationWorkshop()
        val brush = imitationBrush(folder.root, workshop)
        // The upper half goes past, and the rest stands still.
        val drifts = FloatArray(64 * 64) { if (it < 32 * 64) 1f else 0f }
        val images = runBlocking { brush.film("Hi", 3, 4, together = 2, { Motion(drifts, FloatArray(64 * 64)) }) { _, _ -> } }
        assertEquals(5, images.size)
        val seen = workshop.tried.filter { it.file == "unet-0.tflite" }
        // Four steps for the first one, and the last two of them for each of the four others.
        assertEquals(4 + 4 * 2, seen.size)
        assertEquals(listOf(499f, 499f, 249f, 249f), seen.drop(4).take(4).map { (it.inputs.getValue("b") as FloatArray).single() })
        val first = seen[2].inputs.getValue("a") as FloatArray
        for (later in 1..2) {
            val next = seen[3 + later].inputs.getValue("a") as FloatArray
            for (place in listOf(0, 700, 2_000)) assertEquals(first[place - place % 64 + (place % 64 - later + 64) % 64], next[place], 1e-3f)
            for (place in listOf(32 * 64, 3_000, 4_095)) assertEquals(first[place], next[place], 1e-3f)
        }
        // A tower in the sky stays where it is, and leaves nothing of itself beside it.
        for (row in 0 until 32) for (column in 28..32) drifts[row * 64 + column] = 0f
        workshop.tried.clear()
        runBlocking { brush.film("Hi", 3, 4, 2, { Motion(drifts, FloatArray(64 * 64)) }) { _, _ -> } }
        val towered = workshop.tried.filter { it.file == "unet-0.tflite" }[4].inputs.getValue("a") as FloatArray
        for (row in 0 until 32) {
            assertEquals(first[row * 64 + 30], towered[row * 64 + 30], 1e-3f)
            assertTrue(abs(first[row * 64 + 32] - towered[row * 64 + 33]) > 1e-3f)
            assertEquals(first[row * 64 + 40], towered[row * 64 + 41], 1e-3f)
        }
        // Where nothing moves, one image is enough.
        assertEquals(1, runBlocking { brush.film("Hi", 3, 4, 2, { null }) { _, _ -> } }.size)
    }

    @Test fun readsAnyWordInPieces() {
        val words = ClipWords(mapOf("ca" to 5, "ts</w>" to 6, "a</w>" to 7, "é" to 8, "c" to 9, "t</w>" to 10), mapOf("c a" to 0, "t s</w>" to 1))
        val read = words.read("  A CATS!! ").toList()
        assertEquals(listOf(49_406L, 7, 5, 6, 0, 0, 49_407), read.take(7))
        assertEquals(77, read.size)
        val long = words.read("cats ".repeat(60))
        assertEquals(49_407L, long.last())
    }

    @Test fun putsTheNumbersWhereTheyBelong() {
        // Two numbers with one side, and a filter of 1 × 2 layers × 1 × 2 points, whose layers go last in the finished file.
        val header = """{"bias": {"dtype": "F32", "shape": [2], "data_offsets": [0, 8]}, "weight": {"dtype": "F32", "shape": [1, 2, 1, 2], "data_offsets": [8, 24]}}"""
        val given = File(folder.root, "numbers").apply {
            writeBytes(ByteBuffer.allocate(8 + header.length + 24).order(ByteOrder.LITTLE_ENDIAN).putLong(header.length.toLong()).put(header.toByteArray()).also { out -> (1..6).forEach { out.putFloat(it.toFloat()) } }.array())
        }
        val out = File(folder.root, "made")
        Developer("startmiddle!end".toByteArray(), "5 weight\n28 bias\n").build(given, out)
        val made = ByteBuffer.wrap(out.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(15 + 24, made.capacity())
        assertEquals("start", String(made.array(), 0, 5))
        assertEquals(listOf(3f, 5f, 4f, 6f), List(4) { made.getFloat(5 + it * 4) })
        assertEquals("middle!", String(made.array(), 21, 7))
        assertEquals(listOf(1f, 2f), List(2) { made.getFloat(28 + it * 4) })
        assertEquals("end", String(made.array(), 36, 3))
        // It is only made once.
        val before = out.lastModified()
        out.setLastModified(before - 60_000)
        Developer("startmiddle!end".toByteArray(), "5 weight\n28 bias\n").build(given, out)
        assertEquals(before - 60_000, out.lastModified())
    }

    @Test fun theDownloadHasEveryPart() {
        assertEquals(24, ImageModels.files.size)
        assertEquals(1_252_523_194L, ImageModels.totalBytes)
        assertEquals(21, ImageModels.files.count { it.name.endsWith(".tflite") })
        assertTrue(ImageModels.files.all { it.sha256.length == 64 && it.url.startsWith("https://huggingface.co/") } && ImageModels.files.map { it.name }.toSet().size == 24)
    }
}
