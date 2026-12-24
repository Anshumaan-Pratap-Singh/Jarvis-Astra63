package dev.jarvis.astra63.core.visual

/** How much work one line, and the whole picture, may ask for in every frame. */
private const val MOST_WORK = 400_000L
private const val ALL_WORK = 1_200_000L
private const val SPACE = 26f

/** A film moves no more sliders than this. */
private const val MOST_MOVED = 3

/** A picture made of [lines]. Lines that cannot be drawn are left out and explained. */
internal class Drawing(private val lines: List<PictureLine>) : Picture {
    /** Lines that are wrong, and why. */
    val troubles = LinkedHashMap<PictureLine, String>()

    /** Lines that use a name nothing has explained yet. */
    val waiting = LinkedHashMap<PictureLine, String>()

    override val sliders: List<Slider> = lines.flatMap { line -> line.items.mapNotNull { (it as? SliderItem)?.slider } }.distinctBy { it.name }
    override val title: String = lines.firstNotNullOfOrNull { line -> line.items.firstNotNullOfOrNull { (it as? TitleItem)?.text } }.orEmpty()

    private val named: Map<String, Binder.Let> = buildMap {
        for (line in lines) for (item in line.items) if (item is LetItem) put(item.let.name, item.let)
        // Something the owner can change comes before something fixed.
        for (slider in this@Drawing.sliders) put(slider.name, Binder.Let(slider.name))
    }
    private val binder = Binder(named)
    private val sliderSlots = sliders.map { binder.slider(it.name) }
    internal val blocks = ArrayList<Block>()
    private var work = 0L
    private var moving = false
    private val plane: Plane?
    override val moves: Boolean
    override val turns get() = blocks.any { it.turns }

    val kept: List<PictureLine>
    val shows get() = blocks.isNotEmpty()
    override val source: String

    init {
        checkLets()
        plane = build()
        kept = lines.filter { it !in troubles && it !in waiting }
        source = kept.joinToString("\n") { it.text }
        moves = moving
    }

    // Looking up names

    /** Explains a let that cannot work, even when nothing uses it. */
    private fun checkLets() {
        val own = HashSet<String>(listOf("x", "s", "i"))
        for (line in lines) for (item in line.items) when (item) {
            is ShapeItem -> item.loops.mapTo(own) { it.name }
            is CurveItem -> { item.loops.mapTo(own) { it.name }; item.name?.let { own += it } }
            is PlotItem -> { item.loops.mapTo(own) { it.name }; item.name?.let { own += it } }
            is SolidItem -> item.loops.mapTo(own) { it.name }
            is SurfaceItem -> { item.loops.mapTo(own) { it.name }; own += "y" }
            is ChartItem -> item.loop?.let { own += it.name }
            else -> {}
        }
        for (line in lines) for (item in line.items) if (item is LetItem) attempt(line) {
            val missing = (binder.unknown(item.let.body!!) - item.let.inputs.toSet() - own).firstOrNull()
            if (missing != null) throw unexplained(missing)
            if (item.let.inputs.isEmpty() && binder.unknown(item.let.body).isEmpty() && named[item.let.name] === item.let) binder.bind(Name(item.let.name))
        }
    }

    private fun unexplained(name: String) = Missing(name, "nothing explains “$name”. Add a line such as “let $name = 2” or “slider $name 0 to 10”")

    private inline fun attempt(line: PictureLine, act: () -> Unit) {
        try { act() } catch (e: Puzzled) { troubles[line] = e.message!! }
        catch (e: Missing) { waiting[line] = e.message!! }
    }

    private fun bind(label: Label?, own: Map<String, Int> = emptyMap()): Wording? =
        label?.let { Wording(it.parts.map { part -> if (part is Node) bind(part, own) else part }) }

    private fun bind(node: Node, own: Map<String, Int> = emptyMap()) = binder.bind(node, own).also { moving = moving || it.moves }

