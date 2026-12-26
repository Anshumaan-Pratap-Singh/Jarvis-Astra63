package dev.jarvis.astra63.core.notes

import java.text.Normalizer

/** Where a place is. @property city Null for something outside any city, such as a mountain, or for the country itself. */
data class Where(val country: String, val city: String? = null) {
    override fun toString() = listOfNotNull(city, country).joinToString(", ")
}

/** What a few words about a location could mean. */
internal sealed interface Located {
    data class In(val where: Where) : Located

    /** There is a city with that name in each of these, and none is much larger than the others. */
    data class Several(val city: String, val countries: List<String>) : Located
    data object Nowhere : Located
}

/**
 * The countries of the world and its cities with more than 15,000 people, and smaller towns in the United Kingdom, from GeoNames. It lies in the app, so that finding
 * out which country a city is in needs neither the internet nor the language model, which would sometimes make one up.
 */
internal object Atlas {
    private class City(val name: String, val country: String, val thousands: Int)

    private val countries: Map<String, String> by lazy { lines("countries").associate { it.substringBefore('|') to it.substringAfter('|') } }
    private val countryKeys: Map<String, String> by lazy {
        countries.values.associateBy(::key) + otherNames.mapKeys { key(it.key) } + states.split(',').associate { key(it) to "United States" }
    }

    // The largest first, as in the file. A few that everybody means, such as Venice in Italy, count as larger there than they are.
    private val cities: Map<String, List<City>> by lazy {
        val all = HashMap<String, MutableList<City>>()
        for (line in lines("cities")) {
            val (name, code, thousands) = line.split('|')
            val city = City(name, countries[code] ?: continue, thousands.toInt())
            val key = key(name)
            // "New York" for New York City, and "Leamington Spa" for Royal Leamington Spa.
            for (called in setOf(key, key.removeSuffix(" city"), key.removePrefix("royal "))) if (called.isNotEmpty()) all.getOrPut(called) { ArrayList(1) } += city
        }
        for ((other, name) in cityNames) all[key(name)]?.let { all.putIfAbsent(other, it) }
        all
    }

    private fun lines(name: String) = checkNotNull(Atlas::class.java.getResourceAsStream("/places/$name.txt")).bufferedReader().useLines { all -> all.filter { it.isNotEmpty() }.toList() }

    private val marks = Regex("\\p{M}+")
    private val others = Regex("[^\\p{L}\\p{N}]+")

    /** The same for "Zürich" and "zurich", and for "St. Ives" and "St Ives". */
    fun key(name: String) = marks.replace(Normalizer.normalize(name.replace("'", "").replace("’", ""), Normalizer.Form.NFD), "").lowercase().replace(others, " ").trim().removePrefix("the ")

    fun country(name: String): String? = countryKeys[key(name)]

    /** Whether there is a city called [name], in [country] if that is given. */
    fun isCity(name: String, country: String? = null) = cities[key(name)].orEmpty().any { country == null || it.country == country }

    /** How many thousand people live in the largest city called [name]. */
    fun size(name: String) = cities[key(name)]?.firstOrNull()?.thousands ?: 0

