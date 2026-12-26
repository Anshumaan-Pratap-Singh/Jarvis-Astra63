package dev.jarvis.astra63.core.mail

import dev.jarvis.astra63.core.actions.Spoken
import dev.jarvis.astra63.core.actions.plain
import dev.jarvis.astra63.core.diary.timed
import java.time.ZonedDateTime

/** What the owner wants from the emails. When it isn't [sure], it is only about them when they know the answer. */
internal sealed interface Asking {
    val sure: Boolean

    /** Who wrote about what. [asked] is said when nothing is there, such as "from Sam". */
    data class List(val search: Search, val asked: String = "", override val sure: Boolean = true) : Asking

    /** What one says: the newest that fits, or the one at [place] in the list that was just given. */
    data class Read(val search: Search, val place: Int = 0, val asked: String = "", val fromList: Boolean = false, override val sure: Boolean = true) : Asking

    /** For the language model to sum up. */
    data class Sum(val search: Search, override val sure: Boolean = true) : Asking

    /** Whether Jarvis can read them. */
    data object Access : Asking { override val sure = true }

    /** To send, answer, change or delete one. */
    data object Change : Asking { override val sure = true }
}

private const val MAIL = "(?:e mails?|emails?|inbox|gmail)"

/** "Do you have access to…", but not "can you read…", which asks for them. */
internal const val ACCESS = "(?:(?:hey |ok )?(?:jarvis|iris|plato|brahma) )?(?:(?:do|did|will) you (?:now |still )?(?:have|get|need) access to|have you (?:now )?(?:got )?access to|(?:can|could|are) you (?:now |able to |already )*(?:access|see|get into|connect to|connected to)|are you signed in to)"
private const val OWN = "(?:any |the |my |all |all my |some |of my |of the |a |an )*"
private const val KIND = "((?:new |unread |latest |newest |recent |last |most recent |important |today’s |todays )*)"
private const val THEIRS = "(?: (?:do i have|have i got|did i get|did i receive|are there|came in|have come in|came|in my (?:inbox|gmail|email)|waiting|for me|yet|recently|lately))*"
private const val ABOUT = "(?: (?:about|regarding|on|with the subject|mentioning|for|with) (.+?))?"
private const val PLACE = "(1th|second|3th|4th|5th|latest|last|newest|most recent|next|top)"

private fun Spoken.fits(pattern: String) = Regex(pattern).matchEntire(text)

/** The owner's own wording of the words that [text] says at [group]. */
private fun Spoken.own(match: MatchResult, group: Int): String? {
    val range = match.groups[group]?.range?.takeIf { !it.isEmpty() } ?: return null
    return slice(range).original().trim().removeSuffix("'s").removeSuffix("’s").takeIf { it.isNotBlank() }
}

