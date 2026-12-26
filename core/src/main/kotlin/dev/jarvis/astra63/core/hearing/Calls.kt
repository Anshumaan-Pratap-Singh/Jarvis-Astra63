package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.chat.STARTS
import kotlin.math.log10
import kotlin.math.sqrt

/** Whom the owner can call by name. [Jarvis] is whoever is on the screen. */
enum class Callee(private vararg val spellings: String) {
    Iris("▁HE Y ▁I RI S", "▁HE Y ▁I R RI S", "▁HE Y ▁I R ISH", "▁HE Y ▁I RE US", "▁HI ▁I RI S"),
    Plato("▁HE Y ▁P LA T O", "▁HE Y ▁P LA T T O", "▁HE Y ▁P LA T TER", "▁HA Y ▁P LA T O", "▁HI ▁P LA T O"),

    // At home he is said nearly like "brum-ha", which English ears write down in many ways.
    Brahma(
        "▁HE Y ▁B RA H MA", "▁HE Y ▁B RA M MA", "▁HE Y ▁B RU M MA", "▁HE Y ▁B RU MA", "▁HE Y ▁B RO MA", "▁HE Y ▁B RU H MA",
        "▁HE Y ▁B RA M HA", "▁HE Y ▁B RU M ▁HA", "▁HE Y ▁B RO OM A", "▁HI ▁B RA H MA",
    ),
    Jarvis("▁HE Y ▁JA R VI S", "▁HI ▁JA R VI S");

    val call get() = "Hey $name"

    /** One line for each way to say the call, as the listener reads them. [own] are the ways that the owner says it. */
    internal fun lines(ease: CallEase, own: List<String>, usual: Boolean) =
        (if (usual) own + spellings else own).distinct().map { "$it :${ease.boost} #${ease.least} @$name" }
}

/** How easily Jarvis takes something for a call. [sure] is how sure the [CallJudge] must be. */
enum class CallEase(internal val boost: Float, internal val least: Float, private val sure: Float) {
    Strict(1f, 0.25f, 6f), Normal(1.6f, 0.15f, 4f), Easy(3f, 0.05f, 1f);

    /** Whom the [judge] takes the sound for, or null. */
    fun called(judge: FloatArray): Callee? = Callee.entries.maxBy { judge[it.ordinal] }.takeIf { judge[it.ordinal] > sure }
}

/**
 * All calls, one in each line, as the listener reads them from a file.
 *
 * @param own How the owner says them.
 * @param usual Whether the usual ways to say them are there too. The [CallJudge] knows those better.
 */
fun callWords(ease: CallEase, own: Map<Callee, List<String>>, usual: Boolean = true): String =
    Callee.entries.flatMap { it.lines(ease, own[it].orEmpty(), usual) }.distinctBy { it.substringBefore(" :") }.joinToString("") { "$it\n" }

/**
 * Leaves out each call with a piece that isn't in [tokens], the lines of the listener's own list, because one such piece
 * would end the whole app.
 */
fun knownCalls(words: String, tokens: Sequence<String>): String {
    val known = tokens.mapTo(HashSet()) { it.substringBeforeLast(' ') }
    return words.lineSequence().filter { line -> line.isNotBlank() && line.substringBefore(" :").split(' ').all(known::contains) }.joinToString("") { "$it\n" }
}

/**
 * How the owner said a call, in the pieces of words that the listener knows, ready for [callWords]. Null when it was too
 * short to tell from other words, or too long to be only a call. A piece that begins a word may come with a space in front.
 */
fun ownCall(pieces: List<String>): String? {
    val heard = pieces.filter { it.isNotBlank() }.map { it.replace(' ', '▁') }
    val letters = heard.sumOf { piece -> piece.count { it.isLetter() } }
    return if (heard.size in 4..10 && letters in 6..16) heard.joinToString(" ") else null
}

/**
 * How many seconds before now a call began, from the [times] in seconds of its pieces of words. The listener needs up to half
 * a second to be sure, and the first piece begins a little before its time.
 */
fun callLength(times: FloatArray): Float = 1f + if (times.isEmpty()) MOST_CALL else (times.last() - times.first()).coerceIn(0f, MOST_CALL)

private const val MOST_CALL = 2f

/** The same for a call that the [CallJudge] noticed. Of 216 calls, 99 in 100 had begun less than 1.7 s before it did. */
const val CALL_SECONDS = 1.8f

private const val GREETINGS = "hey|hay|hi|he|hei|hej|ay|eh|okay|ok|oh|a|हे|हेय|हाय|अरे|ए"

/** The call as the recognition may have written it down: a greeting, one word, and what a long "Brahma" can leave behind. */
private val GREETED = Regex("""^\W*(?:$GREETINGS)[\s,.!]+(?!(?:$STARTS)\b)[\p{L}\p{M}'’]+(?:[\s,]+(?:huh|her|ha|hah|ma|mah|hum|uh)\b)?""", RegexOption.IGNORE_CASE)
private val RUN_TOGETHER = Regex("""^\W*he?y?(?:br|pl|jar|iri|ari)\p{L}+""", RegexOption.IGNORE_CASE)
private val NAMED = Regex("""^\W*(?:iris|plato|platter|play-?to|brah?m+[aeo]?h?r?|br[ou]+m+[ae]?h?r?|jarvis|travis)\b(?=\s*(?:[,.!?]|$))""", RegexOption.IGNORE_CASE)

