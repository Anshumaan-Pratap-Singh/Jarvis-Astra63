package dev.jarvis.astra63.films

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.images.ImageStore
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.rememberGlass
import dev.jarvis.astra63.visual.Cinema
import java.io.File
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays films where their picture is.
 *
 * @param isNew Whether nobody has seen the film of that name yet. Asking makes it seen.
 * @param quiet Waits until Jarvis has said what he wanted to say about it.
 */
internal class PhoneCinema(private val store: ImageStore, private val isNew: (String) -> Boolean, private val quiet: suspend () -> Unit) : Cinema {
    private val runs = MutableStateFlow(false)

    /** Whether a film is running now. The microphone would take what is told in it for the owner. */
    val running = runs.asStateFlow()

    override fun has(name: String) = store.film(name) != null

    @Composable
    override fun Show(name: String, modifier: Modifier) {
        val context = LocalContext.current
        val file = remember(name) { store.film(name) } ?: return
        val projector = remember(file) { Projector(context, file) { runs.value = it } }
        DisposableEffect(projector) { onDispose { projector.close() } }
        LifecycleStartEffect(projector) { onStopOrDispose { projector.pause() } }
        LaunchedEffect(projector) {
            if (isNew(name)) {
                quiet()
                projector.play()
            }
        }
        LaunchedEffect(projector, projector.running) {
            while (projector.running) {
                projector.look()
                delay(50)
            }
        }
        FilmStage(projector.running, { projector.share }, projector::toggle, modifier) {
            // Another film gets a view of its own. The old one would go on drawing for a projector that is put away.
            key(projector) {
                AndroidView({ TextureView(it).apply { surfaceTextureListener = projector } }, Modifier.matchParentSize()) { view ->
                    // Until it runs, the image below is seen through it.
                    view.isOpaque = false
                    view.keepScreenOn = projector.running
                }
            }
        }
    }
}

/** What lies on a film: how far it is, and the button that lets it run. */
@Composable
internal fun FilmStage(running: Boolean, share: () -> Float, toggle: () -> Unit, modifier: Modifier = Modifier, film: @Composable BoxScope.() -> Unit) {
    val glass = rememberGlass()
    val light = Look.palette.main
    val says = if (running) "Pause the film" else "Play the film"
    Box(modifier.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = toggle).semantics { contentDescription = says }, Alignment.Center) {
        film()
        Canvas(Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter)) {
            val far = share().coerceIn(0f, 1f)
            if (far <= 0) return@Canvas
            drawRect(Color.White.copy(alpha = 0.22f))
            drawRect(light, size = Size(size.width * far, size.height))
        }
        AnimatedVisibility(!running, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 1.15f)) {
            Canvas(Modifier.size(84.dp)) {
                val r = size.minDimension / 2
                glass?.run { drop(center, 0f, r) } ?: drawCircle(Color.Black.copy(alpha = 0.5f))
                val high = r * 0.36f
                // Its weight is a third of the way from its back, so that is what stands in the middle.
                val sign = Path().apply {
                    moveTo(center.x - high * 0.58f, center.y - high)
                    lineTo(center.x + high * 1.16f, center.y)
                    lineTo(center.x - high * 0.58f, center.y + high)
                    close()
                }
                drawPath(sign, Color.White)
            }
        }
    }
}

/** Runs one film. */
private class Projector(context: Context, file: File, private val runs: (Boolean) -> Unit) : TextureView.SurfaceTextureListener, AutoCloseable {
    var running by mutableStateOf(false)
        private set

    /** How far it is, from 0 to 1. */
    var share by mutableFloatStateOf(0f)
        private set

    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause() }.build()
    private var ready = false
    private var wanted = false
    private var surface: Surface? = null
    private val player = MediaPlayer()

    init {
        player.setAudioAttributes(attributes)
        player.setOnPreparedListener {
            ready = true
            if (wanted) play()
        }
        player.setOnCompletionListener { rest(0f) }
        player.setOnErrorListener { _, _, _ ->
            ready = false
            rest(0f)
            true
        }
        try {
            player.setDataSource(file.path)
            player.prepareAsync()
        } catch (_: IOException) {
            // It was deleted just now. The image stays.
        }
    }

    fun toggle() = if (running) pause() else play()

    fun play() {
        wanted = true
        if (!ready || running || audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        player.start()
        running = true
        runs(true)
    }

    fun pause() {
        wanted = false
        if (!running) return
        player.pause()
        rest(share)
    }

    fun look() {
        if (running) share = player.currentPosition / player.duration.coerceAtLeast(1).toFloat()
    }

    private fun rest(at: Float) {
        wanted = false
        share = at
        running = false
        runs(false)
        audio.abandonAudioFocusRequest(focus)
        // It ends in the dark, so what stands there afterwards is from its beginning. Playing goes on from there.
        if (at == 0f && ready) player.seekTo(AFTER_MS)
    }

    override fun close() {
        if (running) rest(share)
        ready = false
        player.release()
        surface?.release()
        surface = null
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(texture).also(player::setSurface)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        // The film may have been put away first.
        if (surface != null) player.setSurface(null)
        surface?.release()
        surface = null
        return true
    }

    private companion object {
        const val AFTER_MS = 1_000
    }
}
