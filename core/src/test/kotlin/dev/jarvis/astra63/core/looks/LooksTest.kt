package dev.jarvis.astra63.core.looks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LooksTest {
    private fun looks() = Looks(luck = Random(5))

    /** What [name] answers to the last of [requests], and how he looks then, in one line. */
    private fun asked(vararg requests: String, name: String = "Plato", of: String = name): Pair<String?, String> {
        val looks = looks()
        return requests.map { looks.command(it, name) }.last() to looks.of(of).toString().replace("\n", "; ")
    }

    private fun check(request: String, answer: String, look: String, name: String = "Plato") = assertEquals(request, answer to look, asked(request, name = name))

    @Test fun whiteDotsBecomePurpleDots() {
        for (request in listOf(
            "Change your white dots into purple dots", "Can you change your dots to purple?", "Turn yourself purple please.", "make yourself purple but keep your face working", "go purple", "Purple dots, please",
            "Plato, I want you to be purple", "I'd like your dots to be purple", "use purple dots instead of white", "Could you try being purple?",
        )) check(request, "I’m purple now.", "all: #8c3cd8")
    }

    @Test fun eachPartHasItsOwnColour() {
        check("Can you make your hair green and your eyes red?", "My hair is green and my eyes are red now.", "hair: #2fae4e; eyes: #e0202c")
        check("make your hair and beard purple", "My hair and beard are purple now.", "hair: #8c3cd8; beard: #8c3cd8")
        check("dye your beard dark blue", "My beard is dark blue now.", "beard: #18387c")
        check("put on red lipstick", "My lips are red now.", "lips: #e0202c")
        check("change the background to green", "My background is green now.", "background: #2fae4e")
        // What is behind him has no patterns, so he doesn't say that it had.
        check("make your background red and blue", "My background is fading from red to blue now.", "background: fading #e0202c #2f6cf0")
        check("make the background red and white stripes", "My background is fading from red to white now.", "background: fading #e0202c #ffffff")
        check("give yourself a rainbow background", "My background is in rainbow colours now.", "background: fading #e8202c #ff8a1e #ffdc32 #2fae4e #2f6cf0 #4b2cc0 #a03ce0")
        check("Make your crown silver", "My crown is silver now.", "crown: #c8d0dc", "Brahma")
    }

    @Test fun severalColoursAndPatterns() {
        check("make your dots red, white and blue", "I’m red, white and blue now.", "all: mixed #e0202c #ffffff #2f6cf0")
        check("make your dots stripy black and white", "I’m striped black and white now.", "all: stripes #16161c #ffffff")
        check("make yourself red with yellow spots", "I’m spotted red and yellow now.", "all: spots #e0202c #ffdc32")
        check("fade from blue to red", "I’m blue and red now.", "all: fading #2f6cf0 #e0202c")
        check("be the colours of the Indian flag", "I’m in the colours of the Indian flag now.", "all: bars #ff9a2e #ffffff #138808")
        assertEquals("My colours stand still now.", asked("keep changing colours", "stop changing colours").first)
    }

    @Test fun clothesInTheirColours() {
        check("put on a red top hat", "I’m wearing a red top hat now.", "wear: top hat | #e0202c")
        check("can you wear a purple wizard hat and a red bow tie", "I’m wearing a purple wizard hat and a red bow tie now.", "wear: wizard hat | #8c3cd8; wear: bow tie | #e0202c")
        check("put on a red and blue hat", "I’m wearing a red and blue hat now.", "wear: hat | mixed #e0202c #2f6cf0")
        check("give yourself long blonde hair", "I’m wearing a blonde wig now.", "wear: wig | #ecc878")
        assertEquals("I’ve taken them off." to "wear: hat", asked("wear sunglasses and a hat", "take off your glasses"))
        assertEquals("I’m not wearing glasses." to "wear: hat", asked("wear a hat", "take off your glasses"))
        // A second hat replaces the first.
        assertEquals("wear: crown", asked("wear a hat", "wear a crown").second)
    }

    @Test fun sizes() {
        check("make your dots bigger", "My dots are bigger now.", "dots: 1.35")
        check("make yourself 20% bigger", "I’m bigger now.", "size: 1.20")
        check("make your nose huge", "My nose is bigger now.", "nose: 1.90")
        check("turn upside down", "I’m upside down now.", "upside down: yes")
        assertEquals("That’s as far as I can go.", asked(*Array(9) { "make your dots smaller" }).first)
    }

    @Test fun costumes() {
        val (answer, look) = asked("look like a pirate")
        assertEquals("Now I look like a pirate.", answer)
        assertTrue(look, "wear: pirate hat" in look && "beard: #402614" in look)
        // The next costume leaves nothing of it.
        assertFalse(asked("look like a pirate", "dress up as Santa").second.contains("pirate"))
        assertEquals("Now I look like Santa.", asked("dress up as santa").first)
        for ((name, lines) in THEMES) {
            val read = linesRead(lines)
            assertEquals("$name: $lines", lines.lines().size, read.size)
        }
    }

    @Test fun backAgain() {
        assertEquals("I look like myself again." to "", asked("turn purple", "wear a hat", "go back to normal"))
        assertEquals("I’ve changed it back." to "all: #8c3cd8", asked("turn purple", "make your eyes green", "undo that"))
        // There is nothing to go back from, so it means something else, such as his gestures.
        assertNull(asked("go back to normal").first)
    }

    @Test fun neverClaimsWhatHeCannotDo() {
        assertEquals("" to true, asked("shave off your beard").let { (answer, look) -> look to answer!!.startsWith("My beard is carved") })
        check("shave off your beard", "My beard is gone.", "without: beard", "Brahma")
        assertEquals("My beard and moustache are carved from the same stone as the rest of me, so I can’t take them off. I can change the colour, though." to "", asked("go clean shaven"))
        assertEquals("I’m an eye, so I haven’t got hair." to "", asked("make your hair red", name = "Iris"))
        assertEquals("I’m an eye, so I can’t wear glasses. A hat or a monocle would fit, though." to "", asked("wear glasses", name = "Iris"))
        assertEquals("I look like that already.", asked("turn blue", "turn blue").first)
    }

    @Test fun shavesAndGoesBald() {
        // As the owner said it, and as speech recognition wrote it down.
        for (request in listOf("Remove your hair, though clean shaven", "remove your hair and go clean-shaven", "shave your head, get rid of your facial hair", "go bald and clean shaven")) {
            val (answer, look) = asked(request, name = "Brahma")
            assertEquals(request, "I’m bald now. My beard and moustache are gone.", answer)
            assertEquals(request, "wear: bald cap; without: crown; without: beard; without: moustache", look)
        }
        check("clean shaven", "My beard and moustache are gone.", "without: beard; without: moustache", "Brahma")
        check("shave your head and beard", "I’m bald now. My beard is gone.", "wear: bald cap; without: crown; without: beard", "Brahma")
        for (request in listOf("what is the best shave", "tell me about bald eagles", "should I shave")) assertNull(request, asked(request, name = "Brahma").first)
    }

    @Test fun aLanguageModelChangesOnlyWhatWasSpokenOf() {
        val looks = looks()
        val wrote = "all: black\neyes: black\nbackground: white\nsolid: 0.2"
        assertNull(looks.take(wrote, "remove your hair but do it like a monk would", "Brahma"))
        assertNull(looks.take(wrote, "trim your beard", "Brahma"))
        assertTrue(looks.of("Brahma").plain)
        assertEquals("This is my idea of it. My beard is brown.", looks.take("$wrote\nbeard: brown", "trim your beard like a hipster", "Brahma"))
        // Whoever dresses up changes as a whole, but he stays in his own room and can be seen.
        assertEquals("This is my idea of it. I’m black all over. My eyes are black.", looks.take(wrote, "look like a shadow", "Brahma"))
        assertEquals("This is my idea of it. I’m without my beard and moustache.", looks.take("without: beard, moustache", "look like a schoolboy", "Brahma"))
    }

    @Test fun someoneElse() {
        assertEquals("Brahma is blue now. Choose Brahma at the top to see it." to "all: #2f6cf0", asked("make Brahma blue", of = "Brahma"))
        assertEquals("We’re all pink now." to "all: #ff8cc0", asked("all of you turn pink", of = "Iris"))
        assertEquals("", asked("make Brahma blue").second)
    }

    @Test fun answersWhatHeLooksLike() {
        assertEquals("I’m wearing a red hat.", asked("wear a red hat", "What are you wearing?").first)
        assertEquals("I’m purple all over. My eyes are green.", asked("turn purple", "make your eyes green", "what do you look like?").first)
    }

    @Test fun picksSomethingHimself() {
        val (answer, look) = asked("surprise me with a new look")
        assertTrue(answer, answer!!.startsWith("Now I look like "))
        assertNotEquals("", look)
        assertTrue(asked("change your colour").second.startsWith("all: "))
    }

    @Test fun otherRequestsAreLeftAlone() {
        val looks = looks()
        for (request in listOf(
            "do you like purple?", "I like your purple dots", "your eyes are beautiful", "what is purple", "tell me about red dwarfs", "make me a list", "change your voice", "change your mind", "turn the lights blue", "make a red hat", "look at the time",
            "look like it's going to rain", "be quiet", "be funny", "turn left", "take a picture", "put it in the calendar", "paint a picture of a red hat", "make the graph blue", "write a poem about your beard", "give me tips for my hair", "what should I wear tomorrow",
            "how would you look with a beard", "go for a walk", "stop talking", "give Plato a hat and Brahma glasses", "turn off the red light", "show your teeth",
        )) {
            assertNull(request, looks.command(request, "Plato"))
            assertFalse(request, looks.wishes(request, "Plato"))
        }
        assertTrue(looks.now.value.values.all { it.plain })
    }

    @Test fun theLanguageModelHelps() {
        val looks = looks()
        for (request in listOf("look like Picasso painted you", "wear a tuxedo", "get some green tattoos on your face", "make your eyes bigger", "grow a beard")) {
            assertNull(request, looks.command(request, "Plato"))
            assertTrue(request, looks.wishes(request, "Plato"))
        }
        assertEquals("This is my idea of it. My skin is orange and my hair is blue. I’m wearing a black tie.", looks.take("Sure!\nskin: orange\n- hair: **blue**\nwear: black tie\nshoes: brown\n", "look like Picasso painted you", "Plato"))
        assertEquals("skin: #ff8a1e\nhair: #2f6cf0\nwear: tie | #16161c", looks.of("Plato").toString())
        // Nothing of this can be drawn, so nothing is claimed.
        assertNull(looks.take("jacket: black\nshoes: brown", "wear a tuxedo", "Plato"))
        assertNull(looks.take("nothing", "make your eyes bigger", "Plato"))
        assertTrue("top hat" in looks.writing("Plato") && "\nhair:" in looks.writing("Plato"))
        assertFalse("\nhair:" in looks.writing("Iris"))
        // What the model is shown must work itself.
        for (name in listOf("Iris", "Plato", "Brahma")) for ((asked, lines) in looks.samples(name)) {
            assertTrue(asked, looks.wishes(asked, name))
            assertEquals("$name: $lines", if (lines == "nothing") 0 else lines.lines().size, linesRead(lines).size)
        }
    }

    @Test fun staysForNextTime() {
        val kept = HashMap<String, String>()
        val first = Looks(kept::get, kept::set)
        first.command("make yourself a red and gold gradient and wear a crown", "Brahma")
        val look = first.of("Brahma")
        assertFalse(look.plain)
        assertEquals(look, Looks(kept::get, kept::set).of("Brahma"))
    }

    @Test fun everyGarmentHasItsOwnNames() {
        val names = GARMENTS.flatMap { it.names.toList() }
        assertEquals(names.groupBy { it }.filterValues { it.size > 1 }.keys, emptySet<String>())
        for (garment in GARMENTS) if (garment.name != "bald cap") assertEquals(garment.name, "wear: ${garment.name}", asked("wear ${garment.spoken}").second)
    }

    @Test fun hatsCoverTheHead() {
        val closed = GARMENTS.filter { it.closed }.map { it.name }
        assertTrue(closed.toString(), listOf("top hat", "wizard hat", "viking helmet", "wig").all { it in closed })
        assertTrue(closed.toString(), listOf("crown", "halo", "headphones", "sunglasses", "scarf").none { it in closed })
        val glasses = GARMENTS.first { it.name == "sunglasses" }.cover(2.8)
        assertTrue("over the eyes", glasses.over(1.0, 0.0, 0.1) || glasses.over(1.0, 0.0, 0.2) || glasses.over(1.0, 0.0, 0.3))
        assertFalse("not over the mouth", glasses.over(0.0, -3.0, 0.0))
    }

    @Test fun looksLikeWellKnownPeople() {
        val lincoln = "Now I have Abraham Lincoln’s face, as it was carved. I can have it in natural colours too."
        for (request in listOf(
            "change into face of abe linc", "Change into the face of Abe Lincoln", "Can you change your face into Abraham Lincoln?", "change your face to Abraham Lincoln's", "Turn into Abraham Lincoln", "Become Abe Lincoln", "look like Abraham Lincoln",
            "Show me Abraham Lincoln’s face", "put on the face of Lincoln", "take on the appearance of Abraham Lincoln", "make your face look like Abe Lincoln", "make yourself Abraham Lincon", "dress up as Abraham Lincoln", "Plato, do the face of Abraham Lincoln please",
        )) {
            val (answer, look) = asked(request)
            assertEquals(request, lincoln, answer)
            assertEquals(request, "face: lincoln", look)
        }
        assertEquals("Now I have Albert Einstein’s face, as it was carved. I can have it in natural colours too.", asked("change into the face of Einstein").first)
        assertEquals("Now I look like Isaac Newton, as near as my own face allows.", asked("change into the face of Newton").first)
        assertEquals("Now I look like a pirate.", asked("change into a pirate").first)
        assertEquals("Now I look like David Bowie, as far as an eye can.", asked("become David Bowie", name = "Iris").first)
        for (request in listOf("Change your face to green", "make your face purple")) assertTrue(request, asked(request).first!!.contains(" now."))
        for (request in listOf("Tell me about Abraham Lincoln", "Who was Abraham Lincoln?", "Show me the face of a clock", "get jobs", "Do you like Mozart?", "make a list of presidents", "change into something else")) assertNull(request, looks().command(request, "Plato"))
    }

    @Test fun everyoneCanBeDrawn() {
        assertTrue(people().size > 80)
        for (person in people()) {
            val lines = person.lines.lines()
            assertEquals(person.name, lines.size, linesRead(person.lines).size)
            val face = linesRead(person.lines).filterIsInstance<Change.TakeFace>().firstOrNull()?.face
            val answer = if (face != null) "Now I have ${face.name}’s face, as it was carved. I can have it in natural colours too." else "Now I look like ${person.name}, as near as my own face allows."
            assertEquals(person.name, answer, looks().command("look like ${person.name}", "Brahma"))
        }
    }

    @Test fun everyFaceCanBeAskedFor() {
        val known = people().flatMap { linesRead(it.lines) }.filterIsInstance<Change.TakeFace>().map { it.face }
        assertEquals(FACES.map { it.id }, FACES.map { it.id }.distinct())
        assertEquals(FACES.toSet(), known.toSet())
        for (face in FACES) assertTrue(face.id, face.natural.keys.containsAll(listOf(Part.Skin, Part.Hair, Part.Eyes, Part.Lips, Part.Brows)))
        assertEquals("face: einstein", Look.read("face: einstein").toString())
        assertTrue(Look.read("face: somebody").plain)
    }

    @Test fun aFaceHasTheColoursOfLife() {
        val looks = looks()
        assertNull("he was never carved from anyone", looks.command("in natural colours", "Brahma"))
        looks.command("change into Lincoln", "Brahma")
        assertEquals("These are the colours of life, as far as anyone knows them.", looks.command("in natural colours", "Brahma"))
        val alive = looks.of("Brahma")
        assertEquals(faceCalled("lincoln")!!.natural, alive.dyes)
        for (request in listOf("Lincoln’s face in natural colours", "Look like Abraham Lincoln in real colours", "Change your face to Abe Lincoln, in colour", "Put on the face of Abraham Lincoln in true to life colours")) {
            val other = looks()
            assertEquals(request, "Now I have Abraham Lincoln’s face, in the colours of life.", other.command(if (request.startsWith("Lincoln")) "Show me $request" else request, "Plato"))
            assertEquals(request, alive, other.of("Plato"))
        }
        for (request in listOf("Use your real colours", "make it realistic", "look more human", "show me the real colours", "go to natural colours", "be more lifelike", "natural skin colours please")) {
            val other = looks().also { it.command("change into Lincoln", "Plato") }
            other.command(request, "Plato")
            assertEquals(request, alive, other.of("Plato"))
        }
        assertEquals("I look like myself again.", looks.command("go back to normal", "Brahma"))
        assertTrue(looks.of("Brahma").plain)
    }

    @Test fun withAFaceIrisIsNoEye() {
        val looks = looks()
        assertTrue(looks.command("wear glasses", "Iris")!!.startsWith("I’m an eye"))
        looks.command("change into Socrates", "Iris")
        assertEquals("I’m wearing round glasses now.", looks.command("wear glasses", "Iris")!!.replace("wearing glasses", "wearing round glasses"))
        assertEquals("My beard is red now.", looks.command("make your beard red", "Iris"))
        assertTrue(looks.command("shave off your beard", "Iris")!!.startsWith("My beard is carved from the same stone"))
        assertTrue("he had none", looks().also { it.command("change into Mozart", "Plato") }.command("make your beard red", "Plato")!!.startsWith("I haven’t got a beard"))
    }

    @Test fun whatIsBehindHimStays() {
        for (person in people()) assertTrue(person.name, linesRead(person.lines).none { it is Change.Dyed && it.part == Part.Room })
        val looks = looks()
        looks.command("make the background green", "Plato")
        val green = looks.of("Plato").dyes.getValue(Part.Room)
        for (request in listOf("dress up as a pirate", "change into Darth Vader", "look like Einstein", "look like the galaxy")) { looks.command(request, "Plato"); assertEquals(request, green, looks.of("Plato").dyes[Part.Room]) }
    }

    @Test fun someoneItDoesNotKnowIsWorkedOut() {
        assertEquals("look like Barack Obama's brother", likeSomeone("Change into the face of Barack Obama's brother"))
        assertEquals("look like Rishi Sunak", likeSomeone("change into Rishi Sunak"))
        assertEquals("look like my uncle", likeSomeone("take on the face of my uncle"))
        for (request in listOf("Change into a dragon", "make a cake", "Turn into Big Ben", "change your face to green", "What is the face of the moon like?")) assertEquals(request, likeSomeone(request))
        for (name in listOf("Tom Hanks", "Queen Victoria", "Dr Who", "Angela Merkel")) assertTrue(name, seemsPerson(name))
        for (name in listOf("a dragon", "Big Ben", "the Eiffel Tower", "Mount Everest", "Grace of God")) assertFalse(name, seemsPerson(name))
    }
}
