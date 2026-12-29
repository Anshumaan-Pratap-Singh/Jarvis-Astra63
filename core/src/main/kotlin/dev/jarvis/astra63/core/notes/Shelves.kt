package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.tidy
import dev.jarvis.astra63.core.memory.transaction
import java.util.UUID

/*
 * The owner's categories, with topics and subtopics inside them. They lie beside the notes in the same file. What the owner
 * puts somewhere stays there. The rest is sorted by Jarvis, and sorted again when the owner makes another place for it.
 */

const val PEOPLE = "People to remember"
const val PROJECTS = "Projects I’m currently pursuing"

internal val BUILT_IN = setOf(PEOPLE, PROJECTS)

/** A category, a topic and a subtopic. */
const val SHELVES_DEEP = 3
private const val SHELF_NAME = 60
private val TABLES = listOf("shelves", "shelved", "unshelved", "unwanted", "filed", "spotted", "doubts", "persons")

internal fun Sql.prepareShelves() {
    val new = read("SELECT 1 FROM sqlite_master WHERE name = 'shelves'") { it.long(0) }.isEmpty()
    if (new) transaction {
        run(
            "CREATE TABLE shelves(id TEXT PRIMARY KEY, parent TEXT, name TEXT NOT NULL, made INTEGER NOT NULL, kind TEXT NOT NULL, " +
                "goal TEXT, step TEXT, due TEXT, position INTEGER NOT NULL)",
        )
        // Either end may be gone, because facts live in another file.
        run("CREATE TABLE shelved(note TEXT NOT NULL, shelf TEXT NOT NULL, made INTEGER NOT NULL, PRIMARY KEY(note, shelf)) WITHOUT ROWID")
        // What the owner took off a shelf, and the names of what they removed. Jarvis does neither again.
        run("CREATE TABLE unshelved(note TEXT NOT NULL, shelf TEXT NOT NULL, PRIMARY KEY(note, shelf)) WITHOUT ROWID")
        run("CREATE TABLE unwanted(parent TEXT NOT NULL, name TEXT NOT NULL, PRIMARY KEY(parent, name)) WITHOUT ROWID")
        run("CREATE TABLE filed(id TEXT PRIMARY KEY, mark INTEGER NOT NULL) WITHOUT ROWID")
        addShelf(PEOPLE, null, byJarvis = false, ShelfKind.PEOPLE)
        addShelf(PROJECTS, null, byJarvis = false, ShelfKind.PROJECTS)
    }
    // Since preview 31. An owner who removes one of these doesn't get it again.
    run("CREATE TABLE IF NOT EXISTS spotted(id TEXT PRIMARY KEY, mark INTEGER NOT NULL) WITHOUT ROWID")
    run("CREATE TABLE IF NOT EXISTS doubts(note TEXT NOT NULL, shelf TEXT NOT NULL, mark INTEGER NOT NULL, told INTEGER NOT NULL, PRIMARY KEY(note, shelf)) WITHOUT ROWID")
    // By a mark instead of the name, so that no name outlives what was said about them.
    run("CREATE TABLE IF NOT EXISTS persons(mark TEXT PRIMARY KEY, known INTEGER NOT NULL) WITHOUT ROWID")
    run("CREATE TABLE IF NOT EXISTS seeded(kind TEXT PRIMARY KEY) WITHOUT ROWID")
    for ((kind, name) in listOf(ShelfKind.EDUCATION to EDUCATION, ShelfKind.PLACES to PLACES)) {
        if (read("SELECT 1 FROM seeded WHERE kind = ?", kind.name) { it.long(0) }.isEmpty()) transaction {
            addBuiltIn(name, kind)
            run("INSERT INTO seeded VALUES(?)", kind.name)
        }
    }
}

/** Makes the category, or gives an owner's own category with such a name what the built-in one can do. */
private fun Sql.addBuiltIn(name: String, kind: ShelfKind) {
    val all = shelfNames()
    val own = all.find { it.parent == null && it.kind == ShelfKind.PLAIN && kindOf(it.name) == kind }
    if (own == null) addShelf(name, null, byJarvis = false, kind) else for (one in all.withInside(own)) run("UPDATE shelves SET kind = ? WHERE id = ?", kind.name, one.id)
}

