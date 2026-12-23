package dev.jarvis.astra63.chat

import android.widget.Button
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Behind
import dev.jarvis.astra63.look.High
import dev.jarvis.astra63.look.HisPart
import dev.jarvis.astra63.look.HisPlace
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Said
import dev.jarvis.astra63.look.Sentence
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.rises
import dev.jarvis.astra63.look.travels

/** What the owner can do in the menu. */
internal class MenuCalls(
    val back: () -> Unit = {},
    val openEarlier: () -> Unit = {},
    val openMemories: () -> Unit = {},
    val openModels: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val setSpeaks: (Boolean) -> Unit = {},
    val clear: () -> Unit = {},
)

/** How the names of the places are called on the way to them. */
internal object Ways {
    const val MEMORIES = "memories"
    const val MODELS = "models"
    const val SETTINGS = "settings"
}

/**
 * Where everything else is: a few very large words, each with how it stands right now. The one that is touched goes along
 * and becomes the name of the place that it leads to.
 *
 * @param memories How many memories and notes there are, or null until they have been counted.
 */
@Composable
internal fun MenuScreen(state: ChatState, memories: Int?, calls: MenuCalls, clearing: Boolean = false) {
    var clear by remember { mutableStateOf(clearing) }
    HisPart("idle", Mood.Idle, aside = true)
    Box(Modifier.fillMaxSize()) {
        Behind(clear) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val short = maxHeight < 620.dp
                val wide = maxWidth > maxHeight * 1.2f && maxHeight < 520.dp
                val words: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier) {
                        // The words stand on the plates, where the thumb is, and he has the room that is left.
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true), Arrangement.Bottom) {
                            val all = listOfNotNull(
                                Way("Earlier", state.entries.size.toString(), null, calls.openEarlier).takeIf { state.entries.isNotEmpty() },
                                Way("Memories", memories?.toString(), Ways.MEMORIES, calls.openMemories),
                                Way("Models", state.chosen?.name ?: "None yet", Ways.MODELS, calls.openModels),
                                Way("Settings", null, Ways.SETTINGS, calls.openSettings),
                            )
                            all.forEachIndexed { i, way -> WayWord(way, i, low = wide) }
                            Row(Modifier.fillMaxWidth().padding(horizontal = Look.rim).padding(top = 14.dp)) {
                                val said = if (state.speaks) Said("I say my answers ", "out loud") else Said("I give my answers ", "in writing")
                                Sentence(said, open = false, back = false, order = all.size, onClick = { calls.setSpeaks(!state.speaks) }) {}
                            }
                        }
                        Plates(Modifier.padding(horizontal = Look.rim).padding(top = 10.dp, bottom = Look.rim)) {
                            Plate("Back", calls.back, share = 1.4f, stuff = Stuff.Solid, tall = High)
                            Plate("Clear chat", { clear = true }, enabled = state.entries.isNotEmpty() && !state.busy, tall = High)
                        }
                    }
                }
                if (wide) Row(Modifier.fillMaxSize()) {
                    HisPlace(Modifier.weight(1f).fillMaxHeight().padding(vertical = 16.dp)) { wide, high -> minOf(wide * 0.45f, high / 2) }
                    words(Modifier.weight(1.4f).fillMaxHeight())
                } else Box(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                    // Half behind the words, at the side where they end.
                    HisPlace(Modifier.align(Alignment.TopEnd).padding(top = 8.dp).fillMaxWidth(0.84f).fillMaxHeight(if (short) 0.26f else 0.42f)) { wide, high -> minOf(wide, high) / 2 }
                    words(Modifier.fillMaxSize())
                }
            }
        }
        Ask(clear, "Clear this chat?", "This deletes the whole conversation from your phone. You can’t undo it.", "Clear chat", { clear = false }, calls.clear)
    }
}

/** @property key What the word is called where it leads to, if it goes along. */
private class Way(val name: String, val stands: String?, val key: String?, val go: () -> Unit)

@Composable
private fun WayWord(way: Way, order: Int, low: Boolean) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    // The word gives way to the side that it leads to.
    val shift by animateFloatAsState(if ((pressed || focused) && !Look.still) 1f else 0f, Look.settle(), label = "shift")
    FlowRow(
        Modifier.fillMaxWidth().clickable(touch, null, role = Role.Button, onClick = way.go).semantics { contentDescription = listOfNotNull(way.name, way.stands).joinToString(", ") }
            .padding(horizontal = Look.edge, vertical = if (low) 1.dp else 3.dp).graphicsLayer { translationX = shift * 12.dp.toPx() },
        Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.rises(order)) {
            Text(way.name, if (way.key == null) Modifier else Modifier.travels(way.key), Look.line, style = if (low) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium, maxLines = 1, softWrap = false)
        }
        if (way.stands != null) Label(way.stands, Modifier.rises(order + 2), if (focused) Stuff.Solid else Stuff.Soft)
    }
}
