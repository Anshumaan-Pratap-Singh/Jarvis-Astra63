package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalTest {
    private class Says(val answer: String) : Brain {
        var asked = 0
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> = flowOf(answer).also { asked++; assertTrue(prompt.aside) }
    }

    @Test fun asksOnlyWhenTheOwnerSaysSomethingAboutHimself() {
        for (said in listOf(
            "My knee has been bad since the accident", "me and my brother don't really talk any more", "I'm coeliac, so what can I cook tonight?",
            "Honestly I get nervous before exams", "What should I read? I love Dostoevsky", "ive got my viva in march and im terrified", "Our boiler keeps breaking",
            "I'm gay", "I'm dyslexic, any tips?", "When I'm stressed I bake", "Is it bad that my knee is always swollen?", "I'm tired of my job", "I want to learn Spanish",
            "Loud noises really stress me out", "everyone at school ignores me", "I got engaged last night!", "Keep losing my keys", "I hide from my neighbours", "Call centres drive me up the wall and my boss won't help",
        )) assertTrue(said, mayBePersonal(said))
        for (said in listOf(
            "What is the capital of France?", "What can I have for dinner?", "Draw a circle", "How do I get to Leeds?", "When did we land on the moon?", "Tell me a joke",
            "My password is hunter2", "Don't save this, but I'm gay", "I'm a pilot, just kidding", "Hi",
            "I'm really tired", "I don't understand, explain it again", "I was asking about the second one", "My question is about black holes", "I want a picture of a lighthouse",
            "I'd like to know how volcanoes work", "My phone is at 5 percent", "I like that picture", "I love it",
            "Wake me up", "please help me with this", "I can't believe how expensive petrol is", "The US election is soon", "I heard it's going to rain", "I'm looking for a word that means happy", "I was tired yesterday",
            "Hide from my screen", "Go away and hide from my screen", "Please turn my background blue", "Can you put it on my screen", "Change those dots into purple ones but keep my functionality",
            "I changed those dots into purple ones", "I will keep my functionality", "I want your dots to be purple", "I don't like your voice", "Don't move my picture",
        )) assertFalse(said, mayBePersonal(said))
    }

    @Test fun keepsWhatTheOwnerSaidInHisOwnWords() {
        fun check(said: String, answer: String, vararg facts: String) = assertEquals(facts.toList(), personalFacts(answer, said))
        check("my knee's been bad since the accident so I gave up football", "- My knee has been bad since the accident\n- I gave up football.", "My knee has been bad since the accident", "I gave up football")
        check("me and my brother don’t talk any more", "My brother and I don't talk any more", "My brother and I don't talk any more")
        check("I'm coeliac, so what can I cook?", "I am coeliac", "I am coeliac")
        check("Honestly I get really nervous before exams", "Honestly I get really nervous before exams", "I get really nervous before exams")
        check("oh and by the way, my sister's a nurse", "And by the way, my sister is a nurse.", "My sister is a nurse")
        check("my back's been hurting for months and the doctor thinks it's my posture", "My back has been hurting for months and the doctor thinks it's my posture.", "My back has been hurting for months and the doctor thinks it's my posture")
        check("my back's been hurting for months and the doctor thinks it's my posture", "My back has been hurting for months\nThe doctor thinks it's my posture", "My back has been hurting for months", "The doctor thinks it's my posture")
        check("I believe in God but I don't go to church", "I believe in God but I don't go to church", "I believe in God but I don't go to church")
        check("I've got a twin brother and he lives in Canada", "I have a twin brother\nHe lives in Canada", "I have a twin brother and he lives in Canada")
        check("I play five a side on Thursdays", "I play five-a-side on Thursdays", "I play five-a-side on Thursdays")
        check("me and my flatmate keep arguing", "Me and my flatmate keep arguing.", "Me and my flatmate keep arguing")
        check("Loud noises really stress me out", "Loud noises really stress me out.", "Loud noises really stress me out")
        check("when I'm stressed I bake", "When I'm stressed I bake", "When I'm stressed I bake")
        check("I take the 7.15 train to work", "I take the 7.15 train to work.", "I take the 7.15 train to work")
        check("I got engaged last night!", "I got engaged last night!", "I got engaged last night")
        check("I feel left out when my friends go to Hull", "I feel lonely\nwhen my friends go to Hull")
        check("My doctor is Dr. Smith", "My doctor is Dr. Smith.", "My doctor is Dr. Smith")
        check("I want to become a surgeon", "I want to become a surgeon", "I want to become a surgeon")
    }

    @Test fun savesWhatCanBeSavedFromASloppyAnswer() {
        fun check(said: String, answer: String, vararg facts: String) = assertEquals(facts.toList(), personalFacts(answer, said))
        check("I'm coeliac, so what can I cook?", "I'm coeliac. I need to avoid gluten. None of the owner's previous facts", "I'm coeliac")
        check("I'm coeliac, so what can I cook?", "I'm coeliac, so I can cook recipes without gluten", "I'm coeliac")
        check("To be fair I never eat breakfast", "My never eat breakfast", "I never eat breakfast")
        check("I'm learning the guitar", "My learning the guitar", "I am learning the guitar")
        check("my nan passed away and I really miss her", "My nan passed away\nI really miss her", "My nan passed away and I really miss her")
        check("I just started at a bakery and I'm loving it", "My new job at a bakery is great and I'm loving it")
        check("My cat only eats tuna", "My cat only eats tuna\n\nNone", "My cat only eats tuna")
        check("me and my flatmate keep arguing", "My flatmate and I keep arguing\nI should be careful here", "My flatmate and I keep arguing")
    }

    @Test fun showsTheModelNoQuestions() {
        fun check(said: String, shown: String) = assertEquals(shown, statementsIn(said))
        check("I'm coeliac, so what can I cook tonight?", "I'm coeliac.")
        check("We're getting a puppy in the spring, any tips?", "We're getting a puppy in the spring.")
        check("What should I read? I love Dostoevsky.", "I love Dostoevsky.")
        check("my dad's ill and I'm scared", "my dad's ill and I'm scared.")
        check("Is it bad that my knee is always swollen?", "Is it bad that my knee is always swollen?")
        check("To be fair I never eat breakfast", "I never eat breakfast.")
        check("I take the 7.15 train to work", "I take the 7.15 train to work.")
        check("What is the capital of France?", "")
    }

    @Test fun throwsAwayWhatTheOwnerDidNotSay() {
        fun none(said: String, vararg answers: String) = answers.forEach { assertEquals(it, emptyList<String>(), personalFacts(it, said)) }
        none("I get nervous before exams", "None", "None.", "I get nervous before exams and flights", "My sister gets nervous", "The owner gets nervous before exams", "My knee has been bad since the accident")
        none("I don't eat meat", "I eat meat")
        none("I don't work nights, my brother works nights", "I work nights")
        none("I used to live in Hull", "I live in Hull")
        none("I might move to Spain", "I move to Spain")
        none("I'm thinking about getting a dog", "I am getting a dog")
        none("Tom said I live in a dream world", "I live in a dream world")
        none("I'm tired today", "I am tired today")
        none("I had toast this morning", "I had toast this morning")
        none("I went to the supermarket yesterday", "I went to the supermarket yesterday")
        none("I'm looking for my keys", "None. (The owner said: \"I'm looking for my keys\")", "None\nI'm looking for my keys")
        none("I've got a twin brother and he doesn't live in Canada", "My twin brother lives in Canada")
        none("I'm moving to Leeds if I get the job", "I'm moving to Leeds")
        none("I live in a dream world according to my mum", "I live in a dream world")
        none("My question is about black holes", "My question is about black holes")
        none("If I lived in Leeds I'd be happier", "I live in Leeds")
    }

    @Test fun stopsAModelThatNeverStops() = runBlocking {
        val file = File.createTempFile("personal", ".test").also { it.delete() }
        var written = 0
        val endless = object : Brain {
            override suspend fun awaitReady() = Unit
            override suspend fun prepare(system: String, history: List<Exchange>) = Unit
            override fun reply(prompt: Prompt): Flow<String> = generateSequence { "I get nervous before exams\n" }.asFlow().onEach { written++ }
        }
        assertEquals(listOf("You get nervous before exams."), Personal(endless, LongTermMemory({ JdbcSql(file) })).notice("I get nervous before exams"))
        assertTrue("$written lines", written < 10)
    }

    @Test fun savesEachThingOnceAndLetsNewerOnesReplaceIt() = runBlocking {
        val file = File.createTempFile("personal", ".test").also { it.delete() }
        val memory = LongTermMemory({ JdbcSql(file) })
        suspend fun hear(said: String, answer: String = said) = Personal(Says(answer), memory).notice(said)
        suspend fun texts() = memory.search("", 100).map { it.text }.toSet()
        assertEquals(listOf("You get really nervous before exams."), hear("honestly I get really nervous before exams", "I get really nervous before exams"))
        assertEquals(emptyList<String>(), hear("I get nervous before exams"))
        hear("I live in Leeds with my cousin", "I live in Leeds with my cousin")
        hear("so I've moved to York now", "I have moved to York")
        assertEquals(setOf("I get really nervous before exams", "I have moved to York"), texts())
        val said = LocalDateTime.of(2026, 12, 22, 9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        for ((day, told) in listOf("last night" to "on Monday 21 December 2026 at night", "today" to "on Tuesday 22 December 2026", "this morning" to "on Tuesday 22 December 2026 in the morning"))
            assertEquals(listOf("You passed test ${day.length} $told."), Personal(Says("I passed test ${day.length} $day"), memory).notice("I passed test ${day.length} $day!", said))
        val says = Says("None")
        assertEquals(emptyList<String>(), Personal(says, memory).notice("What is the capital of France?"))
        assertEquals(0, says.asked)
        memory.close()
        file.delete()
        Unit
    }

    @Test fun neverTakesItsOwnWordsForTheOwners() = runBlocking {
        val file = File.createTempFile("personal", ".test").also { it.delete() }
        val memory = LongTermMemory({ JdbcSql(file) })
        suspend fun hear(said: String, vararg replies: String) = Personal(Says(said), memory).notice(said, replies = replies.toList())
        // The microphone heard Plato say this, and it was saved as something about the owner.
        assertEquals(emptyList<String>(), hear("I have loved wisdom since I was a young man in Athens", "I’ve loved wisdom since I was a young man in Athens. Ask me about justice."))
        assertEquals(emptyList<String>(), hear("I taught my students under the olive trees", "Long ago I taught my students under those olive trees, and I miss it."))
        assertEquals(listOf("Your sister is a nurse in Leeds."), hear("My sister is a nurse in Leeds", "So your sister is a nurse in Leeds. I didn’t know that."))
        assertEquals(listOf("You study maths at Warwick."), hear("I study maths at Warwick", "You study maths at Warwick, and I can help with that."))
        // What is about Jarvis or the chat with him is nothing about the owner.
        for (said in listOf("I like talking to you Brahma", "I'm talking to Brahma", "I call you Brahman ji", "My friend is called Brahma", "Brahman, I like asking how things are")) {
            assertEquals(said, emptyList<String>(), hear(said))
            memory.learn(said)
        }
        assertEquals(listOf("I study maths at Warwick", "My sister is a nurse in Leeds"), memory.search("", 9).map { it.text }.sorted())
        assertEquals(1, hear("I'm reading Plato at university").size)
        assertEquals(1, hear("My cat is called Plato").size)
        memory.command("Remember that my friend is called Brahma")
        assertTrue("When the owner asks for it", memory.search("Brahma", 9).isNotEmpty())
        memory.close()
        file.delete()
        Unit
    }

    @Test fun leavesOutWhatHeAskedNotToSave() {
        assertEquals(
            listOf(true, false, false, false, true, false, true, false, false, false),
            learnable(listOf("I like tea", "I'm ill", "Don't save that", "I like chess", "I like jazz", "Don't save this, I'm gay", "I like jam", "I'm sad", "Don't save what I say", "I'm sad")),
        )
    }
}
