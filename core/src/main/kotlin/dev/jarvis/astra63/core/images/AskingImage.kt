package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.films.FilmWish
import dev.jarvis.astra63.core.films.filmWish
import dev.jarvis.astra63.core.visual.Wish
import dev.jarvis.astra63.core.visual.asked
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.hasNumbers
import dev.jarvis.astra63.core.visual.paintingIn
import dev.jarvis.astra63.core.visual.pictureWish

/** What the owner wants from the part that makes images. */
internal sealed interface ImageWish {
    /**
     * @property of What it should show, or nothing when that wasn't said.
     * @property sure Only an image will do, and not a drawing made of lines.
     */
    data class New(val of: String, val sure: Boolean) : ImageWish

    /** An image of what was just talked about, in the owner's words. */
    data class FromChat(val words: String) : ImageWish

    /** Something about the image on the screen should be different. */
    data class Change(val words: String) : ImageWish

    /** The same description once more. */
    data object Again : ImageWish
}

/** What Jarvis asks when nobody said what an image should show. The next thing that the owner says is taken for it. */
internal const val WHAT_TO_SHOW = "What should the image show?"

internal fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

internal const val VERB = """(?:make|create|generate|paint|draw|design|produce|render|do|show|give|get|have|see)"""

/** Only an image is one of these. */
private const val IMAGE = """(?:images?|photos?|photographs?|paintings?|artworks?|(?:digital |concept |pixel |fantasy |fan |line |some |wall )?art|pieces? of art|works? of art|portraits?|wallpapers?|posters?|watercolou?rs?|album covers?|book covers?|logos?|selfies?)"""

/** These can also be made of lines, which is better for anything that has to be exact. */
private const val EITHER = """(?:pictures?|illustrations?|drawings?|cartoons?)"""
private const val HOW = """((?:(?!(?:of|for|with|that|and|my|our|your|his|her|their|the|this|these|those|any|all)\b)[\w-]+(?: and [\w-]+)?[ ,]+){0,4}?)"""
private const val SHOWS = """(?:(?: ?[:,-]? ?(?:of|showing|that shows?|depicting|about|where|in which)\b| ?:) (.+)| ((?:with|for|in|on|at)\b.+))"""

private val making = pattern("""^$VERB(?: (?:me|us))? (?:(?:a|an|another|one|some|new|two|three|four|\d)\b ?)*$HOW($IMAGE|$EITHER)$SHOWS?$""")
private val naming = pattern("""^(?:(?:a|an|another) |(?=(?:image|photo|painting|portrait)s?\b))$HOW($IMAGE)$SHOWS$""")
private val painting = pattern("""^paint(?: (?:me|us))? ((?:a|an|the|some|two|three|\w+ing)\b.+)$""")
private val realistic = pattern("""^(?:draw|make|create|generate|show)(?: (?:me|us))? ((?:a|an|some) (?:photo-?realistic|realistic|lifelike|cinematic|hyper-?realistic)\b.+)$""")

/** With a brush in the hand, or on somebody's own face. */
private val realPaint = pattern("""^paint (?:(?:the|a|an|some) (?:\w+ )?(?:rooms?|house|bedroom|kitchen|bathroom|walls?|fence|doors?|nails?|car|ceiling|face|eyes?|beard|hair|background)|(?:my|our|your|yourself|it|him|her)\b)""")

/** It must be exact, and an image never is. */
internal val exact = pattern("""\b(?:graphs?|charts?|diagrams?|plots?|equations?|functions?|formulas?|tables?|timelines?|maps?|curves?|flow ?charts?|derivatives?|integrals?|theorem|triangles?|labell?ed|steps|cycle|3-?d|circuits?|parabola|sine|cosine)\b|^(?:how|why|what|when)\b|=""")
private val solid = pattern("""\b3-?d\b(?! render)""")
internal val fromChat = pattern("""^(?:that|this|it|them|those|these|him|her|what (?:you|we|i) (?:just )?(?:said|described|talked about|told me)|your (?:last )?answer|the above)\b""")
private val ofOwner = pattern("""^(?:me|us|myself|my face)\b""")

