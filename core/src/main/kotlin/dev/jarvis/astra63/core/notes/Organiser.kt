package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.ShelfKind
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
 * together, groups linked ones into topics, writes a short summary of each, and puts everything into the owner's categories.
 *
 * Closeness only suggests which two to compare. The language model decides, and it only ever writes names and summaries,
 * which are kept apart from what the owner said. Every step is saved, so it can be cancelled at any moment.
 */
class Organiser(private val brain: Brain, private val memory: LongTermMemory, private val notes: LinkedNotes) {
    /**
     * Does the next [steps] steps at most, and returns how many there were. Cancel it as soon as the owner wants something.
     *
     * @param before Called before each step.
     */
    suspend fun work(steps: Int = Int.MAX_VALUE, before: suspend () -> Unit = {}): Int {
        memory.catchUp()
        notes.catchUp()
        repeat(steps) {
            before()
            if (!step()) return it
        }
        return steps
    }

    private suspend fun step(): Boolean {
        val next = notes.unsorted()
        if (next != null) {
            val (note, near) = next.note to next.near
            // A small model says yes too easily, so what little speaks for is asked again the other way round.
            val joined = near.filter { brain.belongTogether(note, it) && (it.id in next.clear || brain.belongTogether(it, note)) }
            notes.sort(note, joined, near - joined.toSet())
            return true
        }
        val (members, old) = notes.unnamed() ?: return file()
        val read = readable(members)
        // The name stays while it can, so the owner can find the topic again.
        val name = old?.name?.takeIf { it != UNNAMED } ?: brain.nameOf(read)
        notes.name(Topic(old?.id ?: UUID.randomUUID().toString(), name, brain.summaryOf(read), members.map { it.id }), members)
        return true
    }

    /** Puts one note into the owner's categories. That comes last, because the groups of linked notes help with it. */
    private suspend fun file(): Boolean {
        val next = notes.unfiled() ?: return spot()
        val shelves = next.shelves
        val fitting = brain.categoriesFor(next.note, shelves.filter { it.parent == null })
        if (fitting.size > 1) {
            notes.file(next.note, shelves, null, between = fitting)
            return true
        }
        val category = fitting.firstOrNull()
        if (category?.kind == ShelfKind.EDUCATION) {
            val into = brain.moduleFor(next.note, category, shelves)
            notes.file(next.note, shelves, into.shelf, into.names, into.between)
            return true
        }
        val topics = category?.let { shelves.inside(it) }.orEmpty()
        val known = topics.find { next.group != null && shelfKey(it.name) == shelfKey(next.group) } ?: if (topics.isEmpty()) null else brain.topicFor(next.note, topics)
        val sub = known?.let { shelves.inside(it) }.orEmpty()
        val shelf = (if (sub.isEmpty()) null else brain.topicFor(next.note, sub)) ?: known ?: category
        // Every project has a page of its own. Elsewhere a topic needs several notes, which are found later.
        val new = if (known == null && category?.kind == ShelfKind.PROJECTS) next.group ?: brain.nameOf("- ${shown(next.note)}").takeIf { it != UNNAMED } else null
        notes.file(next.note, shelves, shelf, listOfNotNull(new))
        return true
    }

    /** Finds the places that matter in one note. */
    private suspend fun spot(): Boolean {
        val (note, known) = notes.unspotted() ?: return judge()
        notes.spotted(note, brain.placesIn(note, known))
        return true
    }

    /** Finds out whether a name is somebody that the owner knows. Each of them gets a place of their own. */
    private suspend fun judge(): Boolean {
        val (name, note) = notes.unjudged() ?: return notes.settle()
        notes.judged(name, brain.isKnown(name, note))
        return true
    }
}

private const val TIME_MS = 120_000L
internal const val LETTERS = 280

/** Without a line break the model goes on to doubt what it has just decided, so only its first line counts. */
internal suspend fun Brain.line(system: String, examples: List<Exchange>, message: String, most: Int): String {
    val answer = StringBuilder()
    withTimeout(TIME_MS) {
        awaitReady()
        reply(Prompt(0, system, examples, message, aside = true)).takeWhile { '\n' !in answer.trimStart() && answer.length < most }.collect(answer::append)
    }
    return answer.toString().trim().lineSequence().first().trim().trim('"', '“', '”', '*', '#', ' ')
}

