package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.visual.digits

/**
 * What a character can do with his face when he is asked to.
 *
 * @property seconds How long it takes, or lasts.
 * @property words How a model writes it between asterisks.
 */
enum class Gesture(val seconds: Float, internal val words: String) {
    Blink(0.4f, "blink"), Wink(0.8f, "wink"), WinkOther(0.8f, "wink the other eye"),
    Smile(4f, "smile|grin|beam|laugh|chuckle|giggle"), Sad(4f, "look sad|sigh|pout|cry|frown sadly"), Surprised(3f, "look surprised|gasp"),
    Stern(4f, "frown|scowl|look stern|look angry|glare"), Curious(3f, "look curious"),
    Brows(1.8f, "raise eyebrow|raise eyebrows|raise an eyebrow|raise my eyebrows"),
    Nod(1.7f, "nod|nod head|bow|bow head"), Shake(1.8f, "shake head|shake my head"), Tilt(2.5f, "tilt head|tilt my head"),
    Left(2.2f, "look left"), Right(2.2f, "look right"), Up(2.2f, "look up"), Down(2.2f, "look down"), AtYou(2.2f, "look at you"),
    Shut(3f, "close eyes|close my eyes"), Wide(2.5f, "open eyes wide|widen eyes"),
    Mouth(2f, "open mouth"), Kiss(1.5f, "kiss|blow a kiss"),
    Dance(5f, "dance|dances|boogie"), Jump(2.6f, "jump|bounce|hop"), Spin(2.4f, "spin|spin around|twirl"),
    /** Whatever he was told to keep up ends. */
    Rest(0.3f, "relax");

    val moves get() = this == Mouth || this == Kiss

    /** It is over in a moment, so to go on with it he does it again and again. */
    val quick get() = this == Blink || this == Wink || this == WinkOther || this == Brows || this == Kiss || this == Dance || this == Jump || this == Spin
}

/** One thing to do, for as long as [seconds]. With [keep] he goes on until he is told to stop. */
data class Move(val gesture: Gesture, val keep: Boolean = false, val seconds: Float = gesture.seconds)

/** How long a face rests before it does the next thing. Between two blinks the eyes have to open. */
const val PAUSE = 0.22f

private fun whole(words: String) = Regex("^(?:$words)$")

private const val EYES = "(?:(?:your|both|both your|the) )?eyes?"
private const val HEAD = "(?:(?:your|the) )?head"
private const val FACE = "(?:be|look|act|seem|get|(?:make|pull|do|show me|put on|give me) (?:a|an|your)(?: \\w+)?)"
private const val AT = "(?: (?:at|for|to) (?:me|us|everyone|everybody|the camera|him|her|them))?"

