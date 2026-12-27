package dev.jarvis.astra63.core.actions

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** A length of time. Days are kept apart because a day is not always 24 hours when the clocks change. */
internal data class Span(val days: Long, val seconds: Long) {
    operator fun plus(other: Span) = Span(days + other.days, seconds + other.seconds)
    val length: Duration get() = Duration.ofDays(days).plusSeconds(seconds)
}

/** [definite] is false for "seven", which could be morning or evening. */
internal data class SpokenClock(val hour: Int, val minute: Int, val definite: Boolean = false)

internal enum class PartOfDay(val usual: LocalTime) {
    Morning(LocalTime.of(9, 0)), Afternoon(LocalTime.of(14, 0)), Evening(LocalTime.of(18, 0)), Night(LocalTime.of(20, 0)),

    /** "am" and "pm" on their own, as an answer to a question. */
    Am(LocalTime.of(9, 0)), Pm(LocalTime.of(14, 0)),
}

internal sealed interface SpokenDay {
    data class Offset(val days: Long) : SpokenDay
    data class Weekday(val day: DayOfWeek, val next: Boolean) : SpokenDay
    data class OnDate(val day: Int, val month: Month?) : SpokenDay
}

/** Everything the owner said about when. */
internal data class SpokenWhen(
    val after: Span? = null,
    val clock: SpokenClock? = null,
    val day: SpokenDay? = null,
    val part: PartOfDay? = null,
) {
    val empty get() = after == null && clock == null && day == null && part == null

    /** Fills the gaps in this time from an earlier, incomplete one. */
    fun completing(earlier: SpokenWhen) = when {
        after != null -> this
        else -> SpokenWhen(
            clock = clock ?: earlier.clock,
            day = day ?: earlier.day,
            part = part ?: earlier.part.takeIf { clock == null },
        )
    }
}

/** A time, and the position of the word after it. */
internal class Found<T>(val value: T, val end: Int)

private val quarterWords = setOf("past", "passed", "pass", "to", "2", "till", "til")
private val afterHour = setOf("past", "passed", "pass")
internal val months = Month.entries.associateBy { it.name.lowercase() }
private val weekdays = DayOfWeek.entries.associateBy { it.name.lowercase() }

private val namedDays = mapOf(
    listOf("christmas", "day") to SpokenDay.OnDate(25, Month.DECEMBER), listOf("christmas", "eve") to SpokenDay.OnDate(24, Month.DECEMBER),
    listOf("boxing", "day") to SpokenDay.OnDate(26, Month.DECEMBER), listOf("new", "years", "eve") to SpokenDay.OnDate(31, Month.DECEMBER),
    listOf("new", "years", "day") to SpokenDay.OnDate(1, Month.JANUARY),
)

private fun unitSpan(word: String?): Span? = when (word) {
    "second", "seconds", "sec", "secs" -> Span(0, 1)
    "minute", "minutes", "min", "mins", "minuet", "minuets" -> Span(0, 60)
    "hour", "hours", "hr", "hrs" -> Span(0, 3600)
    "day", "days" -> Span(1, 0)
    "week", "weeks" -> Span(7, 0)
    "fortnight" -> Span(14, 0)
    else -> null
}

private fun Span.times(amount: Double): Span? = when {
    amount < 0 || amount > 100_000 -> null
    days > 0 -> if (amount % 1.0 == 0.0) Span(days * amount.toLong(), 0) else Span(0, (days * amount * 86_400).toLong())
    else -> Span(0, Math.round(seconds * amount))
}

