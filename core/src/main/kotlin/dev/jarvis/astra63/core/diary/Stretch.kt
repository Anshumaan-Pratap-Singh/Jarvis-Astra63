package dev.jarvis.astra63.core.diary

import dev.jarvis.astra63.core.actions.PartOfDay
import dev.jarvis.astra63.core.actions.Spoken
import dev.jarvis.astra63.core.actions.SpokenClock
import dev.jarvis.astra63.core.actions.SpokenDay
import dev.jarvis.astra63.core.actions.SpokenWhen
import dev.jarvis.astra63.core.actions.dates
import dev.jarvis.astra63.core.actions.dayName
import dev.jarvis.astra63.core.actions.months
import dev.jarvis.astra63.core.actions.timeName
import dev.jarvis.astra63.core.actions.whenAt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * The days or hours that a question is about.
 *
 * @property name How Jarvis says it: "tomorrow", "this week", "on Friday afternoon".
 * @property moment It is about one point in time, such as "tomorrow at 3".
 */
internal data class Stretch(val from: ZonedDateTime, val until: ZonedDateTime, val name: String, val moment: Boolean = false) {
    /** It lies on one day, counting the hours after midnight as part of the night before. */
    val oneDay get() = !until.isAfter(from.toLocalDate().plusDays(1).atTime(NIGHT_ENDS, 0).atZone(from.zone))
}

private const val NIGHT_ENDS = 4

/**
 * What was said about time, and the [rest] of the words. In "what's on on Friday" one "on" belongs to the time, and in
 * "what's on tomorrow" it doesn't, so [on] is the rest with an "on" that stood before the time.
 */
internal class Timed(val stretch: Stretch?, val rest: Spoken, val on: Spoken = rest)

private val joins = setOf("on", "for", "in", "at", "during", "over", "by", "around", "from")

/** Finds the one mention of time in a question at [now]. */
internal fun Spoken.timed(now: ZonedDateTime): Timed {
    for (from in 0 until size) {
        if (tokens[from] in joins) continue
        val (stretch, end) = tokens.stretchAt(from, now) ?: continue
        var start = from
        while (start > 0 && tokens[start - 1] in joins) start--
        val on = (start until from).firstOrNull { tokens[it] == "on" }
        val rest = slice(0, start) + slice(end)
        return Timed(stretch, rest, if (on == null) rest else slice(0, start) + slice(on, on + 1) + slice(end))
    }
    return Timed(null, this)
}

private fun List<String>.stretchAt(from: Int, now: ZonedDateTime): Pair<Stretch, Int>? {
    val today = now.toLocalDate()
    fun day(date: LocalDate) = date.atStartOfDay(now.zone)
    fun days(first: LocalDate, after: LocalDate, name: String) = Stretch(day(first), day(after), name)
    fun said(vararg words: String) = from + words.size <= size && words.indices.all { this[from + it] == words[it] }
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val saturday = monday.plusDays(5)

    if (said("rest", "of")) {
        val at = if (getOrNull(from + 2) in setOf("the", "my", "this", "todays")) from + 3 else from + 2
        when (getOrNull(at)) {
            "day", "today" -> return days(today, today.plusDays(1), "today") to at + 1
            "week" -> return days(today, monday.plusWeeks(1), "this week") to at + 1
            "month" -> return days(today, today.withDayOfMonth(1).plusMonths(1), "this month") to at + 1
        }
    }
    val which = this[from]
    val noun = getOrNull(from + 1)
    if (which in setOf("this", "the", "next", "last", "coming")) when (noun) {
        "week" -> when (which) {
            "this" -> return days(today, monday.plusWeeks(1), "this week") to from + 2
            "next", "coming" -> return days(monday.plusWeeks(1), monday.plusWeeks(2), "next week") to from + 2
            "last" -> return days(monday.minusWeeks(1), monday, "last week") to from + 2
        }
        "weekend" -> when (which) {
            "last" -> return days(saturday.minusWeeks(1), monday, "last weekend") to from + 2
            "next" -> return days(saturday.plusWeeks(1), monday.plusWeeks(2), "next weekend") to from + 2
            else -> return days(maxOf(saturday, today), monday.plusWeeks(1), "this weekend") to from + 2
        }
        "month" -> {
            val first = today.withDayOfMonth(1)
            when (which) {
                "this" -> return days(today, first.plusMonths(1), "this month") to from + 2
                "next", "coming" -> return days(first.plusMonths(1), first.plusMonths(2), "next month") to from + 2
                "last" -> return days(first.minusMonths(1), first, "last month") to from + 2
            }
        }
    }
    if (which == "weekend") return days(maxOf(saturday, today), monday.plusWeeks(1), "this weekend") to from + 1
    if (which == "yesterday") return days(today.minusDays(1), today, "yesterday") to from + 1
    if (which == "last") DayOfWeek.entries.firstOrNull { it.name.lowercase() == noun }?.let {
        val date = today.with(TemporalAdjusters.previous(it))
        return days(date, date.plusDays(1), dayName(date, today)) to from + 2
    }
    if (which in setOf("next", "coming", "following")) {
        val many = if (noun == "few") 3 else if (noun == "couple") 2 else noun?.toIntOrNull()?.takeIf { it in 2..60 }
        val at = from + if (noun == "couple" && getOrNull(from + 2) == "of") 3 else 2
        val name = "in the next ${if (noun == "few") "few" else "$many"}"
        if (many != null) when (getOrNull(at)) {
            "days" -> return days(today, today.plusDays(many + 1L), "$name days") to at + 1
            "weeks" -> return days(today, today.plusWeeks(many.toLong()), "$name weeks") to at + 1
            "hours" -> return Stretch(now, now.plusHours(many.toLong()), "$name hours") to at + 1
        }
    }
    // "In January", when no day comes before or after it.
    val month = months[which]
    if (month != null && getOrNull(from - 1) in setOf("in", "during", "for", "this", "next") && whenAt(from)?.value?.day == null) {
        val first = (0L..11L).map { today.withDayOfMonth(1).plusMonths(it) }.first { it.month == month }
        return days(maxOf(first, today), first.plusMonths(1), "in ${month.getDisplayName(TextStyle.FULL, Locale.UK)}") to from + 1
    }
    // A bare number is only an hour after "at".
    val found = whenAt(from, bare = getOrNull(from - 1) in setOf("at", "around", "by")) ?: return null
    return found.value.stretch(now)?.let { it to found.end }
}

