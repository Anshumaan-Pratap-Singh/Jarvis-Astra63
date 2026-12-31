package dev.jarvis.astra63.look

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import dev.jarvis.astra63.R
import java.io.IOException

/**
 * Something that moves in three dimensions, drawn by a page that is made only of files inside the app. The page can't
 * reach the internet.
 *
 * @param file The page, in the look folder of the app's assets.
 * @param listener What the page calls the object that takes wishes.
 */
internal abstract class PageStage(private val context: Context, private val file: String, private val listener: String) {
    private val main = Handler(Looper.getMainLooper())
    private val frame = FrameLayout(context)
    private var page: WebView? = null
    private var ready = false
    private var falls = 0

    /** The latest wish of each kind. The page gets them once it is ready, and again if it has to start over. */
    private val wishes = LinkedHashMap<String, String>()

    /** Gives the page something to call, under this name. The page must have [isReady] called once, on the main thread. */
    protected abstract fun listen(page: WebView, name: String)

    /** Nothing can be drawn on this phone. */
    protected open fun gone() = Unit

    protected fun wish(kind: String, value: String) {
        if (wishes.put(kind, value) != value && ready) tell(kind, value)
    }

    /** Tells the page something that only counts now, so it isn't said again if the page starts over. False when no page is ready. */
    protected fun now(kind: String, value: String): Boolean {
        if (ready && page != null) tell(kind, value) else return false
        return true
    }

    private fun tell(kind: String, value: String) {
        page?.evaluateJavascript("$listener.$kind($value)", null)
    }

    protected fun isReady() {
        ready = true
        wishes.forEach(::tell)
    }

    protected fun onMain(work: () -> Unit) {
        main.post(work)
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
            // The part of Android that draws pages is missing or being updated. Everything else works without it.
            Log.w("Stage", "No page", error)
            onMain(::gone)
            return
        }
        page.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        page.overScrollMode = View.OVER_SCROLL_NEVER
        page.isVerticalScrollBarEnabled = false
        page.isHorizontalScrollBarEnabled = false
        // The words and buttons around it say everything that it shows, and the keyboard must not end up in the page.
        page.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        page.isFocusable = false
        page.isHapticFeedbackEnabled = false
        page.setOnLongClickListener { true }
        page.settings.apply {
            javaScriptEnabled = true
            // Only for how the owner last looked at the map. Nothing that is remembered goes in there.
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            textZoom = 100
        }
        page.webViewClient = Files()
        listen(page, "Jarvis")
        ready = false
        this.page = page
        frame.addView(page, MATCH_PARENT, MATCH_PARENT)
        page.loadUrl("https://$HOST/look/$file")
    }

    /** Hands over the app's own files and refuses everything else. */
    private inner class Files : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val path = request.url.path.orEmpty().removePrefix("/")
            if (request.url.host == HOST && path.startsWith("look/") && ".." !in path) try {
                FONTS[path.removePrefix("look/")]?.let { return WebResourceResponse("font/ttf", null, context.resources.openRawResource(it)) }
                return WebResourceResponse(if (path.endsWith(".js")) "text/javascript" else "text/html", "utf-8", context.assets.open(path))
            } catch (_: IOException) {
                // There is no such file.
            }
            return WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArray(0).inputStream())
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        /** Android ends the page when memory runs short. It starts again, unless that keeps happening. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (view === page) {
                frame.removeAllViews()
                close()
                ready = false
                if (++falls <= MOST_FALLS) main.postDelayed(::start, 2_000) else gone()
            }
            return true
        }
    }

    private companion object {
        /** Reserved for files inside an app, so it can never be a real site. */
        const val HOST = "appassets.androidplatform.net"
        const val MOST_FALLS = 3
        val FONTS = mapOf("sans_medium.ttf" to R.font.sans_medium, "sans_semibold.ttf" to R.font.sans_semibold)
    }
}
