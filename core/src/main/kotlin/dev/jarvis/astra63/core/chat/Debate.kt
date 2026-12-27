package dev.jarvis.astra63.core.chat

/** One speech of a debate, as it is kept: who said it, and what. */
data class Speech(val who: String, val text: String)

/** The speeches in [reply], or nothing when it isn't a debate. */
fun speeches(reply: String): List<Speech> = Debate.speeches(reply)

/** A debate as the models should remember it, because all of it would push out the rest of the chat. Other replies stay as they are. */
fun debateInShort(reply: String) = Debate.inShort(reply)

/**
 * Two of the characters argue about [topic] and the third one sums up. Only ever because the owner asked for it.
 *
 * @property first Argues for it, or for the first of two things.
 * @property second Argues against it, or for the other thing.
 */
internal data class Debate(val topic: String, val first: String = "Plato", val second: String = "Brahma") {
    val judge = ALL.first { it != first && it != second }
    val company = listOf(first, second, judge)

    /** Two things to choose between, or null when there is only one to be for or against. */
    private val things = eitherOr.find(topic)?.let { it.groupValues[1].trim() to it.groupValues[2].trim() }
    private val question = topic.replaceFirstChar(Char::uppercase).trimEnd('.', '?', '!') + if (asks.containsMatchIn(topic)) "?" else "."

    /** Who speaks when. Everybody has a chance to answer. */
    val turns = listOf(first, second, first, second, judge)

    /** What he stands for, to go after "is" or "are". */
    private fun sideOf(name: String) = when {
        things != null -> if (name == first) "for ${things.first} and against ${things.second}" else "for ${things.second} and against ${things.first}"
        whether.containsMatchIn(topic) -> whether.replaceFirst(topic, "").let { if (name == first) "sure that $it" else "sure that it isn’t true that $it" }
        asks.containsMatchIn(topic) -> if (name == first) "sure that the answer is yes" else "sure that the answer is no"
        else -> if (name == first) "for it" else "against it"
    }

    /** What he has to say why. A small model keeps to its side much better when it answers a question. */
    private fun whyOf(name: String) = when {
        things != null -> if (name == first) "why ${things.first}, and not ${things.second}?" else "why ${things.second}, and not ${things.first}?"
        whether.containsMatchIn(topic) -> whether.replaceFirst(topic, "").let { if (name == first) "why is it true that $it?" else "why isn’t it true that $it?" }
        asks.containsMatchIn(topic) -> if (name == first) "why is the answer yes?" else "why is the answer no?"
        else -> if (name == first) "what speaks for $topic?" else "what speaks against $topic?"
    }

    /**
     * What the model reads before the turn of [name], when [said] is what was said so far.
     *
     * @param alone He doesn't read what the other one said, because the model only copied it.
     */
    fun prompt(id: Long, name: String, said: List<Speech>, today: String, alone: Boolean = false): Prompt {
        val other = if (name == first) second else first
        val system = buildString {
            append("You are $name, ").append(natures.getValue(name)).append(' ')
            if (name == judge) append("You have listened to a debate between $first and $second, and now you tell the owner how it went. ")
            else append("You are having a friendly but serious debate with $other, and the owner listens. You are ${sideOf(name)}, whatever $other says, and you never praise the other side. ")
            append("Speak plain, natural British English, as if aloud. Do not use Markdown, lists or emoji. ")
            append("Don't say who you are and don't greet anybody. ")
            append("Never make up a fact, a number or a study. Today is $today.")
        }
        val message = buildString {
            appendLine("The debate: $question")
            if (name == judge) {
                for (who in listOf(first, second)) appendLine().appendLine("$who is ${sideOf(who)}, and said: “${said.by(who)}”")
                appendLine()
                append("Sum it up in four or five short sentences. Say first who convinced you more, $first or $second, and why. Then name the best point of the other one. End with one thought that the owner can take from it.")
                return@buildString
            }
            said.lastOrNull { it.who == other && !alone }?.let { appendLine().appendLine("$other has just said to you: “${it.text}”") }
            if (said.isNotEmpty()) appendLine()
            append(
                when {
                    alone && said.isNotEmpty() -> "Tell $other: ${whyOf(name)} Think of ${angles.getValue(name)}."
                    said.isEmpty() -> "You begin. Tell $other: ${whyOf(name)} Give one good example from everyday life."
                    said.none { it.who == name } -> "Tell $other what is wrong with that, and then: ${whyOf(name)} Give one good example from everyday life."
                    // Small models say the same again unless they are told what else to think of.
                    else -> "Tell $other in one sentence what is wrong with that. Then say something new: ${whyOf(name)} This time think of ${angles.getValue(name)}. Use your own words, not those of $other."
                },
            )
            append(" Three or four short sentences in everyday words.")
        }
        return Prompt(id, system, emptyList(), message)
    }

