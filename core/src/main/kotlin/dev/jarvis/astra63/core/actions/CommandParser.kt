package dev.jarvis.astra63.core.actions

import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// Understands commands with fixed rules and no language model. A pattern must account for every word,
// so "tell me about the torch relay" and "how do alarms work?" fall through to the language model.

private const val SET = "(?:set|sat|said|sent|sets|start|create|make|put|do|get|give|begin|add|run|schedule)(?: up| on| me| us)?"

/** "Set", "I need" and "have", but not "I set" or "I have", which are not requests. */
private const val ASK = "(?:$SET|have|i need|i want|id like)"
private const val CANCEL = "(?:cancel|cancelled|cansel|council|counsel|delete|remove|clear|get rid of|scrap|bin|drop|disable|unset)"
private const val QUIET = "(?:stop|turn off|switch off|shut off|turn of|end|kill|silence|dismiss)"
private const val TIMER = "(?:timer|timers|countdown)"
private const val TIMER_MISHEARD = "(?:time|times|timing|tima|timor|taimer|tamer|timber|timbre|tire|tyre|thymer|time her|time or|tie mer|tie mar)"
private const val ALARM = "(?:alarm clock|alarm call|alarm|alarms)"
private const val ALARM_MISHEARD = "(?:lamb|llama|larm|elam|alam|arm|allarm|alarmed|along|harm|long)"
private const val REMINDER = "(?:reminder|reminders|remainder|remainders)"
private const val ON_OFF = "(on|off|of)"
private const val SWITCH = "(?:turn|switch|put|flick|flip|toggle|turned|tern)"

private val articles = setOf("a", "an", "the", "my", "another", "new", "me", "1", "quick", "up", "this", "that")

/** The words that introduce a name, as in "a timer for the pasta" or "an alarm called gym". */
private val naming = listOf(
    listOf("and", "call", "it"), listOf("and", "name", "it"), listOf("and", "label", "it"), listOf("with", "the", "label"),
    listOf("labelled"), listOf("labeled"), listOf("called"), listOf("named"), listOf("saying"), listOf("for"), listOf("to"),
    listOf("about"), listOf("so", "i", "can"),
)

private val lead = listOf(
    "hey", "hi", "hello", "ok", "okay", "oi", "right", "so", "um", "uh", "er", "erm", "and", "now", "then", "please", "actually",
    "just", "quickly", "alright", "saraswati", "jarvis", "javis", "jervis", "charvis", "travis", "could you", "can you", "would you",
    "will you", "can we", "could we", "would you mind", "do me a favour and", "id like you to", "i would like you to",
    "i want you to", "i need you to", "go ahead and", "lets", "let us",
).map { it.split(' ') }.sortedByDescending { it.size }

/** "I want to set a timer" is a request. "I need to call Mum" is only something the owner said. */
private val wishes = listOf("can i", "could i", "may i", "i want to", "i need to", "id like to", "i would like to").map { it.split(' ') }
private val wished = setOf("set", "start", "create", "make", "add", "have", "get", "cancel", "open", "turn", "switch")
private val trail = listOf(
    "please", "thanks", "thank you", "cheers", "mate", "saraswati", "jarvis", "right now", "now", "for me", "if you can", "will you",
    "would you", "can you", "if you dont mind", "ok", "okay", "asap", "straight away",
).map { it.split(' ') }.sortedByDescending { it.size }

/** After these, Saraswati is the goddess, a song or a place, as in "remind me about Saraswati". */
private val towards = setOf("about", "of", "to", "for", "with", "by", "and", "or", "the", "goddess", "call", "called", "named", "play", "open", "from", "in", "on", "at", "near")

/** Removes "hey Saraswati, could you…" and "…please". */
internal fun Spoken.plain(): Spoken {
    var rest = this
    while (true) {
        val prefix = lead.firstOrNull { it.size < rest.size && rest.tokens.subList(0, it.size) == it }
            ?: wishes.firstOrNull { it.size < rest.size && rest.tokens.subList(0, it.size) == it && rest.tokens[it.size] in wished } ?: break
        rest = rest.slice(prefix.size)
    }
    while (true) {
        val suffix = trail.firstOrNull { it.size < rest.size && rest.tokens.takeLast(it.size) == it } ?: break
        val before = rest.tokens[rest.size - suffix.size - 1]
        if (suffix.last() == "now" && before == "from" || suffix.last() == "saraswati" && before in towards) break
        rest = rest.slice(0, rest.size - suffix.size)
    }
    return rest
}

private val compiled = ConcurrentHashMap<String, Regex>()
private fun Spoken.match(pattern: String) = compiled.getOrPut(pattern) { Regex(pattern) }.matchEntire(text)
private fun Spoken.group(match: MatchResult, index: Int) =
    match.groups[index]?.takeIf { it.value.isNotBlank() }?.let { slice(it.range) } ?: slice(0, 0)

/** What the owner's words ask for at [now], or null when they are not a command. */
internal fun understand(ownerText: String, now: ZonedDateTime): Meaning? = Spoken.of(ownerText).plain().meaning(now)

private fun Spoken.meaning(now: ZonedDateTime): Meaning? {
    if (size == 0 || size > 40) return null
    return single(now) ?: twoAtOnce(now)
}

private fun Spoken.single(now: ZonedDateTime): Meaning? = whileRinging() ?: repeating() ?: cancel() ?: timeLeft() ?: show() ?: timer(now)
    ?: wake(now) ?: alarm(now) ?: reminder(now) ?: torch() ?: volume() ?: media() ?: panel() ?: clock() ?: outOfScope() ?: open()

private fun Spoken.twoAtOnce(now: ZonedDateTime): Meaning? {
    for (at in tokens.indices.filter { tokens[it] == "and" || tokens[it] == "then" }) {
        val first = slice(0, at).plain().takeIf { it.size > 0 }?.single(now) ?: continue
        val second = slice(at + 1).plain().takeIf { it.size > 0 }?.single(now) ?: continue
        if (first.certain && second.certain) return Refusal("I can only do one thing at a time. Tell me the first one.")
    }
    return null
}

private val Meaning.certain get() = when (this) {
    is Command.OpenApp -> sure
    is Command.Media -> sure
    is Command.TimeLeft -> sure
    is Command.Snooze -> sure
    Command.StopRinging -> false
    else -> true
}

