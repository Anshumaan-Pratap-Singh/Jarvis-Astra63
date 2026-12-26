package dev.jarvis.astra63.core.actions

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.Period
import java.time.Year
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

/*
 * "How many days until Christmas?", "What day is the 14th of February?", "What time is it in Tokyo?". A small language
 * model can't count days and doesn't know what time it is, and it needs seconds to be wrong. The phone knows all of it.
 */

/** A day that has a name, or that was named by its date. */
private class Named(val date: LocalDate, val name: String? = null) {
    /** "Friday 25 December", but without the weekday when the name already says it, as in "Good Friday". */
    fun written(today: LocalDate) = date.written(today).let { if (name != null && it.substringBefore(' ') in name) it.substringAfter(' ') else it }
}

private fun easter(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val m = (a + 11 * h + 22 * l) / 451
    return LocalDate.of(year, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1)
}

private fun nth(count: Int, day: DayOfWeek, year: Int, month: Month) = LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(count, day))

private class Feast(val name: String, vararg val said: String, val on: (Int) -> LocalDate)

private val feasts = listOf(
    Feast("Christmas", "christmas", "xmas", "christmas day", "xmas day") { LocalDate.of(it, 12, 25) },
    Feast("Christmas Eve", "christmas eve", "xmas eve") { LocalDate.of(it, 12, 24) },
    Feast("Boxing Day", "boxing day") { LocalDate.of(it, 12, 26) },
    Feast("New Year’s Eve", "new years eve") { LocalDate.of(it, 12, 31) },
    Feast("New Year’s Day", "new years day", "new year", "new years") { LocalDate.of(it, 1, 1) },
    Feast("Halloween", "halloween") { LocalDate.of(it, 10, 31) },
    Feast("Bonfire Night", "bonfire night", "guy fawkes night", "fireworks night") { LocalDate.of(it, 11, 5) },
    Feast("Valentine’s Day", "valentines day", "valentines", "valentine day") { LocalDate.of(it, 2, 14) },
    Feast("St Patrick’s Day", "st patricks day", "saint patricks day") { LocalDate.of(it, 3, 17) },
    Feast("April Fools’ Day", "april fools day", "april fools") { LocalDate.of(it, 4, 1) },
    Feast("Burns Night", "burns night") { LocalDate.of(it, 1, 25) },
    Feast("Easter", "easter", "easter sunday", "easter day") { easter(it) },
    Feast("Good Friday", "good friday") { easter(it).minusDays(2) },
    Feast("Easter Monday", "easter monday") { easter(it).plusDays(1) },
    Feast("Pancake Day", "pancake day", "shrove tuesday") { easter(it).minusDays(47) },
    Feast("Ash Wednesday", "ash wednesday") { easter(it).minusDays(46) },
    Feast("Mother’s Day in the UK", "mothers day", "mothering sunday", "mothers day in the uk") { easter(it).minusDays(21) },
    Feast("Mother’s Day in the US", "mothers day in the us", "mothers day in america") { nth(2, DayOfWeek.SUNDAY, it, Month.MAY) },
    Feast("Father’s Day", "fathers day") { nth(3, DayOfWeek.SUNDAY, it, Month.JUNE) },
    Feast("Thanksgiving", "thanksgiving", "thanksgiving day") { nth(4, DayOfWeek.THURSDAY, it, Month.NOVEMBER) },
    Feast("Black Friday", "black friday") { nth(4, DayOfWeek.THURSDAY, it, Month.NOVEMBER).plusDays(1) },
)

private val yearSaid = Regex("(.+?) (?:(this|next|last) year|(?:in |of )?(?:the year )?((?:1[5-9]|2[01])\\d\\d)|(?:in )?(19|20) (\\d\\d)|(?:in )?(2) thousand(?: and (\\d{1,2}))?)")

