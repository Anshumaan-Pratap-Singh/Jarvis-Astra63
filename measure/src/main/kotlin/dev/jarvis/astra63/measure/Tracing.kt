package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.notes.categoryFor
import dev.jarvis.astra63.core.notes.placesIn
import dev.jarvis.astra63.core.notes.topicFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile

/** Writes down every question and answer. */
private class Heard(private val brain: Brain, private val out: StringBuilder) : Brain by brain {
    override fun reply(prompt: Prompt): Flow<String> {
        out.append("\n    ${prompt.system.take(70)} / ${prompt.message.replace("\n", " | ")} => ")
        return brain.reply(prompt).onEach(out::append)
    }
}

private suspend fun Brain.ask(system: String, examples: List<Pair<String, String>>, message: String, most: Int = 60): String {
    val answer = StringBuilder()
    reply(Prompt(0, system, examples.mapIndexed { index, (asked, said) -> Exchange(index.toLong(), asked, said) }, message, aside = true)).takeWhile { '\n' !in answer.trimStart() && answer.length < most }.collect(answer::append)
    return answer.toString().trim().lineSequence().first()
}

private const val NAMES = "You see one note. Write every name of a place in it, exactly as it stands there, with semicolons between them. " +
    "A place is somewhere that one can go: a restaurant, café, pub, shop, hotel, museum, park, building, beach, mountain, town or country. If there is none, write None."
private val nameExamples = listOf(
    "Note: The pancakes at Lowlander were the best I've ever had\nPlaces:" to "Lowlander", "Note: I want to see the Prado and the Retiro Park in Madrid\nPlaces:" to "the Prado; the Retiro Park; Madrid", "Note: The kitchen light flickers\nPlaces:" to "None",
    "Note: We went to Norway last winter and it was freezing\nPlaces:" to "Norway", "Note: Climb Mount Etna one day\nPlaces:" to "Mount Etna", "Note: Priya wants to borrow my bike\nPlaces:" to "None", "Note: My cousin Theo lives in Lisbon\nPlaces:" to "Lisbon",
    "Note: The Old Ship does live music on Sundays\nPlaces:" to "the Old Ship",
)
private const val KIND = "You see a note and a name in it. Say what the name stands for, in one word: place, person, company, thing or event. A restaurant, pub, hotel, museum, building, mountain, town and country are places."
private fun kind(note: String, name: String) = "Note: $note\nName: $name\nIt is a:"
private val kindExamples = listOf(
    kind("The pancakes at Lowlander were the best I've ever had", "Lowlander") to "place", kind("Theo lent me his copy of Dune", "Theo") to "person", kind("Theo lent me his copy of Dune", "Dune") to "thing",
    kind("Norway was freezing", "Norway") to "place", kind("Netflix costs more now", "Netflix") to "company", kind("The Old Ship does live music on Sundays", "Old Ship") to "place", kind("The Great Fire destroyed the city", "Great Fire") to "event",
)
private const val WENT = "You see a note and a place in it. Say Yes if the person who wrote the note has been to that place, wants to go there, or says what it is like. " +
    "Say No if the note is about something else and the place only says where somebody lives, works or comes from, where a train or a parcel goes, or where something happened in history."
