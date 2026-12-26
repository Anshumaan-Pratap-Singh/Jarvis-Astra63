package dev.jarvis.astra63.core.actions

import java.text.Normalizer
import java.time.ZoneId
import java.util.Locale

/** A place that the owner named, with the clocks that are used there. A large country has more than one. */
internal class Place(val name: String, val zones: List<Pair<String, ZoneId>>)

private val regions = setOf("Africa", "America", "Antarctica", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
private val marks = Regex("\\p{M}+")
private fun plain(text: String) = marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT).replace('-', ' ').replace('_', ' ')

/** Every phone knows the clocks of about 400 places. Their names end with the city: "America/New_York". */
private val known: Map<String, String> by lazy {
    ZoneId.getAvailableZoneIds().filter { it.substringBefore('/') in regions }.associateBy { plain(it.substringAfterLast('/')) } + more
}

private val more = mapOf(
    "Europe/London" to "uk, united kingdom, britain, great britain, england, scotland, wales, northern ireland, edinburgh, glasgow, manchester, birmingham, liverpool, leeds, bristol, cardiff, oxford, cambridge",
    "Europe/Dublin" to "ireland, cork, galway", "Europe/Paris" to "france, lyon, marseille, nice", "Europe/Berlin" to "germany, munich, hamburg, frankfurt, cologne, stuttgart, dusseldorf",
    "Europe/Madrid" to "spain, barcelona, seville, valencia, malaga, ibiza", "Europe/Rome" to "italy, milan, naples, venice, florence, turin", "Europe/Amsterdam" to "netherlands, holland, rotterdam, the hague",
    "Europe/Brussels" to "belgium", "Europe/Zurich" to "switzerland, geneva, basel, bern", "Europe/Vienna" to "austria, salzburg", "Europe/Stockholm" to "sweden, gothenburg", "Europe/Oslo" to "norway, bergen",
    "Europe/Copenhagen" to "denmark", "Europe/Helsinki" to "finland", "Atlantic/Reykjavik" to "iceland", "Europe/Warsaw" to "poland, krakow", "Europe/Prague" to "czech republic, czechia", "Europe/Budapest" to "hungary",
    "Europe/Athens" to "greece, crete, santorini", "Europe/Istanbul" to "turkey, turkiye, ankara, antalya", "Europe/Bucharest" to "romania", "Europe/Sofia" to "bulgaria", "Europe/Belgrade" to "serbia",
    "Europe/Zagreb" to "croatia, split, dubrovnik", "Europe/Kiev" to "ukraine, kyiv", "Europe/Lisbon" to "portugal, porto", "Europe/Malta" to "malta", "Asia/Nicosia" to "cyprus",
    "Asia/Kolkata" to "india, mumbai, bombay, delhi, new delhi, bangalore, bengaluru, chennai, madras, hyderabad, pune, ahmedabad, jaipur, goa, kerala, lucknow, varanasi, kolkata, calcutta",
    "Asia/Karachi" to "pakistan, lahore, islamabad", "Asia/Dhaka" to "bangladesh", "Asia/Colombo" to "sri lanka", "Asia/Kathmandu" to "nepal", "Asia/Dubai" to "uae, united arab emirates, abu dhabi, sharjah",
    "Asia/Riyadh" to "saudi arabia, mecca, medina, jeddah", "Asia/Qatar" to "doha", "Asia/Jerusalem" to "israel, tel aviv", "Asia/Tehran" to "iran", "Asia/Baghdad" to "iraq", "Asia/Kabul" to "afghanistan",
    "Asia/Tokyo" to "japan, osaka, kyoto, yokohama, hiroshima", "Asia/Shanghai" to "china, beijing, shenzhen, guangzhou, wuhan", "Asia/Seoul" to "south korea, korea, busan", "Asia/Taipei" to "taiwan",
    "Asia/Singapore" to "singapore", "Asia/Kuala_Lumpur" to "malaysia", "Asia/Bangkok" to "thailand, phuket, chiang mai", "Asia/Ho_Chi_Minh" to "vietnam, hanoi, saigon", "Asia/Manila" to "philippines",
    "Asia/Jakarta" to "java", "Asia/Makassar" to "bali", "Africa/Cairo" to "egypt, alexandria", "Africa/Johannesburg" to "south africa, cape town, durban, pretoria", "Africa/Lagos" to "nigeria, abuja",
    "Africa/Nairobi" to "kenya, mombasa", "Africa/Casablanca" to "morocco, marrakech, marrakesh, rabat", "Africa/Accra" to "ghana", "Africa/Addis_Ababa" to "ethiopia",
    "America/New_York" to "new york city, nyc, washington, washington dc, boston, miami, atlanta, philadelphia, orlando, pittsburgh, cleveland, florida, massachusetts, pennsylvania, georgia usa, baltimore, charlotte",
    "America/Chicago" to "texas, houston, dallas, austin, san antonio, new orleans, minneapolis, st louis, saint louis, kansas city, milwaukee, nashville, memphis, illinois", "America/Denver" to "colorado, salt lake city, utah",
    "America/Phoenix" to "arizona", "America/Los_Angeles" to "la, california, san francisco, san diego, seattle, las vegas, vegas, portland, silicon valley, hollywood, san jose, sacramento",
    "Pacific/Honolulu" to "hawaii", "America/Anchorage" to "alaska", "America/Toronto" to "ottawa, montreal, quebec", "America/Vancouver" to "british columbia", "America/Edmonton" to "calgary, alberta",
    "America/Sao_Paulo" to "rio, rio de janeiro, brasilia", "America/Argentina/Buenos_Aires" to "argentina", "America/Bogota" to "colombia, medellin", "America/Lima" to "peru", "America/Havana" to "cuba",
    "America/Jamaica" to "kingston", "Australia/Sydney" to "canberra", "Australia/Brisbane" to "gold coast, queensland, cairns", "Pacific/Auckland" to "new zealand, wellington, christchurch, queenstown", "Europe/Moscow" to "saint petersburg, st petersburg",
).flatMap { (zone, names) -> names.split(", ").map { it to zone } }.toMap()

