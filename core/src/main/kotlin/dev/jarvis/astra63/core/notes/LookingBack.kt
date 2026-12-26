package dev.jarvis.astra63.core.notes

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.memory.namesIn
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.topics as topicWords
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import java.util.stream.Collectors

/**
 * What is worth another look among everything that Jarvis keeps, so that a note does more than lie there. Nothing in it is
 * made up or written by the language model: it only puts the owner's own things side by side.
 *
 * @property week What was kept in the last seven days, newest first.
 * @property earlier What was kept on this day some time ago, with how long that is.
 * @property spark Two that nobody has linked and that seem to have nothing to do with each other.
 * @property questions The owner's open questions, each with what may help to answer it.
 * @property decisions Decisions that are old enough to say how they turned out.
 * @property disagreeing Pairs that say nearly the same, but not quite.
 * @property ageing Memories that may no longer be true.
 * @property alone Notes that nothing is linked to.
 * @property people Everyone named in them, with where.
 * @property months When everything was kept, newest first.
 */
data class LookBack(
    val week: List<Note> = emptyList(), val earlier: List<Pair<String, Note>> = emptyList(), val spark: Pair<Note, Note>? = null,
    val questions: List<Pair<Note, List<Note>>> = emptyList(), val decisions: List<Note> = emptyList(), val disagreeing: List<Pair<Note, Note>> = emptyList(),
    val ageing: List<Note> = emptyList(), val alone: List<Note> = emptyList(), val people: List<Pair<String, List<Note>>> = emptyList(),
    val months: List<Pair<YearMonth, List<Note>>> = emptyList(),
)

/**
 * @param seen When the owner last said that something is fine as it is, by [seenKey].
 * @param people Whether to look for everyone who is named.
 * @param turn Each number gives another [LookBack.spark]. The same day and turn always give the same one.
 */
fun NoteMap.lookBack(now: ZonedDateTime, seen: Map<String, Long> = emptyMap(), turn: Int = 0, people: Boolean = true): LookBack {
    val today = now.toLocalDate()
    val byId = notes.associateBy { it.id }
    val near = HashMap<String, LinkedHashSet<String>>()
    for ((one, other) in links + related) {
        near.getOrPut(one, ::LinkedHashSet) += other
        near.getOrPut(other, ::LinkedHashSet) += one
    }
    val linked = links.flatMapTo(HashSet()) { listOf(it.first, it.second) }
    fun Note.day() = dayOf(createdAtMs, now.zone)
    fun quiet(key: String, days: Long) = seen[key]?.let { dayOf(it, now.zone).plusDays(days) > today } == true
    val newest = notes.sortedByDescending { it.createdAtMs }
    val byDay = newest.groupBy { it.day() }

    val compared = (links + related).flatMapTo(LinkedHashSet()) { listOf(it.first, it.second) }.mapNotNull(byId::get)
    val said = compared.together { it.id to Said(it) }.toMap()
    fun Note.said() = said.getValue(id)
    val named = if (people) CompletableFuture.supplyAsync { LastPeople.of(this) } else null
    val open = newest.which { it.isOpenQuestion() }.mapTo(HashSet()) { it.id }

    return LookBack(
        week = byDay.filterKeys { it > today.minusDays(7) }.values.flatten(),
        earlier = AGES.flatMap { (words, age) -> byDay[today.minus(age)].orEmpty().take(EACH).map { words to it } } +
            (2..MOST_YEARS).flatMap { years -> byDay[today.minusYears(years.toLong())].orEmpty().take(EACH).map { "$years years ago" to it } },
        spark = spark(near, today, turn),
        questions = newest.filter { it.id in open }.map { asked -> asked to near[asked.id].orEmpty().mapNotNull(byId::get).filterNot { it.id in open }.take(EACH) },
        decisions = newest.which { it.isDecision() && !it.isReviewed() && it.day() <= today.minusDays(REVIEW_DAYS) && !quiet(it.id, REVIEW_DAYS) },
        disagreeing = (links + related).asSequence().map { (one, other) -> if (one < other) one to other else other to one }.distinct()
            .mapNotNull { (one, other) -> byId[one]?.let { first -> byId[other]?.let { first to it } } }
            .filter { (one, other) -> disagree(one.said(), other.said()) && !quiet(seenKey(one, other), ALWAYS) }
            .map { (one, other) -> if (one.updatedAtMs <= other.updatedAtMs) one to other else other to one }.take(FEW).toList(),
        ageing = notes.filter { it.fact && dayOf(it.updatedAtMs, now.zone) <= today.minusDays(AGES_DAYS) && !quiet(it.id, AGES_DAYS) }.which { it.mayChange() }.sortedBy { it.updatedAtMs }.take(FEW),
        alone = newest.filter { !it.fact && it.id !in linked && it.day() <= today.minusDays(7) }.take(FEW),
        people = named?.get().orEmpty(),
        months = byDay.entries.groupBy({ YearMonth.from(it.key) }, { it.value }).map { it.key to it.value.flatten() },
    )
}

