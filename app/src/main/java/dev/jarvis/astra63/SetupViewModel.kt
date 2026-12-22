package dev.jarvis.astra63

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.benchmark.BenchmarkReport
import dev.jarvis.astra63.benchmark.BenchmarkRunner
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.GemmaE4B
import dev.jarvis.astra63.core.ModelDownload
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Operation { Download, Benchmark }

internal data class SetupState(
    val installed: Boolean = false,
    val bytes: Long = 0,
    val operation: Operation? = null,
    val status: String? = null,
    val error: String? = null,
    val report: BenchmarkReport? = null,
)

internal class SetupViewModel(private val app: Application) : AndroidViewModel(app) {
    private val models = ModelDownload(File(app.noBackupFilesDir, "models"), GemmaE4B)
    private val current = MutableStateFlow(
        SetupState(installed = models.installed() != null, bytes = models.downloadedBytes())
    )
    val state = current.asStateFlow()
    private var job: Job? = null

    fun download() = start(Operation.Download) {
        models.fetch { progress ->
            current.update {
                when (progress) {
                    is DownloadProgress.Transferring -> it.copy(bytes = progress.bytes)
                    DownloadProgress.Verifying -> it.copy(status = "Checking the model checksum…")
                }
            }
        }
        current.update { it.copy(status = "Model ready for offline use.") }
    }

    fun benchmark(sustained: Boolean) = start(Operation.Benchmark) {
        val model = models.installed() ?: throw DownloadFailure("Download Gemma 4 E4B first.")
        val result = BenchmarkRunner(app).run(model, sustained) { status ->
            current.update { it.copy(status = status) }
        }
        current.update { it.copy(report = result, status = null) }
    }

    fun cancel() {
        current.update { it.copy(status = "Stopping…") }
        job?.cancel()
    }

    fun export(uri: Uri) {
        val json = current.value.report?.toJson() ?: return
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
                current.update { it.copy(error = "Jarvis couldn’t save the report. Choose a different location.") }
            }
        }
    }

    private fun start(operation: Operation, run: suspend () -> Unit) {
        if (current.value.operation != null) return
        val starting = if (operation == Operation.Download) "Connecting to the model server…" else "Starting benchmark…"
        current.update { it.copy(operation = operation, status = starting, error = null, report = null) }
        job = viewModelScope.launch {
            try {
                run()
            } catch (cancelled: CancellationException) {
                val status = if (operation == Operation.Download) "Download paused. You can resume it." else "Benchmark cancelled."
                current.update { it.copy(status = status) }
                throw cancelled
            } catch (failure: DownloadFailure) {
                showError(failure.message ?: "Jarvis couldn’t prepare the model.")
            } catch (_: LinkageError) {
                showError("This device couldn’t start the on-device runtime.")
            } catch (_: OutOfMemoryError) {
                showError("Gemma 4 E4B ran out of memory. Close other apps before you retry.")
            } catch (_: Exception) {
                val error = when (operation) {
                    Operation.Download -> "The download stopped. Check your connection, then resume."
                    Operation.Benchmark -> "Jarvis couldn’t complete the benchmark. Reopen the app and try the quick test."
                }
                showError(error)
            } finally {
                current.update {
                    it.copy(operation = null, installed = models.installed() != null, bytes = models.downloadedBytes())
                }
            }
        }
    }

    private fun showError(error: String) {
        current.update { it.copy(error = error, status = null) }
    }
}
