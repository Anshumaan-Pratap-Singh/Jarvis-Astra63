package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Said
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate

/** What the owner can do about the PC. */
internal class PcCalls(val photograph: () -> Unit = {}, val pair: (code: String) -> Unit = {}, val look: () -> Unit = {})

/** The phone's own camera app takes a photo of the code, so Jarvis needs no camera permission and nobody else's scanner. */
internal fun pcCalls(settings: SettingsViewModel, photograph: () -> Unit) = PcCalls(photograph, settings::pairPc, settings::lookForPc)

internal fun Pc.says(): Said = when (this) {
    Pc.None -> Said("I ", "only think on this phone", ".")
    is Pc.Here -> if (model != null) Said("I’m thinking with ", model.orEmpty(), " on $name.") else Said("$name is there, but has ", "no language model ready", ".")
    is Pc.Away -> Said("I ", "can’t reach $name", ", so I think on this phone.")
    is Pc.Stranger -> Said("$name ", "doesn’t know this phone", " any more.")
}

@Composable
internal fun YourPc(pc: Pc, shares: Boolean, busy: Boolean, calls: PcCalls, forget: () -> Unit) {
    if (pc is Pc.Here || pc is Pc.Away) {
        Why(
            if (pc is Pc.Here) "Your questions, photos and files are encrypted all the way to your PC, so nobody in between can read them. When it goes off, I carry on here."
            else "Is Saraswati open there, and are both online? I keep looking, and use the PC as soon as it’s back.",
        )
        if (pc is Pc.Here) Why(
            when {
                pc.memory == null -> "It doesn’t share my memory yet. For that it needs the newest version of Saraswati for PC."
                !shares -> "It has memories of its own. To have the same ones here and there, start sharing under “Other AIs”."
                pc.memory.isNullOrEmpty() -> "I’m bringing the memories and notes on both together."
                else -> "We share one memory. What you add, change or forget here is soon the same there, and the other way round. PDFs, pictures and sketches don’t go to the PC, only their words."
            },
        )
        if (pc is Pc.Here) Why(if (pc.paints) "It makes my images too, better and faster than I can here." else "It could make my images too. For that, open “Images” in the newest Saraswati for PC.")
        if (pc is Pc.Away) Plate("Look again now", calls.look, Modifier.fillMaxWidth(), enabled = !busy)
        Plate("Forget this PC", forget, Modifier.fillMaxWidth(), enabled = !busy)
        return
    }
    var typing by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    Why("With Saraswati on your PC too, I can think with its larger language model and have better images made there, from anywhere. There, open “Your phone” and show the code.")
    Plate("Take a photo of the code", calls.photograph, Modifier.fillMaxWidth(), Stuff.Solid, !busy)
    if (typing) {
        WritingPlate(code, { code = it }, "The code from your PC", singleLine = true)
        Plate("Connect", { calls.pair(code); code = "" }, Modifier.fillMaxWidth(), Stuff.Live, code.isNotBlank() && !busy)
    } else Plate("Paste the code instead", { typing = true }, Modifier.fillMaxWidth(), enabled = !busy)
    if (pc is Pc.Stranger) Plate("Forget this PC", forget, Modifier.fillMaxWidth(), enabled = !busy)
}
