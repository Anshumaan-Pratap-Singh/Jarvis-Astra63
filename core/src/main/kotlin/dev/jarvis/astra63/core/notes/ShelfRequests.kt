package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.tidy

// Understands what the owner wants from the categories, without the language model.

/**
 * Most of these only count when what they name is there: "put the kettle in the kitchen" is about no category.
 *
 * @property sure The owner said "category", "topic", "project" or "note", so it is worth saying that there is no such thing.
 */
internal sealed interface ShelfCommand {
    val sure: Boolean

    /** @property inside What it should be in, or null. @property word What the owner called it: a category, a topic, a subtopic, a project or a module. */
    data class Make(val name: String, val word: String, val inside: String?) : ShelfCommand {
        override val sure get() = true
    }
    data class Rename(val name: String, val to: String, override val sure: Boolean) : ShelfCommand
    data class Remove(val name: String) : ShelfCommand {
        override val sure get() = true
    }

    /** @property what A note, or a topic. Null means the note that was just saved. @property only Whether it leaves where it was. */
    data class Put(val what: String?, val on: String, val only: Boolean, override val sure: Boolean) : ShelfCommand
    data class TakeOff(val what: String?, val from: String, override val sure: Boolean) : ShelfCommand
    data class Save(val text: String, val on: String, override val sure: Boolean) : ShelfCommand
    data class Show(val name: String, override val sure: Boolean) : ShelfCommand
    data object ShowAll : ShelfCommand {
        override val sure get() = true
    }
    data object ShowUnsorted : ShelfCommand {
        override val sure get() = true
    }

    /** Asks the owner what Jarvis wants to know from them. */
    data object ShowDoubts : ShelfCommand {
        override val sure get() = true
    }

    /** Jarvis sorts by himself, but only a little at a time. This does all of it now. */
    data object SortAll : ShelfCommand {
        override val sure get() = true
    }

