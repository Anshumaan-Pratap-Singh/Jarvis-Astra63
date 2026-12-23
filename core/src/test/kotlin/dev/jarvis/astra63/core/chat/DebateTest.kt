package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebateTest {
    @Test fun hearsThatADebateIsWantedAndWhatAbout() {
        for ((request, topic) in listOf(
            "Debate whether free will exists" to "whether free will exists",
            "Let's have a debate about pineapple on pizza." to "pineapple on pizza",
            "Can you two argue about whether cats are better than dogs?" to "whether cats are better than dogs",
            "Have Plato and Brahma debate if money makes people happy" to "if money makes people happy",
            "Plato and Brahma, debate the question of immortality" to "immortality",
            "Hey Plato, argue with Brahma about free will" to "free will",
            "I want you all to debate cats versus dogs" to "cats versus dogs",
            "Make them argue about tea or coffee please" to "tea or coffee",
            "Start a debate between Plato and Brahma on whether art matters" to "whether art matters",
            "could you have a quick debate about homework?" to "homework",
            "I'd like to hear a debate about nuclear power" to "nuclear power",
            "Let Plato and Iris argue it out over who is right about time" to "who is right about time",
            "Get the three of you to debate is water wet" to "is water wet",
        )) assertEquals(request, topic, Debate.askedFor(request)?.topic)
    }

    @Test fun aDebateOnlyComesWhenItIsAskedFor() {
        for (request in listOf(
            "What is a debate?", "Who won the debate last night?", "I have a debate tomorrow", "Give me some debate topics", "Start a debate club",
            "Don't argue with me", "Argue with me about football", "Let's debate with me", "Why do people argue about politics?", "My parents argue about money",
            "Write a debate speech about cars", "How do I prepare for a debate?", "Is it good to debate?", "Plato, what do you think about free will?",
            "Plato and Brahma are both here", "Tell me about Plato and Brahma", "Do Plato and Aristotle argue about forms?", "Should I argue about the bill?",
            "Draw a graph of the debate results", "The debate about Brexit was long", "Remember that I have a debate on Friday", "Help me argue that cats are better",
        )) assertNull(request, Debate.askedFor(request))
    }

    @Test fun asksWhatItIsAboutAndTakesTheNextThingForIt() {
        for (request in listOf("Have a debate", "Let's have a debate please", "Let Plato and Brahma argue with each other", "Debate!")) assertEquals(request, "", Debate.askedFor(request)?.topic)
        assertEquals("Whether we should colonise Mars", Debate.askedFor("Whether we should colonise Mars.", Debate.WHAT_ABOUT)?.topic)
        assertNull(Debate.askedFor("Whether we should colonise Mars.", "Something else"))
    }

    @Test fun whoArguesIsWhoWasNamed() {
        assertEquals(listOf("Plato", "Brahma", "Plato", "Brahma", "Iris"), Debate.askedFor("Have a debate about tea")!!.turns)
        assertEquals(listOf("Iris", "Plato", "Iris", "Plato", "Brahma"), Debate.askedFor("Let Iris and Plato argue about tea")!!.turns)
        assertEquals(listOf("Brahma", "Plato", "Brahma", "Plato", "Iris"), Debate.askedFor("Brahma, argue with Plato about tea")!!.turns)
        assertEquals("What they talk about doesn’t choose who talks.", "Plato", Debate.askedFor("Debate whether Iris is quicker than Brahma")!!.first)
    }

    @Test fun eachHasASideOfHisOwn() {
        fun sides(topic: String) = Debate(topic).let { debate ->
            listOf("Plato", "Brahma").map { name ->
                val prompt = debate.prompt(1, name, emptyList(), "today")
                prompt.system.substringAfter("You are $name, ").substringAfter("listens. You are ").substringBefore(", whatever") + ": " + prompt.message.substringAfter("Tell ").substringAfter(": ").substringBefore(" Give")
            }
        }
        assertEquals(listOf("for tea and against coffee: why tea, and not coffee?", "for coffee and against tea: why coffee, and not tea?"), sides("tea or coffee"))
        assertEquals(listOf("for cats and against dogs: why cats, and not dogs?", "for dogs and against cats: why dogs, and not cats?"), sides("which is better, cats or dogs"))
        assertEquals("sure that it isn’t true that free will exists: why isn’t it true that free will exists?", sides("whether free will exists")[1])
        assertEquals(listOf("sure that the answer is yes: why is the answer yes?", "sure that the answer is no: why is the answer no?"), sides("is water wet"))
        assertEquals(listOf("for it: what speaks for pineapple on pizza?", "against it: what speaks against pineapple on pizza?"), sides("pineapple on pizza"))
    }

    @Test fun everybodyReadsWhatWasSaidBefore() {
        val debate = Debate("whether free will exists")
        val said = listOf(Speech("Plato", "We choose."), Speech("Brahma", "We are carried."), Speech("Plato", "Not me."))
        val answer = debate.prompt(7, "Brahma", said, "Tuesday 22 December 2026")
        assertTrue(answer.message, answer.message.startsWith("The debate: Whether free will exists?"))
        assertTrue(answer.message, "what will be left of it" in answer.message && "Plato has just said to you: “Not me.”" in answer.message)
        assertFalse("He would only say it again: ${answer.message}", "We choose." in answer.message || "We are carried." in answer.message)
        assertTrue(answer.history.isEmpty())
        val end = debate.prompt(7, "Iris", said, "today").message
        assertTrue(end, "Plato is sure that free will exists, and said: “We choose. Not me.”" in end && "said: “We are carried.”" in end)
    }

    private fun turn(name: String, vararg pieces: String): Pair<String, Turn> {
        val shown = StringBuilder()
        val turn = Turn(name) { shown.append(it) }
        pieces.forEach(turn::add)
        turn.finish()
        return shown.toString() to turn
    }

    @Test fun onlyWhatHeSaysIsShown() {
        assertEquals("We choose every day.", turn("Plato", "Pla", "to: We ", "choose every day.").first)
        assertEquals("We choose every day.", turn("Plato", "**Plato:** We choose every day.").first)
        assertEquals("We choose. Every day.", turn("Plato", "*strokes his beard* We choose.\n\n", "Every day.").first)
        assertEquals("You don’t have it. I do.", turn("Plato", "You don’t *have* it. *smiles* I do.").first)
        assertEquals("Being is all.", turn("Plato", "*Being* is all.").first)
        assertEquals("Rivers don’t choose.", turn("Brahma", "\"Rivers don’t choose.\"").first)
        assertEquals("Plato is right about rivers.", turn("Iris", "Plato is right about rivers.").first)
        assertEquals("Yes.", turn("Iris", "Yes.").first)
    }

    @Test fun aNameAsAWordStays() = assertEquals("Iris, said my teacher, is a name for the rainbow.", turn("Plato", "Iris, said my teacher, is a name for the rainbow.").first)

    @Test fun nobodySpeaksForAnother() {
        val (shown, turn) = turn("Plato", "We choose every day.\n", "\nBrah", "ma: No, we don’t.", " And more.")
        assertEquals("We choose every day.", shown)
        assertTrue(turn.over)
    }

    @Test fun whatIsShownNeverHasToBeTakenBack() {
        val written = "Plato: *smiles* We choose every day, and **that** is what makes us free.\n\nBrahma: No."
        val shown = ArrayList<String>()
        val turn = Turn("Plato") { shown += it }
        for (letter in written) turn.add(letter.toString())
        turn.finish()
        assertEquals("We choose every day, and that is what makes us free.", shown.joinToString(""))
        assertEquals(shown.joinToString(""), turn.text)
    }

    @Test fun saysNothingThatWasSaidBefore() {
        val before = HashSet<String>()
        fun say(name: String, text: String) = StringBuilder().also { shown -> Turn(name, before) { shown.append(it) }.apply { add(text); finish() } }.toString()
        assertEquals("Tea has been drunk for ages. It calms.", say("Plato", "Tea has been drunk for ages. It calms."))
        assertEquals("Coffee wakes you up.", say("Brahma", "Tea has been drunk for ages! Coffee wakes you up."))
        assertEquals("Only copied, so there is nothing", "", say("Brahma", "Tea has been drunk for ages. Coffee wakes you up."))
        assertEquals("Not even the word that comes after it", "", say("Brahma", "Tea has been drunk for ages. Coffee wakes you up. Tea"))
        assertEquals("Short ones may come again.", "It calms. And I like that.", say("Plato", "It calms. And I like that."))
    }

    @Test fun nobodySpeaksOfHimselfAsOfAnother() {
        assertEquals("You miss the point.", turn("Brahma", "You miss the point. The problem with Brahma’s view is that it is cold.").first)
        assertEquals("You’re right about time. You are wrong.", turn("Plato", "You’re both right about time. You are both wrong.").first)
        assertEquals("You are both right.", turn("Iris", "You are both right.").first)
        val shown = StringBuilder()
        Turn("Brahma", himself = true) { shown.append(it) }.apply { add("Brahma is older than the sea."); finish() }
        assertEquals("Brahma is older than the sea.", shown.toString())
    }

    @Test fun aSentenceThatTheModelCouldNotFinishIsLeftOut() = assertEquals("We choose every day.", turn("Plato", "We choose every day. And that is what", " makes").first)

    @Test fun endsAfterASentenceWhenHeHasSaidEnough() {
        val sentence = "The river that I step into today is not the river of yesterday. "
        val (shown, turn) = turn("Brahma", *Array(20) { "Day $it: $sentence" })
        assertTrue(turn.over)
        assertTrue(shown.endsWith("yesterday."))
        assertTrue(shown.split(' ').size in 60..85)
        assertFalse(turn("Brahma", sentence).second.over)
    }

    @Test fun aDebateIsKeptAsSpeechesAndRememberedInShort() {
        val reply = "Plato: We choose.\n\nBrahma: We are carried.\n\nPlato: No.\n\nBrahma: Yes.\n\nIris: Both, but Plato more."
        assertEquals(listOf("Plato", "Brahma", "Plato", "Brahma", "Iris"), Debate.speeches(reply).map { it.who })
        assertEquals("We are carried.", Debate.speeches(reply)[1].text)
        assertEquals("Plato and Brahma argued about it, and Iris summed up: Both, but Plato more.", Debate.inShort(reply))
        assertEquals("Plato: a philosopher.", Debate.inShort("Plato: a philosopher."))
        assertEquals("Hello.", Debate.inShort("Hello."))
    }
}
