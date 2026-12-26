package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.chat.key

/** What the owner can do with the characters. */
internal class CharacterCalls(
    val back: () -> Unit = {},
    val become: (Persona) -> Unit = {},
    /** Makes someone look again as they always did. */
    val reset: (Persona) -> Unit = {},
    val hear: () -> Unit = {},
)

/**
 * The three characters. The one that is chosen is there at once, at the top.
 *
 * @param changed Those who look different now, because the owner asked them to.
 * @param voice How the voice was that the owner has just heard.
 */
@Composable
internal fun CharactersScreen(changed: Set<Persona>, voice: String?, busy: Boolean, calls: CharacterCalls) {
    val who = Look.who
    Page("Characters", Living.Characters.key, calls.back) {
        Scrolling {
            Column(Modifier.selectableGroup()) {
                Persona.entries.forEachIndexed { i, each ->
                    ChoicePlate(each.name, each == who, { if (each != who) calls.become(each) }, each.about, Modifier.rises(i + 1))
                    Opening(each == who) {
                        Column(Modifier.padding(start = 40.dp, top = 4.dp, bottom = 18.dp), Arrangement.spacedBy(Look.gap)) {
                            Plate("Hear the voice", calls.hear, Modifier.fillMaxWidth(), enabled = !busy)
                            if (each in changed) Plate("Look as always", { calls.reset(each) }, Modifier.fillMaxWidth())
                            if (voice != null) Quiet(voice, Modifier.asWords())
                        }
                    }
                }
            }
            Quiet(
                "Ask any of us for another look: “wear a top hat”, “make your dots purple” or “dress up as Einstein”.",
                Modifier.fillMaxWidth().padding(horizontal = Look.inset).padding(top = 18.dp), MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
            )
        }
    }
}

private val Persona.about get() = when (this) {
    Persona.Iris -> "An eye of amber fibres round a glass lens. A calm woman’s voice."
    Persona.Plato -> "The philosopher’s ancient portrait in dots. A warm old teacher."
    Persona.Brahma -> "An old face under a gold crown, in dots. Deep and slow."
}
