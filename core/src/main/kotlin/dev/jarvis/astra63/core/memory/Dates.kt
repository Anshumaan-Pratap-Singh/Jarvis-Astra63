package dev.jarvis.astra63.core.memory

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private const val MONTH = "january|february|march|april|may|june|july|august|september|october|november|december"
private const val DAY = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
private const val DAY_OF_MONTH = "(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)?"

private val full = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)
private val short = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

private fun pattern(text: String) = Regex("\\b(?:$text)", RegexOption.IGNORE_CASE)

private val dayAfterTomorrow = pattern("(?:on )?the day after tomorrow\\b")
private val tomorrow = pattern("tomorrow\\b")
private val inSome = pattern("in (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\\d{1,2}) (day|week)s?(?:'? time)?\\b")

/** Neither "on Monday nights" nor a day that already has its date. */
private const val ONCE = "(?! (?:\\d|(?:morning|afternoon|evening|night)s))"
private const val PART = "(?: (morning|afternoon|evening|night)\\b)?"
private val anyDay = pattern("(?:on |this |this coming )+($DAY)\\b$ONCE$PART")
private val thisDay = pattern("(?:on )?this (?:coming )?($DAY)\\b$ONCE$PART")
private val vagueDay = pattern("on ($DAY)\\b$ONCE$PART")
private val nextDay = pattern("next ($DAY)\\b(?! \\()")
private val nextSpan = pattern("next (week|month|year)\\b")
private val yesterday = pattern("yesterday\\b")
private val lastNight = pattern("last night\\b")
private val earlierToday = pattern("(?:earlier )?(?:today|this (morning|afternoon|evening))\\b")
private val lastSpan = pattern("last (month|year)\\b")
private val thisWeekend = pattern("(?:this|at the) weekend\\b")
private val dayMonth = Regex("\\b$DAY_OF_MONTH ($MONTH)\\b(?!,? \\d{4})", RegexOption.IGNORE_CASE)
private val monthDay = Regex("\\b($MONTH) (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?!,? \\d{4})", RegexOption.IGNORE_CASE)
private val inMonth = Regex("\\bin (?:early |late |mid[- ])?($MONTH)\\b(?! \\d{4})", RegexOption.IGNORE_CASE)
private val anyDate = Regex(
    "\\b$DAY_OF_MONTH (?:$MONTH)\\b|\\b(?:$MONTH) \\d{1,2}\\b|\\b(?:in|until|by|next|this|on|over|at) (?:early |late |mid[- ])?" +
        "(?:$MONTH|$DAY|christmas|easter|new year|week|weekend|month|year|summer|spring|autumn|winter)\\b|\\btomorrow\\b|" +
        "\\bin (?:the week of|20\\d\\d)\\b|\\bin (?:a|one|two|three|four|five|six|\\d{1,2}) (?:days?|weeks?|months?)\\b",
    RegexOption.IGNORE_CASE,
)

private val numbers = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

private fun month(name: String) = MONTH.split('|').indexOf(name.lowercase()) + 1
private fun title(name: String) = name.lowercase().replaceFirstChar(Char::uppercase)

private fun dateOrNull(year: Int, month: Int, day: Int) = try {
    LocalDate.of(year, month, day)
} catch (_: java.time.DateTimeException) {
    null
}

private fun coming(month: Int, day: Int, today: LocalDate): LocalDate? =
    (0..4).firstNotNullOfOrNull { ahead -> dateOrNull(today.year + ahead, month, day)?.takeIf { it >= today } }

/** Whether a plan says when it happens, beyond today. */
internal fun mentionsDate(text: String) = anyDate.containsMatchIn(text)

/**
 * Pins "tomorrow" to a real date, because a memory is read long after it was said. "Next Friday" can mean
 * two different days, so the owner's words stay and the day they were said is added.
 *
 * @param plan Whether the text is about the future, so "3 May" means the coming one.
 * @param once Whether "on Monday" is clearly the coming Monday, and not what happens every week.
 */
