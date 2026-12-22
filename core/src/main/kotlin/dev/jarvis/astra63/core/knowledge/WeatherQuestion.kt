package dev.jarvis.astra63.core.knowledge

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * A question about the weather now or in the next week, recognised by rules alone.
 *
 * @property place The town as the owner said it, or null when none was named.
 */
internal class WeatherQuestion private constructor(val place: String?, private val time: String) {
    /** The days that the question is about, from [dates], which start today. */
    fun days(dates: List<LocalDate>): List<LocalDate> = when {
        "after tomorrow" in time -> dates.drop(2).take(1)
        "weekend" in time -> dates.dropWhile { it.dayOfWeek < DayOfWeek.SATURDAY }.takeWhile { it.dayOfWeek >= DayOfWeek.SATURDAY }
        "next week" in time -> dates.drop(1).dropWhile { it.dayOfWeek != DayOfWeek.MONDAY }
        "week" in time -> dates
        "days" in time -> dates.take(4)
        NAMED_DAY.containsMatchIn(time) -> dates.filter { it.dayOfWeek.name.lowercase() in time }
        "tomorrow" in time -> if ("today" in time) dates.take(2) else dates.drop(1).take(1)
        else -> dates.take(1)
    }.ifEmpty { dates }

    companion object {
        fun of(topic: String): WeatherQuestion? = topic.split(SENTENCE).firstNotNullOfOrNull(::read)

        private fun read(sentence: String): WeatherQuestion? {
            if (OTHER_TIMES.containsMatchIn(sentence)) return null
            val time = TIME.findAll(sentence).joinToString(" ") { it.value.lowercase() }
            val asked = sentence.replace(TIME, " ").replace(Regex("""\s+"""), " ").trim { !it.isLetterOrDigit() }
            val match = ASKS.firstNotNullOfOrNull { it.matchEntire(asked) }
                ?: PLACE_FIRST.matchEntire(asked)?.takeIf { time.isNotEmpty() || asked.endsWith("forecast", ignoreCase = true) }
                ?: return null
            return WeatherQuestion(place(match.groupValues[1]), time)
        }

        private fun place(words: String): String? {
            val name = words.split(ASIDE)[0].replace(AFTER_PLACE, "").replace(Regex(" in ", RegexOption.IGNORE_CASE), ", ")
            if (NOT_A_PLACE.containsMatchIn(name)) return null
            // The country goes after a comma, as the place finder expects. It prefers the United Kingdom anyway.
            val parts = name.replace(BRITAIN, "").replace(NATION, ", $1").split(',').map { minimalQuery(it) }.filter { it.isNotEmpty() }
            return parts.take(2).joinToString(", ").take(MAX_PLACE).takeIf { it.length > 1 }
        }
    }
}

private const val MAX_PLACE = 60

private fun words(pattern: String) = Regex(pattern.trimIndent().replace("\n", ""), RegexOption.IGNORE_CASE)

private const val DAY = "(?:mon|tues|wednes|thurs|fri|satur|sun)day"
private const val NUMBER = """(?:\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)"""
private val NAMED_DAY = Regex(DAY)
private val TIME = words(
    """
    \b(?:(?:on|for|over|during|at|in|by|and) )*(?:(?:the|this|next|coming|later|early|late|rest|of|right|few|couple|day|after|an|a|$NUMBER) )*
    (?:today|tonight|tomorrow|now|currently|later|week|weekend|days?|hours?|minutes?|morning|afternoon|evening|night|noon|midday
    |midnight|lunchtime|moment|outside|$DAY)(?:'?s)?\b
    |\b(?:at|by|around|after|before) $NUMBER(?::\d\d)?(?: ?(?:am|pm|o'clock)\b)?
    """
)

