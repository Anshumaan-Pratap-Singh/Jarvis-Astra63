package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer

/** The part of the app that draws on the processor. See cpp/face.cpp. */
internal object Hand {
    @JvmStatic external fun make(threads: Int): Long
    @JvmStatic external fun drop(self: Long)
    @JvmStatic external fun program(self: Long, name: String): Int
    @JvmStatic external fun place(name: String): Int
    @JvmStatic external fun use(self: Long, program: Int)
    @JvmStatic external fun set(self: Long, place: Int, values: FloatArray)
    @JvmStatic external fun buffer(self: Long, bytes: ByteBuffer, from: Int, many: Int): Int
    @JvmStatic external fun change(self: Long, buffer: Int, bytes: ByteBuffer, from: Int, many: Int)
    @JvmStatic external fun layout(self: Long, plan: IntArray, corners: Int): Int
    @JvmStatic external fun state(self: Long, tests: Boolean, writes: Boolean)
    @JvmStatic external fun begin(self: Long, wide: Int, high: Int)
    @JvmStatic external fun draw(self: Long, shape: Int, layout: Int, first: Int, count: Int)
    @JvmStatic external fun corners(self: Long, layout: Int, count: Int, copies: Int)

    /** Keeps the thread that calls it, and those that it starts later, on [cores], one bit for each. False when the phone refuses. */
    @JvmStatic external fun stay(cores: Long): Boolean

    /** The same for the other threads that draw, from the next frame on. */
    @JvmStatic external fun keep(self: Long, cores: Long)

    /** The numbers of all threads that draw, with the one that calls it. */
    @JvmStatic external fun threads(self: Long): IntArray

    /** Draws the picture into [to] instead of a window. Returns how many ms it took. */
    @JvmStatic external fun pixels(self: Long, to: ByteBuffer): Float
    @JvmStatic external fun window(surface: Any): Long
    @JvmStatic external fun leave(window: Long)

    /** Draws everything that was asked for since [begin] into the window. Returns how many ms that took without the wait for the window, or -1 when it is gone. */
    @JvmStatic external fun show(self: Long, window: Long): Float
}

/**
 * Draws on the processor instead of the graphics chip, which the language model keeps busy. It knows each shader by its
 * name, because they are written there once more. What it is asked for is only drawn when it is shown. Belongs to one thread.
 */
internal class HandGl(threads: Int) : Gl, AutoCloseable {
    override val apart get() = true
    val self = Hand.make(threads)

    override fun program(name: String, vertex: String, fragment: String, inputs: List<String>): Int =
        Hand.program(self, name).also { check(it >= 0) { "No shader $name" } }

    override fun place(program: Int, name: String) = Hand.place(name)
    override fun use(program: Int) = Hand.use(self, program)
    override fun set(place: Int, values: FloatArray) = Hand.set(self, place, values)
    override fun buffer(bytes: ByteBuffer, corners: Boolean) = Hand.buffer(self, bytes, bytes.position(), bytes.remaining())
    override fun change(buffer: Int, bytes: ByteBuffer) = Hand.change(self, buffer, bytes, bytes.position(), bytes.remaining())
    override fun layout(sources: List<Source>, corners: Int) = Hand.layout(self, sources.flatMap { source ->
        listOf(source.buffer, source.stride, if (source.each) 1 else 0, source.inputs.size) + source.inputs.flatMap { listOf(it.many, it.kind.ordinal, it.offset, if (it.normal) 1 else 0) }
    }.toIntArray(), corners)

    override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) = Hand.draw(self, shape.ordinal, layout, first, count)
    override fun corners(layout: Int, count: Int, copies: Int) = Hand.corners(self, layout, count, copies)

    /** Whatever covers only a part is always mixed in. */
    override fun blend(on: Boolean) = Unit
    override fun depth(test: Boolean, write: Boolean) = Hand.state(self, test, write)
    override fun begin(width: Int, height: Int) = Hand.begin(self, width, height)
    override fun end() = Unit
    override fun close() = Hand.drop(self)

    private var cores = 0L

    /** Draws only on these [cores] from now on. Call it on the thread that draws. */
    fun keep(cores: Long) {
        if (cores == 0L || cores == this.cores) return
        this.cores = cores
        Hand.keep(self, cores)
        Hand.stay(cores)
    }
}
