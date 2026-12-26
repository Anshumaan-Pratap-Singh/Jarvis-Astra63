package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.memory.Sql

/*
 * Places that matter to the owner: they have been there, want to go, or say something about it. Each gets a short note of
 * its own under its country and city, linked to every note that names it. This is the only kind of note that Jarvis writes.
 * It holds nothing but the name and where that is, it goes when the last note about the place goes, and one that the owner
 * deletes is never made again.
 */

const val PLACES = "Places"
const val EDUCATION = "Education"

/** The note for a place that is somewhere, or that nobody has said yet where it is. */
internal fun placeText(place: String, where: Where?) = if (where == null) "I don’t know yet where $place is." else "$place is in $where."

/** Whether Jarvis wrote this for a place. When the owner writes something else in it, it is theirs, and he leaves it alone. */
fun Note.isPlace(): Boolean = byJarvis && file == null && title != null && (text == placeText(title, null) || text.startsWith("$title is in ") && text.endsWith(".") && '\n' !in text)

/** Places that wait for the owner to say where they are. */
fun NoteMap.lostPlaces(): List<Note> = notes.filter { it.isPlace() && it.text == placeText(it.title.orEmpty(), null) }

/** What Jarvis has to know about one of [lostPlaces]. */
fun askWhere(place: Note): String = if (Atlas.isCity(place.title.orEmpty())) "Which country is ${place.title} in?" else "Which city is ${place.title} in?"

/** What is linked to the note of a place. */
internal fun NoteMap.withPlace(): Set<String> {
    val places = notes.filter { it.isPlace() }.mapTo(HashSet()) { it.id }
    return if (places.isEmpty()) places else links.flatMapTo(HashSet(places)) { (first, second) -> if (first in places) listOf(second) else if (second in places) listOf(first) else emptyList() }
}

/** @property where Null when it isn't clear. @property itself Whether it is a whole city or country, which needs no note of its own. */
data class PlaceFound(val name: String, val where: Where?, val itself: Boolean = false)

private const val VISITED = "You see one note that a person wrote. If they have been to a place, want to go there, or say what they think of it or what to do there, write the name of that place exactly as it stands in the note. " +
    "A place is a restaurant, shop, museum, park, building, beach, mountain, town or country with a name of its own. Write several names with a semicolon between them. " +
    "If the note only mentions a place in passing, such as where somebody lives or where a train goes, or names none, write None."

private fun visited(note: String) = "Note: $note\nPlaces:"

private val visitedExamples = listOf(
    visited("The pancakes at Lowlander were the best I've ever had") to "Lowlander",
    visited("My cousin Theo lives in Lisbon") to "None",
    visited("I want to see the Prado and the Retiro Park in Madrid") to "the Prado; the Retiro Park",
    visited("The train to York takes two hours") to "None",
    visited("We went to Norway last winter and it was freezing") to "Norway",
    visited("The kitchen light flickers") to "None",
    visited("Try the rooftop bar at Hotel Marqués next time") to "Hotel Marqués",
    visited("Priya's new job is at the bank in Leeds") to "None",
    visited("GDP in Germany fell last year") to "None",
).asExamples()

private const val MATTERS = "You see a note and the name in it. Say Yes if the name is a place, and the person who wrote the note has been there, wants to go there, or says what they think of it. " +
    "Say No if it is a person, a company or a thing, or a place that the note only mentions."

private fun matters(note: String, name: String) = "Note: $note\nName: $name\nIs it a place that they visited, want to visit or have an opinion on?"

private val mattersExamples = listOf(
    matters("The pancakes at Lowlander were the best I've ever had", "Lowlander") to "Yes",
    matters("My cousin Theo lives in Lisbon", "Lisbon") to "No",
    matters("I want to see the Prado", "the Prado") to "Yes",
    matters("Theo lent me his copy of Dune", "Dune") to "No",
    matters("We went to Norway last winter", "Norway") to "Yes",
    matters("GDP in Germany fell last year", "Germany") to "No",
).asExamples()

private const val WENT = "You see a note and a place in it. Say Yes if the person who wrote the note has been to that place, wants to go there, or says what it is like. " +
    "Say No if the note is about something else and the place only says where somebody lives, works or comes from, where a train or a parcel goes, or where something happened in history."

private fun went(note: String, name: String) = "Note: $note\nPlace: $name\nHave they been there, do they want to go, or do they say what it is like?"

private val wentExamples = listOf(
    went("The pancakes at Lowlander were the best I've ever had", "Lowlander") to "Yes",
    went("My cousin Theo lives in Lisbon", "Lisbon") to "No",
    went("Climb Mount Etna one day", "Mount Etna") to "Yes",
    went("The bus to Bristol was late", "Bristol") to "No",
    went("The Old Ship does live music on Sundays", "Old Ship") to "Yes",
    went("The Berlin Wall fell in 1989", "Berlin") to "No",
    went("The Prado at night was magical", "Prado") to "Yes",
    went("Norway was freezing but lovely", "Norway") to "Yes",
    went("Sales in Germany went up", "Germany") to "No",
).asExamples()

