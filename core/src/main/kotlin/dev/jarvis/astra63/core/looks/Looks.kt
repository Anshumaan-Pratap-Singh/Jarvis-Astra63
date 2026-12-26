package dev.jarvis.astra63.core.looks

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/**
 * How the characters look, and how that changes when the owner asks them.
 *
 * @param saved What was kept under a character's name, and [keep] keeps it for next time.
 * @param luck Picks a look when the owner leaves that to him.
 */
class Looks(private val saved: (String) -> String? = { null }, private val keep: (String, String) -> Unit = { _, _ -> }, private val luck: Random = Random.Default) {
    private val current = MutableStateFlow(NAMES.associateWith { Look.read(saved(it).orEmpty()) })

    /** The look of each character, by name. */
    val now: StateFlow<Map<String, Look>> = current.asStateFlow()
    private val before = HashMap<String, Look>()

    fun of(name: String) = now.value[name] ?: Look()

    /** Whether [name] is only an eye just now, without a mouth or eyebrows. */
    fun eye(name: String) = eye(name, of(name))

    /** What to answer when [request] asks [name] for another look, which he has then already, or null when it is about something else or needs the language model. */
    @Synchronized fun command(request: String, name: String): String? {
        if (request.length > LONGEST) return null
        val (who, said) = addressed(request, name)
        if (who.size == 1) told(said, who[0])?.let { return if (who[0] == name) it else null }
        val changes = who.associateWith { surprise(said, it) ?: changesAsked(said, of(it), eye = eye(it)) ?: return null }
        if (changes.values.all { it.size == 1 && (it[0] == Change.Back || it[0] == Change.Undo) } && who.all { of(it).plain && (changes.getValue(it)[0] == Change.Back || it !in before) }) return null
        val answers = changes.map { (one, all) -> one to change(one, all) }
        if (answers.size == 1 && answers[0].first == name) return answers[0].second
        if (answers.size == 3 && answers.map { it.second }.distinct().size == 1 && answers[0].second.let { it.startsWith("I’m ") && it.indexOf("I’") == it.lastIndexOf("I’") }) return "We’re all " + answers[0].second.removePrefix("I’m ")
        // Someone else changed, who can't say so himself.
        return answers.joinToString(" ") { (one, answer) -> if (one == name) answer else ofAnother(one, answer) } + if (name in who) "" else " Choose ${who.joinToString(" or ")} at the top to see it."
    }

    /** Whether [request] is about the look of a character, though not all of it could be read. Then the language model can put it into lines, as [question] asks for them. */
    fun wishes(request: String, name: String): Boolean {
        if (request.length > LONGEST) return false
        val said = plain(addressed(request, name).second)
        if (OTHERWISE.containsMatchIn(said) || ASKS.containsMatchIn(said)) return false
        return LIKE.containsMatchIn(said) || PUTS.containsMatchIn(said) || CHANGES.containsMatchIn(said) && MINE.containsMatchIn(said) && LOOK.containsMatchIn(said)
    }

    /** What to tell a language model that writes a look in lines. */
    fun writing(name: String): String {
        val look = of(name)
        val worn = GARMENTS.filter { fits(it, name, look) && it.name != "bald cap" }.joinToString(", ") { it.name }
        return "You decide what a character on a screen looks like. It is made of small dots of light. Write only lines such as these, and only the ones that the request needs.\n" +
            partsOf(name, look).joinToString("\n") { "${it.word}: a colour" } + "\nwear: one of these | its colour\n${if (name == "Brahma" && look.face.isEmpty()) "without: what he should lose, such as beard\n" else ""}dots: 0.5 to 2.5\nbrightness: 0.4 to 1.7\nsolid: 0.2 to 1\n" +
            "A colour is a plain word, such as dark red. It may also be several with commas, followed by stripes, spots, halves, rings or gradient.\n" +
            "To wear there are only: $worn.\nIf none of this can do what is asked, write only: nothing"
    }

    /** How a language model should do it, as requests and answers. */
    fun samples(name: String): List<Pair<String, String>> = if (eye(name)) EYE_SAMPLES else HEAD_SAMPLES

