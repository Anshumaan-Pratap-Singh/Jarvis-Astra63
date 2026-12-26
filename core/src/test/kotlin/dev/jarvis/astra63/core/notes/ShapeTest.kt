package dev.jarvis.astra63.core.notes

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ShapeTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun readsEveryKindOfShape() {
        val note = "# Trip\nWe leave **early** on\nFriday.\n\n- bread\n  - rye\n1. pack\n- [ ] tent\n* [x] stove\n> Not all who wander\n> are lost\n---\n```\na*b*c\n```\n### Small ##"
        assertEquals(
            listOf(
                Shape.Heading(1, listOf(Run("Trip"))), Shape.Words(listOf(Run("We leave "), Run("early", bold = true), Run(" on\nFriday."))),
                Shape.Item(0, null, listOf(Run("bread"))), Shape.Item(1, null, listOf(Run("rye"))), Shape.Item(0, "1.", listOf(Run("pack"))),
                Shape.Tick(0, false, 7, listOf(Run("tent"))), Shape.Tick(0, true, 8, listOf(Run("stove"))),
                Shape.Quote(listOf(Run("Not all who wander\nare lost"))), Shape.Rule, Shape.Code("a*b*c"), Shape.Heading(3, listOf(Run("Small"))),
            ),
            shapesOf(note),
        )
    }

    @Test fun readsTables() {
        val table = shapesOf("Prices\n| What | Cost |\n|---|:-:|\n| **Tea** | 2 |\n| Cake |\n| a \\| b | 3 | too many |\nafter").single { it is Shape.Table } as Shape.Table
        assertEquals(listOf(listOf("What", "Cost"), listOf("Tea", "2"), listOf("Cake", ""), listOf("a | b", "3")), table.rows.map { row -> row.map { it.plain() } })
        assertTrue(table.rows[1][0][0].bold)
        assertEquals("P(A|B) is no table", 1, shapesOf("P(A|B) = P(A)\n---").count { it is Shape.Words })
    }

    @Test fun leavesEverythingElseAsItWasWritten() {
        for (text in listOf("2*3*4 = 24", "x_1^2 + x_2^2", "snake_case_name", "a * b * c", "#revision for maths", "5 - 3", "f(x)=3x^2+2x+1", "**", "-5 degrees", "10.5 metres", "P(A|B)=P(A)", "```\nnever closed", "C:\\*temp*")) {
            assertEquals(text, withoutMarks(text))
        }
        assertEquals("Trip\nWe leave early\nbread\n2. pack\ntent\nWhat, Cost\nTea, 2", withoutMarks("# Trip\nWe *leave* ~~early~~\n- bread\n2. pack\n- [x] tent\n\n|What|Cost|\n|--|--|\n|Tea|2|"))
        assertEquals(listOf(Run("all", bold = true, italic = true), Run(" and "), Run("a "), Run("b", bold = true, italic = true)).map { it.text }, runs("***all*** and a ***b***").joinToString("|") { it.text }.replace(" and a ", " and |a ").split("|"))
        assertEquals(listOf(Run("so ", bold = true), Run("very", bold = true, italic = true), Run(" good", bold = true)), runs("**so _very_ good**"))
    }

    @Test fun ticksOneBox() {
        val note = "Shop\n- [ ] tea\n  * [X] milk"
        assertEquals("Shop\n- [x] tea\n  * [X] milk", ticked(note, 1))
        assertEquals("Shop\n- [ ] tea\n  * [ ] milk", ticked(note, 2))
        assertEquals(note, ticked(note, 0))
        assertEquals(note, ticked(note, 9))
    }

    /** "¦" is the cursor, or both ends of what is selected. */
    private fun draft(text: String) = text.indexOf('¦').let { from -> Draft(text.replace("¦", ""), from, (text.lastIndexOf('¦') - 1).coerceAtLeast(from)) }
    private fun Draft.shown() = if (start == end) text.replaceRange(start, start, "¦") else text.replaceRange(end, end, "¦").replaceRange(start, start, "¦")
    private fun tapped(text: String, format: Format) = draft(text).with(format).shown()

    @Test fun tapsPutMarksInAndTakeThemAway() {
        assertEquals("a\n# Tr¦ip\nb", tapped("a\nTr¦ip\nb", Format.Heading))
        assertEquals("## Tr¦ip", tapped("# Tr¦ip", Format.Heading))
        assertEquals("Tr¦ip", tapped("## Tr¦ip", Format.Heading))
        assertEquals("- ¦", tapped("¦", Format.List))
        assertEquals("- ¦tea\n- milk¦", tapped("¦tea\nmilk¦", Format.List))
        assertEquals("¦tea\nmilk¦", tapped("- ¦tea\n- milk¦", Format.List))
        assertEquals("- [ ] ¦tea\n\n- [ ] milk¦", tapped("- ¦tea\n\n- milk¦", Format.Checklist))
        assertEquals("1. ¦tea\n2. milk¦", tapped("- [ ] ¦tea\n- [x] milk¦", Format.Numbers))
        assertEquals("> wise¦", tapped("wise¦", Format.Quote))
        assertEquals("a **¦very¦** good", tapped("a ¦very¦ good", Format.Bold))
        assertEquals("a **¦very¦** good", tapped("a ¦very ¦good", Format.Bold).replace("** ", "** "))
        assertEquals("a ¦very¦ good", tapped("a **¦very¦** good", Format.Bold))
        assertEquals("a ¦very¦ good", tapped("a ¦**very**¦ good", Format.Bold))
        assertEquals("a **¦**", tapped("a ¦", Format.Bold))
        assertEquals("¦- **tea**\n**milk**", tapped("¦- tea\nmilk¦", Format.Bold))
    }

    @Test fun makesATableAndAddsRows() {
        val table = draft("Prices¦").with(Format.Table)
        assertEquals("Prices\n\n| ¦Name¦ | Notes |\n| --- | --- |\n|  |  |\n", table.shown())
        assertEquals("Prices\n\n| Name | Notes |\n| --- | --- |\n|  |  |\n|  |  |\n".length, table.with(Format.Table).text.length)
        assertEquals(3, (shapesOf(table.with(Format.Table).text)[1] as Shape.Table).rows.size)
        assertEquals("| A | B |\n|---|---|\n| 1 | 2 |\n| ¦ |  |", tapped("| A | B |\n|---|---|\n| 1 |¦ 2 |", Format.Table))
    }

    @Test fun theReturnKeyGoesOnWithAList() {
        fun returned(text: String) = draft(text).let { Draft(it.text.replaceRange(it.start, it.start, "\n"), it.start + 1).afterReturn(it.text).shown() }
        assertEquals("- tea\n- ¦", returned("- tea¦"))
        assertEquals("  - [x] tea\n  - [ ] ¦\nb", returned("  - [x] tea¦\nb"))
        assertEquals("9. tea\n10. ¦", returned("9. tea¦"))
        assertEquals("- tea\n¦", returned("- tea\n- ¦"))
        assertEquals("tea\n¦", returned("tea¦"))
        assertEquals("Pasted lines are left alone", "- a\n- b¦", Draft("- a\n- b").afterReturn("- a").shown())
    }

    @Test fun templatesAreNotesToFillIn() {
        for (template in TEMPLATES) {
            val note = begun(template, LocalDate.of(2026, 12, 3))
            assertTrue(template.name, "{" !in note && (template.name == "Person" || "3 December 2026" in note))
            assertTrue(template.name, shapesOf(note).size > 3 && shapesOf(note).first() is Shape.Heading)
        }
        val file = File(folder.root, "templates.json")
        val templates = Templates(file)
        assertEquals(emptyList<Template>(), templates.own())
        templates.keep(" Gym ", "- [x] squats")
        templates.keep("gym", "- [x] rows\n- [ ] squats")
        templates.add(listOf(Template("GYM", "other"), Template("Recipe", "# {date}")))
        assertEquals(listOf(Template("gym", "- [ ] rows\n- [ ] squats"), Template("Recipe", "# {date}")), Templates(file).own())
        templates.delete("gym")
        assertEquals(listOf("Recipe"), templates.own().map { it.name })
        file.writeText("oops")
        assertEquals(emptyList<Template>(), templates.own())
    }
}