/** The first that fits counts. */
private val ORDERS = listOf(
    Gesture.WinkOther to "wink$AT (?:with )?(?:your|the) (?:right|other)(?: eye)?$AT|close (?:your|the) right eye",
    Gesture.Wink to "(?:give me a |do a )?wink$AT(?: with (?:your|the|one) (?:left )?eye)?|close (?:one|your left|the left) eye|close one of your eyes",
    Gesture.Blink to "(?:do a )?blink(?: $EYES)?$AT",
    Gesture.Wide to "(?:open|widen) $EYES(?: up)?(?: (?:wide|wider|really wide))?|wide eyes|make $EYES (?:wide|wider|big|bigger)|stare$AT",
    Gesture.Shut to "(?:close|shut) $EYES|go to sleep|sleep",
    Gesture.Smile to "(?:give me a |give us a |show me a |show me your |do a |crack a )?(?:big |little |nice )?(?:smile|grin|laugh|chuckle|giggle)$AT|cheer up|$FACE (?:happy|cheerful|pleased|joyful|smiley|glad)(?: face| expression)?$AT",
    Gesture.Sad to "cry|pout|sulk|$FACE (?:sad|unhappy|upset|gloomy|miserable|sorry)(?: face| expression)?$AT",
    Gesture.Surprised to "gasp|$FACE (?:surprised|shocked|amazed|astonished|scared|frightened|startled)(?: face| expression)?$AT",
    Gesture.Stern to "(?:give me a )?(?:frown|scowl|glare)$AT|$FACE (?:angry|stern|serious|cross|mad|grumpy|annoyed|fierce|furious)(?: face| expression)?$AT",
    Gesture.Curious to "$FACE (?:curious|interested|confused|puzzled)(?: face| expression)?$AT",
    Gesture.Brows to "(?:raise|lift|wiggle|move)(?: up)? (?:your |an |one |both |the )?(?:eye ?)?brows?",
    Gesture.Shake to "shake $HEAD|say no with $HEAD",
    Gesture.Tilt to "tilt $HEAD(?: to (?:the|one) (?:side|left|right))?",
    Gesture.Nod to "(?:give me a )?nod(?: $HEAD)?$AT|bow(?: $HEAD)?$AT",
    Gesture.Left to "(?:look|turn|glance|face)(?: (?:to|over)(?: to)?)?(?: the| your| my)? left|(?:turn|move) $HEAD (?:to the )?left",
    Gesture.Right to "(?:look|turn|glance|face)(?: (?:to|over)(?: to)?)?(?: the| your| my)? right|(?:turn|move) $HEAD (?:to the )?right",
    Gesture.Up to "(?:look|glance) (?:up|upwards?|at the (?:sky|ceiling))",
    Gesture.Down to "(?:look|glance) (?:down|downwards?|at the (?:floor|ground))",
    Gesture.AtYou to "look (?:straight )?(?:at (?:me|us|the camera)|ahead|forwards?|straight)|face me",
    Gesture.Mouth to "open (?:your|the) mouth(?: (?:wide|wider|up))?|yawn|say a+h+",
    Gesture.Kiss to "(?:blow|give) (?:me |us )?(?:a )?kiss(?: to me)?|kiss me|pucker up|purse your lips|do a kiss(?:y face)?",
    Gesture.Dance to "(?:do (?:a|your|some) |give me a )?(?:little |happy |silly )?(?:dance|dancing|boogie)(?: around| moves?)?$AT|boogie|bust a move|show me your (?:dance )?moves",
    Gesture.Jump to "(?:do a )?(?:jump|hop|bounce)(?: (?:up and down|around|up|for joy))?$AT",
    Gesture.Spin to "(?:do a )?(?:spin|twirl)(?: (?:a)?round)?$AT|turn (?:a)?round|turn yourself (?:a)?round|roll over|do a (?:flip|roll)",
    Gesture.Rest to "relax(?: your face)?|stop|stop (?:smiling|frowning|grinning|staring|laughing|crying|blinking|winking|nodding|dancing|jumping|hopping|bouncing|spinning|twirling|shaking $HEAD|wiggling your eyebrows|moving|it|that|now|that face|doing (?:it|that|this)|looking (?:at me|sad|angry|happy))|(?:you can|you may) (?:stop|rest|relax)|that's enough|enough|(?:go )?back to normal|(?:look|be|act) normal|(?:have|make) a (?:normal|straight|neutral) face|close (?:your|the) mouth|wake up|(?:open|you can open) $EYES again",
).map { (gesture, words) -> gesture to whole(words) }

/** Without "be", because "be funny" asks for a joke. */
private const val SHOWN = "(?:look|act|seem|(?:make|pull|do|show me|put on|give me) (?:a|an|your)(?: \\w+)?)"

/** Feelings that take more than one move to show. */
private val MIXED = listOf(
    listOf(Gesture.Stern, Gesture.Shake) to "disgusted|grossed out|sick|revolted|disapproving",
    listOf(Gesture.Sad, Gesture.Shake) to "disappointed|heartbroken|let down",
    listOf(Gesture.Down, Gesture.Sad) to "ashamed|guilty|lonely|hurt",
    listOf(Gesture.Down, Gesture.Smile) to "shy|embarrassed|bashful|innocent",
    listOf(Gesture.Sad, Gesture.Left, Gesture.Right) to "nervous|worried|anxious|afraid|paranoid",
    listOf(Gesture.Stern, Gesture.Left, Gesture.Right) to "suspicious|sneaky|sly",
    listOf(Gesture.Shut, Gesture.Down) to "tired|sleepy|bored|exhausted",
    listOf(Gesture.Shut, Gesture.Smile) to "calm|peaceful|relaxed|content|blissful",
    listOf(Gesture.Up, Gesture.Tilt) to "thoughtful|wise|pensive|unsure|doubtful|sceptical|skeptical",
    listOf(Gesture.Wink, Gesture.Smile) to "cheeky|flirty|playful|cute|mischievous",
    listOf(Gesture.Wide, Gesture.Smile) to "excited|thrilled|proud|smug|loving|grateful",
    listOf(Gesture.Stern, Gesture.Brows, Gesture.Smile) to "evil|wicked|villainous|sinister|scary|creepy",
    listOf(Gesture.Tilt, Gesture.Wide, Gesture.Wink) to "silly|funny|goofy|crazy|weird|stupid",
).map { (gestures, feelings) -> gestures to whole("$SHOWN (?:$feelings)(?: face| expression)?$AT") }