// ---- Timers, alarms and reminders ----

private class Slots(val time: SpokenWhen?, val label: Spoken?)

private fun Spoken.name(): Spoken? {
    val intro = naming.firstOrNull { it.size < size && tokens.subList(0, it.size) == it } ?: return null
    var start = intro.size
    while (start < size - 1 && tokens[start] in setOf("the", "my", "a", "an", "some")) start++
    return slice(start).takeIf { it.size <= 8 }
}

private val neverInNames = setOf("remind", "timer", "alarm", "reminder", "wake", "set", "another", "minus")

private val wakingWords = setOf("wake me up", "wake me", "wake up", "get up", "get me up")

private fun Spoken.soundsLikeName() =
    text in wakingWords || tokens.none { it in neverInNames } && tokens.indices.none { tokens.spanAt(it) != null }

/** Splits "for 10 minutes for the pasta" or "called gym at 7" into a time and a name. Null if words are left over. */
private fun Spoken.slots(): Slots? {
    if (size == 0) return Slots(null, null)
    for (from in 0 until size) {
        val time = tokens.whenAt(from, bare = true) ?: continue
        val before = slice(0, from)
        val after = slice(time.end)
        // "timer four ten minutes" is "timer for ten minutes", heard wrongly.
        val nothingBefore = before.tokens.all { it in setOf("4", "2", "for", "of", "to", "at", "with", "like", "say", "roughly", "around") }
        val nameBefore = if (nothingBefore) null else before.name() ?: continue
        val nameAfter = if (after.size == 0) null else after.name() ?: continue
        if (nameBefore != null && nameAfter != null) continue
        if (listOfNotNull(nameBefore, nameAfter).any { !it.soundsLikeName() }) continue
        return Slots(time.value, nameBefore ?: nameAfter)
    }
    val name = name() ?: return null
    // A number or a unit in the name means the time was not understood.
    val vague = name.tokens.any { it.first().isDigit() || it in setOf("minutes", "minute", "hours", "hour", "seconds", "few", "bit", "while") }
    if (vague && "and" in name.tokens) return null
    return Slots(null, name.takeUnless { vague })
}

private fun Spoken.withoutArticles(): Spoken {
    var from = 0
    while (from < size && tokens[from] in articles) from++
    return slice(from)
}

/** "pasta" fits in "a pasta timer". "to the" doesn't, as in "add 5 minutes to the timer". */
private fun Spoken.canPrecede() = size <= 3 && soundsLikeName() &&
    tokens.none { it in setOf("to", "for", "of", "on", "in", "and", "is", "was", "that", "if", "when", "with", "about", "not", "it", "more", "some", "enough", "any", "no") }

private val follow = setOf("for", "at", "to", "in", "on", "and", "called", "named", "with", "tomorrow", "tonight", "4", "2")

private fun Spoken.timer(now: ZonedDateTime): Meaning? {
    match("time (?:me )?(?:for )?(.+)")?.let { match ->
        val said = group(match, 1)
        said.tokens.spanAt(0)?.takeIf { it.end == said.size }?.let { return startTimer(SpokenWhen(after = it.value), null, now) }
    }
    val exact = match("(?:($ASK) )?((?:\\S+ )*?)$TIMER((?: \\S+)*)")
    val match = exact ?: match("($SET) ((?:\\S+ )*?)$TIMER_MISHEARD((?: \\S+)*)") ?: return null
    val asked = match.groups[1] != null
    val before = group(match, 2).withoutArticles()
    val after = group(match, 3)
    // "Set timers" and "can you make timers" ask about the feature.
    if (Regex(".*\\b(timers|times)\\b.*").matches(match.value)) return null

    var length: Span? = null
    var name: Spoken? = before.takeIf { it.size > 0 }
    for (at in 0 until before.size) {
        val span = before.tokens.spanAt(at) ?: continue
        length = span.value
        name = (before.slice(0, at) + before.slice(span.end)).takeIf { it.size > 0 }
        break
    }
    if (name?.canPrecede() == false) return null
    val slots = after.slots()
    if (slots == null) {
        if (exact == null || !asked || after.tokens.first() !in follow) return null
        if ("and" in after.tokens) return Refusal("I can only do one thing at a time. Tell me the first one.")
        return askLength(name)
    }
    val time = length?.let { SpokenWhen(after = it) } ?: slots.time
    if (length != null && slots.time != null) return null
    val label = name ?: slots.label
    if (time == null) {
        if (exact == null || !asked && size > 1) return null
        return askLength(label)
    }
    // "The kitchen timer 10 minutes" needs a verb. "Pasta timer, 10 minutes" does not need one, but it must be short.
    if (!asked && (name?.size ?: 0) > 2) return null
    if (exact == null && time.after == null) return null
    return startTimer(time, label, now)
}

private fun startTimer(time: SpokenWhen, label: Spoken?, now: ZonedDateTime): Meaning {
    val name = label?.original()
    val clock = time.clock
    if (time.after == null && clock != null) {
        val bare = !clock.definite && time.day == null && time.part == null
        // "A timer for 7 pm" is an alarm in all but name. "A timer for 7" is not clear enough.
        if (!bare || clock.minute != 0) return schedule(Use.Alarm, time, name, now)
        return Question("Is that ${lengthName(Duration.ofMinutes(clock.hour.toLong()))}?") { reply, later ->
            if (reply.isYes()) startTimer(SpokenWhen(after = Span(0, clock.hour * 60L)), label, later) else reply.length(label, later)
        }
    }
    val length = time.after?.length ?: return schedule(Use.Alarm, time, name, now)
    if (length.isZero || length.isNegative) return askLength(label)
    if (length > longest) return tooFar
    return Command.Set(AlertKind.Timer, Due.After(length), name)
}

private val longest = Duration.ofDays(366)
private const val TOO_MANY = 10_000_000L
private val tooFar = Refusal("That’s too far ahead. I can plan up to a year.")

private fun askLength(label: Spoken?): Question =
    Question("How long should the ${label?.let { it.original() + " " }.orEmpty()}timer be?") { reply, later -> reply.length(label, later) }

