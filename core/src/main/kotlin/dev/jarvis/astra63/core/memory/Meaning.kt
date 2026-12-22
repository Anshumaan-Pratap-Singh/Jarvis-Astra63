package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.ModelFile
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Places text so that similar meanings sit close together. Runs on the phone. */
interface Embedder {
    /** Changes with the model, so positions from different models are never compared. */
    val id: String

    /** Every result has the same length. */
    suspend fun embed(text: String, isQuestion: Boolean): FloatArray
}

/** EmbeddingGemma 2, text only. Apache-2.0, and downloadable without an account. */
val MeaningModel = ModelFile(
    name = "embeddinggemma-2-text-270m.litertlm",
    url = "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/resolve/" +
        "9be6e8b90982095dc05c2bd162e4b954ee4dbac7/embeddinggemma-2-text-270m.litertlm",
    bytes = 164_626_432L,
    sha256 = "2d079ee2f6f066b1f368e8d7c819f55214eaef1d0513b312321901f30ab286fb",
)

/** One signed byte per number: a quarter of the space, with no visible change in ranking. */
internal fun pack(vector: FloatArray): ByteArray {
    val largest = vector.maxOf { abs(it) }.takeIf { it > 0 } ?: return ByteArray(vector.size)
    return ByteArray(vector.size) { (vector[it] / largest * 127).roundToInt().toByte() }
}

/** How close two meanings are, from -1 to 1. */
internal fun closeness(first: ByteArray, second: ByteArray): Double {
    if (first.size != second.size) return -1.0
    var product = 0
    var firstSquares = 0
    var secondSquares = 0
    for (i in first.indices) {
        val a = first[i].toInt()
        val b = second[i].toInt()
        product += a * b
        firstSquares += a * a
        secondSquares += b * b
    }
    if (firstSquares == 0 || secondSquares == 0) return -1.0
    return product / (sqrt(firstSquares.toDouble()) * sqrt(secondSquares.toDouble()))
}

/** Invented questions, each with the one memory that answers it. */
private val examples = listOf(
    "Who should I ring about the leaking tap?" to "Our plumber is called Reg",
    "What does my brother do for a living?" to "My brother is a tree surgeon",
    "Which foods make me poorly?" to "Prawns bring me out in a rash",
    "Where did I leave the ladder?" to "I lent the ladder to next door",
    "When am I seeing the dentist?" to "My check-up is on 4 March",
    "What do I like to read?" to "I'm hooked on detective stories",
    "How do I get to the office?" to "I take the number nine bus to work",
    "What's my daughter called?" to "I named my little girl Juno",
    "What am I frightened of?" to "Heights make me panic",
    "What did we do for our anniversary?" to "We spent our wedding anniversary in Venice",
    "Which team do I follow?" to "I've had a Rovers season ticket for years",
    "What time do I go to bed?" to "I'm usually asleep by ten",
)

/**
 * The closeness that a wrong memory can reach by chance, measured on the phone with the real model instead
 * of guessed. Only memories closer than this count as relevant. When the model cannot tell right answers
 * from wrong ones, the floor rises and meaning search simply finds nothing.
 */
internal suspend fun Embedder.measureFloor(): Double {
    val questions = examples.map { pack(embed(it.first, isQuestion = true)) }
    val answers = examples.map { pack(embed(it.second, isQuestion = false)) }
    var floor = 0.0
    for (i in questions.indices) for (j in answers.indices) {
        if (i != j) floor = maxOf(floor, closeness(questions[i], answers[j]))
    }
    return floor
}