internal fun shown(note: Note): String {
    val text = brief(withoutSketches(note.text).replace(Regex("\\s+"), " "), LETTERS)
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

internal fun List<Pair<String, String>>.asExamples() = mapIndexed { index, (asked, answer) -> Exchange(index - 100L, asked, answer) }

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

/** How much links between two groups may weigh, compared with those inside the smaller one, before they are one subject. */
private const val JOINED = 0.35

/** More rounds than this only move the same few back and forth. */
private const val ROUNDS = 20

/**
 * Notes that hang together through [links], in groups with far more links inside than between them. One wrong link must not
 * make one subject of two, however small they are, and a note goes where most of its links lead.
 *
 * @param made The [links] that Jarvis made. The owner's own say more.
 */
internal fun groupsIn(ids: List<String>, links: List<Pair<String, String>>, made: Set<Pair<String, String>> = links.toSet()): List<List<String>> {
    val order = ids.withIndex().associate { it.value to it.index }
    val beside = Array(ids.size) { HashMap<Int, Double>() }
    for (link in links) {
        val first = order[link.first] ?: continue
        val second = order[link.second] ?: continue
        if (first == second) continue
        val weight = if (link in made) 1.0 else 2.0
        beside[first][second] = weight
        beside[second][first] = weight
    }
    // Two that share a neighbour support each other, and a link that nothing supports may be a mistake.
    val strong = Array(ids.size) { one ->
        beside[one].mapValuesTo(HashMap()) { (other, weight) ->
            val (few, many) = if (beside[one].size < beside[other].size) beside[one] to beside[other] else beside[other] to beside[one]
            weight * (1 + 0.5 * few.keys.count { it in many }.coerceAtMost(4))
        }
    }
    val seen = BooleanArray(ids.size)
    val groups = ArrayList<List<Int>>()
    for (start in ids.indices) {
        if (seen[start] || beside[start].isEmpty()) continue
        val piece = ArrayList<Int>()
        val waiting = ArrayDeque(listOf(start))
        seen[start] = true
        while (waiting.isNotEmpty()) {
            val one = waiting.removeFirst()
            piece += one
            for (other in beside[one].keys.sorted()) if (!seen[other]) {
                seen[other] = true
                waiting += other
            }
        }
        if (piece.size >= FEWEST) groups += parted(piece.sorted(), strong)
    }
    return groups.filter { it.size >= FEWEST }.map { group -> group.map(ids::get) }
}

/** One piece in which everything hangs together, cut where little holds it. */
private fun parted(piece: List<Int>, beside: Array<HashMap<Int, Double>>): List<List<Int>> {
    if (piece.size < 2 * FEWEST) return listOf(piece)
    val home = HashMap<Int, Int>().also { for (one in piece) it[one] = one }
    val degree = piece.associateWith { beside[it].values.sum() }
    val whole = degree.values.sum()
    val total = HashMap(degree)
    // Each goes to the group that it has the most links with, beyond what chance would give.
    for (round in 0 until ROUNDS) {
        var moved = false
        for (one in piece) {
            val own = degree.getValue(one)
            val now = home.getValue(one)
            total[now] = total.getValue(now) - own
            val to = HashMap<Int, Double>()
            for ((other, weight) in beside[one]) to.merge(home.getValue(other), weight, Double::plus)
            fun worth(group: Int) = (to[group] ?: 0.0) - own * total.getValue(group) / whole
            var best = now
            for (group in to.keys.sorted()) if (worth(group) > worth(best) + 1e-9) best = group
            total[best] = total.getValue(best) + own
            if (best != now) {
                home[one] = best
                moved = true
            }
        }
        if (!moved) break
    }
    // What is too small to stand alone, or held to another by more than a thread, belongs with it.
    val groups = piece.groupBy(home::getValue).toMutableMap()
    while (groups.size > 1) {
        val inside = HashMap<Int, Double>()
        val between = HashMap<Pair<Int, Int>, Double>()
        for (one in piece) for ((other, weight) in beside[one]) if (one < other) {
            val (a, b) = home.getValue(one) to home.getValue(other)
            if (a == b) inside.merge(a, weight, Double::plus) else between.merge(minOf(a, b) to maxOf(a, b), weight, Double::plus)
        }
        fun held(pair: Pair<Int, Int>, weight: Double): Double {
            val (a, b) = pair
            val small = minOf(groups.getValue(a).size, groups.getValue(b).size) < FEWEST
            val size = groups.getValue(a).size + groups.getValue(b).size
            // A topic with too much in it says nothing, so more must hold a large one together.
            val much = if (size > MOST) 2.0 else 1.0
            return if (small) 1.0 + weight else weight / minOf(inside[a] ?: 0.0, inside[b] ?: 0.0).coerceAtLeast(1e-9) / much
        }
        val (pair, close) = between.map { (pair, weight) -> pair to held(pair, weight) }.sortedWith(compareByDescending<Pair<Pair<Int, Int>, Double>> { it.second }.thenBy { it.first.first }.thenBy { it.first.second }).first()
        if (close < JOINED) break
        val (into, from) = pair
        for (one in groups.remove(from)!!) {
            home[one] = into
            groups[into] = groups.getValue(into) + one
        }
    }
    return groups.values.map { it.sorted() }.sortedBy { it.first() }
}

/** Whether a group that has grown or lost a few is still the same topic. */
internal fun alike(group: List<String>, members: List<String>) = members.count { it in group } * 2 > maxOf(members.size, minOf(group.size, 2 * members.size))
