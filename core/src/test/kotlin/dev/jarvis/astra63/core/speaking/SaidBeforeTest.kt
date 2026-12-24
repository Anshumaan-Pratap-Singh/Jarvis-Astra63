package dev.jarvis.astra63.core.speaking

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SaidBeforeTest {
    @get:Rule val folder = TemporaryFolder()
    private val name = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE, 256)

    @Test fun knowsNothingAtFirst() {
        val before = SaidBefore(File(folder.root, "voice"), "1")
        assertEquals(0f, before.pace)
        assertNull(before.sound("hi ब्रम्हा"))
    }

    @Test fun remembersPaceAndNamesTheNextTime() {
        SaidBefore(folder.root, "1").run {
            pace = 2.5f
            keep("hi ब्रम्हा", name)
        }
        val again = SaidBefore(folder.root, "1")
        assertEquals(2.5f, again.pace)
        assertArrayEquals(name, again.sound("hi ब्रम्हा"))
        assertNull(again.sound("hi शिव"))
    }

    @Test fun anotherVersionStartsAfresh() {
        SaidBefore(folder.root, "1").run {
            pace = 2.5f
            keep("Iris", name)
        }
        val next = SaidBefore(folder.root, "2")
        assertEquals(0f, next.pace)
        assertNull(next.sound("Iris"))
        assertEquals(emptyList<File>(), folder.root.listFiles().orEmpty().toList())
    }

    @Test fun onlyWritesPaceWhenItReallyChanged() {
        val before = SaidBefore(folder.root, "1")
        before.pace = 2f
        before.pace = 2.1f
        assertEquals(2f, before.pace)
        before.pace = 3f
        assertEquals(3f, SaidBefore(folder.root, "1").pace)
    }

    @Test fun ignoresWhatIsBroken() {
        SaidBefore(folder.root, "1").run {
            pace = 2f
            keep("Iris", name)
        }
        folder.root.walk().filter { it.isFile }.forEach { it.writeBytes(byteArrayOf(7)) }
        val again = SaidBefore(folder.root, "1")
        assertEquals(0f, again.pace)
        assertNull(again.sound("Iris"))
    }

    @Test fun doesWithoutAFolder() {
        val file = folder.newFile("taken")
        val before = SaidBefore(file, "1")
        before.pace = 2f
        before.keep("Iris", name)
        assertEquals(2f, before.pace)
        assertNull(before.sound("Iris"))
    }
}
