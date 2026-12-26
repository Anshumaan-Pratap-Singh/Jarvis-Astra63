package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Topic
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.estimateTokens
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.toldToOwner
import java.util.UUID
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeout

/**
 * Sorts the owner's notes and memories by itself, while the phone has nothing else to do: it links those that belong
 * together, groups linked ones into topics, and writes a short summary of each.
 *
 * Closeness only suggests which two to compare. The language model decides, and it only ever writes names and summaries,
 * which are kept apart from what the owner said. Every step is saved, so it can be cancelled at any moment.
 */
class Organiser(private val brain: Brain, private val memory: LongTermMemory, private val notes: LinkedNotes) {
    /** Does the next [steps] steps at most, and returns how many there were. Cancel it as soon as the owner wants something. */
    suspend fun work(steps: Int = Int.MAX_VALUE): Int {
        memory.catchUp()
        notes.catchUp()
        repeat(steps) { if (!step()) return it }
        return steps
    }

    private suspend fun step(): Boolean {
        val next = notes.unsorted()
        if (next != null) {
            val (note, near) = next
            val joined = near.filter { brain.belongTogether(note, it) }
            notes.sort(note, joined, near - joined.toSet())
            return true
        }
        val (members, old) = notes.unnamed() ?: return false
        val read = readable(members)
        // The name stays while it can, so the owner can find the topic again.
        val name = old?.name?.takeIf { it != UNNAMED } ?: brain.nameOf(read)
        notes.name(Topic(old?.id ?: UUID.randomUUID().toString(), name, brain.summaryOf(read), members.map { it.id }), members)
        return true
    }
}

private const val TIME_MS = 120_000L
private const val LETTERS = 280

/** Without a line break the model goes on to doubt what it has just decided, so only its first line counts. */
private suspend fun Brain.line(system: String, examples: List<Exchange>, message: String, most: Int): String {
    val answer = StringBuilder()
    withTimeout(TIME_MS) {
        awaitReady()
        reply(Prompt(0, system, examples, message, aside = true)).takeWhile { '\n' !in answer.trimStart() && answer.length < most }.collect(answer::append)
    }
    return answer.toString().trim().lineSequence().first().trim().trim('"', '“', '”', '*', '#', ' ')
}

private fun shown(note: Note): String {
    val text = brief(note.text.replace(Regex("\\s+"), " "), LETTERS)
    return if (note.title == null) text else "${note.title}: $text"
}

private const val TOGETHER = "You sort a person's notes. Two notes belong together only when they are about the same subject, the same person or the same plan. " +
    "Sharing a month, a mood or a kind of sentence is not enough. If they belong together, write the subject they share, in two to five words. If not, write None."

private val togetherExamples = listOf(
    "1. My brother Owen plays the drums\n2. Owen's concert is on Friday" to "Owen's music",
    "1. My dentist is on 3 May 2027\n2. The car needs new tyres in May" to "None",
    "1. I hate onions\n2. I'm scared of spiders" to "None",
    "1. Photosynthesis turns light into sugar\n2. Plants need magnesium to make chlorophyll" to "How plants make food",
    "1. I'm learning Spanish\n2. We're going to Madrid in the summer" to "Spanish and Madrid",
    "1. The kitchen light flickers\n2. I want to be a pilot" to "None",
).asExamples()

/** Whether two notes are about the same thing. In doubt they are not: a missing link does less harm than a wrong one. */
suspend fun Brain.belongTogether(first: Note, second: Note): Boolean {
    val subject = line(TOGETHER, togetherExamples, "1. ${shown(first)}\n2. ${shown(second)}", 80)
    return subject.isNotEmpty() && !Regex("^(?:none|no|not|neither|they (?:don't|do not|are not))\\b", RegexOption.IGNORE_CASE).containsMatchIn(subject)
}

/** What a topic is called when there is no better name, or not yet. */
internal const val UNNAMED = "Related notes"

private const val NAME = "You name a group of a person's own notes. Write only a title of two to four words that covers most of them."
private val group = "- My brother Owen plays the drums\n- Owen's concert is on Friday 4 June 2027\n- Owen wants new cymbals"
private val nameExamples = listOf(
    group to "Owen's music",
    "- The boiler was serviced in May 2026\n- The upstairs tap drips\n- Our plumber is called Reg" to "Plumbing at home",
).asExamples()

/** A title for a group of [notes], one to a line. */
suspend fun Brain.nameOf(notes: String): String {
    val name = line(NAME, nameExamples, notes, 60).trim('.', ':', '!', '"', '”', ' ')
    return name.split(' ').take(6).joinToString(" ").take(48).ifEmpty { UNNAMED }
}

