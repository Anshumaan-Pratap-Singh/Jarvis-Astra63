package dev.jarvis.astra63.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.learning.LearnedPage
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.lastOf
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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
    BackHandler(open != null) { open = null }
    val list = rememberLazyListState()
    Page(
        "What I learned", "learned", { if (open != null) open = null else back() },
        plates = {
            open?.let { page ->
                Plate("Delete", { open = null; delete(page) }, tall = 64.dp)
                Plate("Open page", { visit(page) }, share = 1.4f, stuff = Stuff.Live, tall = 64.dp)
            }
        },
        above = {
            val shown = lastOf(open)
            Opening(open != null) {
                if (shown != null) ReadingPlate(stuff = Stuff.Solid) {
                    Heading(shown.title)
                    Quiet(shown.about())
                    Quiet(shown.url, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }), list, PaddingValues(bottom = 32.dp)) {
            item {
                WritingPlate(state.query, search, "Search what I learned", Modifier.padding(horizontal = Look.rim), singleLine = true)
                state.message?.let { News(it, Modifier.padding(horizontal = Look.edge).padding(top = 12.dp)) }
                if (state.pages?.isEmpty() == true) Quiet(if (state.query.isBlank()) "Nothing yet." else "No matches.", Modifier.padding(horizontal = Look.edge).padding(top = 20.dp))
                Spacer(Modifier.height(12.dp))
            }
            val pages = state.pages.orEmpty()
            itemsIndexed(pages, key = { _, page -> page.id }) { i, page -> Kept(page.title, page.about(), (i - list.firstVisibleItemIndex).coerceIn(0, 10) + 2, chosen = page == open) { open = page } }
            if (pages.size == LearnedViewModel.SHOWN) item { Quiet("These are the newest ${pages.size}. Search to find others.", Modifier.padding(horizontal = Look.edge).padding(top = 20.dp)) }
        }
    }
}

private fun LearnedPage.about() = "$site, learned ${DateFormat.getDateInstance(DateFormat.LONG).format(Date(learned))}"