/** "10 minutes", "an hour and a half", "a quarter of an hour", "1 hour 30". */
internal fun List<String>.spanAt(from: Int): Found<Span>? {
    val first = pieceAt(from) ?: return null
    var total = first.value
    var end = first.end
    while (true) {
        val next = if (getOrNull(end) == "and") end + 1 else end
        val piece = pieceAt(next)
        // "an hour and a half" and "an hour and a quarter" borrow the unit before them.
        val fraction = if (piece != null || next == end) null else when {
            matches(next, "a", "half") -> 0.5 to next + 2
            matches(next, "half") -> 0.5 to next + 1
            matches(next, "a", "quarter") -> 0.25 to next + 2
            matches(next, "3", "quarters") -> 0.75 to next + 2
            else -> null
        }
        val lastUnit = unitSpan(getOrNull(end - 1))
        when {
            piece != null && piece.value.length < total.length -> { total += piece.value; end = piece.end }
            fraction != null && lastUnit != null -> {
                total += lastUnit.times(fraction.first) ?: return null
                end = fraction.second
            }
            // "1 hour 30", "an hour and 20" and "2 minutes 30", but not "an hour and 7 eggs"
            lastUnit != null && lastUnit.seconds >= 60 && getOrNull(next)?.toIntOrNull() in 1..59 &&
                getOrNull(next + 1) in setOf(null, "for", "from", "called", "to") -> {
                total += Span(0, lastUnit.seconds / 60 * this[next].toLong())
                end = next + 1
            }
            else -> return Found(total, end)
        }
    }
}

private fun List<String>.matches(from: Int, vararg expected: String) =
    expected.withIndex().all { (offset, word) -> getOrNull(from + offset) == word }

/** One amount with its unit. */
private fun List<String>.pieceAt(from: Int): Found<Span>? {
    fun amount(value: Double, unitAt: Int) = unitSpan(getOrNull(unitAt))?.times(value)?.let { Found(it, unitAt + 1) }
    val word = getOrNull(from) ?: return null
    val start = if (word == "a" || word == "an" || word == "1") from + 1 else from
    when (getOrNull(start)) {
        "half" -> {
            val unit = if (getOrNull(start + 1) == "of") start + 2 else start + 1
            return amount(0.5, if (getOrNull(unit) in setOf("a", "an", "1")) unit + 1 else unit)
        }
        "quarter" -> {
            var unit = if (getOrNull(start + 1) == "of") start + 2 else start + 1
            if (getOrNull(unit) in setOf("a", "an", "1")) unit++
            return amount(0.25, unit).takeIf { getOrNull(unit)?.startsWith("h") == true }
        }
        "couple" -> return amount(2.0, if (getOrNull(start + 1) == "of") start + 2 else start + 1)
    }
    if (word == "a" || word == "an") return amount(1.0, from + 1)
    if (matches(from, "3", "quarters", "of", "an", "hour")) return Found(Span(0, 2700), from + 5)
    val number = word.toDoubleOrNull() ?: return null
    // "600 hours" is six in the morning.
    if (number >= 100 && getOrNull(from + 1) == "hours") return null
    if (matches(from + 1, "and", "a", "half")) return amount(number + 0.5, from + 4)
    if (matches(from + 1, "and", "a", "quarter")) return amount(number + 0.25, from + 4)
    return amount(number, from + 1)
}

