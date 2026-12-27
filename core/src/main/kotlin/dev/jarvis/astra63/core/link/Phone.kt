package dev.jarvis.astra63.core.link

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.images.Painter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** How the phone reaches a computer, over any network. Throws [LinkBroken] when it can't. */
fun interface Reach {
    suspend fun reach(place: String): Way
}

/** Where the phone keeps the computer that it belongs to. */
interface ComputerNote {
    fun read(): PairedComputer?
    fun write(computer: PairedComputer?)
}

/** The owner's computer, as the phone sees it. */
sealed interface Pc {
    data object None : Pc

    /** Looking for it, or it is off. */
    data class Away(val name: String) : Pc

    /**
     * It is there. [model] is the one that it has loaded, or null while it has none ready. [memory] is which key to the shared
     * memory it has, empty when it has none, and null when it can't share this phone's memory. It can make images when it [paints].
     */
    data class Here(val name: String, val model: String?, val sees: Boolean, val memory: String? = null, val paints: Boolean = false) : Pc

    /** The owner removed this phone there. */
    data class Stranger(val name: String) : Pc
}

/** The phone's side: finds the computer, keeps the way open, and asks it. */
class PhoneSide(private val name: String, private val reach: Reach, private val note: ComputerNote) {
    private val current = MutableStateFlow(note.read()?.let { Pc.Away(it.name) } ?: Pc.None)
    val state = current.asStateFlow()

    /** The computer's model that wrote the newest answer to the owner, or null when the phone's own did. */
    @Volatile var answered: String? = null
        private set

    private class Open(val computer: PairedComputer, val way: Way)

    @Volatile private var open: Open? = null
    private val opening = Mutex()
    private val soon = Channel<Unit>(Channel.CONFLATED)

    /** Uses the code that the computer shows. Throws [PartFailure] in words for the owner. */
    suspend fun pair(text: String) {
        val code = PairingCode.read(text)
        opening.withLock {
            val way = try {
                withTimeout(PAIRING_MS) { reach.reach(code.place) }
            } catch (_: TimeoutCancellationException) {
                throw PartFailure(NOT_FOUND)
            } catch (gone: LinkBroken) {
                throw PartFailure(NOT_FOUND, gone)
            }
            try {
                val answer = ask(way, mapOf("v" to "$LINK_VERSION", "ask" to "pair", "secret" to code.secret, "name" to name))
                val computer = PairedComputer(code.place, answer.text("name") ?: "Your PC")
                note.write(computer)
                shut()
                open = Open(computer, way)
                current.value = Pc.Here(computer.name, null, false)
            } catch (failure: Exception) {
                withContext(NonCancellable) { way.close() }
                throw when (failure) {
                    is Refused -> PartFailure(failure.message.orEmpty(), failure)
                    is LinkBroken -> PartFailure(NOT_FOUND, failure)
                    else -> failure
                }
            }
        }
        look()
    }

    suspend fun forget() = opening.withLock {
        note.write(null)
        shut()
        current.value = Pc.None
    }

    /** Looks for the computer now, for example because the phone has joined another network. */
    fun look() {
        soon.trySend(Unit)
    }

    /** Gives the computer its own key to the owner's server. The way there is encrypted from one end to the other. */
    suspend fun giveMemory(address: String, key: String) {
        val way = open?.way?.takeIf { current.value is Pc.Here } ?: throw PartFailure(NOT_THERE)
        try {
            ask(way, mapOf("v" to "$LINK_VERSION", "ask" to "memory", "address" to address, "key" to key))
        } catch (gone: LinkBroken) {
            throw PartFailure(NOT_THERE, gone)
        } catch (refused: Refused) {
            throw PartFailure(refused.message.orEmpty(), refused)
        }
    }

    /** Keeps looking for the computer until it is cancelled, then lets go of it. */
    suspend fun keep() {
        var tries = 0
        try {
            while (true) {
                val wait = if (greet()) HEALTHY_MS.also { tries = 0 } else (SOONEST_MS shl tries++.coerceAtMost(6)).coerceAtMost(LATEST_MS)
                if (withTimeoutOrNull(wait) { soon.receive() } != null) tries = 0
            }
        } finally {
            withContext(NonCancellable) { opening.withLock { shut(); (current.value as? Pc.Here)?.let { current.value = Pc.Away(it.name) } } }
        }
    }

