package dev.jarvis.astra63.look

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PerformanceHintManager
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.getOrNull
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.now
import dev.jarvis.astra63.core.speaking.Feeling
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.look.figure.Acting
import dev.jarvis.astra63.look.figure.BothScreen
import dev.jarvis.astra63.look.figure.Early
import dev.jarvis.astra63.look.figure.Files
import dev.jarvis.astra63.look.figure.Hand
import dev.jarvis.astra63.look.figure.HandScreen
import dev.jarvis.astra63.look.figure.House
import dev.jarvis.astra63.look.figure.Over
import dev.jarvis.astra63.look.figure.Screen
import dev.jarvis.astra63.look.figure.Theatre
import dev.jarvis.astra63.look.figure.Wishes
import dev.jarvis.astra63.settings.describe
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

/** What Jarvis is doing, as his face shows it: what the whole figure does, and how he looks at it while he is silent. */
internal enum class Mood(val pose: String, val look: Feeling = Feeling.Calm) {
    Idle("idle"), Muted("idle"), Acting("idle", Feeling.Happy), Error("idle", Feeling.Sad), Ringing("idle", Feeling.Surprised),
    Listening("hear"), Loading("load"), Thinking("think"), Searching("search", Feeling.Curious), Speaking("speak"),
}

/**
 * Jarvis himself. The graphics chip draws him, and the processor does while that is too busy.
 * They have a thread and layers of the screen to themselves, below everything else,
 * so the rest of the app isn't painted again while they move and never waits for them.
 *
 * Call everything on the main thread.
 *
 * @param loudness How loud whoever speaks is, so many ns from now, as far as anybody knows that.
 * @param mouth The mouth then, as [dev.jarvis.astra63.core.speaking.Mouth.now] gives it.
 */
internal class FaceStage(private val context: Context, private val loudness: (Long) -> Float, private val mouth: (Long) -> FloatArray?) {
    var tapped: () -> Unit = {}
    private val main = Handler(Looper.getMainLooper())
    internal val wishes = Wishes()

    private val density = context.resources.displayMetrics.density
    private var picture: Picture? = null
    private var stage: Stage? = null
    private var holds = false

    /** Something was drawn on his layer, so that nothing behind it can be seen. */
    var covers by mutableStateOf(false)
        private set

    /** He is to be seen, and [room] behind him. */
    fun show(room: Room) = ask { wishes.dress(room) }

    /** How each of them should look, by name, where that isn't how they always did. */
    fun looks(looks: Map<String, HisLook>) = ask { wishes.looks = looks }

    private var posed = "idle"
    private var played: String? = null

    fun pose(pose: String) {
        posed = pose
        ask { wishes.pose = played ?: pose }
        // Whoever speaks to him wants to see at once that he listens.
        if (pose == "hear") stage?.hurry()
    }

    /** He does [pose] whatever else he has to do, until this is called with null. Only for tests. */
    fun play(pose: String?) {
        played = pose
        ask { wishes.pose = pose ?: posed }
    }

    fun still(still: Boolean) = ask { wishes.still = still }

    /** What draws him. While that is left open, the one that keeps up better does. */
    fun drawsOn(place: WorksOn) = ask { wishes.drawsOn = place }

    /** How much of him there is to see, as a share of all his dots or fibres. */
    fun detail(share: Float) = ask { wishes.detail = share }

    /** With his eyes half shut he shows that he can't hear anything. */
    fun mood(mood: Mood) = ask { wishes.mood = if (mood == Mood.Muted) Feeling.entries.size else mood.look.ordinal }

    /** Moves his face as he was asked to. */
    fun perform(moves: List<Move>) {
        stage?.act { it.perform(moves) }
    }

    /** Where there is room for him, in dp: his middle, how far he may reach from it, where he fades out, and how far right of the middle of the screen he is. */
    fun area(middle: Float, reach: Float, floor: Float, beside: Float = 0f) {
        val old = wishes.area
        ask { wishes.area = floatArrayOf(middle, reach, floor, beside) }
        // He goes along with the page.
        if (old != null && abs(old[0] - middle) + abs(old[1] - reach) + abs(old[3] - beside) > 4) stage?.hurry()
    }

    /** Where the words above him end and those below him begin, in dp from the top. The nerves keep quiet there. */
    fun words(above: Float, below: Float) = ask { wishes.words = floatArrayOf(above, below) }

    /** Where the cells of the places are, as [Wishes.cells] has them, and how much there is of the fine web behind everything. */
    fun cells(cells: FloatArray?, web: Float = 1f) = ask {
        wishes.cells = cells
        wishes.web = web
    }

