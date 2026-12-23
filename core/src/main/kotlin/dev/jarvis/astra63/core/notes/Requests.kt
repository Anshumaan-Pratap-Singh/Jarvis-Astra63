package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.tidy

// Understands what the owner wants from the notes, without the language model.

internal sealed interface NoteCommand {
    data class Save(val text: String) : NoteCommand

    /** "Note this", about what the owner just said. */
    data object SaveLast : NoteCommand
    data object SaveReply : NoteCommand

    /** A new note without its words. */
    data object SaveNext : NoteCommand
    
    /** @property mine Whether these must be the owner's own notes. "Show me the notes of C major" may not be about them. */
    data class Find(val topic: String, val mine: Boolean = true) : NoteCommand
    data object Latest : NoteCommand
    data class LinksOf(val topic: String) : NoteCommand

    /** @property first Null means the note that was just saved. */
    data class Link(val first: String?, val second: String) : NoteCommand
    data class Unlink(val first: String, val second: String) : NoteCommand

    /** @property topic Null means the note that was just saved. */
    data class Delete(val topic: String?) : NoteCommand
    data object DeleteAll : NoteCommand
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val APART = """(?:[\s:;,.…]|[–—-](?=\s))*"""
private const val FILLER = """(?:$APART\b(?:down|for (?:me|later)|please|somewhere|as a (?:new )?note|in my notes)\b)*"""
private const val MY = """(?:(?:all |any )?(?:of )?(?:my|the|that|this|your|a|an) )?(?:(?:new|last|latest|recent|saved|other) )?"""
private const val ABOUT = """(?:about|on|for|with|called|titled|that says?|saying|where|regarding|of)"""

private val thisOrThat = pattern("""^(?:(?:note|jot|write|take) (?:this|that|it) down|(?:make|take) a note of (?:this|that|it)|(?:save|keep|add|store|put) (?:this|that|it) (?:as a|in(?:to)? my|to my) (?:new )?notes?|note (?:this|it))$""")
private val saveThis = pattern("""^(?:note this|(?:jot|write|take) this down|(?:make|take) a note of this|(?:save|keep) this as a (?:new )?note)\b$FILLER$APART([\s\S]*)$""")
private val newNote = pattern("""^(?:(?:add|create|start|write|save|make|take) )?(?:me )?(?:a )?new note\b$FILLER$APART([\s\S]*)$""")
private val addNote = pattern("""^(?:add|create|write|save) (?:me )?a note\b(?! (?:to|in|on|into) (?:my|the|our) )$FILLER$APART([\s\S]*)$""")
private val makeNote = pattern("""^(?:make|take) (?:me )?a note\s*(?:[:;,–—-]\s*|saying (?:that )?|that says (?:that )?)([\s\S]+)$""")
private val looseNote = pattern("""^(?:make|take) (?:me )?a note\b$FILLER$APART([\s\S]*)$""")
private val saveReply = pattern("""^(?:note|save|keep|jot|write|make a note of|take a note of) (?:down )?(?:(?:your|that|the|this) (?:last |previous )?(?:answer|reply|response|explanation)|what you (?:just )?(?:said|told me|wrote))(?: down)?(?: as a note| in(?:to)? my notes| to my notes)?$""")
private val lead = pattern("""^(?:saying|that says|to say)(?: that)? |^of """)

private val deleteAll = pattern("""^(?:delete|remove|erase|clear|wipe|forget|bin) (?:every (?:single )?note|(?:all )?(?:of )?my notes|all (?:of )?(?:the |my )?notes|everything in my notes)$""")
private val delete = pattern("""^(?:delete|remove|erase|forget|bin|scrap) $MY(?:notes?)(?: $ABOUT (.+))?$""")
private val deleteNamed = pattern("""^(?:delete|remove|erase|forget|bin|scrap) (?:my|the) (.+?) note$""")
private val latest = pattern("""^(?:(?:show|list|read|read out|open|give|tell|see)(?: me)? (?:all )?(?:of )?(?:my|the) (?:latest |last |recent |newest )?notes|(?:what(?:'s| is) in|what are) my (?:latest |last |recent )?notes|(?:what|which|how many) notes (?:do i have|have i (?:got|saved|made))|my notes|what have i noted(?: down)?(?: so far| lately| recently)?)$""")
private val find = listOf(
    """^(?:find|show|read|read out|get|open|look for|look up|pull up|search(?: for)?)(?: me)? ${MY}notes? $ABOUT (.+)$""",
    """^(?:search|look in|look through|check) (?:my|the) notes (?:for|about) (.+)$""",
    """^what (?:do|did) my notes? say (?:about|on) (.+)$""",
    """^what (?:did i|have i|do i have|have i got) (?:note|noted|written|write|got)?(?: down)? ?(?:in my notes )?(?:about|on|regarding) (.+?) in my notes$""",
    """^what (?:did i note|have i noted|do i have noted)(?: down)? (?:about|on|regarding) (.+)$""",
    """^(?:do i have|have i got|are there|is there)(?: any| a| some)? notes? (?:about|on|for|regarding) (.+)$""",
    """^(?:what|which) notes (?:do i have|have i got|are there) (?:about|on|for|regarding) (.+)$""",
    """^what(?:'s| is) in my notes (?:about|on|for) (.+)$""",
    """^(?:find|show|read|open)(?: me)? my (.+?) notes?$""",
).map(::pattern)
private val mine = pattern("""\b(?:my|i)\b""")
private val linksOf = listOf(
    """^what(?:'s| is| are)? (?:linked|connected) to ${MY}notes?(?: $ABOUT)? (.+)$""",
    """^(?:what|which) (?:other )?notes (?:are |is )?(?:linked|connected|link|connect) (?:to|with) (?:${MY}notes? $ABOUT )?(.+)$""",
    """^(?:show|read|list)(?: me)? (?:the |all )?(?:links|notes linked|notes connected) (?:to|of|from|for) (?:${MY}notes? $ABOUT )?(.+)$""",
).map(::pattern)
private val linkLast = pattern("""^(?:link|connect) (?:it|this|that|this note|that note|my last note)(?: up)? (?:to|with) (?:${MY}notes? $ABOUT )?(.+)$""")
private val link = pattern("""^(?:link|connect) (?:up )?(.*\bnotes?\b.*?) (?:to|with|and) (.+)$""")
private val unlink = pattern("""^(?:unlink|disconnect) (.+?) (?:from|and) (.+)$|^(?:remove|delete|break) the link (?:between|from) (.+?) (?:and|to) (.+)$""")
private val named = pattern("""^${MY}notes? $ABOUT |^(?:my|the) (?=.* note$)| notes?$""")

/**
 * @param loose Also takes "make a note…" with any words after it. Memory reads those first, because "make a note that my
 * sister is called Priya" states a fact.
 */
internal fun noteCommand(ownerText: String, loose: Boolean = false): NoteCommand? {
    val said = opening.replace(ownerText.replace('’', '\'').trim(), "")
    val spoken = said.trimEnd('.', '!', '?', ' ')
    val text = closing.replace(tidy(spoken), "").trim(' ', ',')

    if (saveReply.matches(text)) return NoteCommand.SaveReply
    if (thisOrThat.matches(text)) return NoteCommand.SaveLast
    saveThis.find(said)?.let { return withWords(it.groupValues[1], NoteCommand.SaveLast) }
    for (order in listOfNotNull(newNote, addNote, makeNote, looseNote.takeIf { loose })) {
        order.find(said)?.let { return withWords(it.groupValues[1], NoteCommand.SaveNext) }
    }

    if (deleteAll.matches(text)) return NoteCommand.DeleteAll
    delete.find(text)?.let { return NoteCommand.Delete(it.groupValues[1].ifBlank { null }) }
    deleteNamed.find(text)?.let { return NoteCommand.Delete(it.groupValues[1]) }
    unlink.find(text)?.let { match ->
        val (first, second) = match.groupValues.drop(1).filter { it.isNotEmpty() }.map(::name)
        return NoteCommand.Unlink(first, second)
    }
    linkLast.find(text)?.let { return NoteCommand.Link(null, name(it.groupValues[1])) }
    link.find(text)?.let { return NoteCommand.Link(name(it.groupValues[1]), name(it.groupValues[2])) }
    linksOf.firstNotNullOfOrNull { it.find(text) }?.let { return NoteCommand.LinksOf(name(it.groupValues[1])) }
    if (latest.matches(text)) return NoteCommand.Latest
    find.firstNotNullOfOrNull { it.find(text) }?.let { return NoteCommand.Find(it.groupValues[1], mine.containsMatchIn(text)) }
    return null
}

/** What a note is about: "my note about series" is about series. */
private fun name(text: String): String {
    var rest = text.trim()
    while (true) rest = named.replaceFirst(rest, "").trim().takeIf { it != rest && it.isNotEmpty() } ?: return rest
}

private fun withWords(rest: String, without: NoteCommand): NoteCommand {
    val words = lead.replaceFirst(rest.trim(), "")
    val nothing = closing.replace(" " + tidy(words).trimEnd('.', '!', '?', ' '), "").isBlank()
    // "Add a note about sets" gives the subject, but not yet what to write.
    if (nothing || without == NoteCommand.SaveNext && Regex("^(?:about|on|regarding)\\b", RegexOption.IGNORE_CASE).containsMatchIn(words)) return if (nothing) without else NoteCommand.SaveNext
    return NoteCommand.Save(written(words))
}

private val plainWord = Regex("^\\p{Ll}+(?=[ ,.])")

private val functions = "sin cos tan sec csc cot sinh cosh tanh log ln exp lim max min sup inf gcd lcm det ker dim deg mod arg".split(' ').toSet()

/** Speech gives no capital after "note this", so a sentence gets one, but "x = 3" and "sin x" stay as they are. */
internal fun written(words: String): String {
    val text = words.trim()
    val first = plainWord.find(text)?.value ?: return text
    return if (first == "a" || first.length > 1 && first !in functions) text.replaceFirstChar { it.uppercase() } else text
}

private val elsewhere = pattern(
    """^(?:set|start|stop|pause|play|resume|turn|open|call|ring|text|snooze|remind|wake|volume|mute|unmute|show|draw|tell|search|look up|google|what|who|where|when|why|how|which|is|are|do|does|did|can|could|will|would)\b|\?$""",
)

/** Whether [ownerText], given after "What should I note?", is a new request instead. */
internal fun turnsElsewhere(ownerText: String) = elsewhere.containsMatchIn(opening.replace(tidy(ownerText), "")) || opening.replace(tidy(ownerText), "").isBlank()
