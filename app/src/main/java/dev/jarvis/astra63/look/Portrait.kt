package dev.jarvis.astra63.look

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.jarvis.astra63.look.figure.Hand
import dev.jarvis.astra63.look.figure.HandGl
import dev.jarvis.astra63.look.figure.House
import dev.jarvis.astra63.look.figure.Theatre
import dev.jarvis.astra63.look.figure.Wishes
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * A small living picture of the chosen character, to see what [detail] does while it is being set. The processor draws it, apart from
 * the main screen, so it can lie in a page that scrolls. Where he can't be drawn, only the light behind him shows.
 */
@Composable
internal fun Portrait(detail: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val still = Look.still
    val who = Look.who
    val his = Look.his
    val room = Look.room
    val share by rememberUpdatedState(detail)
    var shown by remember(who, his) { mutableStateOf<ImageBitmap?>(null) }
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val wide = maxWidth.value
        val high = maxHeight.value
        LaunchedEffect(who, his, wide, high, still) {
            // One thread, because everything that draws him belongs to the thread that made it.
            val thread = Executors.newSingleThreadExecutor { Thread(it, "Portrait") }
            var easel: Easel? = null
            try {
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    withContext(thread.asCoroutineDispatcher()) {
                        val mine = easel ?: Easel.make(context, who, his, room, wide, high, still)?.also { easel = it } ?: return@withContext
                        var drawn = -1f
                        while (isActive) {
                            // One that holds still is only drawn again when it changes.
                            if (!still || drawn != share || !mine.settled) shown = mine.paint(share)
                            drawn = share
                            delay(PACE_MS)
                        }
                    }
                }
            } finally {
                thread.execute { easel?.close() }
                thread.shutdown()
            }
        }
        Sky(Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            shown?.let { drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())) }
        }
    }
}

/** Thirty pictures a second. */
private const val PACE_MS = 33L

/** Draws one of the characters into pictures. Belongs to one thread. */
private class Easel(context: Context, private val gl: HandGl, who: Persona, his: HisLook, room: Room, wide: Float, high: Float, still: Boolean) : AutoCloseable {
    private val pixelsWide = (wide * SHARP).roundToInt()
    private val pixelsHigh = (high * SHARP).roundToInt()
    private val wishes = Wishes().apply {
        dress(who, room)
        looks = mapOf(who.name to his)
        area = floatArrayOf(high / 2, min(wide, high) * 0.44f, high)
        this.still = still
    }
    private val house = object : House {
        override val loudness = 0f
        override val mouth = null
        override val alone = true
        override fun tapped() = Unit
    }
    private val theatre = Theatre(gl, figures(context), wishes, house).also { it.size(pixelsWide, pixelsHigh, wide, high) }
    private val bytes = ByteBuffer.allocateDirect(pixelsWide * pixelsHigh * 4)

    /** The screen may still be reading the last one while the next is painted. */
    private val sheets = List(3) { Bitmap.createBitmap(pixelsWide, pixelsHigh, Bitmap.Config.ARGB_8888) }
    private var painted = 0

    /** Everything has come to rest where it belongs. */
    val settled get() = painted > 90

    fun paint(share: Float): ImageBitmap {
        wishes.detail = share
        val ms = System.nanoTime() / 1e6
        theatre.wake(ms)
        theatre.enter()
        theatre.frame(ms)
        Hand.pixels(gl.self, bytes)
        bytes.rewind()
        return sheets[painted++ % sheets.size].also { it.copyPixelsFromBuffer(bytes) }.asImageBitmap()
    }

    override fun close() = gl.close()

    companion object {
        private const val SHARP = 2f

        /** Null when this phone can't draw him this way. */
        fun make(context: Context, who: Persona, his: HisLook, room: Room, wide: Float, high: Float, still: Boolean): Easel? {
            val gl = try {
                System.loadLibrary("face")
                HandGl(2)
            } catch (_: LinkageError) {
                return null
            }
            return try {
                Easel(context, gl, who, his, room, wide, high, still)
            } catch (error: IllegalStateException) {
                Log.w("Face", "No portrait", error)
                gl.close()
                null
            }
        }
    }
}