    /** His eyes follow a finger on something else, in dp, until it is no longer [down]. */
    fun watch(x: Float, y: Float, down: Boolean) {
        stage?.act { it.watch(x, y, down) }
    }

    /** Where the upper left corner of the picture is that he turns into, in dp. */
    fun there(x: Float, y: Float) {
        wishes.there = floatArrayOf(x, y)
    }

    /** Comes apart into the [dots] of a picture, as [dev.jarvis.astra63.visual.Scene.dots] gives them. False when there is nobody to do it. */
    fun become(dots: ByteArray): Boolean {
        val stage = stage?.takeIf { it.shows && dots.isNotEmpty() && !wishes.still } ?: return false
        stage.act { it.become(dots) }
        return true
    }

    /** His dots become [cloud], and himself again when it is null. */
    fun form(cloud: Cloud?) = ask { wishes.form = cloud }

    /** Puts himself together again. */
    fun comeBack() {
        stage?.act { it.comeBack() }
    }

    private inline fun ask(change: () -> Unit) {
        change()
        stage?.act {}
    }

    /** The view to put on the screen. The owner's way to another screen and back ends its old place. */
    fun view(): View {
        if (stage == null) stage = Stage().also { if (holds) it.hold(true) }
        val picture = picture ?: Picture().also { picture = it }
        (picture.parent as? FrameLayout)?.removeView(picture)
        return FrameLayout(context).apply { addView(picture, MATCH_PARENT, MATCH_PARENT) }
    }

    fun resume() = hold(false)
    fun pause() = hold(true)

    private fun hold(holds: Boolean) {
        this.holds = holds
        stage?.hold(holds)
    }

    fun close() {
        stage?.close()
        stage = null
        picture = null
    }

    /** His layer of the screen, and the fingers on it. */
    private inner class Picture : SurfaceView(context), SurfaceHolder.Callback2 {
        init {
            holder.setFormat(PixelFormat.OPAQUE)
            holder.addCallback(this)
            // The words and buttons around him say everything that he shows.
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            isFocusable = false
        }

        override fun onSizeChanged(wide: Int, high: Int, oldWide: Int, oldHigh: Int) {
            super.onSizeChanged(wide, high, oldWide, oldHigh)
            fit()
        }

        /** Draws fewer points than the screen has. The part of the phone that puts the layers together stretches them for nothing. */
        private fun fit() {
            val part = (SHARP / density).coerceAtMost(1f)
            if (width > 0 && height > 0) holder.setFixedSize((width * part).roundToInt(), (height * part).roundToInt())
        }

        override fun surfaceCreated(holder: SurfaceHolder) = Unit
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, wide: Int, high: Int) {
            stage?.open(holder.surface, Over.on(this, wide, high), wide, high, width / density, height / density)
        }

        // Android takes the surface back as soon as this returns.
        override fun surfaceDestroyed(holder: SurfaceHolder) {
            covers = false
            stage?.leave()
        }

