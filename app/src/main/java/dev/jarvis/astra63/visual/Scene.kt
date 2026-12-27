package dev.jarvis.astra63.visual

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Slider
import dev.jarvis.astra63.core.visual.SWING
import dev.jarvis.astra63.core.visual.ZOOM
import dev.jarvis.astra63.core.visual.ZOOMS
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Everything that decides how a picture looks at one moment. The canvas reads it while it draws, so a moving picture
 * is redrawn without composing anything again. Used on the main thread only.
 */
@Stable
internal class Scene(values: Map<String, Double> = emptyMap(), seconds: Double = 0.0, playing: Boolean? = null, shown: List<Int>? = null) {
    private var picture: Picture? by mutableStateOf(null)
    private var pen: Pen? by mutableStateOf(null)
    private var width by mutableStateOf(0f)

    /** The height that the picture would like, in dp. */
    var height = 0f
        private set

    /** The last [picture], to compare with a new one without reading the state. */
    private var last: Picture? = null
    private val restored = shown != null
    private val arrivals = Arrivals(shown.orEmpty())
    private val glide = Glide()

    /** The sliders that were moved, and what a finger chose. */
    var values by mutableStateOf(values)
        private set

    /** What the owner chose, or null until then. */
    private var choice: Boolean? by mutableStateOf(playing)
    private var calm = false
    val playing get() = choice ?: !calm
    val runs get() = picture?.moves == true && playing

    /** Whether a finger has chosen something in the picture, other than with a slider. */
    val pointed get() = values.keys.any { name -> picture?.sliders.orEmpty().none { it.name == name } }

    /** Whether a finger turns it and two bring it closer. */
    val turns get() = picture?.turns == true

    /** Two fingers moved apart or together by this much. */
    fun zoom(by: Float) {
        if (by.isFinite() && by > 0) values = values + (ZOOM to ((values[ZOOM] ?: 1.0) * by).coerceIn(ZOOMS))
    }

    /** Whether any of it can be seen. */
    var onScreen by mutableStateOf(false)

    private var seconds = seconds
    private var now by mutableLongStateOf(0L)

    /** Follows [now], but slowly enough for people to read numbers that change by themselves. */
    private var readable by mutableLongStateOf(0L)

    private var fingerX = 0f
    private var fingerY = 0f
    val grip = Animatable(0f)

    /** What is on the screen. */
    private var drawn = emptyList<Mark>()

    /** From 1 to 0 while a solid picture turns to where it comes to rest, which shows that it is solid. */
    private var swing by mutableStateOf(0f)
    private var swung = 0L

    /** Whether something else is on its way into the picture, so that it must keep still. */
    var held by mutableStateOf(false)
    private val swinging get() = swing > 0f && !held && onScreen && !pointed

    // What the frame below was made for.
    private var made: Frame? = null
    private var madeFor: Picture? = null
    private var madeWith: Pen? = null
    private var madeOf: Map<String, Double>? = null
    private var madeAt = 0.0
    private var madeSwing = 0f
    private var madeWide = 0f

    /**
     * Works out the frames of a solid picture away from the main thread, because a phone can need longer for one than
     * a screen refresh lasts. Until a frame is ready the one before it stays, so scrolling and buttons never wait.
     */
    var helper: CoroutineScope? = null
    private var helping = false
    private var arrived by mutableIntStateOf(0)

    /**
     * Shows a picture, or a new version of it.
     *
     * @param width The room for it, in dp.
     * @param calm The owner switched animations off for the whole phone.
     */
    fun show(picture: Picture, pen: Pen, width: Float, writing: Boolean, calm: Boolean) {
        val old = last
        last = picture
        this.calm = calm
        this.picture = picture
        this.pen = pen
        this.width = width
        height = picture.height(width, pen.textScale)
        // What follows reads the state that the canvas draws from, and must not compose anything again when it changes.
        if (old !== picture) Snapshot.withoutReadObservation {
            if (old != null) values = kept(values, old, picture)
            if (old == null && picture.turns && !calm && !restored) swing = 1f
            if (picture.moves && calm && choice == null) seconds = tellingMoment(picture, pen, width)
            if (calm || old == null && !writing && !restored) {
                arrivals.know(frame().marks)
            } else {
                arrivals.expect(drawn)
                if (drawn.isNotEmpty()) glide.expect(drawn, glideShare())
            }
        }
    }

    /** Whether something is still being drawn in or put in its new place. */
    val settling get() = arrivals.busy || glide.busy || swinging

