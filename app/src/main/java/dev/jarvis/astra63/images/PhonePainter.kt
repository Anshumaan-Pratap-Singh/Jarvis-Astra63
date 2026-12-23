package dev.jarvis.astra63.images

import android.app.Application
import android.os.Process
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.LiteRtException
import com.google.ai.edge.litert.TensorBuffer
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.images.Brush
import dev.jarvis.astra63.core.images.ClipWords
import dev.jarvis.astra63.core.images.Developer
import dev.jarvis.astra63.core.images.ImageFiles
import dev.jarvis.astra63.core.images.ImageModels
import dev.jarvis.astra63.core.images.Painter
import dev.jarvis.astra63.core.images.Plan
import dev.jarvis.astra63.core.images.Workshop
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Makes images on the phone's processor, so that the graphics chip stays free for the language model and the character. */
internal class PhonePainter(private val app: Application, private val models: ImageModels, private val store: ImageStore) : Painter {
    // Its threads give way to the character and the voice, and those that it starts are like it.
    private val hands = Executors.newSingleThreadExecutor { work ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND / 2)
            work.run()
        }, "painter").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val alone = Mutex()

    /** How long each step of the last image took, for the speed report. */
    @Volatile var stepMs: List<Long> = emptyList()
        private set

    override fun unable(): String? = when {
        models.installed() != null -> null
        models.downloadedBytes() > 0 -> "I can’t make images until their download is finished. You can see how far it is in Settings, under “Making images”."
        else -> "I can’t make images yet. I need a download for it first: open Settings, and then “Making images”."
    }

    override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) = withContext(hands) {
        alone.withLock {
            val files = models.installed() ?: throw PartFailure(unable().orEmpty())
            val steps = ArrayList<Long>()
            try {
                LiteRtWorkshop(files, developer(files), packed()).use { workshop ->
                    var began = System.nanoTime()
                    Brush(Plan.from(files.plan), ClipWords.from(files.pieces), workshop).paint(description, seed) { pixels, _ ->
                        steps += (System.nanoTime() - began) / 1_000_000
                        store.show(name, pixels)
                        show()
                        began = System.nanoTime()
                    }
                }
                store.keep(name)
            } catch (stopped: CancellationException) {
                withContext(NonCancellable) { runCatching { store.keep(name) } }
                throw stopped
            } catch (failure: IOException) {
                throw PartFailure("I couldn’t save the image. Free some storage and try again.", failure)
            } catch (failure: LiteRtException) {
                throw PartFailure("This phone couldn’t run the part that makes images.", failure)
            } catch (failure: LinkageError) {
                throw PartFailure("This phone couldn’t run the part that makes images.", failure)
            } finally {
                // One that was stopped before there was anything to see says nothing about this phone.
                if (steps.isNotEmpty()) stepMs = steps
            }
        }
    }

    /** Forgets what belongs to the download, after it was removed. */
    fun forget() {
        ready.delete()
        packs.deleteRecursively()
    }

    private val ready = File(app.noBackupFilesDir, "images-model/${Developer.FILE}")

    private fun developer(files: ImageFiles): File {
        fun asset(name: String) = app.assets.open("images/$name").use { it.readBytes() }
        Developer(asset("developer.frame"), String(asset("developer.places"))).build(files.developer, ready)
        return ready
    }

    /** Where the processor's own arrangement of the model goes, which more than halves the time of each step. Android may delete it. */
    private val packs = File(app.cacheDir, "images-packed")

    private fun packed(): File? = packs.takeIf { it.isDirectory || app.cacheDir.usableSpace > PACKED_BYTES * 2 }?.apply { mkdirs() }

    companion object {
        /** What [packs] grows to. */
        const val PACKED_BYTES = 900_000_000L
    }
}

/** Runs one part of the model after another, and never has more than one of them in memory. */
private class LiteRtWorkshop(files: ImageFiles, developer: File, private val packed: File?) : Workshop {
    private val places = files.parts + (Developer.FILE to developer)

    override fun run(file: String, signature: String, inputs: Map<String, Any>, outputs: Map<String, Int>, same: Map<String, String>): Map<String, FloatArray> {
        val options = CompiledModel.Options(Accelerator.CPU).apply {
            cpuOptions = CompiledModel.CpuOptions(Processor.threads, null, packed?.let { File(it, "$file.packed").path })
        }
        val buffers = ArrayList<TensorBuffer>()
        val model = CompiledModel.create(places.getValue(file).path, options)
        try {
            val given = inputs.mapValues { (name, value) ->
                model.createInputBuffer(name, signature).also { buffer ->
                    buffers += buffer
                    if (value is LongArray) buffer.writeLong(value) else buffer.writeFloat(value as FloatArray)
                }
            }
            val wanted = outputs.mapValues { (name, _) -> model.createOutputBuffer(name, signature).also { buffers += it } }
            // What is only handed on stays where it is.
            model.run(given, wanted + same.mapValues { (_, input) -> given.getValue(input) }, signature)
            return wanted.mapValues { (name, buffer) -> buffer.readFloat().also { check(it.size == outputs[name]) { "$file gave ${it.size} numbers for $name" } } }
        } finally {
            buffers.forEach { it.close() }
            model.close()
        }
    }

    override fun close() {}
}
