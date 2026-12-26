package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallsTest {
    @Test
    fun theFilesArePinned() {
        assertEquals(6_038_734L, CallModels.totalBytes)
        assertEquals(4, CallModels.files.map { it.sha256 }.toSet().size)
        for (file in CallModels.files) assertTrue(file.name, Regex("/[0-9a-f]{40}/").containsMatchIn(file.url))
    }

    @Test
    fun everyCallIsOneLineWithItsName() {
        val lines = callWords(CallEase.Normal, emptyMap()).trimEnd().lines()
        assertTrue("▁HE Y ▁P LA T O :1.6 #0.15 @Plato" in lines)
        for (callee in Callee.entries) assertTrue(callee.name, lines.any { it.endsWith("@${callee.name}") })
        assertEquals(lines.size, lines.map { it.substringBefore(" :") }.toSet().size)
        assertTrue(callWords(CallEase.Easy, emptyMap()).contains(":3.0 #0.05"))
    }

    @Test
    fun theOwnersOwnWayCountsFirst() {
        val own = "▁HE Y ▁BRO M ▁HA"
        assertEquals("$own :1.0 #0.25 @Brahma", callWords(CallEase.Strict, mapOf(Callee.Brahma to listOf(own))).lines().first { "@Brahma" in it })
        // The way someone else is already called stays theirs or his, but never both.
        val shared = "▁HE Y ▁P LA T O"
        assertEquals(1, callWords(CallEase.Normal, mapOf(Callee.Iris to listOf(shared))).lines().count { it.startsWith("$shared :") })
    }

    @Test
    fun onlyTheOwnersOwnWayIsSpelledOutForTheJudge() {
        assertEquals("", callWords(CallEase.Normal, emptyMap(), usual = false))
        assertEquals("▁HE Y ▁BRO M ▁HA :3.0 #0.05 @Brahma\n", callWords(CallEase.Easy, mapOf(Callee.Brahma to listOf("▁HE Y ▁BRO M ▁HA")), usual = false))
        assertEquals("", knownCalls("", sequenceOf("▁HE 1")))
    }

    @Test
    fun theJudgeMustBeSureEnough() {
        val sure = floatArrayOf(-9f, 5f, 1f, -9f)
        assertEquals(Callee.Plato, CallEase.Normal.called(sure))
        assertEquals(Callee.Plato, CallEase.Easy.called(sure))
        assertNull(CallEase.Strict.called(sure))
        assertNull(CallEase.Easy.called(floatArrayOf(-9f, -4f, -1f, -9f)))
    }

    @Test
    fun onlyACallCanBeTaught() {
        assertEquals("▁HE Y ▁B RU M ▁HA", ownCall(listOf("▁HE", "Y", "▁B", "RU", "M", "▁HA")))
        assertEquals("As the recogniser writes them", "▁HE Y ▁B RU M ▁HA", ownCall(listOf(" HE", "Y", " B", "RU", "M", " HA")))
        assertNull(ownCall(listOf("▁HE", "Y")))
        assertNull(ownCall(emptyList()))
        assertNull(ownCall("▁WHAT ▁IS ▁THE ▁WEATHER ▁LIKE ▁TODAY ▁IN ▁LONDON".split(' ')))
    }

    @Test fun aPieceThatTheListenerDoesNotKnowIsLeftOut() {
        val tokens = sequenceOf("▁HE 1", "Y 2", "▁B 3", "RU 4", "M 5", "▁HA 6")
        val words = "▁HE Y ▁B RU M ▁HA :1.6 #0.15 @Brahma\n▁HE Y ▁B XX :1.6 #0.15 @Brahma\n"
        assertEquals("▁HE Y ▁B RU M ▁HA :1.6 #0.15 @Brahma\n", knownCalls(words, tokens))
    }

    @Test
    fun theCallIsCutOff() {
        assertEquals("What is the weather tomorrow?", afterCall("Hey Platter, what is the weather tomorrow?"))
        assertEquals("Set a timer for five minutes.", afterCall("Hey Brum, ha set a timer for five minutes."))
        assertEquals("What time is it?", afterCall("Heybrama what time is it?"))
        assertEquals("Tell me a story.", afterCall("Iris, tell me a story."))
        assertEquals("मौसम कैसा है?", afterCall("हे ब्रह्मा, मौसम कैसा है?"))
        assertNull(afterCall("Hey, Plato."))
        assertNull(afterCall("Hey Brahma"))
        assertNull(afterCall("Hey Bruh, ma."))
    }

    @Test
    fun aQuestionWhoseCallWasNotWrittenDownStaysWhole() {
        assertEquals("What is the weather?", afterCall("What is the weather?"))
        assertEquals("What is the weather?", afterCall("Hey, what is the weather?")?.removePrefix("Hey, ")?.replaceFirstChar(Char::uppercase))
        assertEquals("Please remind me at six.", afterCall("Please remind me at six."))
        assertEquals("Hamlet was written by whom?", afterCall("Hamlet was written by whom?"))
    }

    @Test
    fun aCallIsFoundInWhatWasHeardAnyway() {
        assertEquals(Callee.Brahma, calledIn("Hey Brahma, how old is the universe?"))
        assertEquals(Callee.Plato, calledIn("Hey, Plato what is virtue?"))
        assertEquals(Callee.Brahma, calledIn("हे ब्रह्मा, मौसम कैसा है?"))
        assertEquals(Callee.Iris, calledIn("Hi Iris."))
        assertNull(calledIn("Plato was a Greek philosopher."))
        assertNull(calledIn("Hey Platonic love is what?"))
        assertNull(calledIn("Who is Brahma?"))
    }

    @Test
    fun aCallIsFoundHoweverItWasWrittenDown() {
        val heard = mapOf(
            Callee.Brahma to listOf("Hey brama", "Hey broma, what is that?", "Hebramha", "Hebrema, what is the weather like?", "Hey Bramha.", "Hey broomer", "Hey, grandma.", "Hibrama", "But hey broomer", "Hey brah ma what time is it", "Hey Brumma", "Heybramha", "Hey Brahmaa!", "Hey brema"),
            Callee.Plato to listOf("Hey Play-Doh.", "Hey play doh", "Hey playo, tell me a joke.", "Hey platter", "Hey Pluto, why is the sky blue?", "Hey blato", "Hi Plato", "But hey, Plato"),
            Callee.Iris to listOf("Hey eris", "Hey Irish.", "Harris.", "Hey aris", "Hey iries", "Heyris", "Hey ires, set a timer."),
            Callee.Jarvis to listOf("Hey Travis", "Hey Jervis.", "And hey, Jarvis"),
        )
        for ((callee, ways) in heard) for (way in ways) assertEquals(way, callee, calledIn(way))
        assertEquals(Callee.Brahma, calledIn("Brahma?"))
        assertEquals(Callee.Plato, calledIn("Plato, what is virtue?"))
    }

    @Test
    fun ordinaryWordsAreNoCall() {
        for (words in listOf(
            "Hey, is it raining?", "Hey, play some music.", "He arrived late.", "Hey, what's the plan?", "Hi there.", "Hey bro, what's up?", "He is a brahmin.", "Okay, bring me the list.",
            "Harris was elected.", "Brahma, Vishnu and Shiva are gods.", "Plato, who taught Aristotle, was Greek.", "Hey, I read it.", "Here is an idea.", "Iris flowers are blue.", "Hey, are you there?",
            "Hello, I was wondering.", "He erased it.", "Hey, promise me something.", "Hey, plate tectonics are odd.", "He dreamt of it.",
        )) assertNull(words, calledIn(words))
    }

    @Test
    fun theCallIsWrittenAsItWasMeant() {
        assertEquals("Hey Plato, what is virtue?", withCall("Hey platter, what is virtue?"))
        assertEquals("Hey Brahma", withCall("Hebrema"))
        assertEquals("Hey Brahma what time is it", withCall("Hey brah ma what time is it"))
        assertEquals("What is virtue?", withCall("What is virtue?"))
    }

    private fun room(loudness: Float, random: Random) = FloatArray(WINDOW_SAMPLES) { (random.nextFloat() - 0.5f) * 2 * loudness }
    private fun voice(loudness: Float) = FloatArray(WINDOW_SAMPLES) { loudness * sin(2 * PI.toFloat() * 200 * it / SAMPLE_RATE) }

    @Test
    fun aQuietRoomLetsNothingThrough() {
        val random = Random(1)
        val gate = SoundGate()
        // The first second may pass, until it knows how loud the room is.
        repeat(60) { gate.accept(room(0.003f, random)) }
        val passed = (1..3_000).sumOf { gate.accept(room(0.003f, random)).size }
        assertTrue("$passed of 3000", passed < 30)
    }

    @Test
    fun aVoiceComesThroughWithWhatWasJustBefore() {
        val random = Random(2)
        val gate = SoundGate()
        repeat(300) { gate.accept(room(0.003f, random)) }
        assertFalse(gate.open)
        assertTrue(gate.accept(voice(0.02f)).isEmpty())
        val first = gate.accept(voice(0.02f))
        assertTrue(first.size in 10..30)
        assertTrue(gate.open)
        // A short pause between two words doesn't close it.
        repeat(15) { assertEquals(1, gate.accept(room(0.003f, random)).size) }
        assertEquals(1, gate.accept(voice(0.02f)).size)
        repeat(80) { gate.accept(room(0.003f, random)) }
        assertFalse(gate.open)
    }

    @Test
    fun oneSayingIsCutOut() {
        for (loudness in listOf(0.0005f, 0.003f, 0.02f)) {
            val random = Random(4)
            val one = OneSaying()
            repeat(70) { assertTrue(one.accept(room(loudness, random))) }
            assertNull(one.said)
            repeat(12) { assertTrue(one.accept(voice(0.2f))) }
            // A pause between two words doesn't end it.
            repeat(8) { assertTrue(one.accept(room(loudness, random))) }
            repeat(12) { assertTrue(one.accept(voice(0.2f))) }
            var more = 0
            while (one.accept(room(loudness, random))) more++
            assertTrue("$more", more in 15..25)
            assertTrue("${one.said?.size}", one.said!!.size / WINDOW_SAMPLES in 50..70)
        }
    }

    @Test
    fun nobodySaysAnything() {
        val random = Random(5)
        val one = OneSaying()
        var taken = 1
        while (one.accept(room(0.004f, random))) taken++
        assertEquals(220, taken)
        assertNull(one.said)
    }

    @Test
    fun itGetsUsedToAFan() {
        val random = Random(3)
        val gate = SoundGate()
        repeat(300) { gate.accept(room(0.002f, random)) }
        repeat(4_000) { gate.accept(room(0.008f, random)) }
        assertFalse(gate.open)
    }

    @Test
    fun theOwnerCanEndIt() {
        for (words in listOf("Thanks.", "No, thank you", "Never mind", "That’s all.", "Okay, thanks Plato", "Stop", "Good night, Iris.", "No")) assertTrue(words, endsCall(words))
        for (words in listOf("Stop the timer", "No, the other one", "Thanks, and what about tomorrow?", "What is nothing?", "Good night stories please", "")) assertFalse(words, endsCall(words))
    }

    @Test
    fun theSoundOfACallIsTakenFromItsBeginning() {
        assertEquals(1.4f, callLength(floatArrayOf(0.32f, 0.4f, 0.72f)), 1e-4f)
        // The times can start again in the middle of a long sound, so an odd one takes more rather than less.
        assertEquals(1f, callLength(floatArrayOf(0.9f, 0.1f)), 1e-4f)
        assertEquals(3f, callLength(floatArrayOf(0f, 90f)), 1e-4f)
        assertEquals(3f, callLength(floatArrayOf()), 1e-4f)
    }

    @Test
    fun itKeepsToTheHoursTheOwnerChose() {
        assertTrue(CallTimes(onlyWhenHandy = false, charging = false, screenOn = false).allow)
        assertFalse(CallTimes(onlyWhenHandy = true, charging = false, screenOn = false).allow)
        assertTrue(CallTimes(onlyWhenHandy = true, charging = true, screenOn = false).allow)
        assertTrue(CallTimes(onlyWhenHandy = true, charging = false, screenOn = true).allow)
    }
}
