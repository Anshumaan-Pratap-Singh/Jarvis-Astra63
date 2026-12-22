package dev.jarvis.astra63.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.jarvis.astra63.actions.ActionSetup
import dev.jarvis.astra63.actions.SetupNeed

@Composable
internal fun SettingsScreen(settings: SettingsViewModel, openMemories: () -> Unit, back: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Button(back) { Text("Back to chat") }
                DownloadSettings(settings, openMemories)
                AlarmSettings()
            }
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
private fun Step(title: String, text: String, button: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick) { Text(button) }
    }
}

@Composable
private fun AlarmSettings() {
    val context = LocalContext.current
    val setup = remember { ActionSetup(context.applicationContext) }
    var missing by remember { mutableStateOf(setup.missing()) }
    // The owner comes back from Android's settings, so look again each time.
    LifecycleResumeEffect(Unit) {
        missing = setup.missing()
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) setup.open(SetupNeed.Notifications)
        missing = setup.missing()
    }
    Section("Timers, alarms and reminders") {
        if (missing.isEmpty()) Text("Android allows Jarvis to ring.")
        for (need in missing) {
            Step(need.title, need.explanation, "Allow") {
                if (need == SetupNeed.Notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    setup.open(need)
                }
            }
        }
        if (setup.xiaomiSteps.isNotEmpty()) {
            Text("Xiaomi phones also need these. Jarvis can’t see whether they are on, so check each one.")
            for (step in setup.xiaomiSteps) Step(step.title, step.instruction, "Open") { setup.open(step) }
        }
    }
}