    /**
     * Finds "London", "London, UK", "Cambridge in the United States" or "Japan".
     *
     * @param known Countries that the owner has places in already. They decide between cities that are about as large.
     * @param trusted The owner said it, so a village that isn't here counts when they named its country.
     */
    fun locate(said: String, known: Set<String> = emptySet(), trusted: Boolean = false): Located {
        val parts = said.trim().trimEnd('.', '!', '?').split(Regex(",| in (?=\\p{L})")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return Located.Nowhere
        if (parts.size == 1) {
            // "Cambridge UK", but not the last word of "New Mexico".
            val words = parts[0].split(' ')
            for (last in 1..minOf(3, words.size - 1)) {
                val (city, country) = words.dropLast(last).joinToString(" ") to words.takeLast(last).joinToString(" ")
                if (country(parts[0]) == null && !isCity(parts[0]) && country(country) != null && isCity(city, country(country))) return locate("$city, $country", known, trusted)
            }
        }
        val country = parts.drop(1).asReversed().firstNotNullOfOrNull(::country) ?: country(parts[0])?.takeIf { parts.size == 1 }
        if (parts.size == 1 && country != null) return Located.In(Where(country))
        val fitting = parts.take(if (country == null || parts.size == 1) parts.size else parts.size - 1).firstNotNullOfOrNull { part -> cities[key(part)]?.filter { country == null || it.country == country }?.ifEmpty { null } }
        if (fitting == null) return when {
            country == null -> Located.Nowhere
            trusted && country(parts[0]) == null -> Located.In(Where(country, shelfName(parts[0]).replaceFirstChar(Char::uppercase)))
            else -> Located.In(Where(country))
        }
        val largest = fitting.distinctBy { it.country }
        val chosen = largest.singleOrNull() ?: largest.singleOrNull { it.country in known && it.thousands * MUCH_LARGER >= largest[0].thousands } ?: largest[0].takeIf { it.thousands >= LARGER * largest[1].thousands }
        return if (chosen != null) Located.In(Where(chosen.country, chosen.name)) else Located.Several(largest[0].name, largest.map { it.country })
    }

    private val named = Regex("(?:\\b(?:in|near|around|outside|to|at|visit(?:ed|ing)?)\\s+|,\\s*)(?:the\\s+)?(\\p{Lu}[\\p{L}'’.-]*(?:\\s+(?:de|of|on|upon|la|le|del|el|\\p{Lu}[\\p{L}'’-]*)){0,4})")

    /** Where [text] says that something is, when it names one city, or at least one country. The name [of] the thing itself doesn't count. */
    fun namedIn(text: String, of: String, known: Set<String> = emptySet()): Located {
        val rest = text.replace(of, "…", ignoreCase = true)
        val found = named.findAll(rest).mapNotNull { match ->
            val words = match.groupValues[1].trimEnd('.').split(Regex("\\s+"))
            (words.size downTo 1).map { words.take(it).joinToString(" ") }.firstOrNull { it.lowercase() !in days && (country(it) != null || isCity(it)) }
        }.distinctBy(::key).toList()
        // "In Lisbon, Portugal" names one place, and "in Rome and in Oslo" two.
        val (whole, towns) = found.partition { country(it) != null }
        if (towns.size > 1 || whole.mapNotNullTo(HashSet(), ::country).size > 1) return Located.Nowhere
        return if (found.isEmpty()) Located.Nowhere else locate((towns + whole).joinToString(", "), known)
    }

    /** With this much between them, nobody means the smaller city without saying so. */
    private const val LARGER = 2.5
    private const val MUCH_LARGER = 5
    private val days = "january february march april may june july august september october november december monday tuesday wednesday thursday friday saturday sunday easter christmas".split(' ').toSet()

    private val otherNames = mapOf(
        "UK" to "United Kingdom", "U.K." to "United Kingdom", "Britain" to "United Kingdom", "Great Britain" to "United Kingdom", "England" to "United Kingdom", "Scotland" to "United Kingdom", "Wales" to "United Kingdom",
        "Northern Ireland" to "United Kingdom", "USA" to "United States", "US" to "United States", "U.S." to "United States", "U.S.A." to "United States", "America" to "United States", "United States of America" to "United States",
        "Holland" to "Netherlands", "UAE" to "United Arab Emirates", "Emirates" to "United Arab Emirates", "Czech Republic" to "Czechia", "Türkiye" to "Turkey", "Burma" to "Myanmar", "Republic of Ireland" to "Ireland", "Eire" to "Ireland",
        "Vatican City" to "Vatican", "Côte d’Ivoire" to "Ivory Coast", "Korea" to "South Korea", "DR Congo" to "Democratic Republic of the Congo", "Palestine" to "Palestinian Territory",
    )

    // Without Georgia and New York, which are also a country and a city.
    private const val states = "Alabama,Alaska,Arizona,Arkansas,California,Colorado,Connecticut,Delaware,Florida,Hawaii,Idaho,Illinois,Indiana,Iowa,Kansas,Kentucky,Louisiana,Maine,Maryland,Massachusetts,Michigan,Minnesota," +
        "Mississippi,Missouri,Montana,Nebraska,Nevada,New Hampshire,New Jersey,New Mexico,North Carolina,North Dakota,Ohio,Oklahoma,Oregon,Pennsylvania,Rhode Island,South Carolina,South Dakota,Tennessee,Texas,Utah,Vermont,Virginia,West Virginia,Wisconsin,Wyoming"
    private val cityNames = mapOf("nyc" to "New York City", "la" to "Los Angeles", "bombay" to "Mumbai", "calcutta" to "Kolkata", "madras" to "Chennai", "bangalore" to "Bengaluru", "saigon" to "Ho Chi Minh City", "washington dc" to "Washington", "kiev" to "Kyiv", "marrakech" to "Marrakesh", "koln" to "Cologne", "brugge" to "Bruges", "gent" to "Ghent", "sevilla" to "Seville",
        "munchen" to "Munich", "wien" to "Vienna", "praha" to "Prague", "roma" to "Rome", "milano" to "Milan", "firenze" to "Florence", "venezia" to "Venice", "napoli" to "Naples", "torino" to "Turin", "lisboa" to "Lisbon")
}