    private fun bind(look: Look, own: Map<String, Int>) = Style(
        look.ink, bind(look.label, own), look.size?.let { bind(it, own) }, look.weight, look.dashed, look.hollow, look.faint,
        look.shown?.let { bind(it, own) }, look.turn?.let { bind(it, own) },
    )

    private class Looped(val turns: List<Turns>, val own: Map<String, Int>)

    private fun bind(loops: List<Loop>): Looped {
        val own = HashMap<String, Int>()
        val turns = loops.map { loop ->
            val from = bind(loop.from, own)
            val to = bind(loop.to, own)
            val step = loop.step?.let { bind(it, own) }
            val slot = binder.slot()
            own[loop.name] = slot
            Turns(slot, from, to, step)
        }
        return Looped(turns, own)
    }

    /** The most times the loops go round wherever the sliders are. Throws when that is too many. */
    private fun times(turns: List<Turns>): Long {
        if (turns.isEmpty()) return 1
        var most = 0.0
        for (slots in extremes()) {
            val outer = turns[0].count(slots)
            var count = outer
            if (turns.size > 1) {
                var inner = 0.0
                for (i in 0 until minOf(outer, 50.0).toInt()) { turns[0].set(slots, i); inner = maxOf(inner, turns[1].count(slots)) }
                count = outer * inner
            }
            most = maxOf(most, count)
        }
        if (most > MOST_TURNS) throw Puzzled("it repeats ${written(most, 0)} times. Use at most $MOST_TURNS")
        return most.toLong()
    }

    private fun charge(times: Long, cost: Int) {
        val all = maxOf(1, times) * cost
        if (all > MOST_WORK || work + all > ALL_WORK) throw Puzzled("it takes too long to draw. Use a simpler formula or fewer repeats")
        work += all
    }

    /** The name a graph's or curve's formulas work on. */
    private fun variable(sums: List<Node>, given: String?, own: Set<String>, usual: String): String {
        val free = sums.flatMapTo(LinkedHashSet()) { binder.free(it) } - own
        return when {
            given != null && given in free -> given
            usual in free -> usual
            else -> free.filter { it != "t" && it != "time" && !isConstant(it) }.singleOrNull() ?: given ?: if ("t" in free) "t" else usual
        }
    }

    // Building

