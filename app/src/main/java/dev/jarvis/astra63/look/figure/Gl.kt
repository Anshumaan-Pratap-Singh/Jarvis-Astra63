package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One value that a shader gets for every corner or dot, and where it lies in the bytes. */
internal class Input(val name: String, val many: Int, val kind: Kind, val offset: Int, val normal: Boolean = false) {
    enum class Kind { Float, Short, UShort, Byte, UByte }
}

/** The few things that the characters ask of the graphics chip, so that they can also be drawn on a computer to look at them. */
internal interface Gl {
    /** The language model doesn't need what draws this, so it never has to wait for him, nor he for it. */
    val apart get() = false

    enum class Shape { Points, Lines, Strip }

    /** Throws [IllegalStateException] with the chip's own words when it can't read the shaders. */
    fun program(name: String, vertex: String, fragment: String, inputs: List<String>): Int
    fun place(program: Int, name: String): Int
    fun use(program: Int)

    /** One to four numbers, a square of 9 or 16, or a longer row of fours. */
    fun set(place: Int, values: FloatArray)
    fun buffer(bytes: ByteBuffer, corners: Boolean = false): Int
    fun change(buffer: Int, bytes: ByteBuffer)

    /** Says what the bytes mean. Inputs are numbered in the order that the program was given. */
    fun layout(sources: List<Source>, corners: Int = 0): Int
    fun draw(shape: Shape, layout: Int, first: Int, count: Int)

    /** Draws [count] corners by their numbers, [copies] times. */
    fun corners(layout: Int, count: Int, copies: Int = 1)
    fun blend(on: Boolean)
    fun depth(test: Boolean, write: Boolean)
    fun begin(width: Int, height: Int)

    /** Nothing reads the distances after a frame, so the chip needn't keep them. */
    fun end()
}

/** Bytes with their [inputs], [stride] bytes apart. With [each] they change for every copy, not for every corner. */
internal class Source(val buffer: Int, val stride: Int, val inputs: List<Input>, val each: Boolean = false)

/** The numbers that a character's shaders share, by name. */
internal class Dials {
    private val all = LinkedHashMap<String, FloatArray>()
    val names: Map<String, FloatArray> get() = all

    /** The numbers under [name], which stay in the same array for good. */
    fun of(name: String, many: Int) = all.getOrPut(name) { FloatArray(many) }

    fun set(name: String, x: Float) {
        of(name, 1)[0] = x
    }

    fun set(name: String, x: Float, y: Float) {
        val to = of(name, 2)
        to[0] = x
        to[1] = y
    }

    fun set(name: String, x: Float, y: Float, z: Float) {
        val to = of(name, 3)
        to[0] = x
        to[1] = y
        to[2] = z
    }

    fun set(name: String, x: Float, y: Float, z: Float, w: Float) {
        val to = of(name, 4)
        to[0] = x
        to[1] = y
        to[2] = z
        to[3] = w
    }
}

/** Reads the app's own files in the figures folder. */
internal typealias Files = (String) -> ByteBuffer

/** A pair of shaders. A file holds both, and a line `#use name` stands for another file. */
internal class Shader(private val gl: Gl, files: Files, file: String, vararg inputs: String) {
    private val program: Int
    private var links: List<Pair<Int, FloatArray>>? = null
    private val whole: Int
    private val turned: Int
    private val seen: Int

    init {
        val (vertex, fragment) = read(files, file).split(SPLIT, limit = 2)
        program = gl.program(file, HEAD + VERTEX + vertex, HEAD + FRAGMENT + fragment, inputs.toList())
        whole = gl.place(program, "modelViewMatrix")
        turned = gl.place(program, "normalMatrix")
        seen = gl.place(program, "projectionMatrix")
    }

    /** Everything that is drawn next goes through these shaders, with [dials] as they are now. The dials of one shader are always the same. */
    fun use(dials: Dials, eye: Eye, at: Place) {
        gl.use(program)
        val links = links ?: dials.names.mapNotNull { (name, values) -> gl.place(program, name).takeIf { it >= 0 }?.to(values) }.also { links = it }
        for ((place, values) in links) gl.set(place, values)
        eye.look(at)
        gl.set(whole, eye.view.m)
        if (turned >= 0) gl.set(turned, eye.normal)
        gl.set(seen, eye.lens)
    }

    private companion object {
        const val SPLIT = "// ---- fragment ----"
        const val HEAD = "#version 300 es\nprecision highp float;\n"
        const val VERTEX = "#define attribute in\n#define varying out\nuniform mat4 modelViewMatrix, projectionMatrix;\nuniform mat3 normalMatrix;\n"
        const val FRAGMENT = "#define varying in\n#define gl_FragColor colour_\nout vec4 colour_;\n"

        fun read(files: Files, file: String): String = Charsets.UTF_8.decode(files("$file.glsl")).toString()
            .lineSequence().joinToString("\n") { if (it.startsWith("#use ")) read(files, it.removePrefix("#use ").trim()) else it }
    }
}

/** Numbers in the order that the chip reads them. */
internal fun floats(values: FloatArray): ByteBuffer =
    ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(values) }

internal fun shorts(values: IntArray): ByteBuffer =
    ByteBuffer.allocateDirect(values.size * 2).order(ByteOrder.nativeOrder()).apply { for (value in values) putShort(value.toShort()); flip() }

/** Dots or corners that are made only of floats. [inputs] are names with how many numbers each has. */
internal fun Gl.floatSource(values: FloatArray, vararg inputs: Pair<String, Int>, each: Boolean = false): Source {
    var offset = 0
    val list = inputs.map { (name, many) -> Input(name, many, Input.Kind.Float, offset).also { offset += many * 4 } }
    return Source(buffer(floats(values)), offset, list, each)
}
