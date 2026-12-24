package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class QuickVoiceTest {
    @get:Rule val folder = TemporaryFolder()

    /** A message of the ONNX format, field by field. A number, a text, a list of bytes or another message. */
    private fun message(vararg fields: Pair<Int, Any>): ByteArray = ByteArrayOutputStream().also { out ->
        fun count(value: Int) {
            var rest = value
            while (rest > 127) {
                out.write(rest and 127 or 128)
                rest = rest shr 7
            }
            out.write(rest)
        }
        for ((number, value) in fields) {
            if (value is Int) {
                count(number shl 3)
                count(value)
            } else {
                val content = if (value is String) value.toByteArray() else value as ByteArray
                count(number shl 3 or 2)
                count(content.size)
                out.write(content)
            }
        }
    }.toByteArray()

    private fun read(message: ByteArray): List<Pair<Int, Any>> = buildList {
        var at = 0
        fun count(): Int {
            var value = 0
            var shift = 0
            do {
                val byte = message[at++].toInt()
                value = value or (byte and 127 shl shift)
                shift += 7
            } while (byte < 0)
            return value
        }
        while (at < message.size) {
            val key = count()
            if (key and 7 == 0) add((key shr 3) to count()) else count().let { add((key shr 3) to message.copyOfRange(at, at + it)); at += it }
        }
    }

    private fun List<Pair<Int, Any>>.texts(number: Int) = filter { it.first == number }.map { (it.second as ByteArray).decodeToString() }
    private fun List<Pair<Int, Any>>.messages(number: Int) = filter { it.first == number }.map { read(it.second as ByteArray) }

    private fun tensor(name: String, type: Int, bytes: ByteArray, vararg shape: Int) =
        5 to message(*shape.map { 1 to it }.toTypedArray(), 2 to type, 8 to name, 9 to bytes)

    private fun node(type: String, inputs: List<String>, output: String, vararg attributes: Pair<String, List<Int>>) = 1 to message(
        *inputs.map { 1 to it }.toTypedArray(), 2 to output, 3 to output, 4 to type,
        *attributes.map { (name, values) -> 5 to message(1 to name, *values.map { (if (name in setOf("axis", "group")) 3 else 8) to it }.toTypedArray(), 20 to 7) }.toTypedArray(),
    )

    private val weights = byteArrayOf(1, 2, 3, -4, -5, -6)

    /** One convolution of 3 channels into 2, with its weights packed, between two other nodes. */
    private fun model(width: Int = 1, group: Int = 1, extra: Array<Pair<Int, Any>> = emptyArray()) = message(
        1 to 9,
        7 to message(
            node("DequantizeLinear", listOf("w", "s", "z"), "unpacked", "axis" to listOf(0)),
            node("Tanh", listOf("in"), "x"),
            node("Conv", listOf("x", "unpacked", "bias"), "y", "group" to listOf(group), "kernel_shape" to listOf(width), "pads" to listOf(0, 0), "strides" to listOf(1)),
            node("Tanh", listOf("y"), "out"),
            *extra,
            tensor("w", 3, weights, 2, 3, 1), tensor("s", 1, ByteArray(8) { 7 }, 2), tensor("z", 3, ByteArray(2), 2), tensor("bias", 1, ByteArray(8), 2),
        ),
        8 to message(2 to 19),
    )

    private fun quick(model: ByteArray): File {
        val to = File(folder.root, "quick")
        QuickVoice.write(folder.newFile().apply { writeBytes(model) }, to)
        return to
    }

    @Test fun `whole numbers are multiplied as they are`() {
        val model = read(quick(model()).readBytes())
        assertEquals(listOf(1, 7, 8), model.map { it.first })
        val graph = model.messages(7).single()
        val nodes = graph.messages(1)
        assertEquals(
            listOf("Tanh", "Transpose", "DynamicQuantizeLinear", "MatMulInteger", "Cast", "Mul", "Mul", "Add", "Transpose", "Tanh"), nodes.map { it.texts(4).single() },
        )
        // Each one finds what it needs, either in the file or from one before it.
        val tensors = graph.messages(5).associateBy { it.texts(8).single() }
        val there = tensors.keys.toHashSet().apply { add("in") }
        for (node in nodes) {
            assertTrue("${node.texts(1)}", there.containsAll(node.texts(1)))
            there += node.texts(2)
        }
        assertTrue("y" in there && "out" in there)

        // The same weights, with rows and columns swapped, and nothing kept twice.
        assertEquals(setOf("s", "z", "bias", "y/weights"), tensors.keys)
        val turned = tensors.getValue("y/weights")
        assertEquals(listOf<Any>(3, 2), turned.filter { it.first == 1 }.map { it.second })
        assertArrayEquals(byteArrayOf(1, -4, 2, -5, 3, -6), turned.single { it.first == 9 }.second as ByteArray)
        assertEquals(listOf("y/whole", "y/weights", "y/whole_zero", "z"), nodes[3].texts(1))
    }

    @Test fun `it is only written once`() {
        val from = folder.newFile().apply { writeBytes(model()) }
        val to = File(folder.root, "quick")
        QuickVoice.write(from, to)
        val first = to.readBytes()
        to.setLastModified(1_000)
        QuickVoice.write(from, to)
        assertEquals(1_000, to.lastModified())
        // What was cut off is written again.
        to.writeBytes(first.copyOf(first.size - 1))
        QuickVoice.write(from, to)
        assertArrayEquals(first, to.readBytes())
        assertFalse(File(to.path + ".half").exists())
    }

    @Test fun `other convolutions stay as they are`() {
        for (model in listOf(model(width = 3), model(group = 2), model(extra = arrayOf(node("Tanh", listOf("unpacked"), "too"))))) {
            assertThrows(IOException::class.java) { quick(model) }
        }
        assertFalse(File(folder.root, "quick").exists())
    }

    @Test fun `a damaged file is refused`() {
        val whole = model()
        for (length in listOf(whole.size - 1, whole.size / 2, 3)) assertThrows("$length", IOException::class.java) { quick(whole.copyOf(length)) }
    }

    @Test fun `without a quicker file the voices stay as they are`() {
        val broken = folder.newFile().apply { writeText("not a model") }
        val files = VoiceFiles(broken, broken, broken, broken, broken, broken, broken)
        assertEquals(files, files.quick(File(folder.root, "made/quick")))
        broken.writeBytes(model())
        assertEquals(files.copy(vectorEstimator = File(folder.root, "made/quick")), files.quick(File(folder.root, "made/quick")))
    }
}
