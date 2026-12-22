package dev.jarvis.astra63.core.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LearningTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val nobody = object : KnownPeople {
        override fun named(relation: String) = emptyList<String>()
        override fun relationOf(name: String): String? = null
        override fun knows(name: String) = false
    }

    private fun learn(text: String) = FactFinder(nobody, today).find(text).mapNotNull { it.text }
    private fun slots(text: String) = FactFinder(nobody, today).find(text).map { it.slots.first() }

    @Test
    fun learnsLastingFacts() {
        val expected = mapOf(
            "My name is Rowan" to "My name is Rowan",
            "I live in Harrogate." to "I live in Harrogate",
            "I've just moved to Harrogate" to "I have moved to Harrogate",
            "Oh by the way, I'm a paramedic" to "I am a paramedic",
            "I work as a graphic designer" to "I work as a graphic designer",
            "I work at the Royal Infirmary" to "I work at the Royal Infirmary",
            "I'm studying maths at Durham" to "I am studying maths at Durham",
            "I'm vegetarian" to "I am vegetarian",
            "I'm allergic to penicillin" to "I am allergic to penicillin",
            "I really love olives" to "I really love olives",
            "I can't stand coriander" to "I cannot stand coriander",
            "I don't like horror films" to "I do not like horror films",
            "My favourite colour is green" to "My favourite colour is green",
            "My sister is called Priya" to "My sister is called Priya",
            "My sister's name is Priya" to "My sister is called Priya",
            "My sister Priya is a vet" to "My sister Priya is a vet",
            "My mum lives in Whitby" to "My mum lives in Whitby",
            "I have a dog called Biscuit" to "My dog is called Biscuit",
            "I've got two kids" to "I have got two kids",
            "My mum's birthday is on the 4th of March" to "My mum's birthday is on 4 March",
            "My birthday is tomorrow" to "My birthday is on 23 December",
            "I go swimming every Tuesday" to "I go swimming every Tuesday",
            "I usually get up at half past six" to "I usually get up at half past six",
            "On weekdays I cycle to work" to null,
            "I've got a dentist appointment tomorrow" to "I have got a dentist appointment on Wednesday 23 December 2026",
            "I'm flying to Lisbon on 3 May" to "I am flying to Lisbon on 3 May 2027",
            "My driving test is on the 9th of January" to "My driving test is on 9 January 2027",
            "I speak French and German" to "I speak French and German",
            "I play the cello" to "I play the cello",
            "My shoe size is nine" to "My shoe size is nine",
            "my sister priya lives in leeds" to "My sister Priya lives in Leeds",
            "MY SISTER PRIYA LIVES IN LEEDS" to "My sister Priya lives in Leeds",
        )
        for ((said, learned) in expected) assertEquals(said, listOfNotNull(learned), learn(said))
    }

    @Test
    fun separatesFactsInOneBreath() {
        assertEquals(listOf("My sister Priya is a vet", "My sister Priya lives in Leeds"), learn("My sister Priya is a vet and lives in Leeds"))
        assertEquals(listOf("I live in York", "My brother is called Sam"), learn("I live in York and my brother is called Sam"))
        assertEquals(listOf("My mum lives in Bath", "My mum loves gardening"), learn("My mum lives in Bath. She loves gardening."))
    }

    @Test
    fun ignoresWhatIsNotAFact() {
        val ignored = listOf(
            // Questions
            "Do I live in Leeds?", "What if I moved to Leeds?", "is my sister a vet", "Where does my sister Priya live",
            "I like coffee, don't I", "My sister is a vet, right?", "Did you know I live in York?",
            // Hypotheticals and doubt
            "If I lived in Leeds I'd be happier", "I might move to Leeds", "I wish I lived in Rome", "I think I'm allergic to cats",
            "Maybe I'm a morning person", "Imagine I'm a pilot", "Let's say my name is Bob", "I used to live in Hull", "I'd love a dog",
            "I'm thinking about moving to Leeds in June", "I want to live in Spain", "I should be vegetarian",
            // Quotes and stories
            "Tom said I live in a dream world", "\"I live in Leeds\" is my favourite line", "In the film my name is Neo",
            "According to the news I live in the rudest town", "The song goes I love rock and roll", "My character is a vet",
            // Jokes
            "I'm a pilot, just kidding", "I live on the moon haha", "I love Mondays, not really", "Yeah right, I love ironing",
            // Commands
            "Set a timer for ten minutes", "Remind me to call my mum on Friday", "Play my favourite song", "Call me a taxi", "Tell my sister I love her",
            // Passing chatter
            "I'm tired", "I'm hungry", "I'm on the bus", "I'm going to the shop", "I'm at work today", "I love it", "I like that",
            "I love you", "I hate this song", "I like how you said that", "I'm bored", "I had toast for breakfast", "My phone is dead",
            "My sister is annoying me", "My dad is coming over later", "I'm working from home today", "I'm a bit worried",
            "It's raining", "He lives in Leeds", "The Prime Minister lives in Downing Street", "Shakespeare was born in Stratford",
            "I'm good thanks", "I live in hope", "I can't eat another bite", "I'm going to bed", "I've got a headache", "My name is not Bob",
            "I'm always tired", "I like the way you talk", "My back is killing me", "My interview is going to be awful",
        )
        for (text in ignored) assertEquals(text, emptyList<String>(), learn(text))
    }

    @Test
    fun neverLearnsSecrets() {
        val secrets = listOf(
            "My password is hunter2", "my pin is 4821", "My PIN number is four eight two one", "My card number is 4111 1111 1111 1111",
            "My wifi password is on the fridge", "My sort code is 11-22-33", "My National Insurance number is QQ123456C",
            "The door code is 1234 and I live in Leeds", "My login is rowan99", "My favourite password is swordfish",
            "I always use Tr0ub4dor&3 at work", "My passport number is 123456789", "My seed phrase is apple banana cherry",
            "My card is four one one one one one one one", "My alarm code is 9876",
        )
        for (text in secrets) {
            assertTrue(text, holdsSecret(text))
            assertEquals(text, emptyList<String>(), learn(text))
        }
        for (text in listOf("My shoe size is nine", "I live at 24 Mill Lane", "Mum's phone number is 07700 900123", "I was born on 12 March 1990", "I love pinball", "The spare key is under the pot")) {
            assertTrue(text, !holdsSecret(text))
        }
    }

    @Test
    fun recognisesTheSameSubject() {
        assertEquals(slots("I live in Leeds"), slots("I've moved to York"))
        assertEquals(slots("I love coffee"), slots("I hate coffee"))
        assertEquals(slots("I'm a vet"), slots("I work as a teacher"))
        assertEquals(slots("My favourite colour is green"), slots("My favourite colour is blue"))
        assertEquals(slots("I prefer tea to coffee"), slots("I prefer coffee over tea"))
        assertEquals(slots("I usually get up at six"), slots("I always get up at half past seven"))
        assertEquals(slots("My dentist appointment is on 3 March"), slots("My dentist appointment is on 10 March"))
        assertEquals(slots("My boss is called Tom"), slots("My boss is called Ann"))
        assertTrue(slots("My sister is called Priya") != slots("My sister is called Anna"))
        assertTrue(slots("I love coffee") != slots("I love tea"))
    }

    @Test
    fun pinsDatesToTheCalendar() {
        val expected = mapOf(
            "tomorrow" to "on Wednesday 23 December 2026",
            "the day after tomorrow" to "on Thursday 24 December 2026",
            "on Friday" to "on Friday 25 December 2026",
            "this Tuesday" to "on Tuesday 29 December 2026",
            "next Friday" to "next Friday (said on 22 December 2026)",
            "in two weeks" to "on Tuesday 5 January 2027",
            "in 3 days" to "on Friday 25 December 2026",
            "next week" to "in the week of 28 December 2026",
            "next month" to "in January 2027",
            "next year" to "in 2027",
            "this weekend" to "on the weekend of 26 December 2026",
            "on 3 May" to "on 3 May 2027",
            "on the 30th of December" to "on 30 December 2026",
            "on March 9th" to "on 9 March 2027",
            "on 3 May 2028" to "on 3 May 2028",
            "in June" to "in June 2027",
            "in June 2028" to "in June 2028",
            "on Monday nights" to "on Monday nights",
            "on Mondays" to "on Mondays",
            "on Monday night" to "on Monday 28 December 2026 at night",
            "on Friday morning" to "on Friday 25 December 2026 in the morning",
            "on 31 February" to "on 31 February",
        )
        for ((said, pinned) in expected) assertEquals("x $pinned", pinDates("x $said", today, plan = true))
        assertEquals("on Monday 21 December 2026", pinDates("yesterday", today, plan = false))
        assertEquals("in June", pinDates("in June", today, plan = false))
        // "The bins go out on Monday" may mean every week, so the day it was said is kept instead.
        assertEquals("on Monday night (said on 22 December 2026)", pinDates("on Monday night", today, plan = true, once = false))
        fun told(text: String) = FactFinder(nobody, today).told(text).single().text
        assertEquals("The bins go out on Monday (said on 22 December 2026)", told("the bins go out on Monday"))
        assertEquals("I have the MOT on Monday 28 December 2026", told("I have the MOT on Monday"))
        assertEquals("Bin day is Thursday", told("bin day is Thursday"))
    }

    @Test
    fun turnsWordsRoundForSpeech() {
        assertEquals("you live in Leeds", spokenBack("I live in Leeds"))
        assertEquals("you are a vet and your mum is too", spokenBack("I am a vet and my mum is too"))
        assertEquals("your sister Priya gave you a book", spokenBack("My sister Priya gave me a book."))
        assertEquals("the spare key is in the shed", spokenBack("The spare key is in the shed"))
        assertEquals("Priya moved to the US", spokenBack("Priya moved to the US"))
    }
}
