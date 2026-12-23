package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.visual.Pixels
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImagesTest {
    @get:Rule val folder = TemporaryFolder()

    /** A model in four parts, written like the list of the real one. The noise is called t9, and t5 is needed again in each step. */
    private fun plan(): Plan = Plan.from(File(folder.root, "manifest.json").apply {
        writeText(
            """{"externals": [
              {"tensor": "t0", "kind": "tokens", "shape": [1, 77]}, {"tensor": "t1", "kind": "constant", "shape": [1]}, {"tensor": "t2", "kind": "latent", "shape": [1, 4, 64, 64]}],
            "actions": [
              {"model": "graphs/clip0.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t0"}], "outputs": [{"name": "o", "tensor": "t5", "shape": [1, 3]}]},
              {"model": "graphs/scale.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t2"}], "outputs": [{"name": "o", "tensor": "t3", "shape": [1, 4, 64, 64]}]},
              {"model": "graphs/unet-0.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t3"}, {"name": "b", "tensor": "t1"}, {"name": "c", "tensor": "t5"}],
               "outputs": [{"name": "o", "tensor": "t6", "shape": [2]}, {"name": "p", "tensor": "t7", "shape": [1, 4, 64, 64], "aliasOfInput": "a"}]},
              {"model": "graphs/unet-1.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t6"}, {"name": "b", "tensor": "t7"}], "outputs": [{"name": "o", "tensor": "t9", "shape": [1, 4, 64, 64]}]}]}""",
        )
    })

    private class Tried(val file: String, val inputs: Map<String, Any>, val same: Map<String, String>)

    private fun paint(steps: Int): Pair<List<Tried>, List<Pixels>> {
        val tried = ArrayList<Tried>()
        val shown = ArrayList<Pixels>()
        val workshop = object : Workshop {
            override fun run(file: String, signature: String, inputs: Map<String, Any>, outputs: Map<String, Int>, same: Map<String, String>): Map<String, FloatArray> {
                tried += Tried(file, inputs, same)
                return outputs.mapValues { (_, size) -> FloatArray(size) { if (file == Developer.FILE) (it % 3) / 2f else 0f } }
            }
            override fun close() = Unit
        }
        runBlocking { Brush(plan(), ClipWords(mapOf("hi</w>" to 7), mapOf("h i</w>" to 0)), workshop).paint("Hi", 3, steps) { image, done -> shown += image; assertEquals(done, tried.count { it.file == "unet-1.tflite" } == steps) } }
        return tried to shown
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
