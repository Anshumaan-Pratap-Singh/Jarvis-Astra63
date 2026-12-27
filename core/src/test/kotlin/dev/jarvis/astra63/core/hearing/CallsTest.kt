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
        assertTrue("▁HE Y ▁SA RA S WA TI :1.6 #0.15 @Saraswati" in lines)
        for (callee in Callee.entries) assertTrue(callee.name, lines.any { it.endsWith("@${callee.name}") })
        assertEquals(lines.size, lines.map { it.substringBefore(" :") }.toSet().size)
        assertTrue(callWords(CallEase.Easy, emptyMap()).contains(":3.0 #0.05"))
    }

    @Test
    fun theOwnersOwnWayCountsFirst() {
        val own = "▁HE Y ▁SA RA S"
        assertEquals("$own :1.0 #0.25 @Saraswati", callWords(CallEase.Strict, mapOf(Callee.Saraswati to listOf(own))).lines().first { "@Saraswati" in it })
        // His usual call, taught once more, is there once.
        val usual = "▁HE Y ▁SA RA S WA TI"
        assertEquals(1, callWords(CallEase.Normal, mapOf(Callee.Saraswati to listOf(usual))).lines().count { it.startsWith("$usual :") })
    }

    @Test
    fun onlyTheOwnersOwnWayIsSpelledOutForTheJudge() {
        assertEquals("", callWords(CallEase.Normal, emptyMap(), usual = false))
        assertEquals("▁HE Y ▁SA RA S :3.0 #0.05 @Saraswati\n", callWords(CallEase.Easy, mapOf(Callee.Saraswati to listOf("▁HE Y ▁SA RA S")), usual = false))
        assertEquals("", knownCalls("", sequenceOf("▁HE 1")))
    }

    @Test
    fun theJudgeMustBeSureEnough() {
        val sure = floatArrayOf(-9f, 1f, -9f, 5f)
        assertEquals(Callee.Saraswati, CallEase.Normal.called(sure))
        assertEquals(Callee.Saraswati, CallEase.Easy.called(sure))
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
        val words = "▁HE Y ▁B RU M ▁HA :1.6 #0.15 @Saraswati\n▁HE Y ▁B XX :1.6 #0.15 @Saraswati\n"
        assertEquals("▁HE Y ▁B RU M ▁HA :1.6 #0.15 @Saraswati\n", knownCalls(words, tokens))
    }

    @Test
    fun theCallIsCutOff() {
        assertEquals("What is the weather tomorrow?", afterCall("Hey Sarah Swadi, what is the weather tomorrow?"))
        assertEquals("Set a timer for five minutes.", afterCall("Hey Saraswati set a timer for five minutes."))
        assertEquals("What time is it?", afterCall("Heysaraswati what time is it?"))
        assertEquals("Tell me a story.", afterCall("Saraswati, tell me a story."))
        assertEquals("मौसम कैसा है?", afterCall("हे सरस्वती, मौसम कैसा है?"))
        assertNull(afterCall("Hey, Saraswati."))
        assertNull(afterCall("Hey Saraswati"))
        assertEquals("What time is it?", afterCall("Hey sirus what he, what time is it?"))
        assertEquals("Play some music.", afterCall("Hey Cyrus Woody, play some music."))
        assertEquals("What time is it?", afterCall("Hey Sarah, what time is it?"))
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
        assertEquals(Callee.Saraswati, calledIn("Hey Saraswati, how old is the universe?"))
        assertEquals(Callee.Saraswati, calledIn("Hey, Saraswati what is virtue?"))
        assertEquals(Callee.Saraswati, calledIn("हे सरस्वती, मौसम कैसा है?"))
        assertEquals(Callee.Saraswati, calledIn("Hi Saraswati."))
        assertNull(calledIn("Saraswati was a butler."))
        assertNull(calledIn("Hey, Sarasota is where?"))
        assertNull(calledIn("Who is Saraswati?"))
    }

    @Test
    fun aCallIsFoundHoweverItWasWrittenDown() {
        for (way in listOf("Hey Sarah Swadi", "Hey Sir Swatty.", "Hey sirus waddie", "Hey, so raswati", "Hey Saraswathi, tell me a joke.", "And hey, Saraswati", "Okay Saraswati, set a timer.", "Heysaraswati", "Saraswati?", "Saraswati, what is virtue?")) assertEquals(way, Callee.Saraswati, calledIn(way))
    }

    @Test
    fun nobodyAnswersToTheVoices() {
        for (name in listOf("Iris", "Plato", "Brahma", "Jarvis")) for (way in listOf("Hey $name.", "Hey $name, what is the weather?", "$name?", "$name, tell me a story.")) assertNull(way, calledIn(way))
        // The sound for another of the names that the judge has learned is no call, however sure it is.
        for (other in 0..2) assertNull(CallEase.Easy.called(FloatArray(4) { if (it == other) 9f else if (it == 3) 7f else -9f }))
    }

    @Test
    fun ordinaryWordsAreNoCall() {
        for (words in listOf(
            "Hey, is it raining?", "Hey, play some music.", "He arrived late.", "Hey, what's the plan?", "Hi there.", "Hey bro, what's up?", "He is a brahmin.", "Okay, bring me the list.",
            "Harris was elected.", "Brahma, Vishnu and Shiva are gods.", "Plato, who taught Aristotle, was Greek.", "Hey, I read it.", "Here is an idea.", "Iris flowers are blue.", "Hey, are you there?",
            "Hello, I was wondering.", "He erased it.", "Hey, promise me something.", "Hey Sarah, what are you doing?", "Hey Sarah, wait for me.", "Hey, sorry, what did you say?", "Hey, Saturday is fine.", "Hey, surely not.", "Hey Sarah, stay with me.",
            "Saraswati, Lakshmi and Parvati are goddesses.", "Hey, sour sweets are nice.", "Hey Swati, how are you?", "Hey, plate tectonics are odd.", "He dreamt of it.",
        )) assertNull(words, calledIn(words))
    }

    @Test
    fun theCallIsWrittenAsItWasMeant() {
        assertEquals("Hey Saraswati, what is virtue?", withCall("Hey sarah swatty, what is virtue?"))
        assertEquals("Hey Saraswati", withCall("Heysaraswati"))
        assertEquals("Hey Saraswati what time is it", withCall("Hey saraswadi what time is it"))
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
        for (words in listOf("Thanks.", "No, thank you", "Never mind", "That’s all.", "Okay, thanks Saraswati", "Stop", "Good night, Saraswati.", "No")) assertTrue(words, endsCall(words))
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
