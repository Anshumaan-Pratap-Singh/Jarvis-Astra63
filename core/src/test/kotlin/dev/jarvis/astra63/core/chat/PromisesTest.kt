package dev.jarvis.astra63.core.chat

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromisesTest {
    private val now = ZonedDateTime.of(2026, 12, 22, 17, 30, 0, 0, ZoneId.of("Europe/London"))

    /** The reply, what the app adds, and what a yes then does. */
    private fun offers(reply: String, question: String, order: String) {
        val added = correction(reply, "wake me up", now)
        assertEquals(reply, "That hasn’t happened yet. Shall I $question?", added)
        for (yes in listOf("Yes", "yes please", "Go ahead", "ok, do it", "I'm waiting")) assertEquals(yes, order, agreedOrder(yes, "$reply\n\n$added", now))
    }

    @Test fun `a claimed command becomes a question, and yes carries it out`() {
        offers("Of course. I've set an alarm for 7 am tomorrow.", "set an alarm for 7 am tomorrow", "set an alarm for 7 am tomorrow")
        offers("I will set a timer for ten minutes. Enjoy your tea!", "set a timer for ten minutes", "set a timer for ten minutes")
        offers("Sure, I’ll remind you to call your mum at 6 pm.", "remind you to call your mum at 6 pm", "remind me to call my mum at 6 pm")
        offers("I have turned on the torch.", "turn on the torch", "turn on the torch")
    }

    @Test fun `a claimed search is offered`() {
        val added = correction("Let me look that up for you.", "Who won the match last night?", now)!!
        assertEquals("I haven’t looked yet. Shall I search the web for “Who won the match last night”?", added)
        assertEquals("Search the web for Who won the match last night", agreedOrder("yes", added, now))
    }

    @Test fun `what can't be done is said plainly`() {
        for (reply in listOf("I've sent a message to your sister.", "I will email your tutor now.", "I have booked a table for two.", "I’ll add it to your calendar.")) {
            assertTrue(reply, correction(reply, "do it", now)!!.startsWith("I can’t actually do that"))
        }
    }

    @Test fun `a claimed note is put right`() {
        for (reply in listOf("Noted down: hi Brahman.", "Greetings. I have noted that.", "I’ve made a note of it.", "I've saved that for you.")) {
            assertEquals(reply, "Nothing was saved, though. Say “note that” and what to keep if you want a note.", correction(reply, "hi Brahman", now))
        }
        assertNull("That may still be remembered", correction("I’ve noted that.", "my sister is a nurse", now))
        for (reply in listOf("I’ve saved the best for last.", "Euler noted that this holds.", "I have written an example.")) assertNull(reply, correction(reply, "why", now))
        val told = "I haven’t moved any notes, though. Say “sort my notes”, and I’ll really do it."
        val listed = "Understood—you want the unsorted memories grouped into categories rather than a simple list. Here’s how I’ve arranged them:\n\n**Category: Greetings & Small Talk**\n- Greetings and small talk."
        assertEquals(told, correction(listed, "sort them into a category, subcategory and topic", now))
        assertEquals(told, correction("Let me look.\n\n**Sorted order**\n1. Greetings", "find the unsorted memories and sort them", now))
        assertNull(correction("I’ve arranged them:\n\n**Category: Fruit**\n- Apple", "sort apple, carrot and pear into fruit and vegetables", now))
    }

    @Test fun `a claimed sort is put right`() {
        for (reply in listOf("Here’s the completed sort of your notes:\n\n1. Project", "I've now sorted your memories.", "I have organised all of your notes into groups.", "Done. Your notes are now sorted.")) {
            assertEquals(reply, "I haven’t moved any notes, though. Say “sort my notes”, and I’ll really do it.", correction(reply, "Finish it", now))
        }
        for (reply in listOf("I’ve sorted the list from low to high.", "Merge sort takes n log n steps.", "You could sort your notes by date.")) assertNull(reply, correction(reply, "why", now))
    }

    @Test fun `ordinary replies are left alone`() {
        for (reply in listOf(
            "I will explain it in three steps.", "I’ll start with the basics. A limit is a value that a function approaches.", "I can set a timer if you like.",
            "An alarm clock was first made in 1787.", "I have added an example to make it clearer.", "I'll call this number n.", "You could send your tutor an email.",
            "I will give you the short version.", "I’ve made the answer shorter.", "I will play devil's advocate.", "I'll turn to the second question.",
        )) assertNull(reply, correction(reply, "why", now))
    }

    @Test fun `yes to anything else is just talk`() {
        assertNull(agreedOrder("yes", "Would you like me to explain that further?", now))
        assertNull(agreedOrder("yes", "It is raining.", now))
        assertNull(agreedOrder("no", "Shall I set an alarm for 7 am tomorrow?", now))
        assertNull(agreedOrder("yes but make it eight", "Shall I set an alarm for 7 am tomorrow?", now))
        assertNull(agreedOrder("yes", null, now))
    }

    @Test fun `a claimed new face is put right`() {
        for (reply in listOf(
            "I have changed into the face of Abraham Lincoln.", "I've transformed into Abraham Lincoln! Ask me anything.", "I’ve taken on the appearance of Abraham Lincoln.", "Done. I now look just like Abraham Lincoln.", "I am now Abraham Lincoln.",
            "My face has changed to that of Lincoln.", "I have changed my dots to purple.",
        )) assertTrue(reply, lookCorrection(reply)!!.startsWith("I got ahead of myself"))
        for (reply in listOf(
            "Lincoln changed into a black coat.", "I have turned to the second question.", "I am now ready to help.", "The face of Lincoln is on the penny.", "I have looked into it.", "He now looks like his father.", "I've changed the topic to maths.", "I have changed to French.",
        )) assertNull(reply, lookCorrection(reply))
    }

    @Test fun undoesWhatWasKept() {
        assertEquals("forget that", undoing("Undo that.", "Remember that my sister is called Kavya"))
        assertEquals("delete my last note", undoing("No, take that back", "Note this: buy milk"))
        assertNull(undoing("Undo that", "Set an alarm for seven"))
        assertNull(undoing("Forget it", "Remember that my sister is called Kavya"))
        assertNull(undoing("Undo that", null))
        for (said in listOf("How do I undo a commit?", "Undo the third dot", "I take that back seat", "Put it back on the table", "Take it back to the shop")) assertNull(undoing(said, "Remember that I like tea"))
    }
}