/** Null when [ownerText] isn't about emails. [listed] means that some were listed just now, so "the second one" is one of them. */
internal fun mailAsked(ownerText: String, now: ZonedDateTime, listed: Boolean = false): Asking? {
    if (Spoken.of(ownerText).fits("$ACCESS (?:my |the )?(?:e mails?|emails?|inbox|gmail)(?: (?:account|inbox|now|yet))*") != null) return Asking.Access
    val said = Spoken.of(ownerText).plain()
    if (said.size == 0 || said.size > 24) return null
    if (said.fits("(?:send|send off|reply to|respond to|answer|delete|remove|archive|forward|move|mark|star|bin|trash|unsubscribe from|clear|empty|get rid of) (?:\\S+ ){0,5}?$MAIL\\b.*|" +
            "(?:send|shoot|drop) (?:\\S+ ){1,4}an? (?:e mail|email)\\b.*|(?:e mail|email) (?!from|about|address|me\\b|app|is|in|says?|client)\\S+ (?:\\S+ )*(?:that|saying|and (?:say|tell|ask)|to say)\\b.*") != null
    ) return Asking.Change
    if (listed) said.about()?.let { return it }
    val timed = said.timed(now)
    val time = timed.stretch
    fun search(kind: String, from: String? = null, words: String? = null) =
        Search(from, words, unread = "new " in kind || "unread" in kind, since = time?.from, until = time?.until)

    val rest = timed.rest
    fun named(from: String?, words: String?) = listOfNotNull(from?.let { "from $it" }, words?.let { "about $it" }, time?.name).joinToString("") { " $it" }

    rest.fits("(?:summari[sz]e|sum up|give me (?:a|the) summary of|go through|whats important in|is there anything important in|anything important in|any important|what do i need to know from) $OWN$KIND$MAIL$THEIRS(?: from (.+?))?$ABOUT")
        ?.let { return Asking.Sum(search(it.groupValues[1], rest.own(it, 2), rest.own(it, 3))) }

    // What one says
    rest.fits("(?:read|read me|read out|open|show me|whats in|what is in|what does|tell me about) $OWN(?:$PLACE )?(?:new |unread )?(?:e mail|email)(?: i got| i received)?(?: (?:from|by) (.+?))?(?: about (.+?))?(?: say| says)?")?.let {
        val from = rest.own(it, 2); val words = rest.own(it, 3)
        return Asking.Read(search("", from, words), placeOf(it.groupValues[1]), named(from, words))
    }
    rest.fits("what (?:did|does) (.+?) (?:say|write|want|mean|ask)(?: me)?(?: in| by| over) (?:his|her|their|the|that|an)?(?: last| latest)? ?(?:e mail|email)(?: about (.+))?")?.let {
        val from = rest.own(it, 1); val words = rest.own(it, 2)
        return Asking.Read(search("", from, words), asked = named(from, words))
    }
    // Which there are
    rest.fits("(?:search|look in|look through|check) $OWN$MAIL (?:for|about) (?:anything (?:from|about) )?(.+)")?.let {
        val words = rest.own(it, 1)
        return Asking.List(search("", words = words), named(null, words))
    }
    rest.fits("(?:(?:do i have|have i got|are there|is there|did i get|did i receive|have i received|has there been|any|got|check|check for|check if i have|show|show me|list|read|read me|read out|tell me|tell me about|find|find me|search for|look for|get|get me|whats|what|which|what is|what are|how many|when did i get|anything|is there anything|anything new|whats new) )?" +
        "(?:in |to )?$OWN$KIND$MAIL$THEIRS(?: (?:from|by) (.+?))?$ABOUT$THEIRS")?.let {
        val from = rest.own(it, 2); val words = rest.own(it, 3)
        val kind = it.groupValues[1]
        val asks = Regex("(?:do i have|have i got|are there|is there|any|got|check|whats new|anything|how many)\\b.*").matches(rest.text)
        // "Email" alone, or "what is email", asks for nothing.
        if (rest.size < 2 || Regex("(?:what is|whats|tell me about|what are|what|the|an?) (?:an? |the )?(?:e mails?|emails?|gmail)").matches(rest.text) && time == null) return null
        return Asking.List(search(kind + if (asks && from == null && words == null && time == null) "unread" else "", from, words), named(from, words))
    }
    rest.fits("(?:did|has|have) (.+?) (?:replied|reply|respond|responded|written|write|got back|get back|answered|answer)(?: (?:me|back|to me|yet|to my (?:e mail|email|message)))*")?.let {
        val from = rest.own(it, 1)?.takeIf { name -> name.split(' ').size <= 3 && name.lowercase() !in setOf("i", "you", "we", "it", "they", "he", "she") } ?: return null
        return Asking.List(search("", from), named(from, null), sure = "email" in rest.text || "e mail" in rest.text)
    }
    rest.fits("(?:did|has|have) (.+?) (?:e mailed|emailed|e mail|email)(?: (?:me|back|to me|yet|anything|about (.+)))*")?.let {
        val from = rest.own(it, 1); val words = rest.own(it, 2)
        return Asking.List(search("", from, words), named(from, words))
    }
    return null
}

// Numbers have become digits here, so "the second one" is "the second 1".

/** Right after a list: "read the second one", "the one from Sam". */
private fun Spoken.about(): Asking? {
    fits("(?:read|read me|read out|open|show me|tell me|whats|what is|what does)? ?(?:me )?(?:the )?$PLACE(?: 1| (?:e mail|email))?(?: say)?(?: out)?")
        ?.let { return Asking.Read(Search(), placeOf(it.groupValues[1]), fromList = true) }
    fits("(?:read|read me|open|read out|show me) (?:it|that|that 1|this 1|it to me|it out)")?.let { return Asking.Read(Search(), 0, fromList = true) }
    fits("(?:(?:read|read me|read out|open|show me|what does|whats in|what about) )?(?:the )?(?:1|e mail|email) (?:from|by) (.+?)(?: say| says)?")
        ?.let { return Asking.Read(Search(from = own(it, 1)), fromList = true) }
    fits("summari[sz]e (?:them|it|these|those|that)(?: for me)?|sum (?:them|it) up|whats important")?.let { return Asking.Sum(Search()) }
    return null
}

private fun placeOf(word: String) = when (word) {
    "second", "next" -> 1
    "3th" -> 2
    "4th" -> 3
    "5th" -> 4
    else -> 0
}
