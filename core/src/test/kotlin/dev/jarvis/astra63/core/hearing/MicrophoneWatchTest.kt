package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.PartFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MicrophoneWatchTest {
    private val watch = MicrophoneWatch(openedAtMs = 1_000)

    private fun assertFails(message: String, action: () -> Unit) =
        assertEquals(message, assertThrows(PartFailure::class.java) { action() }.message)

    @Test
    fun aReadErrorFailsAtOnce() = assertFails(MicrophoneWatch.STOPPED) { watch.onRead(-3, false, 1_000) }

    @Test
    fun emptyReadsFailOnlyAfterTwoSeconds() {
        watch.onRead(160, true, 1_500)
        watch.onRead(0, false, 3_499)
        watch.onRead(160, true, 3_499)
        watch.onRead(0, false, 5_498)
        assertFails(MicrophoneWatch.STOPPED) { watch.onRead(0, false, 5_499) }
    }

    @Test
    fun aMicrophoneThatNeverStartsFails() = assertFails(MicrophoneWatch.STOPPED) { watch.onRead(0, false, 3_000) }

    @Test
    fun pureZerosFromTheStartMeanAccessIsOff() {
        watch.onRead(160, false, 3_999)
        assertFails(MicrophoneWatch.NOTHING) { watch.onRead(160, false, 4_000) }
    }

    @Test
    fun zerosAfterRealSoundAreAQuietRoom() {
        watch.onRead(160, true, 1_100)
        for (second in 2..600) watch.onRead(160, false, second * 1_000L)
    }

    @Test
    fun anotherAppMustHoldTheMicrophoneForASecond() {
        watch.onBlocked(true, 2_000)
        watch.onBlocked(true, 2_999)
        watch.onBlocked(false, 3_000)
        watch.onBlocked(true, 3_500)
        assertFails(MicrophoneWatch.BUSY) { watch.onBlocked(true, 4_500) }
    }
}
