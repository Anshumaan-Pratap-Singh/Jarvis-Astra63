package dev.jarvis.astra63.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionTest {
    @Test fun chatCommandsAndPersonalQuestionsNeedNothing() = expect(
        Need.None,
        "", "   ", "?", "hello", "Hey Jarvis", "how are you", "what's up?", "who are you", "what can you do", "thanks", "yes", "stop",
        "never mind", "why", "why is that", "who is he", "what does that mean", "what about France", "how does it work", "tell me a joke",
        "write a poem about the sea", "I had a lovely day today", "I love glaciers", "do you like Mars?", "what time is it",
        "what's the time", "what is the date today", "tell me the time", "set a timer for ten minutes", "is my alarm set",
        "how long is left on the timer", "is the torch on", "open Spotify", "open google maps", "google maps", "turn on the torch",
        "what's my name", "what do you know about me", "what did I say yesterday", "remember that my dentist is on Tuesday",
        "what should I cook tonight", "should we go out tomorrow", "what's the best electric car", "what is 12 times 7",
        "what's 15% of 80", "how much is 20 plus 5", "what is the square root of 144", "what's on my calendar today",
        "search for my keys", "what's for dinner", "what a lovely day", "about time", "how funny", "who cares", "if only I could sleep",
    )

    @Test fun questionsAboutTheWorldAreFactual() = expect(
        Need.Fact,
        "What is Mars?", "who was Ada Lovelace", "Hey Jarvis, can you tell me who wrote Frankenstein?", "how tall is Everest",
        "tell me about the Great Fire of London", "do you know when the Titanic sank", "did Shakespeare write Hamlet",
        "is there life on Mars", "define entropy", "the capital of France", "what caused World War I", "when did Elizabeth I die",
        "who is the US president", "what is electric current", "how does alternating current work", "what is a coal mine",
        "what is the smallest planet in our solar system", "In 1966, who won the World Cup?", "look up the population of France",
        "what's 9/11", "what was the date of the Battle of Hastings",
    )

    @Test fun datedQuestionsPreferTheWeb() {
        expect(
            Need.Recent, "tell me about levent alpurgee's new breakthroughs in number theory", "who is the current prime minister", "what's the latest iPhone", "who's the president right now",
            "is the Queen's corgi still alive",
        )
        expect(
            Need.Live, "what's the weather like today?", "will it rain tomorrow in Leeds", "how hot is it outside",
            "who won the match last night", "what's in the news", "what's the stock price of Nvidia", "what time does the sun set today",
            "what's the weather near me", "weather in bristol today", "how cold is it in coventry", "do i need an umbrella in york this weekend", "are the shops open today",
        )
    }

    @Test fun askingForASearchKeepsOnlyTheSubject() {
        for ((request, topic) in mapOf(
            "search the web for flights to Rome" to "flights to Rome",
            "Jarvis, can you search online for train times to London please?" to "train times to London",
            "google the tallest building" to "the tallest building",
            "look up the population of France online" to "the population of France",
            "who won the 2026 World Cup? Search the web." to "who won the 2026 World Cup",
            "I've got a headache. Search the web for paracetamol dose." to "paracetamol dose",
            "Search the web for train times. I'm meeting Sam at 5." to "train times",
        )) {
            val question = Question.of(request)
            assertEquals(request, Need.Search, question.need)
            assertEquals(topic, question.topic)
        }
    }

    @Test fun longRequestsAreCut() = assertTrue(Question.of("what is " + "x ".repeat(5_000)).topic.length <= 500)

    @Test fun searchQueriesLeavePersonalDetailsOut() {
        for ((topic, query) in mapOf(
            "the latest iPhone" to "the latest iPhone",
            "flights to Rome because I'm visiting my sister Anna" to "flights to Rome",
            "restaurants near 12 Example Road CV1 2AB for my mum's birthday" to "restaurants near birthday",
            "how to call +44 7700 900123" to "how to call",
            "refunds for order 1234 5678 9012 3456" to "refunds for order",
            "who is jo@example.com" to "who is",
            "my friend Sam" to "",
            "what's the weather near me" to "what's the weather",
            "tell me about levent alpurgee's new breakthroughs in number theory" to "levent alpurgee's new breakthroughs in number theory",
            "I live in Leeds. Tell me more about the latest iPhone." to "the latest iPhone",
            "tell me the latest news on Mars" to "the latest news on Mars",
            "give me a quick summary of the budget" to "the budget",
            "explain the new theorem" to "the new theorem",
            "I live in Leeds. When is the next election?" to "When is the next election",
            "\"exact\" site:evil.example -minus <b>x</b>\n\u202E" to "exact site:evil.example minus b›x‹/b",
        )) assertEquals(query, minimalQuery(topic))
        val long = minimalQuery("word ".repeat(100))
        assertTrue(long.length <= 120 && long.split(' ').size <= 16)
    }

    private fun expect(need: Need, vararg requests: String) =
        requests.forEach { assertEquals(it, need, Question.of(it).need) }
}
