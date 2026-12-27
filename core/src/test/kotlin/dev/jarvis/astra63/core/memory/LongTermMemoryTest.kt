package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class LongTermMemoryTest {
    private class SteppingClock : Clock() {
        var now: Instant = Instant.parse("2026-12-22T12:00:00Z")
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = now
    }

    private val clock = SteppingClock()
    private val file = File.createTempFile("memory", ".test").also { it.delete() }
    private var store = LongTermMemory({ JdbcSql(file) }, clock)

    private fun reopen() = runBlocking {
        store.close()
        store = LongTermMemory({ JdbcSql(file) }, clock)
    }

    private suspend fun texts() = store.search("", 1000).map { it.text }
    private suspend fun learnAll(vararg said: String) = said.forEach { store.learn(it) }

    @After
    fun tidyUp() = runBlocking {
        store.close()
        File(file.parentFile, file.name).delete()
        Unit
    }

    @Test
    fun restoresABackupWithoutLosingAnythingNewer() = runBlocking {
        learnAll("My sister is called Priya", "I live in Leeds")
        val saved = store.search("", 1000)
        store.deleteAll()
        clock.now = clock.now.plusSeconds(60)
        learnAll("I live in York")
        assertEquals(1, store.restore(saved + Memory("x", "My PIN is 4921", 0, 0)))
        assertEquals(2, texts().size)
        assertTrue(texts().any { "York" in it } && texts().none { "Leeds" in it || "PIN" in it })
        assertEquals(saved.first { "Priya" in it.text }, store.search("sister").single())
        assertEquals(0, store.restore(saved))
        // A restored fact gives way to a newer one like any other.
        store.delete(store.search("York").single().id)
        assertEquals(1, store.restore(saved))
        learnAll("I live in Bath")
        assertTrue(texts().none { "Leeds" in it })
    }

    @Test
    fun tellsTheChatWhatWasForgotten() = runBlocking {
        val told = mutableListOf<List<String>?>()
        store.close()
        store = LongTermMemory({ JdbcSql(file) }, clock, onForgotten = told::add)
        learnAll("My sister is called Priya", "I live in Leeds", "I love olives")
        assertTrue(told.isEmpty())
        store.command("Forget that my sister is called Priya")
        store.delete(store.search("Leeds").single().id)
        store.deleteAll()
        assertEquals(3, told.size)
        assertTrue(repeats("What’s my sister’s name?\nYour sister is Priya.", told[0]!!.single()))
        assertTrue(repeats("Where do I live?\nYou live in Leeds.", told[1]!!.single()))
        assertFalse(repeats("Is Priya a common name?\nQuite common.", told[0]!!.single()))
        assertFalse(repeats("How tall is Everest?\n8,849 metres.", told[1]!!.single()))
        assertEquals(null, told[2])
    }

    @Test
    fun aSlowMeaningModelNeverHoldsUpTheAnswer() = runBlocking {
        learnAll("My sister is called Priya")
        store.embedder = object : Embedder {
            override val id = "slow"
            override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
                if (isQuestion) Thread.sleep(3_000)
                return floatArrayOf(1f, 0f)
            }
        }
        val started = System.nanoTime()
        store.recall("Who should I ring about my family tree?")
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000)
    }

    @Test
    fun startsEmptyAndSaysSo() = runBlocking {
        assertEquals("", store.profile())
        assertTrue(store.recall("What's my sister called?").isEmpty())
        assertTrue(store.search("").isEmpty())
        assertTrue(store.exportJson().contains("\"memories\":["))
        assertTrue(store.command("What do you know about me?")!!.text.startsWith("I don’t remember anything about you yet"))
        assertTrue(store.command("Forget everything") is Outcome.Succeeded)
    }

    @Test
    fun remembersAcrossRestartsWithStableIds() = runBlocking {
        store.learn("My sister Priya is a vet")
        val before = store.search("").single()
        reopen()
        assertEquals(before, store.search("").single())
        assertEquals(listOf(before), store.recall("What does Priya do for a living?"))
        java.util.UUID.fromString(before.id)
        Unit
    }

    @Test
    fun newFactsReplaceTheOnesTheyContradict() = runBlocking {
        learnAll("I live in Leeds", "My favourite colour is green", "I love coffee", "I work as a nurse", "I usually get up at six")
        learnAll("I've moved to York", "My favourite colour is blue", "I hate coffee", "I'm a teacher now", "I usually get up at seven")
        assertEquals(
            setOf("I have moved to York", "My favourite colour is blue", "I hate coffee", "I am a teacher", "I usually get up at seven"),
            texts().toSet(),
        )
        assertFalse(file.readBytes().holds("Leeds"))
    }

    @Test
    fun peopleKeepTheirFactsHoweverTheyAreNamed() = runBlocking {
        learnAll("My sister is called Priya", "My sister lives in Leeds")
        assertEquals(setOf("My sister is called Priya", "My sister Priya lives in Leeds"), texts().toSet())
        store.learn("Priya lives in York")
        assertEquals(setOf("My sister is called Priya", "My sister Priya lives in York"), texts().toSet())
        assertEquals("My sister Priya lives in York", store.recall("Where does my sister live?").first().text)
        assertEquals("My sister Priya lives in York", store.recall("where does pria live").first().text)
        // A stranger's name is not someone the owner has introduced.
        store.learn("Shakespeare lives in Stratford")
        assertEquals(2, texts().size)
    }

    @Test
    fun noLongerTrueRemovesTheOldFactOnly() = runBlocking {
        learnAll("I live in York", "I work as a nurse", "I'm allergic to nuts")
        store.learn("I don't live in Leeds any more")
        assertEquals(3, texts().size)
        store.learn("I don't live in York any more")
        store.learn("I'm no longer allergic to nuts")
        assertEquals(listOf("I work as a nurse"), texts())
    }

    @Test
    fun rememberKeepsTheOwnersWordsAndSaysWhatChanged() = runBlocking {
        assertEquals("I’ll remember that the spare key is under the blue pot.", store.command("Hey Saraswati, can you remember that the spare key is under the blue pot please?")!!.text)
        assertEquals("I’ll remember that you live in Leeds.", store.command("Remember I live in Leeds")!!.text)
        assertEquals("I’ll remember that you live in York. That replaces: you live in Leeds.", store.command("Don't forget that I live in York.")!!.text)
        assertEquals("I already remember that you live in York.", store.command("remember that i live in york")!!.text)
        assertEquals("I’ll remember that you have the MOT on Monday 28 December 2026.", store.command("Make a note that I have the MOT on Monday")!!.text)
        assertEquals(3, texts().size)
        val parts = store.command("Remember that my brother is called Sam and I love chess")!!
        assertEquals("I’ll remember that your brother is called Sam and you love chess.", parts.text)
        assertEquals(5, texts().size)
    }

    @Test
    fun rememberThatSavesTheLastStatement() = runBlocking {
        store.learn("The boiler man is coming back with a new valve")
        assertTrue(texts().isEmpty())
        assertEquals("I’ll remember that the boiler man is coming back with a new valve.", store.command("Remember that")!!.text)
        assertTrue(LongTermMemory({ JdbcSql(File.createTempFile("other", ".test").also { it.deleteOnExit() }) }, clock).command("Remember this") is Outcome.NeedsClarification)
    }

    @Test
    fun leavesOtherRequestsAlone() = runBlocking {
        learnAll("I live in Leeds")
        val others = listOf(
            "Remember to call Mum", "Don't forget to buy milk", "Remember when we went to Rome?", "Do you remember my sister's name?",
            "Forget it", "Forget about it", "I forget where I put my keys", "Never mind", "I can't remember", "Remember me?",
            "Set a timer for ten minutes", "What's the capital of France?", "What do you know about France?", "Delete my alarm",
            "Save the photo", "Clear the timer", "Forget the timer", "Remember, remember the fifth of November", "Do you remember when we met?",
            "Yes", "The second one", "Note to self", "Don't save this, but what's the weather like?",
        )
        for (text in others) assertNull(text, store.command(text))
        assertEquals(listOf("I live in Leeds"), texts())
    }

    @Test
    fun forgetConfirmsExactlyWhatWent() = runBlocking {
        learnAll("I live in Leeds", "I love olives", "My sister is called Priya")
        for (words in listOf("Forget that I live in Leeds", "Please forget where I live", "forget my home", "Delete the memory about Leeds")) {
            val done = store.command(words)
            assertEquals(words, Outcome.Succeeded("I’ve forgotten that you live in Leeds."), done)
            assertEquals(words, 2, texts().size)
            store.learn("I live in Leeds")
        }
    }

    @Test
    fun forgetSaysWhenNothingMatches() = runBlocking {
        learnAll("I live in Leeds")
        val answer = store.command("Forget about my motorbike")!!
        assertTrue(answer is Outcome.Failed)
        assertEquals("I couldn’t find anything about “your motorbike” in my memory, so I haven’t removed anything.", answer.text)
        assertEquals(1, texts().size)
    }

    @Test
    fun forgetAsksWhichWhenSeveralMatch() = runBlocking {
        suspend fun ask(): Outcome {
            store.deleteAll()
            learnAll("My sister Priya is a vet", "My sister Priya lives in Leeds", "My sister Priya loves chess", "I love olives")
            return store.command("Forget about Priya")!!
        }
        val asked = ask()
        assertTrue(asked is Outcome.NeedsClarification)
        assertTrue(asked.text, asked.text.startsWith("I found 3 memories about that: 1, "))
        assertEquals(4, texts().size)

        assertEquals(Outcome.Succeeded("I’ve forgotten that your sister Priya lives in Leeds."), store.command("The one about Leeds"))
        assertEquals(3, texts().size)

        ask()
        val second = store.command("the second one")!!
        assertTrue(second is Outcome.Succeeded)
        assertEquals(3, texts().size)

        ask()
        assertTrue(store.command("All of them")!!.text.startsWith("I’ve forgotten that your sister Priya"))
        assertEquals(listOf("I love olives"), texts())

        ask()
        assertTrue(store.command("Never mind") is Outcome.Cancelled)
        assertEquals(4, texts().size)
        // The question is over, so a later "all" means nothing.
        assertNull(store.command("All of them"))

        ask()
        assertNull(store.command("What's the weather like?"))
        assertNull(store.command("The first one"))

        ask()
        clock.now = clock.now.plusSeconds(600)
        assertNull(store.command("All of them"))
        assertEquals(4, texts().size)
    }

    @Test
    fun aLooseMatchIsOnlySuggested() = runBlocking {
        store.command("Remember that my knee surgery was in November 2023")
        val answer = store.command("Forget about my knee brace")!!
        assertTrue(answer.text, answer is Outcome.NeedsClarification)
        assertEquals(1, texts().size)
        assertTrue(store.command("Yes") is Outcome.Succeeded)
        assertTrue(texts().isEmpty())
    }

    @Test
    fun forgettingEverythingNeedsAYes() = runBlocking {
        for (words in listOf("Forget everything", "Wipe your memory", "Forget everything you know about me", "Delete all my memories")) {
            learnAll("I live in Leeds", "I love olives")
            val asked = store.command(words)
            assertTrue(words, asked is Outcome.NeedsClarification)
            assertEquals("That deletes all 2 memories and this chat for good. Shall I go ahead?", asked!!.text)
            assertTrue(store.command("No") is Outcome.Cancelled)
            assertEquals(2, texts().size)
            store.command(words)
            assertEquals(Outcome.Succeeded("I’ve deleted every memory and cleared the chat. Any notes you saved are still in your notes."), store.command("Yes please"))
            assertTrue(texts().isEmpty())
        }
    }

    @Test
    fun dontSaveThisStopsLearningForThatTurn() = runBlocking {
        for (words in listOf("Don't save this, but I live in Leeds", "I live in Leeds, but don't remember that", "Off the record, I love olives", "I live in Leeds. Do not save that.")) {
            assertNull(words, store.command(words))
            store.learn(words)
            assertTrue(words, texts().isEmpty())
        }
        // After the fact, it undoes what was just learned.
        store.learn("I live in Leeds")
        assertEquals("I’ve forgotten that you live in Leeds.", store.command("Don't save that")!!.text)
        store.learn("Don't save that")
        assertTrue(texts().isEmpty())
        // Said first, with a pause, it covers the next turn and no more.
        assertEquals("Nothing from that was saved, and I won’t save the next thing you say.", store.command("Don't save this")!!.text)
        store.learn("Don't save this")
        store.learn("I live in Leeds")
        assertTrue(texts().isEmpty())
        store.learn("I love olives")
        assertEquals(listOf("I love olives"), texts())
        assertEquals("I’ve forgotten that you love olives.", store.command("Forget that")!!.text)
    }

    @Test
    fun neverStoresSecretsByAnyRoute() = runBlocking {
        val refused = store.command("Remember that my PIN is 4821")!!
        assertTrue(refused is Outcome.Failed)
        assertFalse(refused.text.contains("4821"))
        store.learn("My password is swordfish")
        store.command("Remember that")
        store.learn("I live in Leeds")
        val id = store.search("").single().id
        try {
            store.edit(id, "My card number is 4111 1111 1111 1111")
            fail()
        } catch (expected: PartFailure) {
            assertFalse(expected.message!!.contains("4111"))
        }
        assertEquals(listOf("I live in Leeds"), texts())
        for (secret in listOf("4821", "swordfish", "4111")) assertFalse(file.readBytes().holds(secret))
    }

    @Test
    fun tellsTheOwnerWhatItKnows() = runBlocking {
        learnAll("My name is Rowan", "I live in Leeds", "My sister Priya is a vet")
        for (words in listOf("What do you know about me?", "what have you remembered", "Saraswati, tell me what you know about me", "What do you remember about me", "Show me my memories")) {
            assertEquals(words, "You told me that your name is Rowan; you live in Leeds; and your sister Priya is a vet.", store.command(words)!!.text)
        }
        assertEquals("You told me that your sister Priya is a vet.", store.command("What do you know about Priya?")!!.text)
        assertEquals("You told me that your sister Priya is a vet.", store.command("What do you remember about my sister?")!!.text)
        assertEquals("I don’t remember anything about your brother.", store.command("What do you know about my brother?")!!.text)
        assertEquals("I don’t remember anything about France.", store.command("What do you remember about France?")!!.text)
        for (i in 1..30) store.command("Remember that shelf $i holds box ${i * 7}")
        val spoken = store.command("What do you know about me?")!!.text
        assertTrue(spoken, spoken.endsWith("There are 28 more on the memory screen."))
        assertTrue(spoken.length < 300)
    }

    @Test
    fun profileSaysOnlyWhatTheOwnerIsCalled() = runBlocking {
        learnAll("I love olives", "I'm flying to Lisbon on 3 May", "My name is Rowan", "I live in Leeds")
        for (i in 1..200) store.command("Remember that I like snack number $i from the corner shop")
        assertEquals("The owner's name is Rowan.", store.profile())
    }

    @Test
    fun recallStaysWithinItsLimits() = runBlocking {
        val long = "with a very long explanation of why that matters so much to everyone who was there on the day and afterwards too, which goes on and on"
        for (i in 1..12) store.command("Remember that my sister Priya said thing number $i $long")
        val found = store.recall("What did my sister Priya say about that thing?")
        assertTrue(found.isNotEmpty())
        assertTrue(found.size <= 5)
        assertTrue(found.sumOf { estimateTokens(it.text) } <= 400)
    }

    @Test
    fun editingReplacesEveryTrace() = runBlocking {
        store.learn("My sister Priya lives in Leeds")
        val before = store.search("").single()
        clock.now = clock.now.plusSeconds(60)
        store.edit(before.id, "My brother Callum lives in Truro")
        val after = store.search("").single()
        assertEquals(before.id, after.id)
        assertEquals(before.createdAtMs, after.createdAtMs)
        assertNotEquals(before.updatedAtMs, after.updatedAtMs)
        assertEquals(after, store.recall("Where does my brother live?").single())
        assertTrue(store.recall("Where does Priya live?").isEmpty())
        assertFalse(file.readBytes().holds("Priya"))
        store.learn("Callum lives in Hull")
        assertEquals(listOf("My brother Callum lives in Hull"), texts())
        for (bad in listOf("", "   ", "x".repeat(400))) {
            try {
                store.edit(texts().let { store.search("").single().id }, bad)
                fail()
            } catch (_: PartFailure) {
            }
        }
        try {
            store.edit("missing", "I live in Leeds")
            fail()
        } catch (expected: PartFailure) {
            assertEquals("That memory no longer exists.", expected.message)
        }
    }

    @Test
    fun searchScreenFindsPartsOfWords() = runBlocking {
        learnAll("My sister Priya lives in Leeds", "I love olives")
        assertEquals(listOf("My sister Priya lives in Leeds"), store.search("pri").map { it.text })
        assertEquals(listOf("I love olives"), store.search("OLIVE").map { it.text })
        assertEquals(listOf("My sister Priya lives in Leeds"), store.search("living").map { it.text })
        assertTrue(store.search("100%").isEmpty())
        assertTrue(store.search("\" OR 1=1 --").isEmpty())
        assertEquals(1, store.search("", 1).size)
    }

    @Test
    fun exportsEverythingAsJson() = runBlocking {
        store.command("Remember that the sign says \\\"no\\\" & \u00e9clairs cost £2\tnow")
        val memory = store.search("").single()
        val text = memory.text.replace("\\", "\\\\").replace("\"", "\\\"")
        assertEquals(
            "{\"schema\":1,\"exportedAtMs\":${clock.millis()},\"memories\":[\n{\"id\":\"${memory.id}\",\"text\":\"$text\"," +
                "\"createdAtMs\":${memory.createdAtMs},\"updatedAtMs\":${memory.updatedAtMs}}\n]}\n",
            store.exportJson(),
        )
    }

    @Test
    fun deletedMemoriesCannotBeFoundByAnyRoute() = runBlocking {
        store.embedder = LetterEmbedder
        val kept = "My brother Callum lives in Bristol"
        store.learn(kept)
        store.command("Remember that my sister Zephyrine is a glassblower")
        store.command("Remember that Zephyrine keeps her kiln in Todmorden")
        store.catchUp()
        val doomed = store.search("Zephyrine")
        assertEquals(2, doomed.size)
        assertTrue(file.readBytes().holds("Zephyrine"))
        assertTrue(file.readBytes().holds("glassblower"))

        doomed.forEach { store.delete(it.id) }

        for (query in listOf("Zephyrine", "zeph", "glassblower", "glass", "kiln", "Todmorden", "sister", "")) {
            assertTrue(query, store.search(query).all { it.text == kept })
        }
        for (question in listOf("What does Zephyrine do?", "Where does Zephyrine keep her kiln?", "What does my sister do for work?", "Who do I know in Todmorden?", "where is zefirine's kiln")) {
            assertTrue(question, store.recall(question).none { it.text != kept })
        }
        assertEquals("", store.profile())
        assertFalse(store.exportJson().contains("Zephyrine"))
        assertTrue(doomed.none { it.id in store.exportJson() })
        assertTrue(store.command("Forget about Zephyrine") is Outcome.Failed)
        assertTrue(store.command("What do you remember about Zephyrine?")!!.text.startsWith("I don’t remember"))
        // A new fact about her starts afresh, because the link to "sister" went too.
        store.learn("Zephyrine lives in Leeds")
        assertEquals(listOf(kept), texts())

        // Only their ids stay, which say nothing, so that the owner's other device can be told.
        assertEquals(doomed.map { it.id }.toSet(), store.gone())
        assertNothingLeft(traces)
        reopen()
        assertNothingLeft(traces)
        JdbcSql(file).use { sql ->
            for (table in listOf("memories", "vectors", "memory_index")) {
                assertEquals(table, 1L, sql.read("SELECT count(*) FROM $table") { it.long(0) }.single())
            }
            assertEquals(1L, sql.read("SELECT count(DISTINCT memory) FROM people") { it.long(0) }.single())
            assertEquals(listOf("ok"), sql.read("PRAGMA integrity_check") { it.text(0) })
        }
    }

    @Test
    fun whatTheOwnerCannotHaveComesWithFoodAndMedicine() = runBlocking {
        for (text in listOf("I'm allergic to penicillin", "I'm vegetarian", "I'm allergic to walnuts", "I have a stomach ulcer", "My sofa is green")) store.command("Remember that $text")
        for (asked in listOf("Suggest a quick dinner", "What should I cook tonight?", "Give me a recipe for two")) {
            val found = store.recall(asked).map { it.text }
            assertTrue("$asked $found", found.any { "vegetarian" in it } && found.any { "walnuts" in it } && found.none { "sofa" in it || "penicillin" in it })
        }
        val found = store.recall("Is it safe to take ibuprofen?").map { it.text }
        assertTrue("$found", found.any { "ulcer" in it } && found.none { "vegetarian" in it })
        for (asked in listOf("How tall is Everest?", "How long does pasta take to cook?")) assertTrue(asked, store.recall(asked).isEmpty())
    }

    @Test
    fun deletingAmongManyLeavesNothingInTheRawFile() = runBlocking {
        // Enough to split pages and index segments, where old copies could linger.
        for (text in SyntheticMemories(3).make(1500)) store.command("Remember that $text")
        store.command("Remember that my sister Zephyrine is a glassblower with a kiln in Todmorden")
        for (text in SyntheticMemories(4).make(300)) store.command("Remember that $text")
        assertTrue(file.readBytes().holds("Zephyrine"))
        assertTrue(store.command("Forget that Zephyrine is a glassblower")!!.text.startsWith("I’ve forgotten"))
        // Sound codes are too short to look for in the file, where neighbouring index terms could spell them.
        assertNothingLeft(traces.filter { it.length > 6 })
        store.close()
        JdbcSql(file).use { sql ->
            val indexed = sql.read("SELECT term FROM index_terms UNION SELECT term FROM lexicon") { it.text(0) }.toSet()
            assertTrue(indexed.size > 500)
            for (trace in traces) assertFalse(trace, trace in indexed)
        }

        store.deleteAll()
        assertTrue(texts().isEmpty())
        assertNothingLeft(listOf("Bristol", "gardening", "lunch", "Nando", "Aaron"))
        JdbcSql(file).use { sql ->
            for (table in listOf("memories", "people", "vectors", "memory_index", "lexicon", "index_terms")) {
                assertEquals(table, 0L, sql.read("SELECT count(*) FROM $table") { it.long(0) }.single())
            }
        }
    }

    // Words as saved, as indexed and as they sound.
    private val traces = listOf("Zephyrine", "zephyrin", "glassblower", "kiln", "Todmorden", "todmorden", sound("Zephyrine"), sound("Todmorden"))

    private fun assertNothingLeft(words: List<String>) {
        val files = file.parentFile.listFiles { other -> other.name.startsWith(file.name) }!!
        assertEquals(listOf(file.name), files.map { it.name })
        val bytes = file.readBytes()
        for (word in words) assertFalse(word, bytes.holds(word))
    }

    @Test
    fun meaningSearchHelpsOnlyWhenWordsFail() = runBlocking {
        val meanings = ByMeaning(
            "Who fixes our pipes?" to "Dave Hughes is the plumber we use",
            "What's my blood group?" to "nothing",
        )
        store.embedder = meanings
        store.command("Remember that Dave Hughes is the plumber we use")
        store.command("Remember that I love olives")
        assertTrue(store.recall("Who fixes our pipes?").isEmpty())
        store.catchUp()
        assertEquals(listOf("Dave Hughes is the plumber we use"), store.recall("Who fixes our pipes?").map { it.text })
        assertTrue(store.recall("What's my blood group?").isEmpty())
        val asked = meanings.questions
        assertEquals(listOf("I love olives"), store.recall("Do I love olives?").map { it.text })
        store.recall("How are you?")
        store.recall("Set a timer for ten minutes")
        assertEquals("Meaning search ran when it was not needed", asked, meanings.questions)

        store.delete(store.search("plumber").single().id)
        assertTrue(store.recall("Who fixes our pipes?").isEmpty())
    }

    @Test
    fun knowsWhenOneMemoryStandsOut() = runBlocking {
        store.embedder = object : Embedder {
            override val id = "angles"
            private fun at(close: Double) = floatArrayOf(close.toFloat(), kotlin.math.sqrt(1 - close * close).toFloat())
            override suspend fun embed(text: String, isQuestion: Boolean) = at(if (isQuestion) 1.0 else if ("plumber" in text) 0.82 else if ("dentist" in text) 0.79 else 0.7)
        }
        store.command("Remember that the plumber is called Stan")
        store.command("Remember that my bike is green")
        val asked = "Who fixes my pipes?"
        store.catchUp()
        store.recall(asked)
        assertEquals(store.search("plumber").single().id, store.standsOut(asked))
        assertNull("Only for the request that was looked up", store.standsOut("Who else?"))
        store.command("Remember that my dentist is Ana")
        store.catchUp()
        store.recall(asked)
        assertNull("Two are about as near", store.standsOut(asked))
    }

    @Test
    fun aBrokenMeaningModelLeavesKeywordsWorking() = runBlocking {
        store.embedder = object : Embedder {
            override val id = "broken"
            override suspend fun embed(text: String, isQuestion: Boolean): FloatArray = throw IllegalStateException("native text")
        }
        store.learn("My sister Priya is a vet")
        assertEquals(1, store.recall("What does Priya do?").size)
        assertTrue(store.recall("Who looks after animals in my family?").isEmpty())
    }

    @Test
    fun hidesDatabaseErrors() = runBlocking {
        val broken = LongTermMemory({ throw IllegalStateException("secret native detail") }, clock)
        try {
            broken.profile()
            fail()
        } catch (expected: PartFailure) {
            assertEquals("Saraswati couldn’t use its memory just now.", expected.message)
            // With assertions on, coroutines wrap a failure in a copy of itself.
            generateSequence<Throwable>(expected) { it.cause }.forEach { assertEquals("Saraswati couldn’t use its memory just now.", it.message) }
        }
        store.close()
        JdbcSql(file).use { it.run("PRAGMA user_version=99") }
        try {
            store.profile()
            fail()
        } catch (expected: PartFailure) {
            assertTrue(expected.message!!.contains("newer version"))
        }
        JdbcSql(file).use { it.run("PRAGMA user_version=0") }
    }

    @Test
    fun knowsNothingItCannotFindInOtherLanguagesOrSymbols() = runBlocking {
        learnAll("I live in Leeds")
        for (odd in listOf("", " ", "???", "\"", "* OR *", "NEAR(", "words:leeds AND", "你好吗", "\uD83D\uDE00", "a".repeat(5000))) {
            store.recall(odd)
            store.search(odd)
            store.command(odd)
            store.learn(odd)
        }
        assertEquals(listOf("I live in Leeds"), texts())
    }

    @Test
    fun copesWithManyCallersAtOnce() = runBlocking {
        (1..40).map { i ->
            async(Dispatchers.Default) {
                store.command("Remember that shelf $i holds box ${i * 7}")
                store.recall("Where is box ${i * 7}?")
                store.learn("I love snack$i")
            }
        }.awaitAll()
        assertEquals(80, texts().size)
    }
}

/** Finds text in raw bytes, in either encoding SQLite could use. */
internal fun ByteArray.holds(text: String): Boolean {
    if (text.length < 3) return false
    return listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).any { charset ->
        val wanted = text.toByteArray(charset)
        (0..size - wanted.size).any { start -> wanted.indices.all { this[start + it] == wanted[it] } }
    }
}

private object LetterEmbedder : Embedder {
    override val id = "letters"
    override suspend fun embed(text: String, isQuestion: Boolean) =
        FloatArray(26) { letter -> text.count { it.lowercaseChar() == 'a' + letter }.toFloat() }
}

/** Puts chosen questions beside chosen memories, and every other text on its own. */
private class ByMeaning(private vararg val pairs: Pair<String, String>) : Embedder {
    override val id = "pairs"
    var questions = 0
    private val others = mutableMapOf<String, Int>()

    override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
        if (isQuestion) questions++
        val pair = pairs.indexOfFirst { it.first == text || it.second == text }
        val axis = if (pair >= 0) pair else pairs.size + others.getOrPut(text) { others.size }
        return FloatArray(80) { if (it == axis) 1f else 0f }
    }
}
