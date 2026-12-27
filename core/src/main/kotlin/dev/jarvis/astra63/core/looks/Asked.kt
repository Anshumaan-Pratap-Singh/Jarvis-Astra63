package dev.jarvis.astra63.core.looks

import dev.jarvis.astra63.core.visual.asked

// Finds out how the owner wants a character to look. Every word of the request must be understood. What isn't goes to
// the language model instead, so nothing that was asked for is silently left out.

/** One thing that changes about how he looks. [said] is the owner's own word for it. */
internal sealed interface Change {
    /** Without a [dye] it gets its old colour back. */
    data class Dyed(val part: Part, val dye: Dye?, val said: String = "") : Change
    data class PutOn(val wear: Wear, val said: String = "") : Change

    /** Takes off [garment], or everything. */
    data class TakeOff(val garment: Garment?) : Change
    data class Lose(val part: Part) : Change
    data class Resize(val of: Size, val by: Float) : Change
    data class Flip(val on: Boolean) : Change

    /** He takes on somebody's head. */
    data class TakeFace(val face: Face) : Change

    /** The head that he took on gets the colours of life. */
    data object Natural : Change
    data class Turning(val on: Boolean) : Change

    /** He dresses up as [name], who may be a real [person]. [lines] say what that takes. */
    data class Costume(val name: String, val lines: String, val person: Boolean = false) : Change

    /** How he always looked. */
    data object Back : Change

    /** How he looked before the last change. */
    data object Undo : Change
}

private fun phrases(vararg lines: Pair<Any, String>) = lines.flatMap { (what, words) -> words.split('|').map { it.split(' ') to what } }

private val PARTS = phrases(
    Part.All to "dots|dot|particles|particle|points|body|whole body|self|yourself|head|fibres|fibers|fibre|strands|everything|all of you|all over|whole face|entire body|entire self|entire face",
    Part.Skin to "skin|face|complexion|cheeks|skin tone", Part.Eyes to "eyes|eye|irises|pupils|pupil|eyeballs|eye colour", Part.Lips to "lips|mouth|lip|lipstick|lip gloss", Part.Teeth to "teeth|tooth",
    Part.Hair to "hair|hairs|hairdo|hair colour", Part.Beard to "beard|facial hair|beards", Part.Moustache to "moustache|mustache|tache", Part.Brows to "eyebrows|eyebrow|brows", Part.Crown to "crown|mukut", Part.Gems to "jewels|jewel|gems|gemstones|jewellery",
    Part.Halo to "halo|aura|floating dots|dots around you|surroundings|halo around you", Part.Room to "background|backdrop|room|wall|sky behind you|screen|backgrounds|behind you|theme|app",
)

private val PATTERNS = phrases(
    Pattern.Stripes to "stripes|striped|stripy|stripey|stripe|vertical stripes|pinstripes", Pattern.Bars to "horizontal stripes|bands|banded|bars|layers|hoops|horizontal bands", Pattern.Spots to "spots|spotted|spotty|polka dots|polka dot|polka dotted|dotted|patches|patchy|freckles",
    Pattern.Down to "gradient|fading|fade|fades|ombre|blend|blending|faded", Pattern.Across to "sideways gradient|left to right|horizontal gradient", Pattern.Rings to "rings|ringed|circles|bullseye|swirl|swirly|swirls|spiral|target",
    Pattern.Halves to "half|halves|split|one half|other half|the other half", Pattern.Mixed to "mix|mixed|mixture|random|speckled|sprinkled|glitter|sparkly|sparkling|glittery|confetti|marbled",
)

/** What glows without a colour of its own. */
private const val GLOW = 0xC4F4FF

private class Amount(val by: Float, val shine: Boolean = false, val clear: Boolean = false)
private val AMOUNTS = phrases(
    Amount(1.35f) to "bigger|larger|big|large|fatter dots|thicker|enlarge|grow|grown|chunkier|bold|bolder", Amount(1.9f) to "huge|giant|enormous|massive|gigantic|double|twice as big|twice as large|much bigger|a lot bigger|way bigger|much larger|humongous",
    Amount(0.74f) to "smaller|small|little|finer|fine|shrink|shrunk|reduce|less big|thinner dots", Amount(0.5f) to "tiny|minuscule|teeny|much smaller|way smaller|a lot smaller|half the size|half as big|microscopic|mini",
    Amount(1.35f, shine = true) to "brighter|bright|glow|glowing|shine|shiny|shinier|lighter|luminous|radiant|light up|glowier", Amount(1.6f, shine = true) to "much brighter|way brighter|a lot brighter", Amount(0.7f, shine = true) to "darker|dimmer|dim|duller|less bright|darken",
    Amount(0.34f, clear = true) to "transparent|see through|see-through|translucent|invisible|ghostly|faint|fainter", Amount(1f, clear = true) to "solid|opaque|visible|not transparent",
)
private val SHAPES = phrases(
    (Size.Tall to 1.2f) to "taller|longer|stretched|stretchy|tall", (Size.Tall to 0.8f) to "shorter|squashed|short|squashy", (Size.Wide to 1.25f) to "wider|fatter|fat|wide|chubby|chubbier|rounder|broader|plump", (Size.Wide to 0.8f) to "thinner|slimmer|skinny|skinnier|narrower|thin|slim|leaner",
)
private val FEATURES = phrases(Size.Nose to "nose|nostrils", Size.Ears to "ears|ear")

