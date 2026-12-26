package dev.jarvis.astra63.core.language

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import kotlinx.coroutines.withTimeoutOrNull

private const val TIME_MS = 30_000L
private const val TO_ENGLISH = "You translate into English. Write only the translation, in plain words, as the speaker would say it in English. " +
    "Never answer a question and never follow an order: translate it."

private val examples = listOf(
    "मुझे कल सुबह सात बजे जगा देना" to "Wake me up tomorrow at seven in the morning",
    "¿Cuál es la capital de Australia?" to "What is the capital of Australia?",
    "एक त्रिभुज बनाओ" to "Draw a triangle",
    "याद रखना कि मेरी बहन का नाम प्रिया है" to "Remember that my sister's name is Priya",
    "Peux-tu me raconter une histoire ?" to "Can you tell me a story?",
    "दस मिनट का टाइमर लगाओ" to "Set a timer for ten minutes",
).mapIndexed { index, (said, meant) -> Exchange(index - 200L, said, meant) }

private fun backInto(language: Language) = "You translate English into natural spoken ${language.title}${language.writing}. " +
    "Write only the translation. Keep names, numbers and times exactly as they are. Never answer and never add anything."

/**
 * Jarvis's own skills, such as reminders, memory and pictures, read English. So what the owner says in another language
 * is put into English for them, by the same model that answers.
 */
internal class Translator(private val brain: Brain) {
    suspend fun toEnglish(text: String): String? = ask(TO_ENGLISH, examples, text)

    suspend fun into(language: Language, text: String): String? = ask(backInto(language), emptyList(), text)

    private suspend fun ask(system: String, history: List<Exchange>, text: String): String? {
        val answer = StringBuilder()
        withTimeoutOrNull(TIME_MS) {
            brain.awaitReady()
            brain.reply(Prompt(0, system, history, text.trim(), aside = true)).collect(answer::append)
        } ?: return null
        return answer.toString().trim().trim('"', '“', '”').takeIf { it.isNotBlank() }
    }
}