private val AGES = listOf(
    "A week ago" to Period.ofWeeks(1), "A month ago" to Period.ofMonths(1), "Three months ago" to Period.ofMonths(3), "Half a year ago" to Period.ofMonths(6), "A year ago" to Period.ofYears(1),
)
private const val MOST_YEARS = 20
private const val EACH = 3
private const val FEW = 5

/** A month is long enough to see how most things went, and short enough to still remember why. */
private const val REVIEW_DAYS = 30L
private const val AGES_DAYS = 180L
private const val ALWAYS = 365_000L

private fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

/** Under what [Seen] keeps that these two are fine beside each other. */
fun seenKey(one: Note, other: Note) = minOf(one.id, other.id) + " " + maxOf(one.id, other.id)

/** Two notes far apart, chosen by the day, so that they stay the same until the owner asks for others. */
private fun NoteMap.spark(near: Map<String, Set<String>>, today: LocalDate, turn: Int): Pair<Note, Note>? {
    // A fact such as a birthday has little to say to anything, so one of the two is always a note.
    val own = notes.filter { !it.fact && it.file == null && it.text.length >= SAYS_SOMETHING }
    val all = notes.filter { it.file == null && it.text.length >= SAYS_SOMETHING }
    if (own.isEmpty() || all.size < 2) return null
    val group = HashMap<String, String>()
    for (topic in topics) for (id in topic.members) group.putIfAbsent(id, topic.id)
    fun far(one: Note, other: Note) = one.id != other.id && other.id !in near[one.id].orEmpty() && near[one.id].orEmpty().none { it in near[other.id].orEmpty() } &&
        (group[one.id] == null || group[one.id] != group[other.id])
    val chance = kotlin.random.Random(today.toEpochDay() * 1_000 + turn)
    repeat(TRIES) {
        val one = own.random(chance)
        val other = all.random(chance)
        if (far(one, other)) return one to other
    }
    return null
}

private const val SAYS_SOMETHING = 12
private const val TRIES = 200

private val marks = Regex("^(?:\\s|#|\\*|>|[-+] )+")
private val asked = Regex("^(?:open )?question\\b\\s*(?:\\*\\*)?\\s*[:.,–—-]", RegexOption.IGNORE_CASE)
private val answered = Regex("(?im)^\\W*answer(?:ed)?\\b\\W*?:\\W*\\w")

/** Whether the owner noted a question that has no answer yet. A question in the middle of a long note is not one. */
fun Note.isOpenQuestion(): Boolean {
    if (fact || byJarvis || file != null || answered.containsMatchIn(text)) return false
    val words = marks.replace(text, "").trim()
    return asked.containsMatchIn(words) || words.lineSequence().first().trim('*', ' ').let { it.endsWith("?") && it.length <= LONGEST_QUESTION }
}

private const val LONGEST_QUESTION = 240