    /** How far that is. Without a word about notes it only counts while the owner waits for it. */
    data class SortProgress(override val sure: Boolean) : ShelfCommand
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val WORD = "(?:sub-?topic|sub-?category|category|topic|project|module)"
private const val MY = "(?:(?:my|the|a|an|that|this) )?"

private val makeCalled = pattern("^(?:make|create|add|start|set up|give me|i (?:want|need)) (?:me )?(?:a |an |another )?(?:new )?($WORD)(?: (?:in|inside|under|to|within) $MY(.+?)(?: $WORD)?)?,? (?:called|named|for|about) (.+?)$")
private val makePlain = pattern("^(?:make|create|add|set up) (?:me )?(?:a |an |another )?(?:new )?($WORD) (.+?)$")
private val makeAs = pattern("^(?:make|create|add) (.+?) (?:as )?a (?:new )?($WORD)(?: (?:in|inside|under|to|within) $MY(.+?)(?: $WORD)?)?$")
private val insideOf = pattern("^(.+?) (?:in|inside|under|within|to) $MY(.+?)(?: $WORD)?$")
private val rename = pattern("^(?:rename|call) $MY(?:($WORD) )?(.+?)(?: ($WORD))? (?:to|as|into) (.+)$")
private val remove = pattern("^(?:delete|remove|get rid of|drop) $MY(?:$WORD (?:called |named )?(.+)|(.+) $WORD)$")
private val saveOn = pattern("^(?:note|add|put|save|write)(?: (?:a |this )?(?:new )?note)? (?:down )?(?:in|into|to|under|on) $MY(?:($WORD) )?([^:,]{2,60}?)(?: ($WORD))?(?: that|\\s*[:,])\\s+([\\s\\S]+)$")
private val put = pattern("^(put|move|file|sort|add|place|keep) (.+?) (?:(?:also|as well) )?(?:in|into|under|to|onto|inside|on) $MY(?:($WORD) )?(.+?)(?: ($WORD))?(?: (?:as well|too|also))?$")
private val takeOff = pattern("^(?:take|remove|get|move) (.+?) (?:out of|off|from|out from) $MY(?:($WORD) )?(.+?)(?: ($WORD))?$")
private val showIn = pattern("^(?:what(?:'s| is| are| do i have| have i got)|(?:show|read|tell|list|open|give)(?: me)?)(?: everything| all| the notes| my notes| what(?:'s| is)| what i have)* (?:in|under|inside|on) $MY(?:($WORD) )?(.+?)(?: ($WORD))?$")
private val showNamed = pattern("^(?:show|read|list|open|what are)(?: me)?(?: all)? $MY(?:($WORD) (.+)|(.+?) ($WORD)|(.+))$")
private val showAll = pattern("^(?:(?:what are|show(?: me)?|list|read|tell me|open) (?:all )?(?:of )?(?:my|the) (?:categories|topics|categories and topics)|(?:what|which|how many) categories (?:do i have|have i got|are there)|how are my notes (?:sorted|organi[sz]ed|grouped))$")
private val showUnsorted = pattern("^(?:(?:what|which notes?|what notes?)(?:'s| is| are)?(?: still)? (?:not |un)sorted(?: yet)?|what (?:is|has)n't been sorted(?: yet)?|(?:show|list|read)(?: me)? (?:my |the |all )?(?:un|not )sorted(?: notes)?)$")

private val showDoubts = pattern(
    "^(?:(?:what|which|which notes?|what notes?) (?:are|aren't|were|weren't) you (?:not )?(?:sure|unsure|certain|uncertain) (?:about|of)|(?:do you have|have you got|are there) any questions (?:for me|about my notes)(?: about my notes)?|" +
        "what do you (?:need|want|have) to (?:ask|know from) me|(?:which|what) notes? (?:do i (?:need|have) to|should i) (?:sort|decide(?: on)?|place)|ask me (?:about (?:the|my) (?:notes|ones) )?(?:that )?(?:where (?:my|the) notes (?:go|belong)|what you(?:'re| are)(?: not|n't) sure (?:about|of)|you(?:'re| are)(?: not|n't) sure (?:about|of)))$",
)

private const val KEPT = "(?:saved |unsorted |new )?(?:notes?|memories|memory|notes and memories|memories and notes|second brain)"
private const val PLACED = "(?: (?:in|into|by|under|to)(?: the| my| their)?(?: (?:right|correct|proper|own))? (?:categor(?:y|ies)|topics?|groups?|categories and topics))"
private val sortAll = pattern(
    "^(?:(?:auto(?:matically)?[- ]?)?(?:re-?)?(?:sort|organi[sz]e|categori[sz]e|classify|group|arrange|tidy|file)(?: (?:out|up|through))? (?:all )?(?:of )?(?:(?:my|the|your|these|those) )?$KEPT(?: out)?(?: (?:in|from) (?:(?:my|your|the) )?(?:memory|second brain))?$PLACED?|" +
        "(?:put|place|move) (?:all )?(?:of )?(?:my|the|your|these|those) $KEPT$PLACED|(?:sort|organi[sz]e|categori[sz]e) (?:everything|them all|all of them)$PLACED?|" +
        "(?:finish|continue|resume|complete|carry on(?: with)?|go on(?: with)?|keep(?: on)?) (?:(?:the|your|that) )?(?:sort|sorting|organi[sz]ing)(?: (?:(?:of )?(?:my|the) )?$KEPT)?)(?: (?:now|again|automatically|properly|for me|by yourself))*$",
)

private const val SORTING = "(?:sort(?:ing|ed)?|organi[sz](?:ing|ed))"
private val sortProgress = pattern(
    "^(?:(?:are|is) (?:(?:all )?(?:of )?(?:my|the) $KEPT|everything) (?:all )?$SORTING(?: yet| now| already)*|(?:have|did|are) you (?:(?:finish(?:ed)?|done|still|completed?) )*$SORTING(?: (?:out )?(?:my|the) $KEPT)?(?: yet| now| already| still)*|" +
        "(?:is|has) the sort(?:ing)? (?:been )?(?:done|finished|complete(?:d)?|over|still going)(?: yet| now)?|how (?:far|long)(?: \\w+){0,5} (?:the )?$SORTING(?: (?:my|the) $KEPT)?(?: take)?|how(?:'s| is) the sort(?:ing)?(?: (?:going|coming along))?|did it sort (?:my|the) $KEPT)$",
)
private val progress = pattern("^(?:(?:is|are) (?:it|that|you|they) (?:all )?(?:done|finished|complete|ready|sorted)(?: yet| now| already)*|(?:have|did) you (?:finish(?:ed)?|done)(?: it| that)?(?: yet| now| already)*|how far (?:are you|is it|along are you)(?: now| yet)?|status|progress|how(?:'s| is) it going|(?:what's|what is) the (?:status|progress))$")

private val itself = pattern("^(?:it|this|that|this note|that note|(?:my|the) (?:last|latest|new) note|them)$")
private val noteOf = pattern("^(?:my |the |that |this )?notes? (?:about|on|for|with|called|titled|that says?|saying|where|regarding|of) |^(?:my|the) (?=.* note$)| note$")
private val before = pattern("^(?:my|the|that|this) ")

internal fun shelfCommand(ownerText: String): ShelfCommand? {
    val said = opening.replace(ownerText.replace('’', '\'').trim(), "")
    saveOn.find(said)?.let { found ->
        val (before, name, after, words) = found.destructured
        return ShelfCommand.Save(written(words), name.trim(), (before + after).isNotEmpty())
    }
    val text = closing.replace(tidy(said.trimEnd('.', '!', '?', ' ')), "").trim(' ', ',')
    if (showAll.matches(text)) return ShelfCommand.ShowAll
    if (showUnsorted.matches(text)) return ShelfCommand.ShowUnsorted
    if (showDoubts.matches(text)) return ShelfCommand.ShowDoubts
    if (sortAll.matches(text)) return ShelfCommand.SortAll
    if (sortProgress.matches(text)) return ShelfCommand.SortProgress(true)
    if (progress.matches(text)) return ShelfCommand.SortProgress(false)
    makeCalled.find(text)?.let { found ->
        val (word, inside, name) = found.destructured
        if (inside.isNotEmpty()) return ShelfCommand.Make(name, plain(word), inside)
        val split = insideOf.find(name) ?: return ShelfCommand.Make(name, plain(word), null)
        return ShelfCommand.Make(split.groupValues[1], plain(word), split.groupValues[2])
    }
    makePlain.find(text)?.let { found ->
        val (word, name) = found.destructured
        val split = insideOf.find(name) ?: return ShelfCommand.Make(name, plain(word), null)
        return ShelfCommand.Make(split.groupValues[1], plain(word), split.groupValues[2])
    }
    makeAs.find(text)?.let { found -> return ShelfCommand.Make(found.groupValues[1], plain(found.groupValues[2]), found.groupValues[3].ifEmpty { null }) }
    remove.find(text)?.let { found -> return ShelfCommand.Remove(found.groupValues[1].ifEmpty { found.groupValues[2] }) }
    rename.find(text)?.let { found -> return ShelfCommand.Rename(found.groupValues[2], found.groupValues[4], found.groupValues[1].isNotEmpty() || found.groupValues[3].isNotEmpty()) }
    takeOff.find(text)?.let { found ->
        val what = found.groupValues[1]
        return ShelfCommand.TakeOff(noteName(what), found.groupValues[3], found.groupValues[2].isNotEmpty() || found.groupValues[4].isNotEmpty())
    }
    put.find(text)?.let { found ->
        val what = found.groupValues[2]
        return ShelfCommand.Put(noteName(what), found.groupValues[4], found.groupValues[1].lowercase() == "move", found.groupValues[3].isNotEmpty() || found.groupValues[5].isNotEmpty())
    }
    showIn.find(text)?.let { found -> return ShelfCommand.Show(found.groupValues[2], found.groupValues[1].isNotEmpty() || found.groupValues[3].isNotEmpty()) }
    showNamed.find(text)?.let { found -> return ShelfCommand.Show(found.groupValues.drop(1).let { it[1] + it[2] + it[4] }, found.groupValues[1].isNotEmpty() || found.groupValues[4].isNotEmpty()) }
    return if (asksToSort(said)) ShelfCommand.SortAll else null
}

private const val SORT_WORD = "(?:auto[- ]?)?(?:sort|organi[sz]e|categori[sz]e|arrange|group|file|put)"
private val sortOrder = pattern("(?:^|[,;.:] *|\\b(?:and|then|please|to|you|meant|mean|just|now|again|actually) )$SORT_WORD\\b")
private val notAnOrder = pattern("^(?:how|what|why|where|which|when|who|did|do|does|don't|is|are|was|should|if|note|remember|remind|add|write|draft|explain|tell|never|stop)\\b")
private val keptWords = pattern("\\b(?:notes|memories)\\b")
private val layerWords = pattern("\\b(?:sub-?)?(?:categor(?:y|ies)|topics?)\\b")
private val sortingWays = pattern("\\b(?:unsorted|not sorted|sorting (?:mechanisms?|system|method|way))\\b")

/**
 * Whether the owner asks in words of their own for the notes to be sorted, as in "find the unsorted ones and sort them".
 * Otherwise the language model would answer, which can only make a sort up.
 */
internal fun asksToSort(said: String): Boolean {
    val text = tidy(said.replace('’', '\''))
    if (text.length > 300 || notAnOrder.containsMatchIn(opening.replace(text, "")) || !sortOrder.containsMatchIn(text)) return false
    val layers = layerWords.findAll(text).map { it.value.lowercase() }.toSet().size
    return sortingWays.containsMatchIn(text) || layers > 1 || layers > 0 && keptWords.containsMatchIn(text)
}

private fun plain(word: String) = word.lowercase().replace("-", "").replace("subcategory", "subtopic")

/** What a note is about, or null for the one that was just saved. */
private fun noteName(text: String): String? {
    if (itself.matches(text.trim())) return null
    var rest = text.trim()
    while (true) rest = noteOf.replaceFirst(rest, "").trim().takeIf { it != rest && it.isNotEmpty() } ?: break
    return before.replaceFirst(rest, "")
}

private val override = pattern("(?:^override(?: (?:it|that|and))?[,:;.]? +)|(?:[ ,.;:–—-]+(?:(?:and|just|then|please) )*(?<!\\b(?:a|the|an|to|manual|my|this|no|driver|system) )override(?: (?:it|that|them|everything|anything|any disagreements?|all of them))?[.!]?$)")

/** What the owner said without the "override" that lets it be kept whatever else says, or null when they didn't say that. */
fun withoutOverride(ownerText: String): String? = override.replaceFirst(ownerText.trim(), "").trim().takeIf { it != ownerText.trim() && it.isNotEmpty() }

/** What the owner wants after they were told that something else disagrees. */
internal sealed interface Verdict {
    data object KeepBoth : Verdict
    data object Replace : Verdict
    data object Leave : Verdict

