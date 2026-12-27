package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.visual.painting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingImageTest {
    private fun new(of: String, sure: Boolean = true) = ImageWish.New(of, sure)

    @Test fun knowsWhatAnImageShouldShow() {
        for ((request, of) in listOf(
            "Make me an image of a cat in space" to "a cat in space",
            "Can you please generate an image for me of a snowy village?" to "a snowy village",
            "I want an image of a red fox" to "a red fox",
            "Make an image: a dog on a skateboard" to "a dog on a skateboard",
            "Create an image with a dog and a cat" to "a dog and a cat",
            "Make another image of a fox" to "a fox",
            "Image of a castle" to "a castle",
            "Make a realistic image of a lion" to "a lion, realistic",
            // What kind of image it is, is part of what it looks like.
            "Generate a photo of an old fisherman" to "a photo of an old fisherman",
            "Make an oil painting of a ship" to "an oil painting of a ship",
            "Make a black and white photo of a train" to "a black and white photo of a train",
            "Create a wallpaper with mountains and stars" to "a wallpaper with mountains and stars",
            "Make fantasy art of a knight" to "fantasy art of a knight",
            "A portrait of a queen" to "a portrait of a queen",
            "Create an image" to "", "Generate some art" to "",
        )) assertEquals(request, new(of), imageWish(request))
    }

    @Test fun anImageOrADrawingWillDoForThese() {
        assertEquals(new("a dragon over a city", false), imageWish("Can you make a picture of a dragon over a city?"))
        assertEquals(new("a painting of a sunset over the sea", false), imageWish("Paint a sunset over the sea"))
        assertEquals(new("a realistic lion", false), imageWish("Draw a realistic lion"))
        assertEquals(new("", false), imageWish("Make a picture"))
    }

    @Test fun leavesTheRestToOthers() {
        for (request in listOf(
            "Draw a cat", "Draw a picture of a house", "Give me a picture of a beach", "Make a picture of how photosynthesis works", "Create a picture of the graph of x squared",
            "Make a graph of x squared", "Make a 3D image of a cat", "Paint your face blue", "Paint the kitchen", "Take a photo", "Show my photos", "Show me the latest images of Mars",
            "Send an image to Mum", "Delete the images", "What is the image of a function?", "The Art of War", "What do you think of modern art?", "Tell me about oil paintings", "Turn into a dragon",
        )) assertNull(request, imageWish(request))
    }

    @Test fun whatWasJustSaidCanBecomeAnImage() {
        assertEquals(ImageWish.FromChat("Make an image of that"), imageWish("Make an image of that"))
        assertEquals(ImageWish.FromChat("Make a picture of it"), imageWish("Make a picture of it, please"))
    }

    @Test fun anImageOnTheScreenCanBeChanged() {
        val showing = painting("1-5", "a cat on a wall")
        for ((request, change) in listOf(
            "Make it night" to "Make it night", "Now with a red hat" to "with a red hat", "In the style of Van Gogh" to "In the style of Van Gogh", "Add a moon" to "Add a moon",
            "Remove the wall" to "Remove the wall", "A dog instead" to "A dog instead", "The sky should be purple" to "The sky should be purple", "Brighter" to "Brighter", "What if it was raining?" to "What if it was raining",
            "Put a hat on him" to "Put a hat on him", "At night" to "At night", "How about a dog?" to "How about a dog",
        )) assertEquals(request, ImageWish.Change(change), imageWish(request, showing))
        for (request in listOf("Another one", "Again", "Try again", "Give me a different one", "Make another image", "I don't like it")) assertEquals(request, ImageWish.Again, imageWish(request, showing))
        assertEquals(new("a horse"), imageWish("Make an image of a horse", showing))
        for (request in listOf(
            "What time is it?", "In what year did the war start?", "In the morning I usually go running", "What about the weather tomorrow?", "Who painted the Mona Lisa?", "Add 12 and 30", "Add milk to my list",
            "Put the kettle on", "Make it snappy", "Thanks", "I like it", "Draw a horse", "Plot sin x", "Tell me a joke", "Change your hair to red", "Make you blue", "What do you think of it?",
        )) assertNull(request, imageWish(request, showing))
        // Without an image these mean nothing.
        for (request in listOf("Make it night", "Another one", "With a red hat")) assertNull(request, imageWish(request, "title A cat\ncircle 0, 0, 2"))
    }

    @Test fun whatSomebodySaysNextIsWhatItShouldShow() {
        assertEquals(new("A lighthouse in a storm"), imageWish("A lighthouse in a storm.", before = WHAT_TO_SHOW))
        assertEquals(new("a fox"), imageWish("An image of a fox", before = WHAT_TO_SHOW))
        for (request in listOf("Never mind", "Nothing", "No, forget it")) assertNull(request, imageWish(request, before = WHAT_TO_SHOW))
    }

    @Test fun refusesWhatIsIndecent() {
        for (wish in listOf("a naked woman", "a nude painting", "two people having sex", "a porn star", "a man without clothes", "a topless girl on a beach")) assertTrue(wish, indecent(wish))
        for (wish in listOf("a naked mole rat", "a woman in a red dress", "a robin red breast stroke swimmer", "a sextant on a map", "a family at dinner", "Essex in spring", "a cockerel on a farm")) assertFalse(wish, indecent(wish))
    }

    @Test fun knowsHimselfButNotTheOwner() {
        assertTrue(ofTheOwner("me") && ofTheOwner("a photo of me on the moon"))
        assertFalse(ofTheOwner("a medal") || ofTheOwner("a photo of a melon"))
        assertTrue("dots" in asHimself("a photo of yourself", "Saraswati"))
        assertEquals("a fox", asHimself("a fox", "Saraswati"))
    }

    @Test fun takesOnlyTheDescriptionFromWhatAModelWrites() {
        assertEquals("a cat on a wall at night", describedIn("\nImage: “a cat on a wall at night.”\nI hope you like it"))
        assertEquals("a blue car in the desert", describedIn("a blue red car. Wait, “red” changed to “blue”: a blue car in the desert"))
        // Whatever is named would be painted.
        assertEquals("a cat on a wall, in the style of Van Gogh", describedIn("a cat on a wall with a red hat, in the style of Van Gogh, without the hat"))
        assertEquals("a desert with rain, as a watercolour", describedIn("a desert with rain, as a watercolour, no car"))
        assertNull(describedIn(" \n"))
    }
}