    /** Takes on what a language model [wrote] about [request], and says what came of it. Null when that is nothing. */
    @Synchronized fun take(wrote: String, request: String, name: String): String? {
        val target = addressed(request, name).first.singleOrNull() ?: name
        val said = request.lowercase()
        // Only someone who dresses up changes as a whole. What is behind him, and that he can be seen, stay unless they are spoken of.
        val whole = LIKE.containsMatchIn(said) || WHOLE.containsMatchIn(said)
        val lines = linesRead(wrote).filter { it !is Change.TakeFace && possible(it, target, if (LIKE.containsMatchIn(said)) Look() else of(target)) == null && (whole && !(it is Change.Dyed && it.part == Part.Room || it is Change.Resize && it.of == Size.Cover) || speaksOf(request, it)) }.distinct()
        if (lines.isEmpty()) return null
        val old = of(target)
        // Whoever dresses up starts anew.
        val new = lines.fold(if (LIKE.containsMatchIn(said)) old.bare() else old) { look, change -> applied(look, change, target, exact = true) }
        if (new == old) return null
        set(target, new)
        val told = "This is my idea of it. ${describe(new, target)}"
        return if (target == name) told else ofAnother(target, told) + " Choose $target at the top to see it."
    }

    /** What he answers when nothing of a wish for another look can be drawn. */
    fun unable(name: String) = if (eye(name)) "I couldn’t work that one out, so I look the same as before. I can take on any colours and patterns, and wear a hat or a monocle." else
        "I couldn’t work that one out, so I look the same as before. I can take on any colours and patterns, wear hats, glasses and a lot more, or dress up as someone."

    /** What he looks like, for a request that speaks of it, or null when he looks as he always did. */
    fun note(request: String, name: String, being: String? = null): String? {
        val look = of(name)
        if (being == null && look.plain || !ABOUT.containsMatchIn(request)) return null
        return "(${listOfNotNull(being?.let { "On the screen you have turned into $it." }, describe(look, name).takeIf { !look.plain }).joinToString(" ")} You can only change that when the owner asks for it in plain words, so never say that you just did.)"
    }

    /** Puts [name]'s own look back. */
    @Synchronized fun reset(name: String) = set(name, Look())

    private fun set(name: String, look: Look) {
        if (look == of(name)) return
        before[name] = of(name)
        current.update { it + (name to look) }
        keep(name, look.toString())
    }

    /** What he picks himself for "surprise me with a new look" and "change your colour". */
    private fun surprise(request: String, name: String): List<Change>? {
        val text = request.lowercase().replace("color", "colour").trim(' ', '.', '!', '?')
        if (NEW_COLOUR.matches(text)) {
            val old = of(name).dyes[Part.All]
            val word = FAVOURITES.filter { dyeSaid(it) != old }.random(luck)
            return listOf(Change.Dyed(Part.All, dyeSaid(word), word))
        }
        if (!NEW_LOOK.matches(text)) return null
        val who = COSTUMES.filter { (_, lines) -> name != "Iris" || linesRead(lines).any { possible(it, name, Look()) == null } }.random(luck)
        return listOf(Change.Costume(who.first, who.second))
    }

    // ---- What he answers ----

    private fun change(name: String, changes: List<Change>): String {
        val old = of(name)
        var new = old
        val done = ArrayList<Change>(); val refused = ArrayList<String>()
        val carved = changes.filterIsInstance<Change.Lose>().map { it.part }.filter { stone(name, old) && it in partsOf(name, old) && it != Part.Halo }
        for (change in changes) {
            when (change) {
                Change.Back -> { new = Look(); done += change }
                Change.Undo -> { new = before[name] ?: Look(); done += change }
                is Change.Costume -> {
                    val lines = ArrayList<Change>()
                    new = linesRead(change.lines).fold(new.bare()) { look, line -> if (possible(line, name, look) == null) applied(look, line, name, exact = true).also { lines += line } else look }
                    if (lines.isEmpty()) refused += "There’s nothing about ${change.name} that an eye can take on." else done += change
                }
                else -> {
                    val no = if (change is Change.Lose && change.part in carved) carved(carved) else possible(change, name, new)
                    val next = if (no == null) applied(new, change, name) else new
                    if (no != null) refused += no else if (next == new) refused += already(change, new, name) else { new = next; done += change }
                }
            }
        }
        set(name, new)
        return (listOfNotNull(said(done, old, new, name)) + refused.distinct()).joinToString(" ")
    }

