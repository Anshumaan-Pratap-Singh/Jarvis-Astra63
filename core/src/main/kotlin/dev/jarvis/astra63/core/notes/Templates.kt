package dev.jarvis.astra63.core.notes

import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.io.File
import dev.jarvis.astra63.core.memory.tidy
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * @property text With "{date}", "{day}" and "{time}" where the day, its name and the time go that a note is begun, and "{ask Who
 * was there?}" where the owner's answer goes.
 */
data class Template(val name: String, val text: String)

/** The ones that are always there. */
val TEMPLATES = listOf(
    Template("Meeting", "# Meeting on {date}\n\n**With:** \n**About:** \n\n## What was said\n- \n\n## Decided\n- \n\n## To do\n- [ ] "),
    Template("Lecture", "# Lecture on {date}\n\n**Subject:** \n**Topic:** \n\n## Main ideas\n- \n\n## Terms\n| Term | Meaning |\n| --- | --- |\n|  |  |\n\n## Still unclear\n- [ ] "),
    Template("Book", "# Book: \n\n**By:** \n**Started:** {date}\n\n## What it says\n- \n\n## What I think of it\n\n## Lines to keep\n> "),
    Template("Person", "# Person: \n\n**How we met:** \n**Birthday:** \n\n## Likes\n- \n\n## Talk about next time\n- [ ] "),
    Template("Decision", "# Decision: \n\n**On:** {date}\n\n| Option | For | Against |\n| --- | --- | --- |\n|  |  |  |\n|  |  |  |\n\n**I chose:** \n**Because:** \n**I expect:** \n\n**How it turned out:** "),
    Template("Question", "# Question: \n\n**Asked:** {date}\n**Why it matters to me:** \n\n## What I know so far\n- \n\n**Answer:** "),
    Template("Day", "# {date}\n\n## To do\n- [ ] \n\n## What happened\n- \n\n## Good today\n- "),
)

private val asks = Regex("\\{ask[: ]+([^{}\\n]{1,80})\\}", RegexOption.IGNORE_CASE)
private val empty = Regex("(?m)^(?:\\*\\*([^*\\n]{1,40}?):\\*\\*|(#{1,6} [^\\n:]{1,40}):)[ \\t]*$")

/** What a note with [template] has open at the top: its questions, and fields such as "**With:**" with nothing after them. */
fun blanksIn(template: Template): List<String> = (asks.findAll(template.text).map { it.range.first to it.groupValues[1].trim() } + empty.findAll(template.text).map { it.range.first to it.name() }).sortedBy { it.first }.map { it.second }.distinct().take(MOST_BLANKS).toList()

private fun MatchResult.name() = groupValues[1].ifEmpty { groupValues[2].trimStart('#', ' ') }.trim()
private const val MOST_BLANKS = 8

/** The note that [template] begins [now], with the [answers] to its blanks. What has no answer stays open. */
fun begun(template: Template, now: LocalDateTime, answers: Map<String, String> = emptyMap()): String {
    val given = answers.mapValues { tidy(it.value) }.filterValues { it.isNotEmpty() }
    val open = asks.replace(template.text) { given[it.groupValues[1].trim()].orEmpty() }
        .let { text -> empty.replace(text) { field -> field.value.trimEnd() + " " + given[field.name()].orEmpty() } }
    return open.replace("{date}", now.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)), ignoreCase = true)
        .replace("{day}", now.format(DateTimeFormatter.ofPattern("EEEE", Locale.UK)), ignoreCase = true)
        .replace("{time}", now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK)), ignoreCase = true)
}

/** The same for a [day], when only that matters. */
fun begun(template: Template, day: LocalDate): String = begun(template, day.atStartOfDay())

/** The templates that the owner made, in one small [file]. */
class Templates(private val file: File) {
    private val gson = Gson()

    @Synchronized fun own(): List<Template> = try {
        if (file.isFile) gson.fromJson(file.readText(), Array<Template>::class.java).orEmpty().toList().whole() else emptyList()
    } catch (_: JsonParseException) {
        emptyList()
    }

    /** Keeps [text] under [name], instead of what was there under that name. Ticks don't belong to a template. */
    fun keep(name: String, text: String) = write(own().filter { !it.name.equals(name.trim(), ignoreCase = true) } + Template(name.trim().take(NAME), text.replace(Regex("(?m)^(\\s*[-*+]\\s+\\[)[xX]]"), "$1 ]")))

    fun delete(name: String) = write(own().filter { it.name != name })

    /** Adds the ones from a backup that aren't here. */
    fun add(more: List<Template>) = own().let { own -> write(own + more.whole().filter { new -> own.none { it.name.equals(new.name, ignoreCase = true) } }) }

    @Synchronized private fun write(all: List<Template>) {
        val fresh = File(file.path + ".new")
        fresh.writeText(gson.toJson(all))
        if (!fresh.renameTo(file)) fresh.copyTo(file, overwrite = true)
    }

    // Gson leaves out what a file doesn't have, whatever its type says.
    @Suppress("SENSELESS_COMPARISON")
    private fun List<Template?>.whole() = filterNotNull().filter { it.name != null && it.text != null }

    private companion object {
        const val NAME = 40
    }
}
