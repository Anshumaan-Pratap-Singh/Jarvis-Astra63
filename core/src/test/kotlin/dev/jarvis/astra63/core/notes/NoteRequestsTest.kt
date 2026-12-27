package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.memory.noteHoldsSecret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteRequestsTest {
    @Test fun understandsNoteRequests() {
        val expected = mapOf(
            "Note this: a set is a collection" to NoteCommand.Save("A set is a collection"),
            "Saraswati, note this. The empty set is a subset of every set." to NoteCommand.Save("The empty set is a subset of every set."),
            "Can you note this down please, continuity is about small changes" to NoteCommand.Save("Continuity is about small changes"),
            "note this: x = 3\nand y = 4" to NoteCommand.Save("x = 3\nand y = 4"),
            "Note this: -5 < x" to NoteCommand.Save("-5 < x"),
            "New note: ring the bank" to NoteCommand.Save("Ring the bank"),
            "Add a note saying that limits are unique" to NoteCommand.Save("Limits are unique"),
            "Save this as a note: every bounded sequence has a convergent subsequence" to NoteCommand.Save("Every bounded sequence has a convergent subsequence"),
            "Make a note: buy graph paper" to NoteCommand.Save("Buy graph paper"),
            "Note this" to NoteCommand.SaveLast,
            "Hey Saraswati, please note this down" to NoteCommand.SaveLast,
            "Can you note that down?" to NoteCommand.SaveLast,
            "Make a note of that." to NoteCommand.SaveLast,
            "Save that as a note" to NoteCommand.SaveLast,
            "Note your answer" to NoteCommand.SaveReply,
            "Save your last reply as a note" to NoteCommand.SaveReply,
            "Note down what you just said" to NoteCommand.SaveReply,
            "New note" to NoteCommand.SaveNext,
            "Add a note about sets" to NoteCommand.SaveNext,
            "Find my notes about Bayes" to NoteCommand.Find("Bayes"),
            "What did I note about series?" to NoteCommand.Find("series"),
            "Do I have any notes on induction?" to NoteCommand.Find("induction"),
            "Open my power set note" to NoteCommand.Find("power set"),
            "Show me the notes of C major" to NoteCommand.Find("C major", mine = false),
            "Show my notes" to NoteCommand.Latest,
            "How many notes do I have?" to NoteCommand.Latest,
            "What's linked to my note about limits?" to NoteCommand.LinksOf("limits"),
            "Which notes are linked to Bayes’ theorem?" to NoteCommand.LinksOf("Bayes' theorem"),
            "Link it to my note about series" to NoteCommand.Link(null, "series"),
            "Link my note about limits to my note about series" to NoteCommand.Link("limits", "series"),
            "Link my power set note with my countable sets note" to NoteCommand.Link("power set", "countable sets"),
            "Unlink my note about limits from series" to NoteCommand.Unlink("limits", "series"),
            "Remove the link between limits and series" to NoteCommand.Unlink("limits", "series"),
            "Delete that note" to NoteCommand.Delete(null),
            "Delete my last note" to NoteCommand.Delete(null),
            "Forget my note about series" to NoteCommand.Delete("series"),
            "Delete all my notes" to NoteCommand.DeleteAll,
        )
        for ((said, command) in expected) {
            assertEquals(said, command, noteCommand(said))
            assertNull("$said is not for memory", memoryCommand(said))
        }
    }

    @Test fun leavesOtherRequestsAlone() {
        for (said in listOf(
            "Take note of the bins", "What is a note?", "What is linked to lung cancer?", "Set a timer for five minutes", "Remember this",
            "Note that the bins go out on Thursday", "Make a note that my sister is called Priya", "Don't note this", "Play the first note",
            "What notes are in a C major chord?", "Write a note to my landlord about the boiler", "Take it down a notch", "Is this worth noting?",
            "Add milk to my shopping list", "How do I take better notes?", "Delete my alarm", "Connect to the wifi", "Yes", "Write this in French",
        )) assertNull(said, noteCommand(said))
    }

    @Test fun mathematicsIsNoSecret() {
        for (text in listOf("P(A|B)=P(A∩B)/P(B)", "A span is every linear combination of the vectors", "E[X+Y]=E[X]+E[Y]", "x_1^2+x_2^2=r^2", "f(x)=3x^2+2x+1")) {
            assertFalse(text, noteHoldsSecret(text))
        }
        for (text in listOf("My PIN is 4821", "The card is 4929 1234 5678 9012", "Tr0ub4dor&3", "The safe combination is 12 45 9", "password: f(x)=3")) {
            assertTrue(text, noteHoldsSecret(text))
        }
    }

    @Test fun longNotesGetAShortName() {
        assertEquals("Bayes’ theorem turns odds around", brief("Bayes’ theorem turns odds around. The starting odds matter as much as the evidence does.", 60).replace('\'', '’'))
        assertTrue(brief("word ".repeat(100), 60).length <= 61)
    }
}
