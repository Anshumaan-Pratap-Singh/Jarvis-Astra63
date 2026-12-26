package dev.jarvis.astra63

import android.content.Context
import java.io.File

/**
 * Where the runtimes keep what they prepare from the models on the first start, which can take over a minute. From then on a
 * model is ready within seconds. It isn't in the cache folder, which Android and the phone's cleaner empty, because then the
 * next start would take as long as the first. Whoever deletes a model deletes what belongs to it here.
 */
internal fun prepared(context: Context) = File(context.noBackupFilesDir, "prepared").also { keep(context.cacheDir, it) }

/** Moves what earlier versions kept in the [cache] into [kept]. */
internal fun keep(cache: File, kept: File) {
    for (name in listOf("litert", "meaning", "images-packed")) {
        val old = File(cache, name)
        if (!old.exists()) continue
        kept.mkdirs()
        if (File(kept, name).exists() || !old.renameTo(File(kept, name))) old.deleteRecursively()
    }
}