private val decided = Regex("^(?:decision\\b|(?:i|we)(?:['’]ve| have)?(?: finally| just)? (?:decided|chose|chosen)\\b|(?:i|we)(?:['’]m| am|['’]re| are) going to go with\\b)", RegexOption.IGNORE_CASE)
private val reviewed = Regex("(?im)^\\W*how it turned out\\W*?:\\W*\\w")
fun Note.isDecision() = !fact && !byJarvis && file == null && decided.containsMatchIn(marks.replace(text, ""))

/** The same for what the owner says in the chat. */
internal fun isDecided(text: String) = decided.containsMatchIn(marks.replace(text, ""))
fun Note.isReviewed() = reviewed.containsMatchIn(text)

/** [text] with the answer to its question. */
fun answeredWith(text: String, words: String) = added(text, "Answer", words)
fun turnedOut(text: String, words: String) = added(text, "How it turned out", words)

/** Fills in an empty line of a template before it adds one. */
private fun added(text: String, label: String, words: String): String {
    val empty = Regex("(?im)^(\\W*${Regex.escape(label)}\\W*?:\\**)[ \\t]*$")
    val line = empty.find(text) ?: return "${text.trimEnd()}\n\n**$label:** ${words.trim()}"
    return text.replaceRange(line.range, "${line.groupValues[1]} ${words.trim()}")
}

private val numbers = Regex("\\d+(?:[.:,]\\d+)*")
private val times = Regex("\\b(?:january|february|march|april|may|june|july|august|september|october|november|december|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b")
private val nots = Regex("\\b(?:not|never|no longer|stopped|hates?|dislikes?|can['’]?t|cannot|don['’]?t|doesn['’]?t|isn['’]?t|aren['’]?t|won['’]?t|didn['’]?t|wasn['’]?t)\\b")

/**
 * Whether these two seem to be about the same thing and say something else about it: another number or day, or yes and no.
 * It is only a guess from their words, so the owner decides.
 */
internal fun disagree(one: Note, other: Note): Boolean = disagree(Said(one), Said(other))

/** What a note says, as far as it could contradict another. Each is compared with several, so it is looked at once. */
private class Said(note: Note) {
    val comparable = note.file == null && note.text.length <= SHORT && !note.isOpenQuestion()
    private val text = note.text.lowercase()
    val numbered = if (comparable && text.any(Char::isDigit)) numbers.findAll(text).map { it.value }.toSet() else emptySet()
    val timed = if (comparable) times.findAll(text).map { it.value }.toSet() else emptySet()
    val denies = comparable && nots.containsMatchIn(text)
    val subject by lazy { terms(nots.replace(times.replace(numbers.replace(text, " "), " "), " ")).toSet() }
}

private fun disagree(one: Said, other: Said): Boolean {
    fun differ(mine: Set<String>, theirs: Set<String>) = mine.isNotEmpty() && theirs.isNotEmpty() && mine.none { it in theirs }
    if (!one.comparable || !other.comparable) return false
    // Most pairs have no such difference, and that shows sooner than whether they are about the same thing.
    if (!differ(one.numbered, other.numbered) && !differ(one.timed, other.timed) && one.denies == other.denies) return false
    val shared = one.subject.count { it in other.subject }
    if (shared < 2 || shared < SAME * maxOf(one.subject.size, other.subject.size)) return false
    // "Owen likes coffee" and "Priya doesn't" are both true: what only one of them names must not have a counterpart.
    return shared == one.subject.size || shared == other.subject.size
}

private const val SHORT = 300
private const val SAME = 0.6

private val lasting = Regex(
    "\\b(?:birthday|born|name(?:d|s)?|called|allerg\\w*|mother|father|mum|dad|sister|brother|son|daughter|married|grew up|first language|died|graduated)\\b|\\b(?:19|20)\\d\\d\\b", RegexOption.IGNORE_CASE,
)

/** A job, a home or a favourite can change. A birthday can't. */
private fun Note.mayChange() = !lasting.containsMatchIn(text)

