package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.images.LargeImageFiles
import dev.jarvis.astra63.core.images.LargeImageModels
import dev.jarvis.astra63.core.images.Painter
import dev.jarvis.astra63.core.link.Easel
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.desktop.Jarvis.Companion.onPc
import dev.jarvis.astra63.droid.content.SharedPreferences
import dev.jarvis.astra63.droid.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How much work goes into an image. */
internal enum class Finish(val title: String, val side: Int, val steps: Int) {
    /** 16 steps are what its makers recommend. */
    Best("Best", 1024, 16),
    Quick("Quicker", 768, 8),
}

internal data class PaintingState(
    val here: Boolean = false,
    /** How much of the download has arrived, while it is on its way. */
    val coming: Long? = null,
    val checking: Boolean = false,
    val finish: Finish = Finish.Best,
    /** The graphics card, once it is known, and an empty text when there is none that would do. */
    val card: String? = null,
    /** An image is being made. */
    val busy: Boolean = false,
    /** How long the last one took. */
    val seconds: Int? = null,
)

/**
 * Makes images with stable-diffusion.cpp, which lies next to the app as a program of its own. If it fails, he goes on, and what
 * it had of the graphics card is free again after each image.
 *
 * @param withCard Runs something that needs the graphics card for itself.
 * @param trial Makes tiny images, and also without a graphics card. Only for finding out whether it works.
 * @param program What makes the images, if it is there.
 */