    private fun build(): Plane? {
        val things = ArrayList<Thing>()
        var view: ViewItem? = null
        var viewNodes: List<Formula?>? = null
        var axes: AxesItem? = null
        val links = ArrayList<Pair<PictureLine, LinkItem>>()
        val readouts = ArrayList<Readouts.One>()
        var compare: Pair<PictureLine, CompareItem>? = null
        val rows = ArrayList<Pair<PictureLine, RowItem>>()
        // Each block takes the place of the first line that belongs to it.
        val order = ArrayList<Pair<Int, () -> Block?>>()
        var planeAt = -1
        val inSpace = lines.any { line -> line.items.any { it is SpaceItem || it is SolidItem || it is SurfaceItem || it is SculptureItem || it is CurveItem && it.z != null } }
        val bodies = ArrayList<Body>()
        var spaceAt = -1
        var eye: SpaceItem? = null
        var flat = false

        for ((at, line) in lines.withIndex()) if (line !in troubles && line !in waiting) attempt(line) {
            for (item in line.items) when (item) {
                is ViewItem -> {
                    viewNodes = listOf(item.x?.first, item.x?.second, item.y?.first, item.y?.second).map { node -> node?.let { binder.bind(it) } }
                    view = item
                }
                is AxesItem -> axes = item
                is SpaceItem -> { bind(item.turn ?: Constant(0.0)); bind(item.tilt ?: Constant(0.0)); eye = item; if (item.spins) moving = true }
                is FlatItem -> flat = true
                is SolidItem, is SurfaceItem, is SculptureItem -> { bodies += body(line.part, item); if (spaceAt < 0) spaceAt = at }
                is ShapeItem, is CurveItem -> if (inSpace) { bodies += body(line.part, raised(item)); if (spaceAt < 0) spaceAt = at }
                    else { things += thing(line.part, item, line.items.indexOf(item)); if (planeAt < 0) planeAt = at }
                is PlotItem -> { things += thing(line.part, item, line.items.indexOf(item)); if (planeAt < 0) planeAt = at }
                is ChartItem -> if (item.chart == Chart.Points) { things += points(line.part, item); if (planeAt < 0) planeAt = at } else chart(line.part, item).let { block -> order += at to { block } }
                is FractalItem -> Fractal(line.part, item.kind).let { block -> order += at to { block } }
                is PaintingItem -> Painting(line.part, item.pixels, item.shows).let { block -> order += at to { block } }
                is StepsItem -> steps(line.part, item).let { block -> order += at to { block } }
                is LinkItem -> { bind(item.label); bind(item.from.text); bind(item.to.text); links += line to item }
                is TimelineItem -> Timeline(line.part, item.events, item.events.map { bind(it.text)!! }, ::start).let { block -> order += at to { block } }
                is CompareItem -> compare = line to item
                is RowItem -> { if (compare == null) throw Puzzled("row needs a compare line above it, such as compare \"\" \"Tea\" \"Coffee\""); item.cells.forEach { bind(it) }; rows += line to item }
                is ReadoutItem -> {
                    val value = bind(item.value)
                    readouts += Readouts.One(line.part, bind(item.label) ?: Wording(listOf(item.written)), value, item.unit)
                }
                is TitleItem, is SayItem, is SliderItem, is LetItem, is KeptItem -> {}
            }
        }
        if (axes != null && things.isEmpty() && bodies.isEmpty()) axes = null
        var plane: Plane? = null
        if (things.isNotEmpty()) {
            val nodes = viewNodes
            val window: ((DoubleArray) -> World)? = if (view == null || nodes == null) null else { slots ->
                fun range(a: Formula?, b: Formula?) = Range().also { if (a != null && b != null) { it.add(a.at(slots)); it.add(b.at(slots)) } }
                World(range(nodes[0], nodes[1]), range(nodes[2], nodes[3]))
            }
            plane = Plane(things, window, axes.takeIf { bodies.isEmpty() }, sliders, moving, !flat, ::slots)
            order += planeAt to { plane }
        }
        if (bodies.isNotEmpty()) {
            val look = eye
            val nodes = listOf(look?.turn, look?.tilt, look?.zoom).map { node -> node?.let { bind(it) } }
            order += spaceAt to { Space(bodies, look, nodes, axes, sliders, moving, ::slots) }
        }
        if (links.isNotEmpty()) order += lines.indexOf(links[0].first) to { diagram(links) }
        compare?.let { (line, item) -> order += lines.indexOf(line) to { comparison(line, item, rows) } }
        blocks += order.sortedBy { it.first }.mapNotNull { it.second() }
        // Live numbers go last, next to the sliders that change them.
        if (readouts.isNotEmpty()) blocks += Readouts(readouts, start(), extremes(times = true))
        return plane
    }

    private fun thing(part: Int, item: Item, index: Int): Thing = when (item) {
        is ShapeItem -> {
            val loops = bind(item.loops)
            val of = item.of.map { bind(it, loops.own) } + if (item.shape == Shape.Sides) listOf(Formula.of(item.sides.toDouble())) else emptyList()
            val style = bind(item.look, loops.own)
            charge(times(loops.turns), of.sumOf { it.cost } + 20)
            ShapeThing(part, style, loops.turns, item.shape, of, item.sides)
        }
        is CurveItem -> {
            val loops = bind(item.loops)
            val name = variable(listOf(item.x, item.y), item.name, loops.own.keys, "s")
            val slot = binder.slot()
            val own = loops.own + (name to slot)
            val x = bind(item.x, own)
            val y = bind(item.y, own)
            charge(times(loops.turns), (x.cost + y.cost) * 60)
            CurveThing(part, bind(item.look, loops.own), loops.turns, x, y, slot, item.from?.let { bind(it, loops.own) } ?: Formula.of(0.0), item.to?.let { bind(it, loops.own) } ?: Formula.of(2 * Math.PI))
        }
        is PlotItem -> {
            val loops = bind(item.loops)
            val name = variable(listOfNotNull(item.y, item.other), item.name, loops.own.keys, "x")
            val slot = binder.slot()
            val own = loops.own + (name to slot)
            val y = bind(item.y, own)
            val other = item.other?.let { bind(it, own) }
            val times = times(loops.turns)
            if (times > 24) throw Puzzled("it draws ${written(times.toDouble(), 0)} graphs. Use at most 24")
            charge(times, (y.cost + (other?.cost ?: 0)) * 60)
            val inPi = listOfNotNull(item.from, item.to).any { mentionsPi(it) }
            PlotThing(part, bind(item.look, loops.own), loops.turns, index, y, other, item.shade, slot, name, item.from?.let { bind(it, loops.own) }, item.to?.let { bind(it, loops.own) }, inPi)
        }
        else -> error("not in the plane")
    }