/** What comes after "keep" and "start". */
private val KEPT = listOf(
    Gesture.Smile to whole("smiling|grinning"), Gesture.Shut to whole("(?:$EYES )?(?:closed|shut)(?: $EYES)?"), Gesture.Wide to whole("$EYES (?:wide )?open|staring"),
    Gesture.Mouth to whole("your mouth open"), Gesture.Stern to whole("frowning|looking (?:angry|serious|stern)"), Gesture.Sad to whole("looking sad"),
    Gesture.Left to whole("looking left"), Gesture.Right to whole("looking right"), Gesture.Up to whole("looking up"), Gesture.Down to whole("looking down"), Gesture.AtYou to whole("looking at me"),
    Gesture.Blink to whole("blinking(?: $EYES)?$AT"), Gesture.Wink to whole("winking$AT"), Gesture.Nod to whole("nodding(?: $HEAD)?$AT"), Gesture.Shake to whole("shaking $HEAD"),
    Gesture.Dance to whole("dancing(?: around)?$AT"), Gesture.Jump to whole("(?:jumping|hopping|bouncing)(?: up and down| around)?$AT"), Gesture.Spin to whole("(?:spinning|twirling)(?: round| around)?$AT"),
    Gesture.Brows to whole("(?:raising|lifting|wiggling|moving) (?:your |the )?(?:eye ?)?brows"),
)

private val opening = Regex(
    "^(?:(?:please|now|ok|okay|and|then|just|hey|hi|hello|so|no|yes|well|right|alright|quickly|slowly|try to|try|can you|could you|will you|would you|can u|i want you to|i would like you to|i'd like you to|" +
        "i said|i asked you to|i told you to|go on|go ahead and|let me see you|let's see you|show me how you|saraswati|jarvis|iris|plato|brahma) )+",
)
private val ending = Regex("(?: (?:please|now|again|for me|for us|then|quickly|slowly|fast|really fast|rapidly|properly|a bit|a little|once|one time|if you can|at the same time|a lot|in a row|on the trot|straight|back to back|without stopping|saraswati|jarvis|iris|plato|brahma))+$")

/** What is left of a part that only makes the request polite, as in "Hey, blink, please". */
private val polite = whole("please|now|ok|okay|hey|hi|hello|so|no|yes|well|right|alright|thanks|thank you|go on|come on|again|for me|saraswati|jarvis|iris|plato|brahma")
private val between = Regex("\\s*(?:,\\s*(?:and\\s+)?(?:then\\s+)?|\\.\\s+|;\\s*|\\band then\\b|\\bthen\\b|\\band\\b|\\bbefore you\\b)\\s*")

private val untilTold = Regex(" (?:for (?:a (?:while|bit|long time)|ever)|forever|until i (?:say|tell you)(?: .*)?|and (?:hold|keep) it|non ?-?stop|continuously|constantly)$")
private val lasting = Regex("^(.+?) for (.+) (seconds?|secs?|minutes?|mins?)$")
private val times = Regex("^(.+?) ?(?:times?|x)$")
private val more = Regex("(?: (?:for|like|about|around|exactly|at least|another|maybe|up to|some))+$")

