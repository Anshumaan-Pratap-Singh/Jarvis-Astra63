package dev.jarvis.astra63.settings

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Divide
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.Sheet
import dev.jarvis.astra63.look.Title
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.underEdge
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

/** What the owner can do with the memories. */
internal class MemoryCalls(
    val back: () -> Unit = {},
    val search: (String) -> Unit = {},
    val edit: (id: String, text: String) -> Unit = { _, _ -> },
    val delete: (String) -> Unit = {},
    val deleteAll: () -> Unit = {},
    val export: () -> Unit = {},
)

/** Connects the memories to the phone. */
@Composable
internal fun MemoryRoute(memories: MemoryViewModel, back: () -> Unit) {
    val state by memories.state.collectAsState()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) memories.export(uri)
    }
    LaunchedEffect(Unit) { memories.search("") }
    MemoryScreen(
        state,
        MemoryCalls(back, memories::search, memories::edit, memories::delete, memories::deleteAll) { export.launch("jarvis-memories.json") },
    )
}

@Composable
internal fun MemoryScreen(state: MemoryState, calls: MemoryCalls, opened: Memory? = null) {
    var open by remember { mutableStateOf(opened) }
    var deletingAll by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    Page(
        calls.back, covered = open != null || deletingAll,
        sheets = {
            val memory = lastOf(open)
            var text by remember(memory?.id) { mutableStateOf(memory?.text.orEmpty()) }
            Sheet(open != null, "Memory", { open = null }) {
                Heading("Change this memory", Modifier.padding(top = 6.dp, bottom = 14.dp))
                WritingLine(
                    text, { text = it }, "Memory", showLabel = false, maxLines = 8,
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(12.dp)) {
                    Pill("Delete", { open = null; memory?.let { calls.delete(it.id) } }, Modifier.weight(1f), filled = false)
                    Pill(
                        "Save", { open = null; memory?.let { calls.edit(it.id, text) } }, Modifier.weight(1.4f),
                        enabled = text.isNotBlank() && text != memory?.text,
                    )
                }
            }
            Ask(
                deletingAll, "Delete every memory?", "Jarvis will forget everything it has learned about you. You can’t undo this.",
                "Delete everything", { deletingAll = false }, calls.deleteAll,
            )
        },
    ) { end ->
        LazyColumn(
            Modifier.fillMaxSize().underEdge { if (list.firstVisibleItemIndex > 0) 1_000f else list.firstVisibleItemScrollOffset.toFloat() },
            list, PaddingValues(start = Look.edge, end = Look.edge, bottom = end.calculateBottomPadding() + 32.dp),
        ) {
            item {
                Title("What Jarvis remembers")
                WritingLine(
                    state.query, calls.search, "Search your memories", Modifier.padding(top = 8.dp), singleLine = true,
                    showLabel = false, hint = "Search",
                )
                state.message?.let { News(it, Modifier.padding(top = 8.dp)) }
                if (state.found.isEmpty()) {
                    Quiet(
                        if (state.query.isBlank()) "Nothing yet. Say “remember that…” or just chat." else "No matches.",
                        Modifier.padding(top = 20.dp),
                    )
                }
            }
            items(state.found, key = { it.id }) { memory -> MemoryRow(memory.text) { open = memory } }
            if (state.found.isNotEmpty()) item {
                FlowRow(
                    Modifier.padding(top = 28.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp),
                ) {
                    Pill("Save a copy", calls.export, filled = false)
                    Pill("Delete everything", { deletingAll = true }, filled = false)
                }
            }
        }
    }
}

@Composable
private fun MemoryRow(text: String, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column {
        Text(
            text,
            Modifier.fillMaxWidth().gives(source, 0.985f)
                .clickable(source, null, onClickLabel = "Change or delete", role = Role.Button, onClick = open)
                .heightIn(min = 56.dp).padding(vertical = 14.dp),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
        )
        Divide()
    }
}
