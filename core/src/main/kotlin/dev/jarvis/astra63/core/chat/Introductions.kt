package dev.jarvis.astra63.core.chat

// Small models love to begin with "I'm Jarvis, your private assistant", whatever they were asked, and take the owner's
// name for their own. No wording of the system text stops that for good, so what they write is put right on its way out.

private const val WHO_AM_I = """(?:I['’]m|I am|my name is|my name['’]s|this is|it['’]s|it is|call me|you can call me|you may call me|I['’]m called|I am called|I go by)"""
private const val GREETING = """(?:hello|hi|hey|greetings|namaste|good (?:morning|afternoon|evening|day)|welcome(?: back)?|well|sure|of course|certainly|yes|okay|ok|ah|oh|thanks|thank you|nice to meet you)"""
private val greeting = Regex("""^$GREETING(?: there| again| to you)?(?:,? \p{Lu}[\p{L}'’-]*(?=[,!]))?[,!]*(?:\s+|$)""", RegexOption.IGNORE_CASE)

/** What an introduction is made of besides a name. Anything else in the sentence is worth hearing. */
private const val SMALL_TALK = """(?:and|or|but|so|your|you['’]re|the owner['’]s|own|private|personal|helpful|friendly|trusted|trusty|loyal|ai|on-device|digital|virtual|voice|assistant|companion|helper|guide|friend|here|to|help|assist|ready|at|service|living|lives?|that|who|which|on|this|phone|device|with|anything|whatever|everything|you|need|want|ask|I['’]m|I am|I|for|always|today|any|time|in|just|a|an|the|as|always|glad|happy|be|of|made|dots|stone|head|eye|3D|face)"""

private val speaksOfWho = Regex("""\b(?:(?:your|ur) name|who (?:exactly )?(?:are|r) (?:you|u)|who (?:am i|is) (?:talking|speaking)|about (?:yourself|you)|call(?:ed)? (?:you|yourself)|are you called|introduce yourself|describe yourself|are you (?:really )?(?:iris|plato|brahma|saraswati|jarvis)|what are you|you(?:['’]re| are) (?:not )?(?:iris|plato|brahma|saraswati|jarvis)|(?:what['’]?s|what is|and|what about) yours)\b""", RegexOption.IGNORE_CASE)

/** Then "I'm" may well be someone else. */
private val writes = Regex("""\b(?:write|rewrite|draft|compose|letter|e-?mail|bio|essay|speech|introduce me|introduction|poem|story|pretend|role ?-?play|act (?:as|like)|imagine you|speak as|translate|translation|caption|cv|cover|profile|sentence|example|quote|lyrics|script|dialogue|monologue|play)\b""", RegexOption.IGNORE_CASE)
private val speaksOfOwner = Regex("""\bmy (?:\w+ )?name\b|\bwho am i\b(?! (?:talking|speaking))|\b(?:call|called) me\b|\bwho i am\b""", RegexOption.IGNORE_CASE)
private val called = Regex("""The owner['’]s (?:\w+ )?name(?: is|['’]s) ([^.\n]+)|The owner (?:is called|is known as|goes by) ([^.\n]+)|calls? the owner ([^.\n]+)""", RegexOption.IGNORE_CASE)

/** The single names that the owner goes by, out of the [system] text. */
internal fun ownerNames(system: String): List<String> = called.findAll(system)
    .flatMap { match -> match.groupValues.drop(1).first { it.isNotEmpty() }.split(Regex("""[^\p{L}'’-]+""")) }.filter { it.length > 1 && it[0].isUpperCase() }.distinct().toList()

/** Whether [request] asks him about himself, so that he may well say his name. */
internal fun asksWho(request: String) = speaksOfWho.containsMatchIn(request)

/** Whether [request] asks for words that someone else would say. */
internal fun asksForWords(request: String) = writes.containsMatchIn(request)

private fun close(one: String, other: String): Boolean {
    val a = one.lowercase(); val b = other.lowercase()
    if (a == b) return true
    if (minOf(a.length, b.length) < 6 || a[0] != b[0] || kotlin.math.abs(a.length - b.length) > 2) return false
    var row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val next = IntArray(b.length + 1); next[0] = i
        for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        row = next
    }
    return row[b.length] <= 2
}

/**
 * Hands on what a model writes in answer to [request], without the sentences in which [name] only says who he is, unless he
 * was asked that. He never says so under another name than his own, such as one of the [owner]'s.
 */
internal class Introductions(private val name: String, private val owner: List<String>, request: String, private val show: (String) -> Unit) {
    private val asked = asksWho(request)
    private val aboutOwner = !asked && speaksOfOwner.containsMatchIn(request)
    private val held = StringBuilder()
    private var deciding = true
    private var ended = false

    /** Whether a sentence was left out just now, and the space after it with it. */
    private var skipping = false

    private val others = CHARACTERS + "saraswati" + "jarvis" + MAKERS
    private val openings = buildList {
        for (who in others + name.lowercase() + owner.map { it.lowercase() }) for (start in listOf("i'm ", "i am ", "this is ", "it's ", "it is ", "call me ", "you can call me ", "as ")) add(start + who)
        for (start in listOf("i'm ", "i am ", "as ", "")) for (mine in listOf("your private", "your personal", "your own", "your assistant", "you're private", "the owner's", "a private", "an ai")) add(start + mine)
        addAll(listOf("my name", "i'm called", "i am called", "i go by", "you may call me"))
    }

