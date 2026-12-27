package dev.jarvis.astra63.core.memory

// What is only said to Jarvis, and so is worth neither a note nor a memory unless the owner asks for exactly that.

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val NAMED = "(?:saraswath?i|jarvis|iris|plato|brahmaa?n?|bramha)(?: ?ji)?"

private val greeting = pattern(
    "^(?:(?:hi+|hey+|hello+|hiya|yo|howdy|greetings|namaste|namaskar|good (?:morning|afternoon|evening|night|day)|morning|evening|bye+|goodbye|good ?bye|see you(?: (?:later|soon|tomorrow))?|" +
        "thanks|thank you|cheers|thanks a lot|thank you (?:so|very) much|ok|okay|cool|nice|great|wow|hm+|um+|uh+|oh|ah|well|there|again|my friend|sir|testing|test|$NAMED)(?:[\\s,.!…-]+|$))+$",
)

/** "Hi Brahma" and "thanks", with nothing else in it. */
internal fun isGreeting(text: String) = greeting.matches(tidy(text).trimEnd('?', ' '))

private val toHim = pattern("\\b(?:you|your|yours|yourself|you're|you've|you'll|you'd|saraswati|jarvis)\\b")
private val called = pattern("^$NAMED\\s*[,.!:(-]")
private val withHim = pattern(
    "\\b(?:talk|speak|spoke|chat|say|said)(?:s|ing|ting|ed|ted)?(?: \\w+)? (?:to |with |hi |hello |hey )+$NAMED[.!]?$|" +
        // A sister can be called Iris and a cat Plato.
        "\\b(?:call|calls|called|named) (?:him )?(?:brahmaa?n?|bramha)(?: ?ji)?[.!]?$",
)

/** Whether [fact] is about Jarvis or this chat, and not about the owner's life. "I'm reading Plato" and "my sister Iris" are about theirs. */
internal fun isAboutJarvis(fact: String) = toHim.containsMatchIn(fact) || called.containsMatchIn(fact) || withHim.containsMatchIn(fact)
