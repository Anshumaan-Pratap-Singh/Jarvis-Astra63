package dev.jarvis.astra63.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.learning.LearnedPage
import dev.jarvis.astra63.look.Divide
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ScrollingPage
import dev.jarvis.astra63.look.Sheet
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.look.lastOf
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** @property pages What the search has found, newest first, or null until it has been read. */
internal data class LearnedState(val pages: List<LearnedPage>? = null, val query: String = "", val message: String? = null)

internal class LearnedViewModel(app: Application) : AndroidViewModel(app) {
    private val library = (app as JarvisApp).parts.learning.library
    private val current = MutableStateFlow(LearnedState())
    val state = current.asStateFlow()
    private var searching: Job? = null

    fun open() {
        current.update { LearnedState(pages = it.pages) }
        attempt { find() }
    }

    fun search(query: String) {
        current.update { it.copy(query = query) }
        searching?.cancel()
        searching = attempt {
            delay(150) // Wait for a pause in typing.
            find()
        }
    }

    fun delete(page: LearnedPage) {
        attempt {
            library.remove(page.id)
            find()
            current.update { it.copy(message = "Deleted. Jarvis won’t learn that page again.") }
        }
    }

    private suspend fun find() {
        val pages = library.pages(current.value.query, SHOWN)
        current.update { it.copy(pages = pages) }
    }

    private fun attempt(task: suspend () -> Unit) = viewModelScope.launch {
        try {
            task()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            current.update { it.copy(message = "That didn’t work. Try again later.") }
        }
    }

    companion object {
        const val SHOWN = 100
    }
}

@Composable
internal fun LearnedRoute(learned: LearnedViewModel, back: () -> Unit) {
    val state by learned.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { learned.open() }
    LearnedScreen(state, back, learned::search, learned::delete) { page ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page.url)))
        } catch (_: ActivityNotFoundException) {
            // There is no browser. The address is on the screen.
        }
    }
}

/** Everything that Jarvis learned by itself, with where it is from. */
@Composable
internal fun LearnedScreen(state: LearnedState, back: () -> Unit, search: (String) -> Unit, delete: (LearnedPage) -> Unit, visit: (LearnedPage) -> Unit) {
    var open by remember { mutableStateOf<LearnedPage?>(null) }
    ScrollingPage(
        "What Jarvis learned", back, covered = open != null,
        sheets = {
            val shown = lastOf(open)
            Sheet(open != null, "Page", { open = null }) {
                if (shown != null) {
                    Heading(shown.title, Modifier.padding(top = 6.dp, bottom = 8.dp))
                    Quiet(shown.about())
                    Quiet(shown.url, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
                        Pill("Delete", { open = null; delete(shown) }, Modifier.weight(1f), filled = false)
                        Pill("Open page", { visit(shown) }, Modifier.weight(1.4f))
                    }
                }
            }
        },
    ) {
        WritingLine(state.query, search, "Search what Jarvis learned", Modifier.padding(top = 8.dp), singleLine = true, showLabel = false, hint = "Search")
        state.message?.let { News(it, Modifier.padding(top = 12.dp)) }
        val pages = state.pages ?: return@ScrollingPage
        if (pages.isEmpty()) Quiet(if (state.query.isBlank()) "Nothing yet." else "No matches.", Modifier.padding(top = 20.dp))
        Column(Modifier.padding(top = 8.dp)) { for (page in pages) PageRow(page) { open = page } }
        if (pages.size == LearnedViewModel.SHOWN) Quiet("These are the newest ${pages.size}. Search to find others.", Modifier.padding(top = 20.dp))
    }
}

private fun LearnedPage.about() = "$site, learned ${DateFormat.getDateInstance(DateFormat.LONG).format(Date(learned))}"

@Composable
private fun PageRow(page: LearnedPage, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().gives(source, 0.985f).clickable(source, null, onClickLabel = "Open", role = Role.Button, onClick = open)
            .heightIn(min = 56.dp).padding(vertical = 12.dp),
    ) {
        Text(page.title, style = MaterialTheme.typography.titleMedium)
        Quiet(page.about(), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall)
    }
    Divide()
}
