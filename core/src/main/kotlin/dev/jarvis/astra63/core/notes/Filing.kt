package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.memory.LongTermMemory

/*
 * What the language model decides about categories, and about two notes that may contradict each other. A small model
 * answers one plain question at a time far better than several at once. Measure every change with the workflow's "sort" set.
 */

private const val FITS = "You sort a person's notes into the categories that they made. You see one category and one note. " +
    "Say Yes if the note is about something that belongs to that category, so that the person would look for it there. Say No if it is about something else."

private fun fits(category: String, note: String) = "Category: $category\nNote: $note\nDoes it belong there?"

private val fitsExamples = listOf(
    fits("Recipes", "Mum's lasagne needs two hours in the oven") to "Yes",
    fits("Work", "I like my coffee without milk") to "No",
    fits("School", "Photosynthesis turns light into sugar") to "Yes",
    fits("Holidays", "The kitchen light flickers") to "No",
    fits("Work", "The meeting with Priya moved to Tuesday") to "Yes",
    fits("School", "My knee hurts after running") to "No",
    fits("Money", "The rent goes up to 900 pounds in May") to "Yes",
    fits("Books", "I park my bike in the hall") to "No",
).asExamples()

private const val BUILDS = "You see one note that a person wrote. Say Yes if it is about something that they are making, building, writing or planning themselves, which takes several steps. " +
    "Say No if it is a fact, an appointment, a habit, something to learn, or about somebody else."

private fun builds(note: String) = "Note: $note\nIs it about a project of theirs?"

private val buildsExamples = listOf(
    builds("I'm building a chess program and need to finish the move generator") to "Yes",
    builds("The optician is on 3 May 2027") to "No",
    builds("The garden wall still needs a second row of bricks before June") to "Yes",
    builds("I like my coffee without milk") to "No",
    builds("Chapter three of my novel needs a better ending") to "Yes",
    builds("Photosynthesis turns light into sugar") to "No",
    builds("My brother's dog is called Rex") to "No",
    builds("The sails of the model boat have to be sewn") to "Yes",
).asExamples()

private const val WHERE = "You sort a person's notes. You see one note and the names of their categories. Write the name of the one category that the note belongs to, exactly as it is written. If it belongs to none of them, write None."

private fun where(note: String, names: List<String>) = "Categories: ${names.joinToString("; ")}\nNote: $note\nCategory:"

private val whereExamples = listOf(
    where("Mum's lasagne needs two hours in the oven", listOf("Work", "Cooking", "Money")) to "Cooking",
    where("The kitchen light flickers", listOf("Holidays", "Books", "Work")) to "None",
    where("Photosynthesis turns light into sugar", listOf("School", "Music", "Things I'm building")) to "School",
    where("I'm sewing the sails of the model boat", listOf("School", "Sport", "Things I'm building")) to "Things I'm building",
    where("My brother's dog is called Rex", listOf("Things I'm building", "Money", "School")) to "None",
    where("The rent goes up to 900 pounds in May", listOf("Money", "Cooking", "Holidays")) to "Money",
    where("I park my bike in the hall", listOf("Cooking", "Holidays", "Books")) to "None",
).asExamples()

private const val PART = "You sort a person's notes. You see the name of a topic and one note. Say Yes if the note is about that topic or a part of it, even when it doesn't name it. Say No if it is about something else."

private fun part(topic: String, note: String) = "Topic: $topic\nNote: $note\nIs the note about this topic?"

private val partExamples = listOf(
    part("Owen's music", "The drum kit needs new cymbals") to "Yes",
    part("Owen's music", "The passport office opens at nine") to "No",
    part("Chess program", "The move generator forgets castling") to "Yes",
    part("Garden wall", "The move generator forgets castling") to "No",
    part("Garden wall", "Order forty more bricks") to "Yes",
    part("Kitchen", "My passport runs out in May") to "No",
    part("Model boat", "The sails have to be sewn again") to "Yes",
    part("Chess program", "The sails have to be sewn again") to "No",
).asExamples()

private suspend fun Brain.saysYes(system: String, examples: List<Exchange>, message: String) = line(system, examples, message, 12).startsWith("yes", ignoreCase = true)

