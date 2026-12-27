package dev.jarvis.astra63.core.backup

import dev.jarvis.astra63.core.PartFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SealedTest {
    private val text = "{\"memories\": [\"Sam’s tea\"]}"

    @Test fun opensWithItsPassword() {
        val file = sealed(text, "correct horse")
        assertFalse("Sam" in file.decodeToString())
        assertEquals(text, unsealed(file, "correct horse"))
    }

    @Test fun plainWithoutAPassword() {
        assertEquals(text, sealed(text, "").decodeToString())
        // A password that isn't needed does no harm.
        assertEquals(text, unsealed(sealed(text, ""), "anything"))
    }

    @Test fun saysWhatIsWrong() {
        val file = sealed(text, "right")
        fun why(file: ByteArray, password: String) = assertThrows(PartFailure::class.java) { unsealed(file, password) }.message.orEmpty()
        assertTrue("has a password" in why(file, ""))
        assertTrue("doesn’t open" in why(file, "wrong"))
        assertTrue("doesn’t open" in why(file.also { it[it.size - 3] = (it[it.size - 3] + 1).toByte() }, "right"))
        assertTrue("damaged" in why(file.copyOf(30), "right"))
    }
}