        override fun surfaceRedrawNeeded(holder: SurfaceHolder) = Unit
        override fun surfaceRedrawNeededAsync(holder: SurfaceHolder, done: Runnable) {
            stage?.curtain(done) ?: done.run()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.x / density
            val y = event.y / density
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stage?.touched = true
                    stage?.act { it.down(x, y) }
                }
                MotionEvent.ACTION_MOVE -> stage?.act { it.drag(x, y) }
                MotionEvent.ACTION_UP -> {
                    stage?.touched = false
                    stage?.act { it.up(tap = true) }
                }
                MotionEvent.ACTION_CANCEL -> {
                    stage?.touched = false
                    stage?.act { it.up(tap = false) }
                }
            }
            return true
        }
    }

    /** The thread that draws. Only the first few functions may be called from another one. */
    private inner class Stage : House, Choreographer.FrameCallback {
        private val thread = HandlerThread("Face", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
        private val hand = Handler(thread.looper)

        /** Works out how someone looks in other colours and clothes, which takes too long to do between two frames. */
        private val tailor = Executors.newSingleThreadExecutor { work ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                work.run()
            }, "Tailor")
        }

        @Volatile var shows = false
            private set
        private var screen: Screen? = null
        private var theatre: Theatre? = null
        private var haste: Haste? = null
        private var held = false
        private var due = false
        private var falls = 0
        private var size: Size? = null

        /** A finger is on him. */
        @Volatile var touched = false

        /** Until when he should be quick to follow, in ms. */
        @Volatile private var hurried = 0.0

        /** The time in the picture that was drawn last, in ms. It may be ahead of the clock. */
        private var scene = 0.0

        /** For how many ns the next picture will wait until it is seen. */
        private var lead = 0L

        fun hurry() {
            hurried = now() + HURRY_MS
        }

        fun act(work: (Theatre) -> Unit) {
            hand.post {
                val theatre = theatre ?: return@post
                theatre.wake(scene)
                work(theatre)
                next()
            }
        }

        /** Does [work] on the side, and then has him move, because there is something new to show. */
        private fun later(work: () -> Unit) = tailor.execute {
            work()
            act {}
        }

        fun hold(hold: Boolean) {
            hand.post {
                held = hold
                theatre?.wake(scene)
                next()
            }
        }

        fun open(surface: Surface, over: Over?, pixelsWide: Int, pixelsHigh: Int, wide: Float, high: Float) {
            hand.post { trying { start(Size(surface, over, pixelsWide, pixelsHigh, wide, high)) } }
        }

        /** Draws the background, so that the place isn't black, and then says that it is [done]. He follows. */
        fun curtain(done: Runnable) {
            val posted = hand.post {
                trying {
                    if (screen?.open == true) theatre?.curtain()
                    present()
                }
                done.run()
                next()
            }
            if (!posted) done.run()
        }

        fun leave() {
            val gone = CountDownLatch(1)
            hand.post {
                shows = false
                told = false
                screen?.leave()
                size?.over?.close()
                size = null
                gone.countDown()
            }
            gone.await(2, TimeUnit.SECONDS)
        }

        fun close() {
            hand.post {
                end()
                tailor.shutdown()
                thread.quitSafely()
            }
        }

        private fun start(size: Size) {
            val old = this.size?.over
            this.size = size
            if (!size.surface.isValid) return
            val screen = screen ?: Screen.make(size.over, aheadOf(context), ::plainly).also { screen = it }
            screen.open(size.surface, size.over)
            (screen as? BothScreen)?.early?.told = ::showed
            if (old !== size.over) old?.close()
            val theatre = theatre ?: Theatre(screen.gl, figures(context), wishes, this, ::later).also { theatre = it }
            theatre.size(size.pixelsWide, size.pixelsHigh, size.wide, size.high)
            theatre.wake(scene)
            val hand = processor
            if (hand != null && haste == null) haste = Haste(context, Hand.threads(hand.self))
            shows = true
            Pace.start(size.pixelsWide, size.pixelsHigh)
            Log.i("Face", "${size.pixelsWide} by ${size.pixelsHigh} points")
            next()
        }

        /** What draws on the processor, if anything does. */
        private val processor get() = when (val screen = screen) {
            is BothScreen -> screen.processor
            is HandScreen -> screen.gl
            else -> null
        }

        private var told = false

        /** Tells the rest of the screen, unless it knows already. */
        private fun cover(covers: Boolean) {
            if (covers == told) return
            told = covers
            main.post { this@FaceStage.covers = covers && shows }
        }

        private fun end() {
            cover(false)
            Choreographer.getInstance().removeFrameCallback(this)
            due = false
            shows = false
            theatre = null
            haste?.close()
            haste = null
            screen?.close()
            screen = null
        }

        private fun next() {
            if (due || held || !shows) return
            due = true
            Choreographer.getInstance().postFrameCallback(this)
        }

        override fun doFrame(nanos: Long) {
            due = false
            val theatre = theatre
            if (held || !shows || theatre == null) return
            val ms = nanos / 1e6
            val held = (System.nanoTime() - nanos) / 1e6
            // A fast screen asks two or four times for each frame of his.
            if (ms - drawn >= theatre.gap(cost) - EARLY_MS) trying {
                val both = screen as? BothScreen
                val free = Chip.free
                val always = wishes.drawsOn == WorksOn.Chip
                theatre.enter()
                // A chip that is only a program has nothing to give while the language model works.
                val open = wishes.drawsOn == WorksOn.Automatic && (free || both?.soft == false)
                val was = both?.gl?.onChip == true
                if (both?.choose(ms, always || open, always, shared = !free) == true) {
                    cost = 0.0
                    theatre.changed()
                    // With pictures ahead of their time the chip was too slow, so before the processor gets him it shows what it can do without.
                    if (was && both.slow(ms) && both.plainly()) {
                        Pace.why = "drawing ahead stopped: ${both.why}"
                        Log.i("Face", Pace.why)
                        size?.let(::start)
                        return
                    }
                    if (was) Pace.why = both.why
                }
                val apart = screen?.gl?.apart == true
                Pace.fine = theatre.fine
                if (apart) processor?.keep(Processor.free)
                val gap = theatre.gap(cost)
                val ahead = screen?.ahead
                if (ahead != null) prepare(theatre, ahead, ms, free) else {
                    val began = now()
                    scene += (ms - drawn).coerceAtLeast(0.0)
                    lead = 0
                    theatre.frame(scene, cost)
                    // Without the wait for the screen, which says nothing about him.
                    var took = now() - began
                    present()
                    took += screen?.worked ?: 0.0
                    // The chip lets this thread wait for the screen, and that says nothing about how long he takes. Whether his
                    // pictures come late does. A chip that is only a program takes the processor from everything else.
                    cost = if (apart) cost + (took - cost) * 0.1 else if (both?.soft == true) SOFT_MS else 0.0
                    if (apart) haste?.took(took)
                    both?.took(now() - began, ms, late = ms - drawn - (if (apart) Theatre.QUICK else gap) > 12)
                    Pace.add(took, ms - drawn, gap, if (apart) Pace.Drawer.Processor else if (free) Pace.Drawer.Chip else Pace.Drawer.SharedChip, held)
                }
                drawn = ms
                cover(true)
            }
            if (!theatre.rests()) next()
        }

        /** Draws the next pictures before their time, two at once while there are too few. */
        private fun prepare(theatre: Theatre, ahead: Early, ms: Double, free: Boolean) {
            val both = screen as? BothScreen
            val soft = both?.soft == true
            // While the language model works, being slow to follow is better than standing still.
            ahead.quick = touched || free && now() < hurried
            val many = ahead.room.coerceAtMost(if (soft) 1 else 2)
            for (i in 0..<many) {
                val began = now()
                scene += Early.STEP_MS
                lead = (ahead.lead * 1e6).toLong()
                theatre.frame(scene)
                present()
                took = now() - began
                if (screen?.ahead !== ahead) return
                // Drawing many at once lets this thread wait for the chip, so how long it takes says nothing here. Under a
                // finger only a few wait, and a late one doesn't mean that the chip is too slow.
                val late = ahead.late.getAndSet(0) > 0
                both?.took(0.0, ms, late = late && !soft && !ahead.quick)
            }
            cost = if (soft) SOFT_MS else 0.0
        }

        /** A picture that was drawn ahead of its time is on the screen now, so many ms after the one before it. */
        private fun showed(after: Double) = Pace.add(took, after, Early.STEP_MS, if (Chip.free) Pace.Drawer.Chip else Pace.Drawer.SharedChip)

        /** Showing pictures ahead of their time went wrong, so the chip draws each one when it is due. */
        private fun plainly() {
            hand.post { size?.let { trying { start(it) } } }
        }

        /** How long the last picture that was drawn ahead took, in ms. */
        @Volatile private var took = 0.0

        private var drawn = 0.0

        /** About how long a frame takes, in ms. */
        private var cost = 0.0

        private fun present() {
            val screen = screen ?: return
            if (!screen.open || screen.show()) return
            // The chip has forgotten everything, which happens when the phone is short of memory. It is all made again.
            val size = size
            end()
            if (size != null && ++falls <= MOST_FALLS) start(size)
        }

        /** Without him everything else still works, so a phone that can't draw him only shows the background. */
        private inline fun trying(work: () -> Unit) = try {
            work()
        } catch (error: IllegalStateException) {
            failed(error)
        } catch (error: IllegalArgumentException) {
            failed(error)
        }

        private fun failed(error: Exception) {
            Log.w("Face", "He can't be drawn", error)
            val both = screen as? BothScreen
            Pace.why = error.message.orEmpty()
            // Without pictures ahead of their time the chip may still do it.
            if (both != null && !both.plainly()) Screen.plain = true
            end()
            val size = size
            if (++falls <= MOST_FALLS && size != null) hand.postDelayed({ if (size === this.size && theatre == null) trying { start(size) } }, 1_000)
        }

        override val loudness get() = this@FaceStage.loudness(lead)
        override val mouth get() = this@FaceStage.mouth(lead)
        override val alone get() = Processor.shared
        override val stretches get() = true
        override fun tapped() {
            main.post { this@FaceStage.tapped() }
        }
    }

    private class Size(val surface: Surface, val over: Over?, val pixelsWide: Int, val pixelsHigh: Int, val wide: Float, val high: Float)

    private companion object {
        /** Twice as many points as dp are as sharp as the eye can tell here. */
        const val SHARP = 2f

        /** Screens keep time only roughly. */
        const val EARLY_MS = 3
        const val MOST_FALLS = 5

        /** Too much to draw 60 a second. */
        const val SOFT_MS = 17.0

        /** For so long he follows quickly when he has to go somewhere else. */
        const val HURRY_MS = 900

        /** How many pictures may be ready before their time. Each is as large as his layer, about 6 MB. */
        fun aheadOf(context: Context): Int {
            val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem
            // Phones keep some of what is on the box for themselves.
            return if (memory > 7e9) 14 else if (memory > 5e9) 9 else 4
        }
        fun now() = System.nanoTime() / 1e6
    }
}

