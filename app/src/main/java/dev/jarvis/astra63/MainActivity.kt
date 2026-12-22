package dev.jarvis.astra63

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemoryViewModel
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsViewModel
import java.text.NumberFormat
import java.util.Locale

private enum class Screen { Chat, Models, Settings, Memories }

class MainActivity : ComponentActivity() {
    private val setup by viewModels<SetupViewModel>()
    private val chat by viewModels<ChatViewModel>()
    private val settings by viewModels<SettingsViewModel>()
    private val memories by viewModels<MemoryViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by setup.state.collectAsState()
            val talk by chat.state.collectAsState()
            var screen by rememberSaveable { mutableStateOf(if (state.models.none { it.installed }) Screen.Models else Screen.Chat) }
            LifecycleStartEffect(screen) {
                if (screen == Screen.Chat) chat.open()
                onStopOrDispose { chat.leave() }
            }
            val export = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) setup.export(uri) }
            val extras by settings.state.collectAsState()
            val working = state.operation != null || talk.busy || extras.busy
            DisposableEffect(working) {
                if (working) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val colours = if (isSystemInDarkTheme()) NightColours else DayColours
            MaterialTheme(colorScheme = colours) {
                val back = { screen = if (screen == Screen.Memories) Screen.Settings else Screen.Chat }
                BackHandler(enabled = screen != Screen.Chat && state.operation == null, onBack = back)
                when (screen) {
                    Screen.Chat -> ChatScreen(talk, chat, { screen = Screen.Models }, { screen = Screen.Settings })
                    Screen.Models -> SetupScreen(state, setup, back) { export.launch("jarvis-comparison.json") }
                    Screen.Settings -> SettingsScreen(settings, { screen = Screen.Memories }, back)
                    Screen.Memories -> MemoryScreen(memories, back)
                }
            }
        }
    }
}

private val DayColours = lightColorScheme(
    primary = Color(0xFF275845), onPrimary = Color.White,
    background = Color(0xFFF7F5EA), onBackground = Color(0xFF17241D),
    surface = Color(0xFFF7F5EA), onSurface = Color(0xFF17241D),
    surfaceVariant = Color(0xFFE3E7D8), onSurfaceVariant = Color(0xFF424F44),
    outline = Color(0xFF68776A), outlineVariant = Color(0xFFBFCABB),
    secondaryContainer = Color(0xFFDCE5D3), onSecondaryContainer = Color(0xFF17241D),
    surfaceContainer = Color(0xFFEFEEE1), surfaceContainerHigh = Color(0xFFE9E9DB), surfaceContainerHighest = Color(0xFFE3E7D8),
)

private val NightColours = darkColorScheme(
    primary = Color(0xFFA8D9BA), onPrimary = Color(0xFF153A2B),
    background = Color(0xFF15211C), onBackground = Color(0xFFECF3EA),
    surface = Color(0xFF15211C), onSurface = Color(0xFFECF3EA),
    surfaceVariant = Color(0xFF27372F), onSurfaceVariant = Color(0xFFBBCABF),
    outline = Color(0xFF8A9C8F), outlineVariant = Color(0xFF48594E),
    secondaryContainer = Color(0xFF30433A), onSecondaryContainer = Color(0xFFECF3EA),
    surfaceContainer = Color(0xFF1C2A24), surfaceContainerHigh = Color(0xFF22322B), surfaceContainerHighest = Color(0xFF27372F),
)

private fun gigabytes(bytes: Long) = String.format(Locale.UK, "%.2f GB", bytes / 1e9)

private fun ModelState.progress() = bytes.toDouble() / model.file.bytes

private fun ModelState.describe(): String {
    val status = when {
        installed -> " · Downloaded"
        bytes > 0 -> " · ${NumberFormat.getPercentInstance().format(progress())} downloaded"
        else -> ""
    }
    return "${model.summary} · ${gigabytes(model.file.bytes)}$status"
}

@Composable
private fun SetupScreen(state: SetupState, setup: SetupViewModel, back: () -> Unit, export: () -> Unit) {
    val idle = state.operation == null

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    BuildConfig.APP_LABEL,
                    style = MaterialTheme.typography.displayMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (state.models.any { it.installed }) {
                    Button(back, enabled = idle) { Text("Open chat") }
                }
                ModelPicker(state, setup)
                HorizontalDivider()
                SpeedTests(state, setup)
                state.status?.let {
                    Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    })
                }
                for (report in state.reports) {
                    HorizontalDivider()
                    Text(
                        report.model.name,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    SelectionContainer { Text(report.summary) }
                    report.sampleReply?.let {
                        Text("Sample reply. It stops early and isn’t saved.", style = MaterialTheme.typography.labelLarge)
                        SelectionContainer { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                if (state.reports.isNotEmpty()) {
                    Button(export, enabled = idle) { Text("Save benchmark JSON") }
                }
            }
        }
    }
}

@Composable
private fun ModelPicker(state: SetupState, setup: SetupViewModel) {
    val idle = state.operation == null
    val selected = state.selected
    var confirmDelete by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Model", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Column(Modifier.selectableGroup()) {
            for (entry in state.models) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(
                        selected = entry.model.id == state.selectedId,
                        enabled = idle,
                        role = Role.RadioButton,
                        onClick = { setup.select(entry.model) },
                    ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = entry.model.id == state.selectedId, onClick = null, enabled = idle)
                    Column {
                        Text(entry.model.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            entry.describe(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (state.operation == Operation.Download) {
            state.models.find { it.model.id == state.busyId }?.let { busy ->
                LinearProgressIndicator(progress = { busy.progress().toFloat() }, modifier = Modifier.fillMaxWidth())
            }
            OutlinedButton(setup::cancel) { Text("Pause download") }
        } else {
            if (!selected.installed) {
                Button(setup::download, enabled = idle) {
                    Text((if (selected.bytes > 0) "Resume " else "Download ") + selected.model.name)
                }
            }
            val missing = state.models.filterNot { it.installed }
            if (missing.size > 1) {
                OutlinedButton(setup::downloadAll, enabled = idle) {
                    Text("Download all missing (${gigabytes(missing.sumOf { it.model.file.bytes - it.bytes })})")
                }
            }
            if (selected.installed || selected.bytes > 0) {
                TextButton({ confirmDelete = true }, enabled = idle) { Text("Delete ${selected.model.name}") }
            }
        }
        if (!state.models.all { it.installed }) {
            Text(
                "Use Wi-Fi and keep Jarvis on screen. The screen stays on until downloads finish.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected.model.name}?") },
            text = { Text("You’ll need to download it again to use it.") },
            confirmButton = {
                TextButton({ confirmDelete = false; setup.delete() }) { Text("Delete") }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun SpeedTests(state: SetupState, setup: SetupViewModel) {
    val idle = state.operation == null
    val installed = state.models.count { it.installed }
    val ready = idle && state.selected.installed

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Speed test", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text("“First sentence” is how long Jarvis would take before it could start speaking.")
        if (state.operation == Operation.Benchmark) {
            OutlinedButton(setup::cancel) { Text("Cancel test") }
        } else {
            if (installed > 1) {
                Button(setup::compare, enabled = idle) { Text("Compare $installed downloaded models") }
                OutlinedButton(setup::quickTest, enabled = ready) { Text("Test ${state.selected.model.name}") }
            } else {
                Button(setup::quickTest, enabled = ready) { Text("Test ${state.selected.model.name}") }
            }
            OutlinedButton(setup::sustainedTest, enabled = ready) {
                Text("15-minute test of ${state.selected.model.name}")
            }
        }
    }
}
