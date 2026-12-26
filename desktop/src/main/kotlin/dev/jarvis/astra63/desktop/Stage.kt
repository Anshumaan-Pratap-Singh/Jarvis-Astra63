package dev.jarvis.astra63.desktop

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.sun.management.HotSpotDiagnosticMXBean
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.droid.content.Assets
import dev.jarvis.astra63.droid.util.Log
import dev.jarvis.astra63.look.HisLook
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.look.figure.Files
import dev.jarvis.astra63.look.figure.Hand
import dev.jarvis.astra63.look.figure.HandGl
import dev.jarvis.astra63.look.figure.House
import dev.jarvis.astra63.look.figure.Theatre
import dev.jarvis.astra63.look.figure.Wishes
import java.io.File
import java.io.IOException
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect

/**
 * Iris, Plato and Brahma behind everything else in the window. The processor draws them on a thread of its own, with the
 * same code as on the phone, so that the graphics card belongs to the language model.
 *
 * @param draws False when drawing him may have ended the last start.
 */
internal class Stage(private val draws: Boolean = true, private val talking: Talking? = null) : AutoCloseable {
    private val wishes = Wishes()
    private val works = LinkedBlockingQueue<(Theatre) -> Unit>()
    private val tailor = Executors.newSingleThreadExecutor { Thread(it, "Tailor").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val lock = Any()
    private var latest: Image? = null

    /** Goes up with each new picture. */
    @Volatile private var made = 0L
    @Volatile private var size: Size? = null
    @Volatile private var open = true

    /** The window is hidden or minimised, so nobody can see him. */
    @Volatile var hidden = false
        set(value) {
            field = value
            act {}
        }

    /** About how many ms a picture takes. */
    @Volatile var cost = 0.0
        private set

    private data class Size(val pixelsWide: Int, val pixelsHigh: Int, val wide: Float, val high: Float)

    private val thread = Thread(::run, "Face").apply {
        isDaemon = true
        start()
    }

    private val house = object : House {
        override val loudness get() = talking?.loudness ?: 0f
        override val mouth get() = talking?.mouth
        override val alone = true
        override fun tapped() = Unit
    }

    fun act(work: (Theatre) -> Unit) {
        works += work
    }

    private inline fun ask(change: (Wishes) -> Unit) {
        change(wishes)
        act {}
    }

    fun show(who: Persona, room: Room) = ask {
        it.sky = room.numbers()
        it.round = room.round
        it.air = room.palette.air()
        it.who = who.name
    }

    /** The two who argue and the one who sums up, while they are all to be seen. Otherwise nobody. */
    fun company(names: List<String>) = ask { it.company = names }
    fun looks(looks: Map<String, HisLook>) = ask { it.looks = looks }
    fun pose(pose: String, mood: Int) = ask {
        it.pose = pose
        it.mood = mood
    }

    fun still(still: Boolean) = ask { it.still = still }
    fun form(cloud: Cloud?) = ask { it.form = cloud }
    fun perform(moves: List<Move>) = act { it.perform(moves) }

    /** Where there is room for him, in dp: his middle from the top, how far he may reach, where he fades out, and how far right of the middle of the window he is. */
    fun area(middle: Float, reach: Float, floor: Float, beside: Float) = ask {
        it.area = floatArrayOf(middle, reach, floor, beside)
        it.words = floatArrayOf(0f, floor)
    }

    fun size(pixelsWide: Int, pixelsHigh: Int, density: Float) {
        if (pixelsWide < 2 || pixelsHigh < 2) return
        // Beyond this many points nobody sees a difference, and the processor would be busy with nothing else.
        val part = minOf(1f, sqrt(MOST_POINTS / (pixelsWide.toFloat() * pixelsHigh)))
        size = Size((pixelsWide * part).roundToInt(), (pixelsHigh * part).roundToInt(), pixelsWide / density, pixelsHigh / density)
        act {}
    }

    private fun now() = System.nanoTime() / 1e6

    private fun run() {
        if (!draws) return
        val gl = try {
            loadFace()
            Log.i("Start", "What draws him is loaded")
            HandGl(Processor.drawers)
        } catch (missing: LinkageError) {
            // Without him everything else still works.
            Log.w("Start", "He can't be drawn", missing)
            return
        } catch (missing: IOException) {
            Log.w("Start", "He can't be drawn", missing)
            return
        }
        val theatre = Theatre(gl, FIGURES, wishes, house) { work -> tailor.execute { work(); act {} } }
        var fits: Size? = null
        var drawn = 0.0
        var buffer = ByteBuffer.allocateDirect(4)
        var bytes = ByteArray(0)
        while (open) {
            val ms = now()
            val rests = hidden || size == null || theatre.rests(ms)
            // Sleeps until the next picture is due, or until something happens.
            val wait = if (rests) 60_000.0 else drawn + theatre.gap(ms, cost) - ms
            val work = if (wait <= 0.5) works.poll() else works.poll(wait.roundToInt().coerceAtLeast(1).toLong(), TimeUnit.MILLISECONDS)
            if (work != null) {
                theatre.wake(now())
                work(theatre)
                while (true) (works.poll() ?: break)(theatre)
            }
            val to = size ?: continue
            if (hidden || now() - drawn < theatre.gap(ms, cost) - 1) continue
            if (to != fits) {
                fits = to
                theatre.size(to.pixelsWide, to.pixelsHigh, to.wide, to.high)
                buffer = ByteBuffer.allocateDirect(to.pixelsWide * to.pixelsHigh * 4).order(ByteOrder.nativeOrder())
                bytes = ByteArray(buffer.capacity())
            }
            val began = now()
            theatre.enter()
            theatre.frame(began, cost)
            Hand.pixels(gl.self, buffer)
            buffer.rewind()
            buffer.get(bytes)
            val image = Image.makeRaster(ImageInfo(to.pixelsWide, to.pixelsHigh, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), bytes, to.pixelsWide * 4)
            synchronized(lock) {
                latest?.close()
                latest = image
                made++
            }
            drawn = began
            cost += (now() - began - cost) * 0.1
        }
        gl.close()
        tailor.shutdown()
        synchronized(lock) { latest?.close(); latest = null }
    }

    /** What is on the screen, and those before it that the graphics card may still be reading. Only for the thread that draws the window. */
    private val shown = ArrayDeque<Image>()

    private fun take(): Image? {
        synchronized(lock) {
            latest?.let {
                shown.addLast(it)
                latest = null
            }
        }
        while (shown.size > 3) shown.removeFirst().close()
        return shown.peekLast()
    }

    /** The picture of him, as large as the window. */
    @Composable
    fun Picture(modifier: Modifier) {
        val density = LocalDensity.current.density
        Spacer(modifier.onSizeChanged { size(it.width, it.height, density) }.drawBehind {
            seen // Drawn again whenever there is a new one.
            val image = take() ?: return@drawBehind
            drawIntoCanvas {
                it.nativeCanvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(size.width, size.height), SMOOTH, null, true)
            }
        })
        LaunchedEffect(this) { while (true) withFrameNanos { if (seen != made) seen = made } }
        DisposableEffect(this) { onDispose { shown.forEach { it.close() }; shown.clear() } }
    }