internal class Painting(
    folder: File, private val settings: SharedPreferences, private val scope: CoroutineScope, private val tell: (String?) -> Unit,
    private val withCard: suspend (suspend () -> Unit) -> Unit = { it() }, private val trial: Boolean = false,
    private val program: () -> File? = ::imageProgram,
) : Painter, Easel {
    private val place = File(folder, "images-model")
    private val models = LargeImageModels(place)
    val images = PcImages(File(folder, "images"))
    private val current = MutableStateFlow(PaintingState(finish = Finish.entries.find { it.name == settings.getString(FINISH, null) } ?: Finish.Best))
    val state = current.asStateFlow()
    private val alone = Mutex()
    private var download: Job? = null

    init {
        scope.launch { look() }
    }

    private suspend fun look() {
        val here = withContext(Dispatchers.IO) { models.installed() != null }
        current.update { it.copy(here = here) }
        if (here && current.value.card == null) {
            val card = withContext(Dispatchers.IO) { program()?.let(::cardOf) }
            Log.i("Painting", "Images are made on: ${card?.ifEmpty { "nothing" }}")
            current.update { it.copy(card = card) }
        }
    }

    // ---- The download ----

    fun begun() = models.downloadedBytes()

    /** Goes on where it stopped the last time. */
    fun get() {
        if (download?.isActive == true) return
        tell(null)
        current.update { it.copy(coming = begun(), checking = false) }
        download = scope.launch {
            try {
                models.download { progress ->
                    current.update { if (progress is DownloadProgress.Transferring) it.copy(coming = progress.bytes, checking = false) else it.copy(checking = true) }
                }
                look()
            } catch (failure: IOException) {
                tell(failure.message.orEmpty().onPc())
            } finally {
                current.update { it.copy(coming = null, checking = false) }
            }
        }
    }

    fun pause() {
        download?.cancel()
    }

    fun remove() {
        scope.launch {
            try {
                alone.withLock { models.delete() }
            } catch (failure: IOException) {
                tell(failure.message.orEmpty().onPc())
            }
            look()
        }
    }

    fun finish(finish: Finish) {
        settings.edit().putString(FINISH, finish.name).apply()
        current.update { it.copy(finish = finish) }
    }

    // ---- The images ----

    override fun unable(): String? = when {
        program() == null -> "This version of me can’t make images."
        !current.value.here -> if (begun() > 0) "I can’t make images until the download for it is finished. You can see how far it is under “Images”." else "I can’t make images yet. I need a download for it first: open “Images”."
        current.value.card == "" && !trial -> NO_CARD
        else -> null
    }

    override fun ready() = unable() == null

    override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) {
        var last: ByteArray? = null
        try {
            make(description, seed) { png, pixels ->
                last = png
                images.show(name, pixels)
                show()
            }
        } finally {
            // What there is stays when the owner stops it.
            last?.let { png ->
                withContext(NonCancellable + Dispatchers.IO) {
                    try {
                        images.keep(name, png)
                    } catch (failure: IOException) {
                        throw PartFailure("I couldn’t save it. Free some storage and try again.", failure)
                    }
                }
            }
        }
    }

    /** For a phone. Nothing of it stays here. */
    override suspend fun paint(description: String, seed: Long, show: suspend (ByteArray) -> Unit) = make(description, seed) { png, _ -> jpegOf(png)?.let { show(it) } }

    /** @param show Gets the file and its points each time there is more to see. The last ones are the finished image. */
    private suspend fun make(description: String, seed: Long, show: suspend (ByteArray, Pixels) -> Unit) = alone.withLock {
        unable()?.let { throw PartFailure(it) }
        val files = models.installed() ?: throw PartFailure(unable().orEmpty())
        val program = checkNotNull(program())
        current.update { it.copy(busy = true) }
        try {
            withCard {
                val finish = current.value.finish
                val began = System.nanoTime()
                withContext(Dispatchers.IO) {
                    val command = commandOf(program, files, seed, if (trial) 256 else finish.side, if (trial) 4 else finish.steps)
                    try {
                        run(command, description, show)
                    } catch (_: TooLittleRoom) {
                        // Other programs use the card too. In pieces it needs far less of it at once, and takes longer.
                        try {
                            run(command + listOf("--max-vram", "3"), description, show)
                        } catch (failure: TooLittleRoom) {
                            throw PartFailure("Your graphics card has too little free memory for that. Close games and other large programs, or choose “Quicker” under “Images”.", failure)
                        }
                    }
                }
                val took = ((System.nanoTime() - began) / 1_000_000_000).toInt()
                Log.i("Painting", "$finish took $took s")
                current.update { it.copy(seconds = took) }
            }
        } finally {
            current.update { it.copy(busy = false) }
        }
    }

    /** Every name is short and plain, because the program may not understand the letters in the owner's. */
    private fun commandOf(program: File, files: LargeImageFiles, seed: Long, side: Int, steps: Int) = listOf(
        program.path, "--diffusion-model", files.painter.name, "--llm", files.reader.name, "--vae", files.developer.name, "--prompt-file", "$DESK/$WISH",
        "--cfg-scale", "1", "--sampling-method", "euler", "--steps", "$steps", "-W", "$side", "-H", "$side", "--seed", "${seed and 0x7fffffff}",
        "--preview", "proj", "--preview-path", "$DESK/$ROUGH", "--output", "$DESK/$DONE", "--disable-image-metadata", "--log-level", "warn",
    )

    private suspend fun run(command: List<String>, description: String, show: suspend (ByteArray, Pixels) -> Unit) {
        val desk = File(place, DESK).apply { deleteRecursively() }
        if (!desk.mkdirs()) throw PartFailure("I couldn’t save it. Free some storage and try again.")
        val rough = File(desk, ROUGH)
        val done = File(desk, DONE)
        val said = File(desk, "said.txt")
        try {
            File(desk, WISH).writeText(description)
            val process = try {
                start(command, said)
            } catch (failure: IOException) {
                throw PartFailure(BROKEN, failure)
            }
            try {
                var seen = 0L
                while (process.isAlive) {
                    delay(LOOKS_MS)
                    val changed = rough.lastModified()
                    if (changed == seen) continue
                    // While it is being written it can't be read, and the next look will do.
                    val png = try { rough.readBytes() } catch (_: IOException) { continue }
                    if (!whole(png)) continue
                    show(png, pixelsOf(png) ?: continue)
                    seen = changed
                }
            } finally {
                end(process)
            }
            val png = if (process.exitValue() == 0 && done.isFile) done.readBytes() else null
            val pixels = png?.let(::pixelsOf)
            if (pixels == null) {
                // Only the program's own complaints, and never what the owner wanted to see.
                val why = said.readText().lines().filter { it.startsWith("[E]") || it.startsWith("[W]") }.filter { description !in it }.takeLast(12).joinToString("\n")
                Log.w("Painting", "It ended with ${process.exitValue()}\n$why")
                throw if (Regex("memory|alloc", RegexOption.IGNORE_CASE) in why) TooLittleRoom() else PartFailure(BROKEN)
            }
            if (pixels.isBlank()) {
                Log.w("Painting", "The image is blank")
                throw PartFailure("The image came out blank. An update of your graphics card’s driver may help.")
            }
            show(png, pixels)
        } finally {
            withContext(NonCancellable) { desk.deleteRecursively() }
        }
    }

    private fun start(command: List<String>, said: File): Process {
        val builder = ProcessBuilder(command).directory(place).redirectErrorStream(true).redirectOutput(said)
        builder.redirectInput(ProcessBuilder.Redirect.from(File(if (onWindows) "NUL" else "/dev/null")))
        return builder.start().also { running = it }
    }

    private fun end(process: Process) {
        process.destroyForcibly()
        // Windows keeps the files of a program locked until it is really gone.
        process.waitFor(5, TimeUnit.SECONDS)
        running = null
    }

    companion object {
        private const val FINISH = "images_finish"
        private const val LOOKS_MS = 250L
        private const val DESK = "desk"
        private const val WISH = "wish.txt"
        private const val ROUGH = "rough.png"
        private const val DONE = "done.png"
        const val NO_CARD = "I need a graphics card with Vulkan to make images, and I can’t find one here. An update of its driver may help."
        private const val BROKEN = "The part of me that makes images stopped. An update of your graphics card’s driver may help. More about it is in problems.txt."

        /** It mustn't go on painting after he has been closed. */
        @Volatile private var running: Process? = null

        init {
            Runtime.getRuntime().addShutdownHook(Thread { running?.destroyForcibly() })
        }

        /** The name of the first real graphics card, or an empty text when [program] finds none. Null when it couldn't look. */
        fun cardOf(program: File): String? = if (onWindows && !vulkan()) "" else try {
            val process = ProcessBuilder(program.path, "--list-devices").redirectErrorStream(true).start()
            val lines = process.inputStream.bufferedReader().readLines()
            if (process.waitFor() != 0) Log.w("Painting", "It can't list the graphics cards, and ended with ${process.exitValue()}")
            lines.map { it.split('\t') }.firstOrNull { it.size == 2 && it[0].startsWith("Vulkan") }?.get(1)?.trim().orEmpty()
        } catch (failure: IOException) {
            Log.w("Painting", "It doesn't start", failure)
            null
        }
    }
}

/** What Windows needs to reach a graphics card this way comes with the card's driver. Without it, it would show its own message. */
private fun vulkan() = (listOf("${System.getenv("SystemRoot")}\\System32") + System.getenv("PATH").orEmpty().split(';')).any { File(it, "vulkan-1.dll").isFile }

/** Whether a PNG file has its last part. Without it, it is still being written. */
private fun whole(png: ByteArray) = png.size > 12 && String(png, png.size - 8, 4, Charsets.ISO_8859_1) == "IEND"

private class TooLittleRoom : Exception()

/** Some drivers count wrong and leave every point the same. */
internal fun Pixels.isBlank(): Boolean {
    fun light(colour: Int) = (colour shr 16 and 255) + (colour shr 8 and 255) + (colour and 255)
    val lights = (colours.indices step 97).map { light(colours[it]) }
    return lights.max() - lights.min() < 12
}