/** [bare] also accepts "7", "7 30" and "730", which are only times when something around them says so. */
internal fun List<String>.clockAt(from: Int, bare: Boolean): Found<SpokenClock>? {
    val word = getOrNull(from) ?: return null
    fun hour(at: Int) = getOrNull(at)?.toIntOrNull()?.takeIf { it in 1..12 }
    /** Adds "am", "o'clock" and similar endings. */
    fun finish(hour: Int, minute: Int, end: Int, certain: Boolean, definite: Boolean = false): Found<SpokenClock>? {
        var next = end
        var sure = certain
        if (getOrNull(next) == "oclock") { next++; sure = true }
        val half = getOrNull(next)?.takeIf { it == "am" || it == "pm" }
        if (half != null) { next++; sure = true }
        if (getOrNull(next) in setOf("sharp", "exactly")) next++
        if (!sure && !bare) return null
        val clock = when {
            hour > 12 || hour == 0 || definite && half == null -> SpokenClock(hour, minute, true)
            half == "am" -> SpokenClock(hour % 12, minute, true)
            half == "pm" -> SpokenClock(hour % 12 + 12, minute, true)
            else -> SpokenClock(hour, minute)
        }
        return Found(clock, next)
    }

    when (word) {
        "midnight" -> return Found(SpokenClock(0, 0, true), from + 1)
        "midday", "noon", "lunchtime" -> return Found(SpokenClock(12, 0, true), from + 1)
        "half", "have" -> {
            val at = if (getOrNull(from + 1) in afterHour) from + 2 else from + 1
            if (word == "have" && at == from + 1) return null
            return hour(at)?.let { finish(it, 30, at + 1, true) }
        }
    }
    Regex("(\\d{1,2}):(\\d{2})").matchEntire(word)?.let { match ->
        val (hour, minute) = match.destructured
        if (hour.toInt() > 23 || minute.toInt() > 59) return null
        return finish(hour.toInt(), minute.toInt(), from + 1, true, definite = hour.startsWith("0"))
    }

    // "quarter to 6", "20 to 6", "20 minutes past 6"
    val quarter = if (word == "a" && getOrNull(from + 1) == "quarter") from + 1 else from
    val minutes = if (getOrNull(quarter) == "quarter") 15 else word.toIntOrNull()?.takeIf { it in 1..59 }
    if (minutes != null) {
        val said = unitSpan(getOrNull(quarter + 1)) == Span(0, 60)
        val link = if (said) quarter + 2 else quarter + 1
        val target = hour(link + 1)
        val fixed = mapOf("midnight" to 24, "midday" to 12, "noon" to 12)[getOrNull(link + 1)]
        if (getOrNull(link) in quarterWords && fixed != null) {
            val total = fixed * 60 + if (getOrNull(link) in afterHour) minutes else -minutes
            return Found(SpokenClock(total / 60 % 24, total % 60, true), link + 2)
        }
        if (getOrNull(link) in quarterWords && target != null && (said || minutes % 5 == 0) &&
            unitSpan(getOrNull(link + 2)) == null
        ) {
            return if (getOrNull(link) in afterHour) finish(target, minutes, link + 2, true)
            else finish(if (target == 1) 12 else target - 1, 60 - minutes, link + 2, true)
        }
    }

    if (word.length in 3..4) word.toIntOrNull()?.let { digits ->
        if (digits / 100 > 23 || digits % 100 > 59) return null
        return finish(
            digits / 100, digits % 100, if (getOrNull(from + 1) == "hours") from + 2 else from + 1,
            certain = getOrNull(from + 1) == "hours", definite = word.startsWith("0") || getOrNull(from + 1) == "hours",
        )
    }
    val hour = word.toIntOrNull()?.takeIf { it in 0..23 && word.length <= 2 } ?: return null
    val next = getOrNull(from + 1)
    if (unitSpan(next) != null) return null
    if (next in setOf("oh", "o", "0")) {
        getOrNull(from + 2)?.toIntOrNull()?.takeIf { it in 1..9 }?.let { return finish(hour, it, from + 3, false) }
    }
    next?.toIntOrNull()?.takeIf { it in 10..59 && next.length == 2 && unitSpan(getOrNull(from + 2)) == null }
        ?.let { return finish(hour, it, from + 2, false) }
    if (hour == 0) return null
    return finish(hour, 0, from + 1, false)
}

internal fun List<String>.dayAt(from: Int): Found<SpokenDay>? {
    val word = getOrNull(from) ?: return null
    if (matches(from, "the", "day", "after", "tomorrow")) return Found(SpokenDay.Offset(2), from + 4)
    if (matches(from, "day", "after", "tomorrow")) return Found(SpokenDay.Offset(2), from + 3)
    if (matches(from, "to", "morrow") || matches(from, "2", "morrow")) return Found(SpokenDay.Offset(1), from + 2)
    if (word == "today") return Found(SpokenDay.Offset(0), from + 1)
    if (word in setOf("tomorrow", "tomorow", "tommorow", "tommorrow")) return Found(SpokenDay.Offset(1), from + 1)

    val next = word == "next"
    val at = if (next || word == "this" || word == "coming") from + 1 else from
    weekdays[getOrNull(at)]?.let { return Found(SpokenDay.Weekday(it, next), at + 1) }

    for ((name, date) in namedDays) {
        val length = name.size
        if (from + length <= size && subList(from, from + length) == name) return Found(date, from + length)
    }

    // "the 25th of December", "December 25th", "25 December"
    val start = if (word == "the") from + 1 else from
    fun dayOfMonth(at: Int): Found<Int>? {
        val text = getOrNull(at) ?: return null
        val number = text.removeSuffix("th").toIntOrNull()
        val spoken = when {
            text == "second" -> 2 to at + 1
            number == 20 && getOrNull(at + 1) == "second" -> 22 to at + 2
            number != null && number in 1..31 -> number to at + 1
            else -> return null
        }
        return Found(spoken.first, spoken.second)
    }
    dayOfMonth(start)?.let { day ->
        val monthAt = if (getOrNull(day.end) == "of") day.end + 1 else day.end
        months[getOrNull(monthAt)]?.let { return Found(SpokenDay.OnDate(day.value, it), monthAt + 1) }
        // Without a month, only "the 25th" is clearly a date.
        if (word == "the" && this[start].endsWith("th")) return Found(SpokenDay.OnDate(day.value, null), day.end)
    }
    months[word]?.let { month ->
        val day = dayOfMonth(if (getOrNull(from + 1) == "the") from + 2 else from + 1) ?: return null
        return Found(SpokenDay.OnDate(day.value, month), day.end)
    }
    return null
}