/** An answer to "how long?". A plain number means minutes. */
private fun Spoken.length(label: Spoken?, now: ZonedDateTime): Meaning? {
    val said = if (tokens.firstOrNull() in setOf("for", "4", "about", "make", "no")) slice(1) else this
    val minutes = said.tokens.singleOrNull()?.toLongOrNull()?.coerceAtMost(TOO_MANY)
    val span = if (minutes != null) Span(0, minutes * 60) else said.tokens.spanAt(0)?.takeIf { it.end == said.size }?.value
    return span?.let { startTimer(SpokenWhen(after = it), label, now) }
}

private fun Spoken.wake(now: ZonedDateTime): Meaning? {
    val match = match("(wake|woke|wait|way|weight|make|get) (?:me|us)( up| app)?((?: \\S+)*)")
        ?: match("(wake up call|wakeup call|wake up)()((?: \\S+)*)")
        ?: match("(?:$SET )(?:a )?(wake up call|wakeup call)()((?: \\S+)*)") ?: return null
    val exact = match.groupValues[1] == "wake"
    val rest = group(match, 3)
    if (!exact && match.groupValues[2].isEmpty() && !match.groupValues[1].startsWith("wake")) return null
    if (rest.size == 0) return if (exact && match.groupValues[2].isNotEmpty()) schedule(Use.Wake, SpokenWhen(), null, now) else null
    val slots = rest.slots()
        ?: return if (exact && rest.tokens.first() in setOf("in", "at", "by", "for")) schedule(Use.Wake, SpokenWhen(), null, now) else null
    return slots.time?.let { schedule(Use.Wake, it, slots.label?.original(), now) }
}

private fun Spoken.alarm(now: ZonedDateTime): Meaning? {
    val exact = match("(?:($ASK) )?((?:\\S+ )*?)$ALARM((?: \\S+)*)")
    val match = exact ?: match("($SET) ((?:\\S+ )*?)$ALARM_MISHEARD((?: \\S+)*)") ?: return null
    val asked = match.groups[1] != null
    val before = group(match, 2).withoutArticles()
    val after = group(match, 3)
    if ("alarms" in tokens) return null
    val slots = after.slots()

    var early: SpokenWhen? = null
    var name: Spoken? = before.takeIf { it.size > 0 }
    if (before.size > 0) before.tokens.whenAt(0, bare = true)?.let {
        early = it.value
        name = before.slice(it.end).takeIf { left -> left.size > 0 }
    }
    if (!asked && name != null || name?.canPrecede() == false) return null
    if (slots == null) {
        if (exact == null || !asked || after.tokens.first() !in follow) return null
        if ("and" in after.tokens) return Refusal("I can only do one thing at a time. Tell me the first one.")
        return schedule(Use.Alarm, SpokenWhen(), null, now)
    }
    val label = name ?: slots.label
    val waking = label?.text in wakingWords
    val time = listOfNotNull(early, slots.time).reduceOrNull { a, b -> b.completing(a) }
    if (time == null && (exact == null || !asked && size > 1)) return null
    return schedule(if (waking) Use.Wake else Use.Alarm, time ?: SpokenWhen(), label?.takeUnless { waking }?.original(), now)
}

private val aboutTheWorld = setOf("who", "what", "whats", "why", "how", "hows", "where", "which", "whose", "whether")
private val stillLabel = setOf("is", "are", "starts", "start", "begins", "opens", "closes", "ends", "leaves", "finishes")

private fun Spoken.reminder(now: ZonedDateTime): Meaning? {
    val verb = match("(remind|remained|reminded|rewind|remand|remined|reminding) (me|us|be|mean)((?: \\S+)*)")
    val noun = if (verb == null) match("($ASK )?((?:\\S+ )*?)$REMINDER((?: \\S+)*)") else null
    if (verb == null && noun == null) return null
    val exact = if (verb != null) verb.groupValues[1] == "remind" && verb.groupValues[2] in setOf("me", "us") else noun!!.groups[1] != null
    var rest = if (verb != null) group(verb, 3) else group(noun!!, 3)
    val later = rest.tokens.firstOrNull() == "later"
    if (later || rest.tokens.firstOrNull() == "again") rest = rest.slice(1)

    var early: SpokenWhen? = null
    if (noun != null) {
        if ("reminders" in tokens || "remainders" in tokens) return null
        val before = group(noun, 2).withoutArticles()
        if (before.size > 0) {
            val time = before.tokens.whenAt(0, bare = true)?.takeIf { it.end == before.size } ?: return null
            early = time.value
        }
        if (rest.size > 0 && rest.tokens.first() !in follow && rest.tokens.first() !in setOf("about", "that", "of") &&
            rest.tokens.whenAt(0) == null
        ) return null
    }
    if (rest.size == 0) {
        if (!exact) return null
        if (early != null) return schedule(Use.Reminder, early!!, null, now)
        if (later) return ask("When should I remind you?", Use.Reminder, SpokenWhen(), null)
        return Question("What should I remind you about, and when?") { reply, then ->
            val said = reply.original()
            understand("remind me $said", then) ?: understand("remind me to $said", then)
        }
    }
    if (rest.tokens.first() in aboutTheWorld) return null
    rest.match("(?:next (?:week|month|year)|some ?time(?: soon)?|soon|in a (?:bit|while|moment|minute or 2|few (?:minutes|hours|days|weeks)))(.*)")?.let {
        return ask("When exactly should I remind you?", Use.Reminder, SpokenWhen(), rest.group(it, 1).task()?.original())
    }

    // The time may come first, last, on both sides, or before "about".
    val first = if (rest.tokens.first() in setOf("of", "about")) null else rest.tokens.whenAt(0)
    val left = first?.let { rest.slice(it.end) } ?: rest
    val last = left.timeAtEnd(named = noun != null && left.tokens.firstOrNull() in setOf("called", "named"))
    val merged = when {
        first == null -> last?.first
        last == null -> first.value
        else -> last.first.joining(first.value)
    }
    val time = merged ?: first?.value ?: early
    val task = (if (last != null && (first == null || merged != null)) last.second else left).task()
    if (time == null) {
        // Jarvis has a clock, but it can't tell where the owner is or what has happened.
        rest.match("(.*?)(?:when|once|as soon as|after|before|next time) (?:i|im|we) (?:get|arrive|leave|finish|reach|am|at|see|go|come|wake)\\b(.*)")?.let {
            val job = rest.group(it, 1).takeIf { said -> said.size > 0 } ?: rest.tokens.indexOf("to").takeIf { at -> at >= 0 }?.let { at -> rest.slice(at) }
            return ask("I can only remind you at a time, not when something happens. What time should I use?", Use.Reminder, SpokenWhen(), job?.task()?.original())
        }
        if (!exact || rest.tokens.first() in setOf("about", "of", "that", "again") || rest.tokens.first() !in setOf("to", "2", "for") + follow) return null
        if (Regex("(?:to|2) .*").matches(rest.text) || noun != null) return ask("When should I remind you?", Use.Reminder, SpokenWhen(), task?.original())
        return null
    }
    // "Remind me that the train leaves at 5" needs the time in the wording as well.
    val whole = task != null && last != null && first == null && task.tokens.last() in stillLabel
    return schedule(Use.Reminder, time, (if (whole) rest.task() else task)?.original(), now)
}

