package dev.jarvis.astra63

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.benchmark.BenchmarkReport
import dev.jarvis.astra63.benchmark.BenchmarkRunner
import dev.jarvis.astra63.benchmark.runtimeCache
import dev.jarvis.astra63.benchmark.toJson
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.LocalModel
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Operation(val starting: String, val stopped: String, val failed: String) {
    Download(
        "Connecting to the model server…",
        "Download paused. You can resume it.",
        "The download stopped. Check your connection, then resume.",
    ),
    Benchmark(
        "Starting the test…",
        "Test cancelled.",
        "Saraswati couldn’t complete the test. Reopen the app and test one model at a time.",
    ),
    Delete("Deleting the model…", "Deletion stopped.", "Saraswati couldn’t delete the model."),
}

internal data class ModelState(val model: LocalModel, val installed: Boolean, val bytes: Long)

internal data class SetupState(
    val models: List<ModelState>,
    val selectedId: String,
    val operation: Operation? = null,
    /** The model that the current operation is working on. */
    val busyId: String? = null,
    val status: String? = null,
    val error: String? = null,
    val reports: List<BenchmarkReport> = emptyList(),
) {
    val selected get() = models.first { it.model.id == selectedId }
}

internal class SetupViewModel(private val app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val downloads = parts.downloads
    private val wanted = (app as JarvisApp).downloads
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        SetupState(
            models = readModels(),
            selectedId = settings.getString(SELECTED, null)
                ?.takeIf { saved -> JarvisModels.any { it.id == saved } } ?: JarvisModels.first().id,
        )
    )
    val state = current.asStateFlow()
    private var job: Job? = null

    private fun readModels() = JarvisModels.map {
        val files = downloads.getValue(it.id)
        ModelState(it, installed = files.installed() != null, bytes = files.downloadedBytes())
    }

    fun select(model: LocalModel) {
        if (current.value.operation != null) return
        settings.edit().putString(SELECTED, model.id).apply()
        current.update { it.copy(selectedId = model.id) }
    }

    fun download() = downloadEach(listOf(current.value.selected.model))

    fun downloadAll() = downloadEach(current.value.models.filterNot { it.installed }.map { it.model })

    private fun downloadEach(models: List<LocalModel>) = start(Operation.Download) {
        wanted.during(models.first().name, models.map(::nameOf).toSet()) { downloadNow(models) }
    }

    private fun nameOf(model: LocalModel) = "model:${model.id}"

    /** Goes on with the models that were wanted when Android or the connection stopped the download. */
    suspend fun carryOn() {
        val running = job
        if (running?.isActive == true) return running.join()
        val missing = JarvisModels.filter { nameOf(it) in wanted.wanted && downloads.getValue(it.id).installed() == null }
        wanted.forget(wanted.wanted.filter { name -> name.startsWith("model:") && missing.none { nameOf(it) == name } })
        if (missing.isEmpty()) return
        downloadEach(missing)
        job?.join()
    }

    /** The owner closed Jarvis. A download goes on, but a test would only drain the battery. */
    fun leave() {
        if (current.value.operation == Operation.Benchmark) cancel()
    }

    private suspend fun downloadNow(models: List<LocalModel>) {
        for (model in models) {
            current.update { it.copy(busyId = model.id, status = "Downloading ${model.name}…") }
            downloads.getValue(model.id).fetch { progress ->
                if (progress is DownloadProgress.Transferring) wanted.report(model.name, progress.bytes, model.file.bytes)
                current.update { state ->
                    when (progress) {
                        is DownloadProgress.Transferring -> state.copy(models = state.models.map {
                            if (it.model.id == model.id) it.copy(bytes = progress.bytes) else it
                        })
                        DownloadProgress.Verifying -> state.copy(status = "Checking the ${model.name} checksum…")
                    }
                }
            }
            wanted.forget(listOf(nameOf(model)))
            current.update { it.copy(models = readModels()) }
        }
        current.update { it.copy(status = "Ready for offline use.") }
    }

    fun delete() = start(Operation.Delete) {
        val model = current.value.selected.model
        wanted.forget(listOf(nameOf(model)))
        parts.brain.unload()
        downloads.getValue(model.id).delete()
        withContext(Dispatchers.IO) { runtimeCache(parts.prepared, model).deleteRecursively() }
        current.update { it.copy(status = "${model.name} deleted.") }
    }

    fun quickTest() = benchmark(listOf(current.value.selected.model), sustained = false)

    fun compare() = benchmark(current.value.models.filter { it.installed }.map { it.model }, sustained = false)

    fun sustainedTest() = benchmark(listOf(current.value.selected.model), sustained = true)

    private fun benchmark(models: List<LocalModel>, sustained: Boolean) = start(Operation.Benchmark) {
        current.update { it.copy(reports = emptyList()) }
        parts.brain.unload() // Two models would not fit in memory.
        for (model in models) {
            val file = downloads.getValue(model.id).installed() ?: throw DownloadFailure("Download ${model.name} first.")
            current.update { it.copy(busyId = model.id) }
            val report = BenchmarkRunner(app, parts.prepared).run(model, file, sustained) { status ->
                current.update { it.copy(status = status) }
            }
            // Keep finished reports if a later model fails or the owner cancels.
            current.update { it.copy(reports = it.reports + report) }
        }
        current.update { it.copy(status = null) }
    }

    fun cancel() {
        current.update { it.copy(status = "Stopping…") }
        job?.cancel()
    }

    fun export(uri: Uri) {
        val json = current.value.reports.ifEmpty { return }.toJson()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = app.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("No output stream")
                    output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
                current.update { it.copy(status = "Benchmark report saved.", error = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                current.update { it.copy(error = "Saraswati couldn’t save the report. Choose a different location.") }
            }
        }
    }

    private fun start(operation: Operation, run: suspend () -> Unit) {
        if (current.value.operation != null) return
        current.update { it.copy(operation = operation, status = operation.starting, error = null) }
        job = viewModelScope.launch {
            try {
                run()
            } catch (cancelled: CancellationException) {
                current.update { it.copy(status = operation.stopped) }
                throw cancelled
            } catch (failure: DownloadFailure) {
                showError(failure.message ?: operation.failed)
            } catch (_: LinkageError) {
                showError("This device couldn’t start the on-device runtime.")
            } catch (_: OutOfMemoryError) {
                showError("The model ran out of memory. Close other apps before you retry.")
            } catch (_: Exception) {
                showError(operation.failed)
            } finally {
                current.update { it.copy(operation = null, busyId = null, models = readModels()) }
            }
        }
    }

    private fun showError(error: String) {
        current.update { it.copy(error = error, status = null) }
    }

    private companion object {
        const val SELECTED = "selected_model"
    }
}