/** The day that all of [text] names. Without a year it is the next one, or the last one when it is [past]. */
private fun named(text: String, now: ZonedDateTime, past: Boolean): Named? {
    val today = now.toLocalDate()
    val match = yearSaid.matchEntire(text)
    val year = match?.destructured?.let { (_, which, whole, first, second, thousand, more) ->
        when (which) { "this" -> today.year; "next" -> today.year + 1; "last" -> today.year - 1; else -> if (thousand.isEmpty()) whole.ifEmpty { first + second }.toInt() else 2000 + (more.toIntOrNull() ?: 0) }
    }
    val said = (match?.groupValues?.get(1) ?: text).removePrefix("on ").split(' ')
    fun yearly(on: (Int) -> LocalDate?): LocalDate? {
        if (year != null) return on(year)
        val years = if (past) today.year downTo today.year - 8 else today.year..today.year + 8
        return years.firstNotNullOfOrNull { one -> on(one)?.takeIf { if (past) it < today else it >= today } }
    }

    val words = said.joinToString(" ").removePrefix("the ").removePrefix("next ")
    feasts.firstOrNull { words in it.said }?.let { feast -> return yearly(feast.on)?.let { Named(it, feast.name) } }
    if (year == null) when (said.joinToString(" ").removePrefix("the ")) {
        "weekend", "this weekend" -> return Named(if (today.dayOfWeek >= DayOfWeek.SATURDAY) today else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)), "The weekend")
        "end of the year" -> return Named(LocalDate.of(today.year, 12, 31), "The end of the year")
        "end of the month" -> return Named(today.with(TemporalAdjusters.lastDayOfMonth()), "The end of the month")
        "next year" -> return Named(LocalDate.of(today.year + 1, 1, 1))
        "next month" -> return Named(today.plusMonths(1).withDayOfMonth(1))
    }
    val day = said.dayAt(0)?.takeIf { it.end == said.size }?.value ?: return null
    if (day is SpokenDay.OnDate && day.month != null) {
        return yearly { one -> if (day.day <= day.month.length(Year.isLeap(one.toLong()))) LocalDate.of(one, day.month, day.day) else null }?.let { Named(it) }
    }
    if (year != null) return null
    if (past) return when (day) {
        is SpokenDay.Weekday -> Named(today.with(TemporalAdjusters.previous(day.day)))
        is SpokenDay.OnDate -> (0L..12L).map { today.withDayOfMonth(1).minusMonths(it) }.firstOrNull { day.day <= it.lengthOfMonth() && it.withDayOfMonth(day.day) < today }?.let { Named(it.withDayOfMonth(day.day)) }
        else -> null
    }
    return day.dates(today, now).firstOrNull()?.let { Named(it) }
}

private val dated = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
private val datedInYear = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)
private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.UK)

/** "Friday 5 March", with the year when it could be another one. */
private fun LocalDate.written(today: LocalDate) = format(if (year == today.year || ChronoUnit.DAYS.between(today, this) in 0..300) dated else datedInYear)

private fun counted(count: Long, unit: String) = "%,d %s".format(Locale.UK, count, if (count == 1L) unit else unit + "s")

/** How far two days are apart, in the unit that was asked for. */
private fun apart(from: LocalDate, to: LocalDate, unit: String): String {
    val days = ChronoUnit.DAYS.between(from, to)
    fun and(count: Long, name: String, rest: Long) = listOfNotNull(counted(count, name).takeIf { count > 0 }, counted(rest, "day").takeIf { rest > 0 }).joinToString(" and ")
    return when {
        unit.startsWith("year") || unit == "long" && days >= 730 -> Period.between(from, to).let { period ->
            listOfNotNull(counted(period.years.toLong(), "year").takeIf { period.years > 0 }, counted(period.months.toLong(), "month").takeIf { period.months > 0 }, counted(period.days.toLong(), "day").takeIf { period.days > 0 }).spokenList()
        }
        unit.startsWith("month") -> Period.between(from, to).let { and(it.toTotalMonths(), "month", it.days.toLong()) }
        unit.startsWith("week") || unit == "long" && days >= 14 -> and(days / 7, "week", days % 7)
        unit.startsWith("sleep") -> counted(days, "sleep")
        else -> counted(days, "day")
    }
}

private const val UNIT = "(long|many (?:days|weeks|months|years|sleeps|hours|minutes|seconds))"
private val until = Regex("how $UNIT(?: (?:more|is|it|there|are|left|do|we|i|have|to|go|will|be|got|wait))* (?:until|till|til|will|before|to|2) (?:it is |its |we get to )?(.+)")
private val since = Regex("how $UNIT(?: (?:is|it|has|its|been|have|there|passed|gone|by))* since (.+)")
private val ago = Regex("how $UNIT ago (?:was|is) (.+)")
private val far = Regex("how far (?:away |off )?(?:is|are) (.+?)(?: away| off)?")

