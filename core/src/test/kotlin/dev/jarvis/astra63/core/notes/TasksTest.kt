package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class TasksTest {
    /** A Saturday. */
    private val now = ZonedDateTime.parse("2026-12-26T14:00:00+00:00[Europe/London]")
    private val today = now.toLocalDate()
    private fun note(text: String) = Note("1", text, 0, 0)
    private fun one(text: String) = tasksIn(note(text)).single()

    @Test fun readsBoxes() {
        val tasks = tasksIn(note("# Garden\n- [ ] Water the **plants** 🔁 every 2 weeks 📅 2027-01-03 09:30\n  - [/] Dig\n* [x] Mow ✅ 2026-12-01\n- [ ] \n```\n- [ ] code\n```"))
        assertEquals(listOf("Water the plants", "Dig", "Mow"), tasks.map { it.words })
        assertEquals(listOf(TaskState.TO_DO, TaskState.DOING, TaskState.DONE), tasks.map { it.state })
        assertEquals(Due(LocalDate.of(2027, 1, 3), LocalTime.of(9, 30)), tasks[0].due)
        assertEquals(Repeat(2, Repeat.Unit.WEEK), tasks[0].repeat)
        assertEquals(listOf(1, 2, 3), tasks.map { it.line })
        assertNull(one("- [ ] Odd 📅 2027-13-41").due)
    }

    @Test fun understandsPlainWords() {
        fun line(words: String) = taskLine(words, now)
        assertEquals("- [ ] Call Mum 📅 2026-12-27 17:00", line("call Mum tomorrow at 5"))
        assertEquals("- [ ] Send the essay 📅 2027-01-01", line("send the essay by Friday"))
        assertEquals("- [ ] Pay rent 🔁 every month 📅 2027-01-03", line("pay rent every month on 3 January"))
        assertEquals("- [ ] Bins out 🔁 every Tuesday 📅 2026-12-29", line("bins out every Tuesday"))
        assertEquals("- [ ] Renew passport 📅 2027-03-05", line("renew passport, due 5 March 2027"))
        assertEquals("- [ ] Buy 2 eggs", line("buy 2 eggs"))
        assertEquals("- [ ] Read chapter 5", line("read chapter 5"))
        assertEquals("- [ ] Reply to the email from yesterday", line("reply to the email from yesterday"))
        assertEquals("- [ ] Ask Tom about Friday", line("ask Tom about Friday"))
    }

    @Test fun pinsOnlyWhatIsNew() {
        val before = "- [ ] Old tomorrow"
        assertEquals("- [ ] Old tomorrow\n- [ ] New 📅 2026-12-27\n- [x] Gone tomorrow\nPlain tomorrow", pinTasks("$before\n- [ ] New tomorrow\n- [x] Gone tomorrow\nPlain tomorrow", before, now))
    }

    @Test fun ticksAndRepeats() {
        assertEquals("a\n- [x] B ✅ 2026-12-26", withState("a\n- [ ] B", one("- [ ] B"), TaskState.DONE, today))
        val weekly = "- [ ] Bins 🔁 every Tuesday 📅 2026-12-15 07:00"
        assertEquals("- [ ] Bins 🔁 every Tuesday 📅 2026-12-29 07:00\n- [x] Bins 🔁 every Tuesday 📅 2026-12-15 07:00 ✅ 2026-12-26", withState(weekly, one(weekly), TaskState.DONE, today))
        assertEquals("- [ ] B", withState("- [x] B ✅ 2026-12-26", one("- [x] B ✅ 2026-12-26"), TaskState.TO_DO, today))
        assertEquals("- [/] B", withState("- [ ] B", one("- [ ] B"), TaskState.DOING, today))
        assertNull(withState("- [ ] C", one("- [ ] B"), TaskState.DONE, today))
    }

    @Test fun changesDayAndWords() {
        val task = one("- [ ] B 📅 2026-12-15")
        assertEquals("- [ ] B 📅 2027-01-01 08:05", withDue("- [ ] B 📅 2026-12-15", task, Due(LocalDate.of(2027, 1, 1), LocalTime.of(8, 5))))
        assertEquals("- [ ] B", withDue("- [ ] B 📅 2026-12-15", task, null))
        assertEquals("- [ ] Bee 📅 2026-12-15", withWords("- [ ] B 📅 2026-12-15", task, "Bee"))
        assertEquals("x", withWords("x\n- [ ] B 📅 2026-12-15", task, " "))
    }

    @Test fun saysAndReads() {
        assertEquals("tomorrow, 5 pm", Due(today.plusDays(1), LocalTime.of(17, 0)).said(today))
        assertEquals("today", Due(today).said(today))
        assertEquals("Water, every week, due Sun 3 Jan 2027", readableTask("Water 🔁 every week 📅 2027-01-03"))
        assertEquals(Due(LocalDate.of(2027, 1, 1)), dueFrom("next Friday", now).also { check(it?.day?.dayOfWeek == DayOfWeek.FRIDAY) }?.copy(day = LocalDate.of(2027, 1, 1)))
    }

    @Test fun movesLinesWithWhatIsUnderThem() {
        fun move(text: String, to: Move): String { val at = text.indexOf('|'); return Draft(text.replace("|", ""), at).moved(to).let { it.text.substring(0, it.start) + "|" + it.text.substring(it.start) } }
        assertEquals("- a\n  - b|\n    - c\n- d", move("- a\n- b|\n  - c\n- d", Move.In))
        assertEquals("- a|\n- b", move("- a|\n- b", Move.In))
        assertEquals("- a\n  - c\n- b|\n- d", move("- a\n  - b|\n  - c\n- d", Move.Out))
        assertEquals("- b|\n  - c\n- a\n  - x\n- d", move("- a\n  - x\n- b|\n  - c\n- d", Move.Up))
        assertEquals("- d\n- b|\n  - c", move("- b|\n  - c\n- d", Move.Down))
        assertEquals("text|\n- d", move("text|\n- d", Move.Down))
    }

    @Test fun folds() {
        assertEquals(mapOf(0 to 4, 1 to 2, 2 to 1), shapesOf("# H\n- a\n  - b\n    - c\n- d\n# I").foldable())
    }
}
