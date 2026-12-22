package dev.jarvis.astra63.look

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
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
import java.io.IOException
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
internal class FaceStage(private val context: Context, private val loudness: () -> Float, private val lips: Lips) {
    var tapped: () -> Unit = {}
    private val main = Handler(Looper.getMainLooper())
    private val frame = FrameLayout(context)
    private var page: WebView? = null
    private var ready = false
    private var falls = 0

    /** The latest wish of each kind. The page gets them once it is ready, and again if it has to start over. */
    private val wishes = LinkedHashMap<String, String>()

    fun show(who: Persona) = wish("show", "'${who.name}'")
    fun pose(pose: String) = wish("state", "'$pose'")
    fun still(still: Boolean) = wish("still", "$still")

    /** Where there is room for him, in dp: his middle, how far he may reach from it, and where he fades out. */
    fun area(middle: Float, reach: Float, floor: Float) = wish("area", String.format(Locale.ROOT, "%.1f,%.1f,%.1f", middle, reach, floor))

    private fun wish(kind: String, value: String) {
        if (wishes.put(kind, value) != value && ready) tell(kind, value)
    }

    private fun tell(kind: String, value: String) {
        page?.evaluateJavascript("face.$kind($value)", null)
    }

    /** The view to put on the screen. It keeps its page when the owner goes to another screen and back. */
    fun view(): View {
        if (page == null) start()
        (frame.parent as? FrameLayout)?.removeView(frame)
        return FrameLayout(context).apply { addView(frame, MATCH_PARENT, MATCH_PARENT) }
    }

    fun resume() = page?.onResume()
    fun pause() = page?.onPause()

    fun close() {
        page?.destroy()
        page = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun start() {
        val page = try {
            WebView(context)
        } catch (error: RuntimeException) {
            // The part of Android that draws pages is missing or being updated. Jarvis works without a face.
            Log.w("Face", "No page", error)
            return
        }
        page.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        page.overScrollMode = View.OVER_SCROLL_NEVER
        page.isVerticalScrollBarEnabled = false
        page.isHorizontalScrollBarEnabled = false
        // The words and buttons say everything that he shows, and the keyboard must not end up in the page.
        page.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        page.isFocusable = false
        page.isHapticFeedbackEnabled = false
        page.setOnLongClickListener { true }
        page.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            textZoom = 100
        }
        page.webViewClient = Files()
        page.addJavascriptInterface(Bridge(), "Jarvis")
        ready = false
        this.page = page
        frame.addView(page, MATCH_PARENT, MATCH_PARENT)
        page.loadUrl("https://$HOST/look/index.html")
    }

    /** Hands over the app's own files and refuses everything else. */
    private inner class Files : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val path = request.url.path.orEmpty().removePrefix("/")
            if (request.url.host == HOST && path.startsWith("look/") && ".." !in path) try {
                return WebResourceResponse(if (path.endsWith(".js")) "text/javascript" else "text/html", "utf-8", context.assets.open(path))
            } catch (_: IOException) {
                // There is no such file.
            }
            return WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArray(0).inputStream())
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        /** Android ends the page when memory runs short. He starts again, unless that keeps happening. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (view === page) {
                frame.removeAllViews()
                close()
                ready = false
                if (++falls <= MOST_FALLS) main.postDelayed(::start, 2_000)
            }
            return true
        }
    }

    /** Everything that the page can ask or tell. */
    private inner class Bridge {
        @JavascriptInterface fun beat() = "${loudness()}|${lips.end}|${lips.version}"
        @JavascriptInterface fun words() = lips.text
        @JavascriptInterface fun tap() {
            main.post { tapped() }
        }
        @JavascriptInterface fun ready() {
            main.post {
                ready = true
                wishes.forEach(::tell)
            }
        }
        @JavascriptInterface fun failed(why: String) {
            Log.w("Face", why)
        }
    }

    private companion object {
        /** Reserved for files inside an app, so it can never be a real site. */
        const val HOST = "appassets.androidplatform.net"
        const val MOST_FALLS = 3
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