    /** Something flat that was drawn into a scene in space lies on the ground, or gets a z when it has three numbers for each place. */
    private fun raised(item: Item): Item {
        if (item is CurveItem) return if (item.z != null) item else CurveItem(item.x, item.y, item.name, item.from, item.to, item.look, item.loops, Constant(0.0))
        val shape = item as ShapeItem
        val of = shape.of
        val ground = Constant(0.0)
        fun solid(kind: Solid, numbers: List<Node>) = SolidItem(kind, numbers, shape.look, shape.loops)
        fun places() = if (of.size % 3 == 0) of else of.chunked(2).flatMap { it + ground }
        return when (shape.shape) {
            Shape.Circle -> solid(Solid.Ball, listOf(of[0], of[1], ground) + of.drop(2))
            Shape.Ring -> solid(Solid.Ring, listOf(of[0], of[1], ground, of.getOrElse(2) { Constant(1.0) }))
            Shape.Box -> solid(Solid.Block, listOf(of[0], of[1], ground, of[2]) + of.drop(3) + Constant(0.3).takeIf { of.size > 3 }.let(::listOfNotNull))
            Shape.Line, Shape.Spring -> solid(Solid.Rod, places())
            Shape.Arrow -> solid(Solid.Arrow, places())
            Shape.Polygon -> solid(Solid.Patch, places())
            Shape.Text -> solid(Solid.Note, listOf(of[0], of[1], ground))
            else -> throw Puzzled("a picture in space is made of ball, block, rod, cylinder, cone, torus, pyramid, ring, disc, face, vector and note")
        }
    }

    private fun body(part: Int, item: Item): Body = when (item) {
        is SolidItem -> {
            val loops = bind(item.loops)
            val of = item.of.map { bind(it, loops.own) }
            charge(times(loops.turns), of.sumOf { it.cost } + 120)
            SolidBody(part, bind(item.look, loops.own), loops.turns, item.solid, of)
        }
        is CurveItem -> {
            val loops = bind(item.loops)
            val name = variable(listOf(item.x, item.y, item.z!!), item.name, loops.own.keys, "s")
            val slot = binder.slot()
            val own = loops.own + (name to slot)
            val sums = listOf(item.x, item.y, item.z).map { bind(it, own) }
            charge(times(loops.turns), sums.sumOf { it.cost } * 60)
            PathBody(part, bind(item.look, loops.own), loops.turns, sums[0], sums[1], sums[2], slot, item.from?.let { bind(it, loops.own) } ?: Formula.of(0.0), item.to?.let { bind(it, loops.own) } ?: Formula.of(2 * Math.PI))
        }
        is SurfaceItem -> {
            val loops = bind(item.loops)
            val x = binder.slot(); val y = binder.slot()
            val own = loops.own + mapOf("x" to x, "y" to y)
            val z = bind(item.z, own)
            if (times(loops.turns) > 3) throw Puzzled("it draws too many surfaces. Use at most 3")
            charge(times(loops.turns), z.cost * 100)
            val ends = listOf(item.x?.first, item.x?.second, item.y?.first, item.y?.second).mapIndexed { i, node -> node?.let { bind(it, loops.own) } ?: Formula.of(if (i % 2 == 0) -3.0 else 3.0) }
            SurfaceBody(part, bind(item.look, loops.own), loops.turns, z, x, y, ends, item.written)
        }
        is SculptureItem -> SculptureBody(part, bind(item.look, emptyMap()), item.sculpture)
        else -> error("not in space")
    }

