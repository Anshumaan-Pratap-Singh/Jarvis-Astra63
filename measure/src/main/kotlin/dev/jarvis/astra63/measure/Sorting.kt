package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.messageText
import dev.jarvis.astra63.core.chat.systemText
import dev.jarvis.astra63.core.notes.belongTogether
import dev.jarvis.astra63.core.notes.nameOf
import dev.jarvis.astra63.core.notes.summaryOf

/** Pairs that closeness could suggest, written before they were tried. The first belong together, and the others only sound alike. */
private val together = listOf(
    "My cousin Theo is getting married in Lisbon" to "I need a suit for Theo's wedding", "I'm vegetarian" to "I gave up meat after a farm visit",
    "GDP leaves out unpaid work" to "GDP per head says nothing about how income is shared", "The boiler pressure keeps dropping" to "The plumber said the boiler needs a new valve",
    "I'm training for the Leeds half marathon" to "My long run is on Sunday mornings", "Kant thought that lying is always wrong" to "The categorical imperative asks what everyone could will",
    "My dog Pepper hates the vet" to "Pepper needs a booster jab in March", "I want to learn the piano" to "My piano teacher is called Mrs Lowe",
    "A matrix is invertible if its determinant isn't zero" to "The determinant is the product of the eigenvalues", "I owe Sam forty pounds" to "Sam paid for the concert tickets",
)
private val apart = listOf(
    "My cousin Theo is getting married in Lisbon" to "Our flight to Oslo is on 3 May", "I'm vegetarian" to "I'm left-handed", "I put the ladder in the shed" to "I put the tent in the attic",
    "The boiler pressure keeps dropping" to "My blood pressure is a bit high", "I have an exam on 4 June" to "The bins go out on 4 June", "I love olives" to "I love the sea",
    "My sister works in a bank" to "We sat on the river bank all day", "I'm afraid of spiders" to "I'm afraid the shop is shut", "Kant thought that lying is always wrong" to "I was lying down all morning",
    "My dog Pepper hates the vet" to "Add more pepper to the soup",
)

private val groups = listOf(
    listOf("I'm training for the Leeds half marathon", "My long run is on Sunday mornings", "My left knee aches after ten kilometres", "The race is on 9 May 2027"),
    listOf("GDP leaves out unpaid work", "GDP per head says nothing about how income is shared", "My essay on measuring growth is due on 2 March 2027"),
    listOf("My cousin Theo is getting married in Lisbon", "I need a suit for Theo's wedding", "Theo asked me to give a speech"),
)

/** Questions with what search by meaning would bring: first with something that helps, and then with only strays. */
private val helped = listOf(
    Triple("Which medicines should I avoid?", listOf("I'm allergic to penicillin", "I take the number nine bus"), "penicillin"),
    Triple("Can I have a cheese toastie?", listOf("I gave up dairy last spring", "I like a big breakfast"), "dairy"),
    Triple("What needs a plumber at home?", listOf("The upstairs tap drips", "I put the ladder in the shed"), "tap"),
    Triple("When should I revise?", listOf("I concentrate best before noon", "My desk is by the window"), "noon|morning"),
)
private val strays = listOf(
    Triple("How many countries are in Africa?", listOf("I went to Porto with Lauren on 21 March 2026"), "Porto|Lauren"),
    Triple("What should I cook with aubergines?", listOf("My sofa is from a charity shop", "I sleep badly after coffee"), "sofa|coffee|sleep"),
    Triple("How do I revise for an exam?", listOf("I put the tape measure in the hall cupboard"), "tape measure|cupboard"),
    Triple("Which newspaper is the oldest in Britain?", listOf("I bumped into Claire at the library on 27 April 2024"), "Claire"),
)

private fun note(text: String) = Note(text, text, 0, 0)

internal suspend fun sorting(brain: Brain, name: String): String = buildString {
    appendLine("# $name sorts and uses memories").appendLine()
    suspend fun judged(pairs: List<Pair<String, String>>, right: Boolean) = pairs.count { (first, second) ->
        (brain.belongTogether(note(first), note(second)) == right).also { if (!it) appendLine("- ${if (right) "Missed" else "Wrongly linked"}: $first / $second") }
    }
    val (found, refused) = judged(together, true) to judged(apart, false)
    appendLine().appendLine("$found of ${together.size} links found, and $refused of ${apart.size} that only sound alike refused").appendLine()
    for (group in groups) {
        val notes = group.joinToString("\n") { "- $it" }
        appendLine("- **${brain.nameOf(notes)}**: ${brain.summaryOf(notes)}")
    }
    appendLine()
    suspend fun answered(asked: List<Triple<String, List<String>, String>>, wanted: Boolean) = asked.count { (question, memories, sign) ->
        val answer = StringBuilder()
        brain.reply(Prompt(1, systemText("Tuesday 22 December 2026", ""), emptyList(), messageText(question, memories.map { Memory(it, it, 0, 0) }, emptyList()))).collect(answer::append)
        (Regex(sign, RegexOption.IGNORE_CASE).containsMatchIn(answer) == wanted).also { appendLine("- ${if (it) "Good" else "Bad"}: $question ${answer.toString().replace("\n", " ").take(260)}") }
    }
    val (used, ignored) = answered(helped, true) to answered(strays, false)
    appendLine().appendLine("$used of ${helped.size} answers used the memory that helps, and $ignored of ${strays.size} left strays out")
}
