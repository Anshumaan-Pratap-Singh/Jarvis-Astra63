package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.actions.asksToUndo
import dev.jarvis.astra63.core.actions.dateAnswer
import dev.jarvis.astra63.core.actions.understand
import dev.jarvis.astra63.core.diary.diaryAsked
import dev.jarvis.astra63.core.films.filmWish
import dev.jarvis.astra63.core.hearing.soundsUnfinished
import dev.jarvis.astra63.core.images.imageWish
import dev.jarvis.astra63.core.language.languageAskedFor
import dev.jarvis.astra63.core.language.languageOf
import dev.jarvis.astra63.core.mail.mailAsked
import dev.jarvis.astra63.core.memory.asksWidely
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.notes.noteCommand
import dev.jarvis.astra63.core.speaking.moved
import dev.jarvis.astra63.core.sums.exactAnswer
import dev.jarvis.astra63.core.visual.agreedPicture
import dev.jarvis.astra63.core.visual.asksHimBack
import dev.jarvis.astra63.core.visual.likenessAskedFor
import dev.jarvis.astra63.core.visual.pictureWish
import dev.jarvis.astra63.core.visual.thingAskedFor
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel

/*
 * It takes a moment until Jarvis knows that the owner has finished and isn't only taking a breath. In that moment he
 * already thinks about what he has heard so far. If the owner goes on, he forgets it. Until the request is really there,
 * nothing of it can be seen or heard, nothing is remembered, and nobody on the internet is asked.
 */

/** What the language model has to know to answer one request. */
internal class Known(val profile: String, val memories: List<Memory>, val notes: List<Note>, val passages: List<Passage>)

/** A reply that a model writes, whether or not anybody reads it yet. */
internal class Writing(val prompt: Prompt, val pieces: Channel<String>, val job: Job)

/** The answer to what the owner has probably [asked] the character called [who], begun before it is certain. */
internal class Ahead(val id: Long, val asked: String, private val who: String) {
    lateinit var work: Job

    /** Null when it could not be begun. */
    val writing = CompletableDeferred<Writing?>()
    val found = CompletableDeferred<Known?>()

    fun fits(request: String, who: String) = this.who == who && sameWords(asked, request)

    /** Forgets all of it. */
    fun drop() {
        work.cancel()
        found.complete(null)
        // It can come to be at this very moment.
        if (!writing.complete(null)) @Suppress("OPT_IN_USAGE") writing.getCompleted()?.job?.cancel()
    }
}

/**
 * How long somebody who is writing [text] rests before Jarvis begins with the answer, in milliseconds. Null when it is better
 * to wait for more.
 *
 * @param freely Nothing is lost when they write on. Otherwise the model has to read the conversation again, which can take
 * longer than the head start would have saved.
 */
internal fun restBefore(text: String, freely: Boolean): Long? = when {
    text.trimEnd().last() in ".?!" -> 250
    soundsUnfinished(text) -> if (freely) 900 else null
    else -> if (freely) 600 else 900
}

private val notInWords = Regex("[^\\p{L}\\p{M}\\p{N}]+")

/** Whether the two only differ in their marks and capitals, which a quick hearing leaves out and a careful one puts in. */
internal fun sameWords(one: String, other: String) =
    one == other || one.replace(notInWords, " ").trim().equals(other.replace(notInWords, " ").trim(), ignoreCase = true)

/**
 * Whether the language model will probably be asked to answer [request] in words. Everything else is quick, or can't be
 * undone, and has to wait for the end of the sentence. A mistake here only costs time, because what was begun is only used
 * for the reply that would have come anyway.
 */
internal fun isTalk(request: String, history: List<Exchange>, now: ZonedDateTime = ZonedDateTime.now()): Boolean {
    val last = history.lastOrNull()?.reply
    return request.count { it == ' ' } > 0 && languageOf(request) == null && languageAskedFor(request) == null && !asksWidely(request) &&
        agreedOrder(request, last, now) == null && memoryCommand(request) == null && noteCommand(request, loose = true) == null &&
        understand(request, now) == null && !asksToUndo(request) && diaryAsked(request, now) == null && mailAsked(request, now) == null &&
        Debate.askedFor(request, last) == null && filmWish(request, null, last) == null && imageWish(request, null, last) == null &&
        thingAskedFor(request) == null && likenessAskedFor(request) == null && !asksHimBack(request) && moved(request) == null &&
        exactAnswer(request, last) == null && dateAnswer(request, now) == null && saidAgain(request, last) == null && pictureWish(request) == null && agreedPicture(request, history.map { it.request to it.reply }) == null
}