    private fun mentionsPi(node: Node): Boolean = when (node) {
        is Constant -> false
        is Name -> node.name.lowercase().let { it == "pi" || it == "tau" } || node.name.endsWith("pi")
        is Call -> node.of.any { mentionsPi(it) }
    }

    private fun points(part: Int, item: ChartItem): Thing {
        val loops = bind(listOfNotNull(item.loop))
        val points = item.entries.map { PointsThing.Point(bind(it.x!!, loops.own), bind(it.value!!, loops.own), bind(it.label, loops.own), it.ink) }
        charge(times(loops.turns) * points.size, points.maxOf { it.x.cost + it.y.cost } + 10)
        return PointsThing(part, bind(Look(ink = item.look.ink), loops.own), loops.turns, points)
    }

    private fun chart(part: Int, item: ChartItem): Block {
        val loops = bind(listOfNotNull(item.loop))
        val loop = item.loop
        val data = item.entries.map { entry ->
            Datum(bind(entry.label ?: Label(if (loop == null) listOf("") else listOf(Name(loop.name))), loops.own)!!, bind(entry.value!!, loops.own), entry.ink)
        }
        val times = times(loops.turns)
        if (times > MOST_ENTRIES * 2) throw Puzzled("that is ${written(times.toDouble(), 0)} of them. Use at most ${MOST_ENTRIES * 2}")
        charge(times * data.size, data.maxOf { it.value.cost } + 10)
        val turns = loops.turns.firstOrNull()
        val extremes = extremes(times = true)
        return when (item.chart) {
            Chart.Bars -> Bars(part, data, turns, item.unit, item.look.ink, extremes)
            Chart.Trend -> Trend(part, data, turns, item.unit, item.look.ink, extremes)
            else -> { if (turns != null) throw Puzzled("pie needs names, such as pie \"Rent\" 40, \"Food\" 25"); Pie(part, data, item.unit, extremes) }
        }
    }

    private fun steps(part: Int, item: StepsItem): Block {
        val stages = item.steps.filterIndexed { i, step -> i == 0 || step.text.plain != item.steps[i - 1].text.plain || step.text.parts.size > 1 }
            .mapIndexed { i, step -> Stage(part, i, bind(step.text)!!, bind(step.more), step.ink) }
        return if (item.ring && stages.size > 1) Cycle(stages, start()) else Steps(stages, start())
    }

    private fun diagram(links: List<Pair<PictureLine, LinkItem>>): Block {
        val stages = ArrayList<Stage>()
        val places = HashMap<String, Int>()
        val bonds = ArrayList<Bond>()
        fun place(part: Int, step: Step): Int? {
            val key = step.text.plain.trim().lowercase()
            places[key]?.let { i -> if (stages[i].ink == null && step.ink != null) stages[i] = Stage(stages[i].part, i, stages[i].text, null, step.ink); return i }
            if (stages.size >= MOST_STEPS) return null
            stages += Stage(part, stages.size, bind(step.text)!!, null, step.ink)
            places[key] = stages.size - 1
            return stages.size - 1
        }
        for ((line, link) in links) {
            val from = place(line.part, link.from)
            val to = place(line.part, link.to)
            if (from == null || to == null || bonds.size >= 60) { troubles[line] = "that is too many boxes. Use at most $MOST_STEPS"; continue }
            if (bonds.none { it.from == from && it.to == to }) bonds += Bond(line.part, from, to, bind(link.label), link.both)
        }
        return Diagram(stages, bonds, start())
    }

