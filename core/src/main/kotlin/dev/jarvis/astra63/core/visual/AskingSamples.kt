package dev.jarvis.astra63.core.visual

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val MADE_UP = "random|sample|example|made[- ]up|dummy|fake"
private const val VERB = "draw|make|create|generate|give|show|plot|sketch|chart|graph|visuali[sz]e|produce|build|do"

/** A kind of chart without a word about what is in it: "draw a random histogram", "make me a bar chart". */
private val bareChart = pattern(
    """^(?:(?:$VERB)(?: me| us)? )?(?:an? |some |another |any |the )?((?:(?:$MADE_UP|simple|basic|proper|real|better|correct|actual|typical|nice|new|different|quick|normal) )*)""" +
        """(histogram|(?:bar|column) (?:chart|graph)|(?:pie|donut) (?:chart|graph)|line (?:chart|graph)|scatter ?(?:plot|graph|chart|diagram)|(?:normal distribution|bell curve|gaussian)(?: curve| graph)?)""" +
        """((?: (?:of|with|for|from|using) (?:some |any |a few |a hundred |\d+ )?(?:(?:$MADE_UP) )?(?:data|numbers?|values?|stuff|things))?)$""",
)
private val ownNumbers = pattern("""^(?:$VERB)(?: me| us)? (?:an? |the )?histogram (?:of|with|for|from|using) (?:these |the |my )?(?:numbers?|values?|data)?[: ]*((?:-?\d+(?:\.\d+)?(?:\s*,?\s*(?:and\s+)?|$)){3,})$""")
private val number = Regex("""-?\d+(?:\.\d+)?""")

/** Draws the chart itself, with numbers of its own where the owner gave none. Models are poor at both. */
internal fun sampleChart(asked: String, random: Random = Random.Default): String? {
    ownNumbers.find(asked)?.let { match -> return histogram(number.findAll(match.groupValues[1]).map { it.value.toDouble() }.toList()) }
    val match = bareChart.find(asked) ?: return null
    // "A line graph" on its own could be the end of any sentence.
    if (!pattern("^(?:$VERB)\\b").containsMatchIn(asked) && !pattern("\\b(?:$MADE_UP)\\b").containsMatchIn(asked)) return null
    val kind = match.groupValues[2].lowercase()
    val more = "Give me your own numbers and I’ll draw those."
    return when {
        kind == "histogram" -> {
            val counts = IntArray(10)
            repeat(100) { counts[((50 + 16 * random.nextBell()) / 10).toInt().coerceIn(0, 9)]++ }
            lines(
                "Here is a histogram of 100 random numbers from 0 to 100. Each bar counts the numbers in its range, and most fall near the middle. $more",
                "100 random numbers", "bars " + counts.withIndex().joinToString { (i, count) -> "\"${i * 10}\" $count" },
            )
        }
        "pie" in kind || "donut" in kind -> {
            val slices = listOf("Rent", "Food", "Travel", "Fun", "Savings").map { it to random.nextInt(8, 40) }
            lines("Here is a pie chart of a made-up budget. $more", "A made-up budget", "pie " + slices.joinToString { "\"${it.first}\" ${it.second}" })
        }
        "bar" in kind || "column" in kind -> {
            val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").map { it to random.nextInt(2, 13) }
            lines("Here is a bar chart with made-up numbers for a week. $more", "A made-up week", "bars " + days.joinToString { "\"${it.first}\" ${it.second}" })
        }
        "scatter" in kind -> {
            val points = List(14) { i -> "${i + 1} ${(3 + 0.6 * i + 1.6 * random.nextBell()).coerceAtLeast(0.2).oneDecimal()}" }
            lines("Here is a scatter plot of made-up points. They tend to rise together. $more", "Made-up points", "points " + points.joinToString())
        }
        "line" in kind -> {
            var level = 10.0
            val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug").map {
                level = (level + 0.8 + 2.2 * random.nextBell()).coerceAtLeast(1.0)
                "\"$it\" ${level.oneDecimal()}"
            }
            lines("Here is a line graph with made-up numbers for eight months. $more", "Made-up months", "trend " + months.joinToString())
        }
        else -> lines(
            "Here is the normal distribution, or bell curve. About 68 in 100 values lie within one standard deviation of the mean. Move the sliders to change its middle and its width.",
            "The normal distribution", "slider mean -3 to 3 start 0 \"Mean\"", "slider sd 0.4 to 2.5 start 1 \"Standard deviation\"",
            "plot normal(x, mean, sd) from -6 to 6", "shade normal(x, mean, sd) from mean - sd to mean + sd",
        )
    }
}

