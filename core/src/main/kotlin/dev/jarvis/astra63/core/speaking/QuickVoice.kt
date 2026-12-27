package dev.jarvis.astra63.core.speaking

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Rewrites the largest file of the downloaded voices so that the same voices take about a third of the time.
 *
 * That file keeps its weights as whole numbers, to be small. But in each of the eight steps of a piece of speech it turns
 * them into fractions again and multiplies those. Most of them belong to convolutions that look at one moment at a time.
 * That is the same as multiplying with a matrix, which a processor can do with the whole numbers themselves. The weights
 * stay what they are, only their order changes. What it saves and how it was checked is in docs/DECISIONS.md.
 *
 * The file is in the ONNX format, which is a protocol buffer: https://github.com/onnx/onnx/blob/main/onnx/onnx.proto
 */
class QuickVoice private constructor(private val source: ByteBuffer) {
    /** The new file, piece by piece. */
    private val pieces: List<Piece> = model()

    /** Its size in bytes. */
    val bytes = pieces.sumOf { it.bytes.toLong() }

    /** Where a field of a message begins, and what is in it: [from] to [to], or a [value] for a number. */
    private class Field(val number: Int, val start: Int, val from: Int, val to: Int, val value: Long)

    private class Node(val field: Field, val type: String, val inputs: List<String>, val outputs: List<String>, val attributes: Map<String, List<Long>>)

    /** Numbers in the file. [from] is where they begin, or -1 when they are kept in another way than byte by byte. */
    private class Tensor(val field: Field, val shape: List<Long>, val type: Long, val from: Int, val bytes: Int)

    private sealed interface Piece {
        val bytes: Int
    }

    /** As it was. */
    private class Same(val from: Int, override val bytes: Int) : Piece

    private class Made(val content: ByteArray) : Piece {
        override val bytes get() = content.size
    }

    /** A table of whole numbers with its rows as columns. */
    private class Turned(val from: Int, val rows: Int, val columns: Int) : Piece {
        override val bytes get() = rows * columns
    }

    private fun model(): List<Piece> {
        val fields = fields(0, source.limit())
        val graph = fields.singleOrNull { it.number == MODEL_GRAPH } ?: throw IOException("There is no graph in the file.")
        val inside = graph(fields(graph.from, graph.to))
        return fields.flatMap {
            if (it === graph) listOf(Made(head(MODEL_GRAPH, inside.sumOf { piece -> piece.bytes }))) + inside else listOf(same(it))
        }
    }

    private fun graph(fields: List<Field>): List<Piece> {
        val nodes = fields.filter { it.number == GRAPH_NODE }.map(::node)
        val tensors = fields.filter { it.number == GRAPH_TENSOR }.associate(::tensor)
        val makers = nodes.flatMap { node -> node.outputs.map { it to node } }.toMap()
        val uses = nodes.flatMap { it.inputs }.groupingBy { it }.eachCount()

        val instead = HashMap<Field, List<Piece>>()
        for (node in nodes) {
            val unpacks = quickened(node, makers, tensors)?.takeIf { uses[node.inputs[1]] == 1 && uses[it.inputs[0]] == 1 } ?: continue
            val weights = tensors.getValue(unpacks.inputs[0])
            instead[node.field] = listOf(Made(product(node, unpacks)))
            instead[unpacks.field] = emptyList()
            instead[weights.field] = turned(weights, turnedName(node))
        }
        if (instead.isEmpty()) throw IOException("Nothing in the file can be made faster.")
        return fields.flatMap { instead[it] ?: listOf(same(it)) }
    }

    /** The node that unpacks the weights of [node], when [node] is a convolution that a product of whole numbers can replace. */
    private fun quickened(node: Node, makers: Map<String, Node>, tensors: Map<String, Tensor>): Node? {
        if (node.type != "Conv" || node.inputs.size != 3 || node.attributes["kernel_shape"] != listOf(1L)) return null
        if (node.attributes["group"].orEmpty().any { it != 1L } || node.attributes["strides"].orEmpty().any { it != 1L }) return null
        if (node.attributes["pads"].orEmpty().any { it != 0L }) return null
        val unpacks = makers[node.inputs[1]]?.takeIf { it.type == "DequantizeLinear" && it.inputs.size == 3 && it.attributes["axis"] == listOf(0L) } ?: return null
        val (weights, scale, zero) = unpacks.inputs.map { tensors[it] ?: return null }
        val rows = weights.shape.firstOrNull() ?: return null
        if (weights.shape.size != 3 || weights.shape[2] != 1L || weights.type != INT8 || weights.from < 0) return null
        if (weights.bytes.toLong() != rows * weights.shape[1] || scale.shape != listOf(rows) || zero.shape != listOf(rows)) return null
        return unpacks
    }

