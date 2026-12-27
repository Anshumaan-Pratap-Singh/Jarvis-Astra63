package dev.jarvis.astra63.core.memory

import java.time.LocalDate

/** Someone a memory names, and what they are to the owner, such as "sister", if the owner said so. */
internal data class Person(val name: String, val relation: String?)

/** Where a fact sits in the profile, most lasting first. */
internal object Rank {
    const val NAME = 0
    const val CORE = 1
    const val FAMILY = 2
    const val FAVOURITE = 3
    const val TASTE = 4
    const val ROUTINE = 5
    const val TOLD = 6

    /** Findable, but never part of the profile. */
    const val OTHER = 9
}

/**
 * One thing worth remembering.
 *
 * @property text What to store, or null when the owner only said that an older fact is no longer true.
 * @property slots What the fact is about, such as "me/home". The first is stored. A new fact replaces
 * older ones in any of these slots.
 * @property retracts When set, only older facts that mention all of these terms are replaced.
 */
internal class Fact(
    val text: String?,
    val slots: List<String>,
    val rank: Int,
    val people: List<Person>,
    val retracts: Set<String>? = null,
)

/** The people already in memory. */
internal interface KnownPeople {
    /** @param relation As an index term. */
    fun named(relation: String): List<String>
    fun relationOf(name: String): String?
    fun knows(name: String): Boolean
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val RELATION =
    "mum|mother|mam|mom|mummy|dad|father|daddy|brother|sister|twin|son|daughter|baby|wife|husband|partner|girlfriend|" +
        "boyfriend|fianc(?:e|é|ee|ée)|cousin|uncle|aunt|auntie|aunty|niece|nephew|gran|grandma|granny|nan|nana|grandmother|" +
        "grandad|granddad|grandpa|grandfather|grandson|granddaughter|stepmum|stepdad|stepbrother|stepsister|stepson|" +
        "stepdaughter|godson|goddaughter|godmother|godfather|mother-in-law|father-in-law|brother-in-law|sister-in-law|" +
        "friend|mate|flatmate|housemate|roommate|colleague|boss|manager|landlord|landlady|neighbour|neighbor|teacher|tutor|" +
        "supervisor|dentist|doctor|gp|therapist|optician|hairdresser|barber|coach|trainer|cleaner|childminder|dog|cat|puppy|" +
        "kitten|rabbit|hamster|horse|pony|parrot|tortoise|budgie|goldfish"
private const val DESCRIBED = "(?:(?:best|old|older|younger|little|big|eldest|oldest|youngest|middle|twin|close|good|new|late|half|step|dear|other|line)[- ])*"

/** People have one of each of these, so a new name replaces the old one. */
private val oneOnly = setOf(
    "mum", "dad", "wife", "husband", "partner", "girlfriend", "boyfriend", "fiance", "fiancee", "boss", "landlord",
    "landlady", "dentist", "doctor", "therapist", "optician", "hairdresser", "barber", "stepmum", "stepdad",
).map(::term).toSet()

private const val VERB =
    "am|is|are|was|were|has|have|had|do|does|cannot|can|live|lives|work|works|worked|love|loves|like|likes|hate|hates|dislikes?|" +
        "prefers?|enjoys?|adores?|study|studies|speaks?|plays?|supports?|drives?|owns?|goes|go|moved|moves|relocated|grew|" +
        "eats?|drinks?|collects?|runs?|takes?|gets?|got|wakes?|usually|normally|always|generally|often|never|no longer|" +
        "turns?|retires?|retired|comes?|starts?|visits?|calls?|walks?|cycles?|swims?|rides?|wears?|teach(?:es)?|keeps?|sees?|meets?|sleeps?|cooks?|bakes?|" +
        "reads?|watch(?:es)?|practi[sc]es?|trains?|volunteers?|attends?|really|absolutely|quite|also|just|still|now|currently|recently"

internal val expansions = listOf(
    "\\bi'?m\\b" to "I am", "\\bi've\\b" to "I have", "\\bwe're\\b" to "we are", "\\bwe've\\b" to "we have",
    "\\bthey're\\b" to "they are", "\\bthey've\\b" to "they have", "\\b(is|are|was|do|does|did|have|has)n't\\b" to "$1 not",
    "\\bcan'?t\\b" to "cannot", "\\b(he|she)'s (got|been|just|recently|moved)\\b" to "$1 has $2", "\\b(he|she)'s\\b" to "$1 is",
    "\\b(who|that)'s\\b" to "$1 is", "\\bdont\\b" to "do not", "\\bdoesnt\\b" to "does not", "\\bive\\b" to "I have",
    "\\bname's\\b" to "name is",
    "'s (got|just moved|recently moved|moved)\\b" to " has $1",
    "'s (a|an|the|called|named|allergic|vegetarian|vegan|retired|married|engaged|from|into|not|no longer|scared|afraid|\\w+ing)\\b" to " is $1",
).map { (from, to) -> pattern(from) to to }

internal val fillers = pattern(
    "^(?:(?:and|but|so|well|oh|um|uh|er|erm|ok|okay|yeah|yes|no|right|actually|anyway|also|plus|basically|honestly|listen|look|" +
        "you know(?: what)?|by the way|btw|just so you know|for your information|fyi|hey|hi|hello|saraswati|jarvis|hey saraswati|hey jarvis|to be honest|to be fair|between you and me|frankly|personally|i mean|guess what)[ ,]+)+",
)
private val trailers = pattern(
    "[ ,]+(?:by the way|actually|you know|to be honest|as well|too|now|these days|though|(?<=, )saraswati|jarvis|please|at the minute|of course|obviously|so yeah|yeah)$",
)

internal val question = pattern(
    "^(?:who|what|when|where|why|how|which|whose|is|are|am|was|were|do|does|did|can|could|would|will|should|shall|may|might|must|" +
        "have (?:i|you|we|they)|has (?:he|she|it|anyone)|had (?:i|you|we)|isn't|aren't|don't you|didn't|haven't|won't|tell me|any idea)\\b",
)
private val tagQuestion = pattern(",? (?:do|don't|am|aren't|is|isn't|are|did|didn't|have|haven't|can|can't|right|innit|does|doesn't) ?(?:i|it|she|he|we|they|you)?$")
private val unsure = pattern(
    "\\b(?:if|unless|maybe|perhaps|possibly|probably|might|may be|could|would|should|wish|hope|imagine|suppose|supposing|pretend|" +
        "hypothetically|let's say|say i|i think|i guess|i reckon|i suppose|i doubt|i wonder|not sure|apparently|supposedly|as if|" +
        "used to|almost|nearly|practically|feel like|dreamt|dreamed|a dream|thinking (?:of|about)|considering|want to|wants to|" +
        "i'd|we'd|he'd|she'd|they'd)\\b",
)
internal val reported = pattern(
    "[\"“”]|\\b(?:said|says|saying|told|tells|asked|asks|reckons|claims|claimed|thinks|according to|quote|unquote|lyrics?|" +
        "(?:in|from) (?:the|a|this|that) (?:film|movie|book|novel|show|series|song|game|play|story|poem)|my character|the character|" +
        "it says|the line|goes like)\\b",
)
internal val joking = pattern(
    "\\b(?:(?:just |only |i'm |was )*(?:joking|kidding|messing(?: about| around| with you)?|pulling your leg)|as a joke|jk|ha ?ha(?: ?ha)*|lol|" +
        "not really|april fools?|yeah right|in my dreams|sarcas\\w+|roleplay|role play|let's pretend)\\b",
)
internal val passing = pattern(
    "\\b(?:today|tonight|right now|at the moment|just now|this (?:morning|afternoon|evening|minute|second)|in a (?:minute|bit|sec|second|moment)|" +
        "yesterday|last night|for now|later|earlier)\\b",
)
private val vagueStart = pattern(
    "^(?:it|that|this|these|those|them|him|her|you|your|he|she|they|when|how|what|where|who|why|the way|the idea|to know|to say|to think|to ask|to see (?:you|that|it)|" +
        "being able|everything|everyone|nothing|something|anything|all of|both|one|another|any more|any|not|so|working with you|talking to you)\\b",
)
internal val breaks = pattern(
    "[,;:] *|(?<=\\w) (?:and|but|so|because|plus|then|although|though|while) (?=(?:i|i'm|i've|my|our|we|we're|we've|he|he's|she|she's|they|they're)\\b)|" +
        " and (?=(?:$VERB)\\b)",
)

private val pronoun = pattern("^(?:he|she|they|who|and) (?=\\w)")
private val related = pattern("^(?:my|our) ($DESCRIBED)($RELATION)(?: (?!(?:$VERB|and|or|who|that|in|at|on|to|from|with|for|of|not|will|would|both)\\b)([\\p{L}'-]+(?: (?-i:\\p{Lu})[\\p{L}'-]+)?))?(?= (?:$VERB)\\b|'s |$)")
private val myName = pattern("^my (?:full |first |real )?name is ([\\p{L}'-]+(?: [\\p{L}'-]+){0,2})$")
private val everyoneCalls = pattern("^(?:everyone|everybody|people|my friends|my family) calls? me ([\\p{L}'-]+)$")
private val called = pattern("^(?:is|are) (?:called|named) ([\\p{L}'-]+(?: [\\p{L}'-]+){0,3})$")
private val isMyRelation = pattern("^([\\p{L}'-]+(?: (?-i:\\p{Lu})[\\p{L}'-]+)?) is my ($DESCRIBED)($RELATION)$")
private val favourite = pattern("^favou?rite ([\\p{L}' -]{2,30}?) (?:is|are) (.+)$")
private val birthday = pattern("^birthday (?:is|falls) (?:on )?(.+)$")
private val hasCalled = pattern("^(?:have|has)(?: got)? an? ($DESCRIBED)($RELATION) (?:called|named) ([\\p{L}'-]+(?: (?-i:\\p{Lu})[\\p{L}'-]+)?)$")
private val hasSome = pattern("^(?:have|has)(?: got)? (?:an?|one|two|three|four|five|six|\\d+|no) (?:\\w+ )?(?:kids?|child|children|brothers?|sisters?|siblings?|sons?|daughters?|cats?|dogs?|rabbits?|horses?|chickens|hamsters?|cousins|grandchildren|nephews?|nieces?)\\b(?! allergy)")
private val eventName = pattern(
    "\\b(?:appointment|interview|exam|test|wedding|flight|party|operation|surgery|graduation|holiday|trip|deadline|presentation|viva|race|" +
        "marathon|gig|concert|talk|appraisal|review|scan|check-?up|haircut|booking|reservation|reunion|funeral|performance|recital|match|" +
        "tournament|audition|hearing|due date|anniversary|train|conference|course|induction|first day|last day|meeting|dinner)\\b",
)
private val oneOff = Regex(
    "${eventName.pattern}|\\b(?:have|has|got|am|is|are)(?: got)? (?:an?|my|the|our|\\w+ing)\\b|'(?:m|re|s) \\w+ing\\b|\\b(?:I|we)'ve got\\b", RegexOption.IGNORE_CASE,
)
private val datedEvent = pattern("^((?:[\\p{L}'-]+ ){0,4}[\\p{L}'-]+) (?:is|are) (?:booked (?:in )?)?(?:for |on |at |in |the day |next |this |tomorrow|over )")
private val travels = pattern("^(?:am|is|are) (?:flying|travelling|moving|getting married|starting|graduating|relocating|retiring|emigrating)\\b")
private val goingTo = pattern("^(?:am|is|are) (?:going|off|visiting|seeing|having|running|sitting|taking|leaving|hosting|giving|speaking|doing|meeting|driving|coming|staying|due|getting|performing|playing|competing)\\b")
private val farDate = pattern("\\b(?:january|february|march|april|may|june|july|august|september|october|november|december|christmas|easter|new year|next (?:week|month|year)|in (?:\\w+) (?:weeks?|months?)|summer|spring|autumn|winter)\\b")
private val habit = pattern(
    "\\b(?:usually|normally|generally|always|every (?:other |single |second )?(?:day|morning|evening|night|week|weekend|weekday|month|year|\\w+day)s?|" +
        "on (?:mon|tues|wednes|thurs|fri|satur|sun)days|on weekdays|at (?:the )?weekends?|most (?:days|mornings|evenings|nights|weekends)|" +
        "(?:once|twice|three times|four times|five times) a (?:day|week|month|year)|(?:mon|tues|wednes|thurs|fri|satur|sun)day (?:mornings|afternoons|evenings|nights))\\b",
)
private val clockTime = pattern("\\b(?:at|by|around|about) (?:half |quarter |\\d|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|noon|midnight)|\\d ?(?:am|pm)\\b")

private class Rule(regex: String, val slot: (MatchResult) -> String, val rank: Int, val allows: (String) -> Boolean = { true }) {
    val pattern = pattern(regex)
}

private fun key(text: String) = terms(text).distinct().sorted().joinToString("+")

private val figurative = pattern("^(?:fear|hope|denial|the (?:moment|past|now|present)|sin|progress|a (?:bubble|dream|mess))\\b")
private val listenable = setOf("instrument", "sport")

/** What each predicate says about its subject. The first captured group is the value. */
private val rules = listOf(
    Rule("^(?:live|lives|am living|is living|are living) (?:in|at|on|near|with|above|by|next to|over) (.+)$", { "home" }, Rank.CORE) { !figurative.containsMatchIn(it) },
    Rule("^(?:have |has )?(?:moved|relocated) (?:house |back |home |in )?(?:to|with|in with) (.+)$", { "home" }, Rank.CORE),
    Rule("^(?:am|is|are) (?:originally )?from (.+)$", { "origin" }, Rank.FAMILY),
    Rule("^(?:grew up|was brought up) (?:in|on|near) (.+)$", { "childhood" }, Rank.FAMILY),
    Rule("^(?:was|were) born (?:on|in) (.*(?:\\d|january|february|march|april|may|june|july|august|september|october|november|december).*)$", { "birthday" }, Rank.CORE),
    Rule("^(?:was|were) born in (.+)$", { "birthplace" }, Rank.FAMILY),
    Rule("^(?:work|works|am working|is working) as (.+)$", { "job" }, Rank.CORE),
    Rule("^(?:am|is) (?:an? )((?:[\\p{L}-]+ ){0,3}(?:${jobWords.joinToString("|")}))(?: (?:at|in|for|with) .+)?$", { "job" }, Rank.CORE),
    Rule("^(?:am|is) (retired|self-employed|unemployed|freelance)$", { "job" }, Rank.CORE),
    Rule("^(?:work|works) (?:at|for|in) (.+)$", { "workplace" }, Rank.CORE) { !figurative.containsMatchIn(it) },
    Rule("^(?:study|studies|am studying|is studying|am reading|is reading) (?!for |hard|a (?:book|novel)|about |the )(.+ (?:at|with) .+)$", { "study" }, Rank.CORE),
    Rule("^(?:study|studies|am studying|is studying) (?!for my|for an? (?:exam|test)|hard|with )(.+)$", { "study" }, Rank.CORE),
    Rule("^(?:am|is) an? ((?:[\\p{L}-]+ ){0,3}student(?: (?:at|in|of) .+)?)$", { "study" }, Rank.CORE),
    Rule("^(?:go|goes) to (.*\\b(?:university|uni|school|college|academy|primary|nursery)\\b.*)$", { "study" }, Rank.FAMILY),
    Rule("^(?:am|is) (?:an? )?(?:strict |also )?(vegetarian|vegan|pescatarian)$", { "diet" }, Rank.CORE),
    Rule("^(?:am|is) (?:an? )?(?:also )?(coeliac|teetotal|lactose intolerant|gluten[- ]intolerant)$", { "diet/${key(it.groupValues[1])}" }, Rank.CORE),
    Rule("^(?:am|is) (?:\\w+ )?(?:allergic|intolerant) to (.+)$", { "allergy/${key(it.groupValues[1])}" }, Rank.CORE),
    Rule("^(?:have|has)(?: got)? an? (.+) (?:allergy|intolerance)$", { "allergy/${key(it.groupValues[1])}" }, Rank.CORE),
    Rule("^(?:cannot|do not|does not|never) (?:eat|drink|have) (.+)$", { "diet/${key(it.groupValues[1])}" }, Rank.CORE) { !vagueStart.containsMatchIn(it) },
    Rule("^(?:prefer|prefers) (.+)$", { "prefer/${key(it.groupValues[1].replace(Regex("\\b(?:to|over|rather than)\\b"), " "))}" }, Rank.TASTE) { !vagueStart.containsMatchIn(it) },
    Rule(
        "^(?:(?:absolutely|really|quite|do|does|also|totally|completely) )*(?:love|loves|like|likes|enjoy|enjoys|adore|adores|hate|hates|dislike|dislikes|detest|detests|loathe|loathes|" +
            "cannot (?:stand|bear)|do not (?:really )?(?:like|enjoy)|does not (?:really )?(?:like|enjoy)|(?:am|is) (?:(?:a )?(?:big|huge|massive) fan of|(?:really )?(?:into|keen on|fond of|scared of|afraid of|terrified of|obsessed with|mad about))) (.+)$",
        { "like/${key(it.groupValues[1])}" }, Rank.TASTE,
    ) { !vagueStart.containsMatchIn(it) },
    Rule("^(?:can )?(?:speak|speaks) ((?:fluent |some |a little |a bit of |basic )?.+)$", { "speaks/${key(it.groupValues[1])}" }, Rank.FAVOURITE) { "language" in topics(it) },
    Rule("^(?:play|plays) ((?:the )?.+)$", { "plays/${key(it.groupValues[1])}" }, Rank.TASTE) { value -> topics(value).any { it in listenable } || Regex("\\bfor (?-i:\\p{Lu})").containsMatchIn(value) },
    Rule("^(?:support|supports) ((?-i:\\p{Lu})[\\p{L} ]+)$", { "team" }, Rank.TASTE),
    Rule("^(?:drive|drives) (an? (?!hard|bargain).+)$", { "car" }, Rank.TASTE),
    Rule("^(?:am|is|are|got) (?:now |happily )?(married|engaged|divorced|single|widowed|separated)(?: to .+)?$", { "marital" }, Rank.FAMILY),
)
private val attribute = pattern(
    "^((?:(?:shoe|dress|shirt|collar|ring|hat|waist) size|height|blood (?:type|group)|(?:car )?registration|number plate|star sign|car|bike|phone|laptop|" +
        "gp surgery|gp practice|surgery|school|university|college|(?:football |rugby )?team|postcode|address|(?:home )?address|commute|day off|" +
        "nickname|middle name|surname|job|degree|course|major|first language)) (?:is|are) (.+)$",
)
private val dropped = pattern("^(?:do not|does not|am not|is not|are not|have not|no longer|am no longer|is no longer|are no longer|have stopped|has stopped) (.+?)(?: any ?more| any longer| now)?$")

/**
 * Finds lasting facts in the owner's own words, by rule. Anything that does not clearly match a rule is
 * left alone, because a wrong memory is worse than a missing one.
 */
internal class FactFinder(private val people: KnownPeople, private val today: LocalDate) {
    /** @property relation The index term for "sister" and so on, when the owner used one. */
    private class Subject(val lead: String, val keys: List<String>, val person: Person?, val relation: String? = null)

