package dev.jarvis.astra63.core.mail

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.actions.dayName
import dev.jarvis.astra63.core.actions.sentence
import dev.jarvis.astra63.core.actions.timeName
import java.time.Duration
import java.time.ZonedDateTime

/**
 * Answers questions about the owner's emails. Lists and texts come straight from the mailbox, so nothing in them is made
 * up. Only a summary is the language model's, which gets the emails as something to read.
 *
 * Keep one instance, or "read the second one" will not be understood.
 */
class MailAnswers(private val mailbox: Mailbox, private val clock: () -> ZonedDateTime = ZonedDateTime::now) : Actions {
    private class Shown(val letters: List<Letter>, val at: ZonedDateTime)

    @Volatile private var shown: Shown? = null

    private fun listed(now: ZonedDateTime) = shown?.takeIf { Duration.between(it.at, now) < REMEMBERED }?.letters

    override suspend fun handle(ownerText: String): Outcome? {
        val now = clock()
        val asking = mailAsked(ownerText, now, listed(now) != null) ?: return null
        if (asking == Asking.Change) return Outcome.Failed("I can read your emails, but I can’t send, change or delete any.")
        if (!mailbox.open) return if (asking.sure) Outcome.NeedsClarification("I can’t see your emails yet. Open Settings and choose Email to sign in.") else null
        if (asking == Asking.Access) return Outcome.Answered("Yes, I can read your Gmail, but I can’t send, change or delete anything. Ask me “any new emails?”, for example.", listOf(SOURCE))
        // The model sums up, from what [passages] gives it.
        if (asking is Asking.Sum) return null
        val text = try {
            when (asking) {
                is Asking.List -> list(asking, now)
                is Asking.Read -> read(asking, now)
                else -> null
            }
        } catch (failure: PartFailure) {
            if (asking.sure) throw failure
            null
        } ?: return null
        return Outcome.Answered(text, listOf(SOURCE))
    }

    /** Whether [passages] would ask Google for something. */
    fun asksFor(request: String): Boolean = mailbox.open && clock().let { now -> mailAsked(request, now, listed(now) != null) is Asking.Sum }

    /** The emails that a [request] wants to have summed up, or nothing. */
    suspend fun passages(request: String): List<Passage> {
        if (!mailbox.open) return emptyList()
        val now = clock()
        val asking = mailAsked(request, now, listed(now) != null) as? Asking.Sum ?: return emptyList()
        val before = listed(now)
        val plain = asking.search == Search()
        val letters = if (plain && before != null) before else {
            val wanted = if (plain) asking.search.copy(unread = true) else asking.search
            mailbox.find(wanted, SUMMED).letters.ifEmpty { if (plain) mailbox.find(Search(), SUMMED).letters else emptyList() }
        }
        if (letters.isEmpty()) return listOf(Passage("The owner has no such emails.", SOURCE))
        val some = letters.take(SUMMED)
        val room = PASSAGE / ((some.size + 1) / 2) - 90
        return some.map { letter ->
            val text = mailbox.read(letter).said()
            "${letter.name()} wrote ${sent(letter, now)}, “${letter.title()}”: ${text.shortened(room)}"
        }.chunked((some.size + 1) / 2).map { Passage(it.joinToString(" | "), SOURCE) }
    }

    private suspend fun list(asking: Asking.List, now: ZonedDateTime): String? {
        val found = mailbox.find(asking.search, SHOWN)
        val letters = found.letters
        val kind = if (asking.search.unread) "unread emails" else "emails"
        if (letters.isEmpty()) {
            if (!asking.sure) return null
            if (!asking.search.unread) return "I can’t find any emails${asking.asked}."
            val newest = mailbox.find(asking.search.copy(unread = false), 1).letters.firstOrNull()
            shown = newest?.let { Shown(listOf(it), now) }
            return "You have no unread emails${asking.asked}." + newest?.let { " The newest is from ${it.name()}, ${sent(it, now)}: ${it.title().ended()}" }.orEmpty()
        }
        shown = Shown(letters, now)
        letters.singleOrNull()?.takeIf { found.many == 1 }?.let { return "You have one ${kind.removeSuffix("s")}${asking.asked}, ${sent(it, now)}. ${it.name()}: ${it.title().ended()}" }
        val many = found.many?.toString() ?: "a lot of"
        val some = if (found.many == letters.size) "" else " The newest are:"
        val head = if (asking.search.from != null && !asking.search.unread) "I found $many emails${asking.asked}" else "You have $many $kind${asking.asked}"
        return head + (some.ifEmpty { ":" }.let { if (it == ":") it else ".$it" }) + "\n" + letters.joinToString("\n") { line(it, now, asking.search.from != null) }
    }