private const val ONE = """(?:one|image|picture|photo|painting|version|try|go)"""
private val again = pattern(
    """^(?:(?:give|show|make|paint|draw|generate|create|do|try)(?: me)? )?(?:another(?: $ONE)?|(?:a )?(?:different|new|fresh) $ONE|one more(?: time)?|(?:it |that |the same )?(?:once )?(?:again|once more)|more like (?:that|this|it))$|""" +
        """^(?:redo|repaint|regenerate|redraw)(?: (?:it|that|this|the (?:image|picture|painting|photo)))?$|^(?:have )?another (?:go|try)$|^i (?:don't|do not) like (?:it|that|this)(?: one)?$""",
)

private const val LEADING = """^(?:(?:and|but|now|also|instead|then|same|the same|exactly the same|this time)\b[ ,]*)*"""
private val change = pattern(
    LEADING + """(?:(?:make|paint|draw|turn|put|place|give|change|replace|swap|set|show|have|let|move|dress|zoom|colou?r|light|surround|fill|cover) (?:it|him|her|them|this|that|the|everything|everyone|in|out)\b.*|(?:put|place|swap|hang) (?:a|an|some|two|three) .+|""" +
        """(?:add|remove|delete|take away|take out|take off|get rid of|include|lose|drop|bring in) .+|""" +
        """(?:with|without|in|at|on|as|from|under|during|by|near|inside|surrounded by|wearing|holding|riding|sitting|standing|flying|looking) (?!what\b|which\b|who|whom|how\b|my\b|your\b|general\b|fact\b|other words|short\b|case\b|that case|the meantime|conclusion|total\b).+|""" +
        """(?:more|less|fewer) (?!info|information|about\b|than\b|help).+|(?:a (?:bit|little|lot) |much |way |even )?(?:more |less )?(?:bright|dark|colou?rful|realistic|dramatic|detailed|gloomy|happy|sad|scary|cute|big|bigger|small|smaller|brighter|darker|lighter|warmer|colder|older|younger|closer|happier|scarier|cuter)(?:er)?|""" +
        """(?:it|he|she|they|the .+?) (?:should|needs? to|must|has to|have to|could) (?:be|have|wear|look|hold|stand|sit)\b.+|what if .+|(?:what|how) about (?:a|an|some|two|three|in|with|without|at|on|making|more|less) .+|.+ instead)$""",
)

/** Orders to the phone that sound like a change. Those that the phone understands never come this far. */
private val notAChange = pattern("""^(?:(?:put|turn|switch|set|move|add|show|give|make|let) (?:me|us|the (?:kettle|lights?|tv|telly|radio|alarm|timer|volume|bed|table)|a (?:reminder|timer|alarm|note|call|meeting)|an? (?:alarm|appointment|event)|it (?:up|on|off|down|snappy|quick|short|happen|stop))\b.*|.*\b(?:my|the) (?:list|calendar|diary|notes?|basket)$|(?:add|take away) \d.*|.*\b(?:i|i'm|i've|i'll|we|you|your)\b.*)""")

/**
 * What [request] wants from the part that makes images, or null when it wants something else.
 *
 * @param showing The source of the picture in the latest reply.
 * @param before What Jarvis said last.
 */
internal fun imageWish(request: String, showing: String? = null, before: String? = null): ImageWish? {
    val asked = request.asked()
    if (asked.none { it.isLetterOrDigit() } || asked.length > 600) return null
    if (before == WHAT_TO_SHOW) return if (wantsNothing(asked)) null else ImageWish.New(newIn(asked)?.of?.ifEmpty { null } ?: asked, sure = true)
    if (paintingIn(showing) != null) followUp(request, showing)?.let { return it }
    val new = newIn(asked) ?: return null
    return if (fromChat.containsMatchIn(new.about)) ImageWish.FromChat(asked) else ImageWish.New(new.of, new.sure)
}

/** What [request] wants of the image or film that [showing] draws, when it is about that one. */
internal fun followUp(request: String, showing: String?): ImageWish? {
    val asked = request.asked()
    if (again.matches(asked)) return ImageWish.Again
    if (newIn(asked)?.of?.isNotEmpty() == true || notAChange.matches(asked)) return null
    return ImageWish.Change(asked).takeIf { change.matches(asked) || pictureWish(request, showing) == Wish.Change }
}