private fun Spoken.task(): Spoken? {
    val from = if (tokens.firstOrNull() in setOf("to", "2", "too", "about", "that", "of", "for", "called", "named")) 1 else 0
    return slice(from).takeIf { it.size > 0 }
}

private val startsTime = setOf("at", "on", "by", "in", "around", "tomorrow", "today", "tonight", "this", "next", "the", "midday", "midnight", "noon")
private val notBeforeTime = setOf("for", "about", "of", "from", "until", "till", "since", "before", "after", "than", "or", "and", "between")

/** The time at the end of "call Mum at 5 tomorrow", or before "about", with the words around it. */
private fun Spoken.timeAtEnd(named: Boolean): Pair<SpokenWhen, Spoken>? {
    for (exactEnd in listOf(true, false)) for (from in 1 until size) {
        val word = tokens[from]
        if (tokens[from - 1] in notBeforeTime && !named) continue
        if (named && word == "for" && tokens.whenAt(from, bare = true)?.end == size) return tokens.whenAt(from, bare = true)!!.value to slice(0, from)
        if (word !in startsTime && !word.first().isDigit() && tokens.dayAt(from) == null) continue
        val time = tokens.whenAt(from) ?: continue
        if (exactEnd && time.end != size) continue
        if (!exactEnd && (tokens[time.end - 1] in startsTime && time.end - from == 1 || tokens.getOrNull(time.end) !in setOf("about", "to", "because", "so", "with"))) continue
        return time.value to slice(0, from) + slice(time.end)
    }
    return null
}


/** Joins "tomorrow" with "at 5". Null when both name the same thing, as in "at 5 to meet Sam at 7". */
private fun SpokenWhen.joining(first: SpokenWhen): SpokenWhen? {
    if (after != null || first.after != null || clock != null && first.clock != null || day != null && first.day != null) return null
    if (part != null && first.part != null) return null
    return SpokenWhen(null, clock ?: first.clock, day ?: first.day, part ?: first.part)
}

private fun schedule(use: Use, said: SpokenWhen, label: String?, now: ZonedDateTime): Meaning {
    val kind = if (use == Use.Reminder) AlertKind.Reminder else AlertKind.Alarm
    if (said.empty) return ask(
        when (use) {
            Use.Wake -> "What time should I wake you?"
            Use.Alarm -> "What time should I set the alarm for?"
            Use.Reminder -> "When should I remind you?"
        }, use, said, label,
    )
    if (said.after != null && said.after.length > longest) return tooFar
    if (said.after != null && said.after.days == 0L && said.after.seconds > 0) return Command.Set(kind, Due.After(said.after.length), label)
    return when (val settled = said.settle(use, now)) {
        is Settled.At -> Command.Set(kind, Due.At(settled.time, settled.note), label)
        is Settled.Unclear -> ask(settled.question, use, said, label)
        is Settled.Either -> {
            val (a, b) = settled.options.map { momentName(it, now) }
            ask("Do you mean $a or $b?", use, said, label, settled.options)
        }
    }
}

private fun ask(text: String, use: Use, said: SpokenWhen, label: String?, options: List<ZonedDateTime> = emptyList()): Question =
    Question(text) { reply, now ->
        val kind = if (use == Use.Reminder) AlertKind.Reminder else AlertKind.Alarm
        val picked = if (options.isEmpty()) null else options.pick(reply, now)
        if (picked != null) Command.Set(kind, Due.At(picked), label)
        else reply.answerWhen()?.let { schedule(use, it.completing(said), label, now) }
    }

private fun Spoken.repeating(): Meaning? {
    val what = Regex("\\b(timer|alarm|reminder|remind me|wake me)\\b").find(text)?.value ?: return null
    if (!Regex("(?:$ASK |$ALARM |remind me |wake me |$REMINDER ).*").matches(text)) return null
    val often = Regex("\\b(every ?day|daily|weekly|hourly|(?:on )?(?:weekdays|weekends|mondays|tuesdays|wednesdays|thursdays|fridays|saturdays|sundays)|" +
        "(?:every|each) (?:other )?(?:\\d+ )?(?:day|morning|afternoon|evening|night|week|weekday|weekend|month|year|hour|hours|minutes|monday|tuesday|wednesday|thursday|friday|saturday|sunday))\\b")
    if (!often.containsMatchIn(text)) return null
    val thing = if (what == "remind me") "reminders" else if (what == "wake me") "alarms" else what + "s"
    return Refusal("I can’t repeat $thing. Ask me for one at a time.")
}

private fun kindOf(word: String) = when {
    word.startsWith("tim") || word == "countdown" -> AlertKind.Timer
    word.startsWith("alarm") -> AlertKind.Alarm
    else -> AlertKind.Reminder
}

private const val KIND = "(timers?|countdown|alarms?|reminders?|remainders?)"

