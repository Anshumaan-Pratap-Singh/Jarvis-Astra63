package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Something in space. */
internal sealed class Body(val part: Int, val style: Style, val loops: List<Turns>)

internal class SolidBody(part: Int, style: Style, loops: List<Turns>, val solid: Solid, val of: List<Formula>) : Body(part, style, loops)

internal class PathBody(
    part: Int, style: Style, loops: List<Turns>, val x: Formula, val y: Formula, val z: Formula, val slot: Int, val from: Formula, val to: Formula,
) : Body(part, style, loops)

/** z = [z] over a square of ground. [written] is the formula in words. */
internal class SurfaceBody(
    part: Int, style: Style, loops: List<Turns>, val z: Formula, val x: Int, val y: Int, val ends: List<Formula>, val written: String,
) : Body(part, style, loops)

/** One of the well-known shapes, which has its place in the middle. */
internal class SculptureBody(part: Int, style: Style, val sculpture: Sculpture) : Body(part, style, emptyList())

private const val FIRST_TURN = -0.55
private const val FIRST_TILT = 0.38
private const val FULL_SWING = 0.8
private const val GRID = 32

/** How far everything reaches in [Space.shots], in dp, as on a phone. */
private const val SHOT = 170.0

/** The colours of a surface, from its lowest place to its highest. Each is lighter than the one before, so that they read as an order. */
private val HEIGHTS = listOf(Ink.Purple, Ink.Pink, Ink.Orange, Ink.Yellow)

