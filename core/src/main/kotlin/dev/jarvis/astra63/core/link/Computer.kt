package dev.jarvis.astra63.core.link

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.images.DECENT
import dev.jarvis.astra63.core.images.indecent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Where the computer keeps the phones that the owner has let in. */
interface PhoneBook {
    fun all(): List<PairedPhone>
    fun add(phone: PairedPhone)
}

/** How the computer comes to share one memory with a phone, through the owner's own server. */
interface MemoryDesk {
    /** Which key the computer has from [phone]: empty when it has none, and null when it shares the memory of another phone. */
    fun keyId(phone: String): String?

    suspend fun join(phone: String, address: String, key: String)
}

/** Makes images on the computer for a phone. */
interface Easel {
    /** Whether it can make one now. */
    fun ready(): Boolean

    /**
     * Makes an image from a [description]. Throws [PartFailure] in words for the owner.
     *
     * @param show Gets the image as a file each time there is more to see. The last one is the finished image.
     */
    suspend fun paint(description: String, seed: Long, show: suspend (ByteArray) -> Unit)
}

/** What the computer's language model is right now. */
data class Thinker(val model: String?, val ready: Boolean, val sees: Boolean)

/**
 * The computer's side. It answers questions with its language model, makes images and takes the key to the shared memory, and
 * that is everything it can do: nothing here opens, reads or changes anything else on the computer, whoever asks.
 *
 * @param place Where this computer is now, so that the phone finds it again after its address has changed.
 * @param working Told how many questions from a phone are being answered.
 */