private fun Spoken.untilThen(now: ZonedDateTime): String? {
    val today = now.toLocalDate()
    val match = until.matchEntire(text)
    val unit = match?.groupValues?.get(1)?.removePrefix("many ") ?: "long"
    val target = match?.groupValues?.get(2) ?: far.matchEntire(text)?.groupValues?.get(1) ?: return null
    val day = named(target, now, past = false)
    if (day != null) {
        val days = ChronoUnit.DAYS.between(today, day.date)
        val name = day.name ?: day.date.written(today)
        if (days < 0) return "${name.sentence()} was ${counted(-days, "day")} ago."
        if (days == 0L) return if (day.name == null) "That’s today." else if (day.name == "The weekend") "It’s the weekend now." else "${day.name} is today."
        val hours = Regex("(hour|minute|second)s").matchEntire(unit)?.groupValues?.get(1)
        if (days == 1L && hours == null) return if (day.name == null) "That’s tomorrow." else "${day.name} is tomorrow."
        val length = if (hours == null) apart(today, day.date, unit) else inUnits(Duration.between(now, day.date.atStartOfDay(now.zone)), hours)
        return "It’s $length until ${name.replaceFirst("The ", "the ")}${if (day.name == null) "" else ", on ${day.written(today)}"}."
    }
    val time = target.split(' ').whenAt(0, bare = true)?.takeIf { it.end == target.split(' ').size && it.value.after == null && it.value.clock != null }?.value ?: return null
    val clock = time.clock!!
    val at = if (!clock.definite && time.day == null && time.part == null) {
        listOf(clock.hour % 12, clock.hour % 12 + 12).flatMap { hour -> (0L..1L).map { now.toLocalDate().plusDays(it).atTime(hour, clock.minute).atZone(now.zone) } }.filter { it > now }.min()
    } else when (val settled = time.settle(Use.Alarm, now)) {
        is Settled.At -> settled.time
        is Settled.Either -> settled.options.first()
        is Settled.Unclear -> return null
    }
    val length = Duration.between(now, at)
    val written = Regex("(minute|second)s").matchEntire(unit)?.let { inUnits(length, it.groupValues[1]) } ?: remainingName(length.toMillis())
    return "It’s $written until ${momentName(at, now).removeSuffix(" today")}."
}

/** All of [length] in one unit, rounded up as people do: 3 minutes before the hour is 3 minutes, even after 20 seconds. */
private fun inUnits(length: Duration, unit: String): String {
    val size = when (unit) { "hour" -> 3600L; "minute" -> 60L; else -> 1L }
    return counted((length.seconds + size - 1) / size, unit)
}

private fun Spoken.sinceThen(now: ZonedDateTime): String? {
    val match = since.matchEntire(text) ?: ago.matchEntire(text) ?: return null
    val unit = match.groupValues[1].removePrefix("many ")
    if (unit in setOf("hours", "minutes", "seconds")) return null
    val today = now.toLocalDate()
    val day = named(match.groupValues[2], now, past = true) ?: return null
    if (day.date >= today) return if (day.date == today) "That’s today." else null
    val length = apart(day.date, today, unit)
    val written = day.date.written(today).let { if (day.date.year == today.year) it else day.date.format(datedInYear) }
    if (ago.matches(text)) return "${length.sentence()} ago, on $written."
    return "It’s been $length since ${if (day.name == null) written else "${day.name}, which was on $written"}."
}

private val dayOf = Regex("(?:do you know )?(?:what|which) (?:day|weekday)(?: of the week)? (is|was|will|does|did) (?:it be on |it on |it be )?(.+?)(?: be| fall| land| fall on| land on| be on| on)?")
private val dateOf = Regex("(?:what|which) (?:date|day) (is|was|will be) (?:it )?(.+)|(?:whats|what is|what was) the date (?:on |of |for )?(.+)|(?:when (is|was)|whens) (.+)")
private val onWeekday = Regex("(?:on )?(?:(this|next|last|the next|coming|this coming) )?(${DayOfWeek.entries.joinToString("|") { it.name.lowercase() }})")