private fun SpokenWhen.stretch(now: ZonedDateTime): Stretch? {
    val today = now.toLocalDate()
    after?.let {
        if (it.seconds > 0) return moment(now.plusDays(it.days).plusSeconds(it.seconds), today)
        val date = today.plusDays(it.days)
        return Stretch(date.atStartOfDay(now.zone), date.plusDays(1).atStartOfDay(now.zone), dayName(date, today))
    }
    // "Next Friday" can mean two weeks. The answer names the date, so the later one can't be mistaken.
    val date = when (day) {
        // "In the morning", said in the evening, is tomorrow.
        null -> if (part in setOf(PartOfDay.Morning, PartOfDay.Am) && now.hour >= 12 || part == PartOfDay.Afternoon && now.hour >= 18) today.plusDays(1) else today
        is SpokenDay.Offset -> day.dates(today, now).firstOrNull()
        else -> day.dates(today, now).lastOrNull()
    } ?: return null
    clock?.let { said ->
        val time = date.atTime(said.hourMeant(part), said.minute).atZone(now.zone)
        return moment(if (day == null && time.isBefore(now)) time.plusDays(1) else time, today)
    }
    fun hours(from: Int, until: LocalTime?, late: Long = 0) =
        date.atTime(from, 0).atZone(now.zone) to (if (until == null) date.plusDays(1).atStartOfDay(now.zone).plusHours(late) else date.atTime(until).atZone(now.zone))
    val name = dayName(date, today)
    fun with(word: String) = if (date == today) "this $word" else "$name $word"
    val (hours, said) = when (part) {
        null -> hours(0, null) to name
        PartOfDay.Morning, PartOfDay.Am -> hours(0, LocalTime.NOON) to with("morning")
        PartOfDay.Afternoon, PartOfDay.Pm -> hours(12, LocalTime.of(18, 0)) to with("afternoon")
        PartOfDay.Evening -> hours(17, null) to with("evening")
        PartOfDay.Night -> hours(17, null, NIGHT_ENDS.toLong()) to if (date == today) "tonight" else "$name night"
    }
    return Stretch(hours.first, hours.second, said)
}

private fun moment(time: ZonedDateTime, today: LocalDate) = Stretch(time, time.plusHours(1), "at ${timeName(time.toLocalTime())} ${dayName(time.toLocalDate(), today)}", moment = true)

/** "At 3" is in the afternoon, and "at 9" in the morning, as with most plans. */
private fun SpokenClock.hourMeant(part: PartOfDay?) = when {
    definite -> hour
    part == PartOfDay.Morning || part == PartOfDay.Am -> hour % 12
    part != null -> hour % 12 + 12
    hour % 12 in 7..11 -> hour
    else -> hour % 12 + 12
}