    /** Moves on to the next frame. [by] is how long the last one lasted, or 0 while the picture is still. */
    fun advance(to: Long, by: Long) {
        if (swinging) {
            if (swung == 0L) swung = to
            swing = 1 - EaseOut.transform(((to - swung) / SWING_NS).coerceIn(0f, 1f))
        }
        if (arrivals.busy || glide.busy) {
            val marks = frame().marks
            // What is new keeps out of the way until the rest has nearly moved over.
            val glides = glide.begin(marks, to)
            if (arrivals.waiting) arrivals.begin(marks, if (glides) to + 220_000_000L else to)
        }
        // After a pause of any kind it goes on from where it was.
        seconds += min(by, 100_000_000L) / 1e9
        now = to
        if (to - readable >= 120_000_000L) readable = to
    }

    fun togglePlaying() {
        choice = !playing
        readable = now + 1
    }

    fun set(slider: Slider, value: Double) {
        val nearest = slider.nearest(value)
        if (value(slider) != nearest) values = values + (slider.name to nearest)
    }

    fun value(slider: Slider): Double = slider.nearest(values[slider.name] ?: slider.start)

    /** What a finger here would change, without changing it yet. */
    fun touch(x: Float, y: Float, down: Boolean): Map<String, Double> =
        frame().touch(x.coerceIn(0f, width), y.coerceIn(0f, height), down)

    fun take(changes: Map<String, Double>, x: Float, y: Float) {
        fingerX = x
        fingerY = y
        if (changes.any { (name, value) -> values[name] != value }) values = values + changes
    }

    fun handleNear(x: Float, y: Float): Boolean = handle(frame(), x, y).let { index ->
        index >= 0 && (frame().marks[index] as Disc).let { hypot(it.x - x, it.y - y) <= max(it.radius, Pen.HANDLE) + 14 }
    }

    val readout: String?
        get() {
            readable
            return frame().readout
        }

    fun describe(): String = picture?.describe(values).orEmpty()

    /**
     * @property sentences What the picture says for different sliders and fingers, to know how much room that needs.
     * Empty when it never says anything.
     * @property needHint It answers a finger, but nothing in it shows that.
     */
    class Answers(val sentences: List<String>, val needHint: Boolean)

    /** Tries as many sliders and fingers as it can in [ms], the likeliest first. */
    fun answers(ms: Long): Answers = Snapshot.withoutReadObservation {
        val picture = picture!!
        // Each try would take as long as a frame of something solid, and a finger only turns it.
        if (picture.turns && picture.sliders.isEmpty()) return@withoutReadObservation frame().let { frame -> Answers(listOfNotNull(frame.readout), frame.marks.none { it is Disc && it.handle }) }
        val until = System.nanoTime() + ms * 1_000_000
        val said = LinkedHashSet<String>()
        fun ask(changes: Map<String, Double>) {
            if (System.nanoTime() < until) made(picture, moment(values + changes)).readout?.let { said += it }
        }
        val frame = frame()
        frame.readout?.let { said += it }
        val fingers = (1..5).flatMap { x -> (1..5).map { y -> frame.touch(width * x / 6, height * y / 6, true) } }.filter { it.isNotEmpty() }.distinct()
        fingers.firstOrNull()?.let { ask(it) }
        if (picture.sliders.isNotEmpty()) for (end in listOf(Slider::from, Slider::to)) ask(picture.sliders.associate { it.name to end(it) })
        fingers.drop(1).forEach { ask(it) }
        fingers.firstOrNull()?.let { first ->
            val held = made(picture, moment(values + first))
            // A half, a quarter, three quarters and so on, along a graph.
            for (i in 1..31) ask(first + held.touch(width * (Integer.reverse(i) ushr 27) / 32, height / 2, false))
        }
        Answers(said.toList(), fingers.isNotEmpty() && frame.marks.none { it is Disc && it.handle })
    }

    private fun moment(values: Map<String, Double>, seconds: Double = this.seconds) =
        Moment(width, height, if (swing > 0f) values + (SWING to swing.toDouble()) else values, seconds, pen!!.textScale, deep = true, pen!!.textWidth)

    /** A picture remembers what it measured, so it makes one frame at a time. */
    private fun made(picture: Picture, moment: Moment): Frame = synchronized(picture) { picture.frame(moment) }

