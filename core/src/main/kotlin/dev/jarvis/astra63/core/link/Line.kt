package dev.jarvis.astra63.core.link

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The way between the two devices broke, or what came over it made no sense. It never says what was being sent. */
class LinkBroken(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * One question and its answer on the way between the phone and the computer. Bytes arrive in order or not at all, and
 * nobody between the two can read them. Everything here throws [LinkBroken] when the way is gone.
 */
interface Line {
    suspend fun send(bytes: ByteArray)

    /** Exactly [many] bytes, or null when the other side has said everything. */
    suspend fun receive(many: Int): ByteArray?

    /** Nothing more will be sent. What was sent still arrives. */
    suspend fun finish()

    /** Breaks off at once in both directions. Never throws. */
    suspend fun drop()
}

/** The way itself, once the two have found each other. */
interface Way {
    suspend fun line(): Line

    /** Returns when the way is gone. */
    suspend fun ended()
    suspend fun close()
}

/** What travels on a [Line]: a letter for its kind, its length, and then that many bytes. */
internal class Parcels(private val line: Line) {
    private val gson = Gson()

    /** The answer and the sign that this device is still there come from two places. */
    private val turn = Mutex()

    sealed interface Parcel {
        class Data(val json: JsonObject) : Parcel
        class Text(val text: String) : Parcel
        class Photo(val bytes: ByteArray) : Parcel

        /** Still working on it. */
        data object Alive : Parcel
    }

    suspend fun send(value: Any) = send('J', gson.toJson(value).toByteArray(), LARGEST_DATA)
    suspend fun text(text: String) = send('T', text.toByteArray(), LARGEST_DATA)
    suspend fun photo(bytes: ByteArray) = send('P', bytes, LARGEST_PHOTO)
    suspend fun alive() = send('A', ByteArray(0), 0)
    suspend fun finish() = turn.withLock { line.finish() }

    private suspend fun send(kind: Char, bytes: ByteArray, most: Int) {
        if (bytes.size > most) throw LinkBroken("That is too much to send at once.")
        turn.withLock { line.send(ByteBuffer.allocate(HEAD + bytes.size).put(kind.code.toByte()).putInt(bytes.size).put(bytes).array()) }
    }

    /** The next one, or null after the last. */
    suspend fun next(): Parcel? {
        val head = ByteBuffer.wrap(line.receive(HEAD) ?: return null)
        val kind = head.get().toInt().toChar()
        val many = head.getInt()
        // The other side is trusted with its answer, but not with this device's memory.
        if (many < 0 || many > if (kind == 'P') LARGEST_PHOTO else LARGEST_DATA) throw LinkBroken("The other device sent something odd.")
        val bytes = if (many == 0) ByteArray(0) else line.receive(many) ?: throw LinkBroken("The connection ended too early.")
        return when (kind) {
            'J' -> Parcel.Data(json(bytes))
            'T' -> Parcel.Text(bytes.decodeToString())
            'P' -> Parcel.Photo(bytes)
            'A' -> Parcel.Alive
            else -> throw LinkBroken("The other device sent something odd.")
        }
    }

    suspend fun data(): JsonObject = (next() as? Parcel.Data)?.json ?: throw LinkBroken("The other device sent something odd.")

    private fun json(bytes: ByteArray) = try {
        JsonParser.parseString(bytes.decodeToString()).asJsonObject
    } catch (odd: JsonParseException) {
        throw LinkBroken("The other device sent something odd.", odd)
    } catch (odd: IllegalStateException) {
        throw LinkBroken("The other device sent something odd.", odd)
    }

    private companion object {
        const val HEAD = 5
        const val LARGEST_DATA = 1_000_000
        const val LARGEST_PHOTO = 16_000_000
    }
}

/** Both sides must speak the same version. */
internal const val LINK_VERSION = 1

/** The name that the two find each other under. */
const val LINK_PROTOCOL = "jarvis/link/$LINK_VERSION"

internal fun JsonObject.text(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
internal fun JsonObject.yes(name: String): Boolean = get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean == true