/** Forgets all of them but those that every owner begins with. */
internal fun Sql.eraseShelves() {
    for (table in TABLES) run("DELETE FROM $table")
    addShelf(PEOPLE, null, byJarvis = false, ShelfKind.PEOPLE)
    addShelf(PROJECTS, null, byJarvis = false, ShelfKind.PROJECTS)
    addShelf(EDUCATION, null, byJarvis = false, ShelfKind.EDUCATION)
    addShelf(PLACES, null, byJarvis = false, ShelfKind.PLACES)
}

internal fun Sql.unshelve(note: String) {
    for (table in listOf("shelved", "unshelved", "doubts")) run("DELETE FROM $table WHERE note = ?", note)
    for (table in listOf("filed", "spotted")) run("DELETE FROM $table WHERE id = ?", note)
}

/** All of them, each followed by what is inside it. [ids] are the notes and memories that still exist. */
internal fun Sql.shelves(ids: Set<String>): List<Shelf> {
    val members = HashMap<String, MutableList<Pair<String, Boolean>>>()
    read("SELECT shelf, note, made FROM shelved") { members.getOrPut(it.text(0), ::ArrayList).add(it.text(1) to (it.long(2) == 0L)) }
    val all = read("SELECT id, name, coalesce(parent, ''), made, kind, coalesce(goal, ''), coalesce(step, ''), coalesce(due, '') FROM shelves ORDER BY position, rowid") { row ->
        val here = members[row.text(0)].orEmpty().filter { it.first in ids }
        Shelf(
            row.text(0), row.text(1), row.text(2).ifEmpty { null }, row.long(3) != 0L, here.map { it.first }, here.filter { it.second }.mapTo(HashSet()) { it.first },
            ShelfKind.entries.firstOrNull { it.name == row.text(4) } ?: ShelfKind.PLAIN, row.text(5).ifEmpty { null }, row.text(6).ifEmpty { null }, row.text(7).ifEmpty { null },
        )
    }
    val inside = all.groupBy { it.parent }
    fun Shelf.withInside(): List<Shelf> = inside[id].orEmpty().flatMap { it.withInside() }.let { below ->
        // Jarvis made these for notes that are gone, and their names may be all that is left of what was forgotten.
        if (byJarvis && this.members.isEmpty() && below.isEmpty()) emptyList() else listOf(this) + below
    }
    return inside[null].orEmpty().flatMap { it.withInside() }
}

/** The same without what lies on them. */
internal fun Sql.shelfNames(): List<Shelf> = read("SELECT id, name, coalesce(parent, ''), made, kind FROM shelves ORDER BY position, rowid") { row ->
    Shelf(row.text(0), row.text(1), row.text(2).ifEmpty { null }, row.long(3) != 0L, kind = ShelfKind.entries.firstOrNull { it.name == row.text(4) } ?: ShelfKind.PLAIN)
}

internal fun shelfName(name: String) = tidy(name).trim(' ', '.', ',', ':', ';', '"', '“', '”').take(SHELF_NAME).trim().replace('\'', '’')

/** The same name, however it was typed or heard. */
internal fun shelfKey(name: String) = name.lowercase().replace('’', '\'').replace(Regex("[^\\p{L}\\p{N}' ]+"), " ").replace(Regex("\\s+"), " ").trim()

private val aboutPeople = Regex("\\b(?:people|persons|friends|family|relatives|contacts|colleagues|classmates)\\b", RegexOption.IGNORE_CASE)
private val aboutProjects = Regex("\\bprojects?\\b", RegexOption.IGNORE_CASE)
private val aboutEducation = Regex("^(?:my )?(?:education|university|uni|studies|(?:university|uni) work|modules)$", RegexOption.IGNORE_CASE)
private val aboutPlaces = Regex("^(?:my )?(?:places|travels?|places i(?:['’]ve been| want to (?:go|visit)))$", RegexOption.IGNORE_CASE)