private const val LOCATES = "You know where places are. You see the name of a place and the note that it is from. Write the city that the place is in and then its country. If it isn't in a city, write only the country. " +
    "If you have never heard of it, or if there are places with that name in several cities, write Unknown."

private fun locates(place: String, note: String) = "Note: $note\nPlace: $place\nWhere it is:"

private val locatesExamples = listOf(
    locates("the Prado", "I want to see the Prado") to "Madrid, Spain",
    locates("Nonna's Kitchen", "Nonna's Kitchen has the best pasta") to "Unknown",
    locates("Mount Fuji", "I'd love to climb Mount Fuji") to "Japan",
    locates("the Anchor", "Sam's birthday at the Anchor was fun") to "Unknown",
    locates("the Rijksmuseum", "The Rijksmuseum needs a whole day") to "Amsterdam, Netherlands",
    locates("Sunny Side Café", "Go back to Sunny Side Café for the eggs") to "Unknown",
).asExamples()

private const val KNOWS = "Say where a famous place is. Write only the city and the country, or only the country if it is not in a city. If the place isn't famous, write Unknown."

private fun knows(place: String) = "Where is $place?"

private val knowsExamples = listOf(
    knows("the Colosseum") to "Rome, Italy",
    knows("Loch Ness") to "United Kingdom",
    knows("Marco's Pizza") to "Unknown",
    knows("Sagrada Família") to "Barcelona, Spain",
    knows("Mount Fuji") to "Japan",
    knows("the Red Lion") to "Unknown",
    knows("the Rijksmuseum") to "Amsterdam, Netherlands",
    knows("the Statue of Liberty") to "New York, United States",
    knows("Riverside Café") to "Unknown",
).asExamples()

private const val MOST_PLACES = 5
private const val PLACE_LETTERS = 60

/** Somebody says something about themselves. */
internal val firstPerson = Regex("\\b(?:I|we|We|us)\\b")
private val none = Regex("^(?:none|no|unknown|not|n/a)\\b", RegexOption.IGNORE_CASE)

/** The places that matter in [note], and where they are as far as that is certain. @param known Countries that the owner has places in already. */
suspend fun Brain.placesIn(note: Note, known: Set<String>): List<PlaceFound> {
    val words = shown(note)
    val answer = line(VISITED, visitedExamples, visited(words), 160).removePrefix("Places:").trim()
    if (answer.isEmpty() || none.containsMatchIn(answer)) return emptyList()
    val names = answer.split(';').mapNotNull { nameIn(note.text, it) }.distinctBy(Atlas::key).take(MOST_PLACES)
    return names.filter { name ->
        line(WENT, wentExamples, went(words, name), 12).startsWith("yes", ignoreCase = true) &&
            // Cities and countries are mentioned in passing all the time, so they are asked about in two ways.
            (Atlas.country(name) == null && !Atlas.isCity(name) || line(MATTERS, mattersExamples, matters(words, name), 12).startsWith("yes", ignoreCase = true))
    }.map { spot(it, note, words, known) }
}

/** What the last word of a place's name may be without a capital letter. "Ikea shelves" are none. */
private val venues = ("café cafe coffee bar pub inn restaurant diner grill bistro bakery kitchen pizzeria hotel hostel museum gallery library theatre theater cinema stadium arena park garden gardens zoo aquarium beach bay island islands lake river falls " +
    "waterfall hill mountain valley canyon forest woods castle palace tower bridge square market mall shop store bookshop church cathedral abbey temple mosque shrine station airport harbour harbor pier campsite farm spa pool gym club").split(' ').toSet()

/** The name as it stands in [text], or null for something that isn't there or isn't a name. */
private fun nameIn(text: String, said: String): String? {
    // It adds what it thinks of a name: "Tate Modern (top of) — but the note says…".
    val name = said.split(Regex("\\s*(?:\\(| [–—-] |[?:]\\s)")).first().trim().trim('.', ',', '"', '“', '”', '*', ' ').replace(Regex("^(?:the|a|an)\\s+", RegexOption.IGNORE_CASE), "")
        .let { whole -> whole.split(Regex(" (?:in|at|near) (?=\\p{Lu})")).first().takeIf { it.isNotBlank() } ?: whole }
    if (name.length !in 2..PLACE_LETTERS) return null
    val found = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).find(text)?.value ?: return null
    if (Atlas.isCity(found) || Atlas.country(found) != null) return found.replaceFirstChar(Char::uppercase)
    // "The gym" and "my grandmother's house" have no name of their own.
    val last = found.substringAfterLast(' ')
    return found.takeIf { it.any(Char::isUpperCase) && (last.any { letter -> letter.isUpperCase() || letter.isDigit() } || last.lowercase() in venues) }?.replaceFirstChar(Char::uppercase)
}

