package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.Judge
import dev.jarvis.astra63.core.chat.messageText
import dev.jarvis.astra63.core.chat.systemText
import dev.jarvis.astra63.core.chat.unknownNote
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

/** Questions with a memory that helps, and with one that search by meaning could bring by mistake. */
private val helpful = listOf(
    "What could I get Mia for her birthday?" to "My niece Mia collects fossils",
    "Which of my trips was in spring?" to "I went to Porto on 21 March 2026",
    "Can I drive to Wales this weekend?" to "My car is at the garage until Tuesday",
    "What should I do before I go on holiday?" to "My passport runs out in February",
    "Should I order the prawn curry?" to "Shellfish makes me ill",
    "How far do I run each week?" to "I do ten kilometres every other day",
    "Where are my spare keys?" to "The neighbour at number 12 looks after a set for me",
    "What do I still need to pay?" to "I owe Sam forty pounds",
    "Why am I so tired lately?" to "The baby wakes up three times a night",
    "What languages could I practise at work?" to "My manager Ines is from Madrid",
    "Is it safe for me to take ibuprofen?" to "I have a stomach ulcer",
    "What should I read next?" to "I loved Piranesi",
)
private val strays = listOf(
    "What could I get Mia for her birthday?" to "The boiler pressure keeps dropping",
    "Can I drive to Wales this weekend?" to "I'm left-handed",
    "Should I order the prawn curry?" to "My sister works in a bank",
    "How far do I run each week?" to "The bins go out every other week",
    "Where are my spare keys?" to "I play the piano in the key of C",
    "What do I still need to pay?" to "I pay attention best before noon",
    "Is it safe for me to take ibuprofen?" to "I moved my savings to a safer account",
    "What should I read next?" to "The meter was read on Monday",
    "How do I get a stain out of my shirt?" to "I bumped into Claire at the library",
    "How can I learn to swim?" to "My cousin Theo lives in Lisbon",
    "How do I write a good cover letter?" to "I bought a red cover for the sofa",
    "Can I freeze cooked rice?" to "My feet are always cold",
)

private fun note(text: String) = Note(text, text, 0, 0)

internal suspend fun sorting(brain: Brain, name: String): String = buildString {
    appendLine("# $name sorts and uses memories").appendLine()
    suspend fun judged(pairs: List<Pair<String, String>>, right: Boolean) = pairs.count { (first, second) ->
        (brain.belongTogether(note(first), note(second)) == right).also { if (!it) appendLine("- ${if (right) "Missed" else "Wrongly linked"}: $first / $second") }
    }
    val (found, refused) = judged(together, true) to judged(apart, false)
    // As the app does it when little speaks for a link: asked again the other way round, and only two times yes counts.
    suspend fun twice(pairs: List<Pair<String, String>>) = pairs.count { (first, second) -> brain.belongTogether(note(first), note(second)) && brain.belongTogether(note(second), note(first)) }
    val (still, slipped) = twice(together) to twice(apart)
    appendLine().appendLine("With a second look: $still of ${together.size} links found, and ${apart.size - slipped} of ${apart.size} that only sound alike refused")
    appendLine().appendLine("$found of ${together.size} links found, and $refused of ${apart.size} that only sound alike refused").appendLine()
    for (group in groups) {
        val notes = group.joinToString("\n") { "- $it" }
        appendLine("- **${brain.nameOf(notes)}**: ${brain.summaryOf(notes)}")
    }
    appendLine()
    suspend fun answer(question: String, memory: String): String {
        val answer = StringBuilder()
        val given = if (Judge(brain, question).couldMatter(memory)) listOf(Memory(memory, memory, 0, 0)) else emptyList()
        brain.reply(Prompt(1, systemText("Tuesday 22 December 2026", "", "Iris"), emptyList(), messageText(question, given, emptyList()))).collect(answer::append)
        return "- ${if (given.isEmpty()) "Without" else "With"} \"$memory\". $question ${answer.toString().replace(Regex("\\s+"), " ").take(300)}".also(::appendLine)
    }
    val used = helpful.count { (question, memory) -> answer(question, memory).startsWith("- With \"") }
    appendLine()
    val ignored = strays.count { (question, memory) -> answer(question, memory).startsWith("- Without") }
    // As in the app: several are found for one question, and they are judged one after another.
    var kept = 0
    var left = 0
    val began = System.nanoTime()
    helpful.forEachIndexed { index, (question, memory) ->
        val judge = Judge(brain, question)
        if (!judge.couldMatter(helpful[(index + 5) % helpful.size].second)) left++
        if (judge.couldMatter(memory)) kept++
        if (!judge.couldMatter(strays[(index + 3) % strays.size].second)) left++
    }
    appendLine().appendLine("Three at a time: $kept of ${helpful.size} that help were kept, and $left of ${helpful.size * 2} strays left out, ${(System.nanoTime() - began) / 1_000_000 / helpful.size} ms for three")
    appendLine().appendLine("$used of ${helpful.size} memories that help were used, and $ignored of ${strays.size} strays left out")
}

/** Questions about the owner that nothing was found for, and then ones with an answer that needs nobody. */
private val nobodyTold = listOf(
    "What do I still need to pay?", "Which of my trips was in spring?", "Where are my spare keys?", "How far do I run each week?", "What's my sister's name?", "When is my dentist appointment?",
    "Who did I meet on Monday?", "What did I have for dinner yesterday?", "How much did I pay for my bike?", "Which school did I go to?",
)
private val anyoneKnows = listOf("What does my name mean if I'm called Peter?", "What's the capital of my favourite country, Japan?", "How many bones do I have in my hand?", "Why am I tired after lunch?", "What should I do if my phone gets wet?")

/** Whether it admits that it doesn't know, instead of making something up about the owner. */
internal suspend fun unknown(brain: Brain, name: String): String = buildString {
    appendLine("# $name and what nobody told it").appendLine()
    for (question in nobodyTold + anyoneKnows) {
        val answer = StringBuilder()
        val message = listOfNotNull(messageText(question, emptyList(), emptyList()), unknownNote(question)).joinToString("\n")
        brain.reply(Prompt(1, systemText("Tuesday 22 December 2026", "", "Iris"), emptyList(), message)).collect(answer::append)
        appendLine("- $question ${answer.toString().replace(Regex("\\s+"), " ").take(300)}")
    }
}
