package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.ln

/**
 * An article named in the question.
 *
 * @property words Which meaningful words of the question named it.
 * @property length How long the name was, counting words such as "the".
 */
internal data class Candidate(val page: ZimEntry.Page, val words: Set<Int>, val weight: Double, val length: Int)

/** Finds the passages of an open pack that answer a question. Finding nothing is better than a wrong article. */
internal class ArticleFinder(private val zim: ZimFile, private val titles: TitleIndex) {
    private val detail = "Wikipedia, " + try {
        LocalDate.parse(zim.metadata("Date").orEmpty())
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK))
    } catch (_: DateTimeParseException) {
        "date unknown"
    }

    /** [check] runs before each article is read, so that the caller can cancel. */
    fun passages(topic: String, check: () -> Unit = {}): List<Passage> {
        val keywords = Keywords(topic)
        val answers = candidates(keywords).mapNotNull {
            check()
            score(it, keywords)
        }.sortedWith(compareByDescending<Answer> { it.coverage }.thenByDescending { it.chunks[0].score })
        val best = answers.firstOrNull() ?: return emptyList()
        val other = answers.drop(1).firstOrNull {
            it.coverage >= 0.9 * best.coverage && (it.candidate.words intersect best.candidate.words).isEmpty()
        }
        return buildList {
            add(best.passage(0))
            if (other != null) add(other.passage(0))
            else if (best.chunks.size > 1 && best.chunks[1].score >= 0.6 * best.chunks[0].score) add(best.passage(1))
        }
    }

    /** The longest names in the question that are article titles, best first. */
    fun candidates(keywords: Keywords): List<Candidate> {
        val words = keywords.words
        val content = words.indices.filter { keywords.isContent(it) }.toSet()
        val found = mutableListOf<Candidate>()
        for (length in minOf(words.size, MAX_NAME) downTo 1) {
            for (start in words.size - length downTo 0) {
                val span = (start until start + length).filter { it in content }.toSet()
                if (span.isEmpty()) continue
                // A vague word such as "year" only names an article when it is the whole question.
                if (span.none { keywords.weight(it) == 1.0 } && span != content) continue
                // "The Matrix" and "Matrix" are both worth reading, but "York" isn't once "New York" is found.
                if (found.any { it.words.size > span.size && it.words.containsAll(span) }) continue
                found += keywords.names(start, start + length).firstNotNullOfOrNull { name ->
                    named(name, span, length, keywords).ifEmpty { null }
                }.orEmpty()
            }
        }
        return found.sortedWith(
            compareByDescending<Candidate> { it.weight }
                .thenByDescending { candidate -> candidate.words.count { keywords.isCapital(it) } }
                .thenByDescending { candidate -> candidate.words.max() }
                .thenBy { it.length },
        ).distinctBy { it.page.path }.take(MAX_ARTICLES)
    }

    private fun named(name: String, span: Set<Int>, length: Int, keywords: Keywords): List<Candidate> {
        val exact = mutableListOf<Candidate>()
        val qualified = mutableListOf<Candidate>()
        for (index in titles.find(name)) {
            val title = zim.entry(index)?.title ?: continue
            val base = title.withoutQualifier()
            if (normalise(title) == name) {
                exact += Candidate(zim.article(index) ?: continue, span, span.sumOf { keywords.weight(it) }, length)
            } else if (base != null && normalise(base) == name) {
                // "Mercury (planet)" counts only when the question also mentions a planet.
                val qualifier = normalise(title.removePrefix(base)).split(' ').map(::stem)
                val confirmed = keywords.words.indices
                    .filter { it !in span && keywords.isContent(it) && keywords.forms[it].any(qualifier::contains) }
                if (confirmed.isEmpty()) continue
                val words = span + confirmed
                qualified += Candidate(zim.article(index) ?: continue, words, words.sumOf { keywords.weight(it) }, length)
            }
        }
        return qualified.ifEmpty { exact }.distinctBy { it.page.path }.take(MAX_ARTICLES)
    }

    private class Scored(val chunk: Chunk, val coverage: Double, val score: Double)

    private inner class Answer(val candidate: Candidate, val coverage: Double, val chunks: List<Scored>) {
        fun passage(index: Int) = Passage(
            chunks[index].chunk.text,
            Source(inert(candidate.page.title, MAX_LABEL), detail, articleUrl(candidate.page.path)),
        )
    }

    private fun score(candidate: Candidate, keywords: Keywords): Answer? {
        val html = String(zim.read(candidate.page, MAX_HTML), Charsets.UTF_8)
        val chunks = chunks(articleParagraphs(html)).ifEmpty { return null }
        val rest = keywords.words.indices.filter { keywords.isContent(it) && it !in candidate.words }
        val rarity = rest.associateWith { word ->
            ln(1.0 + chunks.size.toDouble() / (1 + chunks.count { it.mentions(keywords.forms[word]) }))
        }
        val total = keywords.words.indices.sumOf { keywords.weight(it) }
        val scored = chunks.map { chunk ->
            val matched = rest.filter { chunk.mentions(keywords.forms[it]) }
            var score = matched.sumOf { keywords.weight(it) * rarity.getValue(it) }
            if (chunk.hasNumber && chunk.mentions(keywords.measure)) score += 1.0
            if (chunk.hasNumber && keywords.wantsNumber) score += 0.3
            if (chunk.order == 0) score += 0.5
            Scored(chunk, (candidate.weight + matched.sumOf { keywords.weight(it) }) / total, score)
        }.sortedByDescending { it.score }
        val coverage = scored.maxOf { it.coverage }
        val needed = if (candidate.weight >= 2) 0.5 else 0.6
        // "Larsen ice shelf" is more specific than "Ice shelf", so that article must at least mention Larsen.
        val before = candidate.words.min() - 1
        val specific = before in rest && keywords.weight(before) == 1.0
        if (coverage < needed || specific && !scored[0].chunk.mentions(keywords.forms[before])) return null
        return Answer(candidate, coverage, scored)
    }

    private fun Chunk.mentions(forms: Set<String>) = forms.any { it in stems }

    private companion object {
        const val MAX_NAME = 10
        const val MAX_ARTICLES = 3
        const val MAX_HTML = 2 * 1024 * 1024
    }
}

/** The live article, which credits its authors as Wikipedia's licence asks. */
internal fun articleUrl(path: String) = "https://en.wikipedia.org/wiki/" +
    URLEncoder.encode(path, "UTF-8").replace("+", "%20").replace("%3A", ":").replace("%28", "(").replace("%29", ")")
        .replace("%2C", ",").replace("%2F", "/")
