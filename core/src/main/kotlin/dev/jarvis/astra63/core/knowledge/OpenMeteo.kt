package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import java.net.URLEncoder
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** The weather from Open-Meteo, which is free without a key for personal use. Sends only the town that was named. */
internal class OpenMeteo(private val web: Web, private val question: WeatherQuestion) : WebSource {
    override val name = "Open-Meteo"

    /** One passage about the days that were asked for, or none when no such place is known. */
    override suspend fun search(query: String): List<Passage> {
        val asked = question.place ?: return emptyList()
        // "Paris France" needs a comma, but speech has none.
        val place = find(asked)
            ?: (if (',' !in asked && ' ' in asked) find(asked.substringBeforeLast(' ') + ", " + asked.substringAfterLast(' ')) else null)
            ?: return emptyList()
        val reply = web.ask(
            String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f", place.latitude, place.longitude) +
                "&current=temperature_2m,weather_code,wind_speed_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,wind_speed_10m_max" +
                "&wind_speed_unit=mph&timezone=auto&forecast_days=7",
        )
        val daily = reply["daily"] as? Map<*, *> ?: throw PartFailure(Web.UNREADABLE)
        val dates = (daily["time"] as? List<*>).orEmpty().map { date(it) }
        val days = question.days(dates)
        val now = (reply["current"] as? Map<*, *>)?.takeIf { dates.firstOrNull() in days }?.let(::now)
        val lines = listOfNotNull(now) + days.mapNotNull { day(it, dates.indexOf(it), daily) }
        if (lines.isEmpty()) throw PartFailure(Web.UNREADABLE)
        // Whole days only, so that a long week never ends in half a number.
        val text = lines.fold("Weather in ${place.label}.") { text, line -> if (text.length + line.length < MAX_PASSAGE) "$text $line" else text }
        return listOf(Passage(text, Source("Open-Meteo", "CC BY 4.0", "https://open-meteo.com/")))
    }

    private class Place(val label: String, val latitude: Double, val longitude: Double, val people: Double, val british: Boolean, val exact: Boolean)

    private suspend fun find(name: String): Place? {
        val address = "https://geocoding-api.open-meteo.com/v1/search?count=30&language=en&format=json&name="
        val wanted = " ${normalise(name.substringBefore(','))} "
        val found = web.ask(address + URLEncoder.encode(name, "UTF-8"))["results"].objects().mapNotNull { result ->
            val parts = listOf("name", "admin1", "country").mapNotNull { result[it] as? String }.map { inert(it, 60) }.distinct()
            Place(
                parts.joinToString(", ").ifEmpty { return@mapNotNull null },
                (result["latitude"] as? Double)?.takeIf { it in -90.0..90.0 } ?: return@mapNotNull null,
                (result["longitude"] as? Double)?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null,
                result["population"] as? Double ?: 0.0,
                result["country_code"] == "GB",
                wanted in " ${normalise(parts[0])} ",
            )
        }
        val places = found.filter { it.exact }.ifEmpty { found }
        val british = places.filter { it.british }.maxByOrNull { it.people }
        val abroad = places.filter { !it.british }.maxByOrNull { it.people } ?: return british
        // The hamlet called Paris in Cornwall shouldn't hide the capital of France.
        return british?.takeIf { maxOf(it.people, 10_000.0) * 50 >= abroad.people } ?: abroad
    }

    private fun date(value: Any?): LocalDate = try {
        LocalDate.parse(value as? String ?: "")
    } catch (_: DateTimeException) {
        throw PartFailure(Web.UNREADABLE)
    }

    private fun now(current: Map<*, *>): String? {
        val degrees = current["temperature_2m"].whole() ?: return null
        return "Now: " + listOfNotNull(sky(current["weather_code"]), "$degrees°C", current["wind_speed_10m"].whole()?.let { "wind $it mph" }).joinToString(", ") + "."
    }

    private fun day(date: LocalDate, index: Int, daily: Map<*, *>): String? {
        fun value(name: String) = (daily[name] as? List<*>)?.getOrNull(index)
        val low = value("temperature_2m_min").whole() ?: return null
        val high = value("temperature_2m_max").whole() ?: return null
        val sky = sky(value("weather_code"))
        val falling = if (sky != null && "snow" in sky) "snow" else "rain"
        val name = "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, Locale.UK)}"
        return when (index) { 0 -> "Today, $name"; 1 -> "Tomorrow, $name"; else -> name } + ": " + listOfNotNull(
            sky, "$low to $high°C",
            value("precipitation_probability_max").whole()?.let { "$it% chance of $falling" },
            value("wind_speed_10m_max").whole()?.let { "wind up to $it mph" },
        ).joinToString(", ") + "."
    }

    private fun Any?.whole(): Int? = (this as? Double)?.roundToInt()

    private fun sky(code: Any?): String? = when (code.whole()) {
        0 -> "clear sky"
        1 -> "mostly clear"
        2 -> "partly cloudy"
        3 -> "overcast"
        45, 48 -> "fog"
        51, 53, 55 -> "drizzle"
        56, 57 -> "freezing drizzle"
        61 -> "light rain"
        63 -> "rain"
        65 -> "heavy rain"
        66, 67 -> "freezing rain"
        71 -> "light snow"
        73, 77 -> "snow"
        75 -> "heavy snow"
        80, 81 -> "rain showers"
        82 -> "heavy rain showers"
        85, 86 -> "snow showers"
        95, 97 -> "thunderstorms"
        96, 99 -> "thunderstorms with hail"
        else -> null
    }
}
