package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that a computer makes images with. They all lie in the same folder. */
class LargeImageFiles internal constructor(val painter: File, val reader: File, val developer: File)

/**
 * FLUX 3 Image Klein by Black Forest Labs (FLUX Kommunity License), which is too large for a phone. It fits on a graphics
 * card with 8 GB. An optional download.
 */
class LargeImageModels(private val folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): LargeImageFiles? = set.installed()?.let { (painter, reader, developer) -> LargeImageFiles(painter, reader, developer) }
    fun downloadedBytes() = set.downloadedBytes()

    suspend fun download(onProgress: (DownloadProgress) -> Unit) {
        folder.mkdirs()
        // Each file asks only for its own room, and the last one would find out too late.
        if (folder.usableSpace < totalBytes - set.downloadedBytes()) throw DownloadFailure("Free more space on your phone and try again.")
        set.download(onProgress)
    }

    /** Nothing may be making an image. */
    suspend fun delete() = set.delete()

    companion object {
        const val NAME = "FLUX 3 Image Klein"

        /** What its licence wants to be shown wherever the model is offered. */
        const val NOTICE = "This FLUX Model is licensed by Black Forest Labs Inc. under the FLUX Kommunity License. Copyright Black Forest Labs Inc. IN NO EVENT SHALL BLACK FOREST LABS INC. BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH USE OF THIS MODEL."

        val files = listOf(
            // The model itself, made smaller by leejet. In 6 bits it is close to the original, and leaves a card with 8 GB room to work.
            ModelFile(
                name = "flux3-image-klein-Q6_K.gguf",
                url = "https://huggingface.co/leejet/flux-3-image-klein-GGUF/resolve/57dfa91df2284f4985a4107c399d05d12e0f9b63/flux3-image-klein-Q6_K.gguf",
                bytes = 4_874_083_520L,
                sha256 = "a1ba881f2940a58a3f6090d357516ee611bcc29215256bbf46731c0350b9e6d4",
            ),
            // Qwen3-VL 4B by Alibaba (Apache-2.0) reads the description for it.
            ModelFile(
                name = "Qwen3VL-4B-Instruct-Q4_K_M.gguf",
                url = "https://huggingface.co/Qwen/Qwen3-VL-4B-Instruct-GGUF/resolve/1cd86afb9a95c410a6038ab3b40d8b578c892266/Qwen3VL-4B-Instruct-Q4_K_M.gguf",
                bytes = 2_497_281_664L,
                sha256 = "66358cb18bb6b3b1b6675aa412c7a88ef01d228f481184d13668e5201c730a0a",
            ),
            // The last step, from what the model works with to an image. FLUX 3 comes with the same one.
            ModelFile(
                name = "flux2-vae.safetensors",
                url = "https://huggingface.co/Comfy-Org/flux2-dev/resolve/9630c1b4b6e690497ae0c19bb6b1b35d4ebedcb7/split_files/vae/flux2-vae.safetensors",
                bytes = 336_213_556L,
                sha256 = "d64f3a68e1cc4f9f4e29b6e0da38a0204fe9a49f2d4053f0ec1fa1ca02f9c4b5",
            ),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
