package dev.jarvis.astra63.core.actions

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// How Jarvis says times and lists. Written for the voice first: "7:30 am", never "07:30:00".

internal fun timeName(time: LocalTime): String {
    val minutes = if (time.minute == 0) "" else ":%02d".format(Locale.UK, time.minute)
    return when {
        time.hour == 0 && time.minute == 0 -> "midnight"
        time.hour == 12 && time.minute == 0 -> "midday"
        else -> "${(time.hour + 11) % 12 + 1}$minutes ${if (time.hour < 12) "am" else "pm"}"
    }
}

/** "today", "tomorrow", "on Friday" or "on Friday 8 January". */
internal fun dayName(date: LocalDate, today: LocalDate): String = when (val away = ChronoUnit.DAYS.between(today, date)) {
    0L -> "today"
    1L -> "tomorrow"
    -1L -> "yesterday"
    else -> "on " + date.format(
        DateTimeFormatter.ofPattern(
            when {
                away in 2..6 -> "EEEE"
                date.year == today.year || away in 0..300 -> "EEEE d MMMM"
                else -> "EEEE d MMMM yyyy"
            }, Locale.UK,
        )
    )
}

/** "7 am tomorrow". Midnight belongs to the evening before it, as people say it. */
internal fun momentName(time: ZonedDateTime, now: ZonedDateTime): String {
    val clock = timeName(time.toLocalTime())
    if (clock != "midnight") return "$clock ${dayName(time.toLocalDate(), now.toLocalDate())}"
    return when (val evening = dayName(time.toLocalDate().minusDays(1), now.toLocalDate())) {
        "today" -> "midnight tonight"
        "tomorrow" -> "midnight tomorrow night"
        "yesterday" -> "midnight last night"
        else -> "midnight $evening night"
    }
}

/** "1 hour 30 minutes". */
internal fun lengthName(length: Duration): String {
    val seconds = length.seconds
    return listOf(seconds / 86_400 to "day", seconds / 3600 % 24 to "hour", seconds / 60 % 60 to "minute", seconds % 60 to "second")
        .filter { it.first > 0 }
        .joinToString(" ") { (count, unit) -> if (count == 1L) "$count $unit" else "$count ${unit}s" }
        .ifEmpty { "0 seconds" }
}

/** What is left, without false precision: seconds are dropped above an hour. */
internal fun remainingName(milliseconds: Long): String {
    val seconds = (milliseconds + 999).coerceAtLeast(0) / 1000
    if (seconds < 1) return "less than a second"
    return lengthName(Duration.ofSeconds(if (seconds >= 3600) seconds / 60 * 60 else seconds))
}

/** "A, B and C". */
internal fun List<String>.spokenList(last: String = "and"): String =
    if (size < 2) firstOrNull().orEmpty() else dropLast(1).joinToString(", ") + " $last " + last()

internal fun String.sentence() = replaceFirstChar { it.titlecase(Locale.UK) }

internal fun Alert.time(now: ZonedDateTime): ZonedDateTime = java.time.Instant.ofEpochMilli(dueMs).atZone(now.zone)

/** "your 7 am alarm", used in lists and confirmations. */
internal fun Alert.describe(now: ZonedDateTime): String = when (kind) {
    AlertKind.Timer -> {
        val length = countdown?.let { lengthName(Duration.ofMillis(it.lengthMs)) }.orEmpty()
        if (label != null) "${label.lowercase(Locale.UK)} timer for $length" else "timer for $length"
    }
    AlertKind.Alarm -> "alarm for ${momentName(time(now), now)}" + label?.let { ", $it" }.orEmpty()
    AlertKind.Reminder -> "reminder for ${momentName(time(now), now)}" + label?.let { ": $it" }.orEmpty()
}
