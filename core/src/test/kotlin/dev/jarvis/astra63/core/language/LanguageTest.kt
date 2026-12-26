package dev.jarvis.astra63.core.language

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageTest {
    @Test fun `a sentence shows its language`() {
        val said = mapOf(
            Language.Hindi to listOf("आज मौसम कैसा है?", "मुझे कल सुबह सात बजे जगा देना", "mujhe ek kahani batao", "tum kaise ho", "नमस्ते", "Brahma के बारे में बताओ"),
            Language.Spanish to listOf("¿Cuál es la capital de Australia?", "hola", "Dime qué hora es"),
            Language.French to listOf("Quelle est la capitale de l'Australie ?", "Cinq plus quatre font neuf, et c'est tout.", "Raconte-moi une histoire avec un chat", "Bonjour"),
            Language.German to listOf("Wie ist das Wetter heute?", "Erzähl mir bitte eine Geschichte über einen Hund"),
            Language.Italian to listOf("Qual è la capitale della Francia? Dimmi di più", "Dimmi come si dice questo."), Language.Portuguese to listOf("Você pode me contar uma história?"),
            Language.Russian to listOf("Какая сегодня погода?"), Language.Ukrainian to listOf("Яка сьогодні погода в Києві?"), Language.Arabic to listOf("ما هي عاصمة أستراليا؟"),
            Language.Japanese to listOf("今日の天気はどうですか。"), Language.Korean to listOf("오늘 날씨 어때요?"),
        )
        for ((language, all) in said) for (text in all) assertEquals(text, language, languageOf(text))
    }

    @Test fun `English stays English`() {
        for (text in listOf(
            "What's the weather in San Francisco?", "Tell me about Brahma", "What does ब्रह्मा mean?", "Set a timer for ten minutes", "Who was Leonardo da Vinci?", "Play Despacito",
            "How do I say thank you in Hindi?", "Blink", "Yes", "Draw y = x²", "", "42", "Is a La Niña a kind of El Niño?", "Tell me about the Tour de France", "Who are you?", "Die Hard", "Sum 3 and 4", "me too", "y + y", "x² + y² is y times y",
        )) assertNull(text, languageOf(text))
    }

    /** The first one was once read out in French, because "plus" is a French word too. */
    @Test fun `sums and prices stay English`() {
        val said = listOf(
            "5 plus 4 is 9 because 5 plus 4 equals 9.", "5 plus 4 equals 9.", "2 plus 3 plus 4", "What's 2 plus 3 plus 4 plus 5?", "2 plus 2, plus 5.", "C plus plus and C sharp",
            "He has $13 because 2 plus 5 plus 3.25 plus 2 plus .4 plus .35 equals 13.", "The bulbs come 2 per pack.", "At 100 pounds per day per person,", "kilometres per hour or metres per second",
            "Kim met Ben.", "We met Van at the door.", "10 minus 4 minus 3 is 3.", "Come, 2 per car.", "5 times 4 times 3",
        )
        for (text in said) {
            assertNull(text, languageOf(text))
            // A piece of speech may be cut anywhere.
            val words = text.split(' ')
            for (length in 1..words.size) for (some in words.windowed(length)) some.joinToString(" ").let { assertNull(it, languageOf(it)) }
        }
    }

    @Test fun `an answer can be asked for in a language`() {
        assertEquals(Language.Hindi, languageAskedFor("Tell me a story in Hindi"))
        assertEquals(Language.French, languageAskedFor("Can you translate good morning into french?"))
        assertNull(languageAskedFor("How many people speak Hindi?"))
        assertNull(languageAskedFor("What is the German word for cat?"))
    }

    @Test fun `a reply keeps its language through short pieces`() {
        val tongue = Tongue()
        assertEquals(Language.Hindi, tongue.of("आज मौसम अच्छा है।"))
        assertEquals(Language.Hindi, tongue.of("28°."))
        assertNull(tongue.of("The weather is good today."))
        assertEquals(Language.Spanish, tongue.of("Hoy es un buen día para ti."))
        tongue.begin()
        assertNull(tongue.of("28°."))
    }
}