    /** [look] after [change]. Sizes grow by as much, or are [exact]. */
    private fun applied(look: Look, change: Change, name: String, exact: Boolean = false): Look = when (change) {
        // What is behind him has no patterns. One colour goes over into the next.
        is Change.Dyed -> look.with(change.part, if (change.part == Part.Room && change.dye != null && change.dye.colours.size > 1) change.dye.copy(pattern = Pattern.Down) else change.dye)
        is Change.PutOn -> {
            val wear = change.wear
            // It is his own skin that shows.
            if (wear.garment.name == "bald cap") look.with(wear.copy(dye = look.dyes[Part.Skin] ?: look.dyes[Part.All] ?: if (name == "Plato") Dye(0xE4EAFC) else null)).copy(without = look.without + setOf(Part.Crown).filter { name == "Brahma" }) else look.with(wear)
        }
        is Change.TakeOff -> if (change.garment == null) look.copy(wears = emptyList()) else look.copy(wears = look.wears.filter { it.garment != change.garment })
        is Change.Lose -> look.copy(without = look.without + change.part, dyes = look.dyes - change.part)
        is Change.Resize -> look.with(change.of, if (exact || change.of == Size.Cover) change.by else look.number(change.of) * change.by)
        is Change.TakeFace -> look.copy(face = change.face.id)
        Change.Natural -> look.copy(dyes = look.dyes - Part.All + faceCalled(look.face)?.natural.orEmpty())
        is Change.Flip -> look.copy(flipped = change.on)
        is Change.Turning -> look.copy(turns = change.on)
        is Change.Costume, Change.Back, Change.Undo -> look
    }

    private fun fits(garment: Garment, name: String, look: Look) = !eye(name, look) || garment.spot == Spot.Head && garment.name !in setOf("bald cap", "headphones") || garment.spot == Spot.Neck && garment.name != "scarf" || garment.name == "monocle"

    /** Why [name] can't do [change] to his [look], or null when he can. */
    private fun possible(change: Change, name: String, look: Look): String? = when (change) {
        is Change.Dyed -> if (change.part in partsOf(name, look)) null else none(change.part, eye(name, look))
        is Change.Lose -> when {
            change.part !in partsOf(name, look) -> none(change.part, eye(name, look))
            change.part == Part.Halo -> null
            stone(name, look) -> carved(listOf(change.part))
            name == "Brahma" && change.part in LOOSE -> null
            else -> "I need my ${change.part.word}, but I can change the colour."
        }
        is Change.PutOn -> if (fits(change.wear.garment, name, look)) null else "I’m an eye, so I can’t wear ${change.wear.garment.spoken}. A hat or a monocle would fit, though."
        is Change.Resize -> if (eye(name, look) && (change.of == Size.Nose || change.of == Size.Ears)) "I’m an eye, so I haven’t got ${if (change.of == Size.Nose) "a nose" else "ears"}." else null
        else -> null
    }

    private fun carved(parts: List<Part>) = (parts.size > 1 || parts[0].many).let { many -> "My ${listed(parts.map { it.word })} ${if (many) "are" else "is"} carved from the same stone as the rest of me, so I can’t take ${if (many) "them" else "it"} off. I can change the colour, though." }

    private fun none(part: Part, eye: Boolean) = if (eye) "I’m an eye, so I haven’t got ${if (part.many || part in setOf(Part.Skin, Part.Hair)) "" else "a "}${part.word}." else "I haven’t got ${if (part.many) "" else "a "}${part.word}, but I can put one on."

    private fun already(change: Change, look: Look, name: String): String = when (change) {
        is Change.TakeOff -> if (change.garment == null) "I’m not wearing anything that I could take off." else "I’m not wearing ${change.garment.spoken}."
        is Change.Resize -> "That’s as far as I can go."
        is Change.PutOn -> "I’m already wearing ${worn(change.wear)}."
        is Change.Flip -> if (change.on) "I’m already upside down." else "I’m already the right way up."
        is Change.Turning -> if (change.on) "My colours are moving already." else "My colours are already still."
        is Change.Lose -> "It’s gone already."
        else -> "I look like that already."
    }