    private fun comparison(line: PictureLine, item: CompareItem, rows: List<Pair<PictureLine, RowItem>>): Block? {
        if (rows.isEmpty()) return null
        val most = rows.maxOf { it.second.cells.size }
        // The first head may name the column of names, or be left out.
        val columns = if (item.columns.size >= most && item.columns.size > 1) item.columns.drop(1) else item.columns
        if (columns.isEmpty()) return null
        return Comparison(line.part, columns, rows.map { (row, cells) -> Comparison.Row(row.part, bind(cells.cells[0])!!, cells.cells.drop(1).map { bind(it)!! }) }, ::start)
    }

    // Values

    private fun slots(values: Map<String, Double>, seconds: Double): DoubleArray {
        val slots = DoubleArray(binder.slots)
        slots[binder.time] = seconds
        sliders.forEachIndexed { i, slider -> slots[sliderSlots[i]] = (values[slider.name]?.takeIf { it.isFinite() } ?: slider.start).coerceIn(slider.from, slider.to) }
        binder.settle(slots)
        return slots
    }

    private fun start() = slots(emptyMap(), 0.0)

    /** The start, then each slider at both of its ends. */
    private fun extremes(times: Boolean = false): List<DoubleArray> = buildList {
        add(start())
        for (slider in sliders.take(8)) { add(slots(mapOf(slider.name to slider.from), 0.0)); add(slots(mapOf(slider.name to slider.to), 0.0)) }
        if (times && moving) for (i in 1..12) add(slots(emptyMap(), i * 1.1))
    }

    // Picture

    private class Fit(val width: Float, val height: Float, val scale: Float, val tops: FloatArray, val heights: FloatArray, val shrink: Float)
    @Volatile private var fit: Fit? = null
    @Volatile private var lettering: Lettering? = null
    @Volatile private var rough: Lettering? = null

    override fun height(width: Float): Float = height(width, 1f)

    override fun height(width: Float, textScale: Float): Float {
        val type = rough?.takeIf { it.scale == textScale } ?: Lettering(textScale) { text, size, bold -> Lettering.rough(text, size, bold) * textScale }.also { rough = it }
        val full = maxOf(120f, width)
        return Math.ceil(wanted(full - 2 * edge(full), type).toDouble()).toFloat()
    }

    /** Words keep this far from the sides of the screen, like the rest of the page. Only lines may go further, and an image. */
    private fun edge(width: Float) = if (blocks.singleOrNull() is Painting) 4f else if (width < 340) 16f else 24f

    private fun wanted(width: Float, type: Lettering) = blocks.sumOf { it.height(width, type).toDouble() }.toFloat() + SPACE * maxOf(0, blocks.size - 1)

    private fun fit(width: Float, height: Float, type: Lettering): Fit {
        fit?.let { if (it.width == width && it.height == height && it.scale == type.scale) return it }
        val heights = FloatArray(blocks.size) { blocks[it].height(width, type) }
        val all = heights.sum() + SPACE * maxOf(0, blocks.size - 1)
        val bending = blocks.indices.filter { blocks[it].bends }
        var shrink = 1f
        if (height > 0 && bending.isNotEmpty()) {
            val soft = bending.sumOf { heights[it].toDouble() }.toFloat()
            val room = height - (all - soft)
            for (i in bending) heights[i] = maxOf(minOf(heights[i], 150f), heights[i] * room / soft)
        }
        val now = heights.sum() + SPACE * maxOf(0, blocks.size - 1)
        // Too little room: draw everything as if there were enough, and then smaller.
        if (height > 0 && now > height + 1) shrink = maxOf(0.2f, height / now)
        val tops = FloatArray(blocks.size)
        var top = if (shrink < 1) 0f else maxOf(0f, (height - now) / 2)
        for (i in blocks.indices) { tops[i] = top; top += heights[i] + SPACE }
        return Fit(width, height, type.scale, tops, heights, shrink).also { fit = it }
    }

