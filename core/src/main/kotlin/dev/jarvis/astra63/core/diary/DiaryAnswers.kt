package dev.jarvis.astra63.core.diary

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.actions.dayName
import dev.jarvis.astra63.core.actions.remainingName
import dev.jarvis.astra63.core.actions.sentence
import dev.jarvis.astra63.core.actions.spokenList
import dev.jarvis.astra63.core.actions.timeName
import dev.jarvis.astra63.core.mail.MailAnswers
import java.time.Duration
import java.time.ZonedDateTime

/**
 * Answers questions about the owner's calendar from what is written there, without the language model, so that no
 * appointment is ever made up. It can't add, change or cancel anything.
 *
 * Keep one instance, or "and on Friday?" will not be understood.
 */
class DiaryAnswers(private val diary: Diary, private val clock: () -> ZonedDateTime = ZonedDateTime::now) : Actions {
    @Volatile private var last: Pair<Asking, ZonedDateTime>? = null

    override suspend fun handle(ownerText: String): Outcome? {
        val now = clock()
        val asking = diaryAsked(ownerText, now)
            ?: last?.takeIf { Duration.between(it.second, now) < REMEMBERED }?.let { diaryAskedAgain(ownerText, it.first, now) }
            ?: return null
        if (asking == Asking.Change) return Outcome.Failed("I can read your calendar, but I can’t change it. I can set a reminder instead.")
        if (!diary.open) {
            if (!asking.sure) return null
            diary.ask()
            return Outcome.NeedsClarification("I need to see your calendar for that. Allow it when Android asks, and I’ll answer.")
        }
        if (asking == Asking.Access) return Outcome.Answered("Yes, I can read your calendar, but I can’t change it. Ask me “what’s on tomorrow?”, for example.", listOf(SOURCE))
        val text = try {
            answer(asking, now)
        } catch (failure: PartFailure) {
            if (asking.sure) throw failure
            null
        } ?: return null
        last = asking to now
        return Outcome.Answered(text, listOf(SOURCE))
    }

    /** What the language model may need to know for a [request] that mentions the calendar but isn't a plain question about it. */
    suspend fun passage(request: String): Passage? {
        if (!diary.open || !OWN.containsMatchIn(request)) return null
        val now = clock()
        val coming = events(now, now.plusDays(AHEAD_DAYS)).take(AHEAD_MOST)
        val text = if (coming.isEmpty()) "The owner’s calendar is empty for the next two weeks." else
            "The owner’s calendar for the next two weeks: " + coming.joinToString("; ") { line(it, now, days = true) }
        return Passage(text, SOURCE)
    }

    private suspend fun answer(asking: Asking, now: ZonedDateTime): String? = when (asking) {
        is Asking.List -> list(asking, now)
        is Asking.Free -> free(asking.time, now)
        is Asking.Next -> next(asking, now)
        is Asking.Find -> find(asking, now)
        Asking.Access, Asking.Change -> null
    }

    private suspend fun events(from: ZonedDateTime, until: ZonedDateTime): List<Event> = diary.events(from, until)
        .filter { it.begin.isBefore(until) && (it.end.isAfter(from) || it.begin == it.end && !it.begin.isBefore(from)) }
        // The same thing is often in two calendars.
        .distinctBy { Triple(it.title.trim().lowercase(), it.begin.toInstant(), it.allDay) }
        .sortedWith(compareBy({ maxOf(it.begin, from).toLocalDate() }, { !it.allDay }, { it.begin }))

    private suspend fun next(now: ZonedDateTime): Event? {
        for (days in LOOKS) events(now, now.plusDays(days)).firstOrNull { it.begin.isAfter(now) }?.let { return it }
        return null
    }

