package dev.jarvis.astra63.core.hearing

private val leadsOn = (
    "and or but because so if when while that which who whose where than then as like the a an my your his her our their this these those of to for from with without in on at by into over under between about " +
        "is are was were be plus minus times equals squared-plus um uh er erm well actually maybe also including such versus draw plot show explain tell remind set call"
    ).split(' ').toSet()

/** Whole orders that happen to end in one of those words. */
private val complete = Regex("""\b(?:turn (?:it|that|this|the \w+) (?:on|off|up|down)|(?:what|who|where) (?:is|are|was|were) (?:it|that|this|these|those)|what for|come on|go on|carry on|log in|like (?:this|that)|do that|stop that|draw (?:this|that)|explain (?:this|that)|(?:what|who|where|how) .+ (?:from|for|about|with|like|to|in|on|at|of))$""")

/** Whether someone who pauses after these words is probably still thinking, as in "remind me to…". */
fun soundsUnfinished(text: String): Boolean {
    val words = text.lowercase().trim().trimEnd('.', ',', '!', '…').trim()
    // One word on its own is a cough or a stray sound more often than the start of a sentence.
    if (' ' !in words || text.trimEnd().endsWith("?")) return false
    return words.substringAfterLast(' ').trim { !it.isLetter() } in leadsOn && !complete.containsMatchIn(words)
}
