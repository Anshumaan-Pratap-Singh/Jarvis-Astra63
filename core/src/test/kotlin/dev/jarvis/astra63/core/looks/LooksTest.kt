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
    private fun asked(vararg requests: String, name: String = "Saraswati", of: String = name): Pair<String?, String> {
        val looks = looks()
        return requests.map { looks.command(it, name) }.last() to looks.of(of).toString().replace("\n", "; ")
    }

    private fun check(request: String, answer: String, look: String, name: String = "Saraswati") = assertEquals(request, answer to look, asked(request, name = name))

    @Test fun whiteDotsBecomePurpleDots() {
        for (request in listOf(
            "Change your white dots into purple dots", "Can you change your dots to purple?", "Turn yourself purple please.", "make yourself purple but keep your face working", "go purple", "Purple dots, please",
            "Saraswati, I want you to be purple", "I'd like your dots to be purple", "use purple dots instead of white", "Could you try being purple?",
        )) check(request, "I’m purple now.", "all: #8c3cd8")
    }

    @Test fun eachPartOfAHeadHasItsOwnColour() {
        fun head(request: String, answer: String, look: String) = assertEquals(request, answer to "face: aurelius; $look", asked("change into Marcus Aurelius", request))
        head("Can you make your hair green and your eyes red?", "My hair is green and my eyes are red now.", "hair: #2fae4e; eyes: #e0202c")
        head("make your hair and beard purple", "My hair and beard are purple now.", "hair: #8c3cd8; beard: #8c3cd8")
        head("dye your beard dark blue", "My beard is dark blue now.", "beard: #18387c")
        head("put on red lipstick", "My lips are red now.", "lips: #e0202c")
        assertEquals("I haven’t got a crown, but I can put one on.", asked("change into Marcus Aurelius", "Make your crown silver").first)
    }

    @Test fun theBackgroundHasColoursToo() {
        check("change the background to green", "My background is green now.", "background: #2fae4e")
        // What is behind him has no patterns, so he doesn't say that it had.
        check("make your background red and blue", "My background is fading from red to blue now.", "background: fading #e0202c #2f6cf0")
        check("make the background red and white stripes", "My background is fading from red to white now.", "background: fading #e0202c #ffffff")
        check("give yourself a rainbow background", "My background is in rainbow colours now.", "background: fading #e8202c #ff8a1e #ffdc32 #2fae4e #2f6cf0 #4b2cc0 #a03ce0")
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
        assertEquals("My nose is bigger now." to "face: lincoln; nose: 1.90", asked("change into Lincoln", "make your nose huge"))
        assertEquals("I’m a ball of dots, so I haven’t got a nose." to "", asked("make your nose huge"))
        check("turn upside down", "I’m upside down now.", "upside down: yes")
        assertEquals("That’s as far as I can go.", asked(*Array(9) { "make your dots smaller" }).first)
    }

    @Test fun costumes() {
        val (answer, look) = asked("look like a pirate")
        assertEquals("Now I look like a pirate.", answer)
        assertTrue(look, "wear: pirate hat" in look && "all: " in look && "beard" !in look)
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
        assertEquals("I’ve changed it back." to "all: #8c3cd8", asked("turn purple", "wear a hat", "undo that"))
        // There is nothing to go back from, so it means something else, such as his gestures.
        assertNull(asked("go back to normal").first)
    }

    @Test fun neverClaimsWhatTheyCannotDo() {
        assertEquals("I’m a ball of dots, so I haven’t got hair." to "", asked("make your hair red"))
        assertEquals("I’m a ball of dots, so I haven’t got a beard." to "", asked("shave off your beard"))
        assertEquals("I look like that already.", asked("turn blue", "turn blue").first)
        // A head was carved, so nothing of it comes off.
        assertEquals("My beard is carved from the same stone as the rest of me, so I can’t take it off. I can change the colour, though." to "face: lincoln", asked("change into Lincoln", "shave off your beard"))
        for (request in listOf("what is the best shave", "tell me about bald eagles", "should I shave")) assertNull(request, asked(request).first)
    }

    @Test fun aHeadCanGoBald() {
        // As the owner said it, and as speech recognition wrote it down.
        for (request in listOf("go bald", "shave your head")) assertEquals(request, "I’m bald now." to "face: socrates; wear: bald cap", asked("change into Socrates", request))
        assertEquals("I’m a ball of dots, so I haven’t got hair to lose." to "", asked("go bald"))
    }

    @Test fun aBallTakesOnTheColoursOfSomeone() {
        val looks = looks()
        assertEquals("This is my idea of it. I’m blue and orange.", looks.take("skin: orange\nhair: blue", "look like Picasso painted you", "Saraswati"))
        assertEquals("all: fading #2f6cf0 #ff8a1e", looks.of("Saraswati").toString())
    }

    @Test fun aLanguageModelChangesOnlyWhatWasSpokenOf() {
        val looks = looks()
        val wrote = "all: black\neyes: black\nbackground: white\nsolid: 0.2"
        looks.command("change into Lincoln", "Saraswati")
        val before = looks.of("Saraswati")
        assertNull(looks.take(wrote, "remove your hair but do it like a monk would", "Saraswati"))
        assertNull(looks.take(wrote, "trim your beard", "Saraswati"))
        assertEquals(before, looks.of("Saraswati"))
        assertEquals("This is my idea of it. I have Abraham Lincoln’s face. My beard is brown.", looks.take("$wrote\nbeard: brown", "trim your beard like a hipster", "Saraswati"))
        // Whoever dresses up changes as a whole, but stays in the same room and can be seen.
        assertEquals("This is my idea of it. I’m black.", looks.take(wrote, "look like a shadow", "Saraswati"))
    }

    @Test fun thereIsNobodyElse() {
        for (request in listOf("make Brahma blue", "turn Plato pink")) assertEquals(request, "", asked(request).second)
        assertEquals("all: #2f6cf0", asked("make Saraswati blue").second)
    }

    @Test fun answersWhatHeLooksLike() {
        assertEquals("I’m wearing a red hat.", asked("wear a red hat", "What are you wearing?").first)
        assertEquals("I have Abraham Lincoln’s face. I’m purple all over. My eyes are green.", asked("change into Lincoln", "turn purple", "make your eyes green", "what do you look like?").first)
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
            assertNull(request, looks.command(request, "Saraswati"))
            assertFalse(request, looks.wishes(request, "Saraswati"))
        }
        assertTrue(looks.now.value.values.all { it.plain })
    }

    @Test fun theLanguageModelHelps() {
        val looks = looks()
        for (request in listOf("look like Picasso painted you", "wear a tuxedo", "get some green tattoos on your face", "make your eyes bigger", "grow a beard")) {
            assertNull(request, looks.command(request, "Saraswati"))
            assertTrue(request, looks.wishes(request, "Saraswati"))
        }
        assertEquals("This is my idea of it. I’m orange. I’m wearing a black tie.", looks.take("Sure!\nall: orange\n- wear: **black tie**\nshoes: brown\n", "look like Picasso painted you", "Saraswati"))
        assertEquals("all: #ff8a1e\nwear: tie | #16161c", looks.of("Saraswati").toString())
        // Nothing of this can be drawn, so nothing is claimed.
        assertNull(looks.take("jacket: black\nshoes: brown", "wear a tuxedo", "Saraswati"))
        assertNull(looks.take("nothing", "make your eyes bigger", "Saraswati"))
        assertTrue("top hat" in looks.writing("Saraswati"))
        assertFalse("\nhair:" in looks.writing("Saraswati"))
        looks.command("change into Lincoln", "Saraswati")
        assertTrue("\nhair:" in looks.writing("Saraswati"))
        // What the model is shown must work itself.
        for (name in listOf("Saraswati")) for ((asked, lines) in looks.samples(name)) {
            assertTrue(asked, looks.wishes(asked, name))
            assertEquals("$name: $lines", if (lines == "nothing") 0 else lines.lines().size, linesRead(lines).size)
        }
    }

    @Test fun staysForNextTime() {
        val kept = HashMap<String, String>()
        val first = Looks(kept::get, kept::set)
        first.command("make yourself a red and gold gradient and wear a crown", "Saraswati")
        val look = first.of("Saraswati")
        assertFalse(look.plain)
        assertEquals(look, Looks(kept::get, kept::set).of("Saraswati"))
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
            "Show me Abraham Lincoln’s face", "put on the face of Lincoln", "take on the appearance of Abraham Lincoln", "make your face look like Abe Lincoln", "make yourself Abraham Lincon", "dress up as Abraham Lincoln", "Saraswati, do the face of Abraham Lincoln please",
        )) {
            val (answer, look) = asked(request)
            assertEquals(request, lincoln, answer)
            assertEquals(request, "face: lincoln", look)
        }
        assertEquals("Now I have Albert Einstein’s face, as it was carved. I can have it in natural colours too.", asked("change into the face of Einstein").first)
        assertEquals("Now I look like Isaac Newton, as near as a ball of dots can.", asked("change into the face of Newton").first)
        assertEquals("Now I look like a pirate.", asked("change into a pirate").first)
        for (request in listOf("Change your face to green", "make your face purple")) assertTrue(request, asked(request).first!!.contains(" now."))
        for (request in listOf("Tell me about Abraham Lincoln", "Who was Abraham Lincoln?", "Show me the face of a clock", "get jobs", "Do you like Mozart?", "make a list of presidents", "change into something else")) assertNull(request, looks().command(request, "Saraswati"))
    }

    @Test fun everyoneCanBeDrawn() {
        assertTrue(people().size > 80)
        for (person in people()) {
            val lines = person.lines.lines()
            assertEquals(person.name, lines.size, linesRead(person.lines).size)
            val face = linesRead(person.lines).filterIsInstance<Change.TakeFace>().firstOrNull()?.face
            val answer = if (face != null) "Now I have ${face.name}’s face, as it was carved. I can have it in natural colours too." else "Now I look like ${person.name}, as near as a ball of dots can."
            assertEquals(person.name, answer, looks().command("look like ${person.name}", "Saraswati"))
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
        assertNull("he was never carved from anyone", looks.command("in natural colours", "Saraswati"))
        looks.command("change into Lincoln", "Saraswati")
        assertEquals("These are the colours of life, as far as anyone knows them.", looks.command("in natural colours", "Saraswati"))
        val alive = looks.of("Saraswati")
        assertEquals(faceCalled("lincoln")!!.natural, alive.dyes)
        for (request in listOf("Lincoln’s face in natural colours", "Look like Abraham Lincoln in real colours", "Change your face to Abe Lincoln, in colour", "Put on the face of Abraham Lincoln in true to life colours")) {
            val other = looks()
            assertEquals(request, "Now I have Abraham Lincoln’s face, in the colours of life.", other.command(if (request.startsWith("Lincoln")) "Show me $request" else request, "Saraswati"))
            assertEquals(request, alive, other.of("Saraswati"))
        }
        for (request in listOf("Use your real colours", "make it realistic", "look more human", "show me the real colours", "go to natural colours", "be more lifelike", "natural skin colours please")) {
            val other = looks().also { it.command("change into Lincoln", "Saraswati") }
            other.command(request, "Saraswati")
            assertEquals(request, alive, other.of("Saraswati"))
        }
        assertEquals("I look like myself again.", looks.command("go back to normal", "Saraswati"))
        assertTrue(looks.of("Saraswati").plain)
    }

    @Test fun withAFaceTheyHaveMoreParts() {
        val looks = looks()
        assertTrue(looks.command("make your beard red", "Iris")!!.startsWith("I’m a ball of dots"))
        looks.command("change into Socrates", "Iris")
        assertEquals("I’m wearing round glasses now.", looks.command("wear glasses", "Iris")!!.replace("wearing glasses", "wearing round glasses"))
        assertEquals("My beard is red now.", looks.command("make your beard red", "Iris"))
        assertTrue(looks.command("shave off your beard", "Iris")!!.startsWith("My beard is carved from the same stone"))
        assertTrue("he had none", looks().also { it.command("change into Mozart", "Saraswati") }.command("make your beard red", "Saraswati")!!.startsWith("I haven’t got a beard"))
    }

    @Test fun whatIsBehindHimStays() {
        for (person in people()) assertTrue(person.name, linesRead(person.lines).none { it is Change.Dyed && it.part == Part.Room })
        val looks = looks()
        looks.command("make the background green", "Saraswati")
        val green = looks.of("Saraswati").dyes.getValue(Part.Room)
        for (request in listOf("dress up as a pirate", "change into Darth Vader", "look like Einstein", "look like the galaxy")) { looks.command(request, "Saraswati"); assertEquals(request, green, looks.of("Saraswati").dyes[Part.Room]) }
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