    private suspend fun read(asking: Asking.Read, now: ZonedDateTime): String? {
        val before = listed(now)
        val letter = if (asking.fromList && before != null) {
            val fitting = asking.search.from?.let { from -> before.filter { it.isFrom(from) } } ?: before
            fitting.getOrNull(asking.place) ?: return "There ${if (fitting.size == 1) "is only one" else "are only ${fitting.size}"}."
        } else {
            val found = mailbox.find(asking.search, asking.place + 1).letters
            found.getOrNull(asking.place) ?: return if (asking.sure) "I can’t find ${if (found.isEmpty()) "an email" else "another email"}${asking.asked}." else null
        }
        val text = mailbox.read(letter).said()
        val cut = text.shortened(READ)
        val more = if (cut.length < text.length) "\n\nThere’s more in it. I can summarise it if you ask." else ""
        shown = Shown(if (before != null && letter in before) before else listOf(letter), now)
        return "${letter.name()} wrote ${sent(letter, now)}: ${letter.title().ended()}\n\n${cut.ifEmpty { "It has no words that I can read." }}$more"
    }

    private fun line(letter: Letter, now: ZonedDateTime, same: Boolean) = if (same) "${sent(letter, now).sentence()}: ${letter.title()}" else "${letter.name()}: ${letter.title()}"

    private fun sent(letter: Letter, now: ZonedDateTime): String {
        val at = letter.at.withZoneSameInstant(now.zone)
        val day = at.toLocalDate()
        return if (day == now.toLocalDate()) "today at ${timeName(at.toLocalTime())}" else dayName(day, now.toLocalDate())
    }

    private companion object {
        val SOURCE = Source("Your emails", "read only")
        val REMEMBERED: Duration = Duration.ofMinutes(10)
        const val SHOWN = 5
        const val SUMMED = 4

        /** What fits into one passage for the model. */
        const val PASSAGE = 600

        /** Under a minute of speech. */
        const val READ = 800
    }
}

private val spaces = Regex("""\s+""")
private val address = Regex("""<[^>]*>""")
private val reply = Regex("""^(?:(?:re|fwd?|aw|wg|sv)\s*:\s*)+""", RegexOption.IGNORE_CASE)

/** "Sam Patel", from "Sam Patel <sam@example.com>". */
internal fun Letter.name(): String {
    val name = from.replace(address, "").replace("\"", "").replace(spaces, " ").trim()
    val text = name.ifEmpty { from.trim('<', '>', ' ').substringBefore('@') }.substringBefore('@')
    // "Patel, Sam" is how some offices write it.
    return Regex("""^([\p{L}'’-]+), ([\p{L}'’ -]+)$""").matchEntire(text)?.let { "${it.groupValues[2]} ${it.groupValues[1]}" } ?: text.take(60).ifEmpty { "Someone" }
}

private fun Letter.title() = subject.replace(reply, "").replace(spaces, " ").trim().trimEnd('.').let { if (it.length > 90) it.take(90).substringBeforeLast(' ') + "…" else it }.ifEmpty { "no subject" }

/** With a full stop, unless it ends with a mark of its own. */
private fun String.ended() = if (last().isLetterOrDigit()) "$this." else this

private fun Letter.isFrom(who: String) = who.lowercase().split(' ').all { it in from.lowercase() }

private val quoted = Regex("""(?m)^\s*(?:>.*|On .{5,200} wrote:\s*|-{2,} ?(?:Original Message|Forwarded message|Ursprüngliche Nachricht).*|_{10,}\s*|From: .+)$""")
private val signature = Regex("""(?m)^-- ?$""")
private val link = Regex("""(?i)[<\[(]?\b(?:https?://|www\.)\S+""")

/** What the sender wrote: no quoted emails, no signature and no links, with one empty line at most between paragraphs. */
internal fun Letter.said(): String {
    var said = text.replace("\r\n", "\n").replace('\r', '\n')
    listOfNotNull(quoted.find(said)?.range?.first, signature.find(said)?.range?.first).minOrNull()?.takeIf { said.take(it).isNotBlank() }?.let { said = said.take(it) }
    val seen = said.filter { it == '\n' || Character.getType(it) != Character.CONTROL.toInt() && Character.getType(it) != Character.FORMAT.toInt() && it != '\u034f' }
    return seen.replace(link, "").lines().map { it.replace(spaces, " ").trim() }.filterIndexed { i, line -> line.any(Char::isLetterOrDigit) || line.isEmpty() && i > 0 }
        .joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
}

/** Ends after a sentence if there is one, or else after a word. */
internal fun String.shortened(most: Int): String {
    if (length <= most) return this
    val part = take(most)
    val end = part.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'))
    return if (end > most / 2) part.take(end + 1).trimEnd() else part.substringBeforeLast(' ').trimEnd(',', ';', ' ') + "…"
}