/** The past, the usual climate, other worlds, and dates further off than a week. */
private val OTHER_TIMES = words(
    """
    \b(?:was|were|did|had|been|yesterday|last|ago|usually|normally|typically|typical|average|records?|history|climate|ever|always
    |mars|venus|mercury|jupiter|saturn|uranus|neptune|pluto|the (?:moon|sun)|space|christmas|easter|boxing day|new year
    |(?:in|during|this|next) (?:the )?(?:spring|summer|autumn|winter|january|february|march|april|may|june|july|august|september|october|november|december)
    |(?:19|20)\d\d|\d+(?:st|nd|rd|th))\b
    """
)

private const val PLACE = "(?: (?:in|at|for|near|around|to) (.+))?"
private const val BE = "(?: (?:be|is|it|look|looks|looking|going|to|like|get|getting|doing))*"
private const val SKY = "(?:rain(?:ing|y)?|snow(?:ing|y)?|sleet|hail|sunny|windy|cold|hot|warm|wet|cloudy|foggy|icy|frosty|stormy|chilly|freezing|humid)"
private val ASKS = listOf(
    words(
        """
        (?!what(?: is|'s|s)? (?:weather|temperature)$)
        (?:(?:tell|give|show|get) me |check |look up |(?:what|how)(?:'s|s| is| will)? )?(?:the )?(?:(?:current|local|latest|full) )*
        (?:weather(?: forecast| report)?|forecast|temperature)$BE$PLACE
        """
    ),
    words("""(?:is|will|when will|when is) it(?: (?:going to|gonna|likely to|be|get|start|stop|still|very|really|too))* $SKY$PLACE"""),
    words("""how (?:cold|hot|warm|wet|windy|humid|chilly|icy) (?:is|will) it$BE$PLACE"""),
    words("""(?:(?:what|is|are)(?:'s|s| is| are)?(?: there)? )?(?:any |the |a )?chances? of (?:rain|snow|showers|sun|sunshine|storms?|thunder)$PLACE"""),
    words("""(?:will there be|is there(?: going to be)?) (?:any |much |a lot of )?(?:rain|snow|sun|sunshine|wind|fog|ice|frost|showers|storms?|thunder)$PLACE"""),
    words(
        """
        (?:do|will|would|should|shall) i (?:need|take|bring|want|pack|carry|wear)(?: to (?:take|bring|pack|carry|wear))? (?:an? |my |the |some )?
        (?:umbrella|brolly|raincoat|waterproofs?|wellies|sun ?cream|coat(?<=\bneed .{0,20}coat))$PLACE
        """
    ),
)

/** "Bristol weather tomorrow". Speech about the weather, such as "lovely weather today", names no place. */
private val PLACE_FIRST = words(
    """
    (?!.*\b(?:what|how|why|who|when|which|is|are|i|we|you|the|this|that|such|same|some|any|my|our|under|love|hate|like|about|lovely|nice|good|great
    |bad|awful|horrible|terrible|crazy|mad|weird|strange|beautiful|gorgeous|cold|hot|warm|wet|dry|rubbish|miserable|grim|british|english|severe|extreme)\b)
    ([^\s\d]+(?: [^\s\d]+){0,2}?)(?:'s)? (?:weather(?: forecast| report)?|forecast)
    """
)

private val ASIDE = words("""[?!.;]| (?:and|or|but|because|cause|since|as|so|if|when|while|then|with|please)\b""")
private val AFTER_PLACE = words("""(?: (?:be|is|look|looks|looking|going|to|like|right|get|gets|doing)| (?:city|town) cent(?:re|er))+$""")
private val NOT_A_PLACE = words(
    """
    ^\W*$|^(?:here|there|inside|town|home|work|school|uni|university|campus|college|bed|me|us|it|this|that|these|those|my|our|your|his|her|their|an?
    |the (?:garden|park|pub|beach|shops?|office|area|city|town|gym|car|house|party|country|uk))\b
    """
)
private val BRITAIN = words("""(?<=\w)[, ]+(?:the )?(?:uk|gb|united kingdom|great britain|britain)$""")
private val NATION = words("""(?<=\w)(?<!\bnew)[, ]+(england|scotland|wales|northern ireland)$""")