    /** Whether the computer answered. */
    private suspend fun greet(): Boolean = opening.withLock {
        val computer = note.read() ?: return true.also { current.value = Pc.None }
        try {
            val way = open?.takeIf { it.computer == computer }?.way
                ?: withTimeout(REACHING_MS) { reach.reach(computer.place) }.also { shut(); open = Open(computer, it) }
            val answer = ask(way, mapOf("v" to "$LINK_VERSION", "ask" to "status"))
            val now = PairedComputer(answer.text("place") ?: computer.place, answer.text("name") ?: computer.name)
            if (now != computer) {
                note.write(now)
                open = Open(now, way)
            }
            current.value = Pc.Here(now.name, answer.text("model").takeIf { answer.yes("ready") }, answer.yes("sees"), answer.text("memory"), answer.yes("paints"))
            true
        } catch (refused: Refused) {
            shut()
            current.value = if (refused.stranger) Pc.Stranger(computer.name) else Pc.Away(computer.name)
            false
        } catch (_: TimeoutCancellationException) {
            lost(computer)
        } catch (_: LinkBroken) {
            lost(computer)
        }
    }

    private suspend fun lost(computer: PairedComputer): Boolean {
        shut()
        current.value = Pc.Away(computer.name)
        return false
    }

    /** The computer didn't answer a question, so the next one doesn't wait for it. */
    private fun lost(way: Way) {
        if (open?.way !== way) return
        (current.value as? Pc.Here)?.let { current.value = Pc.Away(it.name) }
        look()
    }

    private suspend fun shut() {
        val old = open ?: return
        open = null
        withContext(NonCancellable) { old.way.close() }
    }

    private class Refused(message: String, val stranger: Boolean) : Exception(message)

    private suspend fun ask(way: Way, question: Any) = line(way) { parcels ->
        parcels.send(question)
        parcels.finish()
        withTimeoutOrBroken(ANSWER_MS) { parcels.data() }.also { if (!it.yes("fine")) throw Refused(it.text("why").orEmpty(), it.yes("stranger")) }
    }

    /** Breaks the line off when anything goes wrong, or the caller no longer wants it. */
    private suspend fun <T> line(way: Way, use: suspend (Parcels) -> T): T {
        val line = withTimeoutOrBroken(ANSWER_MS) { way.line() }
        var fine = false
        try {
            return use(Parcels(line)).also { fine = true }
        } finally {
            if (!fine) withContext(NonCancellable) { line.drop() }
        }
    }

    /** A language model that is the computer's while the computer is there, and [own] otherwise. */
    fun brain(own: Brain): Brain = object : Brain {
        // The computer has only one conversation, which it would have to read again.
        override val tries get() = current.value !is Pc.Here && own.tries
        override val triesFreely get() = tries && own.triesFreely

        override suspend fun awaitReady() {
            if (ready() == null) own.awaitReady()
        }

        override suspend fun prepare(system: String, history: List<Exchange>) {
            val way = ready() ?: return own.prepare(system, history)
            try {
                line(way) { parcels ->
                    parcels.send(mapOf("v" to "$LINK_VERSION", "ask" to "prepare", "prompt" to SentPrompt(Prompt(0, system, history, ""))))
                    parcels.finish()
                    withTimeoutOrBroken(PREPARING_MS) { parcels.next() }
                }
            } catch (_: LinkBroken) {
                // It only saves time.
            }
        }

        // The computer keeps what it reads for an aside by itself.
        override suspend fun practise(system: String, examples: List<Exchange>) {
            if (ready() == null) own.practise(system, examples)
        }

        override fun reply(prompt: Prompt): Flow<String> = flow {
            val way = ready(prompt.photo != null)
            if (!prompt.aside) answered = (current.value as? Pc.Here)?.takeIf { way != null }?.let { "${it.model} on ${it.name}" }
            if (way == null) {
                own.awaitReady()
                return@flow emitAll(own.reply(prompt))
            }
            val said = StringBuilder()
            try {
                // Whatever collects this can fail too. That isn't the computer's fault, and passes through as it is.
                from(way, prompt) { piece ->
                    said.append(piece)
                    // Something reads the whole of it at once, so nothing is lost by waiting, and the phone can start afresh.
                    if (!prompt.aside) emit(piece)
                }
                if (prompt.aside) emit(said.toString())
                return@flow
            } catch (_: LinkBroken) {
                lost(way)
            } catch (refused: Refused) {
                if (said.isNotEmpty() && !prompt.aside) throw PartFailure(refused.message.orEmpty(), refused)
                look()
            }
            when {
                said.isBlank() || prompt.aside -> {
                    if (!prompt.aside) answered = null
                    own.awaitReady()
                    emitAll(own.reply(prompt))
                }
                prompt.drawing -> throw PartFailure("The connection to your PC broke while I was drawing. Ask me again.")
                else -> {
                    own.awaitReady()
                    emitAll(own.reply(carryOn(prompt, said.toString())))
                }
            }
        }
    }