/** What he is made of, from the app's own files. */
internal fun figures(context: Context): Files = { name ->
    try {
        context.assets.open("figures/$name").use { it.readBytes() }
    } catch (error: FileNotFoundException) {
        throw IllegalStateException(error)
    }.let { ByteBuffer.allocateDirect(it.size).order(ByteOrder.nativeOrder()).put(it).apply { flip() } }
}

/** Lets him stand before the colours of [room]. */
internal fun Wishes.dress(room: Room) {
    sky = room.numbers()
    round = room.round
    who = Persona.NAME
}

/**
 * Tells the phone how long each frame took, so that it lets the processor run as fast as he needs and no faster. Without
 * it the speed only rises after a while, and he works for too short a time to get that far.
 */
private class Haste(context: Context, threads: IntArray) {
    private val session = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null else try {
        context.getSystemService(PerformanceHintManager::class.java)?.createHintSession(threads, WISH_NS)
    } catch (_: RuntimeException) {
        // Only a wish.
        null
    }

    fun took(ms: Double) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ms > 0) session?.reportActualWorkDuration((ms * 1e6).toLong())
    }

    fun close() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) session?.close()
    }

    private companion object {
        /** That leaves time for the screen in a sixtieth of a second. */
        const val WISH_NS = 9_000_000L

    }
}