private val personNote = Regex("^\\W*Person\\W*?:\\W*([^\\n*]{2,60})")

/** Who is named in the latest notes, because finding that takes longest and changes only with them. */
internal object LastPeople {
    private var last: Pair<List<Note>, List<Pair<String, List<Note>>>>? = null

    fun of(map: NoteMap): List<Pair<String, List<Note>>> {
        synchronized(this) { last?.let { if (it.first === map.notes) return it.second } }
        return map.people().also { found -> synchronized(this) { last = map.notes to found } }
    }

    /** Nothing that was deleted may stay here. */
    @Synchronized fun forget() {
        last = null
    }
}

/** Everyone that is named, those with the most to read first. */
private fun NoteMap.people(): List<Pair<String, List<Note>>> {
    val readable = notes.filter { it.file == null && !it.isPlace() }
    val sure = HashSet<String>()
    val often = HashMap<String, Int>()
    for ((note, named) in readable.together { it to namesIn(it.text.take(NAMED_IN)) }) {
        personNote.find(note.text)?.groupValues?.get(1)?.trim()?.ifEmpty { null }?.let(sure::add)
        // Capitals mark films and places too, so a name counts when the owner says who it is, or when it comes up again.
        for (person in named) {
            if (person.relation != null) sure += person.name else if (topicWords(person.name.lowercase()).isEmpty()) often.merge(person.name, 1, Int::plus)
        }
    }
    val names = (sure + often.filterValues { it > 1 }.keys).distinctBy { it.lowercase() }
    // "Priya" is in "Priya Shah" already.
    val full = names.filter { ' ' in it }
    val single = names.filterNot { name -> full.any { it.length > name.length && it.startsWith("$name ", ignoreCase = true) } }
    // One look at each note for all names at once, so that only a few notes are left to check for each.
    val wanted = single.mapTo(HashSet()) { firstWord(it) }
    val having = HashMap<String, LinkedHashSet<Note>>()
    if (wanted.isEmpty()) return emptyList()
    val words = readable.together { note -> listOfNotNull(note.text, note.title).flatMap { text -> wordsAmong(wanted, text) }.distinct() }
    readable.forEachIndexed { index, note -> for (word in words[index]) having.getOrPut(word, ::LinkedHashSet) += note }
    return single.together(MANY_NAMES) { name -> name to naming(name, having[firstWord(name)].orEmpty().toList()) }.filter { it.second.isNotEmpty() }.sortedByDescending { it.second.size }.take(MOST_PEOPLE)
}

/** Like [map], on several threads when there are many. The owner is waiting for it, so all of them may help. */
internal fun <T, R> List<T>.together(many: Int = WORTH_SHARING, work: (T) -> R): List<R> = if (size < many) map(work) else ArrayList(this).parallelStream().map { work(it) }.collect(Collectors.toList())

private fun <T> List<T>.which(fits: (T) -> Boolean): List<T> = together { fits(it) }.let { fitting -> filterIndexed { index, _ -> fitting[index] } }

private const val WORTH_SHARING = 200
private const val MANY_NAMES = 8
private val anyWord = Regex("[\\p{L}\\p{N}]+")

/** Those of [wanted] that [anyWord] finds in [text]. */
private fun wordsAmong(wanted: Set<String>, text: String): List<String> {
    val found = ArrayList<String>()
    var from = 0
    while (from < text.length) {
        var end = from
        while (end < text.length && (text[end].isLetterOrDigit() || text[end].category in otherNumbers || text[end].isSurrogate())) end++
        if (end > from) text.substring(from, end).let { if (it in wanted) found += it }
        from = end + 1
    }
    return found
}

private val otherNumbers = setOf(CharCategory.LETTER_NUMBER, CharCategory.OTHER_NUMBER)
private fun firstWord(name: String) = anyWord.find(name)?.value.orEmpty()

