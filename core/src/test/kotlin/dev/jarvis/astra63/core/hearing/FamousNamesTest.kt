package dev.jarvis.astra63.core.hearing

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class FamousNamesTest {
    private val names = FamousNames(
        sequenceOf(
            "Walter Ulbricht", "Karl Marx", "Amartya Sen", "Georges Perec", "Genghis Khan", "Louis X", "Louis XV", "John Stuart Mill", "Jon Stewart", "New Zealand",
            "Zadie Smith", "Saint George", "Vichy France", "Rubik's Cube", "Mount Rainier", "The Beatles", "Euclid", "London Underground", "France", "George", "Joan of Arc", "South Park",
        ),
    )

    private fun assertStays(text: String) = assertEquals(text, names.fix(text))

    @Test
    fun writesAFamousNameThatWasHeardByItsSound() {
        assertEquals("Who was Walter Ulbricht?", names.fix("Who was Walter Ulbrich?"))
        assertEquals("What did Amartya Sen write?", names.fix("What did Amartiasen write?"))
        assertEquals("When was John Stuart Mill born?", names.fix("When was John Stewart Mill born?"))
        assertEquals("How high is Mount Rainier?", names.fix("How high is Mount Ranier?"))
    }

    @Test
    fun keepsWhatBelongsToTheSentence() {
        assertEquals("What were Walter Ulbricht's plans?", names.fix("What were Walter Ulbrich's plans?"))
        assertStays("What was Genghis Khan's empire?")
        assertStays("Who invented the Rubik's Cube?")
        assertStays("Is she a New Zealander?")
        assertStays("Who was Louis XV?")
        assertStays("Which French king was the last?")
    }

    @Test
    fun leavesOrdinaryPeopleAlone() {
        assertStays("Call Chidi Smith.")
        assertStays("Send George a message.")
        assertStays("Take the Jubilee Line to Southwark.")
        assertStays("Ring Joan Stewart at six.")
        assertStays("tell me about walter ulbrich")
        assertStays("")
    }

    @Test
    fun leavesTheNamesOfTheOwnerAlone() {
        val owners = setOf("Ulbrich")
        assertEquals("Call Walter Ulbrich.", names.fix("Call Walter Ulbrich.") { it in owners })
    }

    @Test
    fun comesAfterTheOwnersNames(): Unit = runBlocking {
        var locked = false
        val own = OwnNames({ 1 }, { locked }, famous = { names }) { sequenceOf("I met Walter Ulbrich and Kavya.") }
        own.refresh()
        assertEquals("Ask Walter Ulbrich and Kavya about Karl Marx", own.forNowWithFamous()("Ask Walter Ulbrich and Kavia about Karl Marks"))
        locked = true
        assertEquals("Ask Kavia about Karl Marx", own.forNowWithFamous()("Ask Kavia about Karl Marks"))
        assertEquals("Ask Kavia about Karl Marks", own.forNow()("Ask Kavia about Karl Marks"))
    }
}