private fun Spoken.cancel(): Meaning? {
    match("(?:$CANCEL|$QUIET) (?:all )?(?:of )?(?:my |the )?$KIND and (?:my |the )?$KIND")?.let {
        return Command.Cancel(null, Which(all = true))
    }
    val match = match("($CANCEL|$QUIET) ((?:\\S+ )*?)$KIND((?: \\S+)*)")
        ?: match("(turn|switch|shut) ((?:\\S+ )*?)$KIND((?: \\S+)*?) (?:off|of)") ?: return null
    val word = match.groupValues[3]
    val quiet = !Regex(CANCEL).matches(match.groupValues[1])
    var before = group(match, 2)
    val all = word.endsWith("s") || before.tokens.firstOrNull() in setOf("all", "both", "every", "each")
    while (before.size > 0 && before.tokens[0] in articles + setOf("all", "both", "every", "each", "of", "any")) before = before.slice(1)

    var which = Which(all = all)
    if (before.size > 0) {
        which = when (before.text) {
            "next", "1th", "earliest" -> Which(first = true)
            "last", "latest" -> Which(last = true)
            else -> before.which() ?: return null
        }
    }
    val after = group(match, 4)
    if (after.size > 0) {
        val rest = after.match("(?:that |which )?(?:is |was |ive |i )?(?:set |made )?(.+)")?.let { after.group(it, 1) } ?: after
        if (!which.open && which != Which(all = true)) return null
        which = rest.described() ?: return null
    }
    return Command.Cancel(kindOf(word), which, quiet)
}

/** "the 7 o'clock", "10 minute" or "pasta" in front of a kind. */
private fun Spoken.which(): Which? {
    tokens.whenAt(0, bare = true)?.takeIf { it.end == size }?.let { return Which(time = it.value) }
    if (size == 1) partOnly(tokens[0])?.let { return Which(time = it) }
    return if (size <= 4) Which(label = text) else null
}

private fun partOnly(word: String) = when (word) {
    "morning" -> SpokenWhen(part = PartOfDay.Morning)
    "afternoon" -> SpokenWhen(part = PartOfDay.Afternoon)
    "evening" -> SpokenWhen(part = PartOfDay.Evening)
    "todays" -> SpokenWhen(day = SpokenDay.Offset(0))
    "tomorrows" -> SpokenWhen(day = SpokenDay.Offset(1))
    else -> null
}

/** "for 7", "to call Mum" or "called gym" after a kind. */
private fun Spoken.described(): Which? {
    tokens.whenAt(0, bare = true)?.takeIf { it.end == size }?.let { return Which(time = it.value) }
    return name()?.let { Which(label = it.text) }
}

private fun Spoken.show(): Command? {
    val kinds = "(?:(?:my |the |our )?(?:$KIND|$KIND and (?:my |the )?$KIND))"
    val state = "(?: (?:set|on|running|going|active|coming up|left|there|i have|do i have|have i got|i have set|have i set|are there|are set|are running|for (?:today|tomorrow|tonight)))*"
    match("(?:when|what time) (?:does|will|is) (?:my |the )?(?:next )?(alarm|reminder|timer) (?:go off|going off|ring|finish|end)")
        ?.let { return Command.Show(kindOf(it.groupValues[1]), next = true) }
    match("(?:when is|whens|what time is|what is|whats) (?:my |the )?(next )?(alarm|reminder|timer)(?: set)?(?: for| going off| due)?(?: tomorrow)?")
        ?.let { return Command.Show(kindOf(it.groupValues[2]), next = true) }
    match("(?:is|did you set|have you set|is there|have i set|did i set|have i got|do i have|are there) (?:my |the |an |a |any )?$KIND$state")
        ?.let { return Command.Show(kindOf(it.groupValues[1])) }
    val asks = "(?:what|which|how many)|(?:what are|whats|what is|list|show|show me|read|read me|read out|tell me|check)(?: all)?(?: of)?"
    val match = match("(?:$asks) $kinds$state(?: (?:do i have|have i got|have i set|are there|are set|are running|are on|did i set))?$state")
        ?: match("(?:my|all my|any|got any) $KIND$state") ?: return null
    // "What timer" and "check the alarm" alone say too little unless they name something of the owner's.
    if (Regex("(?:what|which|how many) \\S+").matches(text)) return null
    val found = match.groupValues.drop(1).filter { it.isNotEmpty() }
    return Command.Show(if (found.size > 1) null else kindOf(found.single()))
}

private fun Spoken.timeLeft(): Command? {
    val ask = "(?:how long|how much time|how much longer|how many minutes|what time|what|whats)"
    match("$ask(?: is| have i got| do i have| has it got| is there| has)?(?: left)?(?: on| for| in| until| till| before) (?:my |the )?((?:\\S+ )*?)$KIND(?: (?:has left|goes off|rings|ends|finishes|is up|is done|is over|left))?")
        ?.let { match ->
            val name = group(match, 1).takeIf { it.size in 1..3 && it.text != "next" }
            if (group(match, 1).size > 3) return null
            return Command.TimeLeft(kindOf(match.groupValues[2]), name?.text)
        }
    match("how (?:long|much time|much longer) (?:does|has|is) (?:my |the )?((?:\\S+ )*?)(timer|alarm|reminder|countdown)(?: (?:have|has|got|have got|having))?(?: left| to go| remaining)?")
        ?.let { match ->
            val name = group(match, 1).takeIf { it.size in 1..3 }
            return if (group(match, 1).size > 3 || !Regex(".*(left|to go|remaining|got)").matches(text)) null
            else Command.TimeLeft(kindOf(match.groupValues[2]), name?.text)
        }
    match("(?:check (?:on )?(?:my |the )?timer|(?:my |the )?timer status|hows (?:my |the )?timer(?: doing| looking)?|(?:time )?(?:left|remaining) on (?:my |the )?timer)")
        ?.let { return Command.TimeLeft(AlertKind.Timer) }
    match("how (?:long|much time|much longer|many minutes)(?: is| have i got| do i have)?(?: left| to go| remaining)|(?:whats )?(?:the )?time left")
        ?.let { return Command.TimeLeft(null, sure = false) }
    return null
}