/** A scene that the owner can turn: solid things, paths and surfaces. x goes right, y goes away from the owner and z goes up. */
internal class Space(
    private val bodies: List<Body>, private val view: SpaceItem?, private val eye: List<Formula?>, axes: AxesItem?,
    private val sliders: List<Slider>, private val moves: Boolean, private val setting: Setting,
) : Block() {
    override val bends get() = true
    override val turns get() = true
    private val surfaces = bodies.filterIsInstance<SurfaceBody>()
    /** A graph shows its axes, and its height may have a scale of its own. */
    private val graph = surfaces.isNotEmpty() && bodies.none { it is SolidBody && it.solid !in setOf(Solid.Rod, Solid.Arrow, Solid.Note) && !it.isPoint }
    private val names = listOf(axes?.x.orEmpty(), axes?.y.orEmpty(), axes?.z.orEmpty()).mapIndexed { i, name -> name.ifEmpty { "xyz"[i].toString() } }
    private val framed = graph || axes != null

    private val SolidBody.isPoint get() = solid == Solid.Ball && of.size == 3

    // How much room it needs

    private class Bounds { val x = Range(); val y = Range(); val z = Range()
        fun add(at: Spot3, by: Double = 0.0, up: Double = by) { x.add(at.x - by); x.add(at.x + by); y.add(at.y - by); y.add(at.y + by); z.add(at.z - up); z.add(at.z + up) }
    }

    /** The corners of everything at one moment. */
    private fun gather(slots: DoubleArray, into: Bounds) {
        for (body in bodies) everyTurn(body.loops, slots) {
            if (!body.style.isShown(slots)) return@everyTurn
            when (body) {
                is SolidBody -> reach(body, body.of.map { it.at(slots) }, slots, into)
                is SculptureBody -> body.sculpture.shell.let { shell -> for (end in listOf(shell.low, shell.high)) into.add(Spot3(end[0].toDouble(), end[1].toDouble(), end[2].toDouble())) }
                is PathBody -> path(body, slots, 60).forEach { if (it.real) into.add(it) }
                is SurfaceBody -> {
                    val (x0, x1, y0, y1) = ends(body, slots)
                    into.x.add(x0); into.x.add(x1); into.y.add(y0); into.y.add(y1)
                    into.z.add(sensible(heights(body, slots, 16).flatMap { it.asList() }))
                }
            }
        }
    }

    private fun ends(body: SurfaceBody, slots: DoubleArray) = body.ends.map { it.at(slots) }.let { (a, b, c, d) -> listOf(min(a, b), max(a, b), min(c, d), max(c, d)) }

    private fun heights(body: SurfaceBody, slots: DoubleArray, size: Int): Array<DoubleArray> {
        val (x0, x1, y0, y1) = ends(body, slots)
        return Array(size + 1) { j ->
            slots[body.y] = y0 + (y1 - y0) * j / size
            DoubleArray(size + 1) { i -> slots[body.x] = x0 + (x1 - x0) * i / size; body.z.at(slots) }
        }
    }

    /** Leaves out the few heights that shoot off, as 1 / (x² + y²) does in the middle. */
    private fun sensible(all: List<Double>): Range {
        val sorted = all.filter { it.isFinite() }.sorted()
        if (sorted.isEmpty()) return Range()
        val whole = Range(sorted.first(), sorted.last())
        val most = Range(sorted[(sorted.size * 0.03).toInt()], sorted[(sorted.size * 0.97).toInt().coerceAtMost(sorted.size - 1)])
        return if (whole.size > 6 * most.size && most.size > 0) most else whole
    }

    private fun reach(body: SolidBody, of: List<Double>, slots: DoubleArray, into: Bounds) {
        if (of.any { !it.isFinite() }) return
        val at = Spot3(of[0], of[1], of[2])
        fun size(i: Int) = abs(of.getOrElse(i) { of.getOrElse(3) { 0.0 } })
        when (body.solid) {
            Solid.Ball, Solid.Disc -> into.add(at, if (of.size > 3) abs(of[3]) else 0.0, if (body.solid == Solid.Disc) 0.0 else if (of.size > 3) abs(of[3]) else 0.0)
            Solid.Ring -> into.add(at, abs(of[3]), abs(of[3]) * abs(sin(body.style.turn?.at(slots) ?: 0.0)))
            Solid.Torus -> into.add(at, abs(of[3]) + size(4), size(4))
            Solid.Block -> { into.x.add(at.x - size(3) / 2); into.x.add(at.x + size(3) / 2); into.y.add(at.y - size(4) / 2); into.y.add(at.y + size(4) / 2); into.z.add(at.z - size(5) / 2); into.z.add(at.z + size(5) / 2) }
            Solid.Cylinder -> into.add(at, abs(of[3]), size(4) / 2)
            Solid.Cone -> { into.add(at, abs(of[3]), 0.0); into.z.add(at.z + size(4)) }
            Solid.Pyramid -> { into.add(at, abs(of[3]) / 2, 0.0); into.z.add(at.z + size(4)) }
            Solid.Rod, Solid.Arrow, Solid.Patch -> of.chunked(3).forEach { if (it.size == 3) into.add(Spot3(it[0], it[1], it[2])) }
            Solid.Note -> into.add(at)
        }
    }

    /** The room for everything at the start and while it moves. */
    private val base: Bounds by lazy {
        Bounds().also { all -> for (i in 0..if (moves) 16 else 0) gather(setting.at(emptyMap(), i * 0.7), all) }
    }

    private class World(val middle: Spot3, val across: Double, val up: Double, val stretch: Double, val low: Spot3, val high: Spot3)
    private var known: Pair<List<Double>, World>? = null

    private fun world(values: Map<String, Double>): World {
        val key = sliders.map { values[it.name] ?: it.start }
        known?.let { if (it.first == key) return it.second }
        val all = Bounds()
        gather(setting.at(values, 0.0), all)
        // Growing keeps a slider's effect to be seen; shrinking stops at the size of the start.
        for ((now, first) in listOf(all.x to base.x, all.y to base.y, all.z to base.z)) if (!graph || !now.some) now.add(first)
        for (range in listOf(all.x, all.y, all.z)) if (!range.some) { range.low = -1.0; range.high = 1.0 }
        if (graph && all.z.size <= 1e-9 * max(1.0, abs(all.z.high))) { all.z.low -= 1; all.z.high += 1 }
        val wide = hypot(all.x.size, all.y.size) / 2
        val stretch = if (graph) (max(all.x.size, all.y.size) * 0.62 / all.z.size).let { if (it in 0.75..1.6) 1.0 else it } else 1.0
        val solid = if (all.x.size + all.y.size + all.z.size <= 0) 1.0 else 0.0
        val middle = Spot3((all.x.low + all.x.high) / 2, (all.y.low + all.y.high) / 2, (all.z.low + all.z.high) / 2 * stretch)
        // Round things need no room for corners that are empty.
        val across = if (graph || framed) wide else farthest(setting.at(values, 0.0), middle).coerceIn(max(all.x.size, all.y.size) / 2, max(wide, 1e-9))
        return World(middle, max(across, solid), max(all.z.size * stretch / 2, solid), stretch, Spot3(all.x.low, all.y.low, all.z.low), Spot3(all.x.high, all.y.high, all.z.high))
            .also { known = key to it }
    }

    /** How far anything goes sideways from the middle, whichever way the scene is turned. */
    private fun farthest(slots: DoubleArray, middle: Spot3): Double {
        var most = 0.0
        for (i in 0..if (moves) 8 else 0) {
            val now = if (i == 0) slots else setting.at(emptyMap(), i * 1.4)
            for (body in bodies) everyTurn(body.loops, now) {
                val one = Bounds()
                when (body) {
                    is SolidBody -> if (body.solid in setOf(Solid.Rod, Solid.Arrow, Solid.Patch)) {
                        body.of.map { it.at(now) }.chunked(3).forEach { if (it.size == 3) most = max(most, hypot(it[0] - middle.x, it[1] - middle.y).takeIf { far -> far.isFinite() } ?: 0.0) }
                    } else {
                        reach(body, body.of.map { it.at(now) }, now, one)
                        val square = body.solid == Solid.Block || body.solid == Solid.Pyramid
                        if (one.x.some) most = max(most, hypot((one.x.low + one.x.high) / 2 - middle.x, (one.y.low + one.y.high) / 2 - middle.y) + if (square) hypot(one.x.size, one.y.size) / 2 else one.x.size / 2)
                    }
                    is SculptureBody -> most = max(most, body.sculpture.shell.points.let { p -> (0 until p.size / 3).maxOf { hypot(p[3 * it] - middle.x, p[3 * it + 1] - middle.y) } })
                    is PathBody -> path(body, now, 40).forEach { if (it.real) most = max(most, hypot(it.x - middle.x, it.y - middle.y)) }
                    is SurfaceBody -> { val (a, b, c, d) = ends(body, now); most = max(most, hypot(max(abs(a - middle.x), abs(b - middle.x)), max(abs(c - middle.y), abs(d - middle.y)))) }
                }
            }
        }
        return most
    }

    private fun path(body: PathBody, slots: DoubleArray, least: Int): List<Spot3> {
        val from = body.from.at(slots); val to = body.to.at(slots)
        val count = max(least, min(260, (abs(to - from) * 9).let { if (it.isFinite()) it.toInt() else least }))
        return List(count + 1) { i -> slots[body.slot] = from + (to - from) * i / count; Spot3(body.x.at(slots), body.y.at(slots), body.z.at(slots)) }
    }

    override fun height(width: Float, type: Lettering): Float {
        val world = world(emptyMap())
        val tilt = eye[1]?.at(setting.at(emptyMap(), 0.0)) ?: FIRST_TILT
        val shape = (world.across * abs(sin(tilt)) + world.up * abs(cos(tilt))) / world.across
        return ((width - 2 * SIDE) * shape.toFloat() + 2 * SIDE + 16).coerceIn(min(230f, width * 0.6f), min(1.08f * width, 430f))
    }

    // Drawing

    private fun spun(sheet: Sheet) = if (view?.spins == true) 0.35 * sheet.seconds else 0.0
    private fun turn(sheet: Sheet) = (sheet.values[TURNED] ?: ((eye[0]?.at(sheet.slots) ?: FIRST_TURN) + (sheet.values[SWING] ?: 0.0) * FULL_SWING)) + spun(sheet)
    private fun tilt(sheet: Sheet) = (sheet.values[TILTED] ?: eye[1]?.at(sheet.slots) ?: FIRST_TILT).coerceIn(-1.45, PI / 2)

    /** Once all the way round, or some of it when something moves in there. */
    override fun tour(share: Double) = if (view?.spins == true) emptyMap() else mapOf(SWING to 2 * PI / FULL_SWING * (if (moves) 0.3 else 1.0) * (share + gently(share)) / 2)

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val world = world(sheet.values)
        val turn = turn(sheet)
        val tilt = tilt(sheet)
        val area = Rect(0f, top, sheet.width, top + height)
        val room = min(sheet.width / 2 - SIDE, 2000f)
        val near = 1.07
        val scale = min(room / (world.across * near), (height / 2 - SIDE) / (near * (world.across * abs(sin(tilt)) + world.up * abs(cos(tilt))))) * (eye[2]?.at(sheet.slots)?.coerceIn(0.2, 8.0) ?: 1.0) * (sheet.values[ZOOM] ?: 1.0)
        val camera = Camera(turn, tilt, world.middle, sheet.width / 2.0, top + height / 2.0, scale, hypot(world.across, world.up))
        val pile = Pile(camera, sheet)
        val labels = Labels(sheet, area)
        if (stands && tilt > 0.08) shadow(sheet, world, camera)
        if (framed) axes(sheet, world, camera, pile, labels)
        fill(sheet, world, camera, pile, labels)
        pile.draw()
        labels.draw()
        sheet.grabs += Grab(area, turn - spun(sheet), tilt, -1.4..PI / 2, null)
    }

    /** Puts everything on the [pile]. */
    private fun fill(sheet: Sheet, world: World, camera: Camera, pile: Pile, labels: Labels) {
        val slots = sheet.slots
        val scale = camera.scale
        fun at(x: Double, y: Double, z: Double) = Spot3(x, y, z * world.stretch)
        balls = if (bodies.any { it is SolidBody && it.solid == Solid.Rod }) roundThings(slots, world.stretch) else emptyList()
        for (body in bodies) {
            var all = 0
            everyTurn(body.loops, slots) { all++ }
            everyTurn(body.loops, slots) { index ->
                if (!body.style.isShown(slots)) return@everyTurn
                val alpha = if (body.style.faint) 0.3f else 1f
                val thin = 2.1 * body.style.weight / scale * if (all > 24) 0.6 else 1.0
                when (body) {
                    is SolidBody -> solid(body, index, body.of.map { it.at(slots) }, Builder(pile, camera, body.part, body.style.ink ?: Ink.Teal, alpha), camera, labels, thin, all, world.stretch, slots)
                    is PathBody -> {
                        val points = path(body, slots, 60).map { at(it.x, it.y, it.z) }
                        Builder(pile, camera, body.part, body.style.ink ?: Ink.Blue, alpha).tube(points, thin, if (all > 8) 5 else 8, body.style.dashed)
                        val end = points.lastOrNull { it.real }
                        if (end != null) label(body.style, slots, camera.place(end), 6f, labels, body.part)
                    }
                    is SculptureBody -> Builder(pile, camera, body.part, body.style.ink ?: Ink.Teal, if (body.sculpture == Sculpture.KleinBottle) 0.86f else alpha).shell(body.sculpture.shell, body.style.ink?.let(::listOf) ?: HEIGHTS)
                    is SurfaceBody -> surface(sheet, body, world, camera, pile, labels, alpha)
                }
            }
        }
    }

    /** All that is there, seen from one side and from the opposite one, so that each face can be seen in one of them. */
    fun shots(): List<Pair<Camera, Pile>> {
        val world = world(emptyMap())
        return listOf(0.62 to 0.5, 0.62 + PI to -0.5).map { (turn, tilt) ->
            val size = max(world.across, world.up)
            val sheet = Sheet(2 * SHOT.toFloat(), 0f, Lettering(1f) { _, _, _ -> 0f }, setting.at(emptyMap(), 0.0), emptyMap())
            val camera = Camera(turn, tilt, world.middle, 0.0, 0.0, SHOT / size, 1e5 * size)
            camera to Pile(camera, sheet, deep = true).also { fill(sheet, world, camera, it, Labels(sheet, Rect(0f, 0f, sheet.width, sheet.width))) }
        }
    }

    /** Whether it is made of things that could stand on a table, so that a shadow under them gives them weight. */
    private val stands = !moves && !framed && bodies.all { it is SculptureBody || it is SolidBody && it.solid in STANDING && !it.style.faint } && bodies.any { it !is SolidBody || it.solid != Solid.Note }

    /** A soft shadow on the ground below, darkest in the middle. */
    private fun shadow(sheet: Sheet, world: World, camera: Camera) {
        val low = world.low.z * world.stretch - 0.06 * world.across
        for (ring in 1..SHADOWS) {
            val radius = world.across * (0.98 - 0.78 * ring / SHADOWS)
            val points = FloatArray(2 * 48)
            for (i in 0 until 48) (2 * PI * i / 48).let { a ->
                val seen = camera.place(Spot3(world.middle.x + radius * cos(a), world.middle.y + radius * sin(a), low))
                points[2 * i] = seen.x; points[2 * i + 1] = seen.y
            }
            sheet.add(Fill(bodies[0].part, Ink.Black, points, alpha = 0.015f))
        }
    }

    /** The balls that hide what is inside them: where they are, and how large. */
    private var balls: List<Pair<Spot3, Double>> = emptyList()

    private fun roundThings(slots: DoubleArray, stretch: Double) = buildList {
        for (body in bodies) if (body is SolidBody && body.solid == Solid.Ball && body.of.size > 3 && !body.style.faint) everyTurn(body.loops, slots) {
            if (size < 60 && body.style.isShown(slots)) body.of.map { it.at(slots) }.let { add(Spot3(it[0], it[1], it[2] * stretch) to abs(it[3])) }
        }
    }

    /** A ball is drawn flat, so a stick from its middle would show through it. This takes away what is inside. */
    private fun outside(points: List<Spot3>): List<Spot3> {
        val near = balls.filter { (at, radius) -> points.any { (it - at).size < radius } }
        if (near.isEmpty()) return points
        return finer(points, 5).map { point -> if (near.any { (at, radius) -> (point - at).size < radius * 0.98 }) Spot3(Double.NaN, 0.0, 0.0) else point }
    }

    private fun label(style: Style, slots: DoubleArray, at: Seen, radius: Float, labels: Labels, part: Int, inside: Ink? = null, quiet: Boolean = false, coloured: Boolean = true) {
        val text = style.label?.at(slots).orEmpty().trim()
        if (text.isEmpty()) return
        val size = ((style.size?.at(slots)?.toFloat() ?: if (quiet) SMALL else NORMAL).takeIf { it.isFinite() } ?: NORMAL).coerceIn(9f, 40f)
        labels.add(part, text, (if (coloured) style.ink else null) ?: if (style.ink == Ink.Quiet) Ink.Quiet else Ink.Line, at, radius, size, inside)
    }

    private fun solid(body: SolidBody, index: Int, of: List<Double>, make: Builder, camera: Camera, labels: Labels, thin: Double, all: Int, stretch: Double, slots: DoubleArray) {
        if (of.any { !it.isFinite() }) return
        val by = body.style.turn?.at(slots)?.takeIf { it.isFinite() } ?: 0.0
        val at = Spot3(of[0], of[1], of[2] * stretch)
        fun size(i: Int) = abs(of.getOrElse(i) { of.getOrElse(3) { 1.0 } })
        fun px(size: Double) = (size * camera.scale * camera.place(at).grows).toFloat()
        val ink = body.style.ink ?: Ink.Teal
        fun name(place: Spot3, radius: Float, inside: Boolean = false) = label(body.style, slots, camera.place(place), radius, labels, body.part, if (inside && !body.style.faint) ink else null, coloured = body.solid in LINES)
        val sides = if (all > 60) 10 else if (all > 12) 16 else 30
        when (body.solid) {
            Solid.Ball -> {
                val radius = if (of.size > 3) abs(of[3]) else 6.0 / camera.scale
                make.ball(at, radius)
                name(at, px(radius), inside = true)
            }
            Solid.Block -> {
                make.block(at, size(3), size(4), size(5), by)
                // On the block itself where there is room, or else above it.
                val room = px(min(size(3), size(5))) / 2
                if (room > 11 && body.style.label != null) name(at, room, inside = true) else name(at + Spot3(0.0, 0.0, size(5) / 2), 4f)
            }
            Solid.Rod, Solid.Arrow -> {
                val points = of.chunked(3).filter { it.size == 3 }.map { Spot3(it[0], it[1], it[2] * stretch) }
                val radius = body.style.size?.at(slots)?.takeIf { it > 0 && it < 5 && body.style.label == null } ?: thin
                if (body.solid == Solid.Rod) {
                    if (body.style.dashed) make.tube(finer(points, 40), radius, 8, dashed = true) else make.tube(outside(finer(points, 10)), radius, if (all > 60) 6 else 9)
                    name(points[points.size / 2].let { if (points.size == 2) (points[0] + points[1]) * 0.5 else it }, 5f)
                } else {
                    val last = points.last(); val before = points[points.size - 2]
                    val long = (last - before).size
                    val head = min(8 * radius, long * 0.4)
                    if (long > 1e-12) {
                        val neck = last - (last - before).unit * head
                        make.tube(finer(points.dropLast(1) + neck, 10), radius, 8, body.style.dashed)
                        make.round(neck, last, min(3.0 * radius, head * 0.45), 0.0, 14)
                    }
                    name(last, 7f)
                }
            }
            Solid.Cylinder -> { val h = Spot3(0.0, 0.0, size(4) / 2).leaned(by); make.round(at - h, at + h, abs(of[3]), abs(of[3]), sides); name(at + h, 4f) }
            Solid.Cone -> { val h = Spot3(0.0, 0.0, of.getOrElse(4) { 2 * size(3) }).leaned(by); make.round(at, at + h, abs(of[3]), 0.0, sides); name(at + h, 5f) }
            Solid.Torus -> { make.torus(at, by, abs(of[3]), of.getOrNull(4)?.let(::abs) ?: (abs(of[3]) * 0.3)); name(at + Spot3(0.0, 0.0, size(4)), 5f) }
            Solid.Pyramid -> { make.pyramid(at, abs(of[3]), of.getOrElse(4) { abs(of[3]) }, by); name(at + Spot3(0.0, 0.0, of.getOrElse(4) { abs(of[3]) }), 5f) }
            Solid.Ring, Solid.Disc -> {
                val round = List(73) { i -> (2 * PI * i / 72).let { at + (Spot3(cos(it), sin(it), 0.0) * abs(of[3])).leaned(by) } }
                if (body.solid == Solid.Disc) make.face(round.dropLast(1), twoSided = true)
                else if (body.style.ink == null || body.style.ink == Ink.Quiet || body.style.weight < 1 || body.style.dashed) make.line(round, 1.8f, body.style.dashed, if (body.style.ink == Ink.Quiet) 0.55f else 1f)
                else make.tube(round, thin, 7)
                name(round[(index * 7 + 9) % 72], 4f)
            }
            Solid.Patch -> {
                val points = of.chunked(3).filter { it.size == 3 }.map { Spot3(it[0], it[1], it[2] * stretch) }
                make.face(points, twoSided = true)
                name(points.reduce { a, b -> a + b } * (1.0 / points.size), 4f)
            }
            Solid.Note -> name(at, 0f)
        }
    }

    private fun Spot3.leaned(by: Double) = if (by == 0.0) this else Spot3(x * cos(by) + z * sin(by), y, -x * sin(by) + z * cos(by))

    /** More places along the same line, so that its pieces pass in front of and behind things in the right order. */
    private fun finer(points: List<Spot3>, pieces: Int): List<Spot3> = if (points.size > 24) points else buildList {
        for (i in 0 until points.size - 1) for (k in 0 until pieces) add(points[i] + (points[i + 1] - points[i]) * (k.toDouble() / pieces))
        add(points.last())
    }

    private fun surface(sheet: Sheet, body: SurfaceBody, world: World, camera: Camera, pile: Pile, labels: Labels, alpha: Float) {
        val slots = sheet.slots
        val (x0, x1, y0, y1) = ends(body, slots)
        val grid = if (surfaces.size > 2) 20 else GRID
        val heights = heights(body, slots, grid)
        val low = world.low.z; val high = world.high.z
        val slack = (high - low) * 0.02
        for (row in heights) for (i in row.indices) if (row[i] > high + slack || row[i] < low - slack) row[i] = Double.NaN
        fun at(i: Int, j: Int, z: Double) = Spot3(x0 + (x1 - x0) * i / grid, y0 + (y1 - y0) * j / grid, z * world.stretch)
        val only = body.style.ink ?: if (surfaces.size > 1) listOf(Ink.Blue, Ink.Orange, Ink.Green, Ink.Purple)[surfaces.indexOf(body) % 4] else null
        Builder(pile, camera, body.part, only ?: Ink.Blue, alpha).surface(heights, ::at) { z ->
            if (only != null) Triple(only, only, 0f) else {
                val share = ((z - low) / (high - low)).coerceIn(0.0, 1.0) * (HEIGHTS.size - 1)
                val step = min(share.toInt(), HEIGHTS.size - 2)
                Triple(HEIGHTS[step], HEIGHTS[step + 1], (share - step).toFloat())
            }
        }
        val top = (0..grid).flatMap { j -> (0..grid).map { i -> Triple(i, j, heights[j][i]) } }.filter { it.third.isFinite() }
        if (top.isEmpty()) return
        if (surfaces.size > 1) top.maxBy { it.third }.let { (i, j, z) -> label(body.style, slots, camera.place(at(i, j, z)), 6f, labels, body.part) }
        // What a finger points at.
        val px = sheet.values[PIN_X]; val py = sheet.values[PIN_Y]
        if (px == null || py == null || body !== surfaces[0] || sheet.values[HOLD].let { it == null || it < 0 }) return
        val (i, j, z) = top.minBy { (i, j, z) -> camera.place(at(i, j, z)).let { hypot(it.x - px, it.y - py).toDouble() - it.near * camera.scale * 0.02 } }
        val seen = camera.place(at(i, j, z))
        if (hypot(seen.x - px, seen.y - py) > 26 || sheet.values[TURNED] != sheet.values[HOLD_TURN] || sheet.values[TILTED] != sheet.values[HOLD_TILT]) return
        pile.mark(1e5 / camera.scale, Disc(body.part, Ink.Ground, seen.x, seen.y, 9f))
        pile.mark(1.1e5 / camera.scale, Disc(body.part, Ink.Line, seen.x, seen.y, 6f))
        val place = at(i, j, z)
        sheet.readout = "At ${names[0]} = ${written(place.x, 2)} and ${names[1]} = ${written(place.y, 2)}, ${names[2]} is ${written(z)}."
    }

    /** The ground with its lines, and three edges with numbers on the sides where they hide nothing. */
    private fun axes(sheet: Sheet, world: World, camera: Camera, pile: Pile, labels: Labels) {
        val low = world.low; val high = world.high
        fun at(x: Double, y: Double, z: Double) = Spot3(x, y, z * world.stretch)
        val make = Builder(pile, camera, bodies[0].part, Ink.Quiet, 1f)
        val back = -1e5 / camera.scale
        val xs = ticks(low.x, high.x, 5); val ys = ticks(low.y, high.y, 5); val zs = ticks(low.z, high.z, 4)
        for (x in xs + low.x + high.x) make.line(listOf(at(x, low.y, low.z), at(x, high.y, low.z)), 1.2f, strength = 0.38f, lift = back)
        for (y in ys + low.y + high.y) make.line(listOf(at(low.x, y, low.z), at(high.x, y, low.z)), 1.2f, strength = 0.38f, lift = back)
        fun near(x: Double, y: Double) = camera.place(at(x, y, low.z))
        val frontY = if (near((low.x + high.x) / 2, low.y).near > near((low.x + high.x) / 2, high.y).near) low.y else high.y
        val frontX = if (near(low.x, (low.y + high.y) / 2).near > near(high.x, (low.y + high.y) / 2).near) low.x else high.x
        val corners = listOf(low.x to low.y, low.x to high.y, high.x to low.y, high.x to high.y)
        val (zx, zy) = corners.minBy { near(it.first, it.second).x }
        for ((a, b) in listOf(
            at(low.x, frontY, low.z) to at(high.x, frontY, low.z), at(frontX, low.y, low.z) to at(frontX, high.y, low.z), at(zx, zy, low.z) to at(zx, zy, high.z),
        )) make.line(finer(listOf(a, b), 8), 2f, lift = back / 2)
        val centre = camera.place(at((low.x + high.x) / 2, (low.y + high.y) / 2, low.z))
        fun number(value: Double, places: Int, at: Seen, dx: Float, dy: Float) {
            val away = hypot(dx, dy).takeIf { it > 0 } ?: return
            sheet.numbers += Words(bodies[0].part, Ink.Quiet, at.x + dx / away * 13, at.y + dy / away * 13, written(value, places), SMALL)
        }
        fun side(all: List<Double>, name: String, place: (Double) -> Spot3) {
            val places = placesFor(if (all.size > 1) all[1] - all[0] else 1.0)
            val seen = all.map { camera.place(place(it)) }
            val middle = camera.place(place((all.first() + all.last()) / 2))
            val dx = middle.x - centre.x; val dy = middle.y - centre.y
            val narrow = seen.size > 1 && hypot(seen[1].x - seen[0].x, seen[1].y - seen[0].y) < 24
            for (i in all.indices) if (!narrow || i % 2 == 0) number(all[i], places, seen[i], dx, dy)
            val far = hypot(dx, dy).takeIf { it > 0 } ?: return
            val space = 15 + sheet.type.high(SMALL)
            sheet.numbers += Words(bodies[0].part, Ink.Line, middle.x + dx / far * space, middle.y + dy / far * space, name, SMALL, bold = true)
        }
        if (xs.isNotEmpty()) side(xs, names[0]) { at(it, frontY, low.z) }
        if (ys.isNotEmpty()) side(ys, names[1]) { at(frontX, it, low.z) }
        if (abs(cos(tilt(sheet))) > 0.3) {
            val places = placesFor(if (zs.size > 1) zs[1] - zs[0] else 1.0)
            for (z in zs) camera.place(at(zx, zy, z)).let { sheet.numbers += Words(bodies[0].part, Ink.Quiet, it.x - 6, it.y, written(z, places), SMALL, align = 1) }
            camera.place(at(zx, zy, high.z)).let { sheet.numbers += Words(bodies[0].part, Ink.Line, it.x, it.y - sheet.type.high(SMALL) * 0.8f, names[2], SMALL, bold = true) }
        }
        labels.taken += sheet.numbers.map { labels.box(it) }
    }

    override fun describe(slots: DoubleArray): String {
        val said = ArrayList<String>()
        for (body in surfaces) {
            val (x0, x1, y0, y1) = ends(body, slots)
            val all = sensible(heights(body, slots, GRID).flatMap { it.asList() })
            said += "A surface in three dimensions, ${names[2]} = ${body.written}, with ${names[0]} from ${written(x0)} to ${written(x1)} and ${names[1]} from ${written(y0)} to ${written(y1)}. " +
                if (all.some) "Its height goes from ${written(all.low)} to ${written(all.high)}." else "It has no height here."
        }
        val names = LinkedHashSet<String>()
        for (body in bodies) if (body is SculptureBody) said += "${body.sculpture.title}, in three dimensions." else if (body !is SurfaceBody) {
            var turns = 0
            everyTurn(body.loops, slots) { if (turns++ < 12) body.style.label?.at(slots)?.trim()?.takeIf { it.isNotEmpty() }?.let { names += it } }
        }
        if (names.isNotEmpty()) said += "It shows ${listed(names.take(16).toList())} in three dimensions."
        else if (surfaces.isEmpty() && bodies.none { it is SculptureBody }) said += "It shows ${listed(bodies.map { (it as? SolidBody)?.solid?.said ?: "a path" }.distinct())} in three dimensions."
        return said.joinToString(" ")
    }

    private companion object {
        const val SIDE = 18f
        const val SHADOWS = 14
        val STANDING = setOf(Solid.Ball, Solid.Block, Solid.Cylinder, Solid.Cone, Solid.Pyramid, Solid.Torus, Solid.Rod, Solid.Note)
        /** Their names stand beside a line of the same colour, and the others beside a thing that needs no second hint. */
        val LINES = setOf(Solid.Rod, Solid.Arrow, Solid.Ring)
    }
}

