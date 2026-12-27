package dev.jarvis.astra63.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoresTest {
    @Test fun theVoiceGetsThreeStrongCores() {
        // Four small cores, three big ones and one that is bigger still, as in a Snapdragon 7s Gen 4.
        val cores = checkNotNull(shareCores(listOf(300, 300, 300, 300, 900, 900, 900, 1024)))
        assertEquals(0b10110000L, cores.voice)
        assertEquals(0b01001111L, cores.others)
        assertEquals(0b11111111L, cores.all)
    }

    @Test fun nothingIsSharedOutWithoutAStrongCoreToSpare() {
        assertNull(shareCores(listOf(300, 300, 300, 300, 300, 300, 1024, 1024)))
        assertNull(shareCores(listOf(500, 500, 500)))
        assertNull(shareCores(emptyList()))
        assertNull(shareCores(List(8) { 0 }))
    }

    @Test fun equalCoresAreSharedOutToo() = assertEquals(0b0111L, checkNotNull(shareCores(List(8) { 1024 })).voice)
}
