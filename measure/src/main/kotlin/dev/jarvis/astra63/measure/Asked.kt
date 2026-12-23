package dev.jarvis.astra63.measure

import com.google.gson.Gson
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import java.io.File

/** One prompt to try out, from a file. [examples] are pairs of what is asked and what is answered. */
internal class Trial(val system: String, val examples: List<List<String>>?, val message: String, val aside: Boolean?)

/** Asks every prompt in [file], a JSON list, and writes the answers beside them in the same order. */
internal suspend fun asked(brain: ComputerBrain, file: File, out: File) {
    val answers = Gson().fromJson(file.readText(), Array<Trial>::class.java).map { trial ->
        val answer = StringBuilder()
        val examples = trial.examples.orEmpty().mapIndexed { index, (asked, answered) -> Exchange(index - 100L, asked, answered) }
        val began = System.nanoTime()
        brain.reply(Prompt(0, trial.system, examples, trial.message, aside = trial.aside ?: true)).collect { answer.append(it) }
        println("${(System.nanoTime() - began) / 1_000_000} ms: ${answer.toString().trim().replace("\n", " / ").take(300)}")
        answer.toString()
    }
    out.writeText(Gson().toJson(answers))
}