private const val SUMMARY = "You write a short overview of a person's own notes for them. Write one or two plain sentences on one line that say what these notes hold, " +
    "using only what is in them. Say \"you\" to the person. Add nothing of your own."
private val summaryExamples = listOf(group to "Your brother Owen plays the drums and wants new cymbals. His concert is on Friday 4 June 2027.").asExamples()

/** What these [notes] hold, without any sentence that has a number of its own. */
suspend fun Brain.summaryOf(notes: String): String {
    val summary = line(SUMMARY, summaryExamples, notes, 420)
    // A number that isn't in the notes was made up, and so would be the rest of its sentence.
    val known = numbers.findAll(notes).map { it.value }.toSet()
    val sentences = Regex("[^.!?]+(?:[.!?](?=\\d)[^.!?]+)*[.!?]*").findAll(summary).map { it.value.trim() }.filter { it.isNotEmpty() }
    return sentences.filter { sentence -> numbers.findAll(sentence).all { it.value in known } && terms(sentence).isNotEmpty() }.joinToString(" ")
}

/** What is written in a [photo] and what it shows, for a model that can look at one. The owner checks it before it is kept. */
suspend fun Brain.wordsIn(photo: Attached.Photo): String {
    val answer = StringBuilder()
    withTimeout(TIME_MS) {
        awaitReady()
        reply(Prompt(0, LOOKING, emptyList(), "Write down the words in this picture, then say what it shows.", photo = photo.bytes, aside = true)).takeWhile { answer.length < MOST_WORDS }.collect(answer::append)
    }
    return answer.toString().trim()
}

private const val MOST_WORDS = 4_000
private const val LOOKING = "You help someone find their pictures again. First copy out every word that is written in the picture, exactly as it stands. " +
    "Then add one or two plain sentences on what the picture shows. If there are no words in it, only write those sentences. Add nothing that you can't see."

private val numbers = Regex("\\d+(?:[.,]\\d+)*")

private fun List<Pair<String, String>>.asExamples() = mapIndexed { index, (asked, answer) -> Exchange(index - 100L, asked, answer) }

/** As many of the [notes] as a model can take in at once. */
private fun readable(notes: List<Note>): String {
    var left = 700
    return notes.map { "- ${shown(if (it.fact) it.copy(text = toldToOwner(it.text)) else it)}" }.takeWhile { line ->
        left -= estimateTokens(line)
        left >= 0
    }.joinToString("\n")
}

/** Three things are the fewest that need a name, and with more than this no short summary could cover them. */
internal const val FEWEST = 3
private const val MOST = 14

/** Notes that hang together through [links], in groups with more links inside than between them. */
internal fun groupsIn(ids: List<String>, links: List<Pair<String, String>>): List<List<String>> {
    val beside = HashMap<String, MutableSet<String>>()
    for ((first, second) in links) {
        beside.getOrPut(first, ::LinkedHashSet) += second
        beside.getOrPut(second, ::LinkedHashSet) += first
    }
    fun connected(among: Set<String>, cut: (String, String) -> Boolean): List<List<String>> {
        val left = LinkedHashSet(among)
        return buildList {
            while (left.isNotEmpty()) {
                val group = LinkedHashSet<String>()
                val waiting = ArrayDeque(listOf(left.first()))
                while (waiting.isNotEmpty()) {
                    val id = waiting.removeFirst()
                    if (!group.add(id)) continue
                    left -= id
                    waiting += beside[id].orEmpty().filter { it in left && !cut(id, it) }
                }
                add(group.toList())
            }
        }
    }
    // Two groups that one single link joins are two subjects, so the links whose ends share the fewest neighbours go first.
    fun shared(first: String, second: String) = beside.getValue(first).count { it in beside.getValue(second) }
    fun split(group: List<String>, floor: Int): List<List<String>> {
        if (group.size <= MOST) return listOf(group)
        val parts = connected(group.toSet()) { a, b -> shared(a, b) < floor && beside.getValue(a).size > 1 && beside.getValue(b).size > 1 }
        return if (floor > 4) listOf(group) else parts.flatMap { split(it, floor + 1) }
    }
    val order = ids.withIndex().associate { it.value to it.index }
    return connected(ids.filter { it in beside }.toSet()) { _, _ -> false }.flatMap { split(it, 1) }.filter { it.size >= FEWEST }.map { group -> group.sortedBy { order[it] } }
}

/** Whether a group that has grown or lost a few is still the same topic. */
internal fun alike(group: List<String>, members: List<String>) = members.count { it in group } * 2 > maxOf(members.size, minOf(group.size, 2 * members.size))
