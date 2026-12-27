package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.jarvis.astra63.core.notes.Track
import dev.jarvis.astra63.core.notes.dayTitle
import dev.jarvis.astra63.core.notes.picture
import dev.jarvis.astra63.core.notes.told
import dev.jarvis.astra63.core.notes.tracked
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.visual.PictureView
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Numbers from day to day. @property name The one that is open, or null for all of them. */
internal data class NumberSheet(val name: String? = null) : MemorySheet

@Composable
internal fun Numbers(sheet: NumberSheet, state: MemoryState, log: (String, String) -> Unit, go: (MemorySheet?) -> Unit, open: (String) -> Unit) {
    val map = state.map ?: return
    val all by produceState<List<Track>?>(null, map) { value = withContext(Dispatchers.Default) { map.tracked(ZoneId.systemDefault()) } }
    val tracks = all ?: return Quiet("Looking for numbers.")
    val track = tracks.find { it.name.equals(sheet.name, ignoreCase = true) }
    if (track != null) return One(track, log, go, open)
    ReadingPlate {
        Heading("Numbers over time")
        Quiet("Say “log my weight as 72.4 kg”, or write it below. You can also ask, such as “show me a chart of my sleep this month”: numbers in your other notes count too.")
    }
    for (one in tracks) ChoicePlate(one.name, false, { go(NumberSheet(one.name)) }, "${one.of(one.readings.last().value)}, ${counted(one.readings.size, "day", "days")}")
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    WritingPlate(name, { name = it }, "What to track", Modifier.fillMaxWidth(), "Weight", singleLine = true, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
    WritingPlate(amount, { amount = it }, "Today’s number", Modifier.fillMaxWidth(), "72.4 kg", singleLine = true)
    Plate("Log it", { log(name, amount); name = ""; amount = "" }, Modifier.fillMaxWidth(), Stuff.Live, name.isNotBlank() && amount.any { it.isDigit() })
}

@Composable
private fun One(track: Track, log: (String, String) -> Unit, go: (MemorySheet?) -> Unit, open: (String) -> Unit) {
    val picture = remember(track) { track.picture()?.let(::readPicture) }
    if (picture != null) PictureView(picture, Modifier.fillMaxWidth())
    ReadingPlate {
        Heading(track.name)
        Quiet(track.told(), style = MaterialTheme.typography.bodyLarge)
    }
    var amount by remember(track.name) { mutableStateOf("") }
    WritingPlate(amount, { amount = it }, "Today’s number", Modifier.fillMaxWidth(), track.of(track.readings.last().value), singleLine = true)
    Plate("Log it", { log(track.name, if (track.unit.isNotEmpty() && amount.none { it.isLetter() || it == '%' || it in "£$€" }) (if (track.unit in "£$€") track.unit + amount else "$amount ${track.unit}") else amount); amount = "" }, Modifier.fillMaxWidth(), Stuff.Live, amount.any { it.isDigit() })
    for (reading in track.readings.asReversed().take(14)) ChoicePlate(track.of(reading.value), false, { open(reading.note) }, dayTitle(reading.day))
    Plate("Back to all numbers", { go(NumberSheet()) }, Modifier.fillMaxWidth())
}
