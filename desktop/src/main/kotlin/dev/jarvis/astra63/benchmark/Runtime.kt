package dev.jarvis.astra63.benchmark

import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import dev.jarvis.astra63.core.LocalModel
import java.io.File

/** What every model can have before it at once. */
internal const val CONTEXT_TOKENS = 2048

internal fun speculation(drafting: Boolean) =
    SpeculativeDecodingConfig(if (drafting) SpeculativeDecodingMode.ADAPTIVE else SpeculativeDecodingMode.OFF)

/** Where the runtime keeps compiled files for one model. */
internal fun runtimeCache(cacheDir: File, model: LocalModel) = File(cacheDir, "litert/${model.id}")
