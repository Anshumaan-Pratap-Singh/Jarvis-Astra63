package dev.jarvis.astra63

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.GemmaE4B
import java.text.NumberFormat

class MainActivity : ComponentActivity() {
    private val setup by viewModels<SetupViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by setup.state.collectAsState()
            val export = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) setup.export(uri) }
            DisposableEffect(state.operation) {
                if (state.operation == Operation.Benchmark) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val colours = if (isSystemInDarkTheme()) NightColours else DayColours
            MaterialTheme(colorScheme = colours) {
                SetupScreen(
                    state, setup::download, setup::benchmark, setup::cancel,
                    { export.launch("jarvis-benchmark.json") },
                )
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
)

private val NightColours = darkColorScheme(
    primary = Color(0xFFA8D9BA), onPrimary = Color(0xFF153A2B),
    background = Color(0xFF15211C), onBackground = Color(0xFFECF3EA),
    surface = Color(0xFF15211C), onSurface = Color(0xFFECF3EA),
    surfaceVariant = Color(0xFF27372F), onSurfaceVariant = Color(0xFFBBCABF),
    outline = Color(0xFF8A9C8F), outlineVariant = Color(0xFF48594E),
)

@Composable
private fun SetupScreen(
    state: SetupState,
    download: () -> Unit,
    benchmark: (Boolean) -> Unit,
    cancel: () -> Unit,
    export: () -> Unit,
) {
    val active = state.operation != null
    val fraction = state.bytes.toDouble() / GemmaE4B.bytes
    val percent = NumberFormat.getPercentInstance().format(fraction)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("Jarvis", style = MaterialTheme.typography.displayMedium, modifier = Modifier.semantics { heading() })
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gemma 4 E4B", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text(
                        if (state.installed) "Installed on this phone" else "3.49 GB download · Wi-Fi recommended",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.operation == Operation.Download || (!state.installed && state.bytes > 0)) {
                        LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                        Text("$percent downloaded", style = MaterialTheme.typography.bodyMedium)
                    }
                    when {
                        state.operation == Operation.Download -> OutlinedButton(cancel) { Text("Pause download") }
                        !state.installed -> Button(download, enabled = !active) {
                            Text(if (state.bytes > 0) "Resume download" else "Download model")
                        }
                    }
                }
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Benchmark", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text("Run a fixed test on your phone. The report includes measurements and error codes.")
                    if (state.operation == Operation.Benchmark) {
                        OutlinedButton(cancel) { Text("Cancel benchmark") }
                    } else {
                        Button({ benchmark(false) }, enabled = state.installed && !active) { Text("Run quick test") }
                        OutlinedButton({ benchmark(true) }, enabled = state.installed && !active) {
                            Text("Run 15-minute test")
                        }
                    }
                }
                state.status?.let {
                    Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    })
                }
                state.report?.let {
                    HorizontalDivider()
                    SelectionContainer { Text(it.summary) }
                    Button(export, enabled = !active) { Text("Save benchmark JSON") }
                }
            }
        }
    }
}