    private val me = Subject("I", listOf("me"), null)

    fun find(ownerText: String): List<Fact> {
        val text = evenCase(tidy(ownerText))
        if (joking.containsMatchIn(text) || holdsSecret(text) || withoutDontSave(text) != null) return emptyList()
        val found = mutableListOf<Fact>()
        var latest: Subject? = null
        for (sentence in Regex("[^.!?\\n]+(?:\\.(?=\\S)[^.!?\\n]+)*[.!?]*").findAll(text).map { it.value.trim() }) {
            if (sentence.endsWith("?") || unsure.containsMatchIn(sentence) || reported.containsMatchIn(sentence)) continue
            val opening = fillers.replace(sentence.trim(' ', '.', '!'), "")
            if (question.containsMatchIn(opening) || tagQuestion.containsMatchIn(opening)) continue
            for (part in opening.split(breaks)) {
                var clause = fillers.replace(part.trim(), "")
                for ((from, to) in expansions) clause = from.replace(clause, to)
                while (trailers.containsMatchIn(clause)) clause = trailers.replace(clause, "")
                val (subject, predicate) = split(clause, latest) ?: continue
                latest = subject
                if (predicate.isEmpty()) continue
                read(subject, predicate)?.let(found::add)
            }
        }
        return found.filter { it.text == null || it.text.length <= MAX_LEARNED }
    }

