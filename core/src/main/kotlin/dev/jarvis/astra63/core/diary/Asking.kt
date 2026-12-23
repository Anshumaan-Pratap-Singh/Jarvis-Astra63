package dev.jarvis.astra63.core.diary

import dev.jarvis.astra63.core.actions.Spoken
import dev.jarvis.astra63.core.actions.plain
import dev.jarvis.astra63.core.mail.ACCESS
import java.time.ZonedDateTime

/**
 * What the owner wants to know from the calendar.
 *
 * @property sure The words can't mean anything else, so an empty calendar is an answer too, and so is asking for the
 * permission. Otherwise it is only a question about the calendar when the calendar knows the answer.
 */
internal sealed interface Asking {
    val sure: Boolean

    /** What is on. No [time] means the days ahead. */
    data class List(val time: Stretch?, override val sure: Boolean = true) : Asking
    data class Free(val time: Stretch, override val sure: Boolean = true) : Asking

    /** The next thing, or the first one of [time]. */
    data class Next(val time: Stretch?, val where: Boolean, override val sure: Boolean = true) : Asking

    /** When or where the thing with these [words] is. */
    data class Find(val words: kotlin.collections.List<String>, val said: String, val time: Stretch?, val where: Boolean, val past: Boolean, override val sure: Boolean) : Asking

    /** Whether Jarvis can read it. */
    data object Access : Asking { override val sure = true }

    /** To add, move or cancel something. */
    data object Change : Asking { override val sure = true }
}

private const val CALENDAR = "(?:calendar|calender|schedule|diary|agenda|planner)"
private const val MINE = "(?:my |the |our )?"
private const val THING = "(?:events?|meetings?|appointments?|things?|plans?|engagements?|commitments?|bookings?)"

/** Words for what people put in calendars. A question about one of them is about the calendar even when nothing fits. */
private const val DATED = "(?:meetings?|appointments?|exams?|interviews?|lessons?|class|classes|lectures?|flights?|trains?|reservations?|bookings?|check up|checkup|viewing|rehearsals?|shifts?)"
private const val PLANNED = "(?: (?:on|planned|scheduled|booked|lined up|coming up|going on|happening|in|there|left|arranged))*"
private const val DAY = "(?:day|morning|afternoon|evening|night|week|weekend|month)"

private fun Spoken.fits(pattern: String) = Regex(pattern).matchEntire(text)

/** Null when [ownerText] isn't about the calendar. */
internal fun diaryAsked(ownerText: String, now: ZonedDateTime): Asking? {
    if (Spoken.of(ownerText).fits("$ACCESS $MINE$CALENDAR(?: (?:now|yet))?") != null) return Asking.Access
    val said = Spoken.of(ownerText).plain()
    if (said.size == 0 || said.size > 24) return null
    if (said.fits("(?:add|put|create|schedule|book|make|set up|enter|save|write|note|stick) .* (?:to|in|into|on) (?:my |the |our )$CALENDAR.*|" +
            "(?:schedule|set up|book|arrange|create|add) (?:an? |the |my )?(?:new )?(?:\\S+ ){0,3}(?:meeting|appointment|event)\\b.*|" +
            "(?:cancel|delete|remove|move|reschedule|change|postpone|push back|clear|edit) (?:my |the |our |that )(?:\\S+ ){0,6}(?:meetings?|appointments?|events?|calendar|schedule)\\b.*") != null
    ) return Asking.Change
    val timed = said.timed(now)
    return timed.on.asked(timed.stretch, now) ?: if (timed.on === timed.rest) null else timed.rest.asked(timed.stretch, now)
}

