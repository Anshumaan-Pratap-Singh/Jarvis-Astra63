package dev.jarvis.astra63.core.notes

import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** @property text With "{date}" where the day goes that a note is begun. */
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

/** The note that [template] begins on [today]. */
fun begun(template: Template, today: LocalDate): String = template.text.replace("{date}", today.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)))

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