/** "Ten blinks" and "give me five nods". */
private val several = Regex("^(?:(?:do|give me|show me|i want|let's have|let me see) )?(.+) (blinks|winks|nods|smiles|kisses|head shakes)$")
private val single = mapOf("blinks" to "blink", "winks" to "wink", "nods" to "nod", "smiles" to "smile", "kisses" to "kiss me", "head shakes" to "shake your head")
private val amounts = mapOf(
    "a" to 1, "an" to 1, "a couple" to 2, "a couple of" to 2, "a few" to 3, "some" to 3, "several" to 5, "half a dozen" to 6, "a dozen" to 12, "a hundred" to 100, "a thousand" to 1000, "many" to 10, "lots of" to 10, "loads of" to 10,
    "half a" to 0, "tent" to 10, "tan" to 10, "to" to 2, "too" to 2, "free" to 3, "for" to 4,
)

/** The number that [words] end with, and what comes before it. */
private fun numbered(words: String): Pair<String, Int>? {
    val all = words.split(' ', '-').filter { it.isNotEmpty() }
    // The longest that is a number: "twenty five" and not "five".
    for (size in minOf(all.size, 5) downTo 1) {
        val said = all.takeLast(size)
        val number = amounts[said.joinToString(" ")] ?: digits(said).singleOrNull()?.toIntOrNull() ?: continue
        return all.dropLast(size).joinToString(" ").let { " $it".replace(more, "").trim() } to number
    }
    return null
}

/** How often or how long he should do something, taken off the end of [words]. */
private class Amount(val words: String, val times: Int? = null, val seconds: Int? = null, val untilTold: Boolean = false)

private fun amountIn(words: String): Amount {
    untilTold.find(words)?.let { return Amount(words.substring(0, it.range.first), untilTold = true) }
    for ((word, number) in listOf(" twice" to 2, " thrice" to 3)) if (words.endsWith(word)) return Amount(words.removeSuffix(word), times = number)
    several.matchEntire(words)?.destructured?.let { (many, what) -> numbered(many)?.takeIf { it.first.isEmpty() }?.let { return Amount(single.getValue(what), times = it.second) } }
    lasting.matchEntire(words)?.destructured?.let { (what, long, unit) ->
        val number = numbered(long)?.takeIf { it.first.isEmpty() }?.second
        if (number != null) return Amount(what, seconds = (if (unit[0] == 'm') if (number == 0) 30 else number * 60 else number).coerceAtLeast(1))
    }
    times.matchEntire(words)?.let { numbered(it.groupValues[1])?.let { (what, number) -> return Amount(what, times = number.coerceAtLeast(1)) } }
    return Amount(words)
}

private fun plain(text: String) = text.lowercase().replace('’', '\'').replace(Regex("[!?\"“”]"), "").replace(Regex("\\s+"), " ").trim(' ', '.', ',')

/** One order never lasts longer than this, unless he is told to go on until he is stopped. */
private const val LONGEST_S = 60f
private const val MOST = 40

/**
 * What a face was asked to do.
 *
 * @property often How often in a row he does the only thing that he was asked for.
 * @property shortened It was too much, so there is less of it.
 */
internal class Performance(val moves: List<Move>, val often: Int, val shortened: Boolean)

/** What [request] asks a character's face to do, one after another, or null when it is about anything else. */
internal fun gesturesAsked(request: String): List<Move>? = performanceAsked(request)?.moves

internal fun performanceAsked(request: String): Performance? {
    val said = plain(request)
    if (said.length > 120) return null
    val moves = ArrayList<Move>()
    var orders = 0
    var often = 1
    var shortened = false
    for (part in said.split(between)) {
        var words = part.replace(opening, "").replace(ending, "")
        if (words.isEmpty() || polite.matches(words)) continue
        val amount = amountIn(words)
        words = amount.words.replace(ending, "")
        val kept = Regex("^(?:keep|stay|start|begin)(?: on)? ").find(words)?.let { words.removePrefix(it.value) }
        val gesture = KEPT.firstOrNull { it.second.matches(kept ?: words) && (kept != null || words.contains("ing")) }?.first ?: if (kept != null) null else ORDERS.firstOrNull { it.second.matches(words) }?.first
        val once = if (gesture != null) listOf(Move(gesture)) else MIXED.firstOrNull { it.second.matches(words) }?.first?.map { Move(it) } ?: return null
        orders++
        val one = once.sumOf { (it.seconds + PAUSE).toDouble() }.toFloat()
        // As often as fits into a minute.
        val most = (LONGEST_S / one).toInt().coerceIn(1, MOST)
        val seconds = amount.seconds?.coerceAtMost(LONGEST_S.toInt() * 2)
        if (gesture != null && (amount.untilTold || kept != null && amount.times == null && seconds == null)) moves += Move(gesture, keep = true)
        else if (gesture != null && seconds != null && !gesture.quick) moves += Move(gesture, seconds = seconds.toFloat())
        else {
            val wanted = amount.times ?: seconds?.let { (it / one).toInt().coerceAtLeast(1) } ?: 1
            often = minOf(wanted, most)
            repeat(often) { moves += once }
            if (wanted > most) shortened = true
        }
        if (seconds != null && seconds < amount.seconds) shortened = true
    }
    if (orders == 0 || orders > 12) return null
    return Performance(moves, if (orders == 1) often else 1, shortened)
}