    private fun said(done: List<Change>, old: Look, new: Look, name: String): String? {
        if (done.isEmpty()) return null
        val out = ArrayList<String>()
        val colours = done.filterIsInstance<Change.Dyed>()
        if (colours.any { it.part == Part.All && it.dye != null }) out += "I’m ${colours.last { it.part == Part.All }.words()} now."
        val single = colours.filter { it.part != Part.All && it.dye != null }
        if (single.isNotEmpty()) out += listed(single.groupBy { it.words() }.map { (words, all) -> "my ${listed(all.map { it.part.word })} ${if (all.size > 1 || all[0].part.many) "are" else "is"} $words" }).replaceFirstChar(Char::uppercase) + " now."
        if (colours.any { it.dye == null }) out += "That colour is gone."
        done.filterIsInstance<Change.PutOn>().let { all ->
            val worn = all.filter { it.wear.garment.name != "bald cap" }
            if (worn.isNotEmpty()) out += "I’m wearing ${listed(worn.map { worn(it.wear, it.said) })} now."
            if (worn.size < all.size) out += "I’m bald now."
        }
        done.filterIsInstance<Change.Lose>().map { it.part }.let { if (it.isNotEmpty()) out += "My ${listed(it.map { part -> part.word })} ${if (it.size > 1 || it[0].many) "are" else "is"} gone." }
        for (change in done) when (change) {
            is Change.TakeOff -> out += if (change.garment == null) "I’ve taken everything off." else "I’ve taken ${if (change.garment.pair) "them" else "it"} off."
            is Change.Flip -> out += if (change.on) "I’m upside down now." else "I’m the right way up again."
            is Change.Turning -> out += if (change.on) "My colours keep moving now." else "My colours stand still now."
            is Change.Costume -> out += if (new.face.isNotEmpty()) "Now I have ${faceCalled(new.face)?.name}’s face${if (Change.Natural in done) ", in the colours of life." else ", as it was carved. I can have it in natural colours too."}" else "Now I look like ${if (change.person) change.name else named(change.name)}${if (name == "Iris") ", as far as an eye can" else if (change.person) ", as near as my own face allows" else ""}."
            Change.Natural -> if (done.none { it is Change.Costume }) out += "These are the colours of life, as far as anyone knows them."
            Change.Back -> out += "I look like myself again."
            Change.Undo -> out += "I’ve changed it back."
            else -> Unit
        }
        for (of in Size.entries) if (done.any { it is Change.Resize && it.of == of }) {
            val more = new.number(of) > old.number(of)
            out += when (of) {
                Size.Dots -> "My ${if (eye(name, new)) "fibres" else "dots"} are ${if (more) "bigger" else "smaller"} now."
                Size.Shine -> "I’m ${if (more) "brighter" else "darker"} now."
                Size.Cover -> if (more) "You can’t see through me any more." else "You can see through me now."
                Size.Whole -> "I’m ${if (more) "bigger" else "smaller"} now."
                Size.Wide -> "I’m ${if (more) "wider" else "slimmer"} now."
                Size.Tall -> "I’m ${if (more) "taller" else "shorter"} now."
                Size.Nose -> "My nose is ${if (more) "bigger" else "smaller"} now."
                Size.Ears -> "My ears are ${if (more) "bigger" else "smaller"} now."
            }
        }
        return out.joinToString(" ")
    }

    /** His colours as he would say them: "red and blue", "in sunset colours" or "in the colours of the Indian flag". */
    private fun Change.Dyed.words(): String {
        val colours = dye?.let(::colours).orEmpty()
        if (said.isEmpty()) return colours
        val one = " and " !in said && dye != null && dye.colours.size > 2
        if ("flag" in said) return "in the colours of ${said.removePrefix("the ").removePrefix("colours of ").let { if (it.startsWith("the ")) it else "the $it" }.let(::named).removeSuffix(" colours")}"
        if (one) return "in ${said.removePrefix("the ")} colours"
        if (part == Part.Room && dye != null && dye.colours.size > 1) return "fading from " + said.split(", ", " and ").let { if (it.size == 2) it.joinToString(" to ") else "${it.first()} through ${listed(it.subList(1, it.size - 1))} to ${it.last()}" }
        return if (dye?.pattern == Pattern.Stripes || dye?.pattern == Pattern.Bars) "striped $said" else if (dye?.pattern == Pattern.Spots) "spotted $said" else said
    }

    /** Answers "what are you wearing?" and "what colour are you?". */
    private fun told(request: String, name: String): String? {
        val text = request.lowercase().trim(' ', '?', '.', '!')
        if (!QUESTION.matches(text)) return null
        val look = of(name)
        if ("wear" in text) return if (look.wears.isEmpty()) "Nothing special. You could give me a hat, though." else "I’m wearing ${listed(look.wears.filter { it.garment.name != "bald cap" }.map { worn(it) })}."
        return if (look.plain) "I look as I always do: ${OWN.getValue(name)}. Tell me what to change, such as my colours or a hat." else describe(look, name)
    }