private val large = mapOf(
    "the US" to listOf("New York" to "America/New_York", "Los Angeles" to "America/Los_Angeles"),
    "Canada" to listOf("Toronto" to "America/Toronto", "Vancouver" to "America/Vancouver"),
    "Australia" to listOf("Sydney" to "Australia/Sydney", "Perth" to "Australia/Perth"),
    "Russia" to listOf("Moscow" to "Europe/Moscow", "Vladivostok" to "Asia/Vladivostok"),
    "Brazil" to listOf("São Paulo" to "America/Sao_Paulo", "Manaus" to "America/Manaus"),
    "Mexico" to listOf("Mexico City" to "America/Mexico_City", "Tijuana" to "America/Tijuana"),
    "Indonesia" to listOf("Jakarta" to "Asia/Jakarta", "Bali" to "Asia/Makassar"),
)
private val american = setOf("us", "usa", "america", "united states", "united states of america", "states")
private val shouted = setOf("uk", "uae", "nyc", "la", "dc")
private val withThe = setOf("uk", "united kingdom", "uae", "united arab emirates", "netherlands", "czech republic", "philippines")
private val small = setOf("of", "and", "de", "the")

internal fun placeCalled(said: String): Place? {
    val name = plain(said).removePrefix("the ").trim()
    if (name.isEmpty()) return null
    val country = if (name in american) "the US" else large.keys.firstOrNull { it.equals(name, ignoreCase = true) }
    if (country != null) return Place(country, large.getValue(country).map { (city, zone) -> city to ZoneId.of(zone) })
    val zone = known[name] ?: known[name.removeSuffix(" city")] ?: return null
    val written = name.split(' ').joinToString(" ") { word -> if (word in shouted) word.uppercase(Locale.UK) else if (word in small) word else word.sentence() }
    return Place(if (name in withThe) "the $written" else written, listOf(written to ZoneId.of(zone)))
}
