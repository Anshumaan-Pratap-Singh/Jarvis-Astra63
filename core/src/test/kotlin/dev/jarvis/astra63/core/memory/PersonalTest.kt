package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import java.io.File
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
        )) assertTrue(said, mayBePersonal(said))
        for (said in listOf(
            "What is the capital of France?", "What can I have for dinner?", "Draw a circle", "How do I get to Leeds?", "When did we land on the moon?", "Tell me a joke",
            "My password is hunter2", "Don't save this, but I'm gay", "I'm a pilot, just kidding", "Hi",
        )) assertFalse(said, mayBePersonal(said))
    }

    @Test fun keepsWhatTheOwnerSaidInHisOwnWords() {
        fun check(said: String, answer: String, vararg facts: String) = assertEquals(facts.toList(), personalFacts(answer, said))
        check("my knee's been bad since the accident so I gave up football", "- My knee has been bad since the accident\n- I gave up football.", "My knee has been bad since the accident", "I gave up football")
        check("me and my brother don’t talk any more", "My brother and I don't talk any more", "My brother and I don't talk any more")
        check("I'm coeliac, so what can I cook?", "I am coeliac", "I am coeliac")
        check("Honestly I get really nervous before exams", "Honestly I get really nervous before exams", "I get really nervous before exams")
        check("oh and by the way, my sister's a nurse", "And by the way, my sister is a nurse.", "My sister is a nurse")
        check("I want to become a surgeon", "I want to become a surgeon", "I want to become a surgeon")
    }

    @Test fun throwsAwayWhatTheOwnerDidNotSay() {
        fun none(said: String, vararg answers: String) = answers.forEach { assertEquals(it, emptyList<String>(), personalFacts(it, said)) }
        none("I get nervous before exams", "None", "None.", "I get nervous before exams and flights", "My sister gets nervous", "The owner gets nervous before exams", "My knee has been bad since the accident")
        none("I don't eat meat", "I eat meat")
        none("I used to live in Hull", "I live in Hull")
        none("I might move to Spain", "I move to Spain")
        none("I'm thinking about getting a dog", "I am getting a dog")
        none("Tom said I live in a dream world", "I live in a dream world")
        none("I'm tired today", "I am tired today")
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
        val says = Says("None")
        assertEquals(emptyList<String>(), Personal(says, memory).notice("What is the capital of France?"))
        assertEquals(0, says.asked)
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