private fun partOfDay(word: String?) = when (word) {
    "morning", "mourning" -> PartOfDay.Morning
    "afternoon" -> PartOfDay.Afternoon
    "evening" -> PartOfDay.Evening
    "night" -> PartOfDay.Night
    else -> null
}

private val links = setOf("at", "on", "by", "around", "about", "for", "in", "the", "this", "of", "oh", "4")

/**
 * The longest run of time words starting at [from], such as "tomorrow at half 7 in the morning".
 * [bare] accepts a plain number as an hour straight away. After "at" or "by" one is always accepted.
 */
internal fun List<String>.whenAt(from: Int, bare: Boolean = false): Found<SpokenWhen>? {
    var said = SpokenWhen()
    var end = from
    var next = from
    var expectsHour = bare
    while (next < size) {
        val word = this[next]
        val before = getOrNull(next - 1).takeIf { next > from }
        val span = if (said.after == null && said.clock == null) spanAt(next) else null
        val inSpan = span != null && (before in setOf("in", "for") || bare ||
            matches(span.end, "from", "now") || getOrNull(span.end) == "time")
        val clock = if (said.clock == null && said.after == null && !inSpan) clockAt(next, expectsHour) else null
        val day = if (said.day == null && said.after == null && clock == null && !inSpan) dayAt(next) else null
        val part = if (said.part == null && said.after == null) partOfDay(word) else null
        when {
            inSpan -> {
                // "In 2 days at 5" names a day. "In 2 days" is a length.
                val names = span!!.value.seconds == 0L && getOrNull(span.end) == "at" && said.day == null
                said = if (names) said.copy(day = SpokenDay.Offset(span.value.days)) else said.copy(after = span.value)
                end = if (matches(span.end, "from", "now")) span.end + 2
                    else if (getOrNull(span.end) == "time") span.end + 1 else span.end
            }
            // A day of the month beats an hour in "on the 25th", and an hour beats a day in "at 7".
            clock != null && (dayAt(next)?.end ?: 0) <= clock.end -> {
                said = said.copy(clock = clock.value)
                end = clock.end
            }
            clock != null || day != null -> {
                val found = day ?: dayAt(next)!!
                if (said.day != null) break
                said = said.copy(day = found.value)
                end = found.end
            }
            said.after == null && said.part == null && word in setOf("tonight", "2night") -> {
                if (said.day != null) break
                said = said.copy(day = SpokenDay.Offset(0), part = PartOfDay.Night)
                end = next + 1
            }
            part != null && (before in setOf("the", "this", "at") || said.day != null || said.clock != null) -> {
                val today = before == "this" && said.day == null
                said = said.copy(part = part, day = if (today) SpokenDay.Offset(0) else said.day)
                end = next + 1
            }
            word in links && said.after == null && (word != "4" || bare) -> {
                expectsHour = word in setOf("at", "by", "around", "about", "4") || bare && word != "in"
                next++
                continue
            }
            else -> break
        }
        next = end
        expectsHour = false
    }
    return if (said.empty) null else Found(said, end)
}

/** Reads the whole reply to a question about time, such as "seven", "the morning" or "tomorrow at 8". */
internal fun Spoken.answerWhen(): SpokenWhen? {
    if (tokens == listOf("am")) return SpokenWhen(part = PartOfDay.Am)
    if (tokens == listOf("pm")) return SpokenWhen(part = PartOfDay.Pm)
    partOfDay(tokens.singleOrNull())?.let { return SpokenWhen(part = it) }
    return tokens.whenAt(0, bare = true)?.takeIf { it.end == size }?.value
}