/** What a category called [name] is for. */
private fun kindOf(name: String) = when {
    aboutPeople.containsMatchIn(name) -> ShelfKind.PEOPLE
    aboutProjects.containsMatchIn(name) -> ShelfKind.PROJECTS
    aboutEducation.matches(name) -> ShelfKind.EDUCATION
    aboutPlaces.matches(name) -> ShelfKind.PLACES
    else -> ShelfKind.PLAIN
}

internal fun Sql.addShelf(name: String, parent: String?, byJarvis: Boolean, kind: ShelfKind? = null, id: String = UUID.randomUUID().toString()): Shelf {
    val all = shelfNames()
    val above = if (parent == null) null else all.find { it.id == parent } ?: throw PartFailure("That category no longer exists.")
    val called = shelfName(name).ifEmpty { throw PartFailure("Give it a name first.") }
    if (above != null && all.depthOf(above) >= SHELVES_DEEP - 1) throw PartFailure("A subtopic can’t have anything inside it but notes.")
    all.find { it.parent == parent && shelfKey(it.name) == shelfKey(called) }?.let { throw PartFailure("There is already ${it.describedIn(all)} called “${it.name}”.") }
    val meant = above?.kind ?: kind ?: kindOf(called).takeIf { found -> all.none { it.kind == found } } ?: ShelfKind.PLAIN
    if (above == null && meant == ShelfKind.PLACES) {
        // The owner wants places again, so everything is looked at again.
        run("DELETE FROM spotted")
        run("DELETE FROM unwanted WHERE parent = ?", DELETED_PLACE)
    }
    val position = read("SELECT coalesce(max(position), 0) + 1 FROM shelves") { it.long(0) }.single()
    run("INSERT INTO shelves(id, parent, name, made, kind, position) VALUES(?, ?, ?, ?, ?, ?)", id, parent, called, if (byJarvis) 1 else 0, meant.name, position)
    if (!byJarvis) run("DELETE FROM unwanted WHERE parent = ? AND name = ?", parent.orEmpty(), shelfKey(called))
    return Shelf(id, called, parent, byJarvis, kind = meant)
}

/** How many this is inside of. */
fun List<Shelf>.depthOf(shelf: Shelf): Int = generateSequence(shelf) { now -> now.parent?.let { above -> find { it.id == above } } }.take(SHELVES_DEEP + 1).count() - 1

fun List<Shelf>.inside(shelf: Shelf?): List<Shelf> = filter { it.parent == shelf?.id }

/** [shelf] and everything in it. */
fun List<Shelf>.withInside(shelf: Shelf): List<Shelf> = listOf(shelf) + inside(shelf).flatMap { withInside(it) }

/** The category that [shelf] is in. */
fun List<Shelf>.categoryOf(shelf: Shelf): Shelf = generateSequence(shelf) { now -> now.parent?.let { above -> find { it.id == above } } }.take(SHELVES_DEEP).last()

/** "a category", "a topic" or "a subtopic". */
internal fun Shelf.describedIn(all: List<Shelf>) = "a " + wordFor(all.depthOf(this), kind)

/** What the owner calls something that is inside of [depth] others, in a category for [kind]. */
fun wordFor(depth: Int, kind: ShelfKind = ShelfKind.PLAIN): String = when (kind) {
    ShelfKind.EDUCATION -> listOf("category", "module", "topic")
    ShelfKind.PLACES -> listOf("category", "country", "city")
    ShelfKind.PEOPLE -> listOf("category", "person", "topic")
    else -> listOf("category", "topic", "subtopic")
}[depth.coerceIn(0, SHELVES_DEEP - 1)]

/** Where [shelf] is, such as "Projects › Shed". */
fun List<Shelf>.pathOf(shelf: Shelf): String = generateSequence(shelf) { now -> now.parent?.let { above -> find { it.id == above } } }.take(SHELVES_DEEP).toList().asReversed().joinToString(" › ") { it.name }

/** What is on [shelf] or on anything inside it. */
fun NoteMap.on(shelf: Shelf): List<Note> = shelves.withInside(shelf).flatMapTo(HashSet()) { it.members }.let { ids -> notes.filter { it.id in ids } }

