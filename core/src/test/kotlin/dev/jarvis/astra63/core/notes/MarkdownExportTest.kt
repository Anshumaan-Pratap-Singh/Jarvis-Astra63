package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Topic
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownExportTest {
    private fun files(map: NoteMap, fileOf: (Note) -> KeptFile? = { null }): Map<String, String> {
        val out = ByteArrayOutputStream()
        map.writeMarkdown(out, ZoneOffset.UTC, fileOf = fileOf)
        val zip = ZipInputStream(ByteArrayInputStream(out.toByteArray()))
        return generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
    }

    @Test fun writesOneFileForEachWithItsLinks() {
        val day = 1_798_243_200_000L // 26 December 2026, midnight in UTC
        val map = NoteMap(
            listOf(
                Note("a", "# Rome: when?\nIn May #travel", day, day), Note("b", "Pack for [[rome: when?]], [[Rome: when?|the trip]] and [[Oslo]]", day, day + 3_600_000),
                Note("c", "My sister lives in Rome", day, day, fact = true), Note("d", "Lecture words [[x]]", day, day, title = "Rome: when?", file = NoteFile.PDF, from = "Claude \"Code\""),
                Note("e", "https://example.com/a?b=1\n\n## Hills\nSeven", day, day, title = "Hills", file = NoteFile.TEXT),
            ),
            listOf("a" to "b", "a" to "c"), topics = listOf(Topic("t", "Rome/Italy", "You plan Rome.", listOf("a", "b", "gone"))),
        )
        val files = files(map) { if (it.id == "d") KeptFile("pdf") { out -> out.write("PDF".toByteArray()) } else null }
        assertEquals(
            setOf("Notes/Rome when.md", "Notes/Pack for rome when, the trip and Oslo.md", "Memories/My sister lives in Rome.md", "Notes/Rome when 2.md", "Files/Rome when 2.pdf", "Web pages/Hills.md", "Topics/Rome Italy.md"), files.keys,
        )
        assertEquals(
            "---\ncreated: 2026-12-26T00:00:00\nupdated: 2026-12-26T00:00:00\ntags: [travel]\n---\n\n# Rome: when?\nIn May #travel\n\n## Linked\n\n" +
                "- [[Pack for rome when, the trip and Oslo]]\n- [[My sister lives in Rome]]\n\nTopic: [[Rome Italy]]\n",
            files["Notes/Rome when.md"],
        )
        val pack = files.getValue("Notes/Pack for rome when, the trip and Oslo.md")
        assertTrue(pack, "Pack for [[Rome when|rome: when?]], [[Rome when|the trip]] and [[Oslo]]\n\nTopic" in pack)
        assertFalse("Linked in its words already", "## Linked" in pack)
        assertTrue(files.getValue("Notes/Rome when 2.md").let { "![[Files/Rome when 2.pdf]]" in it && "added by: \"Claude \\\"Code\\\"\"" in it && "words [[x]]" in it })
        assertEquals("PDF", files["Files/Rome when 2.pdf"])
        assertTrue(files.getValue("Web pages/Hills.md").let { "source: \"https://example.com/a?b=1\"" in it && it.endsWith("---\n\n## Hills\nSeven\n") })
        assertEquals("# Rome/Italy\n\n> You plan Rome.\n\n- [[Rome when]]\n- [[Pack for rome when, the trip and Oslo]]\n", files["Topics/Rome Italy.md"])
    }

    @Test fun namesFilesSoThatEveryComputerTakesThem() {
        assertEquals("con note", fileName("con"))
        assertEquals("Note", fileName("???"))
        assertEquals("a b", fileName(".a/ b."))
        assertTrue(fileName("日本".repeat(60)).toByteArray().size <= 160)
        assertTrue(files(NoteMap()).isEmpty())
    }
}
