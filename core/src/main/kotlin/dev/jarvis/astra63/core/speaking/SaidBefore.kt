package dev.jarvis.astra63.core.speaking

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * What the voice found out before: how fast it is on this phone, and how the characters' own names sound. Without that it
 * finds both out again each time that it starts, which takes several times as long as loading it.
 *
 * @param version What was kept for another version of the app or of the voices is thrown away.
 */
class SaidBefore(folder: File, version: String) {
    private val mine = File(folder, nameOf(version))
    private val paceFile = File(mine, "pace")

    init {
        folder.listFiles()?.forEach { if (it != mine) it.deleteRecursively() }
    }

    /** How many seconds of speech the voice makes in one second, or 0 while that isn't known. */
    var pace: Float = read(paceFile)?.toString(Charsets.UTF_8)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 0f
        set(value) {
            if (field == value || !value.isFinite()) return
            // It is a little different after every sentence, and only matters roughly.
            if (field > 0 && value > 0 && value / field in 0.9f..1.1f) return
            field = value
            write(paceFile, value.toString().toByteArray())
        }

    /** The sound that was kept for [what], or null. */
    fun sound(what: String): ShortArray? {
        val bytes = read(File(mine, nameOf(what)))?.takeIf { it.isNotEmpty() && it.size % 2 == 0 } ?: return null
        return ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
    }

    fun keep(what: String, sound: ShortArray) {
        val bytes = ByteBuffer.allocate(sound.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(sound)
        write(File(mine, nameOf(what)), bytes.array())
    }

    private fun read(file: File) = try {
        if (file.isFile) file.readBytes() else null
    } catch (_: IOException) {
        null
    }

    /** In one go, so that half a sound is never kept. Without room on the phone nothing is, and it is found out again. */
    private fun write(file: File, bytes: ByteArray) {
        val half = File(mine, "${file.name}.half")
        try {
            mine.mkdirs()
            half.writeBytes(bytes)
            if (!half.renameTo(file)) half.delete()
        } catch (_: IOException) {
            half.delete()
        }
    }

    private fun nameOf(what: String) = MessageDigest.getInstance("SHA-256").digest(what.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
}
