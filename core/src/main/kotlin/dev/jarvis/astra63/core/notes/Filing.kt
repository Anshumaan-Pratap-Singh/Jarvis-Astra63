package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.terms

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
    "Say No if it is a fact, an appointment, a habit, something to learn, work for school or university, or about somebody else."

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
    builds("The statistics coursework is due on Monday") to "No",
).asExamples()

private const val STUDIES = "You see one note that a student wrote. Say Yes if it is about their own university work: a lecture, seminar, module, reading, essay, coursework, problem sheet, dissertation or exam, or something from an academic subject that they are learning. " +
    "Say No if it is about anything else, such as a hobby, an app or a club of theirs, a job, health, home, or somebody else's studies."

private fun studies(note: String) = "Note: $note\nIs it about their university work?"

private val studiesExamples = listOf(
    studies("Photosynthesis turns light into sugar") to "Yes",
    studies("I'm building a chess program and need to finish the move generator") to "No",
    studies("The statistics coursework is due on Monday") to "Yes",
    studies("My sister has an exam tomorrow") to "No",
    studies("Weber thought that the Protestant ethic helped capitalism grow") to "Yes",
    studies("Mum's lasagne needs two hours in the oven") to "No",
    studies("Ask Dr Hale which chapters the seminar covers") to "Yes",
    studies("The chess club meets on Thursdays") to "No",
    studies("Chapter three of my novel needs a better ending") to "No",
    studies("A derivative measures how fast a function changes") to "Yes",
).asExamples()

private const val COURSE = "You see one note that a student wrote. Say Yes if it is about university: a lecture, seminar, module, reading, essay, coursework, dissertation or exam of theirs, or a theory, fact or term from an academic subject. " +
    "Say No if it is about something that they make, build, cook, play or organise for themselves, or about home, health, friends or a job."

private fun course(note: String) = "Note: $note\nIs it about university?"

private val courseExamples = listOf(
    course("Photosynthesis turns light into sugar") to "Yes",
    course("Mum's lasagne needs two hours in the oven") to "No",
    course("The statistics coursework is due on Monday") to "Yes",
    course("My drone needs a new propeller and better code for landing") to "No",
    course("My sister has an exam tomorrow") to "No",
    course("Weber thought that the Protestant ethic helped capitalism grow") to "Yes",
    course("Soup: roast the tomatoes first, then blend them") to "No",
    course("Ask Dr Hale which chapters the seminar covers") to "Yes",
    course("Chapter three of my novel needs a better ending") to "No",
    course("A derivative measures how fast a function changes") to "Yes",
    course("The chess club meets on Thursdays") to "No",
).asExamples()

private const val MODULE = "You sort a student's university notes into modules. You see one note and the modules so far. Write the name of the module that the note belongs to. " +
    "If it fits none of them, write the usual name of its academic subject, in one to three words. If the note doesn't show which subject it is about, write None."

private fun moduleOf(note: String, modules: List<String>) = "Modules: ${modules.joinToString("; ").ifEmpty { "none yet" }}\nNote: $note\nModule:"

private val moduleExamples = listOf(
    moduleOf("Photosynthesis turns light into sugar", emptyList()) to "Biology",
    moduleOf("A derivative measures how fast a function changes", listOf("Biology", "Calculus")) to "Calculus",
    moduleOf("The library is open until ten during exams", listOf("Biology")) to "None",
    moduleOf("Weber thought that the Protestant ethic helped capitalism grow", listOf("Biology", "Calculus")) to "Sociology",
    moduleOf("The statistics coursework is due on Monday", listOf("Calculus")) to "Statistics",
    moduleOf("Enzymes stop working when it is too hot", listOf("Calculus", "Biology")) to "Biology",
).asExamples()

private const val THEME = "You sort a student's notes in one module into the topics of that module. You see one note. Write the topic that it is about, in one to three words from the note. " +
    "If the note is only about a date, a room, a teacher or a mark, write None."

private fun themeOf(note: String, module: String) = "Module: $module\nNote: $note\nTopic:"

