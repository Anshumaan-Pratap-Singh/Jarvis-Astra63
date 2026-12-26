package dev.jarvis.astra63.core.backup

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SnapshotsTest {
    @get:Rule val folder = TemporaryFolder()

    private var today = "2026-12-23"
    private val clock = object : Clock() {
        override fun instant(): Instant = Instant.parse("${today}T12:00:00Z")
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }
    private val place by lazy { File(folder.root, "snapshots") }
    private val snapshots by lazy { Snapshots(place, clock) }

    private val cake = Note("cake", "Lemon cake", 1, 1)
    private val scan = Note("scan", "A receipt", 2, 2, file = NoteFile.PICTURE)
    private val tea = Memory("tea", "I like tea", 3, 3)
    private val map = NoteMap(listOf(cake, scan, Note("tea", "I like tea", 3, 3, fact = true)), listOf("cake" to "tea", "cake" to "scan"), made = setOf("cake" to "scan"))

    @Test fun oneForEachMonthOfTheLastYear() {
        assertTrue(snapshots.due())
        snapshots.take(NoteMap(), emptyList())
        assertTrue("There was nothing to keep", snapshots.due())
        snapshots.take(map, listOf(tea))
        assertFalse(snapshots.due())
        assertEquals(listOf(Snapshot(clock.millis(), 2, 1)), snapshots.all())
        for (month in 1..12) {
            today = "2027-%02d-01".format(month)
            assertTrue(today, snapshots.due())
            snapshots.take(map, listOf(tea))
            assertFalse(today, snapshots.due())
        }
        assertEquals(12, snapshots.all().size)
        assertEquals("Newest first", clock.millis(), snapshots.all()[0].takenAtMs)
        assertEquals(NoteMap(listOf(cake, scan), map.links, made = map.made) to listOf(tea), Snapshots(place, clock).open(clock.millis()))
        assertNull("The first one made room", snapshots.open(Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()))
    }

    @Test fun showsHowANoteReadBefore() {
        for ((month, text) in listOf("01" to "Lemon cake", "02" to "Lemon cake", "03" to "Almond cake", "04" to "Plum cake")) {
            today = "2027-$month-02"
            snapshots.take(NoteMap(listOf(cake.copy(text = text))), emptyList())
        }
        assertEquals(listOf("Almond cake", "Lemon cake"), snapshots.earlier(cake.copy(text = "Plum cake")).map { it.text })
        assertEquals(emptyList<Earlier>(), snapshots.earlier(scan))
    }

    @Test fun whatIsForgottenIsForgottenHereToo() {
        snapshots.take(map, listOf(tea.copy(text = "I like green tea"), Memory("home", "I live in Leeds", 4, 4)))
        today = "2027-01-02"
        snapshots.take(map, listOf(tea, Memory("home", "I live in Leeds", 4, 4)))
        snapshots.forget(listOf("I like tea"))
        fun read() = place.listFiles().orEmpty().filter { it.isFile }.joinToString { GZIPInputStream(it.inputStream()).bufferedReader().readText() }
        assertFalse("Not with its older words either", "green" in read() || "like" in read())
        assertTrue("Leeds" in read() && "Lemon" in read())
        assertEquals(listOf("cake" to "scan"), snapshots.open(clock.millis())!!.first.links)
        snapshots.rememberOnly(setOf("other"))
        assertFalse("Leeds" in read())
        snapshots.forget(null)
        assertEquals(listOf(2, 2), snapshots.all().map { it.notes })
        snapshots.delete(null)
        assertFalse(place.exists())
    }

    @Test fun keepsThePictureOfADeletedNoteForAsLongAsASnapshotHasIt() {
        fun file(name: String) = File(folder.root, name).apply { writeText("picture") }
        snapshots.letGo("scan", file("scan.jpg"))
        assertEquals("No snapshot knows it", emptyList<File>(), snapshots.waiting())
        snapshots.take(map, listOf(tea))
        val gone = file("scan.jpg")
        snapshots.letGo("scan", gone)
        assertFalse(gone.exists())
        assertEquals(listOf("scan.jpg"), snapshots.waiting().map { it.name })
        for (month in 1..12) {
            today = "2027-%02d-01".format(month)
            snapshots.take(NoteMap(listOf(cake)), emptyList())
        }
        assertEquals("The last snapshot with it is gone", emptyList<File>(), snapshots.waiting())
    }

    @Test fun aDamagedSnapshotStopsNothing() {
        snapshots.take(map, listOf(tea))
        File(place, "5.json.gz").writeText("oops")
        assertEquals(1, snapshots.all().size)
        snapshots.forget(null)
        assertEquals(listOf(0), snapshots.all().map { it.memories })
    }
}