    /**
     * Makes images on the computer while that can do it, and with [own] otherwise.
     *
     * @param arrived Gets the image as a file under its name each time there is more to see.
     * @param keep Keeps the last one that arrived under this name.
     */
    fun painter(own: Painter, arrived: (name: String, image: ByteArray) -> Unit, keep: suspend (name: String) -> Unit): Painter = object : Painter {
        private fun way() = if ((current.value as? Pc.Here)?.paints == true) open?.way else null

        override fun unable() = if (way() != null) null else own.unable()

        override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) {
            val way = way() ?: return own.paint(name, description, seed, show)
            var shown = false
            try {
                line(way) { parcels ->
                    parcels.send(mapOf("v" to "$LINK_VERSION", "ask" to "paint", "description" to description, "seed" to "$seed"))
                    var patience = FIRST_SIGN_MS
                    while (true) {
                        when (val parcel = withTimeoutOrBroken(patience) { parcels.next() } ?: throw LinkBroken("The image ended too early.")) {
                            Parcels.Parcel.Alive -> patience = SIGN_MS
                            is Parcels.Parcel.Photo -> {
                                arrived(name, parcel.bytes)
                                shown = true
                                show()
                                patience = SENDING_MS
                            }
                            is Parcels.Parcel.Data -> {
                                if (!parcel.json.yes("fine")) throw Refused(parcel.json.text("why").orEmpty(), parcel.json.yes("stranger"))
                                if (!shown) throw LinkBroken("There was no image.")
                                parcels.finish()
                                break
                            }
                            is Parcels.Parcel.Text -> throw LinkBroken("The other device sent something odd.")
                        }
                    }
                }
                keep(name)
            } catch (stopped: CancellationException) {
                // What there is stays when the owner stops it.
                if (shown) withContext(NonCancellable) { keep(name) }
                throw stopped
            } catch (gone: LinkBroken) {
                lost(way)
                if (own.unable() != null) throw PartFailure("The connection to your PC broke while it was painting. Ask me again.", gone)
                own.paint(name, description, seed, show)
            } catch (refused: Refused) {
                look()
                if (own.unable() != null) throw PartFailure(refused.message.orEmpty(), refused)
                own.paint(name, description, seed, show)
            }
        }
    }

    private fun carryOn(prompt: Prompt, said: String) = Prompt(
        prompt.id, prompt.system, listOf(Exchange(prompt.id, prompt.message, said)),
        "You were cut off there. Carry on from exactly where you stopped, in the middle of the sentence if need be. Don’t repeat anything and don’t mention it.",
    )

    private fun ready(photo: Boolean = false): Way? {
        val here = current.value as? Pc.Here ?: return null
        return open?.way.takeIf { here.model != null && (!photo || here.sees) }
    }

    private suspend fun from(way: Way, prompt: Prompt, piece: suspend (String) -> Unit) = line(way) { parcels ->
        withTimeoutOrBroken(SENDING_MS) {
            parcels.send(mapOf("v" to "$LINK_VERSION", "ask" to "reply", "photo" to (prompt.photo != null), "prompt" to SentPrompt(prompt)))
            prompt.photo?.let { parcels.photo(it) }
            // The way stays open in this direction: ending it can't be told from the phone having gone.
        }
        var patience = if (prompt.photo == null) FIRST_SIGN_MS else SENDING_MS
        while (true) {
            when (val parcel = withTimeoutOrBroken(patience) { parcels.next() } ?: throw LinkBroken("The answer ended too early.")) {
                Parcels.Parcel.Alive -> Unit
                is Parcels.Parcel.Text -> piece(parcel.text)
                is Parcels.Parcel.Data -> {
                    if (!parcel.json.yes("fine")) throw Refused(parcel.json.text("why").orEmpty(), parcel.json.yes("stranger"))
                    parcels.finish()
                    return@line
                }
                is Parcels.Parcel.Photo -> throw LinkBroken("The other device sent something odd.")
            }
            patience = SIGN_MS
        }
    }

    private suspend fun <T> withTimeoutOrBroken(ms: Long, block: suspend () -> T): T = try {
        withTimeout(ms) { block() }
    } catch (late: TimeoutCancellationException) {
        throw LinkBroken("The other device doesn’t answer.", late)
    }

    private companion object {
        const val NOT_FOUND = "I can’t reach your PC. Check that Saraswati is open there and that both are online, then show a new code."
        const val NOT_THERE = "Your PC isn’t there just now."
        const val PAIRING_MS = 30_000L
        const val REACHING_MS = 10_000L
        const val ANSWER_MS = 6_000L
        const val PREPARING_MS = 60_000L
        const val SENDING_MS = 25_000L

        /** The computer gives a sign as soon as it has the question. */
        const val FIRST_SIGN_MS = 3_000L

        /** It gives one every two seconds after that. */
        const val SIGN_MS = 8_000L
        const val SOONEST_MS = 1_000L
        const val LATEST_MS = 60_000L
        const val HEALTHY_MS = 10_000L
    }
}