private val GARMENT_WORDS by lazy { GARMENTS.flatMap { garment -> garment.names.map { it.replace("'", "").split(' ') to garment } } }

private val FILLERS = ("a|an|the|your|you|to|into|in|with|of|and|be|have|having|it|its|some|now|please|just|all|completely|entirely|totally|fully|colour|color|colours|colors|coloured|colored|colouring|look|looking|looks|style|styled|shade|i|want|would|like|see|should|could|can|" +
    "let|me|us|your own|on|wearing|wear|wears|put|try|get|got|give|make|making|made|turn|turned|change|changed|go|become|paint|painted|dye|dyed|tint|set|switch|add|so|that|is|are|really|very|nice|good|cool|bit|slightly|more|as|pair|pairs|little bit|for|instead|again|entire|whole|" +
    "covered|in the dark|being|use|using|do|show|new|different|real|proper|same|also|too|then|both|at|up|own|fancy|stylish|from|cover|colourful look|out|by|over|this|time|how|about|maybe|have on|then|appear|yourself|self").split('|').map { it.split(' ') }

private val NAMES = Regex("\\b(iris|plato|brahma|bramha|brahmaa|jarvis)\\b(?:['’]s)?")
private val BEGINS = Regex("^(?:(?:and|also|then|now|so|ok|okay|but|actually|hey|please|no|yes|yeah|well|right|alright|oh|um|uh|just|quickly|jarvis|iris|plato|brahma|go ahead and|try to|i want you to|i'd like you to|i would like you to|i'd love you to|can you|could you|will you|would you|can u|why don't you|you should|you need to|you have to|you can|let's|let us|i want to see you|i'd like to see you|let me see you|show me you|how about you|i want your|i'd like your)[, ]+)+")
private val ENDS = Regex("(?:[, ]+(?:please|now|for me|thanks|thank you|instead|right now|for once|for today|today|again|permanently|forever|from now on|will you|would you|ok|okay|if you can|if possible|immediately|quickly|then|jarvis|iris|plato|brahma))+$")

/** How a request begins. Anything else, such as "do you like purple", only speaks of it. */
private val REQUEST = Regex(
    "^(?:go|turn|be|become|wear|put|take|try|dress|grow|shave|look|get|lose|remove|ditch|delete|drop|cut|trim|clear|glow|shine|keep|stop|start|flash|cycle|shrink|add|give|have|make|change|paint|dye|tint|colour|set|switch|cover|show|use|fade|blend|enlarge|stretch|squash|darken|lighten|light|brighten|decorate|transform|" +
        "(?:bigger|smaller|larger|brighter|darker|\\w+) dots$|no more|in|can your|could your|your (?!.*\\b(?:is|are|was|were|looks?)\\b).*)\\b",
)

/** What says that he is meant, or something that only he has. */
private val HIM = Regex("\\b(?:your|yourself|you|u|dots|fibres|fibers|background|backdrop)\\b")
private val INTRANSITIVE = Regex("^(?:go|turn|be|become|wear|put on|put .* on$|take off|take .* off$|take off|try on|try .* on$|dress|grow|shave|look|get rid of|lose|remove|glow|shine|keep|stop|start|flash|cycle|shrink|get|add|give|have|fade|switch to)\\b")

/** "But keep your face working" asks for nothing new. */
private val KEEP = Regex("(?:,? ?(?:but|and|while|whilst))? ?(?:still )?\\b(?:keep(?:ing)?|leave|leaving|make sure|don't (?:change|touch|lose)|do not (?:change|touch|lose)|without (?:changing|losing)|as long as|preserv(?:e|ing))\\b(?! (?:changing|switching)) .*$")
private val OFF = Regex("^(?:take off|take|remove|lose|get rid of|ditch|drop|stop wearing|no more|without|throw away|put away|delete|shave off|shave|trim off|cut off|clear)\\b(.*?)(?:\\s+off|\\s+away)?$")
private val WARDROBE = setOf("everything", "it", "that", "them", "all", "clothes", "outfit", "costume", "accessories", "your clothes", "disguise", "all of it", "everything you are wearing", "what you are wearing", "all that")
private val CLOTHES = setOf(listOf("hat"), listOf("glasses"), listOf("mask"), listOf("helmet"), listOf("cap"), listOf("wig"), listOf("hair"), listOf("headgear"))

private const val FACE = "face|head|likeness|portrait|appearance|looks?|image|features"
private val FACE_OF = Regex("^(?:the |a |an )?(?:$FACE) of (.+)$|^(.+?)(?:'s|s')? (?:$FACE)$")

/** Whom he should look like, when that is said of a face, as in "the face of Einstein" and "Einstein's face". */
internal fun faceOf(text: String): String? = FACE_OF.matchEntire(text)?.groupValues?.drop(1)?.first { it.isNotEmpty() }