/** Which of [names] the model wrote, whatever stands around it. */
private suspend fun Brain.named(note: String, names: List<String>): Int? {
    val answer = shelfKey(line(WHERE, whereExamples, where(note, names), 16).removePrefix("Category:"))
    return names.indices.filter { shelfKey(names[it]) == answer }.ifEmpty { names.indices.filter { shelfKey(names[it]) in answer } }.firstOrNull()
}

/** The first category that [note] belongs in, or null. In doubt it stays unsorted, where the owner sees it. */
suspend fun Brain.categoryFor(note: Note, categories: List<Shelf>, way: Int = 1): Shelf? {
    val (projects, plain) = categories.partition { it.kind == ShelfKind.PROJECTS }
    val words = shown(note)
    suspend fun project() = projects.firstOrNull()?.takeIf { saysYes(BUILDS, buildsExamples, builds(words)) }
    return when (way) {
        1 -> plain.firstOrNull { saysYes(FITS, fitsExamples, fits(it.name, words)) } ?: project()
        2 -> project() ?: plain.firstOrNull { saysYes(FITS, fitsExamples, fits(it.name, words)) }
        3 -> named(words, plain.map { it.name } + projects.map { "Things I'm building" })?.let { (plain + projects)[it] }
        4 -> project() ?: named(words, plain.map { it.name })?.let { plain[it] }
        // The one that it names has to fit as well.
        else -> named(words, plain.map { it.name })?.let { plain[it] }?.takeIf { saysYes(FITS, fitsExamples, fits(it.name, words)) } ?: project()
    }
}

/** The topic that [note] is about, or null. */
suspend fun Brain.topicFor(note: Note, topics: List<Shelf>, way: Int = 1): Shelf? {
    val words = shown(note)
    if (way == 1) return topics.firstOrNull { saysYes(PART, partExamples, part(it.name, words)) }
    for (some in topics.chunked(TOPICS_AT_ONCE)) named(words, some.map { it.name })?.let { at -> if (way == 2 || saysYes(PART, partExamples, part(some[at].name, words))) return some[at] }
    return null
}

private const val TOPICS_AT_ONCE = 9

private const val CONTRADICTS = "You see two things that a person wrote down at different times. Say Yes if they can't both be true or both be followed now, so that one of them must be wrong or out of date. " +
    "Say No if both can be true, even when they are about the same thing."

private fun twoThings(old: String, new: String) = "Earlier: $old\nNow: $new\nDo they contradict each other?"

private val contradictsExamples = listOf(
    twoThings("Owen's concert is on Friday", "Owen's concert is on Saturday") to "Yes",
    twoThings("Owen's concert is on Friday", "Owen's concert is at the town hall") to "No",
    twoThings("I decided to stop eating meat", "I've decided to try the steak place every month") to "Yes",
    twoThings("Priya likes tea", "Priya likes coffee too") to "No",
    twoThings("We'll paint the hall blue", "The hall will be white") to "Yes",
    twoThings("The car needs new tyres", "I washed the car") to "No",
    twoThings("I decided to save money this year", "I'm going to buy the new phone") to "Yes",
    twoThings("I run on Mondays", "I swim on Thursdays") to "No",
).asExamples()

/** Whether the owner can't mean both. */
suspend fun Brain.contradicts(old: String, new: String): Boolean =
    line(CONTRADICTS, contradictsExamples, twoThings(brief(old, LETTERS), brief(new, LETTERS)), 12).startsWith("yes", ignoreCase = true)

/**
 * Lets these notes ask [brain] what disagrees, and keep what the owner wants remembered in [memory].
 *
 * @param ready Whether the model is loaded. Nobody should wait for that before a note is saved.
 */
fun LinkedNotes.asks(brain: Brain, memory: LongTermMemory, ready: () -> Boolean) {
    contradicts = { old, new -> if (ready()) brain.contradicts(old, new) else throw PartFailure("The language model isn’t loaded.") }
    keepFact = { said -> memory.command("Remember that $said") }
    changeFact = memory::edit
}