private fun Spoken.dayOfDate(now: ZonedDateTime): String? {
    val today = now.toLocalDate()
    dateOf.matchEntire(text)?.let { match ->
        val said = match.groupValues[2] + match.groupValues[3] + match.groupValues[5]
        val past = match.groupValues[1] == "was" || match.groupValues[4] == "was" || text.startsWith("what was")
        if (match.groupValues[5].isEmpty()) onWeekday.matchEntire(said)?.let { found ->
            val (which, name) = found.destructured
            val day = DayOfWeek.valueOf(name.uppercase(Locale.ROOT))
            val called = day.name.lowercase().sentence()
            if (which == "last" || past) return "Last $called was ${today.with(TemporalAdjusters.previous(day)).written(today).substringAfter(' ')}."
            val first = today.with(TemporalAdjusters.next(day))
            val after = first.plusWeeks(1).written(today).substringAfter(' ')
            // "Next Friday", said on a Tuesday, means different weeks to different people.
            if (which == "next" && day > today.dayOfWeek) return "This $called is ${first.written(today).substringAfter(' ')}, and the one after it is $after."
            return "${if (which == "next") "Next $called" else called} is ${first.written(today).substringAfter(' ')}."
        }
        val day = named(said, now, past)
        if (day?.name != null && !day.name.startsWith("The ")) return "${day.name} ${if (day.date < today) "was" else "is"} on ${day.written(today)}."
    }
    val match = dayOf.matchEntire(text) ?: return null
    val day = named(match.groupValues[2], now, past = match.groupValues[1] in setOf("was", "did")) ?: return null
    val verb = if (day.date < today) "was" else "is"
    if (day.name != null) return "${day.name} $verb on ${day.written(today)}."
    val written = day.date.format(if (day.date.year == today.year) dated else datedInYear).substringAfter(' ')
    return "$written $verb a ${day.date.format(weekday)}."
}

/** "3 weeks", "an hour and a half" or "2 months", with everything left over after it. */
private fun shifted(words: List<String>, now: ZonedDateTime, back: Boolean): Pair<ZonedDateTime, List<String>>? {
    val sign = if (back) -1L else 1L
    words.spanAt(0)?.let { found -> return now.plusDays(sign * found.value.days).plusSeconds(sign * found.value.seconds) to words.drop(found.end) }
    val count = words.firstOrNull()?.let { if (it == "a" || it == "an") 1L else it.toLongOrNull() }?.takeIf { it in 1..1000 } ?: return null
    val moved = when (words.getOrNull(1)) { "month", "months" -> now.plusMonths(sign * count); "year", "years" -> now.plusYears(sign * count); else -> return null }
    return moved to words.drop(2)
}

private val later = Regex("(?:(what time|what day(?: of the week)?|what date|whats the time|whats the date|what is the time|what is the date|what will the (?:time|date|day) be|what was the (?:time|date|day)) ?(?:will it be|is it|was it|will be|is|was|will)?|whats|what is|what was) (?:in )?(\\S+ .+?)")

private fun Spoken.shifted(now: ZonedDateTime): String? {
    val match = later.matchEntire(text) ?: return null
    val (asked, said) = match.destructured
    val words = said.split(' ')
    val back = words.last() == "ago"
    val (moment, rest) = shifted(words, now, back) ?: return null
    val end = rest.joinToString(" ")
    if (end != "ago" && end != "from now" && end != "from today" && end != "later" && !(end in setOf("", "time") && Regex(".* in ${Regex.escape(said)}").matches(text))) return null
    if (asked.isEmpty() && end in setOf("", "later")) return null
    // Whole days are asked for as a date, and hours and minutes as a time.
    val whole = moment.toLocalTime() == now.toLocalTime()
    if ("time" in asked || asked.isEmpty() && !whole) return "It ${if (back) "was" else "will be"} ${momentName(moment, now).removeSuffix(" today")}."
    return "${if (back) "That was" else "That’s"} ${moment.toLocalDate().written(now.toLocalDate())}."
}

private const val NOW = "(?: right now| now| currently| at the moment| right this minute)?"
private val timeThere = Regex("(?:(?:whats|what is|tell me|give me|do you know) the (?:current |local |exact )?time|what time is(?: it)?|what time it is|what time are they on|(?:the )?(?:current |local )?time)$NOW (?:over )?in (.+?)$NOW")
private val dayThere = Regex("(?:(?:whats|what is|tell me) the (?:current )?(?:date|day)|what (?:day|date) is it)$NOW in (.+?)$NOW")
private val between = Regex("(?:whats |what is |tell me )?the time difference (?:(?:between|from) (.+) (?:and|to)|with|to|in|for|between here and|between us and) (.+)|how (?:many hours|far) (ahead|behind) (?:is|are) (.+)")