/** The [notes] in which [name] stands as a word of its own, oldest first. */
internal fun naming(name: String, notes: List<Note>): List<Note> {
    val word = Regex("(?<![\\p{L}\\p{N}])(?:${Regex.escape(name)}|${Regex.escape(name.substringBefore(' '))})(?![\\p{L}\\p{N}])")
    val first = name.substringBefore(' ')
    // Looking for plain letters first keeps this quick with many people and long notes.
    return notes.filter { first in it.text && word.containsMatchIn(it.text) || it.title?.let(word::containsMatchIn) == true }.sortedBy { it.createdAtMs }
}

private const val NAMED_IN = 2_000
private const val MOST_PEOPLE = 40

/** How long ago, in words. */
fun ago(ms: Long, now: ZonedDateTime = ZonedDateTime.now()): String {
    val then = dayOf(ms, now.zone)
    val today = now.toLocalDate()
    val days = ChronoUnit.DAYS.between(then, today)
    val months = ChronoUnit.MONTHS.between(then, today)
    fun many(count: Long, one: String) = if (count == 1L) "a $one ago" else "$count ${one}s ago"
    return when {
        days <= 0 -> "today"
        days == 1L -> "yesterday"
        days < 14 -> "$days days ago"
        months < 1 -> many(days / 7, "week")
        months < 12 -> many(months, "month")
        else -> many(months / 12, "year")
    }
}

/** What the owner said is fine as it is, by [seenKey] or by the id of a note, in one small [file] on this device. */
class Seen(private val file: File) {
    private val gson = Gson()

    @Synchronized fun all(): Map<String, Long> = try {
        if (file.isFile) gson.fromJson<Map<String, Double>>(file.readText(), object : TypeToken<Map<String, Double>>() {}.type).orEmpty().mapValues { it.value.toLong() } else emptyMap()
    } catch (_: JsonParseException) {
        emptyMap()
    }

    @Synchronized fun add(key: String, nowMs: Long) = write(all() + (key to nowMs))

    /** Forgets what belonged to notes that are gone. */
    @Synchronized fun keepOnly(ids: Set<String>) {
        val all = all()
        val left = all.filterKeys { key -> key.split(' ').all { it in ids } }
        if (left.size < all.size) write(left)
    }

    private fun write(all: Map<String, Long>) {
        val fresh = File(file.path + ".new")
        fresh.writeText(gson.toJson(all))
        if (!fresh.renameTo(file)) fresh.copyTo(file, overwrite = true)
    }
}

/** The days that "last week" or "in March" stands for. A month without a year is the latest one that has begun. */
internal fun daysOf(whenever: String, today: LocalDate): ClosedRange<LocalDate> {
    val words = whenever.lowercase()
    val month = MONTHS.indexOfFirst { it in words.split(' ') } + 1
    return when {
        month > 0 -> {
            val year = Regex("\\d{4}").find(words)?.value?.toInt() ?: if (month > today.monthValue) today.year - 1 else today.year
            // "Last March" is never the month that it is now.
            val named = YearMonth.of(year, month).let { if ("last " in words && it == YearMonth.from(today)) it.minusYears(1) else it }
            named.atDay(1)..named.atEndOfMonth()
        }
        "yesterday" in words -> today.minusDays(1)..today.minusDays(1)
        "today" in words -> today..today
        "seven days" in words || "in the last week" in words -> today.minusDays(6)..today
        "last week" in words -> monday(today).minusDays(7)..monday(today).minusDays(1)
        "this week" in words -> monday(today)..today
        "in the last month" in words -> today.minusMonths(1)..today
        "last month" in words -> YearMonth.from(today).minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        "this month" in words -> today.withDayOfMonth(1)..today
        "in the last year" in words -> today.minusYears(1)..today
        "last year" in words -> LocalDate.of(today.year - 1, 1, 1)..LocalDate.of(today.year - 1, 12, 31)
        else -> LocalDate.of(today.year, 1, 1)..today
    }
}

private fun monday(day: LocalDate): LocalDate = day.minusDays(day.dayOfWeek.value - 1L)
private val MONTHS = "january february march april may june july august september october november december".split(' ')