    /** @property words Null when they have still to say what it should be. */
    data class Instead(val words: String?) : Verdict
}

private val keepBoth = pattern("^(?:yes|yeah|yep|sure|ok(?:ay)?|override(?: (?:it|that|them))?|(?:yes,? )?(?:just )?(?:save|keep|note|remember|add|log|commit)(?: (?:it|that|this|them|both|both of them|the new one|the decision))?(?: (?:anyway|as well|too|regardless|still))*|both|both(?: of them)? are (?:true|right)|anyway|do it(?: anyway)?|go ahead|carry on|they don't disagree)$")
private val replaceOld = pattern("^(?:yes,? )?(?:(?:replace|update|change|overwrite|correct|delete|remove|drop|forget) (?:the (?:old|other|earlier)(?:er)?s?(?: (?:one|note|memory|decision)s?)?|it|that|them|those)|replace|the new(?:er)? one(?: is (?:right|true|correct))?|(?:the old one|that|it)(?:'s| is) (?:wrong|out of date|outdated|old|no longer true|not true any ?more)|i(?:'ve)? changed my mind)(?: with (?:this|that|the new one|it))?$")
private val leaveIt = pattern("^(?:no|nope|nah|no,? (?:thanks|don't|leave it)|cancel(?: (?:it|that))?|leave it|stop|don't(?: (?:save|keep|note|remember) (?:it|that|this))?|never ?mind|forget it|the old(?:er)? one(?: is (?:right|true|correct))?|keep the old(?:er)? one|not now)$")
private val instead = pattern("^(?:no,? )?(?:(?:change|correct|reword) (?:the new one|it|mine|this)(?: to| so (?:that )?it says)|make (?:it|that)|i meant|it should (?:be|say)|instead (?:save|note|write)) (.+)$")
private val changeNew = pattern("^(?:change|reword|correct|edit) (?:the new(?:er)?(?: one| note)?|mine|this one)$")

internal fun verdict(reply: String): Verdict? {
    val text = closing.replace(opening.replace(tidy(reply.replace('’', '\'')).trimEnd('.', '!', ' '), "").ifEmpty { tidy(reply).trimEnd('.', '!', ' ') }, "").trim(' ', ',')
    return when {
        changeNew.matches(text) -> Verdict.Instead(null)
        leaveIt.matches(text) -> Verdict.Leave
        keepBoth.matches(text) -> Verdict.KeepBoth
        replaceOld.matches(text) -> Verdict.Replace
        else -> instead.find(text)?.let { Verdict.Instead(it.groupValues[1]) }
    }
}

private val oneThing = pattern("^(?:on |at |in )?((?:january|february|march|april|may|june|july|august|september|october|november|december|monday|tuesday|wednesday|thursday|friday|saturday|sunday|\\d+(?:[.:,]\\d+)*)s?)$")
private val days = pattern("\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b")
private val months = pattern("\\b(?:january|february|march|april|may|june|july|august|september|october|november|december)\\b")
private val number = Regex("\\d+(?:[.:,]\\d+)*")

/** [words] with what the owner said instead: "make it Friday" changes only the day. */
internal fun instead(words: String, said: String): String {
    val one = oneThing.find(said.trim())?.groupValues?.get(1) ?: return written(said)
    val kind = listOf(days, months, number).first { it.containsMatchIn(one) }
    val found = kind.findAll(words).toList()
    return if (found.size == 1) words.replaceRange(found[0].range, one.replaceFirstChar { it.uppercase() }) else written(said)
}
