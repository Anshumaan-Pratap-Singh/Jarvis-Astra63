package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that images are made with. [parts] are those of the model itself, by the names that its plan has for them. */
class ImageFiles internal constructor(val parts: Map<String, File>, val pieces: File, val plan: File, val developer: File)

/**
 * SD-Turbo by Stability AI (Stability AI Community License), quantised to 8 bits and cut into parts for phones by
 * frankdu. His last part, which turns what the model works with into an image, isn't among them: it takes most of the time.
 */
private fun turbo(name: String, bytes: Long, sha256: String, folder: String = "") = ModelFile(
    name = name,
    url = "https://huggingface.co/frankdu/SD-Turbo-Mobile-INT8-LiteRT/resolve/ed4632ca6b15d482028d78d5273d1bf099e42656/$folder$name",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download, so that images can be made on the phone. */
class ImageModels(private val folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): ImageFiles? = set.installed()?.let { here ->
        ImageFiles(files.zip(here).filter { (file, _) -> file.name.endsWith(".tflite") }.associate { (file, on) -> file.name to on }, here[here.size - 3], here[here.size - 2], here[here.size - 1])
    }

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
        val files = listOf(
            turbo("clip0-submod_0.tflite", 67_484_832L, "21fb1a5400adb2a342dd0b582071405c3cc104bf3cd66509f794d22d788ebd98", "graphs/"),
            turbo("unet-submod_4.tflite", 67_090_352L, "f165446cd1b0fe0cea080fd87f4faa2244447b551c0ba15cd1ee4712f636cc57", "graphs/"),
            turbo("unet-submod_2.tflite", 67_089_632L, "24b8565874a35858507b06ef150fcabaa356f07ecb92563c432065868e156be4", "graphs/"),
            turbo("unet-submod_13.tflite", 66_696_256L, "d8ea0e19bc5c351c68ee385be6ff0330d546e8050af0267d0b13aea428bee6c3", "graphs/"),
            turbo("unet-submod_1.tflite", 66_252_416L, "6f8417cdfdd7c1aaf77a42cfac52f7197bfa76b8ef77b5fd4ae211a415dc3590", "graphs/"),
            turbo("unet-submod_8.tflite", 65_750_864L, "d0ac70ce4df0f04d6665661e416bfa7053643cf1f4d996ef4c81b732d453c38e", "graphs/"),
            turbo("unet-submod_9.tflite", 65_383_856L, "c1d5bcf50fa0b80a7bd46ecf1e9af83595a850bd9c6916e9820a7f14990dea04", "graphs/"),
            turbo("clip0-submod_1.tflite", 64_876_752L, "0d3d02a205fc32de2fe1ad621bc710f3046807aa42e1cd29342156c258c0ccd7", "graphs/"),
            turbo("unet-submod_6.tflite", 64_056_160L, "ac67e7662348fee1f21419333aebb1713fc380ec29cf5d3f34123dd6ca1b6f6b", "graphs/"),
            turbo("clip0-submod_3.tflite", 63_806_000L, "cc576f30adf44661856319afc0a911ffbc4853c62f9809fc08b017f07e629f01", "graphs/"),
            turbo("clip0-submod_4.tflite", 63_806_000L, "3355326c0273a49002c7014c0f0db9a1f8706809e0d50c63e8e5225411a50b9e", "graphs/"),
            turbo("clip0-submod_2.tflite", 63_805_760L, "de5bef6f9ccbfcc54e7b54365ac9be700f3896be728184b1258df7f0e45977ea", "graphs/"),
            turbo("unet-submod_12.tflite", 62_952_208L, "932d4b5fc1341b54625348034ac69506e5716f3f2874522b9d12468f4e75ebd9", "graphs/"),
            turbo("unet-submod_3.tflite", 62_464_560L, "e13993ff92a8b722ec3ca75ea33460d1b82fccc36b8f3e3bced5d1a9fee4d01b", "graphs/"),
            turbo("unet-submod_5.tflite", 62_436_416L, "278e4973d7bec329e3fe434c346ac4a15280987d95be697ec079bcb78204f16f", "graphs/"),
            turbo("unet-submod_0.tflite", 60_591_472L, "425e22800d93d9db1567bfa8f12f1edeafae9f8954fbdc4a3f1aacf5132b0ed0", "graphs/"),
            turbo("unet-submod_11.tflite", 55_421_024L, "8008a79dd3d036b45e5bc12a8db107358a9e6034aa83e6a2545b572880d45949", "graphs/"),
            turbo("unet-submod_10.tflite", 53_947_344L, "fa3cc95f4433c6726fc696d0019efc0eeb5d324c5ba1322bc064a99f037e5a36", "graphs/"),
            turbo("unet-submod_7.tflite", 52_589_008L, "52819d3c5e5cfc5a9870499a5782d145f904cdb5f555ead9155e6297ea5d6d47", "graphs/"),
            turbo("clip0-submod_5.tflite", 21_247_232L, "ba66a71b66d36170b6be1729c6b4380ac6103c415f8ae5ac61891b1d2ca79507", "graphs/"),
            // Depth Anything V2 Small (Apache-2.0), converted for phones by Google, says how far away everything in an image is.
            ModelFile(
                name = "depth_anything_v2_small_wi8_afp32.tflite",
                url = "https://huggingface.co/litert-community/depth-anything-v2-small/resolve/3bcf9458f0491af76e60346ab3cd2d2cd4bbc566/tflite/depth_anything_v2_small_wi8_afp32.tflite",
                bytes = 27_733_680L,
                sha256 = "f74509422e4a9270a354b249a9193abdd4903354be63701262238a7f4b869611",
            ),
            turbo("bpe.json", 2_115_726L, "843593bef8ca3df6bc39431f8aacfe3f4b1b7d970671a4fb457e5c7e4fa453d2", "tokenizer0/"),
            turbo("manifest.json", 30_032L, "e9a7cba97b9a3945d2b10da2edba0f5e8f45361ac1ed741dea881b47b4ebd110"),
            // TAESD by Ollin Boer Bohan (MIT) does what the missing part does, in a twentieth of the time.
            ModelFile(
                name = "taesd_decoder.safetensors",
                url = "https://huggingface.co/madebyollin/taesd/resolve/614f76814bbe30edbe2e627ace1c2234c81a2c0e/taesd_decoder.safetensors",
                bytes = 4_895_612L,
                sha256 = "f0fb51dd10d41c26612c070fa0b52ea0215a5ff90792134b4971109dd713c019",
            ),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
