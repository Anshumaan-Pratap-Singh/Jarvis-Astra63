package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.memory.fullNamesOf
import dev.jarvis.astra63.core.memory.isFirm
import dev.jarvis.astra63.core.memory.ownerNameIn

/*
 * Who the notes name, by the fullest name that they give. The owner wants a place of its own for every person, called by
 * their full name. "Priya" is Priya Shah when no other Priya is known. When there are two, only the owner can tell.
 */

/** @property sure Whether the owner says who they are. Otherwise only capitals and the words around them speak for a person. @property often Whether they come up more than once. */
internal class Named(val name: String, val notes: List<Note>, val sure: Boolean, val often: Boolean)

/**
 * @property all Everyone, with what is about them, those with the most to read first.
 * @property unclear Notes with a first name that several people have, and who those are.
 * @property owner The owner's own name with what is about it, or null when they never said it.
 */
internal class WhoIsWho(val all: List<Named>, val unclear: Map<Note, List<String>>, val owner: Pair<String, List<Note>>?) {
    /** Those that need no judge. */
    val people = all.filter { it.sure || it.often }.map { it.name to it.notes }
}

private val myName = Regex("\\b[Mm]y (?:(?:full|first|last|middle|given|family|real) )?(?:sur|nick)?name\\b")

/**
 * @param names Everyone who is named, some by a first name only.
 * @param sure Those of [names] of whom the owner says who they are.
 * @param often Those that come up again.
 * @param having Notes that have a name's first word in them, by that word.
 */
internal fun whoIsWho(names: List<String>, sure: Set<String>, often: Set<String>, notes: List<Note>, having: (String) -> List<Note>): WhoIsWho {
    val owner = notes.mapNotNull { ownerNameIn(it.text) }.maxByOrNull { it.length }
    val people = ArrayList<Named>()
    val unclear = LinkedHashMap<Note, List<String>>()
    for ((first, called) in names.groupBy { it.substringBefore(' ') }) {
        val here = having(first)
        val full = longest((called.filter { ' ' in it } + here.flatMap { fullNamesOf(first, it.text) } + listOfNotNull(owner?.takeIf { it.startsWith("$first ") })).distinct())
        // "Goldman" is a bank when it is followed by "Sachs".
        if (called.none(sure::contains) && full.isEmpty() && here.any { isFirm(first, it.text) }) continue
        val told = called.any { it in sure }
        fun add(name: String, some: List<Note>) = people.add(Named(name, some, told, called.any { it in often }))
        when (full.size) {
            0 -> add(first, naming(first, here))
            1 -> add(full[0], naming(full[0], here))
            else -> {
                val theirs = full.map { name -> name to naming(name, here, whole = true) }
                for ((name, some) in theirs) add(name, some)
                val clear = theirs.flatMapTo(HashSet()) { (_, some) -> some.map { it.id } }
                for (note in naming(first, here)) if (note.id !in clear) unclear[note] = full
            }
        }
    }
    val own = owner?.let { name ->
        val first = name.substringBefore(' ')
        val known = people.find { it.name == name }?.notes ?: naming(name, notes, whole = people.any { it.name.substringBefore(' ') == first })
        name to (known + notes.filter { it.file == null && myName.containsMatchIn(it.text) }).distinctBy { it.id }
    }
    return WhoIsWho(people.filter { it.notes.isNotEmpty() && it.name != owner }.sortedByDescending { it.notes.size }, unclear, own)
}

/** Without those that only say less of a longer one: "Priya Shah" is "Priya Shah Khan", and "Omar Haddad" is "Omar K Haddad". */
private fun longest(names: List<String>) = names.filter { name ->
    names.none { other -> other.length > name.length && (other.startsWith("$name ") || other.substringAfterLast(' ') == name.substringAfterLast(' ') && name.count { it == ' ' } == 1) }
}

private const val KNOWN = "You see one note that a person wrote and a name in it. Say Yes if the name is a person that the writer knows or deals with in their own life, such as a friend, a relative, a classmate, a colleague, a teacher or a recruiter. " +
    "Say No if it is a company, a place, a film, a book, an app or an animal, or somebody famous whom they have never met."

private fun known(note: String, name: String) = "Note: $note\nName: $name\nIs it a person that they know?"

private val knownExamples = listOf(
    known("Lunch with Theo Marsh on Tuesday", "Theo Marsh") to "Yes",
    known("My interview with Barclays went well", "Barclays") to "No",
    known("Keynes thought that saving can be bad for everyone", "Keynes") to "No",
    known("Ines lent me her lecture notes", "Ines") to "Yes",
    known("I watched Oppenheimer with my flatmates", "Oppenheimer") to "No",
    known("Ask Dr Patel for a reference", "Patel") to "Yes",
    known("The app was made with Flutter", "Flutter") to "No",
    known("Emailed Hannah from the careers office about the form", "Hannah") to "Yes",
).asExamples()

/** Whether the owner knows [name], who is named in [note]. */
suspend fun Brain.isKnown(name: String, note: Note): Boolean = line(KNOWN, knownExamples, known(shown(note), name), 12).startsWith("yes", ignoreCase = true)
