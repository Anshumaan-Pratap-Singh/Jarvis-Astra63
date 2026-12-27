package dev.jarvis.astra63.core

import kotlinx.coroutines.flow.Flow

// The seams between Jarvis's parts. Each part can be built, tested and replaced on its own.

/**
 * How a request ended. Every accepted request ends in exactly one of these.
 *
 * @property text What Jarvis shows and says. Never blank.
 */
sealed interface Outcome {
    val text: String

    /**
     * The language model or a knowledge source answered.
     *
     * @property picture What Jarvis drew, in the picture language, or null.
     */
    data class Answered(override val text: String, val sources: List<Source> = emptyList(), val picture: String? = null) : Outcome

    /** Android confirmed that an action happened. */
    data class Succeeded(override val text: String) : Outcome
    data class Failed(override val text: String) : Outcome
    data class NeedsClarification(override val text: String) : Outcome
    data class Cancelled(override val text: String) : Outcome
    data class TimedOut(override val text: String) : Outcome
}

/** Where an answer came from. [detail] is a pack date for Wikipedia or a site name for the web. */
data class Source(val title: String, val detail: String, val url: String? = null)

sealed interface HearingEvent {
    /** Loudness from 0 to 1, sent several times a second while the microphone is open. */
    data class Level(val value: Float) : HearingEvent
    data object SpeechStarted : HearingEvent

    /** Words so far. Later events replace it. */
    data class Partial(val text: String) : HearingEvent

    /** The owner pauses, and may have said all that they want to say. */
    data class Likely(val text: String) : HearingEvent

    /** They go on after a [Likely]. */
    data object GoesOn : HearingEvent

    /** One finished turn. Never blank, noise or a stray fragment. */
    data class Heard(val text: String) : HearingEvent {
        /** How long the owner had been silent, and how long it took after that to have the words, both in milliseconds. */
        var quietMs = 0
        var lateMs = 0
    }

    /** The same with what [change] makes of the words. */
    fun with(change: (String) -> String): HearingEvent = when (this) {
        is Partial -> Partial(change(text))
        is Likely -> Likely(change(text))
        is Heard -> Heard(change(text)).also { it.quietMs = quietMs; it.lateMs = lateMs }
        else -> this
    }
}

/** The microphone, speech detection and speech recognition. Everything runs on the phone. */
interface Ears {
    /**
     * Holds the microphone and reports what it hears until the caller cancels. Always releases the
     * microphone before returning. Throws [PartFailure] when it cannot listen.
     */
    suspend fun listen(silenceMs: Int = 700, onEvent: (HearingEvent) -> Unit)
}

/** Jarvis's spoken voice. Everything runs on the phone. */
interface Voice {
    /**
     * Reads a reply aloud while it is still being written, starting after its first few words. Returns when the last
     * word has been heard. Cancelling stops the sound at once. Throws [PartFailure] when nothing could be spoken.
     *
     * @param onSpoken How many characters of the reply have been spoken, counting the current word. Any thread.
     * @param who The character that says it, or null for the one who is on screen.
     */
    suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit = {}, who: String? = null)

    /** Gets ready to [speak] a reply that may never be wanted, so that it can begin at once if it is. Makes no sound. */
    suspend fun rehearse(text: Flow<String>) = Unit

    /** The fallback signal for when the voice fails. Must not depend on the speech engine. */
    suspend fun tone()
}

data class Memory(val id: String, val text: String, val createdAtMs: Long, val updatedAtMs: Long)

/** Long-term memory. Never calls the language model and never reads the whole history. */
interface MemoryStore {
    /** What the owner is called, in sentences about the owner, or an empty string. Everything else comes with the requests that it helps with, through [recall]. */
    suspend fun profile(): String

    /**
     * What this request needs: at most 5 items and 400 tokens. Empty when nothing is relevant.
     *
     * @param wide The request is about much of what is remembered, so up to 40 items and 1,500 tokens.
     */
    suspend fun recall(request: String, wide: Boolean = false): List<Memory>

    /** The id of a memory that is so much closer to the owner's question than all others that it needs no second look, or null. */
    suspend fun standsOut(request: String): String? = null

    /** Learns lasting facts that the owner stated. Only ever receives the owner's own words. */
    suspend fun learn(ownerText: String)

    /** Handles "remember", "forget", "what do you know about me?" and "don't save this". Null for anything else. */
    suspend fun command(ownerText: String): Outcome?

    suspend fun search(query: String, limit: Int = 50): List<Memory>
    suspend fun edit(id: String, text: String)

    /** Also removes derived facts, embeddings and index entries. */
    suspend fun delete(id: String)
    suspend fun deleteAll()
    suspend fun exportJson(): String
}

/**
 * One thing Jarvis keeps: a note, or a fact from [MemoryStore].
 *
 * @property fact Whether it came from [MemoryStore], which then owns it. It can be linked, but not changed through [Notes].
 * @property byJarvis Whether the words are a reply of Jarvis's that the owner asked to keep, or his note about a place.
 * @property from The other AI that added it, such as "Claude", or null.
 * @property title What it is called, for something long or from a file. Null for a note of a few sentences.
 * @property file What it was read from, or null. The words are in [text], and the file itself stays on the phone.
 */
data class Note(
    val id: String, val text: String, val createdAtMs: Long, val updatedAtMs: Long,
    val fact: Boolean = false, val byJarvis: Boolean = false, val from: String? = null,
    val title: String? = null, val file: NoteFile? = null,
)

enum class NoteFile { PDF, PICTURE, TEXT }