    private fun List<Speech>.by(who: String) = filter { it.who == who }.joinToString(" ") { it.text }

    companion object {
        private val ALL = listOf("Plato", "Brahma", "Iris")
        private const val NAMES = "plato|brahma|iris"
        /** What each of them is like, to go after his name. */
        internal val natures = mapOf(
            "Plato" to "the philosopher of ancient Athens. You reason calmly, one step after another, from what a thing really is.",
            "Brahma" to "who has watched the world since it began. You are warm and dignified, and you argue from what lasts and what passes.",
            "Iris" to "who looks closely and misses nothing. You are quick, clear and fair.",
        )

        /** What each of them comes to in his second speech. */
        private val angles = mapOf(
            "Plato" to "what it makes of people and how they live together",
            "Brahma" to "what will be left of it after a hundred years, and what nature shows",
            "Iris" to "what anybody can see who looks closely",
        )

        /** What Jarvis asks when nobody said what the debate is about. The next thing that the owner says is taken for it. */
        const val WHAT_ABOUT = "What should Plato and Brahma argue about?"

        private const val BEFORE = """^\W*(?:(?:hey|hi|ok|okay|so|and|please|now|right|well|saraswati|jarvis|you two|both|$NAMES)\W+)*"""
        private const val WHO = """(?:you(?: (?:two|three|all|guys|both))?|we|they|them|(?:(?:$NAMES)(?:,? and |, )?)+|the (?:two|three)(?: of (?:you|them))?)"""
        private const val MAY = """(?:(?:can|could|would|will) $WHO (?:please )?|let['’]?s |let us |i (?:want|would like|['’]d like) (?:$WHO )?(?:to )?|i['’]d like (?:$WHO )?(?:to )?|please )?"""
        private const val HAVE = """(?:have|hold|start|do|hear|see|watch|run|stage|begin|give me|set up|listen to)"""

        /** "Debate whether…", "let's have a debate about…", "can you two argue about…". */
        private val debate = Regex("""$BEFORE$MAY(?:$HAVE )?(?:(?:a|another|some) )?(?:(?:quick|short|long|proper|real|good|friendly|serious|big|little) )*debates?\b(?!\s+(?:clubs?|teams?|is|was|were|are|topics?|ideas?|questions?|speech(?:es)?|tips|prep\w*|skills?|coach|societ\w+)\b)(.*)$""", RegexOption.IGNORE_CASE)
        private val argue = Regex("""$BEFORE$MAY(?:(?:$HAVE )?an? argument|argue)\s+((?:(?:with|against) (?:$NAMES|each other)\s+)?(?:about|over|whether|if|on)\b.*)$""", RegexOption.IGNORE_CASE)

        /** "Let Plato and Brahma argue about…", with somebody who argues. */
        private val make = Regex("""$BEFORE$MAY(?:let|make|have|get|ask|tell|put|want|watch|see|hear)\s+$WHO\s+(?:to )?(?:(?:have|hold|start|do) an? )?(?:debate|argue|argument|dispute|discuss|fight it out|fight)\b(.*)$""", RegexOption.IGNORE_CASE)
        private val named = Regex("""$BEFORE(?:what would|how would) (?:$NAMES) and (?:$NAMES) (?:argue|debate)\b(.*)$""", RegexOption.IGNORE_CASE)

        private val withWhom = Regex("""^\W*(?:(?:with|against) (?:each other|one another)|among yourselves|between (?:$WHO)|for me|it out|please|(?:with|against) (?:$NAMES))\b""", RegexOption.IGNORE_CASE)
        private val withOwner = Regex("""^\W*(?:with|against) (?:me|us|him|her|my)\b""", RegexOption.IGNORE_CASE)
        private val about = Regex("""^\W*(?:about|on|over|regarding|of|around)?\s*(?:the (?:question|topic|subject|motion|idea)s?\s*(?:of|about|that|whether)?\s*)?[:,]?\s*""", RegexOption.IGNORE_CASE)
        private val nothing = Regex("""^\W*(?:no|nothing|none|never ?mind|forget (?:it|that)|cancel|stop|don['’]?t|leave it)?\b(?:\W+(?:thanks|thank you|please|bother|then))*\W*$""", RegexOption.IGNORE_CASE)
        private val whether = Regex("""^(?:whether|if)\s+(?!.*\bor not\b)""", RegexOption.IGNORE_CASE)
        private val asks = Regex("""^(?:whether|if|should|is|are|was|were|do|does|did|can|could|will|would|has|have|must|may)\b""", RegexOption.IGNORE_CASE)
        private val eitherOr = Regex("""^(?:(?:whether|if)\s+)?(?:(?:which|what|who)(?: is|['’]s)?(?: the)? (?:better|best|worse|more \w+)\W+)?((?:(?!\b(?:or|versus|vs)\b).){1,50}?)\s+(?:or|versus|vs\.?)\s+(?!not\b)(.{1,50}?)\W*$""", RegexOption.IGNORE_CASE)

        /**
         * The debate that the owner wants, or null when they want none. Its topic is empty when they didn't say what it is about.
         *
         * @param before What Jarvis said last.
         */
        fun askedFor(request: String, before: String? = null): Debate? {
            if (before == WHAT_ABOUT && !nothing.containsMatchIn(request)) return Debate(topicOf(request))
            val rest = listOf(make, named, debate, argue).firstNotNullOfOrNull { it.find(request)?.groupValues?.last() } ?: return null
            if (withOwner.containsMatchIn(rest)) return null
            val two = Regex("""\b(?:$NAMES)\b""", RegexOption.IGNORE_CASE).findAll(request.substring(0, request.length - rest.length) + (withWhom.find(rest)?.value.orEmpty()))
                .map { found -> ALL.first { it.equals(found.value, ignoreCase = true) } }.distinct().toList()
            val topic = topicOf(rest)
            return if (two.size == 2) Debate(topic, two[0], two[1]) else Debate(topic)
        }

        private fun topicOf(words: String): String {
            var rest = words
            while (true) rest = withWhom.find(rest)?.let { rest.substring(it.range.last + 1) } ?: break
            return about.replaceFirst(rest, "").trim().trimEnd('.', '?', '!', ',').removeSuffix(" please").trim()
        }

        private val heading = Regex("""(?:^|\n\n)(Plato|Brahma|Iris): """)

        fun speeches(reply: String): List<Speech> {
            val heads = heading.findAll(reply).toList()
            if (heads.size < 2 || heads[0].range.first != 0) return emptyList()
            return heads.mapIndexed { i, head -> Speech(head.groupValues[1], reply.substring(head.range.last + 1, heads.getOrNull(i + 1)?.range?.first ?: reply.length)) }
        }

        fun inShort(reply: String): String {
            val all = speeches(reply).ifEmpty { return reply }
            val last = all.last()
            return "${all.map { it.who }.distinct().dropLast(1).joinToString(" and ")} argued about it, and ${last.who} summed up: ${last.text}"
        }
    }
}