private fun Spoken.asked(time: Stretch?, now: ZonedDateTime): Asking? {
    fun whole(day: String?): Stretch? = time ?: day?.let { Spoken.of(if (it == "day") "today" else "this $it").timed(now).stretch }

    // What is on
    fits("(?:(?:whats|what is|what|what do i have|what have i got|what do we have|whats there|show|show me|read|read me|read out|tell me|check|list|look at|go through|give me|see|anything|is there anything|do i have anything|have i got anything) )?" +
        "(?:whats |what is )?(?:on |in |at |about |from )?(?:my|our|todays|the) $CALENDAR(?: (?:look like|looking like|looking|say|says|like))?(?: please)?")
        ?.let { return Asking.List(time) }
    fits("(?:how|what) (?:does|is) $MINE$CALENDAR(?: look(?:ing)?)?(?: like)?|hows $MINE$CALENDAR(?: looking)?")?.let { return Asking.List(time) }
    fits("(?:how (?:does|is)|hows|what does|whats|what is|tell me about|how) (?:my |our )($DAY)(?: (?:look|looking|shaping up))?(?: like)?")
        ?.let { return Asking.List(whole(it.groupValues[1])) }
    if (time != null) {
        fits("(?:whats|what is|anything|is there anything|whats there|got anything|is there much|whats still) (?:on|planned|scheduled|booked|lined up|coming up|arranged)$PLANNED|whats (?:the|my) plan|" +
            "what (?:do|have|am|are) (?:i|we) (?:have|got|doing|up to)$PLANNED|(?:how|what) (?:does|is|are)(?: things)? (?:look|looking)(?: like)?|hows looking|how busy am i")?.let { return Asking.List(time) }
        fits("(?:do i have|have i got|do we have|have we got|is there|are there|got) (?:anything|much|something|a lot|loads|(?:any |an? |many )?$THING)(?: else)?$PLANNED")?.let { return Asking.List(time) }
        fits("(?:(?:any|what|which|how many|what are|whats|what is|list|show me|tell me|read me) )?(?:my )?$THING(?: (?:do i have|have i got|are there|do we have|have we got))?$PLANNED")?.let { return Asking.List(time) }
        fits("what (?:did|was|were) (?:i|we)(?: have| do| doing| up to)?$PLANNED")?.let { return Asking.List(time, sure = false) }
        fits("(?:am i|are we|will i be|will we be|am i still) (?:free|busy|available|doing (?:anything|something)|booked|booked up|tied up|occupied)|(?:do i have|have i got|will i have|do we have|have we got) (?:any )?(?:time|free time|spare time|space|a gap|room)(?: free)?|" +
            "when am i (?:free|available|not busy)|when do i have time")?.let { return Asking.Free(time) }
    } else {
        fits("(?:do i have|have i got|are there|what|which|any|what are my|list my|show me my|tell me my) (?:any )?(?:upcoming )?$THING(?: (?:do i have|have i got))?(?: (?:coming up|planned|scheduled|booked|lined up))+|" +
            "(?:what are|list|show me|tell me|read me|read out) my (?:upcoming )?(?:events?|meetings?|appointments?|plans)|what do i have (?:coming up|planned|scheduled|on)|what have i got (?:coming up|planned|on)|" +
            "(?:do i have|have i got) any (?:meetings|appointments|events)")?.let { return Asking.List(null) }
    }

    // The next thing
    fits("(when is|whens|when does|what is|whats|what time is|where is|wheres|who is) $MINE(?:next|1th) (?:$THING|1)(?: (?:on|in) $MINE$CALENDAR)?(?: start| begin)?|(what)s next (?:on|in) $MINE$CALENDAR|(what) do i have next|(what) have i got next|(what)s my next 1")
        ?.let { return Asking.Next(time, where = text.startsWith("where")) }

    // One particular thing
    val find = fits("(when is|whens|when are|when does|what time is|what time does|what time are|what day is|whats the date of|what date is|where is|wheres|where are) (my |our |the |this )?(next )?(.+?)(?: again| start| begin| on| at| in $MINE$CALENDAR)?")
    if (find != null) {
        val mine = find.groupValues[2] in setOf("my ", "our ")
        val where = find.groupValues[1].startsWith("where")
        // "Where is Mumbai?" isn't about the flight there, and "what time is it in Mumbai?" isn't either.
        if (where && find.groupValues[2].isEmpty() || find.groupValues[4].substringBefore(' ') in setOf("it", "there", "he", "she", "they", "everyone")) return null
        return found(find.groupValues[4], time, where, past = false, sure = mine && Regex(".*\\b$DATED\\b.*").matches(find.groupValues[4]))
    }
    fits("(?:when|what time|what day) (?:am i|are we|do i|do we|will i|will we) (?:next )?(?:be )?(?:seeing|meeting|meeting with|going to|going|flying to|flying|visiting|playing|having|see|meet|have|go to|fly to|play|visit|leaving for|leave for) (?:my |the |our |a |an )?(.+)")
        ?.let { return found(it.groupValues[1], time, where = false, past = false, sure = false) }
    fits("(?:when was|when did i last|when did i|when did we last) (?:have |see |go to |meet |visit |do |play )?(?:my |the |our |a |an )?(?:last )?(.+)")
        ?.let { return found(it.groupValues[1], time, where = false, past = true, sure = false) }
    fits("(?:do i have|have i got|is there|do we have|have we got) (?:an? |any |the |my )?(.+?)$PLANNED")?.takeIf { time != null }
        ?.let { return found(it.groupValues[1], time, where = false, past = false, sure = Regex(".*\\b$DATED").matches(it.groupValues[1])) }
    return null
}

private val small = setOf(
    "a", "an", "the", "my", "our", "with", "at", "in", "on", "of", "for", "to", "and", "is", "it", "i", "next", "that", "this", "event", "events", "thing",
    "meeting", "meetings", "appointment", "appointments", "booking", "reservation", "going", "again", "some", "any", "from", "his", "her", "their", "got", "have", "session", "calendar",
)

private fun Spoken.found(words: String, time: Stretch?, where: Boolean, past: Boolean, sure: Boolean): Asking? {
    val telling = words.split(' ').filter { it !in small }
    // "When is my appointment?" names nothing, so the next thing is as good as it gets.
    if (telling.isEmpty()) return if (words.isNotBlank() && !past && sure) Asking.Next(time, where) else null
    // The only birthdays in a calendar are other people's.
    if (telling.size > 6 || telling.singleOrNull() in setOf("birthday", "bday", "anniversary")) return null
    val start = text.indexOf(words)
    return Asking.Find(telling, slice(start until start + words.length).original(), time, where, past, sure)
}

private val another = Regex("(?:and |what about |how about |and what about |and how about )+(?:on |for |in )?")

/** "And on Friday?" asks the question [before] about another day. */
internal fun diaryAskedAgain(ownerText: String, before: Asking, now: ZonedDateTime): Asking? {
    val said = Spoken.of(ownerText)
    if (said.size > 10 || !Regex("(?:and|what about|how about) .+").matches(said.text)) return null
    val timed = said.timed(now)
    if (timed.stretch == null || !another.matches(timed.rest.text + " ")) return null
    return when (before) {
        is Asking.List -> Asking.List(timed.stretch)
        is Asking.Free -> Asking.Free(timed.stretch)
        is Asking.Next -> Asking.Next(timed.stretch, before.where)
        is Asking.Find -> Asking.List(timed.stretch)
        Asking.Access, Asking.Change -> null
    }
}
