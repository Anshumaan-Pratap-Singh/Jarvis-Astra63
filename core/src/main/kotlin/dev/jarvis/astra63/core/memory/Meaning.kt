package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.ModelFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Places text so that similar meanings sit close together. Runs on the phone. */
interface Embedder {
    /** Changes with the model, so positions from different models are never compared. */
    val id: String

    /** How close a memory must be to a wide question to be read without asking the language model. Every model has its own scale. */
    val near: Double get() = 0.76

    /** The same for a question about the owner. It is lower, because the language model looks at what is found. */
    val likely: Double get() = 0.72

    /** The same for a question that may well be about the world instead. */
    val certain: Double get() = 0.8

    /** How close two memories must be for the language model to be asked whether they belong together. */
    val alike: Double get() = 0.72

    /** Every result has the same length. */
    suspend fun embed(text: String, isQuestion: Boolean): FloatArray
}

/** Memories and notes are both searched for one question, so [embedder] places that question only once. */
class AskedOnce(private val embedder: Embedder) : Embedder by embedder {
    private val lock = Mutex()
    private var last: Pair<String, FloatArray>? = null

    override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
        if (!isQuestion) return embedder.embed(text, false)
        return lock.withLock { last?.takeIf { it.first == text }?.second ?: embedder.embed(text, true).also { last = text to it } }
    }
}

/** Where the owner's question lies, or null when the model fails or takes longer than the owner should wait. */
internal class Asking {
    // A native model ignores cancellation, so a slow one is left to finish here.
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun place(embedder: Embedder?, request: String): ByteArray? {
        embedder ?: return null
        val asked = background.async { runCatching { pack(embedder.embed(request, isQuestion = true)) }.getOrNull() }
        return withTimeoutOrNull(MEANING_MS) { asked.await() }
    }

    private companion object {
        const val MEANING_MS = 800L
    }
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

/** A place with its length worked out once, for comparing it with many others. */
internal class Place(val numbers: ByteArray) {
    private val length = length(0)
    private val rest = length(HEAD)

    private fun length(from: Int): Double {
        var squares = 0L
        for (i in from until numbers.size) squares += numbers[i] * numbers[i]
        return sqrt(squares.toDouble())
    }

    /** The same as [dev.jarvis.astra63.core.memory.closeness]. */
    fun closeness(other: Place): Double = closeness(other, -1.0)

    /** Like the other one, but it stops early, with -1, when the first numbers show already that it can't be [least] or more. */
    fun closeness(other: Place, least: Double): Double {
        val mine = numbers
        val theirs = other.numbers
        val lengths = length * other.length
        if (mine.size != theirs.size || lengths == 0.0) return -1.0
        val head = minOf(HEAD, mine.size)
        var product = 0
        for (i in 0 until head) product += mine[i] * theirs[i]
        if (product + rest * other.rest < least * lengths - ROUNDING) return -1.0
        for (i in head until mine.size) product += mine[i] * theirs[i]
        return product / lengths
    }

    private companion object {
        const val HEAD = 64
        const val ROUNDING = 0.001
    }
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
