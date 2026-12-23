package dev.jarvis.astra63.look

import android.content.Context
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import java.util.Locale

/** What Jarvis is doing, as his face shows it. */
internal enum class Mood(val pose: String) {
    Idle("idle"), Muted("idle"), Acting("idle"), Error("idle"), Ringing("idle"),
    Listening("hear"), Loading("think"), Thinking("think"), Searching("search"), Speaking("speak"),
}

/** The reply that Jarvis is saying and how far he has come, for his lips. The page reads it for every frame, from a thread of its own. */
internal class Lips {
    @Volatile var text = ""
        private set

    /** Where the word that is being said ends in [text], or 0. */
    @Volatile var end = 0

    /** Changes with [text]. */
    @Volatile var version = 0
        private set

    fun say(words: String) {
        if (words == text) return
        text = words
        version++
    }

    fun rest() {
        say("")
        end = 0
    }
}

/**
 * Iris, Plato and Brahma, drawn by a page that is made only of files inside the app. The page can't reach the internet,
 * and it only learns how loud the sound is and which word Jarvis is saying.
 */
internal class FaceStage(context: Context, private val loudness: () -> Float, private val lips: Lips) : PageStage(context, "index.html", "face") {
    var tapped: () -> Unit = {}

    fun show(who: Persona) = wish("show", "'${who.name}'")
    fun pose(pose: String) = wish("state", "'$pose'")
    fun still(still: Boolean) = wish("still", "$still")

    /** Where there is room for him, in dp: his middle, how far he may reach from it, and where he fades out. */
    fun area(middle: Float, reach: Float, floor: Float) = wish("area", String.format(Locale.ROOT, "%.1f,%.1f,%.1f", middle, reach, floor))

    override fun listen(page: WebView, name: String) = page.addJavascriptInterface(Bridge(), name)

    /** Everything that the page can ask or tell. */
    inner class Bridge {
        @JavascriptInterface fun beat() = "${loudness()}|${lips.end}|${lips.version}"
        @JavascriptInterface fun words() = lips.text
        @JavascriptInterface fun tap() = onMain { tapped() }
        @JavascriptInterface fun ready() = onMain(::isReady)
        @JavascriptInterface fun failed(why: String) {
            Log.w("Face", why)
        }
    }
}

/** Jarvis himself, behind everything else on the main screen. Without a [stage] only his place is empty. */
@Composable
internal fun Face(stage: FaceStage?, who: Persona, pose: String, modifier: Modifier = Modifier) {
    if (stage == null) return
    val still = Look.still
    LaunchedEffect(stage, who) { stage.show(who) }
    LaunchedEffect(stage, pose) { stage.pose(pose) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LifecycleStartEffect(stage) {
        stage.resume()
        onStopOrDispose { stage.pause() }
    }
    AndroidView({ stage.view() }, modifier.clearAndSetSemantics {})
}

/** The background that he stands before. */
internal fun Modifier.sky(who: Persona) = drawBehind {
    drawRect(Brush.linearGradient(listOf(who.near, who.far), Offset(size.width * 0.25f, 0f), Offset(size.width * 0.75f, size.height)))
    // An oval of light, which a gradient can only do as a circle that is drawn squashed.
    scale(1f, 0.6f * size.height / (0.9f * size.width), Offset(size.width * 0.34f, size.height * 0.22f)) {
        val r = size.width * 0.9f
        val middle = Offset(size.width * 0.34f, size.height * 0.22f)
        drawCircle(Brush.radialGradient(0f to who.near, 0.75f to who.near.copy(alpha = 0f), center = middle, radius = r), r, middle)
    }
    scale(1f, 0.38f * size.height / (0.8f * size.width), Offset(size.width / 2, size.height * 0.97f)) {
        val r = size.width * 0.4f
        val middle = Offset(size.width / 2, size.height * 0.97f)
        drawCircle(Brush.radialGradient(listOf(who.glow.copy(alpha = 0.34f), Color.Transparent), middle, r), r, middle)
    }
}
