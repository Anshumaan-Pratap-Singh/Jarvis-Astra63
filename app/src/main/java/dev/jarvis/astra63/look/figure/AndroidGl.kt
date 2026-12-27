package dev.jarvis.astra63.look.figure

import android.opengl.EGL14
import android.opengl.GLES30.*
import java.nio.ByteBuffer

/** The phone's own graphics chip. Everything here must be called on the thread that holds it. */
internal class AndroidGl : Gl {
    private val depthOnly = intArrayOf(GL_DEPTH)

    override fun program(name: String, vertex: String, fragment: String, inputs: List<String>): Int {
        val program = glCreateProgram()
        for ((kind, source) in listOf(GL_VERTEX_SHADER to vertex, GL_FRAGMENT_SHADER to fragment)) {
            val shader = glCreateShader(kind)
            glShaderSource(shader, source)
            glCompileShader(shader)
            val done = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, done, 0)
            check(done[0] != 0) { "A shader for $inputs: ${glGetShaderInfoLog(shader)}" }
            glAttachShader(program, shader)
            glDeleteShader(shader)
        }
        inputs.forEachIndexed { i, name -> glBindAttribLocation(program, i, name) }
        glLinkProgram(program)
        val done = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, done, 0)
        check(done[0] != 0) { "The shaders for $inputs: ${glGetProgramInfoLog(program)}" }
        return program
    }

    override fun place(program: Int, name: String) = glGetUniformLocation(program, name)
    override fun use(program: Int) = glUseProgram(program)

    override fun set(place: Int, values: FloatArray) = when (values.size) {
        1 -> glUniform1fv(place, 1, values, 0)
        2 -> glUniform2fv(place, 1, values, 0)
        3 -> glUniform3fv(place, 1, values, 0)
        4 -> glUniform4fv(place, 1, values, 0)
        9 -> glUniformMatrix3fv(place, 1, false, values, 0)
        16 -> glUniformMatrix4fv(place, 1, false, values, 0)
        else -> glUniform4fv(place, values.size / 4, values, 0)
    }

    override fun buffer(bytes: ByteBuffer, corners: Boolean): Int {
        val names = IntArray(1)
        glGenBuffers(1, names, 0)
        val kind = if (corners) GL_ELEMENT_ARRAY_BUFFER else GL_ARRAY_BUFFER
        // The numbers of the corners would otherwise belong to whatever was drawn last.
        glBindVertexArray(0)
        glBindBuffer(kind, names[0])
        glBufferData(kind, bytes.remaining(), bytes, GL_STATIC_DRAW)
        return names[0]
    }

    override fun change(buffer: Int, bytes: ByteBuffer) {
        glBindBuffer(GL_ARRAY_BUFFER, buffer)
        glBufferData(GL_ARRAY_BUFFER, bytes.remaining(), bytes, GL_STATIC_DRAW)
    }

    override fun layout(sources: List<Source>, corners: Int): Int {
        val names = IntArray(1)
        glGenVertexArrays(1, names, 0)
        glBindVertexArray(names[0])
        var place = 0
        for (source in sources) {
            glBindBuffer(GL_ARRAY_BUFFER, source.buffer)
            for (input in source.inputs) {
                val kind = when (input.kind) {
                    Input.Kind.Float -> GL_FLOAT
                    Input.Kind.Short -> GL_SHORT
                    Input.Kind.UShort -> GL_UNSIGNED_SHORT
                    Input.Kind.Byte -> GL_BYTE
                    Input.Kind.UByte -> GL_UNSIGNED_BYTE
                }
                glEnableVertexAttribArray(place)
                glVertexAttribPointer(place, input.many, kind, input.normal, source.stride, input.offset)
                if (source.each) glVertexAttribDivisor(place, 1)
                place++
            }
        }
        if (corners != 0) glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, corners)
        glBindVertexArray(0)
        return names[0]
    }

    override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) {
        glBindVertexArray(layout)
        val kind = when (shape) {
            Gl.Shape.Points -> GL_POINTS
            Gl.Shape.Lines -> GL_LINES
            Gl.Shape.Strip -> GL_TRIANGLE_STRIP
        }
        glDrawArrays(kind, first, count)
    }

    override fun corners(layout: Int, count: Int, copies: Int) {
        glBindVertexArray(layout)
        glDrawElementsInstanced(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, 0, copies)
    }

    override fun blend(on: Boolean) {
        if (!on) return glDisable(GL_BLEND)
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
    }

    override fun depth(test: Boolean, write: Boolean) {
        if (test || write) glEnable(GL_DEPTH_TEST) else glDisable(GL_DEPTH_TEST)
        glDepthFunc(if (test) GL_LEQUAL else GL_ALWAYS)
        glDepthMask(write)
    }

    override fun begin(width: Int, height: Int) {
        ChipClock.begin(EGL14.eglGetCurrentContext().nativeHandle)
        glViewport(0, 0, width, height)
        glDepthMask(true)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
    }

    override fun end() {
        glInvalidateFramebuffer(GL_FRAMEBUFFER, 1, depthOnly, 0)
        ChipClock.end()
    }
}
