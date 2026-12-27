package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening

// Understands how the owner wants a note or memory changed, without the language model, so that it says exactly what they said.

/** @property which What it is about, or null for the note that was just saved. */
internal data class EditCommand(val which: String?, val edit: Edit)

internal sealed interface Edit {
    /** The new words follow. */
    data object Ask : Edit
    data class Rewrite(val words: String) : Edit

    /** @property splits What to take out and what to put there. Several, when the sentence can be read in several ways. */
    data class Swap(val splits: List<Pair<String, String>>) : Edit
    data class Append(val words: String) : Edit
    data class Cut(val words: String) : Edit
}

private fun pattern(text: String) = Regex(text, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

private const val KIND = "(?:notes?|memory|memories|fact)"
private const val OF = "(?:about|on|for|of|that says?|saying|called|titled|where|regarding)"

/** "My note about the party", "my party note" or "that note". It has two groups: one of them says which. */
private const val THING = "(?:(?:my|the|your|that|this) (?:(?:last|latest) )?$KIND(?: $OF (.+?))?|(?:my|the|your) (.+?) $KIND)"
private const val CHANGE = "(?:change|edit|update|correct|reword|rewrite|fix|amend|modify)"

private val rewriteSaid = pattern("^$CHANGE $THING (?:to say|so (?:that )?it says|to read|to be)(?: that)?[ ,:]+(.+)$")
private val rewriteTo = pattern("^$CHANGE $THING(?: to(?: say)?(?: that)?|:)[ ,:]*(.+)$")
private val replaceAll = pattern("^(?:replace|swap) $THING with[ ,:]+(.+)$")
private val swapIn = pattern("^in $THING,? (?:please )?(?:change|replace|swap|correct) (.+)$")
private val swapOf = pattern("^(?:change|replace|swap|correct) (.+) in $THING$")
private val appendTo = pattern("^(?:add|append|write) (.+) to (?:the end of )?$THING$")
private val appendFirst = pattern("^(?:add|append) to $THING(?: that|:|,) *(.+)$")
private val cutFrom = pattern("^(?:remove|delete|take|cut|erase|drop) (.+) (?:from|out of) $THING$")
private val ask = pattern("^$CHANGE $THING$")
private val between = Regex(" (?:to|with|for|into) ", RegexOption.IGNORE_CASE)

/** Belongs to other requests: a new note, a link, or a whole note that should go somewhere. */
private val notWords = pattern("^(?:(?:a|an|another|this|that|it|the|my)(?: new)? ?(?:notes?|link|links)?\\b(?= ?$| (?:about|between|to)\\b)|(?:my|the|this|that) notes?\\b|everything|all)")

internal fun editCommand(ownerText: String): EditCommand? = understood(ownerText)?.takeUnless { it.which == null && wholeMemory.containsMatchIn(ownerText) }

/** "Add to your memory that…" and "remove Leeds from your memory" are about no single one. */
private val wholeMemory = pattern("\\b(?:my|your|the) memor(?:y|ies)\\b")

private fun understood(ownerText: String): EditCommand? {
    val said = closing.replace(opening.replace(ownerText.replace('’', '\'').trim(), "").trimEnd('.', '!', ' '), "").trim(' ', ',')
    if (said.endsWith("?")) return null
    fun which(match: MatchResult, from: Int = 1) = match.groupValues[from].ifEmpty { match.groupValues[from + 1] }.trim().ifEmpty { null }
    fun words(text: String) = written(text.trim().trim('"', '“', '”'))
    fun plain(text: String) = text.trim().trim('"', '“', '”')
    fun swaps(text: String) = between.findAll(text).map { plain(text.take(it.range.first)) to plain(text.drop(it.range.last + 1)) }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }.toList().ifEmpty { null }?.let(Edit::Swap)
    swapIn.find(said)?.let { found -> return swaps(found.groupValues[3])?.let { EditCommand(which(found), it) } }
    swapOf.find(said)?.let { found -> swaps(found.groupValues[1])?.let { return EditCommand(which(found, 2), it) } }
    replaceAll.find(said)?.let { return EditCommand(which(it), Edit.Rewrite(words(it.groupValues[3]))) }
    rewriteSaid.find(said)?.let { return EditCommand(which(it), Edit.Rewrite(words(it.groupValues[3]))) }
    rewriteTo.find(said)?.let { found ->
        // "My note about going to Rome to …" can be cut in two places, so the owner is asked instead of guessing.
        val unclear = found.groupValues[1].isNotEmpty() && Regex(" to ", RegexOption.IGNORE_CASE).containsMatchIn(" " + found.groupValues[3])
        return EditCommand(which(found), if (unclear) Edit.Ask else Edit.Rewrite(words(found.groupValues[3])))
    }
    appendFirst.find(said)?.let { return EditCommand(which(it), Edit.Append(words(it.groupValues[3]).replaceFirstChar(Char::uppercase))) }
    appendTo.find(said)?.let { found -> if (!notWords.containsMatchIn(found.groupValues[1])) return EditCommand(which(found, 2), Edit.Append(words(found.groupValues[1]).replaceFirstChar(Char::uppercase))) }
    cutFrom.find(said)?.let { found -> if (!notWords.containsMatchIn(found.groupValues[1])) return EditCommand(which(found, 2), Edit.Cut(plain(found.groupValues[1]))) }
    ask.find(said)?.let { return EditCommand(which(it), Edit.Ask) }
    return null
}

private fun String.indexOfWords(words: String): Int =
    Regex("(?<![\\p{L}\\p{N}])${Regex.escape(words)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).find(replace('’', '\''))?.range?.first ?: -1

/** [text] after the [edit], or null when it doesn't have the words that should change. */
internal fun edited(text: String, edit: Edit): String? = when (edit) {
    Edit.Ask -> null
    is Edit.Rewrite -> edit.words
    is Edit.Append -> if ('\n' in text) "${text.trimEnd()}\n${edit.words}" else "${text.trimEnd().let { if (it.last() in ".!?:;") it else "$it." }} ${edit.words}"
    is Edit.Swap -> edit.splits.firstNotNullOfOrNull { (old, new) -> text.swapped(old, if (text.indexOfWords(old) == 0) new.replaceFirstChar(Char::uppercase) else new) }
    is Edit.Cut -> text.cut(edit.words)?.replace(Regex("[ \\t]{2,}"), " ")?.replace(Regex(" +(?=[.,;!?\n]|$)"), "")?.trim()?.replaceFirstChar(Char::uppercase)
}

/** Without [words], and without the comma or "and" before them when nothing comes after them. */
private fun String.cut(words: String): String? {
    if (indexOfWords(words) < 0) return null
    val last = Regex("(?:[ ,;]+(?:and )?)${Regex.escape(words)}(?=\\s*(?:[.!?\n]|$))", RegexOption.IGNORE_CASE)
    return last.replace(this, "").let { it.swapped(words, "") ?: it }
}

/** With [new] in every place where [old] stands. */
private fun String.swapped(old: String, new: String): String? {
    val here = StringBuilder()
    var rest = this
    while (true) {
        val at = rest.indexOfWords(old)
        if (at < 0) return if (here.isEmpty() && rest.length == length) null else here.append(rest).toString()
        here.append(rest, 0, at).append(new)
        rest = rest.substring(at + old.length)
        if (rest.isEmpty()) return here.toString()
    }
}