/**
 * Takes what a model writes for the turn of [name] and passes on what he says, one sentence at a time: without his name in
 * front, without what others would say, and not for too long.
 *
 * @param before The sentences of everybody so far, as [plain] gives them. Small models like to say them again.
 * @param himself His own name may come up, because the debate is about him.
 */
internal class Turn(
    private val name: String, private val before: MutableSet<String> = HashSet(), private val enough: Int = ENOUGH, private val himself: Boolean = false,
    private val show: (String) -> Unit,
) {
    private val written = StringBuilder()
    private val own = Regex("""^[\s"“*_#]*(?:$name)?[\s*_]*(?:\([^)]*\))?[\s*_]*(?::|(?<=\w)\s[-–—]\s)(?:\*\*|__)?\s*""", RegexOption.IGNORE_CASE)
    private val aboutHimself = Regex("""\b$name\b""")
    private var read = 0
    private var left = 0

    /** He has said enough, so the model needn't write on. */
    var over = false
        private set
    var text = ""
        private set

    fun add(piece: String) {
        if (over) return
        written.append(piece)
        if (piece.any { it in ENDS || it.isWhitespace() }) pass(finished = false)
    }

    fun finish() {
        if (!over) pass(finished = true)
    }

    private fun pass(finished: Boolean) {
        var all = own.replaceFirst(written, "")
        other.find(all)?.let {
            all = all.substring(0, it.range.first) + "\n"
            over = true
        }
        all = all.replace(gesture, "$1").replace(marks, "").replace(spaces, " ").trimStart()
        // All of it between quotation marks, as in a story.
        if (all.startsWith('"') || all.startsWith('“')) all = all.replace(quotes, "")
        while (read < all.length) {
            val end = sentence.find(all, read)?.let { it.range.last + 1 } ?: if (finished || over) all.length else return
            take(all.substring(read, end).trim())
            read = end
            if (text.count(Char::isWhitespace) >= enough || text.isEmpty() && left >= MOST_LEFT) {
                over = true
                return
            }
        }
    }

    private fun take(sentence: String) {
        val words = plain(sentence)
        if (words.isEmpty()) return
        // Where the model had to stop in the middle.
        val broken = sentence.none { it in ENDS } && text.isNotEmpty()
        val again = words.count { it == ' ' } >= 3 && !before.add(words)
        if (broken || again || !himself && aboutHimself.containsMatchIn(sentence)) {
            left++
            return
        }
        val said = if (name == "Iris") sentence else sentence.replace(both, "$1")
        show(if (text.isEmpty()) said else " $said")
        text += if (text.isEmpty()) said else " $said"
    }

    companion object {
        /** How many words are enough, for one who argues and for one who sums up. */
        const val ENOUGH = 70
        const val SUMMED_UP = 85

        /** After so many sentences that can't be used nothing better will come. */
        private const val MOST_LEFT = 2
        private const val ENDS = ".!?…"
        private val other = Regex("""\n\s*[*_"“]*(?:plato|brahma|iris|(?:the )?owner|user)[*_]*\s*:""", RegexOption.IGNORE_CASE)

        /** "*smiles*" before a sentence, and not a word that he stresses. */
        private val gesture = Regex("""(^|\n|[.!?…]\s)\s*\*(?!\*)[^*\n]{1,60}\*(?!\*)(?=\s+["“]?\p{Lu}|\s*$)""")
        private val marks = Regex("""\*+|^#+\s*|\n#+\s*|</?think>""")
        private val spaces = Regex("""\s+""")
        private val quotes = Regex("""["“”]""")
        private val sentence = Regex("""[.!?…]["”’')]?\s""")

        /** There is only one other in front of him. */
        private val both = Regex("""\b([Yy]ou(?:['’]re| are|['’]ve)?) both\b""")

        fun plain(sentence: String) = sentence.lowercase().replace(Regex("""[^\p{L}\p{N}\p{M}]+"""), " ").trim()
    }
}
