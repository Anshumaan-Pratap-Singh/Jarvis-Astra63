package dev.jarvis.astra63.core.hearing

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class KnownNamesTest {
    private val names = KnownNames.of(
        sequenceOf(
            "My sister Kavya lives in Leeds.", "I had lunch with Meera and Ishaan.", "Kavya's birthday is on 4 May.", "My flatmate is called Mateusz.",
            "Priyanka is my cousin.", "My brother is Jon.", "I work with Dean and Marie.", "- Many people came.\n- My aunt Naomi",
        ),
    )

    @Test
    fun writesNamesLikeTheOwner() {
        assertEquals("Remind me to call Kavya at six.", names.fix("Remind me to call Kavia at six."))
        assertEquals("Is Meera or Ishaan coming?", names.fix("Is Mira or Ishan coming?"))
        assertEquals("When is Mateusz's birthday?", names.fix("When is Matosh's birthday?"))
        assertEquals("Text Jon", names.fix("Text John"))
        assertEquals("Text Priyanka", names.fix("Text Prianca"))
    }

    @Test
    fun knowsANameAtTheBeginningOnlyByWhatFollows() {
        assertEquals("Kavya is coming.", names.fix("Kavia is coming."))
        assertEquals("Kavya's birthday", names.fix("Kavia's birthday"))
        assertEquals("Kavia", names.fix("Kavia"))
        assertEquals("Name three rivers.", names.fix("Name three rivers."))
    }

    @Test
    fun leavesEverythingElseAlone() {
        for (text in listOf(
            "I met Dan and Mary in China.", "Is it on Monday or in May?", "Remind me to buy caveat emptor.", "He came with Karen.", "Many people like Paris.", "I know.", "",
        )) assertEquals(text, names.fix(text))
        assertEquals("Call Kavia", KnownNames.NONE.fix("Call Kavia"))
    }

    @Test
    fun prefersTheNameThatTheOwnerUsesMore() {
        val both = KnownNames.of(sequenceOf("I saw Mira and Meera.", "I like Meera."))
        assertEquals("Call Meera", both.fix("Call Meira"))
        assertEquals("Call Mira", both.fix("Call Mira"))
    }

    @Test
    fun readsAgainOnlyWhenSomethingChanged(): Unit = runBlocking {
        var change = 1
        var reads = 0
        var locked = false
        val own = OwnNames({ change }, { locked }) {
            reads++
            sequenceOf(if (change == 1) "I know Kavya." else "I know Mira.")
        }
        val listening = own.forNow()
        assertEquals("Call Kavia", listening().fix("Call Kavia"))
        repeat(2) { own.refresh() }
        assertEquals(1, reads)
        assertEquals("Call Kavya", listening().fix("Call Kavia"))
        locked = true
        assertEquals("Call Kavia", own.forNow()().fix("Call Kavia"))
        change = 2
        own.refresh()
        assertEquals("Call Kavia and Mira", listening().fix("Call Kavia and Meera"))
    }
}