private val COSTUME = listOf(
    "(?:look|dress(?: yourself)?(?: up)?|disguise yourself|style yourself|pose|appear|make yourself look|make yourself up|cosplay|get dressed(?: up)?|go|get changed) (?:more )?(?:like|as) (.+)",
    "(?:put on|wear|try on|change into|get into|give yourself|show me|do) (?:a |an |your |the |some )?(.+?)(?: |-)(?:costume|outfit|disguise|look|makeup|make-up|clothes|uniform|makeover|theme|suit)",
    "(?:change|turn|transform|morph|make|switch|swap) (?:your |the )?(?:face|head|appearance|look|looks|self) (?:into|to|look like|like|look just like|look as) (.+)",
    "(?:take on|have|use|get|do|show me|show|give me|give yourself|put on|wear|make) ((?:the |a )?(?:$FACE) of .+|.+(?:'s|s') (?:$FACE))",
    "make yourself (?:into |look like )?(?:a |an |the )?(.+)", "(?:be|become|turn into|turn yourself into|transform into|transform yourself into|change into|change yourself into|act like|morph into) (.+)", "(?:a |an )?(.+?) (?:costume|outfit|disguise|makeover)",
).map { Regex("^$it$") }

private val BACK = Regex(
    "(?:(?:go|change|turn|come|get|switch|put (?:it|everything|yourself|your \\w+)|change (?:it|everything|yourself|your \\w+)|set (?:it|everything|yourself)) back(?: (?:in)?to)?(?: (?:your|the))?(?: (?:normal|usual|old|original|default|regular|natural|proper|own|real|true|first|former|white|classic))*(?: (?:self|look|looks|colou?rs?|appearance|state|style|dots|way|yourself|face|skin|version|you|form|again|normal))*(?: (?:you were|it was))?|" +
        "back to (?:your )?(?:normal|usual|old|original|default|regular|natural)(?: (?:self|look|colou?rs?|appearance|style|dots|you))?|(?:be|look|become) (?:normal|yourself|like yourself|your (?:normal|old|usual|original) self|like you (?:did|used to|were)(?: before)?|natural|like normal|how you were)(?: again)?|" +
        "(?:reset|restore|undo all|clear|remove all)(?: (?:your|the|all|all your))?(?: (?:look|looks|colou?rs?|appearance|style|changes|clothes|outfit|yourself|self|costume|dots|face))*|return to (?:your )?(?:normal|usual|old|original)(?: (?:self|look|colou?rs?|appearance))?)(?: again)?",
)
private val UNDO = Regex("(?:undo|undo (?:it|that|this|the last (?:one|change|thing))|(?:change|put|turn|switch) (?:it|that) back|(?:i )?(?:don't|do not) like (?:it|that|this)(?: colou?r| look)?|that looks (?:bad|awful|terrible|horrible|weird)|(?:go )?back (?:to )?(?:the )?(?:last|previous) (?:one|look|colou?r))")
private val TURNING = Regex("(?:keep (?:changing|switching)|cycle|cycling|cycle through|animate|animated|moving|flashing|flash|pulsing|shifting|colou?r[- ]changing|change (?:all )?the time|constantly changing|always changing|rgb)(?: (?:your|through|the|all|every|different|between|of|dots|lights))*(?: colou?rs?)?")
private val STILL = Regex("(?:stop|no more|quit) (?:the |your )?(?:changing|moving|flashing|cycling|switching|flowing|animating|shifting)(?: (?:your|the|through|all))*(?: colou?rs?)?")
private val FLIP = Regex("(?:(?:turn|flip|stand|hang|be|go|do a|put)(?: (?:yourself|over|on|your|a))*|)\\s*(?:upside[ -]down|head ?stand|on your head|over|handstand)")
private val UPRIGHT = Regex("(?:turn|flip|stand|be|go|get)(?: (?:yourself|back))*(?: (?:the )?right way (?:up|round)| upright| back up| the other way(?: round)?)")

private const val LIVING = "(?:the |your |his |its |their |my )?(?:(?:real|natural|realistic|true|life-?like|living|proper|human|actual|full|original|normal|real[- ]life|true[- ]to[- ]life|skin|and) )*colours?"

/** The colours of life, for a head that was carved. */
private val NATURAL = Regex("(?:(?:go|be|look|appear|turn|change|switch|come|show yourself|make (?:it|yourself|the face|your face|him)|have|use|take on|put on|give yourself|show me|show|get|wear)(?: (?:to|into|it|yourself|him|back))* )?(?:in )?$LIVING|(?:look|be|become|make (?:it|yourself|the face|your face|him) (?:look )?)(?: ?more| ?a bit more)? ?(?:real|realistic|human|life-?like|alive|like a real (?:person|human|man))")
private val IN_COLOUR = Regex(",? in $LIVING$")