/** Whether the owner would rather leave it, after being asked what to show. */
internal fun wantsNothing(asked: String) = nothing.containsMatchIn(asked)

private val nothing = pattern("""^\W*(?:no|nothing|none|never ?mind|forget (?:it|that)|cancel|stop|leave it)\b""")

private val forOwner = pattern(""" for (?:me|us)(?= (?:of|showing|with)\b)""")

/** @property about What is in it, without what kind of image it is. */
private class Asked(val of: String, val about: String, val sure: Boolean)

private fun newIn(asked: String): Asked? {
    if (solid.containsMatchIn(asked)) return null
    val wanted = forOwner.replace(asked, "")
    (making.matchEntire(wanted) ?: naming.matchEntire(wanted))?.let { found ->
        val how = found.groupValues[1].trim().trimEnd(',')
        val kind = found.groupValues[2].lowercase()
        val about = found.groupValues.drop(3).joinToString("").trim()
        val sure = pattern(IMAGE).matches(kind)
        if (!sure) {
            // "Draw a picture of a house" means lines, as it always has.
            if (!asked.startsWith("make", true) && !asked.startsWith("create", true) && !asked.startsWith("generate", true) && !asked.startsWith("paint", true)) return null
            if (exact.containsMatchIn(about) || exact.containsMatchIn(how) || hasNumbers(about) || exactPicture(asked) != null) return null
        }
        if (about.isEmpty()) return Asked("", "", sure)
        val single = kind.removeSuffix("s")
        val plain = single == "image" || single == "picture"
        return Asked(
            when {
                !plain -> "${"$how $single".trim().withA()}${if (joins.containsMatchIn(about)) "" else " of"} $about"
                how.isEmpty() -> about.removePrefix("with ").removePrefix("for ")
                else -> "$about, $how"
            },
            about, sure,
        )
    }
    realistic.matchEntire(asked)?.let { return if (exact.containsMatchIn(it.groupValues[1])) null else Asked(it.groupValues[1], it.groupValues[1], sure = false) }
    if (realPaint.containsMatchIn(asked)) return null
    return painting.matchEntire(asked)?.let { Asked("a painting of ${it.groupValues[1]}", it.groupValues[1], sure = false) }
}

private val joins = pattern("""^(?:with|for|in|on|at)\b""")
private fun String.withA() = if (endsWith("art") && !endsWith("of art")) this else if (first().lowercaseChar() in "aeiou") "an $this" else "a $this"

// ---- What it is made from ----

/** Nobody has shown the model what the owner looks like, so it would make somebody else. */
internal fun ofTheOwner(description: String) = ofOwner.containsMatchIn(description.substringAfter(" of "))

private val oneself = pattern("""\b(?:you|yourself)\b(?! (?:can|could|like|want|think|know|see))""")
private val looks = mapOf(
    "Iris" to "a single glowing blue eye with a detailed iris, floating in the dark",
    "Plato" to "the ancient Greek philosopher Plato, an old man with a full beard, made of glowing white dots",
    "Brahma" to "the Hindu god Brahma with a long white beard and a golden crown, made of glowing dots",
)

/** "An image of you" as something that the model knows. */
internal fun asHimself(description: String, name: String) = looks[name]?.let { oneself.replace(description, it) } ?: description

private val indecent = pattern(
    """\b(?:nudes?|nudity|naked(?! (?:mole|eye|flame|oat))|undress(?:ed|ing)?|unclothed|topless|bottomless|nsfw|porn\w*|xxx|hentai|sex(?!tet|tant|tuplet|agen)\w*|erotic\w*|orgasm\w*|genitals?|penis(?:es)?|vaginas?|vulvas?|breasts?(?! ?(?:stroke|plate|cancer))|boobs?|tits|nipples?|butts?|buttocks|lingerie|underwear|bikinis?|thongs?|seductive\w*|sensual\w*|fetish\w*|bdsm|stripp(?:er|ers|ing)|masturbat\w*|blowjobs?|without (?:any )?(?:clothes|clothing)|no (?:clothes|clothing)|see-through (?:dress|shirt|top|clothes)|loli\w*)\b""",
)