/** Words that only mean something while an alert is ringing. */
private fun Spoken.whileRinging(): Command? {
    if (match("(?:stop|stop it|stop that|turn it off|shut up|be quiet|quiet|shush|silence|enough|thats enough|dismiss|im up|im awake|got it)") != null) {
        return Command.StopRinging
    }
    match("(?:snooze|snows|sneeze|snoos)(?: it| that| the alarm| my alarm| the reminder| the timer)?(?: for (.+))?")?.let { match ->
        if (!match.value.startsWith("snooze") && match.value != "snows") return Command.Snooze(null, sure = false)
        val length = group(match, 1)
        if (length.size == 0) return Command.Snooze(null)
        val minutes = length.tokens.singleOrNull()?.toLongOrNull()?.let { Span(0, it.coerceAtMost(TOO_MANY) * 60) }
        val span = minutes ?: length.tokens.spanAt(0)?.takeIf { it.end == length.size }?.value ?: return null
        return if (span.length in Duration.ofSeconds(1)..longest) Command.Snooze(span.length) else null
    }
    match("(?:give me )?(\\d{1,3}) more minutes")?.let { return Command.Snooze(Duration.ofMinutes(it.groupValues[1].toLong().coerceAtLeast(1)), sure = false) }
    return null
}

internal fun Spoken.isYes() = text in setOf(
    "yes", "yeah", "yep", "yup", "yes please", "correct", "thats right", "thats it", "thats the one", "that one", "right", "sure", "ok", "okay", "do it", "go on",
)

internal fun Spoken.isNo() = text in setOf(
    "no", "nope", "nah", "no thanks", "cancel", "cancel that", "never mind", "nevermind", "forget it", "forget that", "dont bother", "leave it",
    "none", "neither", "stop", "none of them", "neither of them", "it doesnt matter", "no never mind",
)

// ---- Phone controls ----

private fun Spoken.torch(): Command? {
    val torch = "(?:torch|torches|torchlight|torch light|flashlight|flash light|tortch|torque|touch|porch|church|scorch)"
    val match = match("$SWITCH $ON_OFF (?:the |my |a )?$torch") ?: match("$SWITCH (?:the |my )?$torch $ON_OFF")
        ?: match("(?:torch|torches|torchlight|flashlight|flash light) $ON_OFF")
    if (match != null) return Command.Torch(match.groupValues[1] == "on")
    if (match("(?:kill|stop) the $torch") != null) return Command.Torch(false)
    return null
}

private fun Spoken.volume(): Meaning? {
    val volume = "(?:(?:media |music |phone )?(?:volume|volumes|sound|audio|music))"
    match("$SET?.*\\b(ring|ringer|ringtone|alarm|notification|call) volume\\b.*")?.let {
        return if (Regex("(?:set|turn|put|raise|lower|increase|decrease|make|mute|change)\\b.*").matches(text)) Refusal("I can only change the media volume.") else null
    }
    match("(?:mute|moot|unmute|on mute|un mute)(?: (?:it|that|this|the phone|my phone|(?:the |my )?$volume))?")?.let {
        return Command.Mute(!it.value.startsWith("un"))
    }
    match("$SWITCH (?:the |my )?(?:sound|volume|audio) $ON_OFF|$SWITCH $ON_OFF (?:the |my )?(?:sound|volume|audio)|(?:sound|volume) $ON_OFF")?.let { match ->
        return Command.Mute(match.groupValues.drop(1).first { it.isNotEmpty() } != "on")
    }
    if (match("silence (?:the |my )?(?:phone|music|sound|media)") != null) return Command.Mute(true)

    val amount = "(a (?:little|bit|little bit|touch|tad)|slightly|a lot|loads|way|much|more|some more)"
    val much = "(?: $amount)?"
    val by = "(?: by (\\d+)(?: percent)?)?"
    val it = "(?:it|this|that|(?:the |my )?$volume)"
    fun step(match: MatchResult, up: Boolean): Command {
        val values = match.groupValues.drop(1)
        val percent = values.firstNotNullOfOrNull { value -> value.toIntOrNull() } ?: when (values.firstOrNull { value -> value.isNotEmpty() }) {
            null, "more", "some more" -> 15
            "a lot", "loads", "way", "much" -> 30
            else -> 7
        }
        return Command.ChangeVolume(if (up) percent.coerceIn(1, 100) else -percent.coerceIn(1, 100))
    }
    for ((up, word, more, verb) in listOf(
        listOf("1", "up", "louder", "increase|raise|boost|higher|pump up|crank up"),
        listOf("", "down", "quieter|softer|lower", "decrease|reduce|lower|drop"),
    )) {
        val match = match("(?:turn|tern|turned|crank|put|bring|pump|take) $it$much $word$much$by")
            ?: match("(?:turn|tern|turned|crank|bring|pump) $word (?:the |my )?$volume$much$by")
            ?: match("(?:(?:media |music )?(?:volume|sound)|music) $word$much$by")
            ?: match("(?:make (?:it|that|this|the music) |play it )?(?:$amount )?(?:$more)")
            ?: match("(?:$verb) (?:the |my )?$volume$much$by")
        if (match != null) return step(match, up.isNotEmpty())
    }

    val level = "(?:up |down )?(?:to |at |2 |too )?(?:about )?(.+?)"
    val match = match("(?:(?:set|sat|turn|put|change|make|bring|take|get) )?(?:the |my )?(?:media |music |phone )?(?:volume|volumes|sound) $level")
        ?: match("(max|maximum|full|half|minimum|min) (?:volume|sound)")
        ?: match("(?:turn|put|bring|crank) it (?:up |down )?(?:all the way )?(?:to |at |2 )(.+? percent|max|maximum|full|half)")
        ?: match("(?:turn|put|crank) (?:it|$volume) (?:up )?(all the way up|all the way|right up)(?: up)?")
        ?: match("(?:turn|put|bring) $it (all the way down|right down)") ?: return null
    val said = match.groupValues[1]
    val percent = when (said) {
        "max", "maximum", "full", "the max", "the maximum", "full volume", "full blast", "all the way up", "all the way", "right up", "the top" -> 100
        "half", "half way", "halfway", "the middle", "50 50", "medium" -> 50
        "min", "minimum", "the minimum", "low", "lowest", "the lowest" -> 10
        "a quarter", "quarter" -> 25
        "3 quarters" -> 75
        "0", "0 percent", "nothing", "all the way down", "right down" -> 0
        else -> Regex("(\\d{1,4})( percent| out of (?:10|100))?").matchEntire(said)?.let { found ->
            val number = found.groupValues[1].toInt()
            when {
                found.groupValues[2] == " out of 10" -> number * 10
                found.groupValues[2].isNotEmpty() || number > 10 -> number
                // "Volume 10" could be a whisper or full blast, so ask before it hurts.
                number == 10 -> return Question("Do you mean 10 per cent, or full volume?") { reply, _ ->
                    when (reply.text) {
                        "10", "10 percent", "percent", "low", "quiet", "the first" -> Command.SetVolume(10)
                        "full", "full volume", "max", "maximum", "10 out of 10", "100 percent", "100" -> Command.SetVolume(100)
                        else -> null
                    }
                }
                else -> number * 10
            }
        } ?: return null
    }
    return if (percent <= 100) Command.SetVolume(percent) else Refusal("The volume goes from 0 to 100 per cent.")
}

