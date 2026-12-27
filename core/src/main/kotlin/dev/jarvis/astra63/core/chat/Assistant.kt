package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.MemoryStore
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Notes
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.FilmWish
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.NO_SUCH_FILM
import dev.jarvis.astra63.core.films.Script
import dev.jarvis.astra63.core.films.WHAT_TO_FILM
import dev.jarvis.astra63.core.films.explains
import dev.jarvis.astra63.core.films.filmWish
import dev.jarvis.astra63.core.films.scriptPrompt
import dev.jarvis.astra63.core.films.speechIn
import dev.jarvis.astra63.core.films.speechPrompt
import dev.jarvis.astra63.core.hearing.Corrections
import dev.jarvis.astra63.core.images.DECENT
import dev.jarvis.astra63.core.images.ImageWish
import dev.jarvis.astra63.core.images.Painter
import dev.jarvis.astra63.core.images.WHAT_TO_SHOW
import dev.jarvis.astra63.core.images.asHimself
import dev.jarvis.astra63.core.images.changePrompt
import dev.jarvis.astra63.core.images.describedIn
import dev.jarvis.astra63.core.images.imageWish
import dev.jarvis.astra63.core.images.indecent
import dev.jarvis.astra63.core.images.ofTheOwner
import dev.jarvis.astra63.core.images.topicPrompt
import dev.jarvis.astra63.core.knowledge.asReference
import dev.jarvis.astra63.core.language.Language
import dev.jarvis.astra63.core.language.Translator
import dev.jarvis.astra63.core.language.languageAskedFor
import dev.jarvis.astra63.core.language.languageOf
import dev.jarvis.astra63.core.language.note
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.looks.asksBack
import dev.jarvis.astra63.core.looks.colourAsked
import dev.jarvis.astra63.core.looks.likeSomeone
import dev.jarvis.astra63.core.looks.seemsPerson
import dev.jarvis.astra63.core.memory.MemoryCommand
import dev.jarvis.astra63.core.memory.asksWidely
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.memory.toldToOwner
import dev.jarvis.astra63.core.notes.noteCommand
import dev.jarvis.astra63.core.notes.scribe
import dev.jarvis.astra63.core.notes.toScribe
import dev.jarvis.astra63.core.notes.withoutOverride
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.speaking.Sayings
import dev.jarvis.astra63.core.speaking.StageDirections
import dev.jarvis.astra63.core.speaking.moved
import dev.jarvis.astra63.core.speaking.repeated
import dev.jarvis.astra63.core.actions.dateAnswer
import dev.jarvis.astra63.core.sums.exactAnswer
import dev.jarvis.astra63.core.things.Form
import dev.jarvis.astra63.core.things.Found
import dev.jarvis.astra63.core.things.formNamed
import dev.jarvis.astra63.core.things.kindOf
import dev.jarvis.astra63.core.things.mentions
import dev.jarvis.astra63.core.things.repainted
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.PictureReader
import dev.jarvis.astra63.core.visual.Wish
import dev.jarvis.astra63.core.visual.again
import dev.jarvis.astra63.core.visual.agreedPicture
import dev.jarvis.astra63.core.visual.asksHimBack
import dev.jarvis.astra63.core.visual.dots
import dev.jarvis.astra63.core.visual.drawnIn
import dev.jarvis.astra63.core.visual.drawsTheSame
import dev.jarvis.astra63.core.visual.exactChange
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.figuresFromMemory
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.filmOfDrawing
import dev.jarvis.astra63.core.visual.filmOfSpeech
import dev.jarvis.astra63.core.visual.filmedFrom
import dev.jarvis.astra63.core.visual.forPicture
import dev.jarvis.astra63.core.visual.hasNumbers
import dev.jarvis.astra63.core.visual.likenessAskedFor
import dev.jarvis.astra63.core.visual.madeIn
import dev.jarvis.astra63.core.visual.needsFacts
import dev.jarvis.astra63.core.visual.paintedFrom
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.core.visual.paintingIn
import dev.jarvis.astra63.core.visual.paintingName
import dev.jarvis.astra63.core.visual.pictureOf
import dev.jarvis.astra63.core.visual.picturePrompt
import dev.jarvis.astra63.core.visual.pictureReader
import dev.jarvis.astra63.core.visual.pictureWish
import dev.jarvis.astra63.core.visual.promisedPicture
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.core.visual.readyPicture
import dev.jarvis.astra63.core.visual.saidIn
import dev.jarvis.astra63.core.visual.seedOf
import dev.jarvis.astra63.core.visual.settled
import dev.jarvis.astra63.core.visual.shapeAskedFor
import dev.jarvis.astra63.core.visual.spokenIn
import dev.jarvis.astra63.core.visual.thingAskedFor
import dev.jarvis.astra63.core.visual.wantsFlat
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeoutException
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

/** How long each stage may take before Jarvis gives up on it and still replies. */
data class Limits(
    val commandMs: Long = 10_000,
    val lookUpMs: Long = 10_000,
    val recallMs: Long = 1_500,
    /** For judging what search by meaning found. The owner is waiting, and an answer without it is still an answer. */
    val judgeMs: Long = 2_500,
    val loadMs: Long = 240_000,
    /** A model that was just switched on must first read the conversation, which is slow without the GPU. */
    val firstWordMs: Long = 120_000,
    val betweenWordsMs: Long = 20_000,
    val replyMs: Long = 300_000,
    val slowMs: Long = 2_000,
    val searchShownMs: Long = 400,
    /** For making an image, which takes a phone much longer than words. The owner can stop it. */
    val paintMs: Long = 900_000,
    /** For making a film, which is many images. */
    val filmMs: Long = 3_600_000,
    val speechGraceMs: Long = 20_000,
    val speechPerCharacterMs: Long = 150,
)

sealed interface Progress {
    /** Nothing to show after about two seconds, so the screen should say that Jarvis is working. */
    data object Slow : Progress
    data class Partial(val text: String) : Progress

    /** The picture so far. A new one arrives each time the model finishes a line of it. */
    data class Drawing(val picture: Picture) : Progress

    /** Jarvis has begun to look something up, or has stopped. Quick looks are never mentioned. */
    data class Searching(val now: Boolean) : Progress

    /** Jarvis is reading part [part] of [of] of a long file, before it answers. */
    data class Reading(val part: Int, val of: Int) : Progress

    /** In a debate [who] speaks from character [at] of the reply on. [company] are the two who argue and the one who sums up. */
    data class Speaks(val who: String, val at: Int, val company: List<String>) : Progress

    /** The character on screen does this when the voice reaches character [at] of the reply. */
    data class Moving(val moves: List<Move>, val at: Int) : Progress

    /** The dots of the character on screen become this, or himself again when it is null. */
    data class Forming(val form: Form?) : Progress

    /** The voice has reached this many characters of the reply. Can come before or after [Finished], on any thread. */
    data class Spoken(val characters: Int) : Progress

    /** The one outcome. Speech may continue after it. */
    data class Finished(val outcome: Outcome) : Progress

    /** The voice failed. The text is on screen and a tone has played. */
    data object VoiceFailed : Progress
}

/** A longer message than this is something to read, not an order, so it isn't put into English first. */
private const val LONGEST_ORDER = 400
private const val KEPT_MEANINGS = 40

/** Less of the conversation, to leave room for what is attached. */
private const val SHORT_HISTORY = 200

private class Slot<T>(val value: T)

private val aboutMemory = Regex(
    """^\W*(please\s+)?(remember|forget|don.?t (save|remember)|what do you (know|remember) about me)\b""",
    RegexOption.IGNORE_CASE,
)

/**
 * Turns each accepted request into exactly one [Outcome], whatever fails.
 *
 * Parts run in a scope of their own. A part that ignores cancellation is abandoned rather than
 * allowed to hold up the reply.
 */
