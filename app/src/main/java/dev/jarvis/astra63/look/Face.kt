package dev.jarvis.astra63.look

import android.content.Context
import android.util.Base64
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.core.speaking.Feeling
import java.util.Locale

/** What Jarvis is doing, as his face shows it: what the whole figure does, and how he looks at it while he is silent. */
internal enum class Mood(val pose: String, val look: Feeling = Feeling.Calm) {
    Idle("idle"), Muted("idle"), Acting("idle", Feeling.Happy), Error("idle", Feeling.Sad), Ringing("idle", Feeling.Surprised),
    Listening("hear"), Loading("think"), Thinking("think"), Searching("search", Feeling.Curious), Speaking("speak"),
}

/** How much of the phone he may use: all he needs, less beside a picture, or nothing while something slides over him. */
internal enum class Pace { Full, Aside, Hold }

/**
 * Iris, Plato and Brahma, drawn by a page that is made only of files inside the app. The page can't reach the internet,
 * and it only learns how loud the sound is and how a mouth looks that says it.
 */
internal class FaceStage(context: Context, private val loudness: () -> Float, private val mouth: () -> FloatArray?) : PageStage(context, "index.html", "face") {
    var tapped: () -> Unit = {}
    // Up to 0.4.6-preview2 the shares were measured wrongly, so they are kept under another name now.
    private val shares = context.getSharedPreferences("drawn", Context.MODE_PRIVATE)

    fun show(who: Persona) = wish("show", "'${who.name}'")
    fun pose(pose: String) = wish("state", "'$pose'")
    fun still(still: Boolean) = wish("still", "$still")
    fun pace(pace: Pace) = wish("pace", "'${pace.name.lowercase()}'")

    /** With his eyes half shut he shows that he can't hear anything. */
    fun mood(mood: Mood) = wish("mood", "${if (mood == Mood.Muted) Feeling.entries.size else mood.look.ordinal}")

    /** Comes apart into the [dots] of a picture, as [dev.jarvis.astra63.visual.Scene.dots] gives them. False when there is nobody to do it. */
    fun become(dots: ByteArray) = dots.isNotEmpty() && now("become", "'${Base64.encodeToString(dots, Base64.NO_WRAP)}'")

    /** Where the upper left corner of that picture is now, in dp. */
    fun there(x: Float, y: Float) = now("there", String.format(Locale.ROOT, "%.1f,%.1f", x, y))

    /** Puts himself together again. */
    fun comeBack() = now("back", "")

    /** Where there is room for him, in dp: his middle, how far he may reach from it, and where he fades out. */
    fun area(middle: Float, reach: Float, floor: Float) = wish("area", String.format(Locale.ROOT, "%.1f,%.1f,%.1f", middle, reach, floor))

    override fun listen(page: WebView, name: String) = page.addJavascriptInterface(Bridge(), name)

    /** Everything that the page can ask or tell. */
    inner class Bridge {
        @JavascriptInterface fun beat() = mouth().let { if (it == null) "${loudness()}" else it.joinToString("|", "${loudness()}|") }

        /** How much of [who] this phone could draw smoothly last time, from 0 to 1, or 0. */
        @JavascriptInterface fun known(who: String) = shares.getFloat(who, 0f)
        @JavascriptInterface fun learn(who: String, share: Float) {
            if (share in 0f..1f && Persona.entries.any { it.name == who }) shares.edit().putFloat(who, share).apply()
        }
        @JavascriptInterface fun tap() = onMain { tapped() }
        @JavascriptInterface fun ready() = onMain(::isReady)
        @JavascriptInterface fun failed(why: String) {
            Log.w("Face", why)
        }
    }
}

/** Jarvis himself, behind everything else on the main screen. Without a [stage] only his place is empty. */
@Composable
internal fun Face(stage: FaceStage?, who: Persona, pose: String, mood: Mood, pace: () -> Pace, modifier: Modifier = Modifier) {
    if (stage == null) return
    val still = Look.still
    LaunchedEffect(stage, who) { stage.show(who) }
    LaunchedEffect(stage, pose) { stage.pose(pose) }
    LaunchedEffect(stage, mood) { stage.mood(mood) }
    val now by rememberUpdatedState(pace)
    LaunchedEffect(stage) { snapshotFlow { now() }.collect(stage::pace) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LifecycleStartEffect(stage) {
        stage.resume()
        onStopOrDispose { stage.pause() }
    }
    AndroidView({ stage.view() }, modifier.clearAndSetSemantics {})
}

/**
 * The background that he stands before. It is painted once and kept as a picture, because he moves in front of it all
 * the time and three soft lights over the whole screen would be worked out again for each of his frames.
 */
@Composable
internal fun Sky(who: Persona, modifier: Modifier = Modifier) = Spacer(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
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
})