private fun histogram(values: List<Double>): String {
    val low = values.min()
    val high = values.max()
    val whole = values.all { it == floor(it) }
    val bars = if (whole && high - low <= 12) {
        (low.toInt()..high.toInt()).map { value -> "$value" to values.count { it.toInt() == value } }
    } else {
        val bins = sqrt(values.size.toDouble()).roundToInt().coerceIn(4, 10)
        val width = ((high - low) / bins).takeIf { it > 0 } ?: 1.0
        List(bins) { bin ->
            val from = low + bin * width
            from.oneDecimal() to values.count { it >= from && (it < from + width || (bin == bins - 1 && it <= high)) }
        }
    }
    return lines(
        "Here is a histogram of your ${values.size} numbers. Each bar counts how many there are.",
        "Your ${values.size} numbers", "bars " + bars.joinToString { "\"${it.first}\" ${it.second}" },
    )
}

private fun lines(say: String, title: String, vararg drawing: String) = (listOf("say $say", "title $title") + drawing).joinToString("\n")

/** Close enough to a normal distribution with mean 0 and standard deviation 1. */
private fun Random.nextBell() = (0 until 12).sumOf { nextDouble() } - 6

private fun Double.oneDecimal(): String = ((this * 10).roundToInt() / 10.0).toString().removeSuffix(".0")

/** Whether [reply] holds enough numbers for "make me a bar chart" to mean those, rather than made-up ones. */
fun hasNumbers(reply: String?) = reply != null && number.findAll(reply).take(3).count() == 3

// ---- "Yes, go ahead" ----

private val goOn = pattern(
    """^(?:\W*(?:i(?:['’]m| am)(?: still)? waiting|(?:so )?where(?:['’]s| is)(?: it| that| the (?:image|picture|graph|chart|histogram|diagram|plot|drawing))?|i (?:can['’]?t|cannot|don['’]?t|still can['’]?t) see (?:it|anything|that|(?:a|the|any) (?:image|picture|graph|chart|histogram|diagram|plot|drawing))|""" +
        """(?:there(?:['’]s| is) )?nothing(?:['’]s)?(?: (?:there|here|happened|appeared|showed up|came up|is showing|showing|on (?:the|my) screen))?|""" +
        """(?:(?:jarvis|iris|plato|brahma),? )?you (?:(?:haven|didn|don|won)['’]?t|have not|did not|have|still haven['’]?t|never|said you (?:would|did|had|were going to)|promised to)(?: (?:actually|even|really|ever|still|not|just))* """ +
        """(?:show|showed|shown|showing|draw|drew|drawn|display|displayed|do|did|done|make|made|generate|generated|give|gave|given)(?: me| us)?(?: (?:it|this|that|one|anything|nothing|any (?:image|picture)s?|(?:a|the) (?:image|picture|graph|chart|histogram|diagram|plot|drawing)))?(?: yet| at all| though)?|""" +
        """(?:there(?:['’]s| is) )?(?:still )?no (?:image|picture|graph|chart|histogram|diagram|plot|drawing)(?: (?:there|here|yet|on (?:the|my) screen))?|(?:it|that)(?:['’]s| is) (?:still )?not (?:there|showing|here|working|on (?:the|my) screen)|hurry up|yes|yeah|yep|sure|ok(?:ay)?|please|actually|well|no|but|so|then|now|right|come on|saraswati|jarvis|and|just|properly|instead|again|for me|""" +
        """you can(?: actually)?(?: (?:draw|make|do|create|generate|show)(?: (?:images?|pictures?|graphs?|charts?|it|them|one|that|this))?)?|""" +
        """(?:please )?go (?:ahead|on|for it)|do (?:it|that|so|one)|try (?:again|it)|(?:$VERB)(?: me)? (?:it|one|that|this|the (?:image|picture|graph|chart|histogram|diagram|plot)))\b\W*)+$""",
)
private val wrongPicture = pattern(
    """^(?:no|nope|wrong|saraswati|jarvis|but|\W)*\b(?:that|this|it)(?:['’]s| is| was)?(?: (?:not|definitely not|still not)|n['’]t| isn['’]t| wasn['’]t) (?:how |what )?(?:(?:the|a|an|right|correct|actual|real) )*""" +
        """(?:graph|plot|curve|chart|picture|drawing|diagram|shape) (?:of|for) (.+?)[.!?]*$""",
)
private val aboutPictures = pattern("""\b(?:draw|drawing|shown?|showing|display(?:ed|ing)?|images?|pictures?|graphs?|charts?|histograms?|plots?|diagrams?|sketch|generate|visuals?|visuali[sz]e)\b""")

/**
 * The request that "yes, generate one now" agrees to: the last picture that the owner asked for, when the latest reply
 * talked about drawing one. "That is not the graph of arcsine x" asks for that graph again. Null when [request] says
 * anything more.
 *
 * @param chat Earlier requests and their replies, oldest first.
 */
fun agreedPicture(request: String, chat: List<Pair<String, String>>): String? {
    wrongPicture.find(request.trim())?.takeIf { chat.takeLast(3).any { pictureWish(it.first) == Wish.New } }?.let { return "plot ${it.groupValues[1]}" }
    if (!goOn.containsMatchIn(request.trim()) || !aboutPictures.containsMatchIn(chat.lastOrNull()?.second ?: return null)) return null
    return meant(chat)
}

