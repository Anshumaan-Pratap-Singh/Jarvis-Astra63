package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.core.speaking.ChosenVoice

/** What the owner can do with his voice and his look. */
internal class VoiceCalls(
    val back: () -> Unit = {},
    val choose: (ChosenVoice) -> Unit = {},
    val hear: () -> Unit = {},
    /** Makes him look again as he always did. */
    val reset: () -> Unit = {},
    /** Where the voices can be downloaded. */
    val download: () -> Unit = {},
)

/**
 * His voice, and how to change what he looks like.
 *
 * @param has Whether the downloaded voices are here. Without them the phone's own voice does its best.
 * @param heard How the voice was that the owner has just heard.
 */
@Composable
internal fun VoiceScreen(chosen: ChosenVoice, has: Boolean, heard: String?, busy: Boolean, calls: VoiceCalls) = Page("Voice", Living.Voice.key, calls.back) {
    Scrolling {
        VoiceChoices(chosen, calls.choose, Modifier.rises(1))
        Column(Modifier.padding(top = 18.dp).rises(2), Arrangement.spacedBy(Look.gap)) {
            Plate("Hear the voice", calls.hear, Modifier.fillMaxWidth(), enabled = !busy)
            if (heard != null) Quiet(heard, Modifier.asWords())
            if (!has && chosen != ChosenVoice.System) {
                Quiet("Until its files are here, ${chosen.name} is only your phone’s own voice, as near as it gets.", Modifier.padding(horizontal = Look.inset), MaterialTheme.typography.bodyMedium)
                Plate("Download the real voices", calls.download, Modifier.fillMaxWidth(), Stuff.Solid, !busy)
            }
        }
        Column(Modifier.padding(top = 30.dp).rises(3), Arrangement.spacedBy(Look.gap)) {
            Quiet(
                "I can change my look as well. Say “turn into a lotus”, “wear a top hat”, “make your dots purple” or “dress up as Einstein”.",
                Modifier.fillMaxWidth().padding(horizontal = Look.inset), MaterialTheme.typography.bodyMedium,
            )
            if (!Look.his.plain) Plate("Look as always", calls.reset, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun VoiceChoices(chosen: ChosenVoice, choose: (ChosenVoice) -> Unit, modifier: Modifier = Modifier) = Column(modifier.selectableGroup(), Arrangement.spacedBy(Look.gap)) {
    for (voice in ChosenVoice.entries) ChoicePlate(voice.name, voice == chosen, { choose(voice) }, voice.about)
}