    private suspend fun list(asking: Asking.List, now: ZonedDateTime): String? {
        val today = now.toLocalDate()
        val time = asking.time ?: Stretch(now, today.plusDays(8).atStartOfDay(now.zone), "in the next week")
        val begun = time.from.isBefore(now) && time.until.isAfter(now)
        val found = events(if (begun) now else time.from, time.until)
        if (found.isEmpty()) {
            if (!asking.sure) return null
            val over = begun && time.oneDay && events(time.from, now).isNotEmpty()
            val nothing = if (over) "There’s nothing more in your calendar ${time.name}." else "There’s nothing in your calendar ${time.name}."
            val next = if (time.until.isBefore(now)) null else next(maxOf(now, time.until.minusNanos(1)))
            return nothing + next?.let { " The next thing is ${named(it, now)}." }.orEmpty()
        }
        return listed(found, time, now)
    }

    private fun listed(found: List<Event>, time: Stretch, now: ZonedDateTime): String {
        val had = if (time.until.isBefore(now)) "had" else "have"
        found.singleOrNull()?.let { return "You $had one thing ${time.name}: ${if (time.oneDay) named(it, now, day = false) else named(it, now)}." }
        val more = if (found.size > SHOWN) "\nAnd ${found.size - SHOWN} more." else ""
        return "You $had ${found.size} things ${time.name}:\n" + found.take(SHOWN).joinToString("\n") { line(it, now, days = !time.oneDay) } + more
    }

    private suspend fun free(time: Stretch, now: ZonedDateTime): String {
        val found = events(maxOf(time.from, now.takeIf { it.isBefore(time.until) } ?: time.from), time.until)
        val fixed = found.filter { !it.allDay }
        val whole = found.filter { it.allDay }
        // A birthday doesn't fill a day, but a holiday might, so the owner decides.
        val note = if (whole.isEmpty()) "" else " ${whole.map { it.name() }.spokenList()} ${if (whole.size == 1) "lasts" else "last"} all day."
        if (time.moment) {
            val clash = fixed.firstOrNull()
            if (clash != null) return "You’re not free ${time.name}: ${clash.name()} is from ${hour(clash.begin, now)} to ${hour(clash.end, now)}.$note"
            val after = events(time.until, time.from.toLocalDate().plusDays(1).atStartOfDay(now.zone)).firstOrNull { !it.allDay }
            return "You’re free ${time.name}.$note" + after?.let { " ${it.name()} is at ${timeName(it.begin.toLocalTime())}." }.orEmpty()
        }
        if (fixed.isEmpty()) return "You’re free ${time.name}." + note.ifEmpty { " There’s nothing in your calendar." }
        val gaps = if (time.oneDay) gaps(fixed, time, now) else emptyDays(found, time, now)
        return listOfNotNull(listed(found, time, now), gaps).joinToString("\n")
    }

    /** When nothing is on, between breakfast and bedtime. */
    private fun gaps(fixed: List<Event>, time: Stretch, now: ZonedDateTime): String? {
        val date = time.from.toLocalDate()
        var free = maxOf(time.from, now.takeIf { it.isBefore(time.until) } ?: time.from, date.atTime(DAY_BEGINS, 0).atZone(now.zone))
        val end = minOf(time.until, date.atTime(DAY_ENDS, 0).atZone(now.zone))
        val gaps = ArrayList<String>()
        for (event in fixed) {
            if (Duration.between(free, event.begin) >= SHORTEST_GAP) gaps += if (gaps.isEmpty() && !free.isAfter(maxOf(time.from, now))) "until ${timeName(event.begin.toLocalTime())}" else
                "from ${timeName(free.toLocalTime().withSecond(0).withNano(0))} to ${timeName(event.begin.toLocalTime())}"
            free = maxOf(free, event.end)
        }
        if (Duration.between(free, end) >= SHORTEST_GAP) gaps += "from ${timeName(free.toLocalTime().withSecond(0).withNano(0))}"
        return if (gaps.isEmpty()) null else "You’re free ${gaps.spokenList()}."
    }