class ComputerSide(
    private val name: String, private val brain: Brain, private val thinker: () -> Thinker, private val phones: PhoneBook, private val desk: PairingDesk,
    private val now: () -> Long = System::currentTimeMillis, private val place: () -> String? = { null }, private val working: (Int) -> Unit = {},
    private val memory: MemoryDesk? = null, private val easel: Easel? = null,
) {
    private val gson = Gson()
    private var busy = 0

    /** Answers one [line] from the device whose key the way has proved to be [from]. Never throws, except when it is cancelled. */
    suspend fun serve(from: String, line: Line) {
        val parcels = Parcels(line)
        try {
            val asked = withTimeoutOrNull(ASKING_MS) { parcels.data() } ?: return line.drop()
            val known = phones.all().any { it.id == from }
            when {
                asked.get("v")?.asString != "$LINK_VERSION" -> parcels.refuse("Saraswati on your phone and on your PC are different versions. Update both.")
                asked.text("ask") == "pair" -> pair(from, asked, parcels)
                !known -> parcels.refuse("Your PC doesn’t know this phone any more. Connect it again.", stranger = true)
                asked.text("ask") == "status" -> parcels.send(thinker().let { mapOf("fine" to true, "name" to name, "model" to it.model, "ready" to it.ready, "sees" to it.sees, "place" to place(), "memory" to memory?.keyId(from), "paints" to (easel?.ready() == true)) })
                asked.text("ask") == "prepare" -> {
                    val prompt = asked.prompt(null)
                    brain.prepare(prompt.system, prompt.history)
                    parcels.send(mapOf("fine" to true))
                }
                asked.text("ask") == "reply" -> reply(asked, parcels)
                asked.text("ask") == "paint" && easel != null -> paint(asked, parcels, easel)
                asked.text("ask") == "memory" && memory?.keyId(from) != null -> try {
                    memory.join(from, asked.text("address").orEmpty(), asked.text("key").orEmpty())
                    parcels.send(mapOf("fine" to true))
                } catch (failure: PartFailure) {
                    parcels.refuse(failure.message.orEmpty())
                }
                else -> parcels.refuse("Your PC doesn’t know how to do that.")
            }
            parcels.finish()
        } catch (cancelled: CancellationException) {
            line.drop()
            throw cancelled
        } catch (_: Exception) {
            // The phone has gone, or sent nonsense. Either way there is nobody to tell.
            line.drop()
        }
    }

    private suspend fun pair(from: String, asked: JsonObject, parcels: Parcels) {
        if (!desk.admits(asked.text("secret"))) return parcels.refuse("That code is no longer good. Show a new one on your PC.")
        val called = asked.text("name").orEmpty().filterNot { it.isISOControl() }.trim().take(LONGEST_NAME).ifEmpty { "Phone" }
        phones.add(PairedPhone(from, called, now()))
        parcels.send(mapOf("fine" to true, "name" to name))
    }

    private suspend fun reply(asked: JsonObject, parcels: Parcels) {
        val photo = if (asked.yes("photo")) (parcels.next() as? Parcels.Parcel.Photo)?.bytes ?: throw LinkBroken("No photo") else null
        val prompt = asked.prompt(photo)
        working(parcels) {
            brain.awaitReady()
            brain.reply(prompt).collect { parcels.text(it) }
        }
    }

    private suspend fun paint(asked: JsonObject, parcels: Parcels, easel: Easel) {
        val description = asked.text("description")?.trim()?.takeIf { it.length in 1..LONGEST_DESCRIPTION } ?: throw LinkBroken("There is nothing to paint.")
        // The phone has looked at it already, but this computer answers for what it makes.
        if (indecent(description)) return parcels.refuse(DECENT)
        val seed = asked.text("seed")?.toLongOrNull() ?: throw LinkBroken("There is no seed.")
        working(parcels) { easel.paint(description, seed) { parcels.photo(it) } }
    }

    /** Does [work] for a phone, which gets its answer meanwhile, and then says that it was all or why there is no more. */
    private suspend fun working(parcels: Parcels, work: suspend () -> Unit) {
        count(1)
        try {
            coroutineScope {
                // The phone gives up on a computer that it hears nothing from, and reading a long question takes a while. When
                // the phone has gone this fails, which also stops the work.
                val sign = launch {
                    while (isActive) {
                        parcels.alive()
                        delay(SIGN_MS)
                    }
                }
                try {
                    work()
                    sign.cancel()
                    parcels.send(mapOf("fine" to true))
                } catch (failure: PartFailure) {
                    sign.cancel()
                    parcels.refuse(failure.message.orEmpty())
                }
            }
        } finally {
            count(-1)
        }
    }

    private suspend fun Parcels.refuse(why: String, stranger: Boolean = false) = send(mapOf("fine" to false, "why" to why, "stranger" to stranger))

    private fun count(more: Int) = working(synchronized(this) { busy += more; busy })

    private fun JsonObject.prompt(photo: ByteArray?): Prompt {
        val sent = try {
            gson.fromJson(get("prompt"), SentPrompt::class.java)
        } catch (odd: JsonParseException) {
            throw LinkBroken("The question made no sense.", odd)
        }
        return sent?.prompt(photo) ?: throw LinkBroken("The question made no sense.")
    }

    private companion object {
        const val ASKING_MS = 15_000L
        const val SIGN_MS = 2_000L
        const val LONGEST_NAME = 40
        const val LONGEST_DESCRIPTION = 2_000
    }
}

/** A [Prompt] as it travels. Gson fills in what it finds, so anything here may be missing. */
internal class SentPrompt(
    private val id: Long, private val system: String?, private val history: List<Said?>?, private val message: String?, private val drawing: Boolean, private val aside: Boolean,
    private val brief: Boolean = false,
) {
    class Said(val id: Long, val request: String?, val reply: String?)

    constructor(prompt: Prompt) : this(prompt.id, prompt.system, prompt.history.map { Said(it.id, it.request, it.reply) }, prompt.message, prompt.drawing, prompt.aside, prompt.brief)

    fun prompt(photo: ByteArray?): Prompt? {
        val said = history.orEmpty().map { Exchange(it?.id ?: return null, it.request ?: return null, it.reply ?: return null) }
        return Prompt(id, system ?: return null, said, message ?: return null, drawing, photo, aside, brief)
    }
}
