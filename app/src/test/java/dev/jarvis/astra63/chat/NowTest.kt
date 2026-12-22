package dev.jarvis.astra63.chat

import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.look.LineMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowTest {
    private val ready = ChatState(
        installed = listOf(GemmaE2B), chosen = GemmaE2B, brain = BrainState.Ready(GemmaE2B, "GPU"),
        canHear = true, microphone = true, listening = true, visible = true,
    )
    private val asked = ready.copy(request = "Why?", busy = true, listening = false)

    private fun ended(outcome: Outcome, busy: Boolean = false) =
        ready.copy(entries = listOf(ChatEntry(1, "Why?", outcome.text, null, 0)), outcome = outcome, busy = busy, listening = !busy)

    @Test fun oneShapeForEachThingItDoes() {
        fun line(state: ChatState, fresh: Boolean = true) = state.now(fresh).line
        assertEquals(LineMode.Listening, line(ready))
        assertEquals(LineMode.Muted, line(ready.copy(microphone = false, listening = false)))
        assertEquals(LineMode.Idle, line(ready.copy(canHear = false, microphone = false, listening = false)))
        assertEquals(LineMode.Loading, line(ready.copy(brain = BrainState.Loading(GemmaE2B))))
        assertEquals(LineMode.Thinking, line(asked))
        assertEquals("Still thinking while the voice is silent", LineMode.Thinking, line(asked.copy(partial = "Because", spoken = 0)))
        assertEquals(LineMode.Speaking, line(asked.copy(partial = "Because", spoken = 7)))
        assertEquals("It carries on after the last word is written", LineMode.Speaking, line(ended(Outcome.Answered("Because."), busy = true)))
        assertEquals(LineMode.Acting, line(ended(Outcome.Succeeded("The torch is on."))))
        assertEquals(LineMode.Error, line(ended(Outcome.Failed("I couldn’t."))))
        assertEquals(LineMode.Error, line(ready.copy(brain = BrainState.Failed(GemmaE2B, "It didn’t start."))))
        assertEquals(LineMode.Ringing, line(asked.copy(ringing = listOf(Alert(1, AlertKind.Timer, 0)))))
        assertEquals("It goes back to listening", LineMode.Listening, line(ended(Outcome.Failed("I couldn’t.")), fresh = false))
        assertEquals("A question of its own is not a mistake", LineMode.Listening, line(ended(Outcome.NeedsClarification("For how long?"))))
    }

    @Test fun oneButtonForEachMoment() {
        assertEquals(Main.Mute, ready.now(false).main)
        assertEquals(Main.Talk, ready.copy(microphone = false).now(false).main)
        assertEquals(Main.Talk, ready.copy(canHear = false).now(false).main)
        assertEquals(Main.Stop, asked.now(false).main)
        assertEquals(Main.StopAlert, asked.copy(ringing = listOf(Alert(1, AlertKind.Alarm, 0))).now(false).main)
        assertEquals(Main.Begin, ChatState(visible = true).now(false).main)
    }

    @Test fun saysHelloOnlyOnceItKnowsThereIsNoModel() {
        assertEquals("Hello, I’m Jarvis.", ChatState(visible = true).now(false).words)
        assertFalse("Hello" in ChatState().now(false).words)
    }

    @Test fun anOpenMicrophoneIsAlwaysMentioned() {
        val states = listOf(
            ready, ready.copy(heard = "What is"), ended(Outcome.Answered("Because.")), ready.copy(brain = BrainState.Loading(GemmaE2B)),
            ready.copy(missed = "You missed this: a timer."), ready.copy(brain = BrainState.Failed(GemmaE2B, "It didn’t start.")),
            ended(Outcome.Answered("Because.")).copy(brain = BrainState.Loading(GemmaE2B)),
        )
        for (state in states) for (fresh in listOf(true, false)) {
            val now = state.now(fresh)
            assertTrue("$now", "${now.caption} ${now.status}".contains("Listening"))
        }
    }

    @Test fun mostUrgentFirst() {
        val everything = asked.copy(missed = "You missed this: a timer.", ringing = listOf(Alert(1, AlertKind.Reminder, 0, label = "Take the bins out")))
        assertEquals("Take the bins out", everything.now(false).words)
        assertEquals("Reminder", everything.now(false).caption)
        assertEquals("Thinking…", everything.copy(ringing = emptyList()).now(false).words)
        assertEquals(Step.GotIt, everything.copy(ringing = emptyList(), busy = false, request = null).now(false).step)
    }

    @Test fun namesEveryAlertThatRings() {
        fun said(vararg alerts: Alert) = ready.copy(ringing = alerts.toList()).now(false).let { it.caption to it.words }
        assertEquals("" to "Time’s up", said(Alert(1, AlertKind.Timer, 0)))
        assertEquals("Ringing now" to "Time’s up\nLeave", said(Alert(1, AlertKind.Timer, 0), Alert(2, AlertKind.Alarm, 0, label = "Leave")))
        assertEquals("Reminder" to "Unlock your phone and open Jarvis to read it.", said(Alert(1, AlertKind.Reminder, 0, labelLocked = true)))
    }

    @Test fun aNewReplyLeavesNoTraceOfTheOldOne() {
        val now = asked.copy(entries = ended(Outcome.Failed("I couldn’t.")).entries).now(true)
        assertNull(now.entry)
        assertEquals("Why?", now.caption)
        assertFalse(now.done)
    }

    @Test fun lightsUpWholeWords() {
        val text = "About 384,000 kilometres, or thirty."
        assertEquals(0, wholeWord(text, 0))
        assertEquals("About", text.take(wholeWord(text, 1)))
        assertEquals("About", text.take(wholeWord(text, 5)))
        assertEquals("About ", text.take(wholeWord(text, 6)))
        assertEquals("About 384,000 kilometres, or", text.take(wholeWord(text, 27)))
        assertEquals(text, text.take(wholeWord(text, 99)))
    }
}
