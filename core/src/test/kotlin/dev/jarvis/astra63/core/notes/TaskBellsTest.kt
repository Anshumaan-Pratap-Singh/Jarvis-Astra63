package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.core.actions.FakeClock
import dev.jarvis.astra63.core.actions.FakeScheduler
import dev.jarvis.astra63.core.actions.FakeStorage
import java.time.Duration
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TaskBellsTest {
    @get:Rule val folder = TemporaryFolder()
    private val clock = FakeClock("2026-12-26T14:00")
    private val scheduler = FakeScheduler()
    private val book by lazy { AlertBook(FakeStorage(folder.root).files(), scheduler, clock) }
    private val file by lazy { folder.root.resolve("bells") }
    private fun bell(key: String, at: String) = Bell(key, LocalDateTime.parse(at), "About $key")
    private fun sync(vararg bells: Bell) = TaskBells(file).sync(bells.toList(), book, clock.now().local)
    private fun waiting() = book.waiting().map { it.label }

    @Test fun setsAndTakesAway() {
        sync(bell("past", "2026-12-26T09:00"), bell("a", "2026-12-27T09:00"), bell("b", "2026-12-28T09:00"))
        assertEquals(listOf("About a", "About b"), waiting())
        sync(bell("a", "2026-12-27T09:00"), bell("b", "2026-12-28T09:00"))
        assertEquals(2, waiting().size)
        sync(bell("b", "2026-12-28T09:00"))
        assertEquals(listOf("About b"), waiting())
        assertFalse("About" in file.readText())
    }

    @Test fun oneThatTheOwnerCancelledStaysAway() {
        sync(bell("a", "2026-12-27T09:00"))
        book.cancel(book.waiting().map { it.id })
        sync(bell("a", "2026-12-27T09:00"))
        assertEquals(emptyList<String>(), waiting())
    }

    @Test fun triesAgainWhenAndroidRefused() {
        scheduler.refuses = true
        sync(bell("a", "2026-12-27T09:00"))
        scheduler.refuses = false
        sync(bell("a", "2026-12-27T09:00"))
        assertEquals(listOf("About a"), waiting())
    }

    @Test fun snoozedOneRingsAgainUntilTheTaskIsDone() {
        sync(bell("a", "2026-12-26T15:00"))
        clock.pass(Duration.ofHours(1))
        book.fire(book.waiting().single().id)
        book.snooze()
        sync(bell("a", "2026-12-26T15:00"))
        assertEquals(listOf("About a"), waiting())
        sync()
        assertEquals(emptyList<String>(), waiting())
    }

    @Test fun setsOnlyTheNearest() {
        val many = (0 until 60).map { Bell("$it", LocalDateTime.parse("2026-12-27T09:00").plusDays(it.toLong()), "$it") }
        TaskBells(file).sync(many, book, clock.now().local)
        assertEquals(40, waiting().size)
        clock.pass(Duration.ofDays(3))
        book.waiting().filter { it.dueMs < clock.wallMs }.forEach { book.fire(it.id) }
        book.stop()
        TaskBells(file).sync(many, book, clock.now().local)
        assertEquals(40, waiting().size)
    }
}