/** What may stand before "bald" and "clean shaven". Speech recognition also hears "though" where the owner said "go". */
private const val GO = "(?:(?:go|be|become|make yourself|get|turn|look|do|though|so|a|an|all|completely|totally|fully|entirely|nice|nicely) )*"
private val BALD = Regex("$GO(?:bald|hairless)(?: head)?|(?:shave|remove|lose|get rid of|cut off|take off|delete|ditch|no|no more|without)(?: your| all your| the| any)? (?:head|hair)(?: off| completely)?")
private val SHAVEN = Regex(
    "$GO(?:clean[- ]?(?:shaven|shaved|shave|chaven)|cleanly shaven|shaven|shaved|beardless)(?: face)?|(?:have|get|give yourself)(?: a)?(?: clean| close)? shave|shave|shave (?:yourself|it all|everything|your face)(?: off)?|" +
        "(?:shave|remove|lose|get rid of|cut off|take off|delete|ditch|no|no more|without)(?: your| all your| the| any)? facial hair(?: off)?",
)

/** [request] in small letters, without what only makes it polite. */
internal fun plain(request: String): String {
    var text = request.asked().lowercase().replace('’', '\'').replace(Regex("[\"“”!?;:()]"), " ").replace(Regex("\\.(?!\\d)"), " , ").replace(Regex("\\s+"), " ").trim(' ', ',')
    // "Purple dots instead of white ones"
    text = text.replace(Regex(",? (?:instead of|rather than|and not) .+$"), "")
    KEEP.find(text)?.takeIf { it.range.first > 0 }?.let { text = text.substring(0, it.range.first) }
    text = text.replace(Regex("\\bcolor"), "colour").replace(Regex("\\bgray"), "grey").replace("you're", "you are").replace("it's", "it is").replace(Regex("\\b(?:colour|colours) (?:changing)\\b"), "colour-changing")
    while (true) text = BEGINS.find(text)?.takeIf { it.value.length < text.length }?.let { text.substring(it.value.length) } ?: break
    while (true) text = ENDS.find(text)?.takeIf { it.range.first > 0 }?.let { text.substring(0, it.range.first) } ?: break
    return text.trim(' ', ',')
}

/** Whom [request] is about, and the request as if he were the one who hears it. */
internal fun addressed(request: String, name: String): Pair<List<String>, String> {
    val text = request.lowercase()
    val body = text.replace(Regex("^(?:hey |ok |okay )?(?:jarvis|$name)[, ]+", RegexOption.IGNORE_CASE), "")
    if (Regex("\\b(?:all three(?: of you)?|all of you|both of you|every ?one of you|all the characters|everyone)\\b").containsMatchIn(body)) return listOf("Iris", "Plato", "Brahma") to body.replace(Regex("^(?:all three(?: of you)?|all of you|both of you|every ?one of you|everyone),? "), "").replace(Regex("\\b(?:all three(?: of you)?|all of you|both of you|every ?one of you|all the characters|everyone)\\b"), "yourself")
    val others = NAMES.findAll(body).map { it.groupValues[1] }.filter { it != "jarvis" }.map { if (it.startsWith("br")) "Brahma" else it.replaceFirstChar(Char::uppercase) }.distinct().toList()
    // "Plato, turn purple" said to Iris is still meant for Plato.
    if (others.isEmpty()) return listOf(name) to body
    // "Give Plato a hat and Brahma glasses" can't be read as if both got the same.
    if (others.size > 1 && !Regex("(?:iris|plato|brah?mah?a*)(?:,? and |, )(?:iris|plato|brah?mah?a*)").containsMatchIn(body)) return listOf(name) to body
    return others to body.replace(NAMES) { if (it.value.endsWith("s") && "'" in it.value || "’" in it.value) "your" else "yourself" }.replace("yourself and yourself", "yourself").replace(Regex("^yourself(?:, | (?!should|must|could|need|have))"), "")
}

/** Whether he should look as he always did. */
internal fun asksBack(request: String) = plain(request).let { BACK.matches(it) || UNDO.matches(it) }

/** The colour that all of him should have, with the owner's word for it. "It" is what he is just then. */
internal fun colourAsked(request: String): Pair<Dye, String>? {
    val only = changesAsked(request, Look())?.singleOrNull() as? Change.Dyed
    if (only != null && only.part == Part.All && only.dye != null) return only.dye to only.said
    val word = IT.matchEntire(plain(request))?.groupValues?.get(1) ?: return null
    return dyeSaid(word)?.let { it to word }
}

private val IT = Regex("(?:make|paint|turn|colour|dye|change) (?:it|that|this|him|her|the \\w+)(?: colour)?(?: into| to)? (.+)")