private fun Spoken.media(): Command? {
    val thing = "(?:music|musics|song|songs|track|tune|podcast|video|audio|audiobook|radio|album|playlist|media|playback|spotify|youtube)"
    val the = "(?:the |my |this |that |some )?"
    match("(pause|paws|pores|pours|paused|pose)(?: (?:it|this|that|$the$thing))?")?.let { match ->
        return if (match.groupValues[1] == "pause" || ' ' in match.value) Command.Media(MediaKey.Pause) else null
    }
    if (match("(?:stop|hold|halt) (?:playing )?$the$thing|stop playing|(?:press|hit) pause") != null) return Command.Media(MediaKey.Pause)
    if (match("(?:play|resume|unpause|un pause|start|continue|restart)(?: playing)? $the$thing|play|resume|unpause|un pause|(?:press|hit) play|(?:keep|start|carry on|continue|resume) playing|play it") != null) {
        return Command.Media(MediaKey.Play)
    }
    if (match("(?:play |go to |skip to |put on )?(?:the |my )?(?:next|necks) (?:song|track|tune|1|episode|video)|skip (?:this |the |that )?(?:song|track|tune|1|episode)|(?:song|track) skip") != null) {
        return Command.Media(MediaKey.Next)
    }
    if (match("skip|next|skip it|skip this|skip that|next please") != null) return Command.Media(MediaKey.Next, sure = false)
    if (match("(?:play |go (?:back )?to |back to |skip back to )?(?:the |my )?(?:previous|last) (?:song|track|tune|episode)(?: again)?|(?:go )?back (?:a|1) (?:song|track)|previous") != null) {
        return Command.Media(MediaKey.Previous, sure = text != "previous")
    }
    return null
}

private fun Spoken.panel(): Meaning? {
    val names = listOf(
        Panel.WiFi to "(?:wifi|wi fi|why fi|why fire|y fi|wife i|wife eye|wife fi|white fi|wi fy|wireless)",
        Panel.Bluetooth to "(?:bluetooth|blue tooth|blue 2|blue truth|blue to)",
        Panel.MobileData to "(?:mobile data|phone data|cellular data|cellular|mobile internet|data|4 g|5 g|mobile date a|mobile dater)",
    )
    val page = "(?: (?:settings|setting|panel|options|menu|page|controls))"
    for ((panel, name) in names) {
        val switched = match("(?:$SWITCH|connect|disconnect|reconnect) (?:on |off |of |to |from |my |the )*$name(?: network)?(?: on| off| of| back on)?|" +
            "(?:enable|disable|activate|deactivate|connect|disconnect) (?:me )?(?:to |from )?(?:the |my )?$name|$name (?:on|off|of)")
        val opened = match("(?:open|show|show me|go to|bring up|take me to|launch|pull up|change|check)(?: up)? (?:the |my )?$name$page?|$name$page")
        if (switched != null || opened != null) return Command.OpenPanel(panel)
    }
    if (match("(?:open|show|show me|go to|bring up|take me to|launch)(?: up)? (?:the |my |phone |android )*settings(?: app)?|(?:phone )?settings") != null) {
        return Command.OpenPanel(Panel.Settings)
    }
    val others = "(aeroplane mode|airplane mode|airport mode|flight mode|plane mode|hotspot|hot spot|location|gps|do not disturb|silent mode|" +
        "battery saver|power saving mode|power saver|dark mode|night mode|auto rotate|nfc|vpn|brightness|screen brightness|" +
        "(?:\\S+ )?lights?|(?:\\S+ )?lamps?|tv|television|heating|kettle|oven)"
    val match = match("$SWITCH (?:on|off|of|up|down) (?:the |my )?$others") ?: match("$SWITCH (?:the |my )?$others (?:on|off|of|up|down)")
        ?: match("(?:enable|disable|activate|set|increase|decrease|raise|lower) (?:the |my )?$others(?: (?:to|on|off|up|down).*)?") ?: return null
    val asked = match.groupValues[1]
    if (Regex(".*(light|lights|lamp|lamps|tv|television|heating|kettle|oven)").matches(asked)) {
        return Refusal("I can’t control anything outside this phone. I can turn its torch on or off.")
    }
    return Refusal("I can’t change that myself. Say “open settings” and I’ll take you there.")
}

private fun Spoken.clock(): Command? {
    val time = "(?:time|thyme)"
    if (match("(?:whats|what is|what|tell me|give me|do you know|have you got|do you have|check|say) the (?:current |right |exact )?$time(?: is it)?(?: at the moment| today)?" +
            "|what time (?:is it|it is|is this|do you make it)(?: at the moment)?|what times it|the $time|tell me what time it is|do you know what time it is|time check") != null
    ) return Command.TellTime
    val today = "(?: today| now| at the moment)?"
    if (match("(?:whats|what is|what|tell me|give me|do you know|check) (?:the |todays |todays days )(?:current )?(?:date|day)$today|what (?:day|date|month|year) (?:is it|it is|is today|are we)$today|" +
            "what day of the week is it$today|whats today|todays date|the date|what is today|tell me what day it is$today|tell me todays date|whats the day and date") != null
    ) return Command.TellDate()
    if (match("(?:whats|what is) (?:tomorrows date|the date tomorrow|tomorrow)|what (?:day|date) is (?:it )?tomorrow|what day will it be tomorrow") != null) return Command.TellDate(1)
    if (match("(?:whats|what was) (?:yesterdays date|the date yesterday)|what (?:day|date) was (?:it )?yesterday") != null) return Command.TellDate(-1)
    return null
}

