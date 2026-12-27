package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.memory.MemoryCommand.About
import dev.jarvis.astra63.core.memory.MemoryCommand.AboutMe
import dev.jarvis.astra63.core.memory.MemoryCommand.DontSave
import dev.jarvis.astra63.core.memory.MemoryCommand.Forget
import dev.jarvis.astra63.core.memory.MemoryCommand.ForgetEverything
import dev.jarvis.astra63.core.memory.MemoryCommand.ForgetLast
import dev.jarvis.astra63.core.memory.MemoryCommand.Remember
import dev.jarvis.astra63.core.memory.MemoryCommand.RememberLast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestsTest {
    @Test
    fun understandsMemoryCommands() {
        val expected = mapOf(
            "Remember that I live in Leeds" to Remember("I live in Leeds"),
            "Saraswati, please remember I live in Leeds." to Remember("I live in Leeds"),
            "Could you remember for me that I live in Leeds?" to Remember("I live in Leeds"),
            "remember this: the code word is teapot" to Remember("the code word is teapot"),
            "I want you to remember that Tom owes me ten pounds" to Remember("Tom owes me ten pounds"),
            "Keep in mind that I'm vegetarian" to Remember("I'm vegetarian"),
            "Bear in mind I don't eat pork" to Remember("I don't eat pork"),
            "Don't forget my sister's birthday is in May" to Remember("my sister's birthday is in May"),
            "Make a mental note that the bins go out on Thursday" to Remember("the bins go out on Thursday"),
            "Save this: Mum's favourite flowers are peonies" to Remember("Mum's favourite flowers are peonies"),
            "Add to your memory that I drive a Fiat" to Remember("I drive a Fiat"),
            "Remember that" to RememberLast,
            "Please remember this for later" to RememberLast,
            "Forget that I live in Leeds" to Forget("I live in Leeds"),
            "Forget about my sister" to Forget("my sister"),
            "Can you forget what I told you about Tom?" to Forget("Tom"),
            "Forget everything you know about Tom" to Forget("Tom"),
            "Delete the memory about my car" to Forget("my car"),
            "Remove my address from your memory" to Forget("my address"),
            "Erase everything I said about work" to Forget("work"),
            "Stop remembering my shoe size" to Forget("my shoe size"),
            "Forget the fact that I hate olives" to Forget("I hate olives"),
            "Forget that" to ForgetLast,
            "Forget what I just said" to ForgetLast,
            "Forget everything" to ForgetEverything,
            "Wipe your memory" to ForgetEverything,
            "Clear all your memories please" to ForgetEverything,
            "Delete everything you know about me" to ForgetEverything,
            "What do you know about me?" to AboutMe,
            "what do you remember about me" to AboutMe,
            "Tell me everything you know about me" to AboutMe,
            "What have you learned about me so far?" to AboutMe,
            "What's in your memory?" to AboutMe,
            "Do you know anything about me?" to AboutMe,
            "List my memories" to AboutMe,
            "What do you remember about Tom?" to About("Tom", onlyMemory = true),
            "What do you know about Tom?" to About("Tom", onlyMemory = false),
            "What have I told you about work?" to About("work", onlyMemory = true),
            "Don't save this" to DontSave,
            "Please don't remember that, Saraswati." to DontSave,
            "Do not store any of that" to DontSave,
            "That was off the record" to DontSave,
            "Forget I said that" to DontSave,
        )
        for ((said, command) in expected) assertEquals(said, command, memoryCommand(said))
    }

    @Test
    fun asksMemoryOnlyWhenItCouldHelp() {
        val knows = { word: String, _: Boolean -> word in setOf("priya", "tom") }
        for (request in listOf(
            "What's my sister called?", "Where do I live?", "Do you remember what I said about the boiler?", "Does Priya like fish?",
            "Can you tell me when my interview is?", "What did we decide about the boat?", "Tell me about Tom", "How do I usually get to work?",
            "What should I buy Tom for his birthday?", "Remind me what my shoe size is", "Can I eat gluten?",
        )) assertEquals(request, Need.PERSONAL, needFor(request, knows))
        for (request in listOf("Where's the stopcock?", "When is the car's MOT due?", "Which day do the bins go out?", "Write a message for my brother's leaving card")) {
            assertEquals(request, Need.FACT, needFor(request, knows))
        }
        for (request in listOf(
            "Set a timer for ten minutes", "Turn the torch on", "Play my favourite playlist", "Hello", "Tell me a joke", "What can you do?", "How are you?",
            "How do vaccines work?", "What is a coeliac?", "Where is Peru?", "Do cats dream?", "How do I boil an egg?", "Should I take an umbrella?",
            "Is it going to rain?", "What's the weather in Leeds?", "I'm tired", "Thanks", "When is Easter?", "Who are you?", "Do you like music?", "",
        )) assertTrue(request, needFor(request, knows) != Need.PERSONAL)
        for (request in listOf(
            "Set a timer for ten minutes", "Turn the torch on", "Hello", "What can you do?", "How do vaccines work?", "What is a coeliac?", "Where is Peru?",
            "How do I boil an egg?", "Is it going to rain?", "I'm tired", "Thanks",
        )) assertEquals(request, Need.NOTHING, needFor(request, knows))
    }

    @Test
    fun readsTheAnswerToWhichOne() {
        val options = listOf("My sister Priya is a vet", "My sister Priya lives in Leeds", "Priya loves chess")
        for ((answer, index) in listOf("the first one" to 0, "Number two" to 1, "3" to 2, "the last one" to 2, "the one about Leeds" to 1, "the chess one" to 2, "Forget the vet one please" to 0)) {
            assertEquals(answer, Choice.At(index), choiceFrom(answer, options))
        }
        for (answer in listOf("All of them", "both", "Everything", "all three")) assertEquals(answer, Choice.All, choiceFrom(answer, options))
        for (answer in listOf("No", "Never mind", "none of them", "Cancel", "Leave it")) assertEquals(answer, Choice.None, choiceFrom(answer, options))
        for (answer in listOf("Yes", "What's the time?", "Priya", "the fifth one", "Is she a vet?", "Set a timer")) assertNull(answer, choiceFrom(answer, options))
        assertEquals(Choice.At(0), choiceFrom("Yes", options.take(1)))
    }

    @Test
    fun matchesWordsHoweverTheyAreSaid() {
        assertEquals(terms("lives"), terms("living"))
        assertEquals(terms("My mother bought a movie"), terms("my mum buys films"))
        assertEquals(terms("Zoë's café"), terms("zoe cafe"))
        for ((heard, name) in listOf("pria" to "Priya", "zanthe" to "Xanthe", "christoph" to "Krystof", "kathryn" to "Catherine", "jon" to "John", "steven" to "Stephen")) {
            assertTrue(heard, soundAlike(heard, name.lowercase()))
        }
        for ((word, name) in listOf("station" to "stan", "train" to "tarun", "peru" to "priya", "annoyed" to "anna", "rain" to "ryan")) {
            assertTrue(word, !soundAlike(word, name))
        }
    }
}