internal enum class Use { Wake, Alarm, Reminder }

internal sealed interface Settled {
    /** [note] explains a clock change that affects this time. */
    data class At(val time: ZonedDateTime, val note: String? = null) : Settled
    data class Either(val options: List<ZonedDateTime>) : Settled
    data class Unclear(val question: String) : Settled
}

/** Turns what the owner said into one moment, or says what is still unclear. */
internal fun SpokenWhen.settle(use: Use, now: ZonedDateTime): Settled {
    after?.let {
        val time = now.plusDays(it.days).plusSeconds(it.seconds)
        return if (time.isAfter(now)) Settled.At(time) else Settled.Unclear("How long from now?")
    }
    val today = now.toLocalDate()
    val dates = day?.dates(today, now)
    if (dates != null && dates.isEmpty()) return Settled.Unclear("I can’t find that date in the next year. Which day do you mean?")
    val spoken = clock ?: part?.usual?.let { SpokenClock(it.hour, it.minute, true) }
        ?: return Settled.Unclear(if (dates == null) "What time?" else "What time ${dayName(dates.first(), today)}?")

    // Each reading is a time and whether it falls after midnight at the end of a "night".
    val readings: List<Pair<LocalTime, Boolean>> = when {
        spoken.definite && clock == null -> listOf(LocalTime.of(spoken.hour, spoken.minute) to false)
        else -> {
            val hours = when {
                spoken.definite -> listOf(spoken.hour)
                part == PartOfDay.Morning || part == PartOfDay.Am -> listOf(spoken.hour % 12)
                part == PartOfDay.Night -> listOf(if (spoken.hour == 12 || spoken.hour < 6) spoken.hour % 12 else spoken.hour + 12)
                part == PartOfDay.Evening && spoken.hour == 12 -> listOf(0)
                part != null -> listOf(spoken.hour % 12 + 12)
                else -> listOf(spoken.hour % 12, spoken.hour % 12 + 12)
            }
            // "Midnight tonight" and "one o'clock on Friday night" belong to the next calendar day.
            hours.map { hour ->
                val late = hour < 6 && (part == PartOfDay.Night || part == PartOfDay.Evening || clock?.isMidnight == true)
                LocalTime.of(hour, spoken.minute) to (late && !(now.hour < 5 && dates == listOf(today) && clock?.isMidnight != true))
            }
        }
    }
    val zone = now.zone
    // One list for each possible day, holding the readings that are still to come.
    val days = if (dates == null) {
        listOf(readings.map { (time, _) ->
            val sameDay = ZonedDateTime.of(today, time, zone)
            if (sameDay.isAfter(now)) sameDay else ZonedDateTime.of(today.plusDays(1), time, zone)
        }.sorted())
    } else {
        dates.map { date ->
            readings.map { (time, late) -> ZonedDateTime.of(if (late) date.plusDays(1) else date, time, zone) }
                .filter { it.isAfter(now) }
        }.filter { it.isNotEmpty() }
    }
    val options = days.flatMap { if (dates == null) it.likely(use, now) else it.usual(use) }
    if (options.isEmpty()) {
        // "Friday at 9", said at 10 on a Friday, means next week.
        if (day is SpokenDay.Weekday) return copy(day = SpokenDay.Offset(7)).settle(use, now)
        return Settled.Unclear(if (clock == null) "What time should I use?" else "That time has already passed. What time should I use?")
    }
    val time = options.singleOrNull() ?: return Settled.Either(options.take(2))
    return Settled.At(time, clockChange(time, readings.map { it.first }))
}

private val SpokenClock.isMidnight get() = definite && hour == 0 && minute == 0

/** With no day given, keeps the readings that make sense from now. More than one means Jarvis must ask. */
private fun List<ZonedDateTime>.likely(use: Use, now: ZonedDateTime): List<ZonedDateTime> {
    fun hoursAway(time: ZonedDateTime) = Duration.between(now, time).toMinutes() / 60.0
    val kept = when (use) {
        Use.Wake -> filter { hoursAway(it) <= 4 || it.hour in 5..11 || it.hour in 3..4 && hoursAway(it) <= 10 }
        Use.Alarm -> filter { hoursAway(it) <= 6 || it.hour in 5..11 || it.hour > 11 && hoursAway(it) <= 12 }
        Use.Reminder -> {
            val soonest = first()
            val awake = firstOrNull { it.hour in 7..23 }
            // "At eleven", said in the afternoon, could be tonight or tomorrow morning.
            if (soonest.hour >= 22 && hoursAway(soonest) > 3) this else filter { it == awake || hoursAway(it) <= 3 }
        }
    }
    return kept.ifEmpty { this }
}

