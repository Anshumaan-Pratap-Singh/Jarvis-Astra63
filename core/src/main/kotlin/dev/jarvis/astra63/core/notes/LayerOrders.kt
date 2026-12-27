package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.noteHoldsSecret

/*
 * The categories as other AIs see them, and what they do to them when the owner asks. The memory's server keeps a copy
 * (see `shared-memory/lib/layers.js`), and this phone does the same to the real ones.
 */

/**
 * One thing that another AI did to the categories.
 *
 * @property op "make", "rename", "move", "remove", "plan", "put" or "off".
 * @property shelf The one that it is about. For "make" it is the id that the new one gets, because later orders use it.
 * @property ids What is put there or taken off.
 */
data class LayerOrder(
    val id: String, val op: String, val shelf: String, val source: String, val ids: List<String> = emptyList(), val name: String? = null, val inside: String? = null,
    val goal: String? = null, val step: String? = null, val due: String? = null,
)

/** What goes to the server. Notes that need no shelf are named as well, so that nobody takes them for unsorted. */
internal fun NoteMap.layers(): Map<String, Any?> {
    val left = unsorted().mapTo(HashSet()) { it.id }
    val on = shelves.flatMapTo(HashSet()) { it.members }
    return mapOf(
        "shelves" to shelves.map { shelf ->
            mapOf(
                "id" to shelf.id, "name" to shelf.name, "parent" to shelf.parent, "kind" to shelf.kind.name, "byJarvis" to true.takeIf { shelf.byJarvis }, "members" to shelf.members.sorted(),
                "goal" to shelf.goal, "step" to shelf.nextStep, "due" to shelf.due,
            )
        },
        "undecided" to undecided.toSortedMap(), "settled" to notes.map { it.id }.filter { it !in on && it !in left }.sorted(),
    )
}

/**
 * Does [order], the way the owner would do it by hand. Returns whether it could be done.
 *
 * @param putOn Puts a note on a shelf.
 */
internal fun Sql.carryOut(order: LayerOrder, notes: List<Note>, plan: (LayerOrder) -> Unit, putOn: (String, String) -> Unit): Boolean = try {
    val here = shelfNames().any { it.id == order.shelf }
    val ids = order.ids.toSet().let { wanted -> notes.map { it.id }.filter { it in wanted } }
    if (listOfNotNull(order.name, order.goal, order.step).any(::noteHoldsSecret) || order.op != "make" && !here) false else when (order.op) {
        "make" -> !here && order.name != null && order.shelf.isNotEmpty() && addShelf(order.name, order.inside, byJarvis = false, id = order.shelf).id == order.shelf
        "rename" -> order.name != null && run { renameShelf(order.shelf, order.name); true }
        "move" -> run { moveShelf(order.shelf, order.inside); true }
        "remove" -> run { removeShelf(order.shelf); true }
        "plan" -> run { plan(order); true }
        "put" -> ids.onEach { putOn(it, order.shelf) }.isNotEmpty()
        "off" -> ids.onEach { takeOff(it, order.shelf) }.isNotEmpty()
        else -> false
    }
} catch (_: PartFailure) {
    // The owner changed something meanwhile, and that counts.
    false
}
