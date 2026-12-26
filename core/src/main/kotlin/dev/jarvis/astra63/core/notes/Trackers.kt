package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.tidy
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Numbers that the owner wrote down, day by day: "I slept 7 hours", "Weight: 72.4 kg", or a line in a note that Jarvis keeps
 * for it, such as "- 2026-12-26: 72.4 kg".
 */

data class Reading(val day: LocalDate, val value: Double, val note: String)

/** @property unit As the owner writes it, or empty. @property readings One for each day, the oldest first. */
data class Track(val name: String, val unit: String, val readings: List<Reading>) {
    val average get() = readings.map { it.value }.average()
    fun of(value: Double): String = "${plainly(value)}${if (unit.isEmpty() || unit == "%" ) unit else " $unit"}".let { if (unit in MONEY) unit + plainly(value) else it }
    internal companion object { val MONEY = setOf("£", "$", "€") }
}

internal fun plainly(value: Double): String = BigDecimal(value).setScale(if (kotlin.math.abs(value) >= 1000) 0 else 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** The title of the note that holds the numbers which the owner told Jarvis to log. */
internal fun trackTitle(name: String) = "Tracking: ${name.lowercase()}"
private const val TRACKING = "Tracking: "

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)
private const val NUMBER = "(?<![\\d.,:/-])([£$€])?(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+)?"
private const val UNIT = "hours?|hrs?|h|minutes?|mins?|min|kilomet(?:re|er)s?|km|miles?|mi|met(?:re|er)s?|m|kilograms?|kilos?|kgs?|grams?|g|pounds?|lbs?|stone|quid|pence|litres?|liters?|l|ml|glasses|cups?|pages?|steps?|reps?|sets?|calories|kcal|cal|percent|%|times?|points?|bpm|degrees|°c|c|push-?ups?|lengths?|laps?"
private val amounts = pattern("$NUMBER\\s*(?:/\\s*10\\b|out of (?:10|ten)\\b|($UNIT)(?![\\p{L}]))?(?!\\s*(?:st|nd|rd|th|am|pm|o'clock)\\b)(?![\\d:/])")
private val months = pattern("^\\s*(?:january|february|march|april|may|june|july|august|september|october|november|december)\\b")
private val datedLine = Regex("^\\s*[-*]?\\s*\\**(\\d{4}-\\d{2}-\\d{2})\\**\\s*:?\\s*(.*)$")

private fun unitOf(symbol: String, unit: String): String = symbol.ifEmpty {
    when (val word = unit.lowercase().trim()) {
        "hour", "hours", "hr", "hrs", "h" -> "hours"
        "minute", "minutes", "min", "mins" -> "minutes"
        "kilometre", "kilometres", "kilometer", "kilometers", "km" -> "km"
        "mile", "miles", "mi" -> "miles"
        "kilogram", "kilograms", "kilo", "kilos", "kg", "kgs" -> "kg"
        "lb", "lbs" -> "lb"
        "litre", "litres", "liter", "liters", "l" -> "litres"
        "metre", "metres", "meter", "meters", "m" -> "metres"
        "gram", "grams", "g" -> "g"
        "percent", "%" -> "%"
        "quid" -> "£"
        "°c", "c", "degrees" -> "°C"
        "cup" -> "cups"; "page" -> "pages"; "step" -> "steps"; "time" -> "times"; "point" -> "points"
        else -> word
    }
}

/** Things of which there can be several in a day, which add up. Of others the last one counts. */
private val addsUp = setOf("spend", "run", "walk", "drink", "eat", "read", "study", "work", "exercise", "step", "water", "cycle", "swim", "write", "practise", "revise").map { terms(it).firstOrNull() ?: it }.toSet()

private class Found(val at: Long, val day: LocalDate, val value: Double, val unit: String, val note: String)

/** What [name] was from day to day, or null when no number was ever written down for it. */
fun NoteMap.track(name: String, zone: ZoneId, days: ClosedRange<LocalDate>? = null): Track? {
    val wanted = terms(name).toSet().ifEmpty { return null }
    val found = notes.filter { it.file == null }.flatMap { note -> readingsIn(note, wanted, zone) }.filter { days == null || it.day in days }.ifEmpty { return null }
    val time = setOf("hours", "minutes")
    // Seven hours one day and 450 minutes the next are the same kind of thing.
    val same = if (found.all { it.unit in time } && found.map { it.unit }.toSet().size == 2) found.map { if (it.unit == "minutes") Found(it.at, it.day, it.value / 60, "hours", it.note) else it } else found
    val unit = same.map { it.unit }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
    val adds = wanted.any { it in addsUp }
    val each = same.filter { it.unit == unit || it.unit.isEmpty() }.groupBy { it.day }.toSortedMap().map { (day, some) ->
        val last = some.maxBy { it.at }
        Reading(day, if (adds) some.sumOf { it.value } else last.value, last.note)
    }
    return Track(name.trim().replaceFirstChar(Char::uppercase), unit, each)
}