    /** What stands where [node] stood. The two turns at its ends mostly cancel out with those of its neighbours. */
    private fun product(node: Node, unpacks: Node): ByteArray {
        val (scale, zero) = unpacks.inputs.drop(1)
        val name = node.outputs[0]
        val turn = attribute("perm", listOf(0, 2, 1), INTS)
        val nodes = listOf(
            node("Transpose", listOf(node.inputs[0]), listOf("$name/turned"), turn),
            node("DynamicQuantizeLinear", listOf("$name/turned"), listOf("$name/whole", "$name/whole_scale", "$name/whole_zero")),
            node("MatMulInteger", listOf("$name/whole", turnedName(node), "$name/whole_zero", zero), listOf("$name/sums")),
            node("Cast", listOf("$name/sums"), listOf("$name/sums_float"), attribute("to", listOf(FLOAT), INT)),
            node("Mul", listOf("$name/whole_scale", scale), listOf("$name/scale")),
            node("Mul", listOf("$name/sums_float", "$name/scale"), listOf("$name/scaled")),
            node("Add", listOf("$name/scaled", node.inputs[2]), listOf("$name/moved")),
            node("Transpose", listOf("$name/moved"), listOf(name), turn),
        )
        return Message().apply { nodes.forEach { bytes(GRAPH_NODE, it) } }.toByteArray()
    }

    private fun turnedName(node: Node) = "${node.outputs[0]}/weights"

    private fun turned(weights: Tensor, name: String): List<Piece> {
        val (rows, columns) = weights.shape
        val before = Message().number(TENSOR_SHAPE, columns).number(TENSOR_SHAPE, rows).number(TENSOR_TYPE, INT8).text(TENSOR_NAME, name).toByteArray() +
            head(TENSOR_RAW, weights.bytes)
        return listOf(Made(head(GRAPH_TENSOR, before.size + weights.bytes) + before), Turned(weights.from, rows.toInt(), columns.toInt()))
    }

    private fun same(field: Field) = Same(field.start, field.to - field.start)

    private fun node(field: Field): Node {
        val parts = fields(field.from, field.to)
        fun texts(number: Int) = parts.filter { it.number == number }.map(::text)
        return Node(field, texts(NODE_TYPE).firstOrNull().orEmpty(), texts(NODE_INPUT), texts(NODE_OUTPUT), parts.filter { it.number == NODE_ATTRIBUTE }.associate(::attribute))
    }

    /** Only whole numbers matter here. An attribute of another kind is empty. */
    private fun attribute(field: Field): Pair<String, List<Long>> {
        val parts = fields(field.from, field.to)
        return text(parts.first { it.number == ATTRIBUTE_NAME }) to numbers(parts, ATTRIBUTE_INT) + numbers(parts, ATTRIBUTE_INTS)
    }

    private fun tensor(field: Field): Pair<String, Tensor> {
        val parts = fields(field.from, field.to)
        val raw = parts.find { it.number == TENSOR_RAW }
        val name = parts.find { it.number == TENSOR_NAME }?.let(::text).orEmpty()
        return name to Tensor(field, numbers(parts, TENSOR_SHAPE), numbers(parts, TENSOR_TYPE).firstOrNull() ?: 0, raw?.from ?: -1, raw?.let { it.to - it.from } ?: 0)
    }

    /** Several numbers are either fields of their own or packed into one. */
    private fun numbers(parts: List<Field>, number: Int) = parts.filter { it.number == number }.flatMap { field ->
        if (field.from < 0) {
            listOf(field.value)
        } else {
            val reader = Reader(field.from)
            buildList { while (reader.at < field.to) add(reader.number()) }
        }
    }

    private fun text(field: Field) = ByteArray(field.to - field.from).also { read(field.from, it) }.decodeToString()

    private fun read(from: Int, into: ByteArray) {
        source.duplicate().apply { position(from) }.get(into)
    }

    private inner class Reader(var at: Int) {
        fun number(): Long {
            var value = 0L
            var shift = 0
            while (true) {
                val byte = source.get(at++).toInt()
                value = value or ((byte and 0x7f).toLong() shl shift)
                if (byte >= 0) return value
                shift += 7
                if (shift > 63) throw IOException("The file is damaged.")
            }
        }
    }

    private fun fields(from: Int, to: Int): List<Field> {
        val reader = Reader(from)
        val found = ArrayList<Field>()
        while (reader.at < to) {
            val start = reader.at
            val key = reader.number()
            val number = (key ushr 3).toInt()
            when ((key and 7).toInt()) {
                0 -> reader.number().let { found += Field(number, start, -1, reader.at, it) }
                1 -> { reader.at += 8; found += Field(number, start, start, reader.at, 0) }
                5 -> { reader.at += 4; found += Field(number, start, start, reader.at, 0) }
                2 -> {
                    val length = reader.number()
                    if (length !in 0..(to - reader.at)) throw IOException("The file is damaged.")
                    val begin = reader.at
                    reader.at += length.toInt()
                    found += Field(number, start, begin, reader.at, 0)
                }
                else -> throw IOException("The file is damaged.")
            }
        }
        if (reader.at != to) throw IOException("The file is damaged.")
        return found
    }

