package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.chat.Debate
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.speeches
import dev.jarvis.astra63.core.images.VERB
import dev.jarvis.astra63.core.images.pattern
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.paintingIn

// Films that need no model for images: of drawings, and of the characters themselves.

private const val KIND = """(?:(?:short |little |quick |funny |nice |ai |3-?d )*(?:video(?: ?clip| message)?|clip|film(?: ?clip)?|movie|reel|gif|mp4|selfie(?: video)?|recording|animation)s?)"""
private const val DRAWING = """(?:it|this|that|(?:the|this|that|your|my) (?:last )?(?:image|picture|drawing|sketch|graph|chart|diagram|plot|animation|figure|shape|curve|model|surface|solid|table|timeline|flow ?chart|scene|visuali[sz]ation|fractal|one|thing))"""

private val drawingFilmed = pattern(
    """^(?:(?:film|record) $DRAWING(?: for me)?|""" +
        """(?:turn|make|change|convert|export|save|render|download|give me|send me|(?:(?:can|could|may) i )?(?:get|have|see)) $DRAWING (?:in ?to|as|to) an? $KIND(?: file)?|""" +
        """(?:now |and )?(?:as )?an? $KIND (?:of|from|with|showing) $DRAWING|(?:$VERB|film|record|export|save) (?:me |us )?an? $KIND (?:of|from|out of|with|showing) $DRAWING)$""",
)

/** Whether [asked] wants a film of the drawing that is on the screen. */
internal fun filmsDrawing(asked: String, showing: String?) = showing != null && paintingIn(showing) == null && filmIn(showing) == null && drawingFilmed.matches(asked)

/** What nobody could recognise in an image that was painted, because all of it has to be right. */
private val exactly = pattern(
    """\b(?:graphs?|charts?|diagrams?|histograms?|plots? of|equations?|functions?|formulas?|polynomials?|parabolas?|hyperbolas?|(?:co)?sines?|derivatives?|integrals?|theorem|vectors?|number line|""" +
        """(?<!ice |sugar |stock )cubes?|cuboids?|tetrahedr\w+|octahedr\w+|dodecahedr\w+|icosahedr\w+|polyhedr\w+|platonic solids?|m[oö]e?bius \w+|klein bottle|torus|double helix|fractals?|mandelbrot\b.*|julia set|sierpi[nń]\w+|koch \w+|""" +
        """solar system|pendulums?|molecules?|sound waves?|standing waves?|magnetic field|electric field|labell?ed|3-?d (?:shapes?|models?|graphs?|plots?|surfaces?|diagrams?|figures?|objects?|drawings?|pictures?|scenes?))\b|=|\b(?:sin|cos|tan|log)\b""",
)

/** Something is explained, which a drawing with words in it does better than a painting. */
private val explains = pattern("""^(?:how|why|what|when)\b|^(?:the )?(?:steps|stages|parts|structure|difference) (?:of|in|between)\b|^(?:the )?(?:life|water|carbon|nitrogen|rock|cell|krebs|calvin) ?cycle\b""")

/** Whether [about] asks for an explanation, as in "how a pump works". */
internal fun explains(about: String) = explains.containsMatchIn(about)

/** Whether a film [about] this has to be drawn, and not painted. */
internal fun mustBeDrawn(about: String) = exactly.containsMatchIn(about) || explains.containsMatchIn(about)

// ---- Somebody says something ----

private const val WHO = """(you(?:rself|rselves)?|him(?:self)?|her(?:self)?|plato|brahma|iris|saraswati|jarvis)"""
private const val SAYS =
    """((?:(?:say|tell|explain|talk|speak|introduc|recit|wish|greet|giv|answer|describ|thank|congratulat|ask|announc|present|welcom|apologi[sz]|invit|remind|discuss|prais|summari[sz]|warn|encourag|motivat|count)(?:e|es|s|ing|ting)?\b|read(?:s|ing)? (?:out|aloud|my|the news|(?:me |us )?(?:a|the) (?:\w+ )?(?:poem|story|tale|quote|prayer|letter|verse))\b).*)"""
private val himself = pattern("""^(?:(?:$VERB|film|record|shoot) (?:me |us )?(?:an? |another |the |one )?$KIND (?:of|with|where|in which|that shows|showing|starring) $WHO(?: is| are)? $SAYS|(?:film|record|video) $WHO $SAYS|an? $KIND (?:of|with|where) $WHO(?: is| are)? $SAYS)$""")
private const val SAYING = """(?:saying|to say|that says|which says|with the words)"""
private val message = pattern("""^(?:$VERB|film|record|shoot|send|leave) (?:me |us )?(?:an? |another |the |one )?(?:\w+ )?(?:(?:video (?:message|greeting|card)|(?:birthday|greetings?) video(?: message)?) (?:for|to) (?!me\b|us\b)(.+?)(?:(?:,| and)? $SAYING (.+))?|video (?:for|to) (?!me\b|us\b)(.+?),? $SAYING (.+))$""")
private val saidOnCamera = pattern("""^(?:say|repeat|read) (that|this|it|your (?:last )?answer|.+?)(?: again)? (?:in|on|into|to|for|as) (?:an? |the )?(?:$KIND|camera)$""")
private val debated = pattern("""^(?:(?:film|record) (?:that|this|the|your) (?:debate|argument|discussion)|(?:turn|make) (?:that|this|the|your) (?:debate|argument|discussion) in ?to an? $KIND|(?:$VERB|film|record) (?:me |us )?an? $KIND (?:of|from|out of) (?:that|this|the|your|it) ?(?:debate|argument|discussion)?)$""")