/** How well he keeps up, in numbers only, for the speed report in settings. */
internal object Pace {
    enum class Drawer(val title: String) { Chip("graphics chip"), SharedChip("graphics chip while the language model works"), Processor("processor") }

    private class Tally(val place: String) {
        var frames = 0
        var late = 0
        var work = 0.0
        var time = 0.0
        var longest = 0.0

        fun describe() = String.format(
            Locale.UK, "%.0f pictures a second on the %s, %.1f ms each, %.0f ms at most, %.1f%% late", frames * 1000 / time, place, work / frames, longest, 100.0 * late / frames,
        )
    }

    /**
     * One picture of him, in ms.
     *
     * @property took How long it took.
     * @property after How long after the one before it came, and [gap] how long that should have been.
     * @property held How long his thread waited until it was let on the processor.
     * @property fine See [Pace.fine].
     */
    class Drawn(val took: Double, val after: Double, val gap: Double, val processor: Boolean, val held: Double, val fine: Float)

    /** Hears of every picture while the speed test runs. */
    @Volatile var log: ((Drawn) -> Unit)? = null

    /** How large his layer is. */
    var size = ""
        private set
    private var tallies = emptyList<Tally>()

    /** Why the chip lost him last, or draws him without pictures ahead of their time. Empty when neither happened. */
    @Volatile var why = ""

    /** How fine the last picture was, as a share of the points of his layer in each direction. */
    @Volatile var fine = 1f

    @Synchronized fun start(wide: Int, high: Int) {
        size = "$wide by $high points"
        tallies = Drawer.entries.map { Tally(it.title) }
    }

    /** One frame of [drawer] [took] so many ms to draw, [after] the one before it, which should have been [gap]. It began [held] ms late. */
    @Synchronized fun add(took: Double, after: Double, gap: Double, drawer: Drawer, held: Double = 0.0) {
        // He rests between moves, and that is no delay.
        if (after > 1_000) return
        log?.invoke(Drawn(took, after, gap, drawer == Drawer.Processor, held, fine))
        for (tally in listOfNotNull(tallies.getOrNull(drawer.ordinal), watched)) {
            tally.frames++
            if (after - gap > 12) tally.late++
            tally.work += took
            tally.time += after
            if (took > tally.longest) tally.longest = took
        }
    }

    private var watched: Tally? = null

    /** Counts from now on, until [watched] is asked. */
    @Synchronized fun watch() {
        watched = Tally("")
    }

    /** How many pictures there were in a second since [watch], and the share that came late. Null when there were hardly any. */
    @Synchronized fun watched(): Pair<Double, Double>? =
        watched?.takeIf { it.frames >= 20 }?.let { it.frames * 1000 / it.time to it.late.toDouble() / it.frames }.also { watched = null }

    @Synchronized fun describe(): String? {
        val seen = tallies.filter { it.frames >= 60 }.ifEmpty { return null }
        return "Character: ${seen.joinToString("; ") { it.describe() }}. $size${if (Processor.shared) ", apart from the voice" else ""}."
    }
}