/** With a day given, "seven" is a morning alarm, and "three" is an afternoon reminder. */
private fun List<ZonedDateTime>.usual(use: Use): List<ZonedDateTime> {
    if (size < 2) return this
    val (early, late) = this
    val morning = when (use) {
        Use.Wake -> if (early.hour in 1..2) null else early.hour in 3..11
        Use.Alarm -> early.hour in 5..11
        Use.Reminder -> if (early.hour == 7) null else early.hour in 8..11
    } ?: return this
    return listOf(if (morning) early else late)
}

internal fun SpokenDay.dates(today: LocalDate, now: ZonedDateTime): List<LocalDate> = when (this) {
    // Just after midnight, "tomorrow" often means after the next sleep.
    is SpokenDay.Offset -> if (days == 1L && now.hour < 4) listOf(today, today.plusDays(1)) else listOf(today.plusDays(days))
    is SpokenDay.Weekday -> {
        if (next) {
            val first = today.with(TemporalAdjusters.next(day))
            // "Next Friday", said on a Tuesday, means different weeks to different people.
            if (first.dayOfWeek > today.dayOfWeek) listOf(first, first.plusWeeks(1)) else listOf(first)
        } else listOf(today.with(TemporalAdjusters.nextOrSame(day)))
    }
    is SpokenDay.OnDate -> {
        val months = (0L..12L).map { today.withDayOfMonth(1).plusMonths(it) }
            .filter { (month == null || it.month == month) && day <= it.lengthOfMonth() }
        listOfNotNull(months.map { it.withDayOfMonth(day) }.firstOrNull { !it.isBefore(today) })
    }
}

private fun clockChange(time: ZonedDateTime, asked: List<LocalTime>): String? = when {
    time.toLocalTime() !in asked -> "The clocks go forward then, so the time you asked for doesn’t exist."
    time.zone.rules.getValidOffsets(time.toLocalDateTime()).size > 1 ->
        "The clocks go back then, so I’ll use the first ${timeName(time.toLocalTime())}."
    else -> null
}

/** Matches an answer against the times Jarvis offered: "the morning", "tomorrow", "the first one" or "7 pm". */
internal fun List<ZonedDateTime>.pick(answer: Spoken, now: ZonedDateTime): ZonedDateTime? {
    val words = answer.tokens.filterNot { it in setOf("the", "one", "1", "please", "i", "mean", "meant", "um", "uh") }
    if (words.singleOrNull() in setOf("1th", "earlier", "sooner", "earliest")) return first()
    if (words.singleOrNull() in setOf("second", "later", "latter", "last", "latest")) return last()
    return answer.answerWhen()?.let { pick(it, now) }
}

internal fun List<ZonedDateTime>.pick(said: SpokenWhen, now: ZonedDateTime): ZonedDateTime? {
    if (said.after != null) return null
    return filter { option ->
        val date = option.toLocalDate()
        val hour = option.hour
        val rightClock = said.clock?.let {
            it.minute == option.minute && if (it.definite) it.hour == hour else it.hour % 12 == hour % 12
        } ?: true
        val rightPart = when (said.part) {
            PartOfDay.Morning, PartOfDay.Am -> hour < 12
            PartOfDay.Afternoon, PartOfDay.Evening, PartOfDay.Pm -> hour >= 12
            PartOfDay.Night -> hour >= 18 || hour < 5
            null -> true
        }
        val rightDay = when (val day = said.day) {
            is SpokenDay.Offset -> date == now.toLocalDate().plusDays(day.days)
            is SpokenDay.Weekday -> date.dayOfWeek == day.day && !day.next
            is SpokenDay.OnDate -> date.dayOfMonth == day.day && (day.month == null || date.month == day.month)
            null -> true
        }
        rightClock && rightPart && rightDay
    }.singleOrNull()
}
