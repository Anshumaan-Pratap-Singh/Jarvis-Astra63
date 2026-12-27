package dev.jarvis.astra63.knowledge

import android.content.Context
import com.github.luben.zstd.ZstdInputStream
import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.knowledge.JarvisKnowledge
import dev.jarvis.astra63.core.knowledge.OfflineWikipedia
import dev.jarvis.astra63.core.knowledge.WebSearch
import dev.jarvis.astra63.core.knowledge.WikipediaPacks
import dev.jarvis.astra63.core.learning.Learned
import java.io.File

/** Offline Wikipedia, optional web search and what Jarvis learned by itself, wired for Android. Keep one for the whole app. */
class AndroidKnowledge private constructor(
    val packs: WikipediaPacks,
    val webSearch: WebSearchSettings,
    learned: Learned,
) : Knowledge by JarvisKnowledge(OfflineWikipedia(packs), WebSearch(webSearch::key), learned) {
    constructor(context: Context, learned: Learned) : this(
        WikipediaPacks(File(context.noBackupFilesDir, "wikipedia"), { ZstdInputStream(it) }),
        WebSearchSettings(context),
        learned,
    )
}