    fun add(text: String) {
        val out = StringBuilder()
        for (c in text) {
            if (c.isWhitespace() && (ended || skipping)) {
                deciding = true
                ended = false
                if (!skipping) out.append(c)
                continue
            }
            skipping = false
            ended = c in ".!?" || ended && c in "\"”’')*"
            if (!deciding) {
                out.append(c)
                deciding = c == '\n'
                continue
            }
            held.append(c)
            if (ended || c == '\n') judge(out) else if (held.length > MOST || !mayIntroduce(held)) flush(out)
        }
        if (out.isNotEmpty()) show(out.toString())
    }

    fun finish() {
        if (held.isEmpty()) return
        val out = StringBuilder()
        judge(out)
        if (out.isNotEmpty()) show(out.toString())
    }

    private fun flush(out: StringBuilder) {
        out.append(held)
        held.clear()
        deciding = false
    }

    private fun judge(out: StringBuilder) {
        val said = put(held.toString())
        held.clear()
        deciding = false
        out.append(said)
        skipping = said.isEmpty()
    }

    private fun mayIntroduce(text: CharSequence): Boolean {
        val said = text.toString().lowercase().replace('’', '\'').trimStart()
        if (said.length < 14 && GREETINGS.any { it.startsWith(said) }) return true
        val rest = greeting.find(said)?.let { said.substring(it.range.last + 1) } ?: said
        // After "Hello" a name may follow, and only then what he is.
        if (rest.isEmpty() || said != rest && ' ' !in rest && ',' !in rest) return true
        return openings.any { it.startsWith(rest) || rest.startsWith(it) }
    }

    /** One whole sentence as it should be. */
    private fun put(sentence: String): String {
        val greeted = greeting.find(sentence)?.value.orEmpty()
        val rest = sentence.substring(greeted.length)
        val named = ownName(rest)
        if (asked || named != rest && aboutOwner) return greeted + named
        val end = Regex("""[.!?…]+["”’')*]*\s*$""").find(named)?.value.orEmpty()
        val body = named.removeSuffix(end)
        if (introduces(body)) return if (greeted.isBlank()) "" else greeted.trimEnd(' ', ',', '!') + (if ('!' in greeted) "!" else ".")
        val more = Regex("""^$WHO_AM_I\s+${Regex.escape(name)}\b(?:,? (?:your|you['’]re|the owner['’]s|a|an) (?:[\w-]+ ){0,3}(?:assistant|companion|helper))?,? (?:and|but|so) (?=(?:I|the|it|you|here|there|that|this|we|yes|no)\b)""", RegexOption.IGNORE_CASE).find(named) ?: return greeted + named
        return greeted + named.substring(more.value.length).replaceFirstChar { it.uppercase() }
    }

    private fun introduces(body: String): Boolean {
        if (!Regex("""\b(?:${Regex.escape(name)}|assistant)\b""", RegexOption.IGNORE_CASE).containsMatchIn(body)) return false
        return Regex("""^(?:$WHO_AM_I|as|your|you['’]re|the owner['’]s)\b(?:[\s,;:—–-]+|\b$SMALL_TALK\b|\b${Regex.escape(name)}\b)*$""", RegexOption.IGNORE_CASE).matches(body)
    }

    /** Puts his own name where he gives another. */
    private fun ownName(text: String): String = CLAIM.replace(text) { match ->
        val (who, first) = match.destructured
        val mine = who.lowercase().replace('’', '\'')
        val taken = owner.any { close(it, first) }
        val wrong = taken || first.lowercase() in others && !first.equals(name, ignoreCase = true) || mine.startsWith("my name") && !first.equals(name, ignoreCase = true)
        when {
            !wrong -> match.value
            // "What's my name?" is about the owner, whose name a model gives as if it were speaking of itself.
            taken && aboutOwner -> match.value.replaceRange(0, who.length, if (mine.startsWith("my name")) "Your name is" else "You’re").let { if (match.range.first == 0) it else it.replaceFirstChar(Char::lowercase) }
            else -> "$who $name"
        }
    }

    private companion object {
        const val MOST = 240
        /** Whom older chats speak of, and whose voices he can have. */
        val CHARACTERS = listOf("iris", "plato", "brahma")

        /** What the models are called where they come from. */
        val MAKERS = listOf("gemma", "lfm", "lfm2", "lfm3", "qwen", "gemini", "liquid", "llama", "chatgpt", "claude", "siri", "alexa")
        val GREETINGS = listOf("hello", "hi", "hey", "greetings", "namaste", "good morning", "good afternoon", "good evening", "good day", "welcome", "well", "sure", "of course", "certainly", "yes", "okay", "ok", "ah", "oh", "thanks", "thank you", "nice to meet you")
        val CLAIM = Regex("""\b($WHO_AM_I)\s+(?-i:(\p{Lu}[\p{L}\d-]*)(?:\s\p{Lu}[\p{L}-]*)*)(?!['’]s\b)""", RegexOption.IGNORE_CASE)
    }
}

/** What is left of a finished [reply] to [request], as [Introductions] hands it on. */
internal fun withoutIntroductions(reply: String, request: String, name: String, owner: List<String>): String {
    if (asksForWords(request)) return reply
    val out = StringBuilder()
    Introductions(name, owner, request, out::append).run { add(reply); finish() }
    return out.toString().trim()
}
