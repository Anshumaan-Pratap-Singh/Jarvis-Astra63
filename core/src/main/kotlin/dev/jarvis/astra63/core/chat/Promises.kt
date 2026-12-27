package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.actions.Spoken
import dev.jarvis.astra63.core.actions.asksToUndo
import dev.jarvis.astra63.core.actions.isYes
import dev.jarvis.astra63.core.actions.plain
import dev.jarvis.astra63.core.actions.understand
import dev.jarvis.astra63.core.memory.MemoryCommand
import dev.jarvis.astra63.core.memory.mayBePersonal
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.notes.NoteCommand
import dev.jarvis.astra63.core.notes.noteCommand
import java.time.ZonedDateTime

// A model can only write. When it writes that it has set an alarm or will search the web, nothing has happened, so the app
// says so and asks. The owner's yes is what carries it out: a reply never acts by itself, because web pages shape replies.

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val BY_ME = """\bI(?:['’](?:ll|ve|m going to)| (?:will|have|am going to|shall))?(?: (?:now|just|also|already|gladly|happily|quickly|certainly|gone ahead and|go ahead and))* """
private const val REST = """([^.!?\n]*)"""

private val alerts = pattern("""$BY_ME(set|setting|start|started|create|created|make|made|add|added|schedule|scheduled|cancel|cancelled|delete|deleted) $REST""")
private val alertName = pattern("""\b(?:timer|alarm|reminder|countdown)s?\b""")
private val reminds = pattern("""$BY_ME(?:remind|reminded) you $REST""")
private val controls = pattern("""$BY_ME(turn|turned|switch|switched|open|opened|launch|launched|play|pause|paused|skip|skipped|resume|mute|muted|unmute) $REST""")
private val searches = pattern("""(?:$BY_ME|\blet me )(?:(?:quickly|just) )?(?:search(?:ed)?(?: the web| online| the internet)?|look(?:ed)?(?: that| this| it)? up|google|check(?:ed)? (?:the web|online|the internet|the latest|the news))\b""")
private val impossible = pattern(
    """$BY_ME(?:(?:send|sent|write|wrote) (?:(?:a|an|the|your|that|this) )?(?:\w+ )?(?:message|text|email|e-mail|whatsapp)|(?:email|emailed|text|texted|message|messaged|call|called|ring|phone|phoned) (?:your|him|her|them|(?-i:\p{Lu}\p{Ll}))""" +
        """|(?:book|booked|order|ordered|buy|bought|pay|paid) |(?:add|added|put|schedule|scheduled) [^.!?\n]*\b(?:calendar|diary)\b)""",
)
private val base = mapOf(
    "setting" to "set", "started" to "start", "created" to "create", "made" to "make", "added" to "add", "scheduled" to "schedule", "cancelled" to "cancel",
    "deleted" to "delete", "turned" to "turn", "switched" to "switch", "opened" to "open", "launched" to "launch", "paused" to "pause", "skipped" to "skip", "muted" to "mute",
)

private val restyled = pattern(
    """\bI(?:['’]ve| have|['’]m| am)(?: (?:now|just|also|already|gladly|happily|gone ahead and))* (?:changed|changing|turned|turning|switched|made|dyed|painted|updated|adjusted|transformed|recoloured|given) [^.!?\n]*\bmy (?:\w+ ){0,2}(?:dots|colou?rs?|appearance|look|hair|beard|skin|eyes?|face|fibres|particles|outfit|head)\b""" +
        """|\bmy (?:\w+ ){0,2}(?:dots|colou?rs?|appearance|look|hair|beard|skin|fibres|particles|outfit) (?:are|is|have|has)(?: all)? (?:now|been|turned|changed)\b|\bI(?:['’]m| am) now (?:wearing|sporting|dressed)\b""" +
        """|\bI(?:['’]ve| have)(?: (?:now|just|also|already|gladly|happily|successfully))* (?:changed|turned|transformed|morphed|shifted|shape-?shifted)(?: (?:myself|my \w+))? (?:into (?:a |an |the )?(?-i:\p{Lu}|face|likeness|form|appearance|look)|to (?:the )?(?:face|likeness|form|appearance|look)\b)""" +
        """|\bI(?:['’]ve| have)(?: (?:now|just))* (?:taken on|assumed|adopted|put on) (?:the |an? )?(?:\w+ )?(?:face|likeness|form|appearance|look|features)\b|\bI (?:now|do now) (?:look|appear) (?:just |exactly )?like\b|\bI(?:['’]m| am) now looking (?:just |exactly )?like\b|\bI(?:['’]m| am) now (?-i:\p{Lu}\p{Ll}+ \p{Lu}\p{Ll}+)""" +
        """|\bmy face (?:is|has)(?: now)? (?:changed|become|transformed|turned|that of|the face of)\b""",
)

/** The same for a [reply] that claims a new look, which a model can't give him. */
internal fun lookCorrection(reply: String): String? = if (restyled.containsMatchIn(reply)) "I got ahead of myself there, because I still look the same. Tell me what to change or who to look like, as in “make your dots purple” or “look like Einstein”." else null

private val keeps = pattern("""\bI(?:['’]ve| have)(?: (?:now|just|also|already|gladly|happily))* (?:noted\b|made a (?:mental )?note\b|(?:saved|stored|recorded|remembered|written|jotted|logged) (?:(?:it|that|this|your)\b|down\b))|(?:^|[.!?]\s+)(?:noted(?: down)?|duly noted)\b""")

