package dev.jarvis.astra63.knowledge

import android.content.Context
import com.github.luben.zstd.ZstdInputStream
import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.knowledge.TavilySearch
import dev.jarvis.astra63.core.knowledge.JarvisKnowledge
import dev.jarvis.astra63.core.knowledge.OfflineWikipedia
import dev.jarvis.astra63.core.knowledge.WikipediaPacks
import java.io.File

/** Offline Wikipedia and optional web search, wired for Android. Keep one for the whole app. */
class AndroidKnowledge private constructor(
    val packs: WikipediaPacks,
    val webSearch: WebSearchSettings,
) : Knowledge by JarvisKnowledge(OfflineWikipedia(packs), TavilySearch(webSearch::key)) {
    constructor(context: Context) : this(
        WikipediaPacks(File(context.noBackupFilesDir, "wikipedia"), { ZstdInputStream(it) }),
        WebSearchSettings(context),
    )
}
