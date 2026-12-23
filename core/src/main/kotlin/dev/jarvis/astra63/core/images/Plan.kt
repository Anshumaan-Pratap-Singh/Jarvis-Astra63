package dev.jarvis.astra63.core.images

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** What goes into a part of the model or comes out of it. [tensor] is what it is called in the whole model, and [name] in this part. */
class Port(val name: String, val tensor: String, val size: Int, val same: String?)

/**
 * One file of the model, which is cut up so that a phone never needs all of it at once.
 *
 * @property same In [outputs], the input that the part only hands on, and must not be given a place of its own.
 */
class Part(val file: String, val signature: String, val inputs: List<Port>, val outputs: List<Port>)

/**
 * In which order the parts of the model run, as its own list says.
 *
 * @property reading They read the description.
 * @property looking They look at a noisy image and say what in it is noise. They run once for each step.
 * @property words What the first of them needs, with [time] and [canvas] for those that look, and [noise] is what they say.
 */
class Plan(val reading: List<Part>, val looking: List<Part>, val words: String, val time: String, val canvas: String, val noise: String) {
    companion object {
        fun from(file: File): Plan {
            val all = JsonParser.parseString(file.readText()).asJsonObject
            val sizes = HashMap<String, Int>()
            fun JsonObject.of(name: String) = get(name).asString
            fun JsonObject.numbers() = getAsJsonArray("shape").fold(1) { size, side -> size * side.asInt }
            val outside = all.getAsJsonArray("externals").map { it.asJsonObject }
            for (one in outside) sizes[one.of("tensor")] = one.numbers()
            val parts = all.getAsJsonArray("actions").map { it.asJsonObject }.map { action ->
                val inputs = action.getAsJsonArray("inputs").map { it.asJsonObject }.map { Port(it.of("name"), it.of("tensor"), sizes.getValue(it.of("tensor")), null) }
                val outputs = action.getAsJsonArray("outputs").map { it.asJsonObject }.map { port ->
                    Port(port.of("name"), port.of("tensor"), port.numbers(), port.get("aliasOfInput")?.asString).also { sizes[it.tensor] = it.size }
                }
                Part(action.of("model").substringAfter('/'), action.of("signature"), inputs, outputs)
            }
            fun called(start: String) = parts.filter { it.file.startsWith(start) }
            val looking = called("unet")
            return Plan(
                called("clip"), looking, outside.first { it.of("kind") == "tokens" }.of("tensor"), outside.first { it.of("kind") == "constant" }.of("tensor"),
                called("scale").single().outputs.single().tensor, looking.last().outputs.first().tensor,
            )
        }
    }
}