    private companion object {
        val NAMES = listOf("Iris", "Plato", "Brahma")
        const val LONGEST = 300
        val LOOSE = setOf(Part.Beard, Part.Moustache, Part.Brows, Part.Crown, Part.Gems, Part.Halo, Part.Hair)
        val OWN = mapOf("Iris" to "an eye of amber fibres round a dark lens", "Plato" to "white dots on blue, in the shape of my old portrait", "Brahma" to "an old face with a white beard under a gold crown")

        val LIKE = Regex("\\b(?:look|dress(?:ed)?(?: yourself)?(?: up)?|disguise yourself|style yourself|cosplay|pose) (?:more )?(?:like|as)\\b")
        val WHOLE = Regex("\\b(?:costume|outfit|disguise|makeover|cosplay|redesign|transform|dress(?:ed)?|clothes|style|uniform|turn into|become|be (?:a|an|the|like))\\b")
        val PUTS = Regex("^(?:wear|put on|try on|dress (?:up )?(?:in|as)|get dressed|grow (?:a|an|your|some))\\b")
        val CHANGES = Regex("\\b(?:get|grow|cut|trim|shave|comb|use|change|make|turn|give|paint|dye|colou?r|put|wear|dress|style|decorate|cover|switch|try|go|become|be|add|remove|redesign|transform|have)\\b")
        val HEAD_SAMPLES = listOf(
            "look like a bumblebee" to "all: black, yellow stripes\nwear: antennae | black",
            "wear a tuxedo" to "wear: bow tie | black\nwear: top hat | black",
            "make your eyes bigger" to "nothing",
            "look like Picasso painted you" to "skin: orange, pink halves\nhair: blue\nbeard: teal\neyebrows: black",
            "get some green tattoos on your face" to "skin: white, green spots",
        )
        val EYE_SAMPLES = listOf(
            "look like a bumblebee" to "all: black, yellow stripes\nwear: antennae | black",
            "wear a tuxedo" to "all: black, white\nwear: bow tie | black",
            "make your pupil square" to "nothing",
            "look like Picasso painted you" to "all: orange, blue, yellow, pink halves",
        )

        val MINE = Regex("\\b(?:your|yourself|you|dots)\\b")
        val LOOK = Regex("\\b(?:look|appearance|colou?rs?|coloured|dots|skin|face|hair|beard|moustache|eyes?|pupil|eyebrows|outfit|clothes|costume|style|hat|makeup|make-up|background|wear|crown|halo|glasses|fibres|nose|ears|lips|teeth|head|tattoos?|shape)\\b")
        val ASKS = Regex("^(?:what|why|how|when|where|who|which|do|does|did|are|is|was|were|have you|has)\\b")
        val OTHERWISE = Regex("\\b(?:voice|story|poem|song|joke|essay|letter|message|recipe|notes?|language|accent|mind|opinion|answer|name|password|speed|volume|tone|summary|list|table|chart|graph|picture|diagram|email|calendar|reminder|look (?:up|for|at)|looks? like (?:it|we|i|you|they|that|this|rain|snow|he|she|there)|what (?:does|do|did|would))\\b")
        val ABOUT = Regex("\\b(?:you|your|yourself)\\b.*\\b(?:look|looks|colou?rs?|wear|wearing|dots|hat|appearance|costume|shape|form|body|face|skin|hair|beard|eyes?|changed?|turned?)\\b|\\b(?:look|colou?r|wear|hat|dots|shape|suits?|costume)\\b.*\\b(?:you|your|yourself)\\b", RegexOption.IGNORE_CASE)
        val NEW_COLOUR = Regex("(?:please )?(?:(?:can|could|will|would) you )?(?:change|switch|pick|choose|try|surprise me with)(?: (?:yourself|your|a|to|the|into|dots))*(?: (?:new|different|another|other|random|some))* colours?(?: (?:of|for) (?:your|the)? ?(?:dots|yourself|fibres))?(?: please| now| for me)*")
        val NEW_LOOK = Regex("(?:please )?(?:(?:can|could|will|would) you )?(?:(?:change|switch|try|surprise me with|give yourself|pick|choose|put on|wear)(?: (?:yourself|your|a|an|to|the|into|on))*(?: (?:whole|new|different|another|other|random|some|completely|totally|cool|funny))* (?:look|looks|appearance|style|outfit|costume|clothes|makeover|disguise)|dress up|get dressed(?: up)?)(?: please| now| for me| as (?:something|someone|anything|anyone|whatever)(?: \\w+){0,3})*")
        val FAVOURITES = listOf("purple", "teal", "gold", "crimson", "emerald", "royal blue", "hot pink", "turquoise", "sunset", "rainbow", "galaxy", "fire")
        val COSTUMES by lazy { listOf("a pirate", "a wizard", "a robot", "a vampire", "a clown", "a viking", "a cowboy", "a superhero", "a statue", "a gentleman", "a punk", "a ghost", "an alien", "a king", "a bumblebee", "an astronaut").map { it to THEMES.getValue(it.removePrefix("a ").removePrefix("an ")) } }
        val QUESTION = Regex("(?:what|which) (?:do you look like|are you wearing|colou?rs? (?:are|is) (?:you|your (?:dots|skin|face|fibres|look))|do you (?:currently |actually )?look like|are you wearing)(?: (?:now|right now|today|at the moment|currently))*|(?:tell me|describe) (?:what you (?:look like|are wearing)|how you look|your (?:look|appearance|outfit))(?: (?:now|right now|today))*|how do you look(?: (?:now|right now|today))*")

        val Part.many get() = this == Part.Eyes || this == Part.Lips || this == Part.Teeth || this == Part.Brows || this == Part.Gems

        fun colours(dye: Dye) = listed(dye.colours.map(::nameOf).distinct())

        /** "A red top hat" and "black sunglasses". */
        fun worn(wear: Wear, said: String = ""): String {
            val colour = said.ifEmpty { wear.dye?.let(::colours).orEmpty() }
            if (colour.isEmpty()) return wear.garment.spoken
            return (if (wear.garment.pair) "" else if (colour[0] in "aeiou") "an " else "a ") + "$colour ${wear.garment.name}"
        }

        /** What he looks like, in his own words. */
        fun describe(look: Look, name: String): String {
            val out = ArrayList<String>()
            faceCalled(look.face)?.let { out += "I have ${it.name}’s face." }
            look.dyes[Part.All]?.let { out += "I’m ${colours(it)}${if (eye(name, look)) "" else " all over"}." }
            val parts = look.dyes.filterKeys { it != Part.All }.entries.groupBy({ colours(it.value) }, { it.key })
            if (parts.isNotEmpty()) out += listed(parts.map { (words, all) -> "my ${listed(all.map { it.word })} ${if (all.size > 1 || all[0].many) "are" else "is"} $words" }).replaceFirstChar(Char::uppercase) + "."
            look.wears.filter { it.garment.name != "bald cap" }.let { if (it.isNotEmpty()) out += "I’m wearing ${listed(it.map { wear -> worn(wear) })}." }
            if (look.wears.any { it.garment === Garment.BALD }) out += "I’m bald."
            if (look.without.isNotEmpty()) out += "I’m without my ${listed(look.without.map { it.word })}."
            if (look.cover < 1) out += "You can see through me."
            if (look.flipped) out += "I’m upside down."
            if (look.turns) out += "My colours keep moving."
            if (out.isEmpty() && !look.plain) out += "I’m the same as ever, only in another size."
            return if (out.isEmpty()) "I look as I always do." else out.joinToString(" ")
        }

        /** With capital letters where they belong. */
        fun named(text: String) = text.split(' ').joinToString(" ") { if (it in PROPER) it.replaceFirstChar(Char::uppercase) else it }

        fun ofAnother(name: String, answer: String) = answer.replace("I’m ", "$name is ").replace("I’ve ", "$name has ").replace("I look", "$name looks").replace("I can’t", "$name can’t").replace("I haven’t", "$name hasn’t").replace("My ", "$name’s ").replace(" my ", " $name’s ").replace("I can ", "$name can ").replace("like myself", "as usual").replace("through me", "through $name")

        /** Iris is an eye, unless she has somebody's head. */
        fun eye(name: String, look: Look) = name == "Iris" && look.face.isEmpty()

        /** He was carved, so nothing of him comes off. */
        fun stone(name: String, look: Look) = name == "Plato" || look.face.isNotEmpty()

        /** The same size and with the same things behind him, but his own head without colours and clothes. */
        fun Look.bare() = Look(dyes = dyes.filterKeys { it == Part.Room }, dots = dots, size = size)
    }
}
