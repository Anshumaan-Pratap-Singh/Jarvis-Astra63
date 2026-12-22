package dev.jarvis.astra63.core.memory

import kotlin.math.ln

/**
 * @property score How well the memory answers the request, from 0 to a little over 1.
 * @property opens Whether it starts with what was asked. "The allotment is…" is about the allotment, and
 * "I left it at the allotment" is not.
 */
internal class Hit(val row: Long, val id: String, val text: String, val score: Double, val opens: Boolean)

private enum class Role { WHAT, WHO, DETAIL }

/**
 * One thing the request asks about, and every index entry that would satisfy it.
 *
 * @property role Whether it says what is wanted, who it concerns, or only narrows things down.
 * @property anchor Whether the owner said "my" this, so nothing else will do.
 * @property spelling The word to match by sound, when no memory contains it.
 */
private class Clue(
    val weight: Double,
    val words: Map<String, Double> = emptyMap(),
    val topics: Map<String, Double> = emptyMap(),
    val role: Role = Role.DETAIL,
    val anchor: Boolean = false,
    val spelling: String? = null,
)

/** Keyword search over the index. Touches only entries that match, never the whole history. */
internal class KeywordSearch(private val sql: Sql) {
    /** @param floor The least part of the request that a memory must account for. */
    fun find(request: String, floor: Double, limit: Int): List<Hit> =
        find(clues(request, parts = false), floor, limit).ifEmpty { find(clues(request, parts = true), floor, limit) }

    private fun find(clues: List<Clue>, floor: Double, limit: Int): List<Hit> {
        if (clues.isEmpty()) return emptyList()
        val hits = candidates(clues).mapNotNull { row -> score(row, clues) }
        val best = hits.maxOfOrNull { it.score } ?: return emptyList()
        return hits.filter { it.score >= maxOf(floor, best * NEAR_BEST) }
            .sortedWith(compareByDescending<Hit> { it.score + if (it.opens) OPENS else 0.0 }.thenByDescending { it.row })
            .take(limit)
    }

    private fun clues(request: String, parts: Boolean): List<Clue> {
        val plain = tidy(request).lowercase()
        val asked = terms(request).distinct()
        val spoken = plainWords(request)
        val total = sql.read("SELECT count(*) FROM memories") { it.long(0) }.single()
        val kind = Regex("\\b(?:which|what) (\\w+)").find(plain)?.groupValues?.get(1)?.let(::term)
        val pieces = if (parts) containing(asked) else emptyMap()
        val whats = asked.filter { it !in lightTerms && it !in tastes && it !in monthTerms && it !in dayTerms }
        val anchor = Regex("\\b(?:my|our) (.+)").find(tidy(request).lowercase())?.let { terms("my " + it.groupValues[1]) }?.firstOrNull { it in whats }
        val clues = asked.map { term ->
            val people = aliases(term)
            val subjects = subjectsNamedBy(term)
            val seen = sql.read("SELECT doc FROM index_terms WHERE term = ? AND col = 'words'", term) { it.long(0) }.firstOrNull() ?: 0
            val unknown = seen == 0L && people.isEmpty()
            // "Time" and "Tim" share a stem.
            val who = term !in lightTerms && (people.isNotEmpty() || term in relationTerms || sql.read("SELECT 1 FROM people WHERE term = ? LIMIT 1", term) { it.long(0) }.isNotEmpty())
            // "Which country did we visit?" expects the name of one, so a memory need not say "country".
            val category = term == kind && (seen == 0L || subjects.isNotEmpty()) &&
                (LIKE in asked || HATE in asked || whats.any { it != term && aliases(it).isEmpty() && it !in relationTerms })
            val rarity = ln((total + PRIOR) / (seen + 1.0)) / ln(total + PRIOR)
            val weight = when {
                term in lightTerms -> LIGHT
                term in tastes -> TASTE
                category -> CATEGORY
                who -> WHO
                seen == 0L && subjects.isNotEmpty() -> SUBJECT
                else -> 0.5 + rarity
            }
            val taste = if (term == LIKE) mapOf(HATE to BY_EXAMPLE) else emptyMap()
            Clue(
                weight, broader[term]?.let { mapOf(it to BY_EXAMPLE) }.orEmpty() + people + (if (unknown) pieces[term].orEmpty() else emptyMap()) + (term to 1.0), subjects.associateWith { BY_EXAMPLE } + taste,
                role = if (who) Role.WHO else if (term !in whats || category) Role.DETAIL else Role.WHAT,
                anchor = term == anchor,
                // It may also be a name that the recogniser misspelt.
                spelling = if (unknown) spoken.firstOrNull { term(it) == term && it.length > 3 && sound(it).length > 1 } else null,
            )
        }.toMutableList()
        if (clues.isEmpty()) return clues
        fun hint(weight: Double, vararg topics: Pair<String, Double>) = clues.add(Clue(weight, topics = topics.toMap()))
        if (Regex("\\bwhen\\b|\\bwhens\\b|\\bwhat (?:time|date|day|year|month)\\b|\\bwhich (?:day|year|month|night|evening)\\b").containsMatchIn(plain)) hint(HINT, "date" to 1.0)
        if (Regex("\\bwheres?\\b").containsMatchIn(plain)) hint(HINT, "place" to 1.0)
        if (Regex("\\b(?:who|whos|whose)\\b").containsMatchIn(plain)) hint(HINT, "person" to 1.0)
        if (clues.none { it.role == Role.WHO }) {
            if (Regex("\\b(?:my|mine)\\b").containsMatchIn(plain)) hint(MINE, "me" to 1.0, "ours" to 0.7)
            else if (Regex("\\b(?:i|me)\\b").containsMatchIn(plain)) hint(ME, "me" to 1.0, "ours" to 0.7)
            else if (Regex("\\b(?:we|our|us)\\b").containsMatchIn(plain)) hint(US, "ours" to 1.0)
        }
        return clues
    }

