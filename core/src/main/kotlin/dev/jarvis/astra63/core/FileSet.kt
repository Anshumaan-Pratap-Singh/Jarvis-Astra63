package dev.jarvis.astra63.core

import java.io.File

/** Several pinned files that are only useful together, downloaded as if they were one. */
class FileSet(private val files: List<ModelFile>, download: (ModelFile) -> ModelDownload) {
    private val downloads = files.map(download)

    /** In the order they were given, or null until every one is here. */
    fun installed(): List<File>? = downloads.map { it.installed() ?: return null }

    /** Includes finished files and the part of an interrupted one. */
    fun downloadedBytes(): Long = files.indices.sumOf(::bytesOf)

    /** Resumes where it stopped. Transferred bytes count towards the size of the whole set. */
    suspend fun download(onProgress: (DownloadProgress) -> Unit): List<File> {
        for ((index, download) in downloads.withIndex()) {
            val others = files.indices.sumOf { if (it == index) 0 else bytesOf(it) }
            download.fetch {
                onProgress(if (it is DownloadProgress.Transferring) DownloadProgress.Transferring(others + it.bytes) else it)
            }
        }
        return checkNotNull(installed())
    }

    /** Close whatever uses the files first. */
    suspend fun delete() = downloads.forEach { it.delete() }

    private fun bytesOf(index: Int) = if (downloads[index].installed() != null) files[index].bytes else downloads[index].downloadedBytes()
}