/** What is on no shelf yet. A note about a place is sorted once it is linked to that place. */
fun NoteMap.unsorted(): List<Note> = shelves.flatMapTo(HashSet(withPlace())) { it.members }.let { ids -> notes.filter { it.id !in ids } }

/** The one that the owner means by [name]: by its whole name, or by a part of it that no other has. */
internal fun List<Shelf>.called(name: String): Shelf? {
    val wanted = shelfKey(name).removePrefix("my ").removePrefix("the ").removeSuffix(" category").removeSuffix(" subtopic").removeSuffix(" topic").removeSuffix(" project").removeSuffix(" module").trim()
    if (wanted.isEmpty()) return null
    fun key(shelf: Shelf) = shelfKey(shelf.name).removePrefix("my ").removePrefix("the ")
    // "Projects" is the category, even when a topic is called that too.
    val order = sortedBy { depthOf(it) }
    order.find { key(it) == wanted }?.let { return it }
    val words = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(wanted)}s?(?![\\p{L}\\p{N}])")
    val part = order.filter { words.containsMatchIn(key(it)) }
    return part.singleOrNull() ?: part.filter { depthOf(it) == 0 }.singleOrNull()
}

internal fun Sql.renameShelf(id: String, name: String) {
    val all = shelfNames()
    val shelf = all.find { it.id == id } ?: throw PartFailure("That no longer exists.")
    val called = shelfName(name).ifEmpty { throw PartFailure("Give it a name first.") }
    all.find { it.parent == shelf.parent && it.id != id && shelfKey(it.name) == shelfKey(called) }?.let { throw PartFailure("There is already ${it.describedIn(all)} called “${it.name}”.") }
    run("UPDATE shelves SET name = ?, made = 0 WHERE id = ?", called, id)
}

/** Puts it inside [parent], with everything that it has. */
internal fun Sql.moveShelf(id: String, parent: String?) {
    val all = shelfNames()
    val shelf = all.find { it.id == id } ?: throw PartFailure("That no longer exists.")
    val into = parent?.let { above -> all.find { it.id == above } ?: throw PartFailure("That no longer exists.") }
    if (into != null && into in all.withInside(shelf)) throw PartFailure("It can’t go inside itself.")
    fun height(one: Shelf): Int = 1 + (all.inside(one).maxOfOrNull(::height) ?: 0)
    if (height(shelf) + (into?.let { all.depthOf(it) + 1 } ?: 0) > SHELVES_DEEP) throw PartFailure("That would go deeper than a subtopic. Move what is inside it out first.")
    all.find { it.parent == parent && it.id != id && shelfKey(it.name) == shelfKey(shelf.name) }?.let { throw PartFailure("There is already ${it.describedIn(all)} called “${it.name}” there.") }
    run("UPDATE shelves SET parent = ?, made = 0 WHERE id = ?", parent, id)
    val kind = into?.kind ?: ShelfKind.PLAIN
    for (one in all.withInside(shelf)) run("UPDATE shelves SET kind = ? WHERE id = ?", kind.name, one.id)
}

/** The notes stay, and those that are on nothing else are sorted again. */
internal fun Sql.removeShelf(id: String) {
    val all = shelfNames()
    val shelf = all.find { it.id == id } ?: return
    if (shelf.parent != null) run("INSERT OR IGNORE INTO unwanted VALUES(?, ?)", shelf.parent, shelfKey(shelf.name))
    for (one in all.withInside(shelf)) {
        run("DELETE FROM filed WHERE id IN (SELECT note FROM shelved WHERE shelf = ?)", one.id)
        for (table in listOf("shelved", "unshelved", "doubts")) run("DELETE FROM $table WHERE shelf = ?", one.id)
        run("DELETE FROM unwanted WHERE parent = ?", one.id)
        run("DELETE FROM shelves WHERE id = ?", one.id)
    }
}