private suspend fun Brain.spot(name: String, note: Note, words: String, known: Set<String>): PlaceFound {
    Atlas.country(name)?.let { return PlaceFound(name, Where(it), itself = true) }
    val said = Atlas.namedIn(note.text, name, known)
    val city = Atlas.isCity(name)
    if (city && Atlas.size(name) >= LARGE || city && said is Located.In && said.where.city == null) return itself(name, (said as? Located.In)?.where?.country, known)
    if (said is Located.In && said.where.city != null) return PlaceFound(name, said.where)
    // A small model makes up what it doesn't know, so it is asked in two ways, and both answers have to name the same country and no two cities.
    val first = located(line(LOCATES, locatesExamples, locates(name, words), 60), known)
    val second = if (first == null) null else located(line(KNOWS, knowsExamples, knows(name), 60), known)
    val sure = first?.takeIf { second != null && it.country == second.country && (it.city == null || second.city == null || it.city == second.city) && (said !is Located.In || said.where.country == it.country) }
        ?.let { it.copy(city = it.city ?: second?.city) }
    // There is an Alhambra in California too, but the one in Granada is meant.
    if (city && (sure == null || sure.city == null || Atlas.key(sure.city) == Atlas.key(name))) return itself(name, sure?.country, known).let { found -> if (sure == null && found.where?.country !in known) found.copy(where = null) else found }
    return PlaceFound(name, sure ?: (said as? Located.In)?.where)
}

/** A whole city. @param country Where the note or the model says that it is. */
private fun itself(name: String, country: String?, known: Set<String>): PlaceFound {
    val there = country?.takeIf { Atlas.isCity(name, it) }
    return PlaceFound(name, (Atlas.locate(if (there == null) name else "$name, $there", known) as? Located.In)?.where, itself = true)
}

private fun located(answer: String, known: Set<String>): Where? = if (none.containsMatchIn(answer)) null else (Atlas.locate(answer.substringAfter(": ").substringBefore(" ("), known) as? Located.In)?.where

/** Thousands of people. A smaller city may well share its name with a café or a palace. */
private const val LARGE = 500

// ---- Where they are kept ----

internal fun List<Shelf>.places(): Shelf? = find { it.parent == null && it.kind == ShelfKind.PLACES }

/** The shelf for [where], made when it is new. Null when the owner has removed its country, or there are no places at all. */
internal fun Sql.shelfAt(where: Where): Shelf? {
    val unwanted = read("SELECT parent, name FROM unwanted") { it.text(0) to it.text(1) }.toSet()
    fun open(above: Shelf, name: String): Shelf? {
        val all = shelfNames()
        // The owner may call it "UK" or "München".
        return all.inside(above).find { Atlas.key(it.name) == Atlas.key(name) || all.depthOf(above) == 0 && Atlas.country(it.name) == name }
            ?: if (above.id to shelfKey(name) in unwanted) null else addShelf(name, above.id, byJarvis = true)
    }
    val country = open(shelfNames().places() ?: return null, where.country) ?: return null
    return where.city?.let { open(country, it) } ?: country
}

/** Where a shelf in Places is, or null for Places itself. */
internal fun List<Shelf>.whereIs(shelf: Shelf): Where? = when (depthOf(shelf)) {
    0 -> null
    1 -> Where(Atlas.country(shelf.name) ?: shelf.name)
    else -> find { it.id == shelf.parent }!!.let { Where(Atlas.country(it.name) ?: it.name, shelf.name) }
}

/** Kept instead of the name of a place that the owner deleted, so that the name is gone too. */
internal fun placeMark(name: String) = Atlas.key(name).fold(7L) { all, letter -> all * 131 + letter.code }.toString(36)
internal const val DELETED_PLACE = "place"

/** Whether [note] names the place, as whole words. A name of one word has to be written the same way. */
internal fun names(note: Note, place: String): Boolean =
    (note.text.contains(place, ignoreCase = true) || note.title?.contains(place, ignoreCase = true) == true) && Regex("(?<![\\p{L}\\p{N}])${Regex.escape(place)}(?![\\p{L}\\p{N}])", if (' ' in place) setOf(RegexOption.IGNORE_CASE) else emptySet()).containsMatchIn(note.title.orEmpty() + "\n" + note.text)

private val isIn = Regex("^(?:(?:no|well|ok(?:ay)?|actually|yes),? )*(.{2,60}?)(?:'s| is| was)(?: (?:actually|really))? in (.{2,80})$", RegexOption.IGNORE_CASE)

/** "Dishoom is in London", as the name and the location. */
internal fun placement(said: String): Pair<String, String>? = isIn.find(said.trim().trimEnd('.', '!').replace('’', '\''))?.let { it.groupValues[1] to it.groupValues[2] }