/**
 * What the owner said after the call, or null when nothing came after it. The sound begins with the call, so its words go
 * even when they were heard as something else, such as "Hey Platter".
 */
fun afterCall(heard: String): String? {
    val call = callIn(heard)?.second ?: (GREETED.find(heard) ?: RUN_TOGETHER.find(heard) ?: NAMED.find(heard))?.range ?: return heard.takeIf { Transcript.isMeaningful(it) }
    val rest = heard.substring(call.last + 1).trimStart(' ', ',', '.', '!', '?', '-', '…')
    return rest.replaceFirstChar(Char::uppercase).takeIf { Transcript.isMeaningful(it) }
}

private val ENOUGH = Regex(
    """^\W*(?:(?:no|okay|ok|great|good|alright|perfect),?\s+)?(?:never\s?mind|nothing|forget it|that['’]?s (?:all|it|enough)|that is all|(?:no,? )?(?:thanks|thank you|cheers)(?: a lot| very much| so much)?|stop(?: it| listening)?|go away|(?:good)?bye|good night|no|shush|be quiet)(?:,?\s+(?:thanks|thank you|then|now|mate|iris|plato|brahma|jarvis))*\W*$""",
    RegexOption.IGNORE_CASE,
)

/** Whether the owner, who called Jarvis, wants nothing more from him. */
fun endsCall(heard: String): Boolean = ENOUGH.matches(heard)

private const val GREETS = "hey|heya|hay|hei|hej|hi|he|ey|ay|hello|okay|ok|हे|हेय|हाय|अरे|हेलो|ओके"

/**
 * What recognisers wrote down when ten voices called them, slowly and quickly, in English and in Hindi. A greeting in front
 * makes even a word like "platter" a call.
 */
private val SOUNDS = mapOf(
    Callee.Iris to """(?:eye|ei|ai|[aei])[\s-]?r+(?:ie|[iey])?(?:sh?|ss|z)e?|आ[इय]रिस""",
    Callee.Plato to """pl(?:ay|ai|ei|a|e)(?:-?t+|[\s-]?d+)(?:oh?|ow|er|or|a|eau)|playo|bl(?:a|ai|ay)[td]o|pluto|plateau|प्लेटो|प्लाटो""",
    Callee.Brahma to """a?(?:[bgd]h?r(?:au|ou|ow|a+|o+|u+|e+|i)|pr[aeo])h?[\s-]?(?:nd)?m+[\s-]?(?:h?(?:a+h?|e+r?|o+r?|y|u+)r?)?(?:[\s,]+(?:huh|her|hah?|mah?|hum|uh)\b)?|r[au]h?ma+h?|ब्रह्मा|ब्रम्हा|ब्रह्म|ब्रामा""",
    Callee.Jarvis to """(?:j|ch|tr|dj)[aeo]r?a?[\s-]?v[iaeu]s+e?|जार्विस|जारविस""",
)
/** What can be left of a name when nothing comes after it. */
private val CUT_SHORT = mapOf(
    Callee.Iris to "ir[ai]|ris[kt]?|iren|eric", Callee.Plato to "play(?:ed|s)?|plo[wt]?|plate|blow|late", Callee.Brahma to "br[aou][hw]?|bram|bro[nck]+|branch|brandma?|b[ao]h?ma", Callee.Jarvis to "jar[tv]?|jarvi",
)
private val CALLS = SOUNDS.mapValues { (callee, sounds) ->
    Regex("""^\W*(?:(?:oh|and|but|so|um|uh)[\s,]+)?(?:$GREETS)[\s,.!-]+(?:$sounds|(?:${CUT_SHORT[callee]})(?=\W*$))(?![\p{L}\p{M}'’])""", RegexOption.IGNORE_CASE)
}

/** Said so quickly that the greeting and the name became one word. */
private val HURRIED = mapOf(
    Callee.Iris to """hey?[ae]?r{1,2}i(?:e?s|ss)|harris(?=\W*$)""", Callee.Plato to """h[ae]y?pl[ae]i?y?[td]o""",
    Callee.Brahma to """h?[aei]y?a?br(?:ah?|o|u|e)h?i?m+(?:[\s-]?h?(?:a+[hlwt]?|er?|o|y))""", Callee.Jarvis to """h[ae]y?j[ae]rvis""",
).mapValues { (_, sounds) -> Regex("""^\W*(?:$sounds)(?![\p{L}\p{M}'’])""", RegexOption.IGNORE_CASE) }

private const val ASKS = "what|what['’]s|why|how|can|could|will|would|please|tell|show|draw|set|start|stop|remind|remember|open|turn|do you|did you|are you|i|explain|give|say|make|play|let|change|become|look|listen|come|wake"