private const val NOTES = """(?:notes|memories|memory|second brain)\b"""
private val sorts = pattern(
    """\bI(?:['’]ve| have)(?: (?:now|just|also|already|gladly|happily|successfully))* (?:auto-?)?(?:sorted|organi[sz]ed|categori[sz]ed|arranged|grouped|filed|tidied)\b[^.!?\n]*\b$NOTES""" +
        """|\b(?:completed|finished|full|final) (?:sort|sorting)\b[^.!?\n]*\b$NOTES|\byour (?:\w+ )?$NOTES (?:is|are|have been|has been)(?: (?:now|all))* (?:sorted|organi[sz]ed|categori[sz]ed|arranged|grouped)\b""",
)

private val aboutSorting = pattern("""\b(?:sort|sorting|sorted|unsorted|organi[sz]e|categori[sz]e|arrange)\b[\s\S]*(?:\b$NOTES|\bcategor|\btopics?\b)|\b$NOTES[\s\S]*\b(?:sort|sorted|unsorted|organi[sz]e|categori[sz]e|arrange)\b""")
private val howSorted = pattern(
    """\bI(?:['’]ve| have)(?: \w+){0,2} (?:sorted|organi[sz]ed|categori[sz]ed|arranged|grouped|filed|put|placed|moved)\b|\b(?:sorted|new|final) (?:order|list)\b|(?m:^)\W*(?:categor(?:y|ies)|(?:sub-?)?topic)\b[^\n]{0,40}:""",
)

/** What to add to a model's [reply] to [request] that claims more than words can do, or null when it claims nothing. */
internal fun correction(reply: String, request: String, now: ZonedDateTime): String? {
    val orders = listOfNotNull(
        reminds.find(reply)?.let { "remind you ${it.groupValues[1]}" },
        alerts.find(reply)?.takeIf { alertName.containsMatchIn(it.groupValues[2]) }?.let(::order),
        controls.find(reply)?.let(::order),
    ).map { it.trim().trimEnd(',') }
    orders.firstOrNull { understand(it.asOwner(), now) != null }?.let { return "That hasn’t happened yet. Shall I $it?" }
    if (searches.containsMatchIn(reply)) return "I haven’t looked yet. Shall I search the web for ${topic(request) ?: return null}?"
    // What says something about the owner may still be remembered once the chat is quiet.
    if (keeps.containsMatchIn(reply) && !mayBePersonal(request)) return "Nothing was saved, though. Say “note that” and what to keep if you want a note."
    if (sorts.containsMatchIn(reply) || aboutSorting.containsMatchIn(request) && howSorted.containsMatchIn(reply)) return "I haven’t moved any notes, though. Say “sort my notes”, and I’ll really do it."
    if (impossible.containsMatchIn(reply)) return "I can’t actually do that from here, so nothing has been sent, booked or changed."
    if (orders.isNotEmpty() && alertName.containsMatchIn(orders[0])) return "That hasn’t happened, though. Tell me the time, as in “set an alarm for 7 am”, and I’ll do it."
    return null
}

private fun order(match: MatchResult): String {
    val verb = match.groupValues[1].lowercase()
    return "${base[verb] ?: verb} ${match.groupValues[2]}"
}

private fun String.asOwner() = replace(pattern("""\byou\b"""), "me").replace(pattern("""\byour\b"""), "my").replace(pattern("""\byourself\b"""), "myself")

private fun topic(request: String) = request.trim().trimEnd('.', '?', '!').takeIf { it.split(' ').size in 2..25 }?.let { "“$it”" }

private val asked = pattern("""\b(?:shall I|should I|would you like me to|do you want me to|want me to) ([^?]+)\?\s*$""")
private val quoted = pattern("""^search the web for “(.+)”$""")
private val agreeing = pattern("""^\W*(?:(?:yes|yeah|yep|yup|sure|ok(?:ay)?|please|go (?:ahead|on|for it)|do (?:it|that|so)|absolutely|definitely|of course|sounds good|perfect|saraswati|jarvis|then|i(?:['’]m| am)(?: still)? waiting)\b\W*)+$""")

/** The command that a yes to the question at the end of [lastReply] stands for, in the owner's words, or null. */
internal fun agreedOrder(request: String, lastReply: String?, now: ZonedDateTime): String? {
    if (!agreeing.matches(request) && !Spoken.of(request).plain().isYes()) return null
    val order = asked.find(lastReply ?: return null)?.groupValues?.get(1)?.trim() ?: return null
    quoted.matchEntire(order)?.let { return "Search the web for ${it.groupValues[1]}" }
    return order.asOwner().takeIf { understand(it, now) != null }
}

/** What "undo that" means after [before] was asked, when that kept something in the memory or the notes, or null. */
internal fun undoing(request: String, before: String?): String? {
    if (before == null || !asksToUndo(request)) return null
    if (memoryCommand(before).let { it is MemoryCommand.Remember || it == MemoryCommand.RememberLast }) return "forget that"
    return "delete my last note".takeIf { noteCommand(before, loose = true).let { it is NoteCommand.Save || it == NoteCommand.SaveLast || it == NoteCommand.SaveReply } }
}
