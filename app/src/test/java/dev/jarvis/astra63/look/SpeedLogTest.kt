package dev.jarvis.astra63.look

import dev.jarvis.astra63.core.Frames
import dev.jarvis.astra63.core.Hindrances
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.speed.SpeedLog
import dev.jarvis.astra63.speed.SpeedResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeedLogTest {
    @get:Rule val folder = TemporaryFolder()
    private val seen = listOf(Stretch("Home", Frames(60.0, 3.0, 20.0, 0.0), false, null, null, 0.4, 0.2))
    private val result = SpeedResult(seen, Hindrances(saving = true), listOf("A phone."))

    @Test fun keepsAResult() {
        val log = SpeedLog(folder.newFile())
        assertNull(log.read())
        log.write(result, null)
        val kept = log.read()!!
        assertEquals(seen, kept.seen)
        assertEquals(result.hindrances, kept.hindrances)
        assertEquals(listOf("A phone."), kept.facts)
    }

    @Test fun saysWhereItFellOver() {
        val log = SpeedLog(folder.newFile())
        log.write(result, "Memories")
        assertEquals(listOf("Saraswati closed or was stopped while testing Memories.", "A phone."), log.read()!!.facts)
    }

    @Test fun nothingWasEverTested() = assertNull(SpeedLog(folder.root.resolve("none")).read())
}
