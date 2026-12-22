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

/** Everyday sentences that make up a crowd to stand out from while there are few real memories. */
private val crowd = listOf(
    "Our plumber is called Reg", "My brother is a tree surgeon", "Prawns bring me out in a rash", "I lent the ladder to next door",
    "My check-up is on 4 March", "I'm hooked on detective stories", "I take the number nine bus to work", "My little girl is called Juno",
    "Heights make me panic", "We spent our anniversary in Venice", "I've had a season ticket for years", "I'm usually asleep by ten",
    "The spare fuses are in the biscuit tin", "The car needs new tyres", "I paid ninety pounds for the desk", "We moved house in the snow",
    "My favourite season is spring", "Aunt Jo makes her own jam", "The dog is frightened of fireworks", "I'm learning to juggle",
)

/** The crowd as [embedder] places it, worked out once. */
internal class Crowd(private val embedder: Embedder) {
    private var placed: List<ByteArray>? = null

    suspend fun closenessTo(question: ByteArray): List<Double> =
        (placed ?: crowd.map { pack(embedder.embed(it, isQuestion = false)) }.also { placed = it }).map { closeness(question, it) }

    fun isOf(other: Embedder) = other === embedder
}

/**
 * The few candidates that stand far apart from everything else, best first. A fixed closeness would mean
 * something different for every model, and would let in more chance matches as the history grows.
 */
internal fun <T> standouts(candidates: List<Pair<T, Double>>, crowd: List<Double>, distance: Double): List<T> {
    val sorted = candidates.sortedByDescending { it.second }
    val rest = sorted.drop(LEADERS).map { it.second } + crowd
    val middle = rest.average()
    val spread = sqrt(rest.sumOf { (it - middle) * (it - middle) } / rest.size).coerceAtLeast(0.01)
    val apart = sorted.takeWhile { (it.second - middle) / spread >= distance }
    // Twenty solicitors all fit "Which solicitor did we use?", so none of them is the answer.
    return if (apart.size > LEADERS) emptyList() else apart.map { it.first }
}

/** At most this many memories can join by meaning. They are not part of the crowd. */
private const val LEADERS = 3