private val tongue = whole("(?:stick|poke|put) (?:out )?your tongue(?: out)?$AT|show me your tongue")
private val asksWhat = whole("what (?:can|could) (?:you do with )?your face(?: do)?|what (?:faces|expressions|gestures|face expressions|facial expressions) can you (?:do|make|pull)|what can you do with your (?:face|eyes?|head)|can you (?:move your face|make (?:faces|expressions)|control your (?:face|eyes?|own face|character|body))")

/** Some things only look like something on a face. */
private fun can(ball: Boolean, gesture: Gesture) = !ball || gesture != Gesture.Mouth && gesture != Gesture.Kiss && gesture != Gesture.Brows

private val COUNTED = "No One Two Three Four Five Six Seven Eight Nine Ten Eleven Twelve".split(' ')
private val NOUNS = mapOf(Gesture.Blink to "blinks", Gesture.Wink to "winks", Gesture.WinkOther to "winks", Gesture.Nod to "nods", Gesture.Smile to "smiles", Gesture.Kiss to "kisses")

private val sameAgain = whole("(?:(?:do|try) )?(?:it |that |this )?(?:again|once more|one more time|another time)|more|repeat(?: it| that)?|and again|keep going|i didn't see (?:it|that|anything)|you didn't(?: do (?:it|that))?")

private fun asksAgain(request: String) = sameAgain.matches(plain(request).replace(opening, "").replace(Regex(" (?:please|now|for me)$"), ""))

/** The order that "do it again" repeats, when the last thing [before] that the owner asked for was one for his face. Otherwise [request] itself. */
internal fun repeated(request: String, before: List<String>): String =
    if (!asksAgain(request)) request else before.lastOrNull { !asksAgain(it) }?.takeIf { gesturesAsked(it) != null } ?: request

/** What a character says and does when he is asked to move, or null. A [ball] has less to move. */
internal fun moved(request: String, ball: Boolean = false): Pair<String, List<Move>>? {
    val said = plain(request).replace(opening, "").replace(ending, "")
    val able = if (ball) "nod, wink, dance, jump, spin, look happy, sad, cross or surprised, and look around" else "blink, wink, smile, frown, look sad or surprised, raise my eyebrows, open my mouth, nod, shake my head and look around"
    if (tongue.matches(said)) return "I can’t stick my tongue out, but I can $able." to emptyList()
    if (asksWhat.matches(said) || asksWhat.matches(plain(request))) return "I can $able. Just say so, and join them up if you like, such as “blink twice and then smile”." to listOf(Move(Gesture.Smile))
    val asked = performanceAsked(request) ?: return null
    val moves = asked.moves
    val done = moves.filter { can(ball, it.gesture) }
    if (done.isEmpty()) return "I’m a ball of dots, so I haven’t got one of those. I can $able, though." to emptyList()
    val text = when {
        moves.any { it.keep } -> "Of course. Tell me when to stop."
        moves.last().gesture == Gesture.Rest -> "All right."
        asked.shortened -> if (asked.often > 1) "That’s a lot, so I’ll do ${asked.often} and then have a rest." else "I’ll do it for as long as I can, and then I need a rest."
        asked.often > 2 -> "${COUNTED.getOrNull(asked.often) ?: asked.often} ${NOUNS[moves[0].gesture]?.takeIf { moves.size == asked.often } ?: "times"}, coming up."
        moves.size > 1 -> "Here you go."
        else -> when (moves[0].gesture) {
            Gesture.Smile -> "There’s a smile for you."
            Gesture.Wink, Gesture.WinkOther -> "Just for you."
            Gesture.Kiss -> "Here’s one."
            Gesture.AtYou -> "I’m looking at you."
            else -> "Like this."
        }
    }
    return text to done
}

