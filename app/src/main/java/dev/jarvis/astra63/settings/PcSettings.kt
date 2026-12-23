package dev.jarvis.astra63.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Said
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate

/** What the owner can do about the PC. */
internal class PcCalls(val scan: () -> Unit = {}, val pair: (code: String) -> Unit = {}, val look: () -> Unit = {})

/** Google's own scanner reads the code, so Jarvis needs no camera permission and never sees the picture. */
internal fun pcCalls(context: Context, settings: SettingsViewModel) = PcCalls(
    scan = {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { code -> code.rawValue?.let(settings::pairPc) }
            .addOnFailureListener { failure ->
                if ((failure as? ApiException)?.statusCode != CommonStatusCodes.CANCELED) {
                    settings.tell("Google’s scanner isn’t ready on this phone. Try again in a minute, or paste the code instead.")
                }
            }
    },
    pair = settings::pairPc, look = settings::lookForPc,
)

internal fun Pc.says(): Said = when (this) {
    Pc.None -> Said("I ", "only think on this phone", ".")
    is Pc.Here -> if (model != null) Said("I’m thinking with ", model.orEmpty(), " on $name.") else Said("$name is there, but has ", "no language model ready", ".")
    is Pc.Away -> Said("I ", "can’t reach $name", ", so I think on this phone.")
    is Pc.Stranger -> Said("$name ", "doesn’t know this phone", " any more.")
}

@Composable
internal fun YourPc(pc: Pc, busy: Boolean, calls: PcCalls, forget: () -> Unit) {
    if (pc is Pc.Here || pc is Pc.Away) {
        Why(
            if (pc is Pc.Here) "Your questions, photos and files are encrypted all the way to your PC, so nobody in between can read them. When it goes off, I carry on here."
            else "Is Jarvis open there, and are both online? I keep looking, and use the PC as soon as it’s back.",
        )
        if (pc is Pc.Away) Plate("Look again now", calls.look, Modifier.fillMaxWidth(), enabled = !busy)
        Plate("Forget this PC", forget, Modifier.fillMaxWidth(), enabled = !busy)
        return
    }
    var typing by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    Why("With Jarvis on your PC too, I can think with its larger language model, from anywhere. There, open “Your phone” and show the code.")
    Plate("Scan the code", calls.scan, Modifier.fillMaxWidth(), Stuff.Solid, !busy)
    if (typing) {
        WritingPlate(code, { code = it }, "The code from your PC", singleLine = true)
        Plate("Connect", { calls.pair(code); code = "" }, Modifier.fillMaxWidth(), Stuff.Live, code.isNotBlank() && !busy)
    } else Plate("Paste the code instead", { typing = true }, Modifier.fillMaxWidth(), enabled = !busy)
    if (pc is Pc.Stranger) Plate("Forget this PC", forget, Modifier.fillMaxWidth(), enabled = !busy)
}