    override fun frame(moment: Moment): Frame {
        val full = if (moment.width.isFinite()) moment.width.coerceIn(80f, 4000f) else 393f
        val edge = edge(full)
        val width = full - 2 * edge
        val scale = if (moment.textScale.isFinite()) moment.textScale.coerceIn(0.5f, 4f) else 1f
        val type = lettering?.takeIf { it.scale == scale } ?: Lettering(scale, moment.textWidth).also { lettering = it }
        val fit = fit(width, moment.height, type)
        val lasts = plane?.lasts(moment.values) ?: Double.POSITIVE_INFINITY
        val seconds = if (moment.seconds.isFinite()) maxOf(0.0, moment.seconds) else 0.0
        val time = if (lasts.isInfinite()) seconds else minOf(seconds % lasts, lasts - 0.8)
        val sheet = Sheet(width, edge, type, slots(moment.values, time), moment.values, seconds, moment.deep)
        blocks.forEachIndexed { i, block -> block.draw(sheet, fit.tops[i], fit.heights[i]) }
        return Shown(sheet, fit.shrink, edge + width * (1 - fit.shrink) / 2)
    }

    /** @param left How far the sheet is from the left of the screen. */
    private class Shown(private val sheet: Sheet, private val shrink: Float, private val left: Float) : Frame {
        override val marks: List<Mark> = sheet.marks.map { placed(it) }
        override val readout: String? = sheet.readout?.replace("..", ".")
        override fun touch(x: Float, y: Float, down: Boolean) = sheet.touch((x - left) / shrink, y / shrink, down)
        override val stops get() = sheet.stops
        override fun point(share: Double) = sheet.point(share)

        private fun points(of: FloatArray) = FloatArray(of.size) { i -> of[i] * shrink + if (i % 2 == 0) left else 0f }
        private fun placed(mark: Mark): Mark = when (mark) {
            is Stroke -> Stroke(mark.part, mark.ink, points(mark.points), mark.width * shrink, mark.dashed, mark.arrow, mark.closed, mark.alpha, mark.light)
            is Fill -> Fill(mark.part, mark.ink, points(mark.points), mark.round * shrink, mark.alpha, mark.light)
            is Disc -> Disc(mark.part, mark.ink, mark.x * shrink + left, mark.y * shrink, mark.radius * shrink, mark.ring * shrink, mark.handle, mark.alpha, mark.ball)
            is Mesh -> mark.moved(points(mark.points))
            is Raster -> Raster(mark.part, mark.left * shrink + left, mark.top * shrink, mark.width * shrink, mark.height * shrink, mark.columns, mark.rows, mark.colours, mark.fromX, mark.fromY, mark.share)
            is Words -> Words(mark.part, mark.ink, mark.x * shrink + left, mark.y * shrink, mark.text, mark.size * shrink, mark.align, mark.bold, mark.alpha)
        }
    }

    override fun tour(share: Double): Map<String, Double> = buildMap {
        for (block in blocks) putAll(block.tour(share))
        // Where something moves by itself there is enough to see.
        if (!moves) sliders.take(MOST_MOVED).let { moved ->
            for ((i, slider) in moved.withIndex()) put(slider.name, slider.moved(share * moved.size - i))
        }
    }

    /** It goes from its start up to its end, down to the other one, and back, while [share] goes from 0 to 1. */
    private fun Slider.moved(share: Double): Double {
        val value = when {
            share < 0.35 -> start + (to - start) * gently(share / 0.35)
            share < 0.8 -> to + (from - to) * gently((share - 0.35) / 0.45)
            else -> from + (start - from) * gently((share - 0.8) / 0.2)
        }
        // What can only be counted has nothing in between.
        return if (step >= 1) (from + Math.rint((value - from) / step) * step).coerceIn(from, to) else value
    }

    override fun describe(values: Map<String, Double>): String {
        val slots = slots(values, 0.0)
        val set = if (sliders.isEmpty()) "" else "You can change " + listed(sliders.map { slider ->
            slider.label.replaceFirstChar { it.lowercaseChar() } + ", now " + withUnit(written(values[slider.name] ?: slider.start), slider.unit)
        }) + "."
        return (listOf(if (title.isEmpty()) "" else title.trimEnd('.') + ".") + blocks.map { it.describe(slots.copyOf()) } + set).filter { it.isNotBlank() }.joinToString(" ")
    }
}