/** @param byJarvis He never puts anything where the owner took it away. */
internal fun Sql.shelve(note: String, shelf: String, byJarvis: Boolean) {
    if (byJarvis) {
        if (read("SELECT 1 FROM unshelved WHERE note = ? AND shelf = ?", note, shelf) { it.long(0) }.isNotEmpty()) return
        run("INSERT OR IGNORE INTO shelved VALUES(?, ?, 1)", note, shelf)
        return
    }
    run("DELETE FROM unshelved WHERE note = ? AND shelf = ?", note, shelf)
    run("INSERT OR REPLACE INTO shelved VALUES(?, ?, 0)", note, shelf)
    // Something that the owner uses is theirs, so it doesn't go when Jarvis finds nothing for it.
    run("UPDATE shelves SET made = 0 WHERE id = ?", shelf)
}

internal fun Sql.takeOff(note: String, shelf: String) {
    run("DELETE FROM shelved WHERE note = ? AND shelf = ?", note, shelf)
    run("INSERT OR IGNORE INTO unshelved VALUES(?, ?)", note, shelf)
}

/** Changes when the owner makes, renames, moves or removes a place, so that Jarvis looks at everything again. What he made himself doesn't count. */
internal fun List<Shelf>.placesMark(): Long = filterNot { it.byJarvis }.fold(NO_PLACES) { all, shelf -> (all * 31 + shelf.name.hashCode()) * 31 + shelf.parent.hashCode() }
private const val NO_PLACES = 17L

/** Takes away what Jarvis made and nothing is on any more. */
internal fun Sql.pruneShelves(ids: Set<String>) {
    val here = shelves(ids).mapTo(HashSet()) { it.id }
    for (shelf in shelfNames()) if (shelf.id !in here) {
        run("DELETE FROM shelved WHERE shelf = ?", shelf.id)
        run("DELETE FROM shelves WHERE id = ?", shelf.id)
    }
    for (table in listOf("shelved", "unshelved", "doubts")) read("SELECT DISTINCT note FROM $table") { it.text(0) }.filter { it !in ids }.forEach { run("DELETE FROM $table WHERE note = ?", it) }
    for (table in listOf("filed", "spotted")) read("SELECT id FROM $table") { it.text(0) }.filter { it !in ids }.forEach { run("DELETE FROM $table WHERE id = ?", it) }
}

/**
 * What can be sorted without the language model: everything that names a person goes under them, and several notes that lie in
 * a category and belong to the same group of linked notes get a topic together. Returns whether anything changed.
 */