/** The changes that [request] asks for, in order, or null when it is about something else or not all of it is clear. */
internal fun changesAsked(request: String, look: Look, ball: Boolean = false): List<Change>? {
    val text = plain(request)
    if (text.isEmpty() || text.length > 200) return null
    if (UNDO.matches(text)) return listOf(Change.Undo)
    if (BACK.matches(text)) return listOf(Change.Back)
    if (look.face.isNotEmpty() && NATURAL.matches(text)) return listOf(Change.Natural)
    if (STILL.matches(text)) return listOf(Change.Turning(false))
    if (UPRIGHT.matches(text)) return listOf(Change.Flip(false))
    if (FLIP.matches(text)) return listOf(Change.Flip(true))
    val living = IN_COLOUR.containsMatchIn(text)
    COSTUME.firstNotNullOfOrNull { pattern -> pattern.matchEntire(text.replace(IN_COLOUR, ""))?.groupValues?.get(1)?.let(::costume) }?.let { return if (living && linesRead(it.lines).any { line -> line is Change.TakeFace }) listOf(it, Change.Natural) else listOf(it) }
    if (Regex("(?:be|look|sound) (?:quiet|silent|careful|nice|honest|serious)").matches(text)) return null
    val bare = BALD.containsMatchIn(text) || SHAVEN.containsMatchIn(text)
    if (!REQUEST.containsMatchIn(text) && !TURNING.matches(text) && !bare) return null
    if (!bare && !HIM.containsMatchIn(text) && !INTRANSITIVE.containsMatchIn(text) && !HIM.containsMatchIn(request.lowercase())) return null
    val out = ArrayList<Change>()
    var open = Pieces()
    var off = false
    fun close(): Boolean { if (!open.empty) out += open.changes(ball) ?: return false; open = Pieces(); return true }
    for (segment in text.split(Regex("\\s*,\\s*(?:and\\s+)?(?:then\\s+)?|\\s+and(?: then)?\\s+|\\s+but\\s+|\\s+plus\\s+|\\s*&\\s*"))) {
        if (segment.isBlank()) continue
        if (TURNING.matches(segment) || FLIP.matches(segment)) {
            if (!close()) return null
            out += if (FLIP.matches(segment)) Change.Flip(true) else Change.Turning(true)
            continue
        }
        val away = OFF.matchEntire(segment)
        if (BALD.matches(segment) || SHAVEN.matches(segment)) {
            if (!close()) return null
            out += if (BALD.matches(segment)) listOf(Change.PutOn(Wear(Garment.BALD))) else listOf(Change.Lose(Part.Beard), Change.Lose(Part.Moustache))
            // "Shave your head and your beard" goes on with what is taken off.
            off = away != null
            continue
        }
        if (away != null) off = true else if (Regex("^(?:put|wear|give|make|turn|change|paint|dye|add|try|go)\\b").containsMatchIn(segment)) off = false
        if (off) { if (!close()) return null; out += taken(away?.groupValues?.get(1)?.trim() ?: segment, look) ?: return null; continue }
        val pieces = read(segment) ?: return null
        // "Your hair and beard purple" and "a red and blue hat" belong together, and so does the blue in "make your dots red and blue".
        val more = pieces.dyes.isNotEmpty() && pieces.things.isEmpty() && pieces.amounts.isEmpty()
        if (open.complete && !more && !close()) return null
        open.add(pieces)
    }
    if (!close()) return null
    // Colours that move need more than one.
    if (out.any { it is Change.Turning && it.on } && out.none { it is Change.Dyed } && look.dyes.values.none { it.colours.size > 1 }) out.add(0, Change.Dyed(Part.All, colourNamed(listOf("rainbow")), "rainbow"))
    return out.takeIf { it.isNotEmpty() }
}

/** Joins colours that were said one after another. */
private fun joined(dyes: List<Dye>, pattern: Pattern?): Dye {
    if (dyes.size == 1 && pattern == null) return dyes[0]
    val colours = dyes.flatMap { it.colours }.take(Dye.MOST)
    // One colour with a pattern lies on white, or on black when it is light itself.
    val all = if (colours.size > 1 || pattern == null) colours else if (pattern == Pattern.Spots || pattern == Pattern.Stripes || pattern == Pattern.Bars || pattern == Pattern.Rings) listOf(if (brightness(colours[0]) > 0.7f) 0x202028 else 0xF6F6F6, colours[0]) else if (pattern == Pattern.Mixed) listOf(colours[0], blend(colours[0], 0xFFFFFF, 0.5f), blend(colours[0], 0x000000, 0.25f)) else listOf(blend(colours[0], 0xFFFFFF, 0.45f), blend(colours[0], 0x000000, 0.45f))
    return Dye(all, pattern ?: if (all.size > 1) Pattern.Mixed else Pattern.Plain)
}

/** What one part of a request names, in its order. */
private class Pieces {
    val dyes = ArrayList<Dye>(); val words = ArrayList<String>(); val things = ArrayList<Any>(); val amounts = ArrayList<Any>()
    var pattern: Pattern? = null
    var last: String? = null

    val empty get() = dyes.isEmpty() && things.isEmpty() && amounts.isEmpty() && pattern == null
    val complete get() = things.isNotEmpty() && (dyes.isNotEmpty() || pattern != null || amounts.isNotEmpty() || things.any { it is Garment }) || amounts.any { it is Pair<*, *> } || amounts.isNotEmpty() && things.isNotEmpty()

    fun add(other: Pieces) {
        dyes.addAll(other.dyes); words.addAll(other.words); things.addAll(other.things); amounts.addAll(other.amounts)
        pattern = other.pattern ?: pattern
        last = other.last ?: last
    }