private fun readingsIn(note: Note, wanted: Set<String>, zone: ZoneId): List<Found> {
    val title = note.title ?: note.text.lineSequence().first().trim(' ', '#')
    val made = Instant.ofEpochMilli(note.createdAtMs).atZone(zone).toLocalDate()
    // The note of a day is about that day, whenever it was written.
    val about = try { LocalDate.parse(title, DAY) } catch (_: DateTimeException) { made }
    val whole = title.startsWith(TRACKING, ignoreCase = true) && terms(title.drop(TRACKING.length)).toSet().containsAll(wanted)
    if (title.startsWith(TRACKING, ignoreCase = true) && !whole) return emptyList()
    if (!whole && terms(note.text).toSet().let { own -> wanted.any { it !in own } }) return emptyList()
    return note.text.lines().flatMapIndexed { index, line ->
        val dated = datedLine.matchEntire(line)
        val day = try { dated?.let { LocalDate.parse(it.groupValues[1]) } } catch (_: DateTimeException) { null } ?: about
        val words = if (dated == null) line else dated.groupValues[2]
        if (tick.matches(line)) return@flatMapIndexed emptyList()
        if (whole) return@flatMapIndexed if (dated == null) emptyList() else amounts.find(words)?.let { listOf(it.reading(note, day, index)) }.orEmpty()
        words.split(Regex("(?<=[.!?;])\\s+|,\\s+(?=\\p{L})|\\s+(?:and|but|then)\\s+(?=\\D)")).mapNotNull { clause ->
            if (terms(clause).toSet().let { own -> wanted.any { it !in own } }) return@mapNotNull null
            // "On 3 May I ran" and "ran at 7" hold no amount.
            val some = amounts.findAll(clause).filter { !months.containsMatchIn(clause.substring(it.range.last + 1)) && !(it.groupValues[4].isEmpty() && it.groupValues[1].isEmpty() && pattern("\\b(?:at|on|by|until|till|since|from|chapter|page|room|number|bus|in)\\s*$").containsMatchIn(clause.substring(0, it.range.first))) }.toList()
            // One with a unit says more than a bare number, and of several the nearest to the word counts.
            val at = clause.split(Regex("(?<=\\s)|(?=\\s)")).let { pieces -> var from = 0; pieces.firstNotNullOfOrNull { piece -> val here = from; from += piece.length; here.takeIf { terms(piece).any { it in wanted } } } ?: 0 }
            (some.filter { it.groupValues[4].isNotEmpty() || it.groupValues[1].isNotEmpty() }.ifEmpty { some }).minByOrNull { kotlin.math.abs(it.range.first - at) }?.takeIf { kotlin.math.abs(it.range.first - at) <= NEAR }?.reading(note, day, index)
        }
    }
}

private fun MatchResult.reading(note: Note, day: LocalDate, line: Int) =
    Found(note.updatedAtMs * 100 + minOf(line, 99), day, (groupValues[2].replace(",", "") + groupValues[3]).toDouble(), unitOf(groupValues[1], groupValues[4]), note.id)

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)
private const val NEAR = 40

/** What has numbers of several days: whatever the owner logs, and fields that come back. */
fun NoteMap.tracked(zone: ZoneId): List<Track> {
    val logged = notes.filter { it.file == null && it.title?.startsWith(TRACKING, ignoreCase = true) == true }.map { it.title!!.drop(TRACKING.length) }
    val fields = notes.flatMap { note -> fieldsOf(note).filterValues { value -> amounts.matchAt(value, 0) != null }.keys }.groupingBy { it }.eachCount().filter { it.value >= 3 }.keys
    return (logged + fields).distinctBy { terms(it).toSet() }.mapNotNull { track(it, zone) }.filter { it.readings.isNotEmpty() }.sortedByDescending { it.readings.last().day }
}

/** The track as a picture that Jarvis can draw, or null when there is only one day. Many days are drawn as weeks or months. */
fun Track.picture(): String? {
    val points = shown().ifEmpty { return null }
    if (points.size < 2) return null
    val name = name.replace('"', '\'')
    return "title $name\ntrend ${points.joinToString(", ") { (label, value) -> "\"$label\" ${BigDecimal(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}" }}${if (unit.isEmpty()) "" else " \"$unit\""}"
}

private val short = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

/** At most [MOST_POINTS], because more labels than that can't be read. */
private fun Track.shown(): List<Pair<String, Double>> {
    if (readings.size <= MOST_POINTS) return readings.map { it.day.format(short) to it.value }
    val weeks = readings.groupBy { it.day.minusDays(it.day.dayOfWeek.value - 1L) }
    if (weeks.size <= MOST_POINTS) return weeks.map { (monday, some) -> monday.format(short) to some.map { it.value }.average() }
    return readings.groupBy { YearMonth.from(it.day) }.entries.toList().takeLast(MOST_POINTS).map { (month, some) -> month.format(DateTimeFormatter.ofPattern("MMM yy", Locale.UK)) to some.map { it.value }.average() }
}

private const val MOST_POINTS = 14

