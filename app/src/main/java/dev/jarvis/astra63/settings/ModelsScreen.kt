package dev.jarvis.astra63.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.Operation
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Bead
import dev.jarvis.astra63.look.Gauge
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.High
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.RisingWords
import dev.jarvis.astra63.look.Scrolling
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.asWords
import dev.jarvis.astra63.look.bytesName
import dev.jarvis.astra63.look.rememberGlass
import dev.jarvis.astra63.look.rises

/** What the owner can do with the models. */
internal class ModelCalls(
    val select: (LocalModel) -> Unit = {},
    val download: () -> Unit = {},
    val downloadAll: () -> Unit = {},
    val delete: () -> Unit = {},
    val cancel: () -> Unit = {},
    val test: () -> Unit = {},
    val compare: () -> Unit = {},
    val longTest: () -> Unit = {},
    val export: () -> Unit = {},
    val back: () -> Unit = {},
    /** Straight to the character, wherever the owner came from. */
    val talk: () -> Unit = {},
)

/** The language models. The drop in the bead before each of them grows while the model comes, and what can be done with the chosen one lies below it. */
@Composable
internal fun ModelsScreen(state: SetupState, calls: ModelCalls) {
    val idle = state.operation == null
    val first = state.models.none { it.installed }
    var asking by remember { mutableStateOf(false) }
    val who = Look.who.name
    Page(
        "Models", Living.Models.key, calls.back, covered = asking, canLeave = idle,
        plates = if (first) null else ({ Plate("Talk to $who", calls.talk, share = 1.6f, stuff = Stuff.Solid, enabled = idle, tall = High) }),
        over = {
            Ask(asking, "Delete ${state.selected.model.name}?", "You’ll need to download it again to use it.", "Delete", { asking = false }, calls.delete)
        },
    ) {
        Scrolling {
            RisingWords(
                if (first) "Choose what I think with. It downloads once, and then works without a connection."
                else "I think with one of these. All of them run on this phone.",
                1, Modifier.asWords().padding(top = 4.dp, bottom = 20.dp), MaterialTheme.typography.bodyLarge,
            )
            Column(Modifier.selectableGroup(), Arrangement.spacedBy(Look.gap)) {
                state.models.forEachIndexed { i, entry -> ModelPlates(entry, i + 2, entry.model.id == state.selectedId, state, calls) { asking = true } }
                val missing = state.models.filterNot { it.installed }
                if (missing.size > 1 && state.operation != Operation.Download) {
                    Plate("Download all (${bytesName(missing.sumOf { it.model.file.bytes - it.bytes })})", calls.downloadAll, Modifier.fillMaxWidth(), enabled = idle)
                }
                if (missing.isNotEmpty()) {
                    Quiet("Use Wi-Fi. A download goes on when you leave Jarvis, and the notification shows how far it is.", Modifier.asWords().padding(top = 14.dp))
                }
            }
            if (!first) SpeedTests(state, calls)
        }
    }
}

@Composable
private fun ModelPlates(entry: ModelState, order: Int, chosen: Boolean, state: SetupState, calls: ModelCalls, delete: () -> Unit) {
    val idle = state.operation == null
    val busy = entry.model.id == state.busyId && state.operation == Operation.Download
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val glass = rememberGlass()
    val present by animateFloatAsState(if (idle || chosen || busy) 1f else 0.45f, tween(240), label = "present")
    val here by animateFloatAsState((entry.bytes.toDouble() / entry.model.file.bytes).toFloat().coerceIn(0f, 1f), tween(500, easing = Look.easeOut), label = "here")
    val full by animateFloatAsState(if (entry.installed && !busy) (if (chosen) 1f else 0f) else here, Look.roll(), label = "full")
    val lies by animateFloatAsState(if (chosen) 1f else if (pressed || focused) 0.7f else 0f, tween(260), label = "lies")
    Column(
        Modifier.fillMaxWidth().rises(order).graphicsLayer { alpha = present }.drawBehind { glass?.run { sheet(corner = Look.round.toPx(), alpha = lies) } }
            .selectable(chosen, touch, null, enabled = idle, role = Role.RadioButton) { calls.select(entry.model) }.semantics(mergeDescendants = true) {}.padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Bead({ full }, 30.dp)
            FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Top) {
                Column(Modifier.padding(end = 12.dp), Arrangement.spacedBy(2.dp)) {
                    Text(entry.model.name, color = Look.line, style = MaterialTheme.typography.headlineSmall)
                    Quiet(entry.model.summary, style = MaterialTheme.typography.bodySmall)
                }
                Text(entry.status(), Modifier.padding(top = 5.dp), if (entry.installed) Look.quiet else Look.palette.second, style = MaterialTheme.typography.titleSmall)
            }
        }
        // As far as it has come.
        Opening(!entry.installed && entry.bytes > 0) { Gauge({ here }, Modifier.padding(start = 40.dp, top = 6.dp)) }
    }
    Opening(entry.model.id == (state.busyId ?: state.selectedId)) {
        Column(Modifier.padding(top = Look.gap, bottom = 18.dp), Arrangement.spacedBy(Look.gap)) { ModelActions(state, entry, calls, delete) }
    }
}