// ---- What Jarvis won't do ----

private val people = "(?:mum|mam|mom|mummy|dad|daddy|nan|gran|grandma|grandad|him|her|them|back|home|work|my \\S+|the \\S+)"

private fun Spoken.outOfScope(): Refusal? {
    if (match("(?:call|phone|ring|dial|get)(?: me)? (?:(?:an?|the|for an?) )?(?:ambulance|police|fire brigade|fire engine|999|9 9 9|112|1 1 2|911|emergency services|coastguard)(?: \\S+){0,3}") != null) {
        return Refusal("I can’t make phone calls. In an emergency, dial 999 yourself now.")
    }
    val notPeople = "(?!(?:me|it|this|that|a|an|of|for|out|upon|forth|to|in|on|off|into|and|or|centre|center|duty|log|history|settings|screen|case|stack|options?)\\b)"
    if (match("(?:call|phone|dial|telephone|facetime|video call) (?:up )?$people|ring (?:up )?(?!the )$people|(?:call|phone|dial|telephone|facetime|video call) $notPeople\\S+(?: (?:on|at) (?:\\S+ ?){1,3})?|" +
            "(?:give|make) .*\\b(?:a call|a ring|a bell|a phone call)|answer the (?:phone|call)|hang up") != null
    ) return Refusal("I can’t make or manage phone calls. You can ask me to open your phone app.")
    if (match("(?:text|message|whatsapp|email|e mail|dm|sms) (?:$people|\\S+ (?:that|saying|to say|and (?:say|tell|ask)))\\b.*|text (?!me\\b|sizes?\\b|editor\\b|messages?\\b|messaging\\b|book\\b|to\\b)\\S+|" +
            "(?:send|send off|post) (?:an? |the |my |\\S+ an? |$people an? )?(?:text|message|email|e mail|whatsapp|reply|tweet|dm)\\b(?: (?:to|saying|that)\\b.*)?|" +
            "reply to $people.*|(?:read|check|delete) (?:me )?(?:my |the )?(?:new |latest |last |unread )?(?:messages?|texts?|emails?|whatsapps?)") != null
    ) return Refusal("I can’t read or send messages. You can ask me to open the app you use.")
    if (match("(?:pay|transfer|send|wire)\\b.*\\b(?:pounds?|quid|pence|p|money|dollars|euros|bills?|invoice|rent)\\b.*|(?!.* or )(?:buy|order|purchase) (?:me |us )?(?:an?|some|the|another|more|\\d+) .+") != null) {
        return Refusal("I can’t make payments or place orders.")
    }
    if (match("(?:delete|remove|erase|wipe|trash|bin|clear)\\b.*\\b(?:files?|photos?|pictures?|images?|videos?|downloads?|documents?|folders?|screenshots?|recordings?|apps?|contacts?|gallery|phone)|uninstall .+|factory reset.*") != null) {
        return Refusal("I can’t delete files or remove apps.")
    }
    match("(pause|resume|restart|change|move|edit|extend|update|rename|reset|push|bring|shorten) (?:back |forward )?(?:my |the |that )?((?:\\S+ )*?)$KIND\\b.*|add .* to (?:my |the )?((?:\\S+ )*?)$KIND|make (?:my |the )$KIND (?:earlier|later|longer|shorter).*")?.let { match ->
        val kind = match.groupValues.drop(1).last { Regex(KIND).matches(it) }.removeSuffix("s")
        return Refusal("I can’t change a $kind that’s already set. Cancel it and ask me for a new one.".replace("a alarm", "an alarm"))
    }
    if (match("play .+ (?:on|from|in) (?:spotify|youtube|youtube music|apple music|amazon music|deezer|soundcloud|bbc sounds)|play (?:some |the song |the album |the band |the artist |the playlist |music by |songs by |a song |something by ).+|play (?:something|a song|any song|a tune)") != null) {
        return Refusal("I can’t choose music. I can open a music app, then press play, pause, next or previous.")
    }
    return null
}

private val notApps = setOf(
    "door", "doors", "window", "curtains", "blinds", "garage", "gate", "box", "bottle", "jar", "eyes", "mouth", "mind", "heart", "sesame",
    "account", "business", "fire", "book", "letter", "present", "tin", "fridge", "conversation", "discussion", "question", "bank", "shop", "restaurant", "wine",
    "source", "minded", "mic", "university", "ended", "air", "ideas", "courses",
)
private val notInAppNames = setOf(
    "with", "your", "his", "her", "their", "how", "why", "when", "if", "because", "into", "from", "these", "those", "about", "would", "is", "are", "was",
)

private fun Spoken.open(): Command? {
    val match = match("(open up|open|opened|opening|oh pen|launch|lunch|start up|start|run|load|fire up|bring up|pull up|go to|switch to|take me to|show me) (?:up )?(?:the |my )?(.+?)( app| application| at)?")
        ?: return null
    val name = group(match, 2)
    if (name.size > 5 || name.tokens.any { it in notInAppNames } || name.tokens.first() in setOf("a", "an", "some", "me", "it", "that", "this", "to")) return null
    val clear = match.groupValues[1] in setOf("open up", "open", "launch", "fire up")
    val sure = (clear && name.tokens.none { it in notApps }) || match.groupValues[3].isNotEmpty()
    return Command.OpenApp(name.original().lowercase(Locale.UK).takeIf { "'" !in it && "’" !in it } ?: name.text, sure)
}

private val UNDO = Regex(
    "^(?:(?:no|oh|wait|sorry|oops|actually|hey|okay|ok|please|saraswati|jarvis|iris|plato|brahma)[,.! ]+)*(?:(?:can|could) you )?(?:please )?" +
        "(?:undo(?: (?:it|that|this|the last (?:one|thing)))?|take (?:it|that) back|(?:put|change|set|turn) (?:it|that) back(?: (?:how|to what|as|the way) it was)?|i did(?:n['’]t| not) (?:mean|want) (?:to do )?that)" +
        "(?: please)?[.!? ]*$",
    RegexOption.IGNORE_CASE,
)

/** Whether the owner wants to take back what Jarvis has just done, whatever that was. */
internal fun asksToUndo(request: String) = UNDO.matches(request.trim())
