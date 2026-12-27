package dev.jarvis.astra63.core.sharing

import com.google.gson.Gson
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.Topic
import java.security.MessageDigest

internal val gson = Gson()

internal fun hash(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * A memory or note as it travels. Both devices have to come to the same hash for the same thing, so whatever is added here
 * must be left out while it is empty, as Gson does with null.
 */
internal fun Note.item(): Map<String, Any?> {
    val item = mapOf(
        "id" to id, "kind" to if (fact) "fact" else "note", "text" to text, "created" to createdAtMs, "updated" to updatedAtMs, "title" to title, "file" to file?.name,
        "from" to from, "byJarvis" to true.takeIf { byJarvis },
    )
    return item + ("hash" to hash(gson.toJson(item)).take(32))
}

internal val Note.hash get() = item()["hash"] as String

/** Null for anything that isn't as expected. */
internal fun noteFrom(item: Any?): Note? {
    val here = item as? Map<*, *> ?: return null
    return Note(
        id = here.id("id") ?: return null, text = here["text"] as? String ?: return null,
        createdAtMs = (here["created"] as? Number)?.toLong() ?: return null, updatedAtMs = (here["updated"] as? Number)?.toLong() ?: return null,
        fact = when (here["kind"]) { "fact" -> true; "note" -> false; else -> return null },
        byJarvis = here["byJarvis"] == true, from = here["from"] as? String, title = here["title"] as? String, file = NoteFile.entries.find { it.name == here["file"] },
    )
}

internal fun topicFrom(topic: Any?): Topic? {
    val here = topic as? Map<*, *> ?: return null
    return Topic(here.id("id") ?: return null, here["name"] as? String ?: return null, here["summary"] as? String ?: return null, ids(here["members"]))
}

/** @param byHand What the owner put on each shelf, as far as this phone knows, because the server isn't told. */
internal fun shelfFrom(shelf: Any?, byHand: Map<String, Set<String>>): Shelf? {
    val here = shelf as? Map<*, *> ?: return null
    fun words(name: String) = here[name] as? String
    val id = here.id("id") ?: return null
    return Shelf(
        id, words("name") ?: return null, here.id("parent"), here["byJarvis"] == true, ids(here["members"]), byHand[id].orEmpty(),
        ShelfKind.entries.find { it.name == words("kind") } ?: ShelfKind.PLAIN, words("goal"), words("step"), words("due"),
    )
}

internal fun Note.memory() = Memory(id, text, createdAtMs, updatedAtMs)

internal fun Map<*, *>.id(name: String) = (this[name] as? String)?.takeIf(::isId)
internal fun ids(value: Any?) = (value as? List<*>).orEmpty().filterIsInstance<String>().filter(::isId)

/** Two ids, the lower one first, as they are stored. */
internal fun pair(link: Any?): Pair<String, String>? = ids(link).takeIf { it.size == 2 && it[0] != it[1] }?.let { (one, other) -> minOf(one, other) to maxOf(one, other) }
internal fun pairs(links: Any?) = (links as? List<*>).orEmpty().mapNotNull(::pair).toSet()

private fun isId(text: String) = text.length in 1..64