internal fun pinDates(text: String, today: LocalDate, plan: Boolean, once: Boolean = true): String {
    fun on(date: LocalDate) = "on ${date.format(full)}"
    var pinned = text
    pinned = dayAfterTomorrow.replace(pinned) { on(today.plusDays(2)) }
    pinned = tomorrow.replace(pinned) { on(today.plusDays(1)) }
    pinned = inSome.replace(pinned) {
        val word = it.groupValues[1].lowercase()
        val count = word.toLongOrNull() ?: if (word == "a" || word == "an") 1L else numbers.indexOf(word).toLong()
        on(if (it.groupValues[2].equals("week", true)) today.plusWeeks(count) else today.plusDays(count))
    }
    if (!once) pinned = vagueDay.replace(pinned) { "${it.value} (said on ${today.format(short)})" }
    pinned = (if (once) anyDay else thisDay).replace(pinned) {
        val part = it.groupValues[2].lowercase()
        val day = on(today.with(TemporalAdjusters.next(DayOfWeek.valueOf(it.groupValues[1].uppercase()))))
        when (part) {
            "" -> day
            "night" -> "$day at night"
            else -> "$day in the $part"
        }
    }
    pinned = nextDay.replace(pinned) { "next ${title(it.groupValues[1])} (said on ${today.format(short)})" }
    pinned = nextSpan.replace(pinned) {
        when (it.groupValues[1].lowercase()) {
            "week" -> "in the week of ${today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).format(short)}"
            "month" -> today.plusMonths(1).let { month -> "in ${title(month.month.name)} ${month.year}" }
            else -> "in ${today.year + 1}"
        }
    }
    pinned = thisWeekend.replace(pinned) {
        "on the weekend of ${today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).format(short)}"
    }
    pinned = yesterday.replace(pinned) { on(today.minusDays(1)) }
    pinned = lastNight.replace(pinned) { "${on(today.minusDays(1))} at night" }
    pinned = lastSpan.replace(pinned) {
        if (it.groupValues[1].equals("year", true)) return@replace "in ${today.year - 1}"
        today.minusMonths(1).let { month -> "in ${title(month.month.name)} ${month.year}" }
    }
    if (!plan) return earlierToday.replace(pinned) { on(today) + if (it.groupValues[1].isEmpty()) "" else " in the ${it.groupValues[1].lowercase()}" }
    pinned = dayMonth.replace(pinned) {
        coming(month(it.groupValues[2]), it.groupValues[1].toInt(), today)?.format(short) ?: it.value
    }
    pinned = monthDay.replace(pinned) {
        coming(month(it.groupValues[1]), it.groupValues[2].toInt(), today)?.format(short) ?: it.value
    }
    return inMonth.replace(pinned) {
        val month = month(it.groupValues[1])
        "${it.value} ${if (month >= today.monthValue) today.year else today.year + 1}"
    }
}

/** A birthday has no year. "Tomorrow" becomes "on 23 December". */
internal fun pinAnnualDate(text: String, today: LocalDate): String {
    fun on(date: LocalDate) = "on ${date.dayOfMonth} ${title(date.month.name)}"
    var pinned = tomorrow.replace(text) { on(today.plusDays(1)) }
    pinned = pattern("today\\b").replace(pinned) { on(today) }
    pinned = anyDay.replace(pinned) {
        on(today.with(TemporalAdjusters.next(DayOfWeek.valueOf(it.groupValues[1].uppercase()))))
    }
    return Regex("\\b$DAY_OF_MONTH ($MONTH)\\b", RegexOption.IGNORE_CASE)
        .replace(pinned) { "${it.groupValues[1]} ${title(it.groupValues[2])}" }
}

/** Gives months and weekdays their capitals, which speech recognition may drop. */
internal fun capitaliseDates(text: String) =
    Regex("\\b($DAY)(s?)\\b|\\b(january|february|april|june|july|august|september|october|november|december)\\b", RegexOption.IGNORE_CASE)
        .replace(text) { it.value.replaceFirstChar(Char::uppercase) }
        .let { Regex("(?<=\\d |in |of )(march|may)\\b").replace(it) { month -> title(month.value) } }