/**
 * Names beside things in space. The nearest thing gets its place first, and the others move up or down until they can be
 * read. A name that had to move far has a line to its thing.
 */
internal class Labels(private val sheet: Sheet, private val area: Rect) {
    private class One(val part: Int, val text: String, val ink: Ink, val at: Seen, val radius: Float, val size: Float, val inside: Ink?)
    private val all = ArrayList<One>()
    val taken = ArrayList<Rect>()

    fun add(part: Int, text: String, ink: Ink, at: Seen, radius: Float, size: Float, inside: Ink?) {
        if (at.x.isFinite() && at.y.isFinite() && all.size < 80) all += One(part, text, ink, at, radius, size, inside)
    }

    fun box(words: Words): Rect {
        val wide = sheet.type.width(words.text, words.size, words.bold)
        val high = sheet.type.high(words.size)
        return Rect(words.x - wide * (words.align + 1) / 2, words.y - high / 2, words.x + wide * (1 - words.align) / 2, words.y + high / 2)
    }

    fun draw() {
        for (words in sheet.numbers) sheet.add(words)
        sheet.numbers.clear()
        // Things that are repeated share one name, on the nearest of them.
        for (one in all.sortedByDescending { it.at.near }.distinctBy { it.part to it.text }) {
            val lines = sheet.type.wrap(one.text, one.size, false, min(area.width * 0.5f, 190f), 3)
            val wide = lines.maxOf { sheet.type.width(it, one.size) }
            val high = lines.size * sheet.type.high(one.size)
            if (one.inside != null && hypot(wide, high) < 1.7f * one.radius) {
                val rect = Rect.around(one.at.x, one.at.y, wide, high)
                if (taken.none { it.meets(rect) }) {
                    taken += rect
                    sheet.lines(one.part, readable(Ink.Ground, one.inside), one.at.x, one.at.y, lines, one.size, bold = true)
                    continue
                }
            }
            val x = one.at.x.coerceIn(area.left + wide / 2, max(area.left + wide / 2, area.right - wide / 2))
            val gap = one.radius + high / 2 + if (one.radius > 0) 3f else 0f
            fun tried(way: Int): Float {
                var y = one.at.y + way * gap
                repeat(12) {
                    val rect = Rect.around(x, y, wide + 4, high)
                    val hit = taken.firstOrNull { it.meets(rect) } ?: return y
                    y = if (way < 0) hit.top - high / 2 - 0.5f else hit.bottom + high / 2 + 0.5f
                }
                return Float.NaN
            }
            val up = tried(-1); val down = tried(1)
            fun cost(y: Float, more: Float) = if (y.isNaN() || y - high / 2 < area.top - 6 || y + high / 2 > area.bottom + 6) 1e6f else abs(y - one.at.y) + more
            val y = if (cost(up, 0f) <= cost(down, 10f)) up else down
            if (y.isNaN()) continue
            val moved = abs(y - one.at.y) - gap
            if (moved > 12) sheet.add(Stroke(one.part, Ink.Quiet, floatArrayOf(one.at.x, one.at.y + if (y < one.at.y) -one.radius else one.radius, x, y + if (y < one.at.y) high / 2 else -high / 2), 1.4f, alpha = 0.7f))
            taken += Rect.around(x, y, wide + 4, high)
            sheet.lines(one.part, readable(one.ink), x, y, lines, one.size)
        }
    }
}
