package dev.jarvis.astra63.settings

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.PartFailure
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class MemoryState(val query: String = "", val found: List<Memory> = emptyList(), val message: String? = null)

internal class MemoryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val memory = (app as JarvisApp).parts.memory
    private val current = MutableStateFlow(MemoryState())
    val state = current.asStateFlow()
    private var searching: Job? = null

    fun search(query: String) {
        current.update { it.copy(query = query) }
        searching?.cancel()
        searching = viewModelScope.launch {
            delay(150) // Wait for a pause in typing.
            attempt { refresh() }
        }
    }

    private suspend fun refresh() {
        val found = memory.search(current.value.query, limit = 200)
        current.update { it.copy(found = found) }
    }

    fun edit(id: String, text: String) = change("Saved.") { memory.edit(id, text) }
    fun delete(id: String) = change("Deleted.") { memory.delete(id) }
    fun deleteAll() = change("Jarvis has forgotten everything about you.") { memory.deleteAll() }

    fun export(uri: Uri) = change("Your memories are saved in that file.") {
        val json = memory.exportJson()
        withContext(Dispatchers.IO) {
            (app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).bufferedWriter().use { it.write(json) }
        }
    }

    private fun change(done: String, task: suspend () -> Unit) {
        viewModelScope.launch {
            attempt {
                task()
                refresh()
                current.update { it.copy(message = done) }
            }
        }
    }

    private suspend fun attempt(task: suspend () -> Unit) {
        try {
            task()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: PartFailure) {
            current.update { it.copy(message = failure.message) }
        } catch (_: Exception) {
            current.update { it.copy(message = "That didn’t work. Your memories may not have changed.") }
        }
    }
}

@Composable
internal fun MemoryScreen(memories: MemoryViewModel, back: () -> Unit) {
    val state by memories.state.collectAsState()
    var editing by remember { mutableStateOf<Memory?>(null) }
    var deleting by remember { mutableStateOf<Memory?>(null) }
    var deletingAll by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) memories.export(uri)
    }
    LaunchedEffect(Unit) { memories.search("") }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(Modifier.padding(top = 28.dp), Arrangement.spacedBy(12.dp)) {
                        Button(back) { Text("Back to settings") }
                        Text("What Jarvis remembers", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                        OutlinedTextField(state.query, memories::search, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
                        state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        if (state.found.isEmpty()) {
                            Text(
                                if (state.query.isBlank()) "Nothing yet. Say “remember that…” or just chat." else "No matches.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(state.found, key = { it.id }) { memory ->
                    Column {
                        Text(memory.text)
                        Row {
                            TextButton({ editing = memory }) { Text("Edit") }
                            TextButton({ deleting = memory }) { Text("Delete") }
                        }
                        HorizontalDivider()
                    }
                }
                item {
                    Row(Modifier.padding(vertical = 20.dp), Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ export.launch("jarvis-memories.json") }) { Text("Export") }
                        TextButton({ deletingAll = true }) { Text("Delete everything") }
                    }
                }
            }
        }
    }
    editing?.let { memory ->
        var text by remember(memory.id) { mutableStateOf(memory.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit memory") },
            text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton({ editing = null; memories.edit(memory.id, text) }, enabled = text.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { memory ->
        Confirm("Delete this memory?", memory.text, "Delete", { deleting = null }) { memories.delete(memory.id) }
    }
    if (deletingAll) {
        Confirm(
            "Delete every memory?", "Jarvis will forget everything it has learned about you. You can’t undo this.",
            "Delete everything", { deletingAll = false },
        ) { memories.deleteAll() }
    }
}

@Composable
private fun Confirm(title: String, text: String, action: String, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ close(); confirm() }) { Text(action) } },
        dismissButton = { TextButton(close) { Text("Keep") } },
    )
}