    /** "My sister" and "Priya" find each other once a memory has said they are the same person. */
    private fun aliases(term: String): Map<String, Double> {
        val names = sql.read("SELECT DISTINCT term FROM people WHERE relation_term = ? LIMIT 12", term) { it.text(0) }
        val relations = sql.read(
            "SELECT DISTINCT relation_term FROM people WHERE term = ? AND relation_term IS NOT NULL " +
                "AND (SELECT count(DISTINCT term) FROM people AS other WHERE other.relation_term = people.relation_term) = 1", term,
        ) { it.text(0) }
        return names.associateWith { ALIAS } + relations.associateWith { ALIAS }
    }

    /** "Bulb" finds "lightbulb". Reads the list of indexed words once, not the memories. */
    private fun containing(asked: List<String>): Map<String, Map<String, Double>> {
        val long = asked.filter { it.length >= 4 }
        if (long.isEmpty()) return emptyMap()
        val anyOf = long.joinToString(" OR ") { "term LIKE ?" }
        val found = sql.read("SELECT term FROM lexicon WHERE $anyOf LIMIT 40", *long.map { "%$it%" }.toTypedArray()) { it.text(0) }
        return long.associateWith { part -> found.filter { it.endsWith(part) && part.length * 5 >= it.length * 2 || it.startsWith(part) && part.length * 10 >= it.length * 7 }.associateWith { PART } }
    }

    private class Entry(val row: Long, val id: String, val text: String, val words: Set<String>, val topics: Set<String>, val sounds: Set<String>)

    private fun candidates(clues: List<Clue>): List<Entry> {
        fun column(name: String, entries: Collection<String>) =
            entries.distinct().takeIf { it.isNotEmpty() }?.joinToString(" OR ", "$name : (", ")") { "\"$it\"" }
        fun anyOf(clues: List<Clue>) = listOfNotNull(
            column("words", clues.flatMap { it.words.keys }),
            column("topics", clues.flatMap { it.topics.keys }),
            column("sounds", clues.mapNotNull { clue -> clue.spelling?.let(::sound) }),
        ).joinToString(" OR ")
        // The few memories that fit every part, then the best that fit some. Common words would crowd out the first.
        val every = clues.filter { it.role != Role.DETAIL || "me" in it.topics }.map { "(${anyOf(listOf(it))})" }
        val some = clues.filter { it.words.isNotEmpty() }
        return listOfNotNull(every.takeIf { it.size > 1 }?.joinToString(" AND "), anyOf(some)).flatMap { match ->
            sql.read(
                "SELECT memories.row, id, text, words, topics, sounds FROM memory_index JOIN memories ON memories.row = memory_index.rowid " +
                    "WHERE memory_index MATCH ? ORDER BY bm25(memory_index, 4.0, 1.5, 3.0) LIMIT $CANDIDATES", match,
            ) { row ->
                fun set(column: Int) = row.text(column).split(' ').toSet()
                Entry(row.long(0), row.text(1), row.text(2), set(3), set(4), set(5))
            }
        }.distinctBy { it.row }
    }

