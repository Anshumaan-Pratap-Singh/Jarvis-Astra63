package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.memory.LongTermMemory

/*
 * What the language model decides about categories, and about two notes that may contradict each other. A small model
 * answers one plain question at a time far better than several at once. Measure every change with the workflow's "sort" set.
 */

private const val FITS = "You sort a person's notes into the categories that they made. You see one category and one note. " +
    "Say Yes only if that person would look for this note in that category. Say No if it only sounds a little like it, or if it would fit anywhere."

private fun fits(category: String, note: String) = "Category: $category\nNote: $note\nDoes it belong there?"

private val fitsExamples = listOf(
    fits("Recipes", "Mum's lasagne needs two hours in the oven") to "Yes",
    fits("Projects I'm working on", "The dentist is on 3 May 2027") to "No",
    fits("Projects I'm working on", "I'm building a chess program and need to finish the move generator") to "Yes",
    fits("Holidays", "The kitchen light flickers") to "No",
    fits("Projects I'm working on", "I like my coffee without milk") to "No",
    fits("Health", "My knee hurts after running") to "Yes",
    fits("Books", "I park my bike in the hall") to "No",
    fits("Projects I'm working on", "The garden wall still needs a second row of bricks before June") to "Yes",
).asExamples()

/** The first category that [note] belongs in, or null. In doubt it stays unsorted, where the owner sees it. */
suspend fun Brain.categoryFor(note: Note, categories: List<Shelf>): Shelf? = categories.firstOrNull { category ->
    line(FITS, fitsExamples, fits(if (category.kind == ShelfKind.PROJECTS) "${category.name} (things they are making, building or planning)" else category.name, shown(note)), 12).startsWith("yes", ignoreCase = true)
}

private const val WHICH = "You sort a person's notes. You see one note and a list of topics. Write the number of the topic that the note is about. If it is about none of them, write None."

private fun which(note: String, topics: List<String>) = "Note: $note\n" + topics.mapIndexed { index, name -> "${index + 1}. $name" }.joinToString("\n")

private val whichExamples = listOf(
    which("Owen's drum kit needs new cymbals", listOf("Garden", "Owen's music", "Taxes")) to "2",
    which("The passport office opens at nine", listOf("Chess program", "Garden wall")) to "None",
    which("The move generator forgets castling", listOf("Chess program", "Garden wall")) to "1",
    which("I want to learn to sail", listOf("Kitchen", "Spanish")) to "None",
).asExamples()

/** The topic that [note] is about, or null. */
suspend fun Brain.topicFor(note: Note, topics: List<Shelf>): Shelf? {
    for (some in topics.chunked(TOPICS_AT_ONCE)) {
        val answer = line(WHICH, whichExamples, which(shown(note), some.map { it.name }), 12)
        Regex("^\\D{0,8}(\\d+)").find(answer)?.groupValues?.get(1)?.toIntOrNull()?.let { some.getOrNull(it - 1) }?.let { return it }
    }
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