private val quoted = Regex("""^["“‘'](.+)["”’']$""")
private val sayingWhat = pattern("""^(?:say|says|saying)(?: the words| out loud| aloud)?[:,]? (.+)$""")

/** What comes after "saying" is seldom meant word for word when it begins like this. */
private val roughly = pattern("""^(?:something|anything|some|a (?:few|couple)|a (?:word|poem|joke|prayer|line|sentence|speech|quote)|hello to|hi to|hey to|goodbye to|bye to|thank you to|thanks to|sorry to|sorry for|why|how|what|who|whether|that|which|nice things|good things|bad things|(?:good )?(?:morning|night|luck) to|happy .+ to)\b""")
private val lastAnswer = pattern("""^(?:that|this|it|the same|what you (?:just )?(?:said|told me)|your (?:last )?answer)(?: again| aloud| out loud)?$""")

/** The film that [asked] wants of the characters who say something, or null when it wants none. [before] is what Jarvis said last. */
internal fun spokenWish(asked: String, seconds: Int?, before: String?): FilmWish.Spoken? {
    if (debated.matches(asked) && before != null && speeches(before).isNotEmpty()) return FilmWish.Spoken(null, null, "", seconds, debate = true)
    himself.matchEntire(asked)?.groupValues?.drop(1)?.filter { it.isNotEmpty() }?.let { (who, says) -> return spoken(whoIs(who), says.trim(), seconds, before) }
    saidOnCamera.matchEntire(asked)?.let { found -> return spoken(null, "say ${found.groupValues[1]}", seconds, before) }
    message.matchEntire(asked)?.destructured?.let { (sent, with, shown, saying) ->
        val whom = sent.ifEmpty { shown }
        val words = with.ifEmpty { saying }
        val exactly = words.ifEmpty { null }?.let { spoken(null, "say $it", seconds, before) }
        return if (exactly?.words != null) exactly else FilmWish.Spoken(null, null, "leaving a warm video message for $whom" + if (words.isEmpty()) "" else ", which says $words", seconds)
    }
    return null
}

private fun spoken(who: String?, says: String, seconds: Int?, before: String?): FilmWish.Spoken? {
    val what = sayingWhat.matchEntire(says)?.groupValues?.get(1)?.trim()
    if (what != null && lastAnswer.matches(what)) return before?.let { FilmWish.Spoken(who, it, "", seconds) }
    val words = what?.let { quoted.matchEntire(it)?.groupValues?.get(1) ?: it.takeIf { !roughly.containsMatchIn(it) } }
    return if (words != null) FilmWish.Spoken(who, asSentence(words), "", seconds) else FilmWish.Spoken(who, null, says, seconds)
}

private fun whoIs(word: String) = Debate.natures.keys.find { it.equals(word, ignoreCase = true) }

private fun asSentence(words: String) = words.trim().replaceFirstChar { it.uppercaseChar() }.let { if (it.last().isLetterOrDigit()) "$it." else it }

/** About so many words somebody says in a second. */
private const val PACE = 2.3
private const val USUAL_WORDS = 45

/** Asks for what [who] says in a film. [about] goes on after "you are", and [old] is what he said before the owner wanted [change]. */
internal fun speechPrompt(id: Long, who: String, about: String, seconds: Int?, old: String? = null, change: String? = null): Prompt {
    val system = buildString {
        append("You are $who, ").append(Debate.natures.getValue(who)).append(' ')
        append("The owner films you. Write only the words that you say aloud, and nothing about what can be seen. ")
        append("When the owner says “my” or “me”, you speak for them. Speak plain, natural British English. Don't use Markdown, lists, emoji or stage directions. Don't say who you are unless you are asked to. Never make up a fact about the owner.")
    }
    val many = seconds?.let { (it * PACE).toInt().coerceIn(5, 130) } ?: old?.split(' ')?.size?.coerceIn(8, 130) ?: USUAL_WORDS
    val message = buildString {
        if (old != null) append("In the last film you said: “$old”\n")
        append("You are filmed. What the owner wants: $about.")
        if (change != null) append(" This time: $change.")
        append(" Say it in about $many words.")
    }
    return Prompt(id, system, listOf(EXAMPLE), message, aside = true)
}

private val EXAMPLE = Exchange(
    -430, "You are filmed. What the owner wants: wishing my friend Tom good luck for his exam. Say it in about 25 words.",
    "Tom, the best of luck with your exam! You have done the work, so trust what you know, take a breath, and read every question twice.",
)

/** What a model [wrote] as it can be said in a film, at most as long as [seconds] allow. Null when there is nothing in it. */
internal fun speechIn(wrote: String, seconds: Int?): String? {
    val most = ((seconds ?: LONGEST) * PACE * 1.25).toInt()
    val plain = wrote.lines().map { it.trim().trim('*', '#', '-', ' ') }.filter { it.isNotEmpty() && !it.endsWith(":") }.joinToString(" ")
        .replace(Regex("""\*[^*]{1,40}\*|\([^)]{1,60}\)|\[[^]]{1,60}]"""), " ").replace(Regex("\\s+"), " ").trim().trim('"', '“', '”', ' ')
    val said = StringBuilder()
    var words = 0
    for (sentence in Regex("""[^.!?…]+[.!?…]+["”’']*\s*|[^.!?…]+$""").findAll(plain).map { it.value }) {
        words += sentence.trim().count { it == ' ' } + 1
        if (said.isNotEmpty() && words > most) break
        said.append(sentence)
    }
    return said.trim().toString().ifEmpty { null }
}
