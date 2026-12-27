package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingShapeTest {
    @Test fun `turns into what the owner asks for`() {
        for ((said, drawn) in listOf(
            "Turn into a dragon." to "draw a dragon in 3D",
            "Can you turn into a cube please?" to "draw a cube in 3D",
            "Hey, transform yourself into the Eiffel Tower" to "draw the Eiffel Tower in 3D",
            "change into a dragon" to "draw a dragon in 3D",
            "reassemble into a rose" to "draw a rose in 3D",
            "Reassemble your dots into a galaxy" to "draw a galaxy in 3D",
            "I want you to become a heart" to "draw a heart in 3D",
            "make yourself a butterfly" to "draw a butterfly in 3D",
            "Make a star with your dots" to "draw a star in 3D",
            "use your dots to make a DNA helix" to "draw a DNA helix in 3D",
            "take the shape of a horse" to "draw a horse in 3D",
            "turn yourself into a bar chart of rainfall" to "draw a bar chart of rainfall",
            "shapeshift into a 3D knot" to "draw a 3D knot",
        )) {
            assertEquals(said, drawn, shapeAskedFor(said))
            assertEquals(said, Wish.New, pictureWish(drawn))
        }
    }

    @Test fun `shapes that are worked out exactly need no model`() {
        for (said in listOf("turn into a cube", "turn into a torus", "become a sphere", "turn into a Mobius strip", "turn into a heart")) {
            val drawn = checkNotNull(shapeAskedFor(said))
            assertNotNull(said, exactPicture(drawn) ?: readyPicture(drawn))
        }
    }

    @Test fun `other talk of turning and becoming stays talk`() {
        for (said in listOf(
            "turn into Plato", "turn it into a bar chart", "how do I become a doctor", "what does a caterpillar turn into", "turn left", "turn into the driveway", "become better at maths",
            "I want to become a pilot", "when does water turn into ice", "change into something else", "turn back into yourself", "make a cake with your help", "turn the volume up", "change into the face of Abe Lincoln", "turn into Einstein's face", "change into dark mode",
        )) assertNull(said, shapeAskedFor(said))
    }

    @Test fun `comes back when asked`() {
        for (said in listOf("Turn back", "Turn back into yourself.", "come back now", "Can you be yourself again?", "change back to normal", "show me your face again", "reassemble yourself", "pull yourself together")) assertTrue(said, asksHimBack(said))
        for (said in listOf("come back to the first point", "turn back the clock", "go back to the last question", "show me your sources", "be quiet", "reassemble into a rose")) assertFalse(said, asksHimBack(said))
    }
}