/** The picture that [chat] is about, latest first: one that was asked for, one that was promised, or a shape that was spoken of. */
private fun meant(chat: List<Pair<String, String>>): String? {
    val latest = chat.takeLast(4).asReversed()
    return latest.map { it.first }.firstOrNull { pictureWish(it) == Wish.New } ?: latest.firstNotNullOfOrNull { promisedPicture(it.second) } ?: latest.firstNotNullOfOrNull { spokenOf(it.first) }
}

/** A shape or a fractal with a name of its own in [text], as a request to draw it. */
private fun spokenOf(text: String): String? {
    val name = FractalKind.of(text)?.names?.first() ?: Sculpture.of(text)?.names?.first() ?: return null
    return if (saidDeep.containsMatchIn(text)) "draw the $name in 3D" else "draw the $name"
}

private val promise = pattern(
    """(?:^|[.!:]\s+)(?:(?:sure|okay|ok|certainly|of course|absolutely|right|yes)[,.!]? )?(?:here(?:['’]s| is| are)|i(?:['’]ve| have) (?:drawn|plotted|made|created|generated|sketched)|i(?:['’]ll| will| am going to|['’]m going to) (?:draw|plot|sketch|generate|create)|i(?:['’]m| am) (?:drawing|plotting|generating|creating)) """ +
        """(?:you )?(?:(?:the|a|an|your|that|this|quick|simple) )*(?:(?:graph|plot|chart|drawing|picture|sketch|diagram|visuali[sz]ation|image|curve) (?:of|for|showing) )(.+?)(?:[.!?:](?:\s|$)|,? (?:for you|below|now|showing|with its|which)\b|$)""",
)

/** "Let me show you the Mandelbrot set now". [noPicture] leaves out "how it works" and "that I care". */
private val shows = pattern(
    """(?:\b(?:let me|i(?:['’]ll| will| am going to|['’]m going to))(?: (?:now|just|quickly|gladly|happily|then))* (?:show|display|draw|generate|create|present|render|visuali[sz]e|plot|sketch|bring up|put up)|""" +
        """\bi(?: am|['’]m)(?: (?:now|just))* (?:showing|displaying|drawing|generating|creating|presenting|rendering|visuali[sz]ing|plotting|sketching)|(?:^|[.!:,]\s+)here(?:['’]s| is| are)) """ +
        """(?:you )?(.+?)(?:[.!?:](?:\s|$)| (?:for you|below|on (?:the|your) screen|right now|now|here)\b|$)""",
)
private val noPicture = pattern("""^(?:how|why|what|when|where|who|that|you|some|more|an? (?:example|way|idea|summary)|the (?:way|steps?|idea|answer|basics|difference))\b""")
private val thisOne = pattern("""^(?:it|this|that|them|one|(?:the|a|an|your) (?:image|picture|graph|chart|diagram|plot|drawing|visuali[sz]ation)s?)(?: (?:and|to|in|with|as)\b.*)?$""")

/**
 * What a [reply] in words says that it has drawn or is about to draw, as a request. The model can't draw in an ordinary
 * reply, so the app has to keep its word. Null when it promises nothing.
 *
 * @param request What the reply answers, after [chat].
 */
fun promisedPicture(reply: String, request: String = "", chat: List<Pair<String, String>> = emptyList()): String? {
    promise.find(reply)?.groupValues?.get(1)?.trim(' ', '*', '"', ',')?.takeIf { it.length in 1..120 }?.let { return "draw the graph of $it".takeIf { _ -> exactPicture("plot $it") != null } ?: "draw $it" }
    val things = shows.findAll(reply).map { it.groupValues[1].trim(' ', '*', '"', ',') }.filter { it.length in 1..120 && !noPicture.containsMatchIn(it) }.toList()
    // Only what has a form of its own, or an answer to somebody who wants to see something. The rest is a way of speaking.
    things.firstNotNullOfOrNull { thing -> spokenOf(thing)?.takeIf { thing.split(' ').size <= 9 } }?.let { return it }
    val wanted = request.isNotEmpty() && (pictureWish(request) == Wish.New || goOn.containsMatchIn(request.trim()))
    if (!wanted || things.isEmpty()) return null
    return things.firstOrNull { !thisOne.matches(it) && aboutPictures.containsMatchIn(reply) }?.let { "draw $it" } ?: meant(chat + (request to ""))
}

// ---- What Jarvis says next to a picture ----

private val wantsWords = pattern("""\b(?:explain|explaining|explanation|describe|tell me|teach|talk|walk me through|how|why|what|which|meaning|means|work|works|understand|about)\b""")
private val declined = pattern("""\b(?:never|don['’]t|do not|no|without|only)\b[^.]*\b(?:explain|explaining|explanations?|describe|words|talk)""")
private val firstSentence = Regex("""^.*?[.!?](?=\s|$)""", RegexOption.DOT_MATCHES_ALL)

/** One short sentence, unless [request] asks for more. The owner wants the picture, not a description of it. */
fun String.forPicture(request: String): String =
    if (wantsWords.containsMatchIn(request) && !declined.containsMatchIn(request)) this else firstSentence.find(this)?.value ?: this
