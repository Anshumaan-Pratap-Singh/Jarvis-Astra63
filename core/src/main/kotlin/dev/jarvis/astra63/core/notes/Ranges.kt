package dev.jarvis.astra63.core.notes

import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)
private const val MONTH = "january|february|march|april|may|june|july|august|september|october|november|december"
private const val COUNT = "\\d{1,3}|a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|couple of|few"
private val counts = "zero one two three four five six seven eight nine ten eleven twelve".split(' ')
private val span = pattern("^(?:in |over |for |during )?(?:the |my )?(?:last|past|previous) ($COUNT) (day|week|month|year)s?$")
private val whole = pattern("^(?:in |of |for |during )?(?:(?:the|my) )?(today|yesterday|(?:in the )?last (?:seven days|week|month|year)|this (?:week|month|year)|(?:last )?(?:$MONTH)(?: \\d{4})?|\\d{4})(?: so far)?$")
private val mine = pattern("^(?:in |of |for )?my (day|week|month|year)$")
private val fromTo = pattern("^(?:(?:from|between) )?(.+?) (?:to|until|till|and|through|–|-) (.+)$")
private val since = pattern("^since (.+)$")
private val oneMonth = pattern("^(\\d{1,2})(?:st|nd|rd|th)?$")

/** The days that [words] stand for, such as "last week", "3 to 10 January", "since Monday" or "between 1 March and 4 April 2026". Null when they are no days. */
internal fun rangeOf(words: String, now: ZonedDateTime): ClosedRange<LocalDate>? {
    val today = now.toLocalDate()
    val text = words.trim().trimEnd('.', '?', '!').replace(Regex("\\s+"), " ")
    mine.find(text)?.let { found ->
        return when (found.groupValues[1].lowercase()) { "day" -> today..today; "week" -> today.minusDays(6)..today; "month" -> today.minusMonths(1).plusDays(1)..today; else -> today.minusYears(1).plusDays(1)..today }
    }
    span.find(text)?.let { found ->
        val count = found.groupValues[1].lowercase().let { word -> word.toLongOrNull() ?: when (word) { "a", "an" -> 1L; "couple of" -> 2L; "few" -> 3L; else -> counts.indexOf(word).toLong() } }
        return when (found.groupValues[2].lowercase()) { "day" -> today.minusDays(count - 1); "week" -> today.minusWeeks(count).plusDays(1); "month" -> today.minusMonths(count).plusDays(1); else -> today.minusYears(count).plusDays(1) }.takeIf { it <= today }?.let { it..today }
    }
    whole.find(text)?.let { found ->
        val named = found.groupValues[1]
        return named.toIntOrNull()?.let { year -> if (year !in 1970..today.year) null else LocalDate.of(year, 1, 1)..minOf(LocalDate.of(year, 12, 31), today) } ?: daysOf(named, today).let { it.start..minOf(it.endInclusive, today) }
    }
    since.find(text)?.let { return past(it.groupValues[1], now)?.let { from -> from..today } }
    fromTo.find(text)?.let { found ->
        val last = found.groupValues[2]
        val end = past(last, now) ?: monthOf(last, today)?.atEndOfMonth()?.let { minOf(it, today) } ?: return null
        // In "3 to 10 January" the month stands only once.
        val begun = oneMonth.find(found.groupValues[1])?.let { day -> try { end.withDayOfMonth(day.groupValues[1].toInt()) } catch (_: DateTimeException) { null } }
            ?: past(found.groupValues[1], now) ?: monthOf(found.groupValues[1], today)?.atDay(1) ?: return null
        // "From December to February" goes over the new year.
        val from = if (begun > end) begun.minusYears(1) else begun
        return from..end
    }
    return past(text.replace(Regex("^(?:on|for) ", RegexOption.IGNORE_CASE), ""), now)?.let { it..it }
}

private fun monthOf(words: String, today: LocalDate): YearMonth? = Regex("^(?:$MONTH)(?: \\d{4})?$", RegexOption.IGNORE_CASE).find(words.trim())?.let { YearMonth.from(daysOf(it.value, today).start) }

/** The latest day that has come and that [words] may mean. */
private fun past(words: String, now: ZonedDateTime): LocalDate? {
    val today = now.toLocalDate()
    when (words.trim().lowercase()) { "today", "now" -> return today; "yesterday" -> return today.minusDays(1) }
    Regex("^(?:last |on )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)$", RegexOption.IGNORE_CASE).find(words.trim())?.let { found ->
        return generateSequence(today.minusDays(1)) { it.minusDays(1) }.first { it.dayOfWeek.name.equals(found.groupValues[1], ignoreCase = true) }
    }
    val day = dueFrom(words.replace(Regex("^on ", RegexOption.IGNORE_CASE), ""), now)?.takeIf { it.time == null }?.day ?: return null
    return if (day <= today) day else day.minusYears(1).takeIf { it <= today && !Regex("\\d{4}").containsMatchIn(words) }
}

private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.UK)
private val full = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

/** "3 to 10 January 2027". */
internal fun ClosedRange<LocalDate>.said(): String = when {
    start == endInclusive -> start.format(full)
    YearMonth.from(start) == YearMonth.from(endInclusive) -> "${start.dayOfMonth} to ${endInclusive.format(full)}"
    start.year == endInclusive.year -> "${start.format(dayMonth)} to ${endInclusive.format(full)}"
    else -> "${start.format(full)} to ${endInclusive.format(full)}"
}