private fun Spoken.elsewhere(now: ZonedDateTime): String? {
    timeThere.matchEntire(text)?.let { match ->
        val place = placeCalled(match.groupValues[1]) ?: return null
        val times = place.zones.map { (city, zone) -> city to now.withZoneSameInstant(zone) }
        fun clock(time: ZonedDateTime): String = timeName(time.toLocalTime()) + if (time.toLocalDate() == now.toLocalDate()) "" else " on ${time.format(weekday)}"
        if (times.size > 1) return "It’s " + times.map { (city, time) -> "${clock(time)} in $city" }.spokenList() + "."
        val time = times.single().second
        return "It’s ${clock(time)} in ${place.name}, ${difference(time, now)?.let { "$it you" } ?: "the same as here"}."
    }
    dayThere.matchEntire(text)?.let { match ->
        val place = placeCalled(match.groupValues[1])?.takeIf { it.zones.size == 1 } ?: return null
        return "It’s ${now.withZoneSameInstant(place.zones.single().second).toLocalDate().written(now.toLocalDate())} in ${place.name}."
    }
    between.matchEntire(text)?.let { match ->
        val here = match.groupValues[1].takeIf { it.isNotEmpty() && it != "here" }?.let { placeCalled(it)?.takeIf { place -> place.zones.size == 1 } ?: return null }
        val there = placeCalled(match.groupValues[2] + match.groupValues[4])?.takeIf { it.zones.size == 1 } ?: return null
        val difference = difference(now.withZoneSameInstant(there.zones.single().second), here?.let { now.withZoneSameInstant(it.zones.single().second) } ?: now)
        return "${there.name.sentence()} ${if (difference == null) "has the same time as" else "is $difference"} ${here?.name ?: "you"}."
    }
    return null
}

/** "5 hours 30 minutes ahead of", or null when both clocks show the same. */
private fun difference(there: ZonedDateTime, here: ZonedDateTime): String? {
    val seconds = there.offset.totalSeconds - here.offset.totalSeconds
    if (seconds == 0) return null
    return "${lengthName(Duration.ofSeconds(abs(seconds).toLong()))} ${if (seconds > 0) "ahead of" else "behind"}"
}

private val monthLength = Regex("how many days (?:are there |are |does |do )?(?:in )?(?:the month of )?(${Month.entries.joinToString("|") { it.name.lowercase() }})(?: have)?(?: (?:this year|(?:in )?((?:1[5-9]|2[01])\\d\\d)))?")
private val leap = Regex("(?:is|was|will) (it|this|this year|next year|last year|(?:1[5-9]|2[01]) ?\\d\\d) (?:be )?a leap year")
private val nextLeap = Regex("(?:when|what year) (?:is|will) the next leap year(?: be)?|whens the next leap year")
private val weekNumber = Regex("(?:what|which) week(?: number| of the year)? (?:is it|are we in|is this)|whats the week number")
private val left = Regex("how many (?:days|weeks) (?:are )?(?:there )?left in (?:the|this) (year|month)|how many (?:days|weeks) (?:of|in) (?:the|this) (year|month) are left")

private fun Spoken.ofTheYear(now: ZonedDateTime): String? {
    val today = now.toLocalDate()
    monthLength.matchEntire(text)?.let { match ->
        val month = Month.valueOf(match.groupValues[1].uppercase(Locale.ROOT))
        val year = match.groupValues[2].toIntOrNull() ?: today.year
        val name = month.name.lowercase().sentence()
        return "$name has ${month.length(Year.isLeap(year.toLong()))} days${if (month == Month.FEBRUARY) " in $year" else ""}."
    }
    leap.matchEntire(text)?.let { match ->
        val year = when (val said = match.groupValues[1]) { "it", "this", "this year" -> today.year; "next year" -> today.year + 1; "last year" -> today.year - 1; else -> said.replace(" ", "").toInt() }
        val verb = if (year < today.year) "was" else if (year > today.year) "will be" else "is"
        return if (Year.isLeap(year.toLong())) "Yes, $year $verb a leap year." else "No, $year $verb ${if (verb == "will be") "an ordinary year" else "not a leap year"}."
    }
    if (nextLeap.matches(text)) return "The next one is ${(today.year + 1..today.year + 8).first { Year.isLeap(it.toLong()) }}."
    if (weekNumber.matches(text)) return "It’s week ${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}."
    left.matchEntire(text)?.let { match ->
        val end = if (match.groupValues[1] + match.groupValues[2] == "year") LocalDate.of(today.year, 12, 31) else today.with(TemporalAdjusters.lastDayOfMonth())
        val days = ChronoUnit.DAYS.between(today, end)
        if (days == 0L) return "Today is the last day."
        return "There ${if (days == 1L) "is" else "are"} ${apart(today, end, if ("weeks" in tokens) "weeks" else "days")} left after today."
    }
    return null
}

/** The answer to a question about dates and clocks that the calendar alone can give, or null. */
internal fun dateAnswer(request: String, now: ZonedDateTime): String? {
    val said = Spoken.of(request).plain()
    if (said.size !in 3..16) return null
    return said.elsewhere(now) ?: said.untilThen(now) ?: said.sinceThen(now) ?: said.ofTheYear(now) ?: said.shifted(now) ?: said.dayOfDate(now)
}