internal fun Sql.settleShelves(map: NoteMap): Boolean {
    var changed = false
    val texts = map.notes.associateBy { it.id }
    val unwanted = read("SELECT parent, name FROM unwanted") { it.text(0) to it.text(1) }.toSet()
    val off = read("SELECT note, shelf FROM unshelved") { it.text(0) to it.text(1) }.toSet()

    for (people in map.shelves.filter { it.parent == null && it.kind == ShelfKind.PEOPLE }) {
        val topics = map.shelves.inside(people)
        val matched = HashSet<String>()
        val who = LastPeople.all(map)
        val theirs = HashMap<String, Shelf>()
        // Whoever has a place under their whole name keeps it, before another with the same first name can take it.
        val known = read("SELECT mark FROM persons WHERE known = 1") { it.text(0) }.toSet()
        val here = who.all.filter { it.sure || placeMark(it.name) in known }.map { it.name to it.notes }
        // Of two with the same first name the owner may know only one.
        val told = here.map { (name, notes) -> name to notes + who.unclear.filterValues { some -> some.count { other -> here.any { it.first == other } } == 1 && name in some }.keys }
        val everyone = (told + listOfNotNull(who.owner)).sortedBy { (name, _) -> if (topics.any { shelfKey(it.name) == shelfKey(name) }) 0 else 1 }
        for ((name, notes) in everyone) {
            val key = shelfKey(name)
            fun Shelf.isThem() = shelfKey(this.name).let { it == key || it.startsWith("$key ") || key.startsWith("$it ") }
            // Whoever was removed as "Priya" doesn't come back as "Priya Shah".
            if (unwanted.any { (parent, gone) -> parent == people.id && (gone == key || key.startsWith("$gone ")) }) continue
            val topic = topics.find { it.id !in matched && shelfKey(it.name) == key } ?: topics.find { it.id !in matched && it.isThem() }
                ?: if (topics.any { shelfKey(it.name).startsWith("$key ") }) continue else addShelf(name, people.id, byJarvis = true).also { changed = true }
            matched += topic.id
            theirs[name] = topic
            if (topic.byJarvis && topic.name != name && key.startsWith(shelfKey(topic.name) + " ")) {
                run("UPDATE shelves SET name = ? WHERE id = ?", shelfName(name), topic.id)
                changed = true
            }
            // Somewhere inside them is fine too, because the owner may have made subtopics.
            val has = map.shelves.withInside(topic).flatMapTo(HashSet()) { it.members }
            for (note in notes) if (note.id !in has && note.id to topic.id !in off) {
                shelve(note.id, topic.id, byJarvis = true)
                changed = true
            }
            val named = notes.mapTo(HashSet()) { it.id }
            for (id in topic.members) if (id !in named && id !in topic.byHand) {
                run("DELETE FROM shelved WHERE note = ? AND shelf = ?", id, topic.id)
                changed = true
            }
        }
        if (askAbout(who.unclear, theirs, topics)) changed = true
        for (topic in topics) if (topic.byJarvis && topic.id !in matched && topic.members.none { it in topic.byHand } && map.shelves.inside(topic).isEmpty()) {
            removeQuietly(topic.id)
            changed = true
        }
    }

    for (category in map.shelves.filter { it.parent == null && (it.kind == ShelfKind.PLAIN || it.kind == ShelfKind.PROJECTS) }) {
        val loose = category.members.filter { it !in category.byHand && it in texts }
        for (group in map.topics) {
            if (group.name == UNNAMED || category.id to shelfKey(group.name) in unwanted) continue
            val here = loose.filter { it in group.members }
            val known = map.shelves.inside(category).find { shelfKey(it.name) == shelfKey(group.name) }
            if (here.isEmpty() || known == null && here.size < FEWEST) continue
            val topic = known ?: addShelf(group.name, category.id, byJarvis = true)
            for (id in here) if (id to topic.id !in off) {
                run("DELETE FROM shelved WHERE note = ? AND shelf = ?", id, category.id)
                shelve(id, topic.id, byJarvis = true)
                changed = true
            }
        }
    }
    return changed
}

/** Two people have the same first name, so the owner has to say who of them a note is about. Returns whether that is a new question. */
private fun Sql.askAbout(unclear: Map<Note, List<String>>, theirs: Map<String, Shelf>, topics: List<Shelf>): Boolean {
    var changed = false
    val asked = read("SELECT DISTINCT note, mark FROM doubts") { it.text(0) to it.long(1) }.toSet()
    val settled = topics.flatMapTo(HashSet()) { it.byHand }
    for ((note, names) in unclear) {
        val between = names.mapNotNull(theirs::get)
        if (between.size < 2 || note.id in settled || note.id to note.text.hashCode().toLong() in asked) continue
        doubt(note, between)
        changed = true
    }
    // Put by hand meanwhile, or the other one is gone.
    val waiting = unclear.keys.mapTo(HashSet()) { it.id }
    for (id in read("SELECT DISTINCT note FROM doubts WHERE shelf IN (SELECT id FROM shelves WHERE kind = '${ShelfKind.PEOPLE.name}')") { it.text(0) }) if (id !in waiting || id in settled) {
        run("DELETE FROM doubts WHERE note = ?", id)
        changed = true
    }
    return changed
}

private fun Sql.removeQuietly(id: String) {
    run("DELETE FROM shelved WHERE shelf = ?", id)
    run("DELETE FROM unshelved WHERE shelf = ?", id)
    run("DELETE FROM shelves WHERE id = ?", id)
}

/** A shelf as everybody has it. What was put there by hand only counts on this phone. */
internal fun Shelf.plain() = copy(byHand = emptySet(), members = members.sorted())

/**
 * Makes the categories the same as [wanted], which the server has, on which others changed something. Whatever is new on a
 * shelf stays there, and Jarvis doesn't put back what was taken off.
 *
 * @param ids The notes and memories that exist here.
 */