class Assistant(
    private val brain: Brain,
    private val voice: Voice? = null,
    private val memory: MemoryStore? = null,
    private val actions: Actions? = null,
    private val knowledge: Knowledge? = null,
    private val notes: Notes? = null,
    private val sayings: Sayings? = null,
    private val corrections: Corrections? = null,
    private val looks: Looks? = null,
    private val painter: Painter? = null,
    private val filmer: Filmer? = null,
    private val today: () -> String,
    /** What Jarvis calls himself now. */
    private val name: () -> String = { "Saraswati" },
    private val limits: Limits = Limits(),
    private val reader: (String?) -> PictureReader = ::pictureReader,
    // A stuck native call holds its thread, so use a pool with threads to spare.
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AutoCloseable {
    private val background = CoroutineScope(SupervisorJob() + dispatcher)

    @Volatile private var current: List<Job> = emptyList()

    /** Stops thinking and speaking. A request without an outcome ends as cancelled. */
    fun stop() = current.forEach { it.cancel() }

    override fun close() = background.cancel()

    /** Lets the model read the conversation before the next request arrives. */
    suspend fun prepare(history: List<Exchange>) {
        val system = systemText(today(), profile(), name())
        brain.prepare(system, recent(history.asHis(system)))
        if (memory != null) brain.practiseJudging()
    }

    // ---- Before the owner has finished ----

    @Volatile private var ahead: Ahead? = null

    /**
     * The owner pauses after [said], which may be the whole request or not. Jarvis already begins with the answer, and
     * throws it away unless [answer] is called with the same words. Returns at once.
     */
    fun expect(id: Long, said: String, history: List<Exchange>, speak: Boolean) {
        synchronized(this) {
            if (ahead?.fits(said, name()) == true) return
            ahead?.drop()
            ahead = Ahead(id, said, name()).also { it.work = background.launch { begin(it, history, speak) } }
        }
    }

    /** How long the owner, who has written [text] so far, rests before it is worth calling [expect], in milliseconds. Null when it isn't. */
    fun restBefore(text: String): Long? = restBefore(text, brain.triesFreely)

    /** The owner goes on, or said nothing after all. */
    fun expectNothing() = synchronized(this) {
        ahead?.drop()
        ahead = null
    }

    /** The id that the answer to [request] has been begun with, or null. */
    fun expected(request: String): Long? = ahead?.takeIf { it.fits(request, name()) }?.id

    private suspend fun begin(ahead: Ahead, history: List<Exchange>, speak: Boolean) {
        try {
            val request = guarded { withoutName(ahead.asked) } ?: ahead.asked
            // This is known already, so only the voice has something to do.
            val last = history.lastOrNull()?.reply
            guarded { whoAnswers(ahead.asked, name()) ?: dateAnswer(request, ZonedDateTime.now()) ?: saidAgain(request, last) ?: exactAnswer(request, last) }?.let { answer ->
                if (speak) voice?.rehearse(flowOf(answer))
                return
            }
            if (!brain.tries) return
            if (guarded { isTalk(request, history) && whoAnswers(ahead.asked, name()) == null && looks?.wishes(request, name()) != true } != true) return
            val found = find(request, wide = false) { knowledge?.let { it.known(request) } ?: if (knowledge == null) emptyList() else null } ?: return
            ahead.found.complete(found)
            val prompt = prompt(ahead.id, request, request, history, found, wide = false, being = null).tentative()
            within(limits.loadMs) { brain.awaitReady() }
            val heard = if (speak && voice != null) Channel<String>(Channel.UNLIMITED) else null
            val writing = startWriting(prompt, heard)
            if (!ahead.writing.complete(writing)) return writing.job.cancel()
            if (heard != null) rehearse(checkNotNull(voice), prompt, request, heard)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // If it matters, the answer itself will say so.
        } finally {
            ahead.found.complete(null)
            ahead.writing.complete(null)
        }
    }

    /** Lets the voice try the first words of what the model writes, as they will be on the page. */
    private suspend fun rehearse(voice: Voice, prompt: Prompt, request: String, heard: Channel<String>) = coroutineScope {
        val words = Channel<String>(Channel.UNLIMITED)
        launch {
            val text = StringBuilder()
            val nowhere = Page({ text.append(it); words.trySend(it) }, { text }, {}, { _, _ -> }, { _, _ -> }, null, {}, { _, _ -> }, {})
            try {
                say(prompt, nowhere, request.takeIf { !asksForWords(it) }) { take -> for (piece in heard) take(piece) }
            } finally {
                words.close()
            }
        }
        voice.rehearse(words.receiveAsFlow())
    }

    /** What was begun for request [id], or null. */
    private fun begun(id: Long): Ahead? = synchronized(this) { ahead?.takeIf { it.id == id }?.also { ahead = null } }

    /** The conversation as the one who is on screen now would have had it. */
    private fun List<Exchange>.asHis(system: String) = saidBy(name(), ownerNames(system))

    /**
     * @param showing The source of the picture in the latest reply, which this request may want to change.
     * @param attached What the owner has given Jarvis to look at.
     * @param being What the character on screen has turned into, such as "a dragon", or null when he is himself.
     */
    suspend fun answer(
        id: Long,
        request: String,
        history: List<Exchange>,
        speak: Boolean,
        showing: String? = null,
        attached: Attached? = null,
        being: String? = null,
        onProgress: (Progress) -> Unit,
    ): Outcome = supervisorScope {
        if (expected(request) != id) expectNothing()
        val visible = StringBuilder()
        // Everybody who speaks has a voice of his own, and most replies are only one part.
        val parts = Channel<Part>(Channel.UNLIMITED)
        var part = Part(null, 0).also { parts.trySend(it) }
        fun show(piece: String) {
            visible.append(piece)
            part.words.trySend(piece)
            onProgress(Progress.Partial(visible.toString()))
        }
        fun turn(who: String, company: List<String>) {
            part.words.close()
            if (visible.isNotEmpty()) visible.append("\n\n")
            visible.append(who).append(": ")
            part = Part(who, visible.length).also { parts.trySend(it) }
            onProgress(Progress.Speaks(who, visible.length, company))
        }
        val slow = launch {
            delay(limits.slowMs)
            if (visible.isEmpty()) onProgress(Progress.Slow)
        }
        val speech = if (speak && voice != null) async { voice.speaks(parts) { onProgress(Progress.Spoken(it)) } } else null
        val page = Page(::show, { visible }, { onProgress(Progress.Drawing(it)) }, { part, of -> onProgress(Progress.Reading(part, of)) }, { moves, at -> onProgress(Progress.Moving(moves, at)) }, being, { onProgress(Progress.Forming(it)) }, ::turn) { onProgress(Progress.Searching(it)) }
        val work = async { understand(id, request, history, showing, attached, page) }
        current = listOfNotNull(work, speech)

        val outcome = try {
            work.await().also { expectNothing() }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            Outcome.Cancelled(visible.endingWith("Stopped."))
        } catch (failure: Exception) {
            failure.toOutcome(visible)
        } catch (fault: LinkageError) {
            IllegalStateException(fault).toOutcome(visible)
        } catch (fault: StackOverflowError) {
            IllegalStateException(fault).toOutcome(visible)
        }
        slow.cancel()
        // The model's words are already queued. Queue whatever the outcome adds to them.
        if (outcome !is Outcome.Cancelled) part.words.trySend(outcome.text.removePrefix(visible.trimEnd()))
        part.words.close()
        parts.close()
        onProgress(Progress.Finished(outcome))

        if (speech != null) {
            val limit = limits.speechGraceMs + limits.speechPerCharacterMs * outcome.text.length
            val spoken = try {
                withTimeoutOrNull(limit) { speech.await() } ?: false
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
                true // The owner stopped it, which is not a failure.
            }
            speech.cancel()
            if (!spoken) {
                try {
                    withTimeoutOrNull(limits.recallMs) { voice?.tone() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The text is on screen, so a silent phone still shows the reply.
                }
                onProgress(Progress.VoiceFailed)
            }
        }
        current = emptyList()
        outcome
    }

    /** What one of them says, which begins at character [from] of the reply. */
    private class Part(val who: String?, val from: Int) {
        val words = Channel<String>(Channel.UNLIMITED)
    }

    private suspend fun Voice.speaks(parts: Channel<Part>, onSpoken: (Int) -> Unit): Boolean = try {
        for (part in parts) {
            // Now it is his turn, also while nothing of what he says is written yet.
            if (part.who != null) onSpoken(part.from)
            speak(part.words.receiveAsFlow(), { onSpoken(part.from + it) }, part.who)
        }
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    /** Where a reply appears. [text] is what it says so far. */
    private class Page(
        val show: (String) -> Unit, private val visible: () -> CharSequence, val draw: (Picture) -> Unit,
        val reading: (Int, Int) -> Unit, val move: (List<Move>, Int) -> Unit, val being: String?, val form: (Form?) -> Unit,
        /** Somebody else speaks from here on. */
        val turn: (String, List<String>) -> Unit, val searching: (Boolean) -> Unit,
    ) {
        val text get() = visible().toString()
    }

    /** What was said in another language, and the page for what the model writes in that language itself. */
    private class Foreign(val language: Language, val said: String, val page: Page) {
        /** The model has answered in the language, so there is nothing left to translate. */
        var answered = false
    }

    private val translator = Translator(brain)

    /** Exchanges in other languages as they are in English, by their id. */
    private val meanings = LinkedHashMap<Long, Exchange>()

    /** What the owner's request [id] means in English, when it was in another language. */
    fun meaningOf(id: Long): String? = synchronized(meanings) { meanings[id]?.request }

    /** Every skill reads English. A request in another language is put into English for them, and what they say back again. */
    private suspend fun understand(id: Long, said: String, history: List<Exchange>, showing: String?, attached: Attached?, page: Page): Outcome {
        guarded { corrections?.corrected(said, history.lastOrNull()?.request) }?.let { right ->
            // What was begun is an answer to the correction itself.
            expectNothing()
            if (right.said.isNotEmpty()) page.show(if (right.request == null) right.said else "${right.said} ")
            val request = right.request ?: return Outcome.Succeeded(right.said)
            val outcome = translated(id, request, history, showing, attached, page)
            return if (right.said.isEmpty() || outcome.text.startsWith(right.said)) outcome else outcome.with("${right.said} ${outcome.text}")
        }
        return translated(id, said, history, showing, attached, page)
    }

    private suspend fun translated(id: Long, said: String, history: List<Exchange>, showing: String?, attached: Attached?, page: Page): Outcome {
        val language = guarded { languageOf(said) } ?: return decide(id, said, history, showing, attached, page)
        val english = if (said.length > LONGEST_ORDER) null else ignoringFailure { translator.toEnglish(said) }?.takeIf { languageOf(it) == null }
        val meant = synchronized(meanings) { history.map { meanings[it.id] ?: it } }
        val written = StringBuilder()
        val foreign = Foreign(language, said, page)
        val quiet = Page({ written.append(it) }, { written }, page.draw, page.reading, { moves, _ -> page.move(moves, 0) }, page.being, page.form, page.turn, page.searching)
        val outcome = decide(id, english ?: said, meant, showing, attached, quiet, foreign, history)
        if (english != null) synchronized(meanings) {
            meanings[id] = Exchange(id, english, outcome.text)
            while (meanings.size > KEPT_MEANINGS) meanings.remove(meanings.keys.first())
        }
        if (foreign.answered) return outcome
        val text = ignoringFailure { translator.into(language, outcome.text) } ?: outcome.text
        page.show(text)
        return outcome.with(text)
    }

    private fun Outcome.with(text: String) = when (this) {
        is Outcome.Answered -> copy(text = text)
        is Outcome.Succeeded -> copy(text = text)
        is Outcome.Failed -> copy(text = text)
        is Outcome.NeedsClarification -> copy(text = text)
        is Outcome.Cancelled -> copy(text = text)
        is Outcome.TimedOut -> copy(text = text)
    }

    /** @param chat The conversation as it was said, where [history] is in English. */
    private suspend fun decide(
        id: Long, said: String, history: List<Exchange>, showing: String?, attached: Attached?, page: Page, foreign: Foreign? = null, chat: List<Exchange> = history,
    ): Outcome {
        val asked = guarded { undoing(said, history.lastOrNull()?.request) } ?: guarded { withoutName(said) } ?: said
        val wanted = guarded { agreedOrder(asked, history.lastOrNull()?.reply, ZonedDateTime.now()) } ?: asked
        // The owner is told what disagrees before anything is remembered, unless they said to override.
        ignoringFailure { within(limits.commandMs) { notes?.objection(wanted) } }?.let {
            ignoringFailure { actions?.movedOn() }
            return it
        }
        val request = guarded { withoutOverride(wanted)?.takeIf { memoryCommand(it) is MemoryCommand.Remember } } ?: wanted
        memory?.let { store ->
            try {
                within(limits.commandMs) { store.command(request) }?.let {
                    ignoringFailure { within(limits.commandMs) { notes?.movedOn() } }
                    ignoringFailure { actions?.movedOn() }
                    return it
                }
            } catch (failure: PartFailure) {
                if (aboutMemory.containsMatchIn(request)) throw failure
            } catch (failure: TimeoutException) {
                if (aboutMemory.containsMatchIn(request)) throw failure
            }
        }
        notes?.let { kept ->
            guarded { toScribe(request) }?.let { said ->
                val note = brain.scribe(said)
                kept.add(note.note())
                val also = listOfNotNull(note.todos.size.takeIf { it > 0 }?.let { if (it == 1) "one thing to do" else "$it things to do" }, note.decisions.size.takeIf { it > 0 }?.let { if (it == 1) "one decision" else "$it decisions" })
                return Outcome.Succeeded("I made a tidy note of that, called “${note.title}”" + (if (also.isEmpty()) "." else ", with ${also.joinToString(" and ")} pulled out."))
            }
            fun asked() = guarded { noteCommand(request, loose = true) } != null
            try {
                val last = history.lastOrNull()
                within(limits.commandMs) { kept.command(request, last?.request, last?.reply) }?.let {
                    ignoringFailure { actions?.movedOn() }
                    return it
                }
            } catch (failure: PartFailure) {
                if (asked()) throw failure
            } catch (failure: TimeoutException) {
                if (asked()) throw failure
            }
        }
        sayings?.let { kept ->
            guarded { kept.command(request, history.lastOrNull()?.reply) }?.let { answer ->
                page.show(answer)
                return Outcome.Succeeded(answer)
            }
        }
        guarded { dateAnswer(request, ZonedDateTime.now()) }?.let { answer ->
            page.show(answer)
            return Outcome.Answered(answer)
        }
        actions?.let { phone -> within(limits.commandMs) { phone.handle(request) }?.let { return it } }

        guarded { whoAnswers(said, name()) }?.let { answer ->
            page.show(answer)
            return Outcome.Answered(answer)
        }

        guarded { Debate.askedFor(request, history.lastOrNull()?.reply) }?.let { return debate(id, it, page, foreign) }

        filmer?.let { able -> guarded { filmWish(request, showing, history.lastOrNull()?.reply) }?.let { wish -> film(id, request, wish, able, history, showing, page, foreign)?.let { return it } } }
        painter?.let { able -> guarded { imageWish(request, showing, history.lastOrNull()?.reply) }?.let { wish -> paint(id, request, wish, able, history.lastOrNull(), showing, page)?.let { return it } } }

        val thing = guarded { thingAskedFor(request) }
        guarded { formed(thing ?: return@guarded null, near = false) }?.let { return become(it, page) }
        if (page.being != null && guarded { asksHimBack(request) || asksBack(request) } == true) {
            page.form(null)
            page.show("Here I am again.")
            return Outcome.Succeeded(page.text)
        }
        page.being?.let { now -> guarded { colourAsked(request)?.let { (dye, word) -> repainted(now, dye, word) } } }?.let { return become(it, page) }
        looks?.let { kept ->
            guarded { kept.command(request, name()) }?.let { answer ->
                // Nobody would see it otherwise.
                if (page.being != null) page.form(null)
                page.show(answer)
                return Outcome.Succeeded(answer)
            }
            guarded { likenessAskedFor(request)?.let { formed(it, near = false) } }?.let { return become(it, page) }
        }

        guarded { moved(repeated(request, history.map { it.request }), ball = looks?.ball(name()) ?: true) }?.let { (answer, moves) ->
            if (page.being != null && moves.isNotEmpty()) page.form(null)
            // His mouth can't do both at once.
            if (moves.isNotEmpty()) page.move(moves, if (moves.any { it.gesture.moves }) answer.length else 0)
            page.show(answer)
            return Outcome.Answered(answer)
        }

        if (guarded { asksHimBack(request) } == true) {
            // The picture belongs to the answer before, so this one already brings him back.
            val answer = if (showing != null) "Here I am again." else "I’m right here."
            page.show(answer)
            return Outcome.Answered(answer)
        }

        // Models are poor at sums, and slow. These need neither a model nor the internet.
        guarded { saidAgain(request, history.lastOrNull()?.reply) ?: exactAnswer(request, history.lastOrNull()?.reply) }?.let { answer ->
            page.show(answer)
            return Outcome.Answered(answer)
        }

        // Somebody's face is his own with other hair and clothes, and not a thing to be built.
        if (attached == null && looks != null) {
            val someone = guarded { if (thing != null && seemsPerson(thing)) "look like $thing" else likeSomeone(request).takeIf { it != request } }
            if (someone != null || thing == null && guarded { looks.wishes(request, name()) } == true) dressUp(looks, id, someone ?: request, page)?.let { return it }
        }
        guarded { formed(thing ?: return@guarded null, near = true) }?.let { return become(it, page) }

        val shape = guarded { shapeAskedFor(request) }
        val pictured = shape ?: guarded { agreedPicture(request, history.map { it.request to it.reply }) } ?: request
        val paper = guarded { (attached as? Attached.Paper)?.partsFor(request)?.takeIf { it.isNotEmpty() }?.let { Extract(attached, it) } }
        // Lines can't change an image, so what sounds like a change to one is a wish for a picture of its own.
        val drawing = showing.takeIf { madeIn(it) == null }
        val wish = if (attached is Attached.Photo) null else if (shape != null) Wish.New else guarded { pictureWish(pictured, drawing) }
        if (wish != null) {
            // What is said exactly needs no model, so it works even before one is chosen.
            val exact = guarded {
                when {
                    wish == Wish.Change -> exactChange(pictured, drawing.orEmpty())
                    // "Make me a bar chart" means the numbers that were just said.
                    wish == Wish.NewFromChat && hasNumbers(history.lastOrNull()?.reply) -> null
                    else -> exactPicture(pictured) ?: readyPicture(pictured)
                }
            }
            // His own dots make a better cat than a drawing without a word in it.
            if (wish == Wish.New && attached == null && (exact == null || exact.lines().none { '"' in it && !it.startsWith("title") && !it.startsWith("say") })) guarded { pictureOf(pictured)?.takeIf { !wantsFlat(pictured) }?.let { formNamed(it, near = false) } }?.let { return become(it, page, shown = true) }
            exact?.let { drawExactly(it, pictured, page) }?.let { return it }
        }
        try {
            return when {
                attached is Attached.Photo -> look(id, request, chat, attached, page, foreign)
                thing != null && shape != null && !wantsFlat(shape) && shape.endsWith(" in 3D") -> imagine(id, shape, thing, page)
                wish != null -> draw(id, pictured, wish, history, drawing, paper, page, foreign)
                paper != null -> read(id, request, chat, paper, page, foreign)
                foreign != null -> reply(id, request, chat, page, foreign)
                else -> keepPromise(id, request, reply(id, request, history, page), history, page)
            }
        } finally {
            // What the owner said is worth learning even when the reply fails.
            memory?.let { store -> background.launch { ignoringFailure { store.learn(request) } } }
        }
    }

    /** Each of them speaks in his own turn, after reading what the others have said. */
    private suspend fun debate(id: Long, debate: Debate, page: Page, foreign: Foreign?): Outcome {
        if (debate.topic.isEmpty()) {
            page.show(Debate.WHAT_ABOUT)
            return Outcome.Answered(page.text)
        }
        val shown = foreign?.page ?: page
        foreign?.answered = true
        val said = ArrayList<Speech>()
        val sentences = HashSet<String>()
        for (name in debate.turns) {
            shown.turn(name, debate.company)
            within(limits.loadMs) { brain.awaitReady() }
            suspend fun speech(alone: Boolean): String {
                val turn = Turn(name, sentences, if (name == debate.judge) Turn.SUMMED_UP else Turn.ENOUGH, name in debate.topic) { if (foreign == null) shown.show(it) }
                write(debate.prompt(id, name, said, today(), alone), { turn.over }, take = turn::add)
                turn.finish()
                return turn.text
            }
            val speech = speech(alone = false).ifEmpty { speech(alone = true) }.ifEmpty { throw PartFailure("$name couldn’t think of anything to say. Try asking again.") }
            said += Speech(name, speech)
            if (foreign != null) shown.show(ignoringFailure { translator.into(foreign.language, speech) } ?: speech)
        }
        return Outcome.Answered(shown.text)
    }

    private suspend fun reply(id: Long, request: String, history: List<Exchange>, page: Page, foreign: Foreign? = null, couldNotDraw: Boolean = false): Outcome {
        val wide = asksWidely(request)
        val early = if (foreign == null && !couldNotDraw && !wide && page.being == null) begun(id) else null
        val begun = try {
            early?.writing?.await()
        } catch (cancelled: CancellationException) {
            early?.drop()
            throw cancelled
        }
        if (begun != null) {
            val passages = early?.found?.await()?.passages.orEmpty()
            // It leaves a trace of what was asked, and finds the same again.
            if (knowledge != null) background.launch { ignoringFailure { knowledge.lookUp(request) } }
            return Outcome.Answered(sayIn(null, request, begun.prompt, page, begun), passages.map { it.source })
        }
        val found = early?.found?.await() ?: checkNotNull(find(request, wide) { lookUp(request, page) })
        val own = asOwnerSaid(request, foreign)
        val asked = if (couldNotDraw) "$own\n(There is no picture this time, so answer in words.)" else own
        if (wide) readAcross(id, asked, found, page, foreign)?.let { return it }
        val prompt = prompt(id, request, asked, history, found, wide, page.being)
        within(limits.loadMs) { brain.awaitReady() }
        return Outcome.Answered(sayIn(foreign, request, prompt, page), found.passages.map { it.source })
    }

    /** What the last request needed before the model could begin to answer, for the speed report. In numbers only. */
    @Volatile var lastLook: String? = null
        private set

    /** What the model has to know for [request], or null when that can't be found by [lookUp]. */
    private suspend fun find(request: String, wide: Boolean, lookUp: suspend () -> List<Passage>?): Known? {
        val began = System.nanoTime()
        fun seconds(from: Long, to: Long) = String.format(Locale.UK, "%.1f s", (to - from) / 1e9)
        val (profile, remembered, passages) = coroutineScope {
            val profile = async { profile() }
            val remembered = async { recall(request, wide).let { it to linked(request, it, wide) } }
            val passages = async { lookUp() }
            Triple(profile.await(), remembered.await(), passages.await())
        }
        if (passages == null) return null
        val looked = System.nanoTime()
        lastLook = "Before I could begin to answer, I looked for what I know for ${seconds(began, looked)}."
        val (memories, kept) = if (wide) remembered else {
            val found = remembered.first
            val linked = remembered.second.filter { note -> found.none { it.id == note.id } }
            within(limits.loadMs) { brain.awaitReady() }
            // Both are judged together, so that they share the time.
            val sure = setOfNotNull(standsOut(request), notes?.let { ignoringFailure { it.standsOut(request) } })
            val matters = brain.whatMatters(request, found.map { it.id to it.text } + linked.map { it.id to it.text }, limits.judgeMs, { it.first in sure }) { it.second }.mapTo(HashSet()) { it.first }
            if (found.size + linked.size > 0) lastLook = "Before I could begin to answer, I looked for what I know for ${seconds(began, looked)}, and judged ${found.size + linked.size} memories and notes for ${seconds(looked, System.nanoTime())}."
            found.filter { it.id in matters } to linked.filter { it.id in matters }
        }
        return Known(profile, memories, kept, passages)
    }

    /** @param asked What the owner said, with what else the model has to be told about it. */
    private fun prompt(id: Long, request: String, asked: String, history: List<Exchange>, found: Known, wide: Boolean, being: String?): Prompt {
        val message = listOfNotNull(messageText(asked, found.memories, found.passages, found.notes, if (wide) WIDE_TOKENS else REMEMBERED_TOKENS), if (found.memories.isEmpty() && found.notes.isEmpty()) unknownNote(request) else null, bodyNote(request, name(), looks?.of(name())?.face.orEmpty()), looks?.note(request, name(), being)).joinToString("\n")
        val system = systemText(today(), found.profile, name())
        return Prompt(id, system, if (wide) recent(history.asHis(system), SHORT_HISTORY) else recent(history.asHis(system)), message)
    }

    /** More was found than a model can take in at once, so it reads one part after another and answers from what it found. Null when it fits. */
    private suspend fun readAcross(id: Long, request: String, found: Known, page: Page, foreign: Foreign?): Outcome? {
        val everything = everythingFound(found.memories, found.notes)
        if (estimateTokens(everything) <= WIDE_TOKENS) return null
        // The best comes first, so what no longer fits matters least.
        val all = Attached.Paper("", everything).everyReading()
        val readings = all.take(MOST_READINGS)
        val system = systemText(today(), found.profile, name())
        within(limits.loadMs) { brain.awaitReady() }
        val helpful = readings.mapIndexedNotNull { index, part ->
            page.reading(index + 1, readings.size)
            val line = StringBuilder()
            write(Prompt(id, system, emptyList(), partMessage(part.text, request))) { line.append(it) }
            line.toString().trim().take(PAPER_LENGTH / readings.size).takeUnless { it.isEmpty() || it.startsWith("None", ignoreCase = true) }
        }
        val text = sayIn(foreign, request, Prompt(id, system, emptyList(), foundMessage(helpful, request)), page)
        return Outcome.Answered(text)
    }

    /** The request in the owner's own words, with the language to answer in unless that is English. */
    private fun asOwnerSaid(request: String, foreign: Foreign?): String {
        val language = foreign?.language ?: guarded { languageAskedFor(request) } ?: return request
        return "${foreign?.said ?: request}\n${language.note()}"
    }

    /** Lets the model answer on the page that the owner sees, and returns all that is written there. */
    private suspend fun sayIn(foreign: Foreign?, request: String, prompt: Prompt, page: Page, begun: Writing? = null): String {
        val shown = foreign?.page ?: page
        foreign?.answered = true
        say(prompt, shown, request.takeIf { foreign == null && !asksForWords(it) }) { take -> write(prompt, begun = begun, take = take) }
        return shown.text
    }

    /** Shows and speaks what the model answers. When that is to a [request] in English, he only says who he is if he was asked. */
    private suspend fun say(prompt: Prompt, page: Page, request: String?, written: suspend ((String) -> Unit) -> Unit) {
        val before = page.text.length
        var moved = false
        var wrote = false
        fun show(text: String) {
            // Leading blank space would show as an empty reply.
            val visible = if (page.text.length == before) text.trimStart() else text
            if (visible.isNotEmpty()) page.show(visible)
        }
        val plain = request?.let { Introductions(name(), ownerNames(prompt.system), it, ::show) }
        val directions = StageDirections({ text ->
            if (text.isNotBlank()) wrote = true
            if (plain != null) plain.add(text) else show(text)
        }) { move ->
            moved = true
            page.move(listOf(move), page.text.length)
        }
        written(directions::add)
        directions.finish()
        plain?.finish()
        if (moved && page.text.drop(before).isBlank()) page.show("Like this.")
        // He said who he is, and nothing else.
        if (wrote && page.text.drop(before).isBlank()) page.show("I’m here. What can I do for you?")
        if (page.text.drop(before).isBlank()) throw PartFailure("I couldn’t come up with an answer. Try asking again.")
    }

    // ---- What he looks like ----

    /** What he can become when the owner says [words]: something that he has a model of, or a solid picture that needs no language model. */
    private fun formed(words: String, near: Boolean): Found? {
        formNamed(words, near)?.let { return it }
        val solid = "draw $words in 3D"
        if (!near || wantsFlat(solid)) return null
        val picture = (exactPicture(solid) ?: readyPicture(solid) ?: readyPicture("draw $words"))?.let(::readPicture)?.takeIf { it.turns } ?: return null
        return Found(Form(words) { checkNotNull(picture.dots(it)) }, null)
    }

    /** @param shown The owner asked to see it, not for him to be it. */
    private fun become(found: Found, page: Page, shown: Boolean = false): Outcome {
        page.form(found.form)
        val name = found.form.name
        page.show(if (found.instead != null) "I haven’t got ${found.instead} in me yet, so here’s $name, the nearest I can do." else if (shown) "Here’s $name, made of me." else "Here I am as $name.")
        return Outcome.Succeeded(page.text)
    }

    /** He becomes something that the language model has to draw first. */
    private suspend fun imagine(id: Long, request: String, thing: String, page: Page): Outcome {
        page.show("Give me a moment to look up what $thing looks like.")
        val about = looks(thing, page)
        val sources = about.map { it.source }
        // A guess is no use to somebody who wants to see the real thing.
        if (about.isEmpty()) {
            page.show(" I couldn’t find anything about it, so I won’t make it up. " + if (knowledge == null) "Try something else." else "With web search on and a connection I can look further, or call it by another name.")
            return Outcome.Answered(page.text)
        }
        guarded { about.firstNotNullOfOrNull { kindOf(it.text) } }?.let { kind ->
            page.form(kind.form)
            page.show(" ${thing.replaceFirstChar(Char::uppercase)} is a kind of ${kind.form.name.substringAfter(' ')}, so here’s ${kind.form.name}. I have no model of the exact one.")
            return Outcome.Answered(page.text, sources)
        }
        var drawn: Picture? = null
        val words = StringBuilder()
        val quiet = Page({ words.append(it) }, { words }, { drawn = it }, page.reading, { _, _ -> }, null, {}, { _, _ -> }, page.searching)
        val picture = (draw(id, request, Wish.New, emptyList(), null, null, quiet, about = about) as? Outcome.Answered)?.picture?.let(::readPicture)
        if (picture == null) {
            page.show(" I read about it, but I can’t build that one. Try something else.")
            return Outcome.Answered(page.text, sources)
        }
        if (picture.turns) {
            page.form(Form(thing) { checkNotNull(picture.dots(it)) })
            page.show(" I built this from what I read, so it’s only roughly right.")
            return Outcome.Answered(page.text, sources)
        }
        page.draw(picture)
        page.show(" Here it is, drawn from what I read.")
        return Outcome.Answered(page.text, sources, picture.source)
    }

    /** What is known about [thing]: first what is on the phone, and then what the web says, if the owner lets him ask it. */
    private suspend fun looks(thing: String, page: Page): List<Passage> {
        val bare = thing.replace(Regex("^(?:an?|the) "), "")
        for (question in listOf("What is $thing?", "Search the web for $bare")) {
            val found = ignoringFailure { lookUp(question, page) }.orEmpty().filter { mentions(it, bare) }
            if (found.isNotEmpty()) return found.take(2).map { it.copy(text = it.text.take(900)) }
        }
        return emptyList()
    }

    /** The language model puts a wish for another look into lines that can be drawn. Null when it was about something else after all. */
    private suspend fun dressUp(looks: Looks, id: Long, request: String, page: Page): Outcome? {
        val examples = looks.samples(name()).mapIndexed { i, (asked, lines) -> Exchange(-300L - i, asked, lines) }
        val lines = StringBuilder()
        within(limits.loadMs) { brain.awaitReady() }
        write(Prompt(id, looks.writing(name()), examples, request, aside = true)) { lines.append(it) }
        val answer = looks.take(lines.toString(), request, name()) ?: looks.unable()
        if (page.being != null) page.form(null)
        page.show(answer)
        return Outcome.Succeeded(answer)
    }

    // ---- Images ----

    /** Makes the image that [wish] is about. Null when it can't be made here, and a drawing made of lines will do. */
    private suspend fun paint(id: Long, request: String, wish: ImageWish, painter: Painter, last: Exchange?, showing: String?, page: Page): Outcome? {
        fun say(answer: String): Outcome {
            page.show(answer)
            return Outcome.Answered(page.text)
        }
        painter.unable()?.let { why -> return if (wish is ImageWish.New && !wish.sure || guarded { pictureWish(request) } != null) null else say(why) }
        val before = paintedFrom(showing)
        val seed = seedOf(paintingIn(showing)).takeIf { wish is ImageWish.Change } ?: Random.nextLong(1, Long.MAX_VALUE)
        if (wish is ImageWish.New && wish.of.isEmpty()) return say(WHAT_TO_SHOW)
        if (indecent(request)) return say(DECENT)
        if (page.being != null) page.form(null)
        page.show("Give me a moment to paint that.")
        val description = when (wish) {
            is ImageWish.New -> asHimself(wish.of, name())
            ImageWish.Again -> before.orEmpty()
            is ImageWish.Change -> inOneLine(changePrompt(id, before.orEmpty(), wish.words)) ?: "$before, ${wish.words}"
            is ImageWish.FromChat -> last?.let { inOneLine(topicPrompt(id, wish.words, it)) } ?: return say(" $WHAT_TO_SHOW")
        }
        if (indecent(description)) return say(" $DECENT")
        if (ofTheOwner(description)) return say(" But I don’t know what you look like, so it would be somebody else. Describe who you want to see, and I’ll paint that.")
        val name = paintingName(seed)
        val picture = painting(name, description)
        within(limits.paintMs) { painter.paint(name, description, seed) { readPicture(picture)?.let(page.draw) } }
        page.show(" Here it is.")
        return Outcome.Answered(page.text, picture = picture)
    }

    /** Makes the film that [wish] is about. Null when it can't be made here, and a drawing that moves will do. */
    private suspend fun film(id: Long, request: String, wish: FilmWish, filmer: Filmer, history: List<Exchange>, showing: String?, page: Page, foreign: Foreign?): Outcome? {
        val last = history.lastOrNull()
        fun say(answer: String): Outcome {
            page.show(answer)
            return Outcome.Answered(page.text)
        }
        filmer.resting?.let { why -> return if (wish is FilmWish.New && !wish.sure) null else say(why) }
        if (wish is FilmWish.Drawn || !wish.isNew && drawnIn(showing) != null) return filmDrawing(id, request, wish, filmer, history, showing, page, foreign)
        if (wish is FilmWish.Spoken || !wish.isNew && spokenIn(showing) != null) return filmSpeech(id, wish, filmer, last, showing, page, foreign)
        filmer.unable()?.let { why -> return if (wish is FilmWish.New && !wish.sure) null else say(why) }
        if (wish is FilmWish.New && wish.of.isEmpty()) return say(WHAT_TO_FILM)
        val (before, wasTold) = filmedFrom(showing) ?: (paintedFrom(showing).orEmpty() to false)
        val asked = when (wish) {
            is FilmWish.New -> wish.of
            is FilmWish.FromChat -> wish.words
            is FilmWish.Change -> wish.words
            else -> before
        }
        if (indecent(asked)) return say(NO_SUCH_FILM)
        if (page.being != null) page.form(null)
        page.show("Give me a few minutes to film that. You can use other apps until then.")
        val description = when (wish) {
            is FilmWish.New -> asHimself(wish.of, name())
            is FilmWish.FromChat -> last?.let { inOneLine(topicPrompt(id, wish.words, it)) } ?: return say(" $WHAT_TO_FILM")
            is FilmWish.Change -> inOneLine(changePrompt(id, before, wish.words)) ?: "$before, ${wish.words}"
            else -> before
        }
        if (ofTheOwner(description)) return say(" But I don’t know what you look like, so it would be somebody else. Describe who you want to see, and I’ll film that.")
        val seed = seedOf(madeIn(showing)).takeUnless { wish is FilmWish.New || wish is FilmWish.FromChat || wish == FilmWish.Again } ?: Random.nextLong(1, Long.MAX_VALUE)
        val told = if (wish is FilmWish.New) wish.told else wasTold
        val seconds = when (wish) {
            is FilmWish.New -> wish.seconds
            is FilmWish.FromChat -> wish.seconds
            is FilmWish.Lasting -> wish.seconds
            else -> null
        }
        val script = when {
            wish == FilmWish.Alive -> Script.of(description, seed)
            // Without a story it is still a film of what was asked for.
            told -> story(id, description, seconds, seed) ?: Script.of(description, seed, seconds)
            else -> Script.of(description, seed, seconds)
        }
        if (indecent(description) || script.shots.any { indecent("${it.see} ${it.say}") }) return say(" $NO_SUCH_FILM")
        val name = paintingName(seed)
        within(limits.filmMs) {
            filmer.film(name, script) { place ->
                val far = if (place == null) "Putting it together" else if (script.shots.size == 1) "Filming" else "Scene $place of ${script.shots.size}"
                readPicture(film(name, description, script.told, far))?.let(page.draw)
            }
        }
        page.show(" Here it is.")
        return Outcome.Answered(page.text, picture = film(name, description, script.told))
    }

    /** Makes a film of a drawing, which is drawn first unless it is on the screen already. */
    private suspend fun filmDrawing(id: Long, request: String, wish: FilmWish, filmer: Filmer, history: List<Exchange>, showing: String?, page: Page, foreign: Foreign?): Outcome {
        val old = drawnIn(showing) ?: showing
        val of = (wish as? FilmWish.Drawn)?.of
        val drawn = when {
            of != null -> "${if (explains(of)) "show me" else "draw"} $of".let { asked ->
                guarded { exactPicture(asked) ?: readyPicture(asked) }?.let { drawExactly(it, asked, page) } ?: draw(id, asked, Wish.New, history, null, null, page, foreign)
            }
            wish is FilmWish.Change && old != null -> guarded { exactChange(wish.words, old) }?.let { drawExactly(it, wish.words, page) } ?: draw(id, wish.words, Wish.Change, history, old, null, page, foreign)
            else -> Outcome.Answered(page.text, picture = old)
        }
        val source = (drawn as? Outcome.Answered)?.picture ?: return drawn
        val picture = readPicture(source) ?: return drawn
        val said = saidIn(source).ifEmpty { null }
        val told = if (said != null && foreign != null) ignoringFailure { translator.into(foreign.language, said) } ?: said else said
        val seconds = when (wish) {
            is FilmWish.Drawn -> wish.seconds
            is FilmWish.Lasting -> wish.seconds
            else -> null
        }
        page.show("${if (page.text.isEmpty()) "" else " "}Give me a moment to film it.")
        val name = paintingName(Random.nextLong(1, Long.MAX_VALUE))
        val about = of ?: picture.title.ifEmpty { request }
        val title = picture.title.ifEmpty { about }
        within(limits.filmMs) {
            filmer.film(name, Drawn(picture, told, seconds)) { percent -> readPicture(filmOfDrawing(name, source, about, "Filming, $percent %"))?.let(page.draw) }
        }
        page.show(" Here it is.")
        return Outcome.Answered(page.text, drawn.sources, filmOfDrawing(name, source, about, title))
    }

    /** Makes a film in which one of the characters says something, or all of them say again what they argued about. */
    private suspend fun filmSpeech(id: Long, wish: FilmWish, filmer: Filmer, last: Exchange?, showing: String?, page: Page, foreign: Foreign?): Outcome {
        fun say(answer: String): Outcome {
            page.show(answer)
            return Outcome.Answered(page.text)
        }
        val asked = wish as? FilmWish.Spoken
        val before = spokenIn(showing).orEmpty()
        val who = asked?.who ?: before.firstOrNull()?.who?.takeIf { asked == null } ?: name()
        val about = asked?.let { it.about.ifEmpty { it.words.orEmpty() } } ?: filmedFrom(showing)?.first.orEmpty()
        val change = (wish as? FilmWish.Change)?.words
        if (indecent("$about $change")) return say(NO_SUCH_FILM)
        val seconds = asked?.seconds ?: (wish as? FilmWish.Lasting)?.seconds
        if (page.being != null) page.form(null)
        page.show("Give me a moment to film that.")
        val speeches = when {
            asked?.debate == true -> speeches(last?.reply.orEmpty())
            asked?.words != null -> listOf(Speech(who, asked.words))
            // What was said by several, or word for word, isn't made up anew.
            asked == null && change == null && (before.size > 1 || before.singleOrNull()?.text == about) -> before
            else -> {
                within(limits.loadMs) { brain.awaitReady() }
                val written = StringBuilder()
                write(speechPrompt(id, who, about, seconds, before.joinToString(" ") { it.text }.takeIf { asked == null }, change)) { written.append(it) }
                listOf(Speech(who, written.toString()))
            }
        }.mapNotNull { speech -> speechIn(speech.text, seconds)?.let { Speech(speech.who, it) } }
        if (speeches.isEmpty()) return say(" But I couldn’t think of anything to say. Tell me what you want to hear.")
        if (speeches.any { indecent(it.text) }) return say(" $NO_SUCH_FILM")
        // The model has written it in English, which not everybody who asks for it speaks.
        val said = if (foreign == null) speeches else speeches.map { speech -> ignoringFailure { translator.into(foreign.language, speech.text) }?.let { Speech(speech.who, it) } ?: speech }
        val name = paintingName(Random.nextLong(1, Long.MAX_VALUE))
        val filmed = within(limits.filmMs) {
            filmer.film(name, said) { percent -> readPicture(filmOfSpeech(name, said, about, "Filming, $percent %"))?.let(page.draw) }
        }
        if (!filmed) return say(" But there is no voice on this phone that I can use for it. You can download mine in Settings, under Voice.")
        page.show(" Here it is.")
        val title = said.map { it.who }.distinct().let { all -> if (all.size > 1) "The debate" else "${all.single()}: ${said.first().text}".let { if (it.length > 60) it.take(59).substringBeforeLast(' ') + "…" else it } }
        return Outcome.Answered(page.text, picture = filmOfSpeech(name, said, about, title))
    }

    /** The story of a film about [description], or null when the language model can't write one. */
    private suspend fun story(id: Long, description: String, seconds: Int?, seed: Long): Script? = ignoringFailure {
        within(limits.loadMs) { brain.awaitReady() }
        val lines = StringBuilder()
        write(scriptPrompt(id, description, seconds)) { lines.append(it) }
        Script.from(lines.toString(), seed)
    }

    /** What the language model answers to [prompt], or null when it can't. */
    private suspend fun inOneLine(prompt: Prompt): String? = ignoringFailure {
        within(limits.loadMs) { brain.awaitReady() }
        val line = StringBuilder()
        write(prompt, { describedIn(line.toString().substringBeforeLast('\n', "")) != null }) { line.append(it) }
        describedIn(line.toString())
    }

    // ---- What the owner attached ----

    /** The [parts] of a file that a request is about. */
    private class Extract(val paper: Attached.Paper, val parts: List<Piece>)

    private suspend fun look(id: Long, request: String, history: List<Exchange>, photo: Attached.Photo, page: Page, foreign: Foreign?): Outcome {
        within(limits.loadMs) { brain.awaitReady() }
        val system = systemText(today(), profile(), name())
        val text = sayIn(foreign, request, Prompt(id, system, recent(history.asHis(system), SHORT_HISTORY), asOwnerSaid(request, foreign), photo = photo.bytes), page)
        return Outcome.Answered(text, listOf(Source(photo.name, "your photo")))
    }

    private suspend fun read(id: Long, request: String, history: List<Exchange>, extract: Extract, page: Page, foreign: Foreign?): Outcome {
        val paper = extract.paper
        val system = systemText(today(), profile(), name())
        within(limits.loadMs) { brain.awaitReady() }
        val (readings, all) = if (wantsAll(request)) paper.readings() else emptyList<Piece>() to 0
        if (readings.size < 2) {
            val parts = readings.ifEmpty { extract.parts }
            val text = sayIn(foreign, request, Prompt(id, system, recent(history.asHis(system), SHORT_HISTORY), paperMessage(paper.name, parts, asOwnerSaid(request, foreign))), page)
            return Outcome.Answered(text, listOf(paper.source(parts)))
        }
        // More than a model can take in at once, so it makes notes on one part after another and answers from those.
        val notes = readings.mapIndexed { index, part ->
            page.reading(index + 1, readings.size)
            val note = StringBuilder()
            write(Prompt(id, system, emptyList(), paperMessage(paper.name, listOf(part), "In two short sentences, what are the main points of this part?"))) { note.append(it) }
            Piece(note.toString().trim().take(PAPER_LENGTH / readings.size), part.page)
        }
        val text = sayIn(foreign, request, Prompt(id, system, emptyList(), paperMessage("${paper.name}, notes on its parts", notes, asOwnerSaid(request, foreign))), page)
        if (all > readings.size) {
            val note = "It’s a long file, so I read ${readings.size} parts of $all, spread from start to end."
            (foreign?.page ?: page).show(" " + (foreign?.let { ignoringFailure { translator.into(it.language, note) } } ?: note))
        }
        return Outcome.Answered((foreign?.page ?: page).text.ifEmpty { text }, listOf(paper.source(readings)))
    }

    private suspend fun lookUp(request: String, page: Page): List<Passage> {
        val knowledge = knowledge ?: return emptyList()
        return coroutineScope {
            var shown = false
            val tell = launch {
                delay(limits.searchShownMs)
                shown = true
                page.searching(true)
            }
            try {
                within(limits.lookUpMs) { knowledge.lookUp(request) }
            } finally {
                tell.cancel()
                if (shown) page.searching(false)
            }
        }
    }

    // ---- Pictures ----

    /** Null if reading the words of a request goes wrong in any way, so that the model still answers it. */
    private fun <T> guarded(read: () -> T?): T? = try {
        read()
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        // A class whose patterns this phone rejects.
        null
    } catch (_: StackOverflowError) {
        null
    }

    /**
     * A model can't do anything in an ordinary reply, but sometimes says that it has. Then a picture is drawn after all,
     * and for anything else the app says that it hasn't happened and offers to do it.
     */
    private suspend fun keepPromise(id: Long, request: String, said: Outcome, history: List<Exchange>, page: Page): Outcome {
        if (said !is Outcome.Answered) return said
        val promised = guarded { promisedPicture(said.text, request, history.map { it.request to it.reply }) }
        if (promised == null) {
            val correction = guarded { correction(said.text, request, ZonedDateTime.now()) ?: lookCorrection(said.text)?.takeIf { looks != null && looks.of(name()).plain && page.being == null && !asksForWords(request) } }?.takeIf { said.sources.isEmpty() } ?: return said
            page.show("\n\n$correction")
            return Outcome.Answered(page.text)
        }
        val exact = guarded { (exactPicture(promised) ?: readyPicture(promised))?.let { readPicture(it) } }
        if (exact != null) {
            page.draw(exact)
            return Outcome.Answered(said.text, said.sources, exact.source)
        }
        val drawn = draw(id, promised, Wish.New, history, null, null, page) as? Outcome.Answered ?: return said
        return Outcome.Answered(drawn.text, said.sources, drawn.picture)
    }

    private fun drawExactly(source: String, request: String, page: Page): Outcome? {
        val reader = reader(null)
        reader.add(source)
        reader.finish()
        val picture = reader.picture?.takeIf { reader.problems.isEmpty() } ?: return null
        page.draw(picture)
        page.show(reader.say.forPicture(request))
        return Outcome.Answered(page.text, picture = picture.source)
    }

    private suspend fun draw(id: Long, request: String, wish: Wish, history: List<Exchange>, showing: String?, paper: Extract?, page: Page, foreign: Foreign? = null, about: List<Passage>? = null): Outcome {
        val change = showing.takeIf { wish == Wish.Change }
        val (memories, passages) = coroutineScope {
            val memories = async { if (change == null) recall(request).take(3) else emptyList() }
            val passages = async {
                if (about != null) about.map { it.copy(text = it.text.take(600)) }
                else if (change == null && paper != null) paper.parts.take(3).map { Passage(it.text, paper.paper.source(listOf(it))) }
                else if (change != null || !needsFacts(request)) emptyList()
                else ignoringFailure { lookUp(request, page) }.orEmpty().take(2).map { it.copy(text = it.text.take(600)) }
            }
            memories.await() to passages.await()
        }
        within(limits.loadMs) { brain.awaitReady() }
        val sure = standsOut(request)
        val notes = brain.whatMatters(request, memories, limits.judgeMs, { it.id == sure }) { it.text }.map { "- ${toldToOwner(it.text)}" } + listOfNotNull(passages.takeIf { it.isNotEmpty() }?.asReference())

        var prompt = picturePrompt(id, request, history.lastOrNull().takeIf { wish != Wish.New }, change, notes.joinToString("\n"))
        repeat(2) {
            val reader = reader(change)
            if (change == null && wantsFlat(request)) reader.add("flat\n")
            val reply = StringBuilder()
            val speaking = page.text.isEmpty()
            fun read(more: Boolean) {
                // The second try would only say the same thing again.
                if (speaking) reader.say.trimEnd('*', '_', ' ').forPicture(request).let { if (it.startsWith(page.text)) page.show(it.substring(page.text.length)) }
                if (more) reader.picture?.let(page.draw)
            }
            write(prompt) { text ->
                reply.append(text)
                if (reader.add(text)) read('\n' in text)
            }
            reader.finish()
            read(true)
            val picture = reader.picture?.let { drawn ->
                val source = settled(drawn.source, change, request)
                if (source == drawn.source) drawn else readPicture(source)?.also(page.draw) ?: drawn
            }
            if (picture != null && (change == null || !drawsTheSame(picture.source, change))) {
                if (page.text.isBlank()) page.show(if (picture.title.isBlank()) "Here it is." else "Here it is: ${picture.title.trimEnd('.')}.")
                val told = (history.takeLast(3).map { it.request } + request + passages.map { it.text } + memories.map { it.text }).joinToString("\n")
                if (change == null && figuresFromMemory(picture.source, told)) page.show(" The figures are from memory, so check any that matter.")
                return Outcome.Answered(page.text, passages.map { it.source }, picture.source)
            }
            prompt = prompt.again(reply.toString(), if (picture == null) reader.problems else listOf("Nothing changed. Make the change that was asked for."))
        }
        if (change != null) {
            page.show(if (page.text.isBlank()) "I couldn’t work out that change, so the picture is as it was." else "\n\nThe picture didn’t change, though. Try saying it another way.")
            return Outcome.Answered(page.text, picture = change)
        }
        if (page.text.isNotBlank()) {
            page.show("\n\nI couldn’t draw it, though.")
            return Outcome.Answered(page.text, passages.map { it.source })
        }
        page.show("I couldn’t draw that, so here it is in words. ")
        return reply(id, request, history, page, foreign, couldNotDraw = true)
    }

    /** Has the model write, and tells [too] what it writes. */
    private fun startWriting(prompt: Prompt, too: Channel<String>? = null): Writing {
        val pieces = Channel<String>(Channel.UNLIMITED)
        return Writing(prompt, pieces, background.launch {
            try {
                brain.reply(prompt).collect {
                    pieces.send(it)
                    too?.send(it)
                }
                pieces.close()
                too?.close()
            } catch (failure: Exception) {
                pieces.close(failure)
                too?.close(failure)
            }
        })
    }

    /** Hands over each piece that the model writes, until there is [enough]. Throws when it fails or goes quiet. */
    private suspend fun write(prompt: Prompt, enough: () -> Boolean = { false }, begun: Writing? = null, take: (String) -> Unit) {
        // The model does one thing after another, and this is what the owner waits for.
        if (begun == null) expectNothing()
        val writing = begun ?: startWriting(prompt)
        val pieces = writing.pieces
        var started = false
        try {
            val finished = withTimeoutOrNull(limits.replyMs) {
                while (!enough()) {
                    val patience = if (started) limits.betweenWordsMs else limits.firstWordMs
                    val piece = withTimeoutOrNull(patience) { pieces.receiveCatching() } ?: throw TimeoutException()
                    piece.exceptionOrNull()?.let { throw it.asPartFailure() }
                    var text = piece.getOrNull() ?: break
                    // What is there already comes as one, so that the voice finds the sentences that it has tried.
                    if (!started && begun != null) while (true) text += pieces.tryReceive().getOrNull() ?: break
                    if (text.isNotBlank()) started = true
                    take(text)
                }
                true
            }
            if (finished == null) throw TimeoutException()
        } finally {
            writing.job.cancel()
        }
    }

    private suspend fun profile(): String =
        memory?.let { ignoringFailure { within(limits.recallMs) { it.profile() } } }.orEmpty()

    private suspend fun recall(request: String, wide: Boolean = false): List<Memory> =
        memory?.let { ignoringFailure { within(limits.recallMs) { it.recall(request, wide) } } }.orEmpty()

    private suspend fun standsOut(request: String): String? = memory?.let { ignoringFailure { it.standsOut(request) } }

    /** The owner's notes that belong to [request] or to the [memories] found for it. */
    private suspend fun linked(request: String, memories: List<Memory>, wide: Boolean = false): List<Note> =
        notes?.let { ignoringFailure { within(limits.recallMs) { it.recall(request, memories, wide) } } }.orEmpty()

    private suspend fun <T> ignoringFailure(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun <T> within(limitMs: Long, block: suspend () -> T): T {
        val part = background.async { block() }
        try {
            return (withTimeoutOrNull(limitMs) { Slot(part.await()) } ?: throw TimeoutException()).value
        } catch (cancelled: CancellationException) {
            // A part that cancels itself has failed. Only the owner or the app can cancel the request.
            currentCoroutineContext().ensureActive()
            throw cancelled.asPartFailure()
        } finally {
            part.cancel()
        }
    }
}

private fun Throwable.asPartFailure() =
    this as? PartFailure ?: PartFailure("Something went wrong, so I couldn’t finish that.", this)

private fun CharSequence.endingWith(note: String) = if (isBlank()) note else "${trimEnd()}\n\n$note"

private fun Exception.toOutcome(visible: CharSequence): Outcome = when (this) {
    is TimeoutException -> Outcome.TimedOut(
        visible.endingWith(if (visible.isBlank()) "That took too long, so I stopped. Try again." else "I ran out of time there.")
    )
    else -> Outcome.Failed(visible.endingWith(asPartFailure().message.orEmpty()))
}