private fun ModelState.status() = when {
    installed -> "On this phone"
    bytes > 0 -> "${bytes * 100 / model.file.bytes}%"
    else -> bytesName(model.file.bytes)
}

@Composable
private fun ColumnScope.ModelActions(state: SetupState, entry: ModelState, calls: ModelCalls, delete: () -> Unit) {
    val idle = state.operation == null
    val total = bytesName(entry.model.file.bytes)
    if (state.operation == Operation.Download) {
        Quiet("${bytesName(entry.bytes)} of $total", Modifier.asWords().padding(vertical = 8.dp), MaterialTheme.typography.bodyMedium)
        Plate("Pause download", calls.cancel, Modifier.fillMaxWidth())
    } else if (entry.installed) {
        Plate("Delete it from this phone", delete, Modifier.fillMaxWidth(), enabled = idle)
    } else Plates {
        Plate(if (entry.bytes > 0) "Resume download" else "Download ($total)", calls.download, share = 1.5f, stuff = Stuff.Solid, enabled = idle)
        if (entry.bytes > 0) Plate("Delete what’s here", delete, enabled = idle)
    }
    // While a test runs, its own part of the page says so.
    if (state.operation != Operation.Benchmark) {
        // The plate says that it is downloading.
        state.status?.takeUnless { it.startsWith("Downloading") }?.let { News(it, Modifier.asWords().padding(top = 10.dp)) }
        state.error?.let { News(it, Modifier.asWords().padding(top = 10.dp)) }
    }
}

@Composable
private fun SpeedTests(state: SetupState, calls: ModelCalls) {
    val idle = state.operation == null
    val installed = state.models.count { it.installed }
    val ready = idle && state.selected.installed
    val name = state.selected.model.name
    Heading("How fast they are here", Modifier.asWords().padding(top = 44.dp, bottom = 8.dp))
    Quiet("“First sentence” is how long it takes until I could start to speak.", Modifier.asWords().padding(bottom = 16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(Look.gap)) {
        if (state.operation == Operation.Benchmark) {
            // Nothing moves here, because drawing would slow down what is being measured.
            state.status?.let { ReadingPlate { News(it) } }
            Plate("Cancel test", calls.cancel, Modifier.fillMaxWidth())
        } else {
            if (installed > 1) Plate("Compare $installed models", calls.compare, Modifier.fillMaxWidth(), Stuff.Solid, idle)
            Plates {
                Plate("Test $name", calls.test, enabled = ready)
                Plate("Test it for 15 minutes", calls.longTest, enabled = ready)
            }
        }
        for (report in state.reports) ReadingPlate(Modifier.padding(vertical = 2.dp)) {
            Heading(report.model.name, style = MaterialTheme.typography.titleLarge)
            SelectionContainer { Text(report.summary, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
            report.sampleReply?.let {
                Text("Sample reply. It stops early and isn’t saved.", Modifier.padding(top = 6.dp), Look.line, style = MaterialTheme.typography.titleSmall)
                SelectionContainer { Quiet(it) }
            }
        }
        if (state.reports.isNotEmpty()) Plate("Save the results", calls.export, Modifier.fillMaxWidth(), enabled = idle)
    }
}
