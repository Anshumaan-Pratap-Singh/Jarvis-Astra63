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

private const val MODULE = "You sort a student's university notes into modules. You see one note and the modules so far. Write the name of the module that the note belongs to. " +
    "If it fits none of them, write the usual name of its academic subject, in one to three words. If the note doesn't show which subject it is about, write None."
private fun moduleOf(note: String, modules: List<String>) = "Modules: ${modules.joinToString("; ").ifEmpty { "none yet" }}\nNote: $note\nModule:"
private val moduleExamples = listOf(
    moduleOf("Photosynthesis turns light into sugar", emptyList()) to "Biology", moduleOf("A derivative measures how fast a function changes", listOf("Biology", "Calculus")) to "Calculus",
    moduleOf("The library is open until ten during exams", listOf("Biology")) to "None", moduleOf("Weber thought that the Protestant ethic helped capitalism grow", listOf("Biology", "Calculus")) to "Sociology",
    moduleOf("The statistics coursework is due on Monday", listOf("Calculus")) to "Statistics", moduleOf("Enzymes stop working when it is too hot", listOf("Calculus", "Biology")) to "Biology",
)
private const val EVERY = "You sort a student's university notes into modules. You see one note and the modules. Write every module that could teach what the note says, with semicolons between them. " +
    "Often that is only one, and sometimes two. If the note doesn't show what it is about, write Unclear."
private fun every(note: String, modules: List<String>) = "Modules: ${modules.joinToString("; ")}\nNote: $note\nTaught in:"
private val everyExamples = listOf(
    every("Photosynthesis turns light into sugar", listOf("Biology", "Calculus", "Physics")) to "Biology", every("Enzymes lower the energy that a reaction needs", listOf("Calculus", "Biology", "Chemistry")) to "Biology; Chemistry",
    every("The lecture moved to room 3 on Thursday", listOf("Biology", "Chemistry")) to "Unclear", every("A derivative measures how fast a function changes", listOf("Physics", "Calculus", "Biology")) to "Calculus",
    every("The speed of a falling ball is the integral of its acceleration", listOf("Biology", "Physics", "Calculus")) to "Physics; Calculus", every("Cells divide by mitosis", listOf("Chemistry", "Physics", "Biology")) to "Biology",
    every("Ask Dr Hale whether the essay can be late", listOf("Physics", "Calculus")) to "Unclear",
)
private const val TEACHES = "You see a university module and one of a student's notes. Say Yes if that module would teach what the note says. Say No if another subject would."
private fun teaches(note: String, module: String) = "Module: $module\nNote: $note\nWould it be taught there?"
private val teachesExamples = listOf(
    teaches("Photosynthesis turns light into sugar", "Biology") to "Yes", teaches("Photosynthesis turns light into sugar", "Calculus") to "No", teaches("Enzymes lower the energy that a reaction needs", "Chemistry") to "Yes",
    teaches("A derivative measures how fast a function changes", "Biology") to "No", teaches("Cells divide by mitosis", "Chemistry") to "No", teaches("The speed of a falling ball is the integral of its acceleration", "Calculus") to "Yes",
    teaches("The lecture moved to room 3 on Thursday", "Physics") to "No",
)
private val five = listOf("Microeconomics", "Macroeconomics", "Statistics", "Econometrics", "Economic History")

/** Clear ones, then ones that two modules could teach, and then ones that say nothing about their module. */
private val sorted = listOf(
    "If demand is inelastic, a higher price brings in more money" to "Mi", "A monopoly sets its price where marginal revenue equals marginal cost" to "Mi", "A p-value is the chance of data at least this extreme if nothing is going on" to "St",
    "The spinning jenny let one worker spin many threads at once" to "Hi", "The variance is the average squared distance from the mean" to "St", "Fiscal policy means changing taxes and public spending" to "Ma", "GDP adds up everything that a country makes in a year" to "Ma",
    "Fixed effects remove whatever stays the same for each person in a panel" to "Ec", "Enclosure pushed small farmers off common land" to "Hi", "Consumer surplus is the area under the demand curve and above the price" to "Mi",
    "The gold standard tied money to gold until the 1930s" to "Hi/Ma", "Ordinary least squares picks the line with the smallest squared errors" to "St/Ec", "Hyperinflation in Germany in 1923 destroyed people's savings" to "Hi/Ma",
    "The Bank of England raised interest rates to slow inflation" to "Ma", "The New Deal used public works to fight unemployment in the 1930s" to "Hi/Ma", "A regression coefficient is biased when a variable is left out" to "St/Ec",
    "Minimum wages can cause unemployment when they are above the market wage" to "Mi/Ma", "A confidence interval gets narrower as the sample grows" to "St/Ec", "Trade tariffs in the 1930s made the depression worse" to "Hi/Ma", "Heteroscedasticity means that the errors don't all have the same spread" to "St/Ec",
    "The lecture moved to room 3 on Thursday" to "?", "The essay counts for forty percent" to "?", "Read chapter 12 before Tuesday" to "?", "Ask Dr Lane what the exam covers" to "?", "The problem sheet is due on 4 March" to "?",
)

internal suspend fun StringBuilder.tracingModules(brain: Brain) {
    for ((note, wanted) in sorted) {
        val (there, back) = listOf(five, five.reversed()).map { brain.ask(MODULE, moduleExamples, moduleOf(note, it), 40) }
        val (all, allBack) = listOf(five, five.reversed()).map { brain.ask(EVERY, everyExamples, every(note, it), 90) }
        val yes = five.filter { brain.ask(TEACHES, teachesExamples, teaches(note, it), 12).startsWith("Yes") }
        appendLine("MODULE [$wanted] one $there / $back, every $all / $allBack, teaches $yes: $note")
    }
}