    private fun emptyDays(found: List<Event>, time: Stretch, now: ZonedDateTime): String? {
        val today = now.toLocalDate()
        val days = generateSequence(maxOf(time.from.toLocalDate(), today)) { it.plusDays(1) }.takeWhile { it.atStartOfDay(now.zone).isBefore(time.until) }.take(MOST_DAYS + 1).toList()
        if (days.size > MOST_DAYS) return null
        val empty = days.filter { day -> found.none { it.begin.toLocalDate() <= day && it.end.isAfter(day.atStartOfDay(now.zone)) } }
        return if (empty.isEmpty()) null else "Nothing is on ${empty.map { dayName(it, today).removePrefix("on ") }.spokenList("or")}."
    }

    private suspend fun next(asking: Asking.Next, now: ZonedDateTime): String {
        val time = asking.time
        val found = if (time == null) next(now) else events(maxOf(time.from, now.takeIf { it.isBefore(time.until) } ?: time.from), time.until).let { all -> all.firstOrNull { !it.allDay } ?: all.firstOrNull() }
        if (found == null) return "There’s nothing ${if (time == null) "coming up in your calendar" else "in your calendar ${time.name}"}."
        if (asking.where) return where(found, now)
        val wait = Duration.between(now, found.begin)
        if (!found.allDay && !wait.isNegative && wait < SOON) return "${found.name()} is in ${remainingName(wait.toMillis())}, at ${timeName(found.begin.toLocalTime())}${found.at()}."
        return "${if (time == null) "Next" else "First"} is ${named(found, now)}."
    }

    private suspend fun find(asking: Asking.Find, now: ZonedDateTime): String? {
        val time = asking.time
        val from = time?.from?.let { if (it.isBefore(now) && time.until.isAfter(now) && !asking.past) now else it } ?: if (asking.past) now.minusDays(FAR_DAYS) else now
        val until = time?.until ?: if (asking.past) now else now.plusDays(FAR_DAYS)
        val fitting = events(from, until).filter { it.fits(asking.words) }
        val found = if (asking.past) fitting.lastOrNull { it.begin.isBefore(now) } else fitting.firstOrNull()
        if (found == null) return if (asking.sure) "I can’t find “${asking.said}” in your calendar${time?.let { " ${it.name}" }.orEmpty()}." else null
        if (asking.where) return where(found, now)
        return "${found.name()} ${if (found.end.isAfter(now)) "is" else "was"} ${moment(found, now)}${found.at()}."
    }

    private fun where(event: Event, now: ZonedDateTime): String {
        val place = event.placeName() ?: return "Your calendar doesn’t say where. ${event.name()} is ${moment(event, now)}."
        return "${event.name()} is ${if (place == ONLINE) ONLINE else "at $place"}, ${moment(event, now)}."
    }

    // ---- How Jarvis says it ----

    /** "Dentist tomorrow at 3 pm, at High Street". */
    private fun named(event: Event, now: ZonedDateTime, day: Boolean = true) =
        "${event.name()}${if (day || event.allDay || event.begin.isBefore(now)) ", " else " "}${if (day) moment(event, now) else hours(event, now)}${event.at()}"

    /** "9 am: Dentist, at High Street", for one line of a list. */
    private fun line(event: Event, now: ZonedDateTime, days: Boolean): String {
        val time = if (days) moment(event, now).removePrefix("on ") else hours(event, now).removePrefix("at ")
        return "${time.sentence()}: ${event.name()}${event.at()}"
    }

    private fun hours(event: Event, now: ZonedDateTime) = when {
        event.allDay -> "all day"
        event.begin.isBefore(now) && event.end.isAfter(now) -> "now, until ${hour(event.end, now)}"
        else -> "at ${timeName(event.begin.toLocalTime())}"
    }

    private fun moment(event: Event, now: ZonedDateTime): String {
        val today = now.toLocalDate()
        val first = event.begin.toLocalDate()
        if (event.allDay) {
            val final = event.end.toLocalDate().minusDays(1)
            return if (final > first) "${if (first < today) "now" else dayName(first, today)} until ${dayName(final, today).removePrefix("on ")}" else "${dayName(first, today)}, all day"
        }
        if (event.begin.isBefore(now) && event.end.isAfter(now)) return hours(event, now)
        return "${dayName(first, today)} at ${timeName(event.begin.toLocalTime())}"
    }