/**
 * Notes and memories that belong together. Jarvis found the group and wrote [name] and [summary] from them, so those are
 * always shown as his words, never as the owner's, and never as something remembered.
 *
 * @property members Ids of what it was written from.
 */
data class Topic(val id: String, val name: String, val summary: String, val members: List<String>)

/** What Jarvis does with a category by himself, besides sorting notes into it. The owner may call it what they like. */
enum class ShelfKind {
    PLAIN,

    /** Has a topic for each person, with everything that names them. */
    PEOPLE,

    /** Has a topic for each project, which has a goal, a next step and a deadline. */
    PROJECTS,

    /** For university work. Has a topic for each module, and in it one for each of its topics. */
    EDUCATION,

    /** Has a topic for each country, in it one for each city, and in that a note for each place. */
    PLACES,
}

/**
 * A category, or a topic or subtopic inside one. A note can be on several.
 *
 * @property parent The one that this is inside, or null for a category.
 * @property byJarvis Whether he made it. One that the owner made, named or put something on is theirs, and he leaves it as it is.
 * @property members Ids of what is directly on it.
 * @property byHand Those of [members] that the owner put there. Jarvis never moves them.
 * @property kind What the category is for. Whatever is inside has the same.
 * @property due The day by which a project should be done, as "2027-06-01".
 */
data class Shelf(
    val id: String, val name: String, val parent: String? = null, val byJarvis: Boolean = false, val members: List<String> = emptyList(), val byHand: Set<String> = emptySet(),
    val kind: ShelfKind = ShelfKind.PLAIN, val goal: String? = null, val nextStep: String? = null, val due: String? = null,
)

/**
 * @property links Pairs of ids from [notes]. Each pair appears once, in either order.
 * @property related Pairs of ids that seem to be about the same thing. They only lie closer together, and are never shown as links.
 * @property made The [links] that Jarvis made by himself.
 * @property shelves The owner's categories, and what is inside them, in the order that they are shown.
 * @property undecided Notes that could go on several shelves, with the ids of those, until the owner says which.
 */
data class NoteMap(
    val notes: List<Note> = emptyList(), val links: List<Pair<String, String>> = emptyList(), val related: List<Pair<String, String>> = emptyList(),
    val made: Set<Pair<String, String>> = emptySet(), val topics: List<Topic> = emptyList(), val shelves: List<Shelf> = emptyList(),
    val undecided: Map<String, List<String>> = emptyMap(),
)

/**
 * Notes, linked to each other and to what Jarvis remembers. A note is saved only when the owner says so, or when another AI
 * that the owner has let in adds one. The only ones that Jarvis writes by himself say where a place is. He links notes by himself, and a link that the owner takes away is never made again.
 * The language model reads notes when a request is about them and when it sorts them, and never writes one.
 */
interface Notes {
    /**
     * Handles "note this", "find my notes about…", "link…" and the answers to its own questions. Null for anything else.
     *
     * @param lastRequest What the newest reply in the chat answered, and [lastReply] that reply.
     */
    suspend fun command(ownerText: String, lastRequest: String? = null, lastReply: String? = null): Outcome?

    /**
     * Asks before memory takes in something new that disagrees with what is kept already, or before the owner settles on
     * such a decision. Null when nothing speaks against [ownerText].
     */
    suspend fun objection(ownerText: String): Outcome? = null

    /** Another part handled a request, so an open question here no longer counts. */
    suspend fun movedOn()

    /**
     * What this request needs besides [memories], which [MemoryStore.recall] found for it: notes about the same thing, and
     * then whatever is linked to those or to [memories]. At most 4, best first. Empty when nothing is relevant. Of something
     * long, only the part that the request is about.
     *
     * @param wide The request is about much of what is noted, so up to 30, with more of each.
     */
    suspend fun recall(request: String, memories: List<Memory>, wide: Boolean = false): List<Note>

    /** The id of the one note that is far closer to [request] than all others, once [recall] has looked for it, or null. It needs no second look. */
    suspend fun standsOut(request: String): String? = null

    /** Everything Jarvis keeps, oldest first, with the links between them. */
    suspend fun map(): NoteMap

    /** Returns the new note's id. */
    suspend fun add(text: String, title: String? = null, file: NoteFile? = null): String
    suspend fun edit(id: String, text: String)

    /** Also removes its links. */
    suspend fun delete(id: String)
    suspend fun deleteAll()
    suspend fun link(first: String, second: String)

    /** Jarvis doesn't link these two by himself again. */
    suspend fun unlink(first: String, second: String)

    /** The notes and all links, but not the facts, which [MemoryStore.exportJson] holds. */
    suspend fun exportJson(): String
}

/** Timers, alarms, reminders and phone controls, understood without the language model. */
interface Actions {
    /** Returns null when the request is not a command, so the language model can answer it. */
    suspend fun handle(ownerText: String): Outcome?

    /** Something else was done since, so "undo that" no longer means what was done here. */
    suspend fun movedOn() {}
}

/** A short passage for the language model to answer from. Its text is untrusted. */
data class Passage(val text: String, val source: Source)

interface Knowledge {
    /** At most two short passages. Empty when the request is chat, a command or has no good match. */
    suspend fun lookUp(request: String): List<Passage>

    /** What [lookUp] would find without asking anybody and without leaving a trace, or null when that isn't enough. */
    suspend fun known(request: String): List<Passage>? = null
}

/** A part failed. [message] is safe to show and say, and never contains private text or native errors. */
open class PartFailure(message: String, cause: Throwable? = null) : Exception(message, cause)