internal fun Sql.takeShelves(wanted: List<Shelf>, ids: Set<String>) {
    val here = shelves(ids).associateBy { it.id }
    write(wanted)
    for (shelf in here.values) if (wanted.none { it.id == shelf.id }) removeShelf(shelf.id)
    for (shelf in wanted) {
        val members = shelf.members.filter { it in ids }.toSet()
        val now = here[shelf.id]?.members.orEmpty().toSet()
        for (note in members - now) {
            run("DELETE FROM unshelved WHERE note = ? AND shelf = ?", note, shelf.id)
            run("INSERT OR REPLACE INTO shelved VALUES(?, ?, 0)", note, shelf.id)
        }
        for (note in now - members) takeOff(note, shelf.id)
    }
}

/**
 * Takes over the categories of the server on a phone that was set up anew or connected later. What only this phone has
 * stays, except empty categories, because each phone begins with some.
 *
 * @param known What the server has too. It alone says where these go.
 */
internal fun Sql.adoptShelves(wanted: List<Shelf>, ids: Set<String>, known: Set<String>) {
    // The same category may have come about on both, and then it takes the server's id.
    for (depth in 0 until SHELVES_DEEP) for (shelf in wanted.filter { wanted.depthOf(it) == depth }) {
        val all = shelfNames()
        if (all.any { it.id == shelf.id }) continue
        val same = all.find { mine -> wanted.none { it.id == mine.id } && mine.parent == shelf.parent && (shelfKey(mine.name) == shelfKey(shelf.name) || shelf.parent == null && shelf.kind != ShelfKind.PLAIN && mine.kind == shelf.kind) } ?: continue
        run("UPDATE shelves SET id = ? WHERE id = ?", shelf.id, same.id)
        for (table in listOf("shelves", "unwanted")) run("UPDATE $table SET parent = ? WHERE parent = ?", shelf.id, same.id)
        for (table in listOf("shelved", "unshelved", "doubts")) run("UPDATE $table SET shelf = ? WHERE shelf = ?", shelf.id, same.id)
    }
    val before = shelves(ids).associateBy { it.id }
    write(wanted)
    for (shelf in wanted) {
        val members = shelf.members.filter { it in ids }.toSet()
        for (note in before[shelf.id]?.members.orEmpty()) if (note in known && note !in members) run("DELETE FROM shelved WHERE note = ? AND shelf = ?", note, shelf.id)
        for (note in members) run("INSERT OR IGNORE INTO shelved VALUES(?, ?, 1)", note, shelf.id)
    }
    for (shelf in before.values) if (wanted.none { it.id == shelf.id }) for (note in shelf.members) if (note in known) run("DELETE FROM shelved WHERE note = ? AND shelf = ?", note, shelf.id)
    for (depth in SHELVES_DEEP downTo 0) shelves(ids).let { all ->
        for (shelf in all) if (all.depthOf(shelf) == depth && wanted.none { it.id == shelf.id } && shelf.members.isEmpty() && all.inside(shelf).isEmpty()) run("DELETE FROM shelves WHERE id = ?", shelf.id)
    }
}

/** The names, plans, places and order of [wanted]. The server has seen to it that they fit together. */
private fun Sql.write(wanted: List<Shelf>) {
    val here = shelfNames().mapTo(HashSet()) { it.id }
    wanted.forEachIndexed { at, shelf ->
        val made = if (shelf.byJarvis) 1 else 0
        if (shelf.id in here) run("UPDATE shelves SET parent = ?, name = ?, made = ?, kind = ?, goal = ?, step = ?, due = ?, position = ? WHERE id = ?", shelf.parent, shelf.name, made, shelf.kind.name, shelf.goal, shelf.nextStep, shelf.due, at, shelf.id)
        else run("INSERT INTO shelves(id, parent, name, made, kind, goal, step, due, position) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)", shelf.id, shelf.parent, shelf.name, made, shelf.kind.name, shelf.goal, shelf.nextStep, shelf.due, at)
        run("DELETE FROM unwanted WHERE parent = ? AND name = ?", shelf.parent.orEmpty(), shelfKey(shelf.name))
    }
}
