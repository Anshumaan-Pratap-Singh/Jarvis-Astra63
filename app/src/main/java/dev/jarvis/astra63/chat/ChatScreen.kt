package dev.jarvis.astra63.chat

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.visual.PictureView

@Composable
internal fun ChatScreen(state: ChatState, chat: ChatViewModel, openModels: () -> Unit, openSettings: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                TopRow(state, chat, openModels, openSettings)
                Alerts(state, chat)
                Status(state)
                Conversation(state, Modifier.weight(1f))
                Hearing(state)
                Composer(state, chat, openSettings)
            }
        }
    }
}

@Composable
private fun TopRow(state: ChatState, chat: ChatViewModel, openModels: () -> Unit, openSettings: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val name = state.chosen?.name ?: "Choose a model"

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Box {
            TextButton({ menu = true }, Modifier.semantics { contentDescription = "Model: $name. Change model" }) {
                Text("$name ▾", style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(menu, { menu = false }) {
                for (model in state.installed) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(if (model == state.chosen) "${model.name} ✓" else model.name)
                                Text(
                                    model.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = { menu = false; chat.choose(model) },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem({ Text("Download or test models") }, { menu = false; openModels() })
            }
        }
        Box {
            TextButton({ more = true }) { Text("Menu") }
            DropdownMenu(more, { more = false }) {
                DropdownMenuItem(
                    { Text(if (state.speaks) "Stop reading replies aloud" else "Read replies aloud") },
                    { more = false; chat.setSpeaks(!state.speaks) },
                )
                DropdownMenuItem({ Text("Models and speed test") }, { more = false; openModels() })
                DropdownMenuItem({ Text("Settings") }, { more = false; openSettings() })
                DropdownMenuItem(
                    { Text("Clear chat") }, { more = false; confirmClear = true },
                    enabled = state.entries.isNotEmpty() && !state.busy,
                )
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this chat?") },
            text = { Text("This deletes the whole conversation from your phone. You can’t undo it.") },
            confirmButton = { TextButton({ confirmClear = false; chat.clear() }) { Text("Clear chat") } },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun Alerts(state: ChatState, chat: ChatViewModel) {
    if (state.ringing.isNotEmpty()) {
        Notice(state.ringing.joinToString("\n") { it.label ?: it.kind.name }) {
            Button(chat::stopAlerts) { Text("Stop alert") }
            OutlinedButton(chat::snoozeAlerts) { Text("Snooze") }
        }
    }
    state.missed?.let { missed -> Notice(missed) { OutlinedButton(chat::dismissMissed) { Text("Got it") } } }
}

@Composable
private fun Notice(text: String, actions: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

@Composable
private fun Status(state: ChatState) {
    val text = when (val brain = state.brain) {
        is BrainState.Loading -> "Loading ${brain.model.name}. You can type while it loads."
        is BrainState.Failed -> brain.message
        is BrainState.Ready -> if (brain.backend == "CPU") "Running on the slower CPU." else null
        BrainState.Unloaded -> if (state.installed.isEmpty()) "Download a model to start." else null
    }
    for (line in listOfNotNull(text, state.notice)) {
        Text(
            line,
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Conversation(state: ChatState, modifier: Modifier) {
    if (state.entries.isEmpty() && state.request == null) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("Ask Jarvis anything.", style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    // Newest first in a reversed list, so the latest words stay in view while they arrive.
    val list = rememberLazyListState()
    // The list otherwise stays with the exchange that was at the bottom, leaving a new one out of sight.
    LaunchedEffect(state.request, state.entries.lastOrNull()?.id) { list.scrollToItem(0) }
    LazyColumn(
        modifier.fillMaxWidth(),
        state = list,
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom),
    ) {
        state.request?.let { request ->
            item(key = "now") {
                val waiting = when {
                    state.brain is BrainState.Loading -> "Waiting for ${state.brain.model.name} to load…"
                    state.slow -> "Still thinking…"
                    else -> "Thinking…"
                }
                Exchange(request, state.partial.ifEmpty { waiting }, null, state.spoken.takeIf { state.partial.isNotEmpty() }, state.picture, writing = true)
            }
        }
        items(state.entries.asReversed(), key = { it.id }) { entry ->
            val sources = entry.sources.map { "${it.title} (${it.detail})" }
            // Speech usually carries on after the reply is finished and saved.
            val spoken = state.spoken.takeIf { state.request == null && entry.id == state.entries.last().id }
            Exchange(entry.request, entry.reply, (listOfNotNull(entry.model) + sources).joinToString(" · "), spoken, remember(entry.picture) { entry.picture?.let(::readPicture) })
        }
    }
}

@Composable
private fun Exchange(request: String, reply: String, footer: String?, spoken: Int?, picture: Picture?, writing: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            Modifier.align(Alignment.End).padding(start = 48.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) { SelectionContainer { Text(request, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) } }
        SelectionContainer {
            // Words that Jarvis hasn't said yet are fainter, but still easy to read ahead.
            val ahead = SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
            val shown = buildAnnotatedString {
                append(reply)
                if (spoken != null && spoken < reply.length) addStyle(ahead, spoken, reply.length)
            }
            Text(shown, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        }
        if (picture != null) PictureView(picture, Modifier.fillMaxWidth(), writing)
        if (!footer.isNullOrEmpty()) {
            Text(
                footer,
                Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Hearing(state: ChatState) {
    if (!state.microphone || !state.canHear) return
    val text = when {
        state.busy -> "Not listening while Jarvis replies. Tap Stop to interrupt."
        state.heard.isNotEmpty() -> state.heard
        state.listening -> "Listening…"
        state.mayListen -> "Getting ready to listen…"
        else -> return
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        if (state.listening) LinearProgressIndicator({ state.level }, Modifier.fillMaxWidth().clearAndSetSemantics {})
    }
}

@Composable
private fun Composer(state: ChatState, chat: ChatViewModel, openSettings: () -> Unit) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // If it was refused, listening fails and says what to allow.
        chat.setMicrophone(true)
    }
    fun talk() = when {
        !state.canHear -> openSettings()
        state.microphone -> chat.setMicrophone(false)
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            ask.launch(Manifest.permission.RECORD_AUDIO)
        else -> chat.setMicrophone(true)
    }
    var draft by rememberSaveable { mutableStateOf("") }
    val ready = draft.isNotBlank() && !state.busy && state.chosen != null
    fun send() {
        if (!ready) return
        chat.send(draft)
        draft = ""
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            draft, { draft = it }, Modifier.weight(1f),
            label = { Text("Message") },
            maxLines = 5,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        OutlinedButton(::talk) { Text(if (state.microphone && state.canHear) "Mute" else "Talk") }
        if (state.busy) {
            OutlinedButton(chat::stop) { Text("Stop") }
        } else {
            Button(::send, enabled = ready) { Text("Send") }
        }
    }
}
