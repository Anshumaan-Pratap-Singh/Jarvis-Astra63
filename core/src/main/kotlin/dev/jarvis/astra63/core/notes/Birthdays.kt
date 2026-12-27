package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** @property who As the owner calls them, such as "Anna" or "your sister Anna". @property year When they were born, or null. */
data class Birthday(val who: String, val on: MonthDay, val year: Int?, val note: String) {
    /** The next one from [today] on. Someone born on 29 February has it on the 28th in most years. */
    fun next(today: LocalDate): LocalDate = on.atYear(today.year).let { if (it < today) on.atYear(today.year + 1) else it }
    fun turns(day: LocalDate): Int? = year?.let { day.year - it }?.takeIf { it in 1..120 }
}

private const val MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept?|oct|nov|dec"
private const val DAY = "(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ($MONTHS)\\b\\.?(?:,? (\\d{4}))?"
private const val DAY_AFTER = "($MONTHS)\\b\\.? (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,? (\\d{4}))?"
private const val WHEN = "(?:$DAY|$DAY_AFTER|(\\d{4})-(\\d{2})-(\\d{2}))"
private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)
private val named = pattern("(?:^|[.!?;\\n]\\s*|\\band )(?:- )?((?:\\p{L}[\\p{L}'’-]* ){0,4}\\p{L}[\\p{L}-]*)['’]s? (?:birthday|bday|b-day) (?:is|falls|was)(?: on)? $WHEN")
private val born = pattern("(?:^|[.!?;\\n]\\s*|\\band )(?:- )?((?:\\p{L}[\\p{L}'’-]* ){0,4}\\p{L}[\\p{L}'’-]*) (?:was|were|is) born (?:on )?$WHEN")
private val line = pattern("(?m)^\\s*(?:[-*] )?\\**(?:birthday|born|date of birth)\\**\\s*:\\**\\s*(?:on )?$WHEN")
private val heading = pattern("^#+\\s*(?:person\\s*:\\s*)?(.+?)\\s*#*\\s*$")
private val notOthers = pattern("^(?:i|we|my|our|he|she|they|it|that|this|who|his|her|their|which|and|the baby)$")

/** Everyone's birthday that the notes and memories tell, the next one first. The owner's own is not among them. */
fun NoteMap.birthdays(today: LocalDate): List<Birthday> = buildList {
    for (note in notes) if (note.file == null) {
        if (!note.byJarvis) for (found in named.findAll(note.text) + born.findAll(note.text)) {
            val who = found.groupValues[1].trim().trimStart('-', ' ')
            if (!notOthers.matches(who)) birthday(who.replace(pattern("^my "), "your ").replace(pattern("^our "), "your "), found, 2, note)?.let(::add)
        }
        // A page about one person has only "Birthday: 3 May".
        line.find(note.text)?.let { found -> whose(note)?.let { who -> birthday(who, found, 1, note)?.let(::add) } }
    }
}.asReversed().distinctBy { it.who.lowercase() to it.on }.let { all ->
    // "Your sister Anna" and "Anna" with the same day are one person.
    all.filter { one -> all.none { other -> other !== one && other.on == one.on && (one.who.lowercase().endsWith(" " + other.who.lowercase())) } }
}.sortedBy { it.next(today) }

private fun whose(note: Note): String? = (note.title ?: heading.find(note.text.lineSequence().first())?.groupValues?.get(1))?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 && !it.endsWith(":") }

private fun birthday(who: String, found: MatchResult, from: Int, note: Note): Birthday? {
    val (day, month, year, monthFirst, dayAfter, yearAfter, isoYear) = found.groupValues.drop(from).take(7)
    val (isoMonth, isoDay) = found.groupValues.drop(from + 7)
    return try {
        when {
            isoYear.isNotEmpty() -> Birthday(who, MonthDay.of(isoMonth.toInt(), isoDay.toInt()), isoYear.toInt(), note.id)
            day.isNotEmpty() -> Birthday(who, MonthDay.of(month(month), day.toInt()), year.toIntOrNull(), note.id)
            else -> Birthday(who, MonthDay.of(month(monthFirst), dayAfter.toInt()), yearAfter.toIntOrNull(), note.id)
        }.let { if (it.year != null && it.year < 1880) it.copy(year = null) else it }
    } catch (_: DateTimeException) {
        null
    }
}

private operator fun List<String>.component6() = this[5]
private operator fun List<String>.component7() = this[6]
private fun month(word: String) = Month.entries.first { it.name.startsWith(word.uppercase().take(3)) }

private val dayName = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)

/** "Anna’s birthday is on Friday 1 January, in 6 days. She turns 30" without the "she", which nobody told Jarvis. */
fun Birthday.said(today: LocalDate): String {
    val day = next(today)
    val away = ChronoUnit.DAYS.between(today, day)
    val soon = when (away) { 0L -> "today"; 1L -> "tomorrow"; else -> "on ${day.format(dayName)}, in $away days" }
    return "${whose()} birthday is $soon" + (turns(day)?.let { ", turning $it" } ?: "")
}

/** "Anna’s", "James’s", "Your sister’s". */
fun Birthday.whose() = who.replaceFirstChar(Char::uppercase) + "’s"
