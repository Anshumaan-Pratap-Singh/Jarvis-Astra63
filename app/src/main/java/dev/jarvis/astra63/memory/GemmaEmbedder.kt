package dev.jarvis.astra63.memory

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import dev.jarvis.astra63.core.memory.Embedder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * EmbeddingGemma 2 on the processor, so it never competes with the language model for the GPU. Loads on
 * first use. [close] frees its memory, and the next use loads it again.
 */
internal class GemmaEmbedder(private val model: File, private val cache: File) : Embedder, AutoCloseable {
    override val id = "embeddinggemma-2-text-270m/$DIMENSIONS"
    private val lock = Any()
    private var engine: EmbeddingEngine? = null

    override suspend fun embed(text: String, isQuestion: Boolean): FloatArray = withContext(Dispatchers.Default) {
        // The wording the model card sets out for matching a question to a passage.
        val prompt = (if (isQuestion) "task: search result | query: " else "title: none | text: ") + text.trim().take(MAX_CHARACTERS)
        synchronized(lock) {
            (engine ?: load()).computeEmbedding(
                listOf(InputData.Text(prompt)), EmbeddingOptions(normalize = true, outputSize = DIMENSIONS),
            ).embedding
        }
    }

    private fun load(): EmbeddingEngine {
        cache.mkdirs()
        return EmbeddingEngine(EmbeddingEngineConfig(modelPath = model.path, backend = Backend.CPU(), cacheDir = cache.path))
            .also {
                it.initialize()
                engine = it
            }
    }

    /** Waits for any text in progress, so call it away from the main thread. */
    override fun close() = synchronized(lock) {
        engine?.close()
        engine = null
    }

    private companion object {
        const val DIMENSIONS = 256
        const val MAX_CHARACTERS = 500
    }
}