    /** For "remember that…", where the owner has already decided it matters. Keeps their words. */
    fun told(statement: String): List<Fact> {
        val text = evenCase(tidy(statement)).trim(' ', ',', ':').trimEnd('.')
        val found = find(text)
        val parts = text.split(breaks).size
        // Separate facts must stay separate, so that replacing one later leaves the others alone.
        if (parts > 1 && found.size == parts && found.all { it.text != null }) return found
        val known = found.singleOrNull().takeIf { parts == 1 }
        val past = Regex("\\b(?:was|were|went|had|did|got|met|bought|left|gave|took|\\p{L}{2,}ed)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val annual = Regex("\\b(?:birthday|anniversary)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val pinned = if (annual) pinAnnualDate(text, today) else pinDates(text, today, plan = !past, once = oneOff.containsMatchIn(text))
        val kept = capitaliseDates(pinned).replaceFirstChar(Char::uppercase)
        val named = (known?.people.orEmpty() + namesIn(kept)).distinctBy { it.name.lowercase() }
        if (known != null) return listOf(Fact(kept, known.slots, known.rank, named, known.retracts))
        val aboutOwner = Regex("^(?:I|I'm|I've|My|We|Our)\\b").containsMatchIn(kept) && !mentionsDate(kept)
        return listOf(Fact(kept, emptyList(), if (aboutOwner) Rank.TOLD else Rank.OTHER, named))
    }

    private fun split(clause: String, latest: Subject?): Pair<Subject, String>? {
        Regex("^(?:I|we) (?=\\w)", RegexOption.IGNORE_CASE).find(clause)?.let {
            val lead = if (it.value.startsWith("w", true)) "We" else "I"
            return Subject(lead, me.keys, null) to clause.substring(it.range.last + 1)
        }
        related.find(clause)?.let { match ->
            val rest = clause.substring(match.range.last + 1).trim()
            val relation = term(match.groupValues[2].lowercase())
            val name = match.groupValues[3].takeIf { it.isNotEmpty() }?.removeSuffix("'s")?.let(::capitalise)
                ?: people.named(relation).singleOrNull()
            val lead = "My ${match.groupValues[1].lowercase()}${match.groupValues[2].lowercase()}" + if (name != null) " $name" else ""
            val subject = Subject(lead, listOfNotNull(name?.lowercase(), relation), name?.let { Person(it, match.groupValues[2].lowercase()) }, relation)
            return subject to if (rest.startsWith("'s ")) "'s " + rest.drop(3) else rest
        }
        if (Regex("^my ", RegexOption.IGNORE_CASE).containsMatchIn(clause)) return me to "'s " + clause.drop(3)
        pronoun.find(clause)?.let { return (latest ?: return null) to clause.substring(it.range.last + 1) }
        if (latest != null && Regex("^(?:$VERB)\\b", RegexOption.IGNORE_CASE).containsMatchIn(clause)) return latest to clause
        isMyRelation.find(clause)?.let { match ->
            val name = capitalise(match.groupValues[1])
            if (term(name.lowercase()) in emptyWords || name.lowercase() in emptyWords || topics(name).isNotEmpty()) return null
            val relation = term(match.groupValues[3].lowercase())
            val lead = "My ${match.groupValues[2].lowercase()}${match.groupValues[3].lowercase()}"
            return Subject(lead, listOf(relation), Person(name, match.groupValues[3].lowercase()), relation) to "is called $name"
        }
        everyoneCalls.find(clause)?.let { return me to "'s name is ${it.groupValues[1]}" }
        // A bare name counts only when the owner has already said who it is.
        val name = Regex("^([\\p{L}-]+)(?:'s)? ").find(clause)?.groupValues?.get(1) ?: return null
        if (!people.knows(name)) return null
        val known = capitalise(name)
        val relation = people.relationOf(name)
        val lead = if (relation != null) "My $relation $known" else known
        val rest = clause.substring(name.length)
        val only = relation?.let(::term)?.takeIf { people.named(it).size == 1 }
        return Subject(lead, listOfNotNull(name.lowercase(), only), Person(known, relation)) to
            if (rest.startsWith("'s ")) rest else rest.trim()
    }

    private fun read(subject: Subject, spoken: String): Fact? {
        val predicate = Regex("^(?:(?:just|now|also|still|currently|actually|recently|finally) )+", RegexOption.IGNORE_CASE).replace(spoken, "")
            .replace(Regex("^(have|has) (?:just|recently|finally) ", RegexOption.IGNORE_CASE), "$1 ")
        if (predicate.startsWith("'s ")) return readBelonging(subject, predicate.drop(3))
        val people = listOfNotNull(subject.person)
        fun fact(text: String, slot: String?, rank: Int, also: List<Person> = emptyList()) =
            Fact(text, slot?.let { name -> subject.keys.map { "$it/$name" } }.orEmpty(), rank, people + also)

        called.find(predicate)?.let { match ->
            val relation = subject.relation ?: return null
            val name = names(match.groupValues[1]) ?: return null
            val lead = subject.person?.let { subject.lead.removeSuffix(" ${it.name}") } ?: subject.lead
            return naming(lead, relation, name)
        }
        hasCalled.find(predicate)?.let { match ->
            val name = capitalise(match.groupValues[3])
            if (subject.keys == me.keys) {
                return naming("My ${match.groupValues[1].lowercase()}${match.groupValues[2].lowercase()}", term(match.groupValues[2].lowercase()), name)
            }
            return fact("${subject.lead} $predicate", null, Rank.FAMILY, listOf(Person(name, null)))
        }
        plan(subject, predicate)?.let { return it }
        if (passing.containsMatchIn(predicate) || predicate.split(' ').size > 14) return null
        for (rule in rules) {
            val match = rule.pattern.find(predicate) ?: continue
            if (!rule.allows(match.groupValues[1])) return null
            if (mentionsDate(match.groupValues[1]) && rule.rank == Rank.TASTE) return null
            val slot = rule.slot(match)
            if (slot.endsWith("/")) return null
            val rank = if (subject.keys == me.keys) rule.rank else maxOf(rule.rank, Rank.FAVOURITE)
            return fact("${subject.lead} ${places(slot, match.groupValues[1], predicate)}", slot, rank)
        }
        dropped.find(predicate)?.let { match ->
            val was = "${if (predicate.startsWith("am", true)) "am " else if (predicate.startsWith("is", true)) "is " else ""}${match.groupValues[1]}"
            val rule = rules.firstNotNullOfOrNull { rule -> rule.pattern.find(was)?.let { rule to it } } ?: return null
            val value = terms(rule.second.groupValues[1]).toSet()
            if (value.isEmpty()) return null
            return Fact(null, subject.keys.map { "$it/${rule.first.slot(rule.second)}" }, Rank.OTHER, people, value)
        }
        if (hasSome.containsMatchIn(predicate)) {
            return fact("${subject.lead} $predicate", "has/${key(predicate).filter { !it.isDigit() }}", if (subject.keys == me.keys) Rank.FAMILY else Rank.FAVOURITE)
        }
        val habitual = habit.containsMatchIn(predicate) && Regex("^(?:am|is|are|was|were|wanted|thought|knew|had|have|has)\\b", RegexOption.IGNORE_CASE).containsMatchIn(habit.replaceFirst(predicate, "").trim()).not()
        if (habitual) {
            val doing = terms(clockTime.split(habit.replace(predicate, " "))[0]).take(2)
            if (doing.isEmpty()) return null
            // "I get up at six" then "I get up at seven" is a change. Two different weekdays need not be.
            val slot = if (clockTime.containsMatchIn(predicate)) "routine/${doing.joinToString("+")}" else null
            return fact(capitaliseDates("${subject.lead} $predicate"), slot, Rank.ROUTINE)
        }
        return null
    }

    private fun naming(lead: String, relation: String, name: String): Fact {
        val slot = if (relation in oneOnly) "$relation/name" else "$relation/name/${name.lowercase()}"
        return Fact("$lead is called $name", listOf(slot), Rank.FAMILY, listOf(Person(name, lead.substringAfterLast(' '))))
    }

    /** "My sister's name is…", "my favourite film is…", "my interview is on…". */
    private fun readBelonging(subject: Subject, belonging: String): Fact? {
        val own = subject.keys == me.keys
        val lead = if (own) "My" else "${subject.lead}'s"
        val people = listOfNotNull(subject.person)
        fun fact(text: String, slot: String, rank: Int, also: List<Person> = emptyList()) =
            Fact(text, subject.keys.map { "$it/$slot" }, rank, people + also)

        if (own) myName.find("my $belonging")?.let { match ->
            return names(match.groupValues[1])?.let { fact("My name is $it", "name", Rank.NAME) }
        }
        if (!own) Regex("^name is ([\\p{L}'-]+(?: [\\p{L}'-]+){0,2})$", RegexOption.IGNORE_CASE).find(belonging)?.let {
            return read(subject, "is called ${it.groupValues[1]}")
        }
        if (Regex("\\b(?:is|are) not\\b", RegexOption.IGNORE_CASE).containsMatchIn(belonging)) return null
        birthday.find(belonging)?.let { match ->
            val date = pinAnnualDate(match.groupValues[1], today)
            if (!Regex("\\d").containsMatchIn(date)) return null
            val words = if (date.startsWith("on ")) date else "on $date"
            return fact(capitaliseDates("$lead birthday is $words"), "birthday", if (own) Rank.CORE else Rank.FAVOURITE)
        }
        favourite.find(belonging)?.let { match ->
            if (passing.containsMatchIn(belonging) || vagueStart.containsMatchIn(match.groupValues[2])) return null
            return fact("$lead favourite ${match.groupValues[1]} is ${match.groupValues[2]}", "favourite/${key(match.groupValues[1])}", Rank.FAVOURITE)
        }
        Regex("^($DESCRIBED)($RELATION) is called ([\\p{L}'-]+)$", RegexOption.IGNORE_CASE).find(belonging)?.takeIf { !own }?.let { match ->
            val name = names(match.groupValues[3]) ?: return null
            return fact("$lead ${match.groupValues[1]}${match.groupValues[2]} is called $name", "${term(match.groupValues[2].lowercase())}/name", Rank.OTHER, listOf(Person(name, null)))
        }
        datedEvent.find(belonging)?.let { match ->
            val event = match.groupValues[1]
            if (eventName.containsMatchIn(event) && mentionsDate(belonging)) {
                val annual = Regex("anniversary", RegexOption.IGNORE_CASE).containsMatchIn(event)
                val pinned = if (annual) pinAnnualDate(belonging, today) else pinDates(belonging, today, plan = true)
                return fact(capitaliseDates("$lead $pinned"), "event/${key(event)}", if (annual) Rank.FAMILY else Rank.OTHER)
            }
        }
        if (passing.containsMatchIn(belonging) || belonging.split(' ').size > 14) return null
        attribute.find(belonging)?.let { match ->
            if (vagueStart.containsMatchIn(match.groupValues[2]) || Regex("^(?:an?|the|my|in|at|being|getting|\\w+ing|broken|dead|too|very|so|really|great|terrible|awful)\\b", RegexOption.IGNORE_CASE).containsMatchIn(match.groupValues[2]) && !match.groupValues[1].matches(pattern("(?:my )?(?:car|bike|phone|laptop)"))) return null
            if (match.groupValues[1].matches(pattern("car|bike|phone|laptop")) && !Regex("^an? \\p{Lu}").containsMatchIn(match.groupValues[2])) return null
            return fact("$lead $belonging", "attribute/${key(match.groupValues[1])}", if (own) Rank.TASTE else Rank.OTHER)
        }
        return null
    }

    private fun plan(subject: Subject, predicate: String): Fact? {
        if (!mentionsDate(predicate) || Regex("\\b(?:was|were|went|had|did)\\b", RegexOption.IGNORE_CASE).containsMatchIn(predicate)) return null
        if (habit.containsMatchIn(predicate) || passing.containsMatchIn(predicate) || predicate.split(' ').size > 20) return null
        val event = eventName.containsMatchIn(predicate)
        val booked = event && Regex("^(?:have|has)(?: got)? (?:an?|my|our|the|another) ", RegexOption.IGNORE_CASE).containsMatchIn(predicate)
        val going = travels.containsMatchIn(predicate) || goingTo.containsMatchIn(predicate) && (event || farDate.containsMatchIn(predicate))
        if (!booked && !going) return null
        val text = capitaliseDates("${subject.lead} ${pinDates(predicate, today, plan = true)}")
        return Fact(text, emptyList(), Rank.OTHER, (listOfNotNull(subject.person) + namesIn(text)).distinctBy { it.name.lowercase() })
    }

    /** Speech recognition may leave a place in lower case. */
    private fun places(slot: String, value: String, predicate: String): String {
        if (slot !in setOf("home", "origin", "childhood", "birthplace") || value != value.lowercase()) return predicate
        val place = value.split(' ').joinToString(" ") { if (it in emptyWords || it in commonNouns) it else it.replaceFirstChar(Char::uppercase) }
        return predicate.removeSuffix(value) + place
    }

    private fun names(value: String): String? {
        val words = value.split(' ').takeWhile { it.lowercase() !in setOf("and", "but", "who", "by", "because", "so", "he", "she", "with") }
        if (words.isEmpty() || words.size > 3) return null
        if (words[0].lowercase() in emptyWords || words[0].lowercase() in setOf("not", "spelt", "spelled", "a", "bad", "names")) return null
        return words.joinToString(" ", transform = ::capitalise)
    }
}

private const val MAX_LEARNED = 160
private val commonNouns = "flat house street road village town city farm boat caravan bungalow cottage big small new old north south east west middle nowhere centre countryside seaside parents mum dad friends family girlfriend boyfriend wife husband partner".split(' ').toSet()

internal fun capitalise(name: String) = name.split(' ').joinToString(" ") { word ->
    if (word == word.lowercase()) word.replaceFirstChar(Char::uppercase) else word
}

/** Some recognisers shout. Sentence case keeps the rules and the saved text readable. */
internal fun evenCase(text: String): String {
    val even = if (text.any(Char::isLetter) && text == text.uppercase() && text.length > 4) text.lowercase() else text
    return Regex("\\bi(?=\\b(?!\\.))").replace(even, "I")
}

private val notNames = (monthAndDayWords() + setOf(
    "i", "i'm", "i've", "i'd", "i'll", "the", "my", "our", "we", "we're", "we've", "netflix", "gp", "mot", "wi-fi", "wifi", "tv", "uk", "usa", "nhs",
))

private fun monthAndDayWords() = setOf(
    "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
    "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "mondays", "tuesdays", "wednesdays",
    "thursdays", "fridays", "saturdays", "sundays", "christmas", "easter",
)
private const val NAME = "(?-i:\\p{Lu}[\\p{L}-]+)"

/** Capitals alone also mark places, films and brands, so a name needs a word beside it that people attract. */
private const val NAME_FIRST = "^($NAME)(?='s |(?: $NAME)* (?:$VERB|and|wants?|sent|gave|borrowed|owes|recommended|cooked|makes?|needs?|said|lent|helped|told)\\b)"
private val nameFirst = pattern(NAME_FIRST)
private val nameInText = pattern(
    "$NAME_FIRST|" +
        "\\b(?:with|and|called|named|by|for|told|asked|met|saw|meeting|seeing|visit|visiting|helped?|lent|owe|gave|promised|through|into|watched|like|" +
        "(?:engaged|married|related|close|talked|spoke|lent .{1,30}|gave .{1,30}|sold .{1,30}) to) ($NAME)|\\b($NAME)(?='s\\b)",
)
private val relationThenName = Regex("\\b(?:[Mm]y|[Oo]ur) (?:$DESCRIBED)($RELATION) (\\p{Lu}[\\p{L}-]+)")

/** The words that [nameInText] wants right before a name. */
private val beforeNames = ("with and called named by for told asked met saw meeting seeing visit visiting help helped lent owe gave promised through into " +
    "watched like to").split(' ').toSet()

/** Whether [nameInText] or [relationThenName] can find a name after the first word of [text]. It is much quicker than they are. */
internal fun mayName(text: String): Boolean {
    var mine: Boolean? = null
    for (i in 1 until text.length) {
        if (!text[i].isUpperCase() || text[i - 1].isLetterOrDigit()) continue
        var end = i + 1
        while (end < text.length && (text[end].isLetter() || text[end] == '-')) end++
        if (end < text.length && (text[end] == '\'' || text[end] == '’')) return true
        if (text[i - 1] != ' ') continue
        var from = i - 1
        while (from > 0 && text[from - 1].isLetter()) from--
        if (text.substring(from, i - 1).lowercase() in beforeNames) return true
        if (mine ?: (text.contains("my ", ignoreCase = true) || text.contains("our ", ignoreCase = true)).also { mine = it }) return true
    }
    return false
}

/** People a sentence names, judged by capitals and by the words before them. */
internal fun namesIn(text: String): List<Person> {
    if (!mayName(text) && (text.firstOrNull()?.isUpperCase() != true || !nameFirst.containsMatchIn(text))) return emptyList()
    val relations = relationThenName.findAll(text).associate { it.groupValues[2] to term(it.groupValues[1].lowercase()) }
    val found = relations.map { (name, relation) -> Person(name, relation) } + nameInText.findAll(text).mapNotNull { match ->
        val name = match.groupValues.drop(1).first { it.isNotEmpty() }
        val lower = name.lowercase()
        // Every sentence starts with a capital, so an opening word must not be an ordinary one.
        val ordinary = lower in notNames || lower in emptyWords || match.range.first == 0 && topics(lower).isNotEmpty()
        if (ordinary) null else Person(name, relations[name])
    }
    return found.distinctBy { it.name }
}

private const val PART = "\\p{Lu}[\\p{L}'’-]*\\p{L}"
private const val WHOLE = "$PART(?: $PART){0,3}"
private val relationIsCalled = Regex("\\b(?:[Mm]y|[Oo]ur) (?:$DESCRIBED)(?:$RELATION)(?:['’]s (?:full )?name)?(?:(?: is|['’]s| was)(?: called| named)?|,| called| named)? ($WHOLE)")
private val theyAreMy = Regex("(?<![\\p{L}] )\\b($WHOLE) (?:is|was) (?:my|our) (?:$DESCRIBED)(?:$RELATION)\\b")
private val ownerIsCalled = Regex("\\b(?:[Mm]y (?:full )?name(?: is|['’]s)(?: (?:spelt|spelled|written|called))?|I(?: am|['’]m) called) ($WHOLE)")
private val animals = Regex("\\b(?:dog|cat|puppy|kitten|rabbit|hamster|horse|pony|parrot|tortoise|budgie|goldfish)\\b")

/** What comes after a first name in capitals, but is a firm, a place or a day. */
private val notSurnames = ("street road avenue lane square park bank group capital trading securities partners holdings ltd inc plc llp sachs stanley morgan university college school hospital " +
    "birthday party app project").split(' ').toSet()

/** A name without what only follows it with a capital letter: "Priya Shah Monday" is Priya Shah. */
private fun nameOnly(words: String): String = words.split(' ').let { all -> all.take(1) + all.drop(1).takeWhile { it.lowercase() !in notNames && it.lowercase() !in emptyWords } }.joinToString(" ")

/** Everyone in [text] of whom the owner says who they are, by the whole name that it gives. Pets are none. */
internal fun relativesIn(text: String): List<String> = (relationIsCalled.findAll(text) + theyAreMy.findAll(text)).filterNot { animals.containsMatchIn(it.value) }
    .map { nameOnly(it.groupValues[1]) }.filter { name -> name.substringBefore(' ').lowercase().let { it !in notNames && it !in emptyWords } }.distinct().toList()

/** The whole names that begin with [first] in [text]. */
internal fun fullNamesOf(first: String, text: String): List<String> {
    if (first !in text) return emptyList()
    return Regex("(?<![\\p{L}\\p{N}])${Regex.escape(first)}(?: $PART){1,3}").findAll(text).map { nameOnly(it.value.replace(Regex("['’]s$"), "")) }
        .filter { name -> ' ' in name && name.split(' ').drop(1).none { it.lowercase() in notSurnames } }.distinct().toList()
}

/** Whether [first] begins the name of a firm, a place or an app in [text]. */
internal fun isFirm(first: String, text: String): Boolean =
    first in text && Regex("(?<![\\p{L}\\p{N}])${Regex.escape(first)}(?: $PART){1,3}").findAll(text).any { found -> found.value.split(' ').drop(1).any { it.lowercase() in notSurnames } }

/** What the owner says they are called themselves, when it is a whole name or a first one. */
internal fun ownerNameIn(text: String): String? = ownerIsCalled.find(text)?.let { nameOnly(it.groupValues[1]) }

private val swaps = listOf(
    "I am" to "you are", "I'm" to "you're", "I've" to "you've", "I'd" to "you'd", "I'll" to "you'll", "I was" to "you were",
    "am I" to "are you", "was I" to "were you", "we are" to "you are", "we're" to "you're", "we've" to "you've",
    "myself" to "yourself", "ourselves" to "yourselves", "mine" to "yours", "ours" to "yours",
    "my" to "your", "our" to "your", "I" to "you", "we" to "you", "me" to "you", "us" to "you",
).associate { (from, to) -> from.lowercase() to to }
private val swapped = Regex("\\b(?:${swaps.keys.sortedByDescending { it.length }.joinToString("|")})\\b", RegexOption.IGNORE_CASE)
private val lowerOpening = setOf("the", "a", "an", "there", "it", "its", "his", "her", "their", "that", "this", "some", "all")

/** Turns the owner's words round so Jarvis can say them: "I live in Leeds" becomes "you live in Leeds". */
internal fun spokenBack(text: String): String {
    val turned = swapped.replace(text.trim().removeSuffix(".")) { match ->
        // "US" and a lone capital "ME" are not pronouns.
        if (match.value.length == 2 && match.value == match.value.uppercase() && match.value !in setOf("I'")) match.value else swaps.getValue(match.value.lowercase())
    }
    val opening = turned.substringBefore(' ')
    return if (opening.lowercase() in lowerOpening) opening.lowercase() + turned.drop(opening.length) else turned
}

/**
 * A memory as a sentence that the language model can repeat to the owner. Small models copy the wording they
 * are given, so "My cat is called Biscuit" would come back as if the cat were Jarvis's.
 */
internal fun toldToOwner(text: String): String = spokenBack(text).trimEnd('.').replaceFirstChar { it.uppercase() } + "."

private val ownerNamed = pattern("^(?:Your (?:\\w+ )?name(?: is|['’]s)|You(?: are|['’]re) (?:called|named|known as)|You go by|(?:[\\p{L}' ]+ )?calls? you) ")

/** Whether [told], worded as Jarvis would say it, is about what the owner is called. */
internal fun namesOwner(told: String) = ownerNamed.containsMatchIn(told)

/** [told], which names the owner, as a sentence about the owner. A small model takes "Your name is Rowan" for its own name. */
internal fun aboutOwner(told: String): String =
    told.replace(pattern("\\byou(?: are|['’]re)\\b"), "the owner is").replace(pattern("\\byou go\\b"), "the owner goes").replace(pattern("\\byour\\b"), "the owner's").replace(pattern("\\byou\\b"), "the owner").replaceFirstChar { it.uppercase() }