    private fun write(to: FileChannel) {
        for (piece in pieces) {
            val content = when (piece) {
                is Same -> source.duplicate().apply { limit(piece.from + piece.bytes); position(piece.from) }
                is Made -> ByteBuffer.wrap(piece.content)
                is Turned -> ByteBuffer.wrap(turn(piece))
            }
            while (content.hasRemaining()) to.write(content)
        }
    }

    private fun turn(table: Turned): ByteArray {
        val before = ByteArray(table.bytes).also { read(table.from, it) }
        val after = ByteArray(table.bytes)
        for (row in 0 until table.rows) {
            var at = row
            for (column in row * table.columns until (row + 1) * table.columns) {
                after[at] = before[column]
                at += table.rows
            }
        }
        return after
    }

    /** One message of the format. */
    private class Message {
        private val out = ByteArrayOutputStream()

        fun number(field: Int, value: Long) = apply {
            count(out, (field shl 3).toLong())
            count(out, value)
        }

        fun bytes(field: Int, value: ByteArray) = apply {
            out.write(head(field, value.size))
            out.write(value)
        }

        fun text(field: Int, value: String) = bytes(field, value.toByteArray())

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    companion object {
        private const val MODEL_GRAPH = 7
        private const val GRAPH_NODE = 1
        private const val GRAPH_TENSOR = 5
        private const val NODE_INPUT = 1
        private const val NODE_OUTPUT = 2
        private const val NODE_NAME = 3
        private const val NODE_TYPE = 4
        private const val NODE_ATTRIBUTE = 5
        private const val ATTRIBUTE_NAME = 1
        private const val ATTRIBUTE_INT = 3
        private const val ATTRIBUTE_INTS = 8
        private const val ATTRIBUTE_KIND = 20
        private const val TENSOR_SHAPE = 1
        private const val TENSOR_TYPE = 2
        private const val TENSOR_NAME = 8
        private const val TENSOR_RAW = 9

        /** Kinds of numbers and of attributes. */
        private const val FLOAT = 1L
        private const val INT8 = 3L
        private const val INT = 2L
        private const val INTS = 7L

        /**
         * Writes [to] from [from], unless it is there already. Half a file is never left behind.
         *
         * @throws IOException when there is no room for it, or when nothing in [from] can be made faster.
         */
        fun write(from: File, to: File) {
            RandomAccessFile(from, "r").use { file ->
                val source = file.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length()).order(ByteOrder.LITTLE_ENDIAN)
                val quick = try {
                    QuickVoice(source)
                } catch (damaged: IndexOutOfBoundsException) {
                    throw IOException("The file is damaged.", damaged)
                }
                if (to.length() == quick.bytes) return
                val half = File(to.path + ".half")
                try {
                    RandomAccessFile(half, "rw").use {
                        it.setLength(0)
                        quick.write(it.channel)
                        it.fd.sync()
                    }
                    if (!half.renameTo(to)) throw IOException("The quicker voice couldn’t be kept.")
                } finally {
                    half.delete()
                }
            }
        }

        private fun node(type: String, inputs: List<String>, outputs: List<String>, attribute: ByteArray? = null) = Message().apply {
            inputs.forEach { text(NODE_INPUT, it) }
            outputs.forEach { text(NODE_OUTPUT, it) }
            text(NODE_NAME, outputs[0])
            text(NODE_TYPE, type)
            attribute?.let { bytes(NODE_ATTRIBUTE, it) }
        }.toByteArray()

        private fun attribute(name: String, values: List<Long>, kind: Long) = Message().apply {
            text(ATTRIBUTE_NAME, name)
            values.forEach { number(if (kind == INTS) ATTRIBUTE_INTS else ATTRIBUTE_INT, it) }
            number(ATTRIBUTE_KIND, kind)
        }.toByteArray()

        /** What comes before the content of a field that is [length] bytes long. */
        private fun head(field: Int, length: Int) = ByteArrayOutputStream().also {
            count(it, (field shl 3 or 2).toLong())
            count(it, length.toLong())
        }.toByteArray()

        private fun count(out: ByteArrayOutputStream, value: Long) {
            var rest = value
            while (rest and 0x7f.inv() != 0L) {
                out.write((rest and 0x7f or 0x80).toInt())
                rest = rest ushr 7
            }
            out.write(rest.toInt())
        }
    }
}
