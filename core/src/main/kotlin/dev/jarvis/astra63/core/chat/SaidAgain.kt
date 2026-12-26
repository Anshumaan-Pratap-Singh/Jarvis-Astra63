package dev.jarvis.astra63.core.chat

private val please = "(?:,? please)?"
private val asksToRepeat = Regex(
    "(?:sorry,? |pardon,? |okay,? |hey,? )?(?:(?:can|could|would|will) you )?(?:please )?(?:just )?(?:(?:repeat|say) (?:that|it|this|yourself)(?: again| once more| one more time)?|(?:repeat|say) what you (?:just )?said(?: again)?)$please(?: for me)?$please" +
        "|(?:sorry,? |pardon,? |wait,? )?what did you (?:just )?say(?: again)?|(?:sorry,? )?i (?:didn’t|didn't|did not) (?:quite )?(?:catch|hear|get) (?:that|you|what you said)|pardon(?: me)?|come again",
    RegexOption.IGNORE_CASE,
)

/** What Jarvis said [last], when the owner asks to hear it again. A language model would say something else, and take its time. */
internal fun saidAgain(request: String, last: String?): String? {
    val asked = request.trim().trimEnd('.', '?', '!').trim()
    if (last.isNullOrBlank() || !asksToRepeat.matches(asked)) return null
    // "Say that" on its own goes on with something else.
    return last.takeUnless { asked.equals("say that", ignoreCase = true) || asked.equals("say it", ignoreCase = true) || asked.equals("say this", ignoreCase = true) }
}
