package dev.jarvis.astra63.chat

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.rises
import dev.jarvis.astra63.visual.PictureView

/**
 * Every picture that he has drawn in this chat, the newest first. Touching one brings it back to life below its name.
 *
 * @param entries What was said, with or without pictures.
 */
@Composable
internal fun PicturesScreen(entries: List<ChatEntry>, pictureOf: (ChatEntry) -> Picture?, back: () -> Unit, opened: Long? = null) {
    val drawn = entries.filter { it.picture != null }.asReversed()
    var open by rememberSaveable { mutableStateOf(opened) }
    val list = rememberLazyListState()
    LaunchedEffect(open) {
        // The whole of it needs the room below its name.
        val at = drawn.indexOfFirst { it.id == open }
        if (at > 0 && open != opened) list.animateScrollToItem(at)
    }
    Page("Pictures", Living.Pictures.key, back) {
        if (drawn.isEmpty()) return@Page Quiet(
            "What I draw for you is kept here. Ask me to show you a heart, the Eiffel Tower or the slope of x squared.",
            Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 12.dp), MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
        )
        LazyColumn(Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }), list, PaddingValues(start = Look.rim, end = Look.rim, bottom = 28.dp)) {
            itemsIndexed(drawn, key = { _, entry -> entry.id }) { i, entry ->
                val shows = open == entry.id
                ChoicePlate(entry.request, shows, { open = if (shows) null else entry.id }, whenSaid(entry.atMs), Modifier.rises((i + 1).coerceAtMost(9)))
                Opening(shows) { remember(entry.id) { pictureOf(entry) }?.let { PictureView(it, Modifier.padding(top = 6.dp, bottom = 22.dp)) } }
            }
        }
    }
}