    private fun help(helper: CoroutineScope, picture: Picture) {
        if (helping) return
        helping = true
        val pen = pen
        val values = values
        val seconds = seconds
        val swing = swing
        val width = width
        val moment = moment(values)
        helper.launch {
            try {
                val frame = withContext(Dispatchers.Default) { made(picture, moment).also { pen?.prepare(it.marks) } }
                // The picture may have changed in the meantime.
                if (picture === madeFor && pen === madeWith && width == madeWide) keep(frame, picture, pen, values, seconds, swing, width)
            } finally {
                helping = false
                arrived++
            }
        }
    }

    private fun keep(frame: Frame, picture: Picture, pen: Pen?, values: Map<String, Double>, seconds: Double, swing: Float, width: Float) {
        pen?.turnPage(frame.marks)
        made = frame
        madeFor = picture
        madeWith = pen
        madeOf = values
        madeAt = seconds
        madeSwing = swing
        madeWide = width
    }

    /** The same frame until something changes. Reading it in a drawing or a sentence keeps that up to date. */
    fun frame(): Frame {
        val picture = picture!!
        arrived
        val current = made
        if (current != null && madeFor === picture && madeWith === pen && madeWide == width) {
            if (madeOf === values && madeAt == seconds && madeSwing == swing) return current
            val helper = helper
            if (picture.turns && helper != null && helper.isActive) {
                help(helper, picture)
                return current
            }
        }
        return made(picture, moment(values)).also { keep(it, picture, pen, values, seconds, swing, width) }
    }

    fun draw(scope: DrawScope) {
        val now = now
        val pen = pen ?: return
        val frame = frame()
        arrivals.tidy(now)
        glide.tidy(now)
        drawn = frame.marks
        val grip = grip.value
        pen.draw(scope, frame.marks, arrivals, glide, now, glideShare(), if (grip > 0) handle(frame, fingerX, fingerY) else -1, grip)
    }

    /** Places all over the picture as it is now, for [dev.jarvis.astra63.look.FaceStage.become]. */
    suspend fun dots(count: Int): ByteArray {
        val pen = pen ?: return ByteArray(0)
        val marks = Snapshot.withoutReadObservation { if (picture == null) emptyList() else frame().marks }
        return withContext(Dispatchers.Default) { pen.dots(marks, count) }
    }

    private fun glideShare() = if (glide.busy) 1 - EaseInOut.transform(1 - glide.left(now)) else 0f

    /** The handle nearest to a place, or -1. */
    private fun handle(frame: Frame, x: Float, y: Float): Int {
        var nearest = -1
        var least = Float.MAX_VALUE
        for (i in frame.marks.indices) {
            val mark = frame.marks[i]
            if (mark !is Disc || !mark.handle) continue
            val away = hypot(mark.x - x, mark.y - y)
            if (away < least) {
                least = away
                nearest = i
            }
        }
        return nearest
    }

    /** A time that shows most of a moving picture, for when it doesn't start by itself. */
    private fun tellingMoment(picture: Picture, pen: Pen, width: Float): Double {
        return listOf(1.5, 1.0, 2.0, 0.5, 3.0, 0.0).maxBy { at ->
            made(picture, Moment(width, height, values, at, pen.textScale, deep = true, pen.textWidth)).marks.count { mark ->
                mark !is Disc || mark.x in 0f..width && mark.y in 0f..height
            }
        }
    }

    companion object {
        private const val SWING_NS = 1.1e9f

        /** Keeps the sliders, the time and what was drawn already when the phone turns or the page scrolls away. */
        val Saver = listSaver<Scene, Any?>(
            save = { listOf(HashMap(it.values), it.seconds, it.choice, ArrayList(it.arrivals.shown)) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                Scene(it[0] as Map<String, Double>, it[1] as Double, it[2] as Boolean?, it[3] as List<Int>)
            },
        )
    }
}

/**
 * The pictures of the newest replies by what they were read from, already worked out once. Reading a picture and making
 * the shape in it takes too long for the thread that moves the screen.
 */
internal object Drawn {
    private const val MOST = 12
    private val all = object : LinkedHashMap<String, Picture>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Picture>) = size > MOST
    }

    /** Call away from the main thread, before anyone sees the [picture]. */
    fun add(picture: Picture) {
        try {
            synchronized(picture) { picture.frame(Moment(360f, picture.height(360f), deep = true) { text, size, _ -> text.length * size * 0.5f }) }
        } catch (_: RuntimeException) {
            // It says what is wrong when it is shown.
        }
        synchronized(all) { all[picture.source] = picture }
    }

    fun of(source: String): Picture? = synchronized(all) { all[source] }
}
