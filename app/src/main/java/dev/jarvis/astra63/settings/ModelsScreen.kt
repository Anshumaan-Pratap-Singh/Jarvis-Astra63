package dev.jarvis.astra63.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.Operation
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Block
import dev.jarvis.astra63.look.Downloading
import dev.jarvis.astra63.look.Drawn
import dev.jarvis.astra63.look.Glyph
import dev.jarvis.astra63.look.Group
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ScrollingPage
import dev.jarvis.astra63.look.Spot
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.look.bytesName
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.look.grouped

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
)

/** The language models: which are here, how to get the others, and how fast they are. */
@Composable
internal fun ModelsScreen(state: SetupState, calls: ModelCalls) {
    val idle = state.operation == null
    val first = state.models.none { it.installed }
    var asking by remember { mutableStateOf(false) }

    ScrollingPage(
        if (first) "Choose a model" else "Models", calls.back, canLeave = idle, covered = asking,
        sheets = {
            val name = state.selected.model.name
            Ask(asking, "Delete $name?", "You’ll need to download it again to use it.", "Delete", { asking = false }, calls.delete)
        },
    ) {
        Quiet(
            if (first) "It’s the part of me that thinks. It downloads once, and then works without a connection."
            else "Each one runs on this phone. Switch between them at any time from the top of the chat.",
        )
        Group(state.models, Modifier.padding(top = 20.dp).selectableGroup()) { entry, spot ->
            ModelRow(entry, spot, entry.model.id == state.selectedId, state, calls) { asking = true }
        }
        val missing = state.models.filterNot { it.installed }
        if (missing.size > 1 && state.operation != Operation.Download) {
            Pill(
                "Download all (${bytesName(missing.sumOf { it.model.file.bytes - it.bytes })})", calls.downloadAll,
                Modifier.padding(top = 16.dp), filled = false, enabled = idle,
            )
        }
        if (missing.isNotEmpty()) {
            Quiet("Use Wi-Fi and keep Jarvis on screen. The screen stays on until the download is done.", Modifier.padding(top = 16.dp))
        }
        if (!first) SpeedTests(state, calls)
    }
}

/** A model, with what can be done with the chosen one inside its row. */
@Composable
private fun ModelRow(entry: ModelState, spot: Spot, chosen: Boolean, state: SetupState, calls: ModelCalls, delete: () -> Unit) {
    val idle = state.operation == null
    val busy = entry.model.id == state.busyId && state.operation == Operation.Download
    val source = remember { MutableInteractionSource() }
    // Large letters need the whole width.
    val narrow = LocalDensity.current.fontScale > 1.3f
    val standing = @Composable { Quiet(entry.status(), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = Look.FIGURES)) }
    val enter = expandVertically(tween(300, easing = Look.easeOut)) + fadeIn(tween(200, 80))
    val exit = shrinkVertically(tween(240, easing = Look.easeOut)) + fadeOut(tween(120))
    Column(Modifier.fillMaxWidth().gives(source, 0.985f).graphicsLayer { alpha = if (idle || chosen || busy) 1f else 0.45f }.grouped(spot, source)) {
        Row(
            Modifier.fillMaxWidth().selectable(chosen, source, null, enabled = idle, role = Role.RadioButton) { calls.select(entry.model) }
                .heightIn(min = 76.dp).padding(horizontal = 20.dp, vertical = 14.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                Text(entry.model.name, style = MaterialTheme.typography.titleLarge)
                Quiet(entry.model.summary, style = MaterialTheme.typography.bodySmall)
                if (narrow && !busy) standing()
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (chosen) Drawn(Glyph.Tick, weight = 2.4f)
                if (!narrow && !busy) standing()
            }
        }
        AnimatedVisibility(entry.model.id == (state.busyId ?: state.selectedId), enter = enter, exit = exit) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp), Arrangement.spacedBy(12.dp)) { ModelActions(state, entry, calls, delete) }
        }
    }
}

private fun ModelState.percent() = (bytes * 100 / model.file.bytes).toInt()

private fun ModelState.status() = when {
    installed -> "On this phone"
    bytes > 0 -> "${percent()}% downloaded"
    else -> bytesName(model.file.bytes)
}

@Composable
private fun ColumnScope.ModelActions(state: SetupState, entry: ModelState, calls: ModelCalls, delete: () -> Unit) {
    val idle = state.operation == null
    if (state.operation == Operation.Download) {
        Downloading(entry.bytes, entry.model.file.bytes, calls.cancel)
    } else if (entry.installed) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("Talk to Jarvis", calls.back, enabled = idle)
            Pill("Delete", delete, filled = false, enabled = idle)
        }
    } else {
        Pill(if (entry.bytes > 0) "Resume download" else "Download (${bytesName(entry.model.file.bytes)})", calls.download, enabled = idle)
        if (entry.bytes > 0) WordButton("Delete what’s here", delete, enabled = idle)
    }
    // While a test runs, its own part of the page says so.
    if (state.operation != Operation.Benchmark) {
        // The numbers above say that it is downloading.
        state.status?.takeUnless { it.startsWith("Downloading") }?.let { News(it) }
        state.error?.let { News(it) }
    }
}

@Composable
private fun SpeedTests(state: SetupState, calls: ModelCalls) {
    val idle = state.operation == null
    val installed = state.models.count { it.installed }
    val ready = idle && state.selected.installed
    val name = state.selected.model.name

    Part("Speed test") {
        Quiet("“First sentence” is how long Jarvis would take before it could start speaking.")
        if (state.operation == Operation.Benchmark) {
            // Nothing moves here, because drawing would slow down what is being measured.
            state.status?.let { News(it) }
            Pill("Cancel test", calls.cancel, filled = false)
        } else {
            if (installed > 1) Pill("Compare $installed models", calls.compare, enabled = idle)
            Pill("Test $name", calls.test, filled = installed == 1, enabled = ready)
            Pill("Test it for 15 minutes", calls.longTest, filled = false, enabled = ready)
        }
        for (report in state.reports) Block {
            Heading(report.model.name, style = MaterialTheme.typography.titleLarge)
            SelectionContainer { Text(report.summary, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = Look.FIGURES)) }
            report.sampleReply?.let {
                Text("Sample reply. It stops early and isn’t saved.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
                SelectionContainer { Quiet(it) }
            }
        }
        if (state.reports.isNotEmpty()) Pill("Save the results", calls.export, enabled = idle)
    }
}
