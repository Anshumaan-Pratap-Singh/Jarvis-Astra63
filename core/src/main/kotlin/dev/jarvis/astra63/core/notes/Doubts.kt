package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.tidy

/*
 * Notes that could go in several places. Jarvis asks the owner which one they want instead of guessing, in the chat and
 * under Categories. Until they answer, the note is where it is certain to belong, such as in Education, or not sorted.
 */

/** A note, and the shelves that it could go on. */
data class Doubt(val note: Note, val between: List<Shelf>)

/** What waits for the owner to choose, the newest first. */
fun NoteMap.doubts(): List<Doubt> = notes.asReversed().mapNotNull { note -> undecided[note.id]?.let { ids -> Doubt(note, shelves.filter { it.id in ids }) } }

/** "Microeconomics, Statistics or Economic History". */
internal fun either(names: List<String>, word: String = "or") = if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " $word " + names.last()

/** What to call them, so that two topics with the same name can be told apart. */
fun List<Shelf>.namesOf(between: List<Shelf>): List<String> = between.map { one -> if (between.count { shelfKey(it.name) == shelfKey(one.name) } > 1) pathOf(one) else one.name }

/** The ones that wait, without those whose words or places have changed. [shelves] is what there is now. */
internal fun Sql.undecided(notes: List<Note>, shelves: List<Shelf>): Map<String, List<String>> {
    val rows = read("SELECT note, shelf, mark FROM doubts WHERE told < $LEFT") { Triple(it.text(0), it.text(1), it.long(2)) }.ifEmpty { return emptyMap() }
    val texts = notes.associate { it.id to it.text.hashCode().toLong() }
    val here = shelves.mapTo(HashSet()) { it.id }
    // Whatever the owner has put somewhere is decided.
    val decided = shelves.filter { it.kind != ShelfKind.PEOPLE && it.kind != ShelfKind.PLACES }.flatMapTo(HashSet()) { it.byHand }
    return rows.filter { (note, shelf, mark) -> texts[note] == mark && shelf in here && note !in decided }.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
}

/** What `told` says once the owner wants a note to stay where it is. Before, it is 1 when they have been asked in the chat. */
internal const val LEFT = 2

internal fun Sql.doubt(note: Note, between: List<Shelf>) {
    val before = read("SELECT shelf, told FROM doubts WHERE note = ? AND mark = ?", note.id, note.text.hashCode()) { it.text(0) to it.long(1) }.toMap()
    run("DELETE FROM doubts WHERE note = ?", note.id)
    if (between.size < 2) return
    // Everything is sorted again when a category is added, and nobody wants the same question again.
    val told = if (between.all { it.id in before }) before.values.first() else 0
    for (shelf in between) run("INSERT OR IGNORE INTO doubts(note, shelf, mark, told) VALUES(?, ?, ?, ?)", note.id, shelf.id, note.text.hashCode(), told)
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)
private val allOfThem = pattern("^(?:(?:in )?(?:both|all)(?: of (?:them|those|these))?|(?:both|all) (?:three|modules|categories|topics))$")
private val noneOfThem = pattern("^(?:no|nope|neither|none|nowhere|leave it(?: (?:there|where it is|unsorted|for now))?|skip(?: it)?|not (?:now|sure)|i don't (?:know|mind)|(?:neither|none) of (?:them|those|these))$")
private val lead = pattern("^(?:(?:put|place|file|move|save|keep|sort) (?:it|this|that|that one|this one) |(?:it|that|this)(?:'s| is| goes| belongs| should go| should be) |(?:it )?(?:goes|belongs) |i(?:'d)? (?:think|say|choose|pick|prefer) |definitely |probably )?(?:(?:in|into|to|under|for|on|about) )?(?:(?:my|the) )?")
private val trail = pattern(" (?:module|category|topic|project|one|course|class)$| (?:is (?:better|right|best|fine))$")
private val ordinal = listOf(pattern("^(?:the )?(?:first|1st|former|1|one)$"), pattern("^(?:the )?(?:second|2nd|2|two)$"), pattern("^(?:the )?(?:third|3rd|3|three)$"), pattern("^(?:the )?(?:fourth|4th|4|four)$"))
private val hesitation = pattern("^(?:(?:no|yes|yeah|neither|hmm+|um+|er+m?|actually|maybe)[ ,.]+)+(?=.{3})")
private val last = pattern("^(?:the )?(?:last|latter)$")

/**
 * What the owner chose in [reply]: some of [between], or others of [all] that they name in full. Empty means none of them, and null
 * that they say something else.
 */
internal fun chosenShelves(reply: String, between: List<Shelf>, all: List<Shelf>): List<Shelf>? {
    val text = closing.replace(opening.replace(tidy(reply.replace('’', '\'')).trimEnd('.', '!', ' '), ""), "").trim(' ', ',').ifEmpty { return null }
    if (allOfThem.matches(text)) return between
    if (noneOfThem.matches(text)) return emptyList()
    fun meant(said: String): Shelf? {
        val name = trail.replace(lead.replace(said.trim(), ""), "").trim()
        // A module may really be called "The First World War" or "One".
        val key = shelfKey(name).ifEmpty { return null }
        (between.filter { shelfKey(it.name) == key }.singleOrNull() ?: all.filter { shelfKey(it.name) == key }.singleOrNull())?.let { return it }
        ordinal.indices.firstOrNull { ordinal[it].matches(name) }?.let { return between.getOrNull(it) }
        if (last.matches(name)) return between.last()
        if (key.length < 3) return null
        // "Micro" for Microeconomics, when no other begins like that.
        return between.filter { shelf -> shelfKey(shelf.name).let { it.startsWith(key) || " $key " in " $it " } }.singleOrNull()
    }
    meant(text)?.let { return listOf(it) }
    val rest = hesitation.replace(text, "")
    if (rest != text) meant(rest)?.let { return listOf(it) }
    val parts = rest.split(pattern(" and (?:also )?(?:in )?|, "))
    return if (parts.size < 2) null else parts.map { meant(it) ?: return null }.distinct()
}