/** Without a greeting only the name itself will do, with nothing after it or something that asks for an answer. */
private val PLAIN = mapOf(Callee.Iris to "iris", Callee.Plato to "plato", Callee.Brahma to "brah?mh?a", Callee.Jarvis to "jarvis").mapValues { (_, name) ->
    Regex("""^\W*(?:$name)(?=\W*$|[,!?]\s+(?:$ASKS)\b)""", RegexOption.IGNORE_CASE)
}

private fun callIn(heard: String): Pair<Callee, IntRange>? =
    listOf(CALLS, HURRIED, PLAIN).firstNotNullOfOrNull { ways -> ways.firstNotNullOfOrNull { (callee, way) -> way.find(heard)?.let { callee to it.range } } }

/** Whom words that Jarvis heard while it was listening anyway are meant for, or null when they begin with no call. */
fun calledIn(heard: String): Callee? = callIn(heard)?.first

/** [heard] with the call in it written as it was meant, such as "Hey Plato" for "Hey platter". */
fun withCall(heard: String): String {
    val (callee, where) = callIn(heard) ?: return heard
    return callee.call + heard.substring(where.last + 1)
}

/**
 * Keeps the listener asleep while the room is quiet, which is most of the day, because hearing nothing costs nearly
 * nothing. It opens when something is clearly louder than the room has been, and gives what came just before as well, so
 * that no call loses its beginning.
 */
class SoundGate {
    private val before = ArrayDeque<FloatArray>()
    private var room = START_DB
    private var loud = 0
    private var left = 0

    /** Whether sound goes through now. */
    val open get() = left > 0

    /** Takes a window of [WINDOW_SAMPLES] and returns what to listen to now, which is nothing while it is quiet. */
    fun accept(window: FloatArray): List<FloatArray> {
        val level = decibels(window)
        // The room is as loud as its quietest moments. It may get louder, such as when a fan starts, but only slowly.
        room = if (level < room) room + (level - room) * 0.2f else minOf(level, room + RISE_DB)
        loud = if (level > room + ABOVE_DB && level > SILENCE_DB) loud + 1 else 0
        if (left > 0) {
            left = if (loud > 0) HOLD else left - 1
            return listOf(window)
        }
        before.addLast(window)
        while (before.size > BEFORE) before.removeFirst()
        if (loud < 2) return emptyList()
        left = HOLD
        return before.toList().also { before.clear() }
    }

    private companion object {
        const val START_DB = -60f
        const val ABOVE_DB = 6f

        /** For each window. In a minute it gets used to a noise that is 12 dB louder. */
        const val RISE_DB = 0.0064f

        /** About 640 ms. */
        const val BEFORE = 20

        /** About 1.3 s, longer than a pause in the middle of a call. */
        const val HOLD = 40
    }
}

private fun decibels(window: FloatArray): Float {
    var sum = 0.0
    for (value in window) sum += value * value
    return (20 * log10(sqrt(sum / window.size) + 1e-6)).toFloat()
}

/** Below this no phone can tell speech from its own noise. */
private const val SILENCE_DB = -72f

/** Cuts out the one short thing that somebody says after the microphone has opened, with a little of what is around it. */
class OneSaying {
    private val first = ArrayList<Float>()
    private val before = ArrayDeque<FloatArray>()
    private val all = ArrayList<FloatArray>()
    private var room = 0f
    private var loud = 0
    private var quiet = 0
    private var taken = 0

    /** What was said, or null when nobody spoke. */
    val said: FloatArray?
        get() = if (all.isEmpty()) null else FloatArray(all.sumOf { it.size }).also { whole ->
            var at = 0
            for (part in all) {
                part.copyInto(whole, at)
                at += part.size
            }
        }

    /** Takes a window of [WINDOW_SAMPLES], and says whether it needs another one. */
    fun accept(window: FloatArray): Boolean {
        taken++
        val level = decibels(window)
        if (first.size < SETTLES) {
            first += level
            // Not the very lowest, because some phones begin with silence that isn't there.
            room = first.sorted()[first.size / 2]
        } else room = minOf(room, level + 1)
        val speaks = level > maxOf(room + 8, SILENCE_DB)
        loud = if (speaks) loud + 1 else 0
        if (all.isEmpty()) {
            before.addLast(window)
            if (before.size > AROUND) before.removeFirst()
            if (first.size == SETTLES && loud >= 3) all += before
            return taken < WAITS
        }
        all += window
        quiet = if (speaks) 0 else quiet + 1
        return quiet < ENDS && all.size < LONGEST
    }

    // In windows of 32 ms.
    private companion object {
        const val SETTLES = 8
        const val AROUND = 10
        const val ENDS = 22
        const val LONGEST = 125
        const val WAITS = 220
    }
}

/** Whom Jarvis answers when he is called while the phone is locked. */
enum class WhenLocked {
    /** Anyone, but nothing that is private. */
    Careful,
    Everything,
    Nothing,
}

/** When Jarvis may listen for a call, apart from what else is going on. */
data class CallTimes(val onlyWhenHandy: Boolean, val charging: Boolean, val screenOn: Boolean) {
    val allow get() = !onlyWhenHandy || charging || screenOn
}