    private fun score(entry: Entry, clues: List<Clue>): Hit? {
        val used = mutableSetOf<String>()
        var matched = 0.0
        val roles = mutableSetOf<Role>()
        for (clue in clues) {
            var best = 0.0
            for ((word, quality) in clue.words) if (word in entry.words) {
                best = maxOf(best, quality)
                used += word
            }
            for ((topic, quality) in clue.topics) if (topic in entry.topics) best = maxOf(best, quality)
            if (best == 0.0 && clue.spelling != null && sound(clue.spelling) in entry.sounds) {
                if (plainWords(entry.text).any { soundAlike(it, clue.spelling) }) best = MISHEARD
            }
            matched += clue.weight * best
            if (best > 0) roles += clue.role else if (clue.anchor || FAVOURITE in clue.words) return null
        }
        // Lunch with Priya does not answer a question about her birthday, and nor does Tom's birthday.
        if (roles.isEmpty() || clues.any { it.role != Role.DETAIL && it.role !in roles }) return null
        val coverage = matched / clues.sumOf { it.weight }
        return Hit(entry.row, entry.id, entry.text, coverage + BREVITY * used.size / entry.words.size, entry.words.first() in used)
    }

    private companion object {
        /** Stops a handful of memories from making every word look rare or common. */
        const val PRIOR = 300.0
        const val CANDIDATES = 80
        const val LIGHT = 0.3
        const val HINT = 0.45
        const val MINE = 1.1
        const val ME = 0.7
        const val US = 0.5
        const val WHO = 0.8
        const val TASTE = 0.6
        const val CATEGORY = 0.5
        const val SUBJECT = 1.1
        const val BY_EXAMPLE = 0.85
        const val ALIAS = 0.95
        const val MISHEARD = 0.85
        const val PART = 0.75

        /** Prefers a memory that says little else. */
        const val BREVITY = 0.15
        const val OPENS = 0.05
        const val NEAR_BEST = 0.75
    }
}

private val tastes = setOf("like", "hate", "prefer", "favourite").map(::term).toSet()
private val FAVOURITE = term("favourite")
private val LIKE = term("like")
private val HATE = term("hate")

private val relationTerms = """
    mum dad brother sister twin son daughter baby wife husband partner girlfriend boyfriend fiance fiancee cousin uncle aunt niece
    nephew grandma grandad friend flatmate colleague boss landlord neighbour teacher dog cat
""".trim().split(Regex("\\s+")).map(::term).toSet()

private val kin = """
    mum dad brother sister twin son daughter wife husband partner cousin uncle aunt niece nephew grandma grandad stepmum stepdad
""".trim().split(Regex("\\s+")).map(::term).toSet()

/** What the index holds for one memory. */
internal class IndexEntry(text: String, people: List<Person>) {
    val words: String
    val topics: String
    val sounds: String

    init {
        val terms = terms(text)
        words = terms.distinct().joinToString(" ")
        // Names are what recognisers misspell. Ordinary words would only bring false matches.
        val names = Regex("(?<=[\\p{L}\\p{N},'] )\\p{Lu}[\\p{L}-]{2,}").findAll(tidy(text)).map { it.value } + people.map { it.name }
        sounds = names.flatMap(::plainWords).map(::sound).filter { it.length > 1 }.distinct().joinToString(" ")
        topics = buildSet {
            addAll(topics(text, terms))
            if (people.isNotEmpty()) add("person")
            // "My sister Priya…" also says what the sister is called.
            if (people.any { it.relation != null }) add("call")
            if (people.any { it.relation != null && term(it.relation) in kin }) add("family")
            if (Regex("^(?:I|I'm|I've|We|We're|We've|My|Our)\\b").containsMatchIn(text) && people.none { it.relation != null }) add("me")
            // "The boiler" is the owner's boiler unless they say otherwise.
            if (Regex("^The\\b|\\b(?:I|me|my|we|us|our)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) add("ours")
        }.joinToString(" ")
    }
}