    /** With the day when it isn't today or the day of the event. */
    private fun hour(time: ZonedDateTime, now: ZonedDateTime): String {
        val far = Duration.between(now, time).abs() > Duration.ofHours(18) && time.toLocalDate() > now.toLocalDate().plusDays(1)
        return timeName(time.toLocalTime()) + if (far) " ${dayName(time.toLocalDate(), now.toLocalDate())}" else ""
    }

    private companion object {
        val SOURCE = Source("Your calendar", "on this phone")
        val REMEMBERED: Duration = Duration.ofMinutes(5)
        val SOON: Duration = Duration.ofMinutes(90)
        val SHORTEST_GAP: Duration = Duration.ofMinutes(30)
        const val DAY_BEGINS = 8
        const val DAY_ENDS = 22
        const val SHOWN = 8
        const val MOST_DAYS = 8

        /** How many days ahead to look for the next thing, first a few and then many. */
        val LOOKS = listOf(14L, 400L)
        const val FAR_DAYS = 400L
        const val AHEAD_DAYS = 14L
        const val AHEAD_MOST = 12
        val OWN = Regex("""\bmy (\w+ )?(calendar|schedule|diary|agenda|meetings?|appointments?|plans|week|weekend)\b""", RegexOption.IGNORE_CASE)
    }
}

private const val ONLINE = "online"
private val spaces = Regex("""\s+""")
private val address = Regex("""(?i)\b(?:https?://|www\.)\S+""")
private val letters = Regex("""[\p{L}\p{N}]+""")

private fun String.tidy() = replace(address, " ").replace(spaces, " ").trim().trim(',', ';', ':', '-', '.').trim()

private fun Event.name() = title.tidy().let { if (it.length > 80) it.take(80).substringBeforeLast(' ') + "…" else it }.ifEmpty { "Something without a name" }

/** The part of an address that people say. */
private fun Event.placeName(): String? {
    val given = place?.takeIf { it.isNotBlank() } ?: return null
    val text = given.tidy()
    if (text.isEmpty()) return ONLINE
    val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return (if (text.length <= 40) text else parts.take(2).joinToString(", ").takeIf { it.length <= 50 } ?: parts.first().take(50)).takeIf { it.isNotBlank() }
}

private fun Event.at() = placeName()?.let { if (it == ONLINE) ", online" else ", at $it" }.orEmpty()

/** Every one of the [words] begins a word of the title or the place, or is one of them in the plural. */
private fun Event.fits(words: List<String>): Boolean {
    val own = letters.findAll("$title ${place.orEmpty()}".lowercase().replace("'", "").replace("’", "")).map { it.value }.toList()
    return words.all { word -> own.any { it == word || word.length >= 3 && it.startsWith(word) || it.length >= 4 && (word == it + "s" || word == it + "es") } }
}

/** The owner's own emails and calendar come before anything that the world knows. */
class OwnKnowledge(private val mail: MailAnswers, private val diary: DiaryAnswers, private val world: Knowledge) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> =
        mail.passages(request).ifEmpty { listOfNotNull(diary.passage(request)) }.ifEmpty { world.lookUp(request) }

    override suspend fun known(request: String): List<Passage>? =
        if (mail.asksFor(request)) null else listOfNotNull(diary.passage(request)).ifEmpty { world.known(request) }
}

/** Asks each of [all] in turn, and the first that understands answers. */
class InTurn(private vararg val all: Actions) : Actions {
    override suspend fun handle(ownerText: String): Outcome? {
        for (one in all) one.handle(ownerText)?.let { return it }
        return null
    }

    override suspend fun movedOn() = all.forEach { it.movedOn() }
}
