package dev.jarvis.astra63.actions

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Scrolling
import dev.jarvis.astra63.look.rises
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Connects the alarms to the phone. */
@Composable
internal fun AlarmsRoute(back: () -> Unit) {
    val context = LocalContext.current
    val book = remember { JarvisAlerts.book(context) }
    val ringing by book.ringing.collectAsState()
    var changes by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // Null until they have been read.
    val read by produceState<Result<List<Alert>>?>(null, changes, ringing) {
        value = withContext(Dispatchers.IO) {
            try {
                Result.success(book.waiting())
            } catch (failure: PartFailure) {
                Result.failure(failure)
            }
        }
    }
    AlarmsScreen(
        read?.getOrNull(), read?.exceptionOrNull()?.message, back,
        cancel = { alert ->
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { book.cancel(listOf(alert.id)) } }
                changes++
            }
        },
    )
}

/**
 * Every timer, alarm and reminder that is still to come, the next one first.
 *
 * @param alerts Null until they have been read.
 * @param problem Why they can't be read.
 */
@Composable
internal fun AlarmsScreen(alerts: List<Alert>?, problem: String?, back: () -> Unit, cancel: (Alert) -> Unit, clock: () -> Long = System::currentTimeMillis) {
    var now by remember { mutableLongStateOf(clock()) }
    val here = LocalHere.current
    LaunchedEffect(here) {
        while (here) {
            now = clock()
            delay(1_000 - now % 1_000)
        }
    }
    Page("Alarms", Living.Alarms.key, back) {
        Scrolling {
            if (problem != null) News(problem, Modifier.padding(horizontal = Look.inset))
            if (alerts?.isEmpty() == true) Quiet(
                "Nothing is set. Say “wake me at seven”, “set a timer for ten minutes” or “remind me tomorrow to call Sam”.",
                Modifier.fillMaxWidth().padding(horizontal = Look.inset).padding(top = 12.dp), MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            )
            alerts?.forEachIndexed { i, alert ->
                ReadingPlate(Modifier.padding(bottom = Look.gap).rises(i + 1)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                            Text(alert.stands(now), color = Look.line, style = MaterialTheme.typography.headlineLarge)
                            Text(alert.about(now), color = Look.palette.second, style = MaterialTheme.typography.titleSmall)
                        }
                        Plate("Cancel", { cancel(alert) }, says = "Cancel ${alert.about(now)}")
                    }
                }
            }
        }
    }
}

/** What is left of a timer, and when anything else goes off. */
@Composable
private fun Alert.stands(now: Long): String {
    if (kind == AlertKind.Timer && dueMs - now < 3_600_000) return ((dueMs - now + 999) / 1000).coerceAtLeast(0).let { String.format(Locale.UK, "%d:%02d", it / 60, it % 60) }
    return Instant.ofEpochMilli(dueMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a", Locale.UK))
}

/** What it is about, and the day when that isn't today. */
private fun Alert.about(now: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(dueMs).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val on = when (day) {
        today -> null
        today.plusDays(1) -> "tomorrow"
        else -> day.said(today)
    }
    val what = label ?: when (kind) {
        AlertKind.Timer -> "Timer"
        AlertKind.Alarm -> "Alarm"
        AlertKind.Reminder -> "Reminder"
    }
    return listOfNotNull(what, on).joinToString(", ")
}

private fun LocalDate.said(today: LocalDate): String = format(DateTimeFormatter.ofPattern(if (this < today.plusDays(7)) "EEEE" else if (year == today.year) "d MMMM" else "d MMMM yyyy", Locale.UK))