/** What Jarvis says to such a wish. */
internal const val DECENT = "I don’t make images like that. Ask me for something else."

/** Whether Jarvis won't make an image of this, whatever model is asked. */
internal fun indecent(description: String) = indecent.containsMatchIn(description)

private const val WRITING = "You write the description that an image is made from. Answer with one line of at most 40 words that says what can be seen in the whole image, and nothing else. Say only what is there: leave out what goes away, and never write “without” or “no”."

/** Asks for a description of the image made from [old] after what the owner wants to be different. */
internal fun changePrompt(id: Long, old: String, words: String) = Prompt(
    id, WRITING,
    listOf(
        Exchange(-400, "Image: a cat sitting on a wall\nChange: make it night", "a cat sitting on a wall at night, under the moon"),
        Exchange(-401, "Image: a photo of an old man with a grey hat by the sea\nChange: without the hat", "a photo of an old man with grey hair by the sea"),
        Exchange(-404, "Image: a bowl of apples and a knife on a table, at night\nChange: remove the knife", "a bowl of apples on a table, at night"),
        Exchange(-402, "Image: a red car in a city street\nChange: in the style of Van Gogh", "a red car in a city street, painted in the style of Van Gogh"),
        Exchange(-403, "Image: a dog on a beach\nChange: a horse instead", "a horse on a beach"),
        Exchange(-405, "Image: a blue house by a lake in the rain\nChange: it should be yellow", "a yellow house by a lake in the rain"),
    ),
    "Image: $old\nChange: $words", aside = true,
)

/** Asks for a description of what the owner and Jarvis were just talking about. */
internal fun topicPrompt(id: Long, words: String, last: Exchange) = Prompt(
    id, WRITING,
    listOf(Exchange(-410, "They said: “Where do penguins live?” “Most of them live in Antarctica and on the islands around it.”\nWanted: an image of that", "a colony of penguins on the ice of Antarctica, with snowy mountains behind them")),
    "They said: “${last.request.take(400)}” “${last.reply.take(1_200)}”\nWanted: $words", aside = true,
)

/** The description in what the model [wrote], or null when there is none. */
internal fun describedIn(wrote: String): String? = wrote.lines().map { line ->
    // Small models think aloud, and what they settle on comes last.
    val settled = if (corrects.containsMatchIn(line)) line.substringAfterLast(": ") else line
    withoutGone(settled.trim().removePrefix("Image:").trim(' ', '"', '“', '”', '*', '.', '-'))
}.firstOrNull { it.length > 2 }?.take(LONGEST)

private val corrects = Regex("""\bWait\b|\bSo:|["”]\s*No\b""")
private val gone = pattern("""(?:, (?:and )?(?:without|with no|no)| (?:without|with no)) (?:the |a |an |any )?((?:\w+ )??\w+)(?=,|$| in\b| on\b| at\b| painted\b)""")

/** An image model paints whatever is named, also after "without", so what is gone must not be named at all. */
private fun withoutGone(description: String): String {
    var left = description
    while (true) {
        val found = gone.find(left) ?: return left
        val what = Regex.escape(found.groupValues[1].substringAfterLast(' '))
        left = left.removeRange(found.range).replaceFirst(pattern(""",? (?:with|and|wearing|holding) (?:a|an|the|his|her|its|some) (?:\w+ ){0,3}?$what\b"""), "")
    }
}

private const val LONGEST = 320

/** Whether [request] is about the picture that [showing] draws, which then stays in view until there is another one. */
fun isAbout(request: String, showing: String?): Boolean = when {
    filmIn(showing) != null || paintingIn(showing) != null && filmWish(request, showing) == FilmWish.Alive -> filmWish(request, showing).let { it != null && it !is FilmWish.New && it !is FilmWish.FromChat }
    paintingIn(showing) != null -> imageWish(request, showing).let { it is ImageWish.Change || it == ImageWish.Again }
    else -> pictureWish(request, showing) == Wish.Change
}
