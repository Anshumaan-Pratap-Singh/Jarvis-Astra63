package dev.jarvis.astra63.core.speaking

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
    /** Whatever he was told to keep up ends. */
    Rest(0.3f, "relax");

    val moves get() = this == Mouth || this == Kiss
}

/** One thing to do. With [keep] he goes on until he is told to stop. */
data class Move(val gesture: Gesture, val keep: Boolean = false)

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
    Gesture.Rest to "relax(?: your face)?|stop (?:smiling|frowning|grinning|staring|laughing|crying|that face|doing that|looking (?:at me|sad|angry|happy))|(?:go )?back to normal|(?:look|be|act) normal|(?:have|make) a (?:normal|straight|neutral) face|close (?:your|the) mouth|wake up|(?:open|you can open) $EYES again",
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

private val KEPT = listOf(
    Gesture.Smile to whole("smiling|grinning"), Gesture.Shut to whole("(?:$EYES )?(?:closed|shut)(?: $EYES)?"), Gesture.Wide to whole("$EYES (?:wide )?open|staring"),
    Gesture.Mouth to whole("your mouth open"), Gesture.Stern to whole("frowning|looking (?:angry|serious|stern)"), Gesture.Sad to whole("looking sad"),
    Gesture.Left to whole("looking left"), Gesture.Right to whole("looking right"), Gesture.Up to whole("looking up"), Gesture.Down to whole("looking down"), Gesture.AtYou to whole("looking at me"),
)

private val opening = Regex("^(?:(?:please|now|ok|okay|and|then|just|hey|so|right|alright|quickly|slowly|try to|can you|could you|will you|would you|can u|i want you to|i would like you to|i'd like you to|go on|go ahead and|let me see you|let's see you|show me how you) )+")
private val ending = Regex("(?: (?:please|now|again|for me|for us|then|quickly|slowly|properly|a bit|a little|once|one time|if you can|at the same time|a lot))+$")
private val counted = Regex(" (?:(twice|two times|2 times|a couple of times|a few times|three times|3 times|four times|4 times|five times|5 times))$")
private val lasting = Regex(" (?:for (?:a (?:while|bit|long time)|\\w+ (?:seconds|minutes?))|until i (?:say|tell you)(?: .*)?|and (?:hold|keep) it)$")
private val between = Regex("\\s*(?:,\\s*(?:and\\s+)?(?:then\\s+)?|\\.\\s+|;\\s*|\\band then\\b|\\bthen\\b|\\band\\b|\\bbefore you\\b)\\s*")

private fun plain(text: String) = text.lowercase().replace('’', '\'').replace(Regex("[!?\"“”]"), "").replace(Regex("\\s+"), " ").trim(' ', '.', ',')

/** What [request] asks a character's face to do, one after another, or null when it is about anything else. */
internal fun gesturesAsked(request: String): List<Move>? {
    val said = plain(request)
    if (said.length > 100) return null
    val moves = ArrayList<Move>()
    for (part in said.split(between)) {
        var words = part.replace(opening, "").replace(ending, "")
        if (words.isEmpty()) continue
        val keep = lasting.containsMatchIn(words)
        words = words.replace(lasting, "").replace(ending, "")
        val many = when (counted.find(words)?.groupValues?.get(1)?.substringBefore(' ')) { null -> 1; "twice", "two", "2" -> 2; "a" -> 3; "three", "3" -> 3; "four", "4" -> 4; else -> 5 }
        words = words.replace(counted, "").replace(ending, "")
        val kept = Regex("^(?:keep|stay) ").find(words)?.let { words.removePrefix(it.value) }
        val gesture = if (kept != null) KEPT.firstOrNull { it.second.matches(kept) }?.first else ORDERS.firstOrNull { it.second.matches(words) }?.first
        if (gesture == null) {
            val mixed = MIXED.firstOrNull { it.second.matches(words) } ?: return null
            repeat(many) { mixed.first.forEach { moves += Move(it) } }
            continue
        }
        repeat(many) { moves += Move(gesture, (keep || kept != null) && gesture.seconds > 1.9f) }
    }
    return moves.takeIf { it.isNotEmpty() && it.size <= 12 }
}

private val tongue = whole("(?:stick|poke|put) (?:out )?your tongue(?: out)?$AT|show me your tongue")
private val asksWhat = whole("what (?:can|could) (?:you do with )?your face(?: do)?|what (?:faces|expressions|gestures|face expressions|facial expressions) can you (?:do|make|pull)|what can you do with your (?:face|eyes?|head)|can you (?:move your face|make (?:faces|expressions)|control your (?:face|eyes?|own face|character|body))")

/** Iris is an eye, so some things only look like something on the others. */
private fun can(name: String, gesture: Gesture) = name != "Iris" || gesture != Gesture.Mouth && gesture != Gesture.Kiss && gesture != Gesture.Brows

/** What a character called [name] says and does when he is asked to move his face, or null. */
internal fun moved(request: String, name: String): Pair<String, List<Move>>? {
    val said = plain(request).replace(opening, "").replace(ending, "")
    val able = if (name == "Iris") "blink, wink, smile, look sad, cross or surprised, nod, shake my head and look around" else "blink, wink, smile, frown, look sad or surprised, raise my eyebrows, open my mouth, nod, shake my head and look around"
    if (tongue.matches(said)) return "I can’t stick my tongue out, but I can $able." to emptyList()
    if (asksWhat.matches(said) || asksWhat.matches(plain(request))) return "I can $able. Just say so, and join them up if you like, such as “blink twice and then smile”." to listOf(Move(Gesture.Smile))
    val moves = gesturesAsked(request) ?: return null
    val done = moves.filter { can(name, it.gesture) }
    if (done.isEmpty()) return "I’m an eye, so I haven’t got one of those. I can $able, though." to emptyList()
    val text = when {
        moves.any { it.keep } -> "Of course. Tell me when to stop."
        moves.last().gesture == Gesture.Rest -> "All right."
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
    if (faceWords.containsMatchIn(request)) "(Your face is on the screen. It moves when you write one of these in your reply, asterisks included: *blink* *wink* *smile* *frown* *look sad* *look surprised* *nod* *shake head* *look left* *look right*. Use one only if the owner wants it.)" else null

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