private fun went(note: String, name: String) = "Note: $note\nPlace: $name\nHave they been there, do they want to go, or do they say what it is like?"
private val wentExamples = listOf(
    went("The pancakes at Lowlander were the best I've ever had", "Lowlander") to "Yes", went("My cousin Theo lives in Lisbon", "Lisbon") to "No", went("Climb Mount Etna one day", "Mount Etna") to "Yes",
    went("The bus to Bristol was late", "Bristol") to "No", went("The Old Ship does live music on Sundays", "Old Ship") to "Yes", went("The Berlin Wall fell in 1989", "Berlin") to "No", went("The Prado at night was magical", "Prado") to "Yes",
    went("Norway was freezing but lovely", "Norway") to "Yes", went("Sales in Germany went up", "Germany") to "No",
)
private const val IN = "Say where a famous place is. Write only the city and the country, or only the country if it is not in a city. If the place isn't famous, write Unknown."
private val inExamples = listOf(
    "Where is the Colosseum?" to "Rome, Italy", "Where is Loch Ness?" to "United Kingdom", "Where is Marco's Pizza?" to "Unknown", "Where is Sagrada Família?" to "Barcelona, Spain", "Where is Mount Fuji?" to "Japan",
    "Where is the Red Lion?" to "Unknown", "Where is the Rijksmuseum?" to "Amsterdam, Netherlands", "Where is the Statue of Liberty?" to "New York, United States", "Where is Riverside Café?" to "Unknown",
)
private const val STUDIES = "You see one note that a student wrote. Say Yes if it is about university: a lecture, seminar, module, reading, essay, coursework, dissertation or exam of theirs, or a theory, fact or term from an academic subject. " +
    "Say No if it is about something that they make, build, cook, play or organise for themselves, or about home, health, friends or a job."
private fun studies(note: String) = "Note: $note\nIs it about university?"
private val studiesExamples = listOf(
    studies("Photosynthesis turns light into sugar") to "Yes", studies("Mum's lasagne needs two hours in the oven") to "No", studies("The statistics coursework is due on Monday") to "Yes",
    studies("My drone needs a new propeller and better code for landing") to "No", studies("My sister has an exam tomorrow") to "No", studies("Weber thought that the Protestant ethic helped capitalism grow") to "Yes",
    studies("Soup: roast the tomatoes first, then blend them") to "No", studies("Ask Dr Hale which chapters the seminar covers") to "Yes", studies("Chapter three of my novel needs a better ending") to "No",
    studies("A derivative measures how fast a function changes") to "Yes", studies("The chess club meets on Thursdays") to "No",
)
private const val SIDE = "A student's note is either about their university course, or about a project that they do for themselves. Write University or Own project."
private fun side(note: String) = "Note: $note\nIt is about:"
private val sideExamples = listOf(
    side("The statistics coursework is due on Monday") to "University", side("My drone needs a new propeller and better code for landing") to "Own project", side("Photosynthesis turns light into sugar") to "University",
    side("Chapter three of my novel needs a better ending") to "Own project", side("My essay on the Weimar Republic needs more sources") to "University", side("Sew the sails of the model boat") to "Own project",
)

private val capital = Regex("(?:\\p{Lu}[\\p{L}\\p{N}'’&-]*)(?:\\s+(?:(?:de|of|la|le|du|the|d'|and)\\s+)?\\p{Lu}[\\p{L}\\p{N}'’&-]*)*")

internal suspend fun StringBuilder.tracing(brain: Brain, categories: List<Shelf>, filed: List<String>, placed: List<String>) {
    val heard = Heard(brain, this)
    for (text in placed) {
        appendLine("\nPLACE $text")
        val note = Note(text, text, 0, 0)
        val found = heard.placesIn(note, setOf("United Kingdom"))
        appendLine("\n  now: $found")
        appendLine("  names: ${brain.ask(NAMES, nameExamples, "Note: $text\nPlaces:", 160)}")
        val names = capital.findAll(text).map { it.value }.flatMap { if (text.startsWith(it) && ' ' in it) listOf(it, it.substringAfter(' ')) else listOf(it) }.filter { it.length > 1 && it != "The" }.distinct().toList()
        for (name in names) appendLine("  [$name] kind ${brain.ask(KIND, kindExamples, kind(text, name), 12)}, went ${brain.ask(WENT, wentExamples, went(text, name), 12)}, in ${brain.ask(IN, inExamples, "Where is $name?")}")
    }
    for (text in filed) {
        appendLine("\nFILE $text")
        val note = Note(text, text, 0, 0)
        val yes = categories.filter { brain.categoryFor(note, listOf(it)) != null }.map { it.name }
        appendLine("  yes to $yes, choice ${brain.topicFor(note, categories)?.name}, studies ${brain.ask(STUDIES, studiesExamples, studies(text), 12)}, side ${brain.ask(SIDE, sideExamples, side(text), 16)}")
    }
}