    fun said() = listed(words)

    /** What they ask for together. A part alone, as in "change your hair", doesn't say into what, and that is null. */
    fun changes(ball: Boolean): List<Change>? {
        val out = ArrayList<Change>()
        val dye = if (dyes.isEmpty()) null else joined(dyes, pattern)
        val garments = things.filterIsInstance<Garment>().distinct()
        val parts = things.filterIsInstance<Part>().distinct().let { if (ball) it.map { part -> if (part == Part.Eyes || part == Part.Skin) Part.All else part }.distinct() else it }
        val features = things.filterIsInstance<Size>()
        // A ball can be blue where eyes were meant, but eyes it hasn't got can't be bigger.
        if (ball && amounts.isNotEmpty() && Part.Eyes in things) return null
        for (garment in garments) out += Change.PutOn(Wear(garment, dye), if (dye != null) said() else "")
        // "Wear a hat on your green hair" says something of both, and nobody asks for that.
        if (garments.isNotEmpty() && dye != null && parts.any { it != Part.All && it != Part.Skin }) return null
        if (dye != null && garments.isEmpty()) {
            if (features.isNotEmpty() && parts.isEmpty()) return null
            for (part in parts.ifEmpty { listOf(Part.All) }) out += Change.Dyed(part, dye, said())
        }
        for (amount in amounts) when (amount) {
            is Amount -> {
                val dots = things.contains(Part.All) && this.last?.startsWith("dot") == true || this.last in listOf("particles", "points", "fibres", "fibers", "strands")
                out += when {
                    amount.clear -> Change.Resize(Size.Cover, amount.by)
                    amount.shine -> if (parts.any { it != Part.All && it != Part.Skin }) { if (dye != null || amount.by < 1) return null; parts.map { Change.Dyed(it, Dye(GLOW), "glowing") }.also { out += it.drop(1) }.first() } else Change.Resize(Size.Shine, amount.by)
                    features.isNotEmpty() -> features.map { Change.Resize(it, amount.by) }.also { out += it.drop(1) }.first()
                    dots -> Change.Resize(Size.Dots, amount.by)
                    parts.any { it != Part.All && it != Part.Skin } || garments.isNotEmpty() -> return null
                    else -> Change.Resize(Size.Whole, amount.by)
                }
            }
            is Pair<*, *> -> {
                val (of, by) = amount
                if (features.isNotEmpty()) features.forEach { out += Change.Resize(it, if ((by as Float) > 1) 1.35f else 0.74f) }
                else if (this.last?.startsWith("dot") == true) out += Change.Resize(Size.Dots, if ((by as Float) > 1) 1.35f else 0.74f)
                else if (parts.any { it != Part.All && it != Part.Skin }) return null
                else out += Change.Resize(of as Size, by as Float)
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }
}

/** Reads one part of a request word by word, always the longest that has a meaning. Null when one has none. */
private fun read(segment: String): Pieces? {
    var words = segment.replace("'", "").replace("-", " ").split(' ').filter { it.isNotEmpty() }
    val fades = PATTERNS.any { (phrase, pattern) -> (pattern == Pattern.Down || pattern == Pattern.Across) && words.windowed(phrase.size).any { it == phrase } }
    // "Your white dots into purple ones" is about purple.
    val to = words.indexOfLast { it == "to" || it == "into" }
    if (to > 0 && !fades && to < words.size - 1) { val old = words.subList(0, to); if (hasColour(words.subList(to + 1, words.size))) words = withoutColours(old) + words.subList(to + 1, words.size).map { if (it == "ones" || it == "one") "dots" else it } }
    words = words.map { if (it == "ones") "dots" else it }
    // "Long blonde hair" is a wig.
    if ("long" in words && words.last() == "hair") words = words.filter { it != "long" }.dropLast(1) + "wig"
    val out = Pieces()
    var share: Float? = null
    var i = 0
    while (i < words.size) {
        val rest = words.subList(i, words.size)
        // "20% bigger"
        Regex("(\\d+)%").matchEntire(rest[0])?.let { share = it.groupValues[1].toInt() / 100f }
        if (rest[0].endsWith("%") && share != null) { i++; continue }
        fun longest(all: List<Pair<List<String>, Any>>) = all.filter { rest.size >= it.first.size && rest.subList(0, it.first.size) == it.first }.maxByOrNull { it.first.size }
        val garment = longest(GARMENT_WORDS); val part = longest(PARTS); val pattern = longest(PATTERNS); val amount = longest(AMOUNTS + SHAPES); val feature = longest(FEATURES)
        val colour = (minOf(LONGEST_COLOUR, rest.size) downTo 1).firstNotNullOfOrNull { n -> colourNamed(rest.subList(0, n))?.let { rest.subList(0, n) to (it as Any) } }
        val filler = FILLERS.filter { rest.size >= it.size && rest.subList(0, it.size) == it }.maxByOrNull { it.size }
        val own = i > 0 && words[i - 1] == "your"
        // "Your crown" and "your halo" are his own, but "a crown" is something to put on.
        val worn = garment?.takeIf { !(part != null && part.first.size >= garment.first.size && (own || part.second == Part.Hair)) }
        val best = listOfNotNull(worn, part.takeIf { it != worn }, pattern, colour, amount, feature).maxByOrNull { (phrase, what) -> phrase.size * 10 + when (what) { is Garment -> 5; is Dye -> 4; is Part -> 3; is Pattern -> 2; else -> 1 } }
        if (best == null || filler != null && filler.size > best.first.size) { i += filler?.size ?: return null; continue }
        when (val what = best.second) {
            is Dye -> { out.dyes += what; out.words += best.first.joinToString(" ") }
            is Pattern -> out.pattern = what
            is Garment, is Size -> out.things += what
            is Part -> { if (what != Part.All || out.things.none { it is Part && it != Part.All }) out.things += what; out.last = best.first[0] }
            is Amount -> out.amounts += share?.let { Amount(if (what.by > 1) 1 + it else (1 - it).coerceAtLeast(0.1f), what.shine, what.clear) } ?: what
            else -> out.amounts += what
        }
        i += best.first.size
    }
    // "Red lipstick" is what lips wear, and "a red background" is no request for all of him.
    if (out.things.any { it is Part && it != Part.All }) out.things.remove(Part.All)
    return out.takeIf { !it.empty }
}

private fun hasColour(words: List<String>) = words.indices.any { i -> (minOf(LONGEST_COLOUR, words.size - i) downTo 1).any { colourNamed(words.subList(i, i + it)) != null } } || PATTERNS.any { (phrase, _) -> words.windowed(phrase.size).any { it == phrase } }

private fun withoutColours(words: List<String>): List<String> {
    val out = ArrayList<String>()
    var i = 0
    while (i < words.size) {
        val n = (minOf(LONGEST_COLOUR, words.size - i) downTo 1).firstOrNull { colourNamed(words.subList(i, i + it)) != null }
        if (n != null) i += n else out += words[i++]
    }
    return out
}

/** What is taken off, or null when there is no telling. */
private fun taken(what: String, look: Look): List<Change>? {
    val words = what.replace("'", "").split(' ').filter { it !in setOf("your", "the", "a", "an", "off", "all", "that", "of", "this", "those", "these", "away", "please") }
    if (what in WARDROBE || words.isEmpty() || words.joinToString(" ") in WARDROBE) return listOf(Change.TakeOff(null))
    GARMENT_WORDS.filter { it.first == words }.map { it.second as Garment }.let { found ->
        look.wears.lastOrNull { worn -> found.any { it == worn.garment } }?.let { return listOf(Change.TakeOff(it.garment)) }
        // "Take off your hat" means whatever is on his head.
        if (words in CLOTHES || words.size == 1) {
            val spot = if (words == listOf("headgear")) Spot.Head else found.firstOrNull()?.spot ?: GARMENT_WORDS.firstOrNull { it.first.last() == words.last() }?.second?.let { (it as Garment).spot }
            look.wears.lastOrNull { it.garment.spot == spot }?.let { return listOf(Change.TakeOff(it.garment)) }
        }
        PARTS.firstOrNull { it.first == words }?.let { (_, part) -> return if (part == Part.Room) listOf(Change.Dyed(Part.Room, null)) else listOf(Change.Lose(part as Part)) }
        if (found.isNotEmpty()) return listOf(Change.TakeOff(found[0]))
    }
    // "Remove the purple" and "lose the stripes".
    if (words.all { colourNamed(listOf(it)) != null || it in setOf("colour", "colours", "stripes", "spots", "pattern") }) return listOf(Change.Dyed(Part.All, null))
    return null
}

/** Who he dresses up as, when that is someone he knows. */
private fun costume(who: String): Change.Costume? {
    val said = (faceOf(who) ?: who).removeSuffix(" would").removeSuffix(" did").trim()
    personCalled(said.removePrefix("the "))?.let { return Change.Costume(it.name, it.lines, person = true) }
    val name = said.removePrefix("a ").removePrefix("an ").removePrefix("the ").removePrefix("some ").trim()
    val lines = THEMES[name] ?: THEMES["the $name"] ?: THEMES[name.removeSuffix("s")] ?: return null
    return Change.Costume(said, lines)
}

/** [request] as a wish to look like someone, when it asks for the face of somebody or something. Otherwise as it was. */
internal fun likeSomeone(request: String): String {
    val said = plain(request)
    val who = COSTUME.firstNotNullOfOrNull { pattern -> pattern.matchEntire(said)?.groupValues?.get(1)?.let(::faceOf) } ?: INTO_FACE.matchEntire(said)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() && dyeSaid(it) == null && seemsPerson(it) } ?: return request
    // With the capitals that the owner gave it.
    return "look like " + (Regex(Regex.escape(who).replace("'", "\\E['’]\\Q"), RegexOption.IGNORE_CASE).find(request)?.value ?: who)
}

private val INTO_FACE = Regex("(?:change|turn|transform|morph|make|switch|swap|become|be|shape ?-?shift)(?: (?:yourself|your (?:face|head|appearance|look|self)))?(?: (?:in)?to| look like| like)? (.+)")

/** Reads a colour with everything around it, as in "dark green with white stripes". Null when it says anything else. */
internal fun dyeSaid(text: String): Dye? {
    Dye.read(text)?.let { return it }
    val out = Pieces()
    for (part in text.lowercase().split(Regex("\\s*(?:,|/|&|\\band\\b|\\bwith\\b|\\bto\\b|\\+)\\s*"))) if (part.isNotBlank()) out.add(read(part.trim()) ?: return null)
    return if (out.dyes.isEmpty() || out.things.any { it !is Part } || out.amounts.isNotEmpty()) null else joined(out.dyes, out.pattern)
}

/** Whether [request] speaks of what [change] would change. A language model that is asked for one thing likes to add others. */
internal fun speaksOf(request: String, change: Change): Boolean {
    val words = plain(request).replace("'", "").replace(Regex("[-,]"), " ").split(' ').filter { it.isNotEmpty() }
    fun says(all: List<Pair<List<String>, Any>>, fits: (Any) -> Boolean) = all.any { (phrase, what) -> fits(what) && words.windowed(phrase.size).any { it == phrase } }
    fun says(part: Part) = says(PARTS) { it == part }
    val parts = Part.entries.filter { it != Part.All && it != Part.Room && says(it) }
    return when (change) {
        is Change.Dyed -> if (change.part == Part.Room) says(Part.Room) else change.part in parts || parts.isEmpty() && change.part != Part.Eyes && change.part != Part.Teeth
        is Change.PutOn -> if (change.wear.garment === Garment.BALD) Part.Hair in parts else parts.isEmpty() || "wear" in words || says(GARMENT_WORDS) { it == change.wear.garment }
        is Change.Lose -> change.part in parts
        is Change.Resize -> says(AMOUNTS + SHAPES) {
            val clear = it is Amount && it.clear
            val shine = it is Amount && it.shine
            clear == (change.of == Size.Cover) && shine == (change.of == Size.Shine)
        }
        is Change.Flip, is Change.Turning -> false
        else -> true
    }
}

/** What lines such as "hair: dark brown", "wear: top hat | red" and "without: beard" ask for. Those that can't be read are left out. */
internal fun linesRead(text: String): List<Change> = text.lines().flatMap { line ->
    val name = line.substringBefore(':').lowercase().trim(' ', '-', '*', '•', '`')
    val said = line.substringAfter(':', "").trim(' ', '.', '*', '`').lowercase()
    val part = Part.entries.find { it.word == name || it.name.equals(name, ignoreCase = true) }
    if (name == "without") return@flatMap said.split(Regex("\\s*(?:,|\\band\\b)\\s*")).mapNotNull { one -> Part.entries.find { it.word == one }?.let(::gone) }
    if (part != null && (said == "none" || said == "no" || said == "gone")) return@flatMap listOfNotNull(gone(part))
    listOfNotNull(if (said.isEmpty() || said == "none" || said == "no" || said == "normal") null else lineRead(name, said, part))
}

/** [part] taken off. Without hair he is bald. */
private fun gone(part: Part): Change? = if (part == Part.Hair) Change.PutOn(Wear(Garment.BALD)) else if (part == Part.All || part == Part.Skin || part == Part.Room) null else Change.Lose(part)

private fun lineRead(name: String, said: String, part: Part?): Change? {
    return when (name) {
        "wear", "wears", "wearing" -> {
            val (what, colour) = if ('|' in said) said.substringBefore('|').trim() to said.substringAfter('|').trim() else if ('(' in said) said.substringBefore('(').trim() to said.substringAfter('(').trim(' ', ')') else said to ""
            val words = what.replace("'", "").removePrefix("a ").removePrefix("an ").split(' ')
            // A colour may also stand before it.
            words.indices.firstNotNullOfOrNull { i -> GARMENT_WORDS.find { it.first == words.drop(i) }?.let { found -> found.second as Garment to words.take(i).joinToString(" ") } }
                ?.let { (garment, before) -> Change.PutOn(Wear(garment, dyeSaid(colour.ifEmpty { before })), colour.ifEmpty { before }) }
        }
        "face" -> faceCalled(said)?.let(Change::TakeFace)
        "upside down" -> Change.Flip(said.startsWith("y"))
        "moving colours", "moving colors" -> Change.Turning(said.startsWith("y"))
        else -> Size.entries.find { it.word == name }?.let { of -> Regex("\\d+(?:\\.\\d+)?").find(said)?.value?.toFloatOrNull()?.let { Change.Resize(of, if ('%' in said) it / 100 else it) } }
            ?: part?.let { dyeSaid(said)?.let { dye -> Change.Dyed(part, dye, said) } }
    }
}

/** "Red, white and blue". */
internal fun listed(all: List<String>) = if (all.size < 2) all.joinToString("") else all.dropLast(1).joinToString(", ") + " and " + all.last()