private val themeExamples = listOf(
    themeOf("Photosynthesis turns light into sugar", "Biology") to "Photosynthesis",
    themeOf("The lecture moved to room 3 on Thursday", "Calculus") to "None",
    themeOf("A derivative measures how fast a function changes", "Calculus") to "Derivatives",
    themeOf("Weber thought that the Protestant ethic helped capitalism grow", "Sociology") to "Protestant ethic",
    themeOf("The coursework is due on Monday", "Statistics") to "None",
    themeOf("My essay on why the Weimar Republic fell needs three more sources", "History") to "Weimar Republic",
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

private suspend fun Brain.saysYes(system: String, examples: List<Exchange>, message: String) = line(system, examples, message, 12).startsWith("yes", ignoreCase = true)

/** Which of [names] the model wrote, whatever stands around it. */
private suspend fun Brain.named(note: String, names: List<String>): Int? {
    val answer = shelfKey(line(WHERE, whereExamples, where(note, names), 16).removePrefix("Category:"))
    return names.indices.filter { shelfKey(names[it]) == answer }.ifEmpty { names.indices.filter { shelfKey(names[it]) in answer } }.firstOrNull()
}

/** The category that [note] belongs in. None when it fits nowhere, where the owner sees it under "Not sorted", and several when only they can tell. */
suspend fun Brain.categoriesFor(note: Note, categories: List<Shelf>): List<Shelf> {
    val (own, plain) = categories.partition { it.kind != ShelfKind.PLAIN }
    val words = shown(note)
    // An essay is something that they write in several steps too, but Projects are for what they do outside university. Asked in only
    // one way, it takes a game or a recipe for something to learn, or a brother's exam for the owner's.
    own.find { it.kind == ShelfKind.EDUCATION }?.let { if (saysYes(STUDIES, studiesExamples, studies(words)) && saysYes(COURSE, courseExamples, course(words))) return listOf(it) }
    val project = own.find { it.kind == ShelfKind.PROJECTS }?.takeIf { saysYes(BUILDS, buildsExamples, builds(words)) }
    val fitting = listOfNotNull(project) + plain.filter { saysYes(FITS, fitsExamples, fits(it.name, words)) }
    if (fitting.size < 2) return fitting
    // It says yes too easily, so when it does so for several it has to choose, once in each order. Whoever is unsure goes by the order.
    val chosen = listOf(categories, categories.asReversed()).mapNotNull { all -> named(words, all.map { it.name })?.let(all::get) }.filter { it in fitting }.distinct()
    return chosen.ifEmpty { listOfNotNull(project) }
}

/** The topic that [note] is about, or null. */
suspend fun Brain.topicFor(note: Note, topics: List<Shelf>): Shelf? {
    val words = shown(note)
    // A note that has a word of only one topic's name needs no judge.
    val own = terms(words).toSet()
    topics.filter { topic -> terms(topic.name).any { it in own } }.singleOrNull()?.let { return it }
    for (some in topics.chunked(TOPICS_AT_ONCE)) named(words, some.map { it.name })?.let { return some[it] }
    return null
}

private const val TOPICS_AT_ONCE = 9

/** What a note is put on, from the outside in: shelves that are there already, and then the [names] of new ones. Only the owner can tell which it is of those [between]. */
data class Destination(val shelf: Shelf, val names: List<String> = emptyList(), val between: List<Shelf> = emptyList())

/** The module that [note] is for, and the topic in it, as far as the note shows them. */
suspend fun Brain.moduleFor(note: Note, education: Shelf, all: List<Shelf>): Destination {
    val words = shown(note)
    val own = terms(words).toSet()
    fun List<Shelf>.namedInNote() = filter { shelf -> terms(shelf.name).let { it.isNotEmpty() && it.all(own::contains) } }
    val modules = all.inside(education)
    val named = modules.namedInNote()
    if (named.size > 1) return Destination(education, between = named)
    val module = named.firstOrNull() ?: run {
        // Whoever is unsure goes by the order, so it is asked once in each.
        val said = (if (modules.size < 2) listOf(modules) else listOf(modules, modules.asReversed()))
            .map { some -> newName(line(MODULE, moduleExamples, moduleOf(words, some.map { it.name }), 40).removePrefix("Module:")) }
        val found = said.map { name -> modules.called(name) }
        val fitting = found.filterNotNull().distinct()
        if (fitting.size > 1) return Destination(education, between = fitting)
        // The lecture moved, but which one?
        if (said.all { it == null }) return Destination(education, between = modules.takeIf { it.size > 1 }.orEmpty())
        fitting.firstOrNull() ?: said.firstNotNullOf { it }.let { name -> return Destination(education, listOfNotNull(name, themeFor(words, own, name))) }
    }
    val topics = all.inside(module)
    topics.namedInNote().singleOrNull()?.let { return Destination(it) }
    val name = themeFor(words, own, module.name)
    // "Demand" and "Elasticity of demand" may be the same topic, so the model chooses from those that are there first.
    topics.find { name != null && shelfKey(it.name) == shelfKey(name) }?.let { return Destination(it) }
    topicFor(note, topics)?.let { return Destination(it) }
    return Destination(module, listOfNotNull(name))
}

/** The one of these modules that the model means by [name]. It calls Microeconomics "Economics", too. */
private fun List<Shelf>.called(name: String?): Shelf? {
    val key = shelfKey(name ?: return null)
    return find { shelfKey(it.name) == key } ?: filter { key.length > 5 && shelfKey(it.name).endsWith(key) }.singleOrNull()
}

/** A topic has to come from the note itself, or a small model makes one up. */
private suspend fun Brain.themeFor(note: String, own: Set<String>, module: String): String? =
    newName(line(THEME, themeExamples, themeOf(note, module), 48).removePrefix("Topic:"))?.takeIf { name -> shelfKey(name) != shelfKey(module) && terms(name).any { it in own } }

private val noName = Regex("^(?:none|no|not|unknown|university|module|modules|coursework|essay|exam|lecture|seminar|general|other|note|topic)\\b", RegexOption.IGNORE_CASE)
private fun newName(said: String) = shelfName(said).takeIf { it.isNotEmpty() && it.split(' ').size <= 4 && !noName.containsMatchIn(it) }?.replaceFirstChar(Char::uppercase)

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
