package dev.jarvis.astra63.core.things

import dev.jarvis.astra63.core.Passage

// What an encyclopaedia says about something that he has no model of.

private val IS = Regex("""\b(?:is|are|was|were) (?:an?|the|any|one of the|any of the) (.+)""")
private val KIND_OF = Regex("""\b(?:species|types?|breeds?|kinds?|genus|subspecies|variet(?:y|ies)|members?|forms?|classes|class|style)(?: of(?: the)?)? """)

/** Where the words for what it is end, and those for where it lives or what it does begin. */
private val ENDS = Regex("""[.;:(]| (?:that|which|who|whose|where|found|native|endemic|from|in|on|at|with|of|used|made|built|known|located|belonging|having|by|for|and|created|designed|first|it|they) |, (?:and|which|found|native|known|with) """)

/** The nearest thing that he has a model of, from the first sentence of [text], such as a parrot for "The kakapo is a large, flightless parrot". */
internal fun kindOf(text: String): Found? {
    val said = IS.find(text.take(400).replace(Regex("""\([^)]*\)"""), "").replace(Regex(" +"), " "))?.groupValues?.get(1) ?: return null
    val words = KIND_OF.replaceFirst(said, "").let { if (it.length != said.length) it.substringAfterLast("species of ") else it }
    val phrase = "$words ".let { all -> ENDS.find(all)?.let { all.take(it.range.first) } ?: all }.trim(' ', ',').lowercase().split(Regex("[ ,]+")).takeLast(3)
    // "Flightless parrot" may be there by both words or by the last.
    for (from in phrase.indices) formNamed(phrase.drop(from).joinToString(" "), near = false)?.let { return it }
    return null
}

/** Whether [passage] is about [thing], and not only something that a search came up with. */
internal fun mentions(passage: Passage, thing: String): Boolean {
    val words = thing.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length > 2 }
    val text = "${passage.source.title} ${passage.text.take(400)}".lowercase()
    return words.isNotEmpty() && words.all { it.removeSuffix("s") in text }
}
