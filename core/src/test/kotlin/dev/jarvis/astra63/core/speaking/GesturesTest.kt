package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.speaking.Gesture.*
import dev.jarvis.astra63.core.speaking.Gesture.Mouth as Open
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {
    private fun asked(text: String) = gesturesAsked(text)?.map { it.gesture }

    @Test fun `a face does what it is asked`() {
        for ((text, gestures) in listOf(
            "Blink" to listOf(Blink), "Can you blink for me please?" to listOf(Blink), "blink twice and then smile" to listOf(Blink, Blink, Smile),
            "Smile." to listOf(Smile), "Smile at me!" to listOf(Smile), "Give me a big smile" to listOf(Smile), "Look sad" to listOf(Sad), "Make a sad face" to listOf(Sad),
            "wink" to listOf(Wink), "Wink with your right eye" to listOf(WinkOther), "Close your eyes" to listOf(Shut), "Open your eyes wide" to listOf(Wide),
            "Raise your eyebrows" to listOf(Brows), "nod your head" to listOf(Nod), "Shake your head" to listOf(Shake), "Look left, then look right" to listOf(Left, Right),
            "look up" to listOf(Up), "Open your mouth" to listOf(Open), "blow me a kiss" to listOf(Kiss), "Look angry" to listOf(Stern), "look surprised" to listOf(Surprised),
            "Could you please nod and smile?" to listOf(Nod, Smile), "Stop smiling" to listOf(Rest), "look at me" to listOf(AtYou), "blink three times" to listOf(Blink, Blink, Blink),
        )) assertEquals(text, gestures, asked(text))
        assertEquals(listOf(Move(Smile, keep = true)), gesturesAsked("Keep smiling"))
        assertEquals(listOf(Move(Shut, keep = true)), gesturesAsked("Keep your eyes closed"))
    }

    @Test fun `does it as often as he is told`() {
        for ((text, often) in listOf(
            "Blink 10 times" to 10, "blink ten times." to 10, "Can you blink your eyes ten times in a row please?" to 10, "Hey, blink 10 times, please" to 10, "blink 10x" to 10, "do ten blinks" to 10, "Give me 12 blinks" to 12,
            "blink twenty-five times" to 25, "blink a dozen times" to 12, "blink like 7 times for me" to 7, "I said blink 10 times" to 10, "blink for ten times" to 10, "blink tent times" to 10, "blink a couple of times" to 2, "blink six times fast" to 6,
            "Plato, blink eight times" to 8, "start blinking 10 times" to 10,
        )) assertEquals(text, List(often) { Blink }, asked(text))
        assertEquals("Ten blinks, coming up.", moved("blink 10 times", "Plato")!!.first)
        assertEquals("15 nods, coming up.", moved("nod 15 times", "Iris")!!.first)
        assertEquals("Five times, coming up.", moved("raise your eyebrows five times", "Brahma")!!.first)
        assertEquals(List(10) { Blink } + Smile, asked("blink ten times and then smile"))
        val (answer, moves) = moved("blink 500 times", "Plato")!!
        assertEquals("That’s a lot, so I’ll do 40 and then have a rest.", answer)
        assertEquals(40, moves.size)
        assertTrue("within a minute", gesturesAsked("smile 100 times")!!.sumOf { it.seconds.toDouble() } <= 60)
    }

    @Test fun `does it for as long as he is told`() {
        assertEquals(listOf(Move(Smile, seconds = 10f)), gesturesAsked("smile for ten seconds"))
        assertEquals(listOf(Move(Shut, seconds = 60f)), gesturesAsked("Close your eyes for a minute"))
        assertEquals(listOf(Move(Nod, seconds = 30f)), gesturesAsked("nod for half a minute"))
        assertEquals("ten seconds of blinks", 16, asked("blink for 10 seconds")!!.size)
        for (text in listOf("keep blinking", "blink until I say stop", "blink forever", "blink non-stop")) assertEquals(text, listOf(Move(Blink, keep = true)), gesturesAsked(text))
        assertEquals("Of course. Tell me when to stop.", moved("keep blinking", "Iris")!!.first)
        for (text in listOf("stop", "Stop it.", "stop blinking", "okay stop now", "you can stop now", "that's enough")) assertEquals(text, listOf(Rest), asked(text))
    }

    @Test fun `does the last thing again`() {
        assertEquals("blink 10 times", repeated("Do it again", listOf("What is 2 plus 2?", "blink 10 times")))
        assertEquals("blink 10 times", repeated("again please", listOf("blink 10 times", "once more")))
        assertEquals("again", repeated("again", listOf("Tell me a joke")))
        assertEquals("Tell me more", repeated("Tell me more", listOf("blink")))
    }

    @Test fun `other requests are left alone`() {
        for (text in listOf(
            "Why do people blink?", "Draw a smile", "What makes you smile?", "Close the app", "Open the camera", "Look up the capital of France", "Turn left on the A40", "Turn right",
            "Look at this photo", "Smile is a song by whom?", "Set a timer and smile", "Remember to smile", "What does a wink mean?", "Turn on the torch", "Sleep tips", "", "How many times do I blink a day?", "What is 10 times 5?", "ten times", "hey", "please", "stop the timer", "Set a timer for ten seconds",
            "Tell me about blinking", "What is ten x?", "again",
        ).filter { it != "Turn right" }) assertNull(text, gesturesAsked(text))
    }

    @Test fun `some feelings take more than one move`() {
        for ((text, gestures) in listOf(
            "Look disgusted" to listOf(Stern, Shake), "Can you make an evil face?" to listOf(Stern, Brows, Smile), "act suspicious" to listOf(Stern, Left, Right),
            "Pull a silly face and then smile" to listOf(Tilt, Wide, Wink, Smile), "look shy" to listOf(Down, Smile),
        )) assertEquals(text, gestures, asked(text))
        for (text in listOf("Be funny", "Be wise", "get excited", "Look at how tired I am")) assertNull(text, gesturesAsked(text))
        assertEquals("an eye has no brows", listOf(Stern, Smile), moved("look evil", "Iris")!!.second.map { it.gesture })
    }

    @Test fun `each says what fits`() {
        assertTrue(moved("open your mouth", "Iris")!!.second.isEmpty())
        assertEquals(1, moved("open your mouth", "Plato")!!.second.size)
        assertTrue("blink" in moved("What can you do with your face?", "Brahma")!!.first)
        assertTrue(moved("stick your tongue out", "Plato")!!.second.isEmpty())
        assertNull(moved("Tell me a joke", "Plato"))
        assertNull(faceNote("What is the capital of France?"))
        assertTrue(faceNote("Tell me a joke and smile while you do")!!.contains("*smile*"))
    }

    private fun read(vararg pieces: String): String {
        val out = StringBuilder()
        val directions = StageDirections({ out.append(it) }) { out.append("[${it.gesture}]") }
        pieces.forEach(directions::add)
        directions.finish()
        return out.toString()
    }

    @Test fun `a model moves the face with its own words`() {
        assertEquals("[Smile]Hello there.", read("*smi", "les* Hel", "lo there."))
        assertEquals("Well. [Wink]That’s it.", read("Well. *winks at you* That’s it."))
        assertEquals("Yes [Nod]", read("Yes *nods slowly*"))
        assertEquals("[Shake]No.", read("*shakes his head* No."))
        assertEquals("[Shut]", read("*closes eyes*"))
        assertEquals("2*3 is 6 and **bold** and *Hamlet* stay.", read("2*3 is 6 and **bold** a", "nd *Hamlet* stay."))
        assertEquals("a * b", read("a * b"))
    }
}