private val faceWords = Regex("\\b(?:smil(?:e|ing)|blink|wink|nod|frown|grin|laugh|(?:your|the) (?:eyes?|face|mouth|head|eyebrows?)|(?:facial )?expressions?|(?:look|act|seem) (?:\\w+ly )?(?:happy|sad|angry|surprised|scared|serious|disgusted|confused|bored|tired|proud|shy|evil|cheeky|silly|worried|excited|curious)|emotions?|react(?:ion)?)\\b", RegexOption.IGNORE_CASE)

/** Told to the model only when the owner speaks of his face. A small one would otherwise pull a face in every reply. */
internal fun faceNote(request: String) =
    if (faceWords.containsMatchIn(request)) "(You are on the screen. You move when you write one of these in your reply, asterisks included: *nod* *shake head* *wink* *smile* *frown* *look sad* *look surprised* *dance* *spin* *look left* *look right*. Use one only if the owner wants it.)" else null

/**
 * Takes what a model writes between asterisks about its own face, such as "*smiles*", out of a reply. [show] gets the
 * rest and [act] the moves, in the order in which they were written.
 */
internal class StageDirections(private val show: (String) -> Unit, private val act: (Move) -> Unit) {
    private val held = StringBuilder()
    private var gap = true

    fun add(text: String) {
        val out = StringBuilder()
        fun give(piece: CharSequence) {
            for (c in piece) {
                if (gap && c == ' ') { gap = false; continue }
                gap = false
                out.append(c)
            }
        }
        for (c in text) {
            if (held.isEmpty()) {
                if (c == '*') held.append(c) else give(c.toString())
                continue
            }
            held.append(c)
            if (c == '*') {
                val move = directed(held.substring(1, held.length - 1))
                if (move != null) {
                    if (out.isNotEmpty()) show(out.toString())
                    val open = out.isEmpty() && first || out.isNotEmpty() && out.last().isWhitespace()
                    out.clear()
                    act(move)
                    gap = open
                    held.clear()
                } else if (held.length == 2) { give(held); held.clear() }
                else { val piece = held.substring(0, held.length - 1); held.clear(); held.append('*'); give(piece) }
            } else if (c == '\n' || held.length > 40) { give(held); held.clear() }
        }
        if (out.isNotEmpty()) { first = false; show(out.toString()) }
    }

    private var first = true

    fun finish() {
        if (held.isNotEmpty()) show(held.toString())
        held.clear()
    }
}

private val DIRECTIONS = Gesture.entries.flatMap { gesture -> gesture.words.split('|').map { it.split(' ') to gesture } }
private val fillers = setOf("softly", "gently", "warmly", "slightly", "slowly", "sadly", "and", "his", "her", "my", "the", "a", "an", "kindly", "wisely", "brightly", "at", "you", "back", "with", "eye", "both")

private fun stem(word: String) = when {
    word in setOf("eyes", "eyebrows", "kiss", "this", "his") -> word
    word == "raises" || word == "raising" -> "raise"; word == "closes" || word == "closing" -> "close"
    word == "winking" -> "wink"; word == "gazes" -> "look"; word == "shaking" -> "shake"; word == "smiling" -> "smile"; word == "nodding" || word == "nods" -> "nod"
    word.endsWith("ing") && word.length > 5 -> word.dropLast(3)
    word.endsWith("s") -> word.dropLast(1)
    else -> word
}

/** The gesture that "smiles warmly" or "nodding" stands for. */
private fun directed(words: String): Move? {
    val said = words.lowercase().trim('.', ' ', '!').split(Regex("\\s+")).map(::stem)
    if (said.isEmpty() || said.size > 6) return null
    val (found, gesture) = DIRECTIONS.filter { (needed, _) -> said.take(needed.size) == needed || needed.filter { it !in fillers }.let { core -> said.filter { it !in fillers }.let { rest -> rest.isNotEmpty() && rest == core } } }.maxByOrNull { it.first.size } ?: return null
    return Move(gesture).takeIf { said.all { it in fillers || it in found } }
}