    private var seen by mutableLongStateOf(0)

    /** His eyes follow the pointer anywhere in the window while its button is down, and he feels it on himself. */
    @Composable
    fun Modifier.watched(): Modifier {
        val density = LocalDensity.current.density
        return pointerInput(this@Stage) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val at = event.changes.firstOrNull() ?: continue
                    val x = at.position.x / density
                    val y = at.position.y / density
                    when (event.type) {
                        PointerEventType.Press, PointerEventType.Move -> if (at.pressed) act { it.watch(x, y, true) }
                        PointerEventType.Release -> act { it.watch(x, y, false) }
                    }
                }
            }
        }
    }

    override fun close() {
        open = false
        act {}
        thread.join(2_000)
    }

    private companion object {
        const val MOST_POINTS = 1_600_000f
        val SMOOTH = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
        val FIGURES: Files = { name ->
            val bytes = Assets().open("figures/$name").use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { flip() }
        }
    }
}

/** There are two of it, because processors from before about 2013 don't know every instruction that the faster one is made of. */
private fun loadFace() {
    val name = if (!onIntel || (hotspot("UseAVX")?.toIntOrNull() ?: 0) >= 2 && hotspot("UseFMA") == "true") "face" else "face_old"
    if (name == "face_old" && hotspot("UseAVX") == "0") throw UnsatisfiedLinkError("This processor is too old to draw him")
    Log.i("Start", "Drawing him with $name")
    System.load((library(name) ?: throw UnsatisfiedLinkError("What draws him is missing")).path)
}

private val onIntel = System.getProperty("os.arch") in setOf("amd64", "x86_64")

/** Java has looked at the processor already, and only uses what it has. */
private fun hotspot(option: String): String? = try {
    ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean::class.java)?.getVMOption(option)?.value
} catch (_: IllegalArgumentException) {
    null
}
