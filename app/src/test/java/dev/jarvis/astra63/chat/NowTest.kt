package dev.jarvis.astra63.chat

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Trial
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.chat.Progress
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Persona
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
        fun mood(state: ChatState, fresh: Boolean = true) = state.now(fresh).mood
        assertEquals(Mood.Listening, mood(ready))
        assertEquals(Mood.Muted, mood(ready.copy(microphone = false, listening = false)))
        assertEquals(Mood.Idle, mood(ready.copy(canHear = false, microphone = false, listening = false)))
        assertEquals(Mood.Loading, mood(ready.copy(brain = BrainState.Loading(GemmaE2B))))
        assertEquals(Mood.Thinking, mood(asked))
        assertEquals(Mood.Searching, mood(asked.copy(searching = true)))
        assertEquals("Looking it up…", asked.copy(searching = true).now(true).words)
        assertEquals("Still thinking while the voice is silent", Mood.Thinking, mood(asked.copy(partial = "Because", spoken = 0)))
        assertEquals(Mood.Speaking, mood(asked.copy(partial = "Because", spoken = 7)))
        assertEquals("It carries on after the last word is written", Mood.Speaking, mood(ended(Outcome.Answered("Because."), busy = true)))
        assertEquals(Mood.Acting, mood(ended(Outcome.Succeeded("The torch is on."))))
        assertEquals(Mood.Error, mood(ended(Outcome.Failed("I couldn’t."))))
        assertEquals(Mood.Error, mood(ready.copy(brain = BrainState.Failed(GemmaE2B, "It didn’t start."))))
        assertEquals(Mood.Ringing, mood(asked.copy(ringing = listOf(Alert(1, AlertKind.Timer, 0)))))
        assertEquals("It goes back to listening", Mood.Listening, mood(ended(Outcome.Failed("I couldn’t.")), fresh = false))
        assertEquals("A question of its own is not a mistake", Mood.Listening, mood(ended(Outcome.NeedsClarification("For how long?"))))
    }

    private val argued = "Plato: Tea is calm.\n\nBrahma: Coffee is awake.\n\nIris: Both are hot."
    private val company = listOf("Plato", "Brahma", "Iris")
    private val turns = company.map { Progress.Speaks(it, argued.indexOf("$it: ") + it.length + 2, company) }

    @Test fun inADebateOnlyTheOneWhoSpeaksIsRead() {
        fun at(spoken: Int?, partial: String = argued) = asked.copy(partial = partial, spoken = spoken, turns = turns.filter { it.at <= partial.length })
        with(at(0, "Plato: ")) {
            assertEquals("Plato", turn?.who)
            assertEquals(Mood.Thinking, now(false).mood)
            assertEquals(company, this.company)
        }
        with(at(7 + 6).now(false)) {
            assertEquals(Mood.Speaking, mood)
            assertEquals("Plato", caption)
            assertEquals("Tea is calm.", words)
            assertEquals(6, spoken)
        }
        assertEquals("He stays until the voice has come to the next one", "Plato", at(19).turn?.who)
        with(at(turns[1].at).now(false)) {
            assertEquals("Brahma", caption)
            assertEquals("Nothing of what comes is given away", "", words)
            assertEquals(Mood.Thinking, mood)
        }
        assertEquals("Coffee is awake.", at(turns[1].at + 3).turn?.words)
        assertEquals("Iris", at(argued.length).turn?.who)
        with(at(null).now(false)) {
            assertEquals("Without a voice all of it can be read", argued, words)
            assertEquals("Why?", caption)
        }
    }

    @Test fun theOneOnTheScreenIsHimselfAgainAfterADebate() {
        val speaking = ended(Outcome.Answered(argued), busy = true).copy(turns = turns, spoken = turns[2].at + 4)
        assertEquals("The voice goes on after the last word is written", "Iris", speaking.now(true).caption)
        assertEquals("Both are hot.", speaking.now(true).words)
        val done = speaking.copy(busy = false, spoken = null)
        assertNull(done.turn)
        assertEquals("All three stay for as long as it can be read", company, done.company)
        assertEquals(argued, done.now(true).words)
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
        for (who in Persona.entries) assertEquals("Hello, I’m ${who.name}.", ChatState(visible = true).now(false, who).words)
        assertEquals("Plato couldn’t speak that.", ready.copy(notice = "Jarvis couldn’t speak that.").now(false, Persona.Plato).more)
        assertEquals("Open Settings, Apps, Jarvis.", ready.copy(notice = "Open Settings, Apps, Jarvis.").now(false, Persona.Plato).more)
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

    @Test fun whoCalledHimIsHeardWhereverJarvisIs() {
        val away = ready.copy(visible = false, microphone = false, listening = false, speaks = false)
        assertFalse(away.mayListen)
        assertTrue(away.mayBeCalled)
        assertFalse(away.aloud)
        val called = away.copy(called = true)
        assertTrue(called.mayListen)
        assertFalse("Only one of them has the microphone", called.mayBeCalled)
        assertTrue("Nobody could read it", called.aloud)
        assertFalse("On the screen the owner's choice counts", called.copy(visible = true).aloud)
        assertTrue(called.copy(busy = true, spoken = 3).mayOverhear)
        assertFalse("An alarm would be taken for the owner", called.copy(ringing = listOf(Alert(1, AlertKind.Alarm, 0))).mayListen)
        assertFalse(away.copy(busy = true).mayBeCalled)
        assertFalse("He listens anyway", ready.mayBeCalled)
        assertFalse(away.copy(chosen = null).mayBeCalled)
    }

    @Test fun saysHowToCallHim() {
        val waits = ready.copy(microphone = false, listening = false, awaitsCall = true)
        assertEquals("Say “Hey Plato”", waits.now(false, Persona.Plato).standing)
        assertEquals(Mood.Idle, waits.now(false).mood)
        assertEquals("Ready when you are.", waits.now(false).words)
        assertEquals(Main.Talk, waits.now(false).main)
        val called = waits.copy(awaitsCall = false, called = true, listening = true)
        assertEquals("Listening", called.now(false).standing)
        assertEquals("One tap ends it", Main.Mute, called.now(false).main)
        assertEquals("Talk or tap to interrupt", called.copy(request = "Why?", busy = true, listening = false, partial = "Because", spoken = 3).now(false).standing)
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

    @Test fun findsTheFastestSetupInFrontOfTheOwner() {
        val apart = Trial(drawsOnChip = false, thinksOnChip = true, pictures = 57.6, late = 0.01, words = 9.4)
        val both = Trial(drawsOnChip = true, thinksOnChip = true, pictures = 23.0, late = 0.3, words = 8.1)
        val trying = ready.copy(tuning = Tuning(WorksOn.Processor, WorksOn.Chip, step = 1, steps = 3, tried = listOf(both)))
        assertTrue(trying.tries)
        assertFalse("Talk would be in the way", trying.mayListen)
        with(trying.now(false)) {
            assertEquals(Main.Stop, main)
            assertEquals(Mood.Thinking, mood)
            assertEquals("Trying the processor for me and the graphics chip for thinking…", words)
            assertEquals("Finding your fastest setup, 2 of 3", caption)
        }
        assertEquals("Loading my language model…", trying.copy(tuning = trying.tuning?.copy(loading = true)).now(false).words)
        with(ready.copy(tuning = Tuning(tried = listOf(both, apart), best = apart)).now(false)) {
            assertEquals("The processor is best for me, and the graphics chip for thinking.", words)
            assertEquals(
                "Processor for me, graphics chip for thinking: 58 pictures a second and 9 words a second.\nGraphics chip for both: 23 pictures a second and 8 words a second.", more,
            )
            assertEquals(Step.GotIt, step)
            assertEquals(Main.Mute, main)
        }
        val calm = apart.copy(pictures = 30.0, words = 12.4, waits = 1.23, eased = true)
        with(ready.copy(tuning = Tuning(tried = listOf(calm), best = calm)).now(false)) {
            assertEquals("I think fastest when I move half as often, so I’ll do that while I think.", words)
            assertEquals("Processor for me at half the pace, graphics chip for thinking: 30 pictures a second and 12 words a second, the first after 1.2 s.", more)
        }
        assertEquals("Nothing has changed. Keep this screen open while I try, and then start again.", ready.copy(tuning = Tuning()).now(false).more)
        assertEquals("I’m smoothest on the graphics chip.", ready.copy(tuning = Tuning(best = both.copy(words = null))).now(false).words)
    }

    @Test fun keepsWhatWonTheSearch() {
        fun kept(drawsOnChip: Boolean, thinksOnChip: Boolean, words: Double?) = Trial(drawsOnChip, thinksOnChip, 58.0, 0.0, words).let { it.draws to it.thinks }
        assertEquals("The chip still draws while nobody thinks", WorksOn.Automatic to WorksOn.Chip, kept(drawsOnChip = false, thinksOnChip = true, words = 9.0))
        assertEquals(WorksOn.Chip to WorksOn.Chip, kept(drawsOnChip = true, thinksOnChip = true, words = 9.0))
        assertEquals(WorksOn.Automatic to WorksOn.Processor, kept(drawsOnChip = true, thinksOnChip = false, words = 9.0))
        assertEquals(WorksOn.Processor, kept(drawsOnChip = false, thinksOnChip = true, words = null).first)
        assertEquals(WorksOn.Automatic, kept(drawsOnChip = true, thinksOnChip = true, words = null).first)
    }
}
