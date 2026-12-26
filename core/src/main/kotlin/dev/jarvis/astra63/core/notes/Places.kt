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

private const val KNOWS = "Answer a question about where something is. Write only the city and the country. If it is not in a city, write only the country. If it isn't famous, or could be in several cities, write Unknown."

private fun knows(place: String) = "In which city and country is $place?"

private val knowsExamples = listOf(
    knows("the Colosseum") to "Rome, Italy",
    knows("the Red Lion pub") to "Unknown",
    knows("Loch Ness") to "United Kingdom",
    knows("Marco's Pizza") to "Unknown",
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
    return names.filter { line(MATTERS, mattersExamples, matters(words, it), 12).startsWith("yes", ignoreCase = true) }.map { spot(it, note, words, known) }
}

/** The name as it stands in [text], or null for something that isn't there or isn't a name. */
private fun nameIn(text: String, said: String): String? {
    val name = said.trim().trim('.', ',', '"', '“', '”', '*', ' ').replace(Regex("^(?:the|a|an)\\s+", RegexOption.IGNORE_CASE), "")
    if (name.length !in 2..PLACE_LETTERS) return null
    val found = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).find(text)?.value ?: return null
    // "The gym" and "my grandmother's house" have no name of their own.
    return found.takeIf { it.any(Char::isUpperCase) || Atlas.isCity(it) || Atlas.country(it) != null }?.replaceFirstChar(Char::uppercase)
}

private suspend fun Brain.spot(name: String, note: Note, words: String, known: Set<String>): PlaceFound {
    Atlas.country(name)?.let { return PlaceFound(name, Where(it), itself = true) }
    val said = Atlas.namedIn(note.text, name, known)
    if (Atlas.isCity(name) && (Atlas.size(name) >= LARGE || said !is Located.In || said.where.city == null)) {
        val country = (said as? Located.In)?.where?.country?.takeIf { Atlas.isCity(name, it) }
        val where = (Atlas.locate(if (country == null) name else "$name, $country", known) as? Located.In)?.where
        return PlaceFound(name, where, itself = true)
    }
    if (said is Located.In && said.where.city != null) return PlaceFound(name, said.where)
    // A small model makes up what it doesn't know, so it is asked in two ways, and both answers have to be the same real place.
    val first = located(line(LOCATES, locatesExamples, locates(name, words), 60), known) ?: return PlaceFound(name, (said as? Located.In)?.where)
    val second = located(line(KNOWS, knowsExamples, knows(name), 60), known)
    val sure = first.takeIf { it == second && (said !is Located.In || said.where.country == it.country) }
    return PlaceFound(name, sure ?: (said as? Located.In)?.where)
}

private fun located(answer: String, known: Set<String>): Where? = if (none.containsMatchIn(answer)) null else (Atlas.locate(answer.substringAfter(": "), known) as? Located.In)?.where

/** Thousands of people. A smaller town may well share its name with a café. */
private const val LARGE = 100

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