/** "It went from 74 kg to 72.4 kg over 12 days. The average is 73.1 kg, the lowest 72.4 kg and the highest 74 kg." */
fun Track.told(): String {
    val first = readings.first()
    val last = readings.last()
    if (readings.size == 1) return "I found one number for $name: ${of(last.value)}, on ${last.day.format(DAY)}."
    val way = if (first.value == last.value) "It began and ended at ${of(first.value)}" else "It went from ${of(first.value)} on ${first.day.format(short)} to ${of(last.value)} on ${last.day.format(short)}"
    return "$way, over ${readings.size} days with a number. The average is ${of(average)}, the lowest ${of(readings.minOf { it.value })} and the highest ${of(readings.maxOf { it.value })}."
}

private const val WHEN = "(?:\\s+(?:for |over |in |during |from )?(?:the )?((?:my |this |last |past |since |between |from |in the last ).+|today|yesterday|(?:january|february|march|april|may|june|july|august|september|october|november|december)(?: \\d{4})?))?"
private val chart = pattern("^(?:(?:show|draw|make|give|plot|create)(?: me)? )?(?:a |the )?(?:line |bar )?(?:chart|graph|plot|tracker|trend) (?:of |for |with )?(my )?(.+?)$WHEN$")
private val changed = pattern("^(?:how (?:has|have|did|is|are) )(my )(.+?) (?:changed?|gone|going|been(?: going| doing)?|doing|developed)$WHEN$")
private val average = pattern("^(?:what(?:'s| is| was)|show me) (my )(?:average|mean|highest|lowest|best|total|latest|last) (.+?)$WHEN$")
private val log = pattern("^(?:log|track|record) (?:my )?(?:([\\p{L}][\\p{L} -]{1,30}?)(?: (?:at|as|of|is|was))?[ :]+)?([£$€]?\\d[\\d,.]*\\s*(?:/\\s*10|out of (?:10|ten)|[\\p{L}%°]+)?)(?: (?:of|for|on)? ?(?:my )?(?!today|yesterday)([\\p{L}][\\p{L} -]{1,30}?))?(?: (today|yesterday))?$")

class TrackerDesk internal constructor(private val notes: LinkedNotes) : Desk {
    /** Keeps [amount], such as "72.4 kg", for [day]. Throws [PartFailure] when it holds no number. */
    suspend fun log(name: String, amount: String, day: LocalDate = notes.now().toLocalDate()) {
        if (amounts.find(amount) == null) throw PartFailure("“${amount.trim()}” holds no number.")
        val title = trackTitle(tidy(name))
        val line = "- $day: ${tidy(amount)}"
        val list = notes.map().notes.lastOrNull { it.title.equals(title, ignoreCase = true) }
        if (list == null) notes.add(line, title) else notes.change(list.id) { text -> (text.lines() + line).sortedBy { datedLine.matchEntire(it)?.groupValues?.get(1) ?: "" }.joinToString("\n") }
    }

    override suspend fun command(ownerText: String): Outcome? {
        val text = closing.replace(tidy(opening.replace(ownerText.replace('’', '\'').trim(), "").trimEnd('.', '!', '?', ' ')), "").trim(' ', ',')
        log.find(text)?.let { found ->
            val name = found.groupValues[1].ifBlank { found.groupValues[3] }.trim()
            if (name.isEmpty() || amounts.find(found.groupValues[2]) == null || name.split(' ').size > 3) return null
            return logged(name, found.groupValues[2].trim(), notes.now().toLocalDate().let { if (found.groupValues[4].equals("yesterday", true)) it.minusDays(1) else it })
        }
        val asked = chart.find(text) ?: changed.find(text) ?: average.find(text) ?: return null
        val now = notes.now()
        val days = asked.groupValues[3].ifEmpty { null }?.let { rangeOf(it, now) ?: return null }
        val name = asked.groupValues[2].removeSuffix(" as a graph").removeSuffix(" as a chart")
        val map = notes.map()
        val track = map.track(name, now.zone, days)
        // "Draw a graph of y = 2x" and "a chart of the population" are for others, unless the owner tracks it.
        val own = asked.groupValues[1].isNotEmpty() || map.tracked(now.zone).any { terms(it.name).toSet() == terms(name).toSet() }
        if (track == null || !own) return if (track == null && own && chart.matches(text)) Outcome.Answered("I found no numbers for “$name”${if (days == null) "" else " in those days"} in your notes. Say, for example, “log $name 7”, and I’ll keep them.") else null
        return Outcome.Answered(track.told(), picture = track.picture())
    }

    private suspend fun logged(name: String, amount: String, day: LocalDate): Outcome = try {
        log(name, amount, day)
        val track = notes.map().track(name, notes.now().zone)
        val before = track?.readings?.dropLast(1)?.lastOrNull()
        Outcome.Succeeded("Logged: ${name.lowercase()}, $amount${if (day == notes.now().toLocalDate()) "" else " for ${day.format(DAY)}"}." + if (before == null) "" else " Before that it was ${track.of(before.value)}, on ${before.day.format(short)}.")
    } catch (failure: PartFailure) {
        Outcome.Failed(failure.message.orEmpty())
    }
}
