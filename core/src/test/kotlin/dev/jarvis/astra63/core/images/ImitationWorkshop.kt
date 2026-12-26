package dev.jarvis.astra63.core.images

import java.io.File

/** A model in four parts, written like the list of the real one. The noise is called t9, and t5 is needed again in each step. */
private fun plan(folder: File): Plan = Plan.from(File(folder, "manifest.json").apply {
    writeText(
        """{"externals": [
          {"tensor": "t0", "kind": "tokens", "shape": [1, 77]}, {"tensor": "t1", "kind": "constant", "shape": [1]}, {"tensor": "t2", "kind": "latent", "shape": [1, 4, 64, 64]}],
        "actions": [
          {"model": "graphs/clip0.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t0"}], "outputs": [{"name": "o", "tensor": "t5", "shape": [1, 3]}]},
          {"model": "graphs/scale.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t2"}], "outputs": [{"name": "o", "tensor": "t3", "shape": [1, 4, 64, 64]}]},
          {"model": "graphs/unet-0.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t3"}, {"name": "b", "tensor": "t1"}, {"name": "c", "tensor": "t5"}],
           "outputs": [{"name": "o", "tensor": "t6", "shape": [2]}, {"name": "p", "tensor": "t7", "shape": [1, 4, 64, 64], "aliasOfInput": "a"}]},
          {"model": "graphs/unet-1.tflite", "signature": "s", "inputs": [{"name": "a", "tensor": "t6"}, {"name": "b", "tensor": "t7"}], "outputs": [{"name": "o", "tensor": "t9", "shape": [1, 4, 64, 64]}]}]}""",
    )
})

/** Makes images out of nothing: each part says the same whatever it is given. [others] says what a file of another kind finds. */
internal class ImitationWorkshop(private val others: (file: String, size: Int) -> FloatArray? = { _, _ -> null }) : Workshop {
    class Tried(val file: String, val inputs: Map<String, Any>, val same: Map<String, String>)

    val tried = ArrayList<Tried>()

    override fun run(file: String, signature: String, inputs: List<Map<String, Any>>, outputs: Map<String, Int>, same: Map<String, String>) = inputs.map { one ->
        tried += Tried(file, one, same)
        outputs.mapValues { (_, size) -> others(file, size) ?: FloatArray(size) { if (file == Developer.FILE) (it % 3) / 2f else 0f } }
    }

    override fun close() = Unit
}

/** Paints with the [workshop], and knows only the word "hi". Its plan is written into [folder]. */
internal fun imitationBrush(folder: File, workshop: Workshop) = Brush(plan(folder), ClipWords(mapOf("hi</w>" to 7), mapOf("h i</w>" to 0)), workshop)
