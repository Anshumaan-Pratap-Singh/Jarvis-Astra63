package dev.jarvis.astra63.core.visual

import kotlin.math.abs
import kotlin.math.sqrt

// Requests about things in three dimensions that say exactly what to draw.

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private val deep = pattern("""\b(?:3|three)[- ]?d\b|\bthree[- ]dimension""")
private val level = pattern(
    """\b(?:2|two)[- ]?d\b|\btwo[- ]dimension|\bflat\b|\b(?:flags?|logos?|icons?|maps?|venn|number line|triangles?|squares?|circles?|rectangles?|pentagons?|hexagons?|octagons?|polygons?|quadrilaterals?|""" +
        """parallelograms?|trapezi\w+|rhombus|angles?|bearings?|radian|geometr\w+|pythagoras\w*|symmetry|unit circle|argand|complex plane|tangent|floor ?plan|circuits?|letters?|alphabet|numbers?|dice rolls|stencil|pattern|tiling|tessellation|fractal)\b""",
)

/** Whether [request] is for something that belongs on paper, such as a triangle or a flag, and not in three dimensions. */
internal fun wantsFlat(request: String) = !deep.containsMatchIn(request) && level.containsMatchIn(request)

private val FLAT = Regex("""^(?:flat|2d)$""", RegexOption.IGNORE_CASE)

/** [source] with its drawn shapes left flat, when that is what the owner asked for. */
internal fun fitted(source: String, request: String): String =
    if (!wantsFlat(request) || source.lines().any { FLAT.matches(it.trim()) } || readPicture(source)?.turns != true || inSpace(source) || isFractal(source)) source else "$source\nflat"

private val solidWords = setOf(
    "space", "3d", "camera", "cube", "cuboid", "brick", "rod", "tube", "pipe", "stick", "pole", "beam", "cylinder", "cone", "torus", "pyramid", "face", "note", "surface", "sculpture", "sphere", "ball",
)

/** Whether a picture is a scene in space, and not a drawing that stands out from its ground. */
internal fun inSpace(source: String) = source.lines().any { line -> line.trim().removePrefix("repeat ").substringAfter(": ", line.trim()).substringBefore(' ').lowercase() in solidWords }

private fun isFractal(source: String) = source.lines().any { it.startsWith("fractal ") }

internal fun space(asked: String): String? = ball(asked) ?: plane(asked) ?: surface(asked) ?: arrowsInSpace(asked) ?: solids(asked)

private fun picture(say: String, title: String, vararg lines: String) = (listOf("say $say", "title $title") + lines).joinToString("\n")

// ---- Surfaces ----

private val order = """(?:plot|graph|draw|sketch|show|show me|display|visuali[sz]e|see|make|give me)"""
private val ofHeight = pattern("""^(?:$order\s+)?(?:me\s+)?(?:(?:the|a)\s+)?(?:3-?d\s+)?(?:(?:surface|graph|plot|function|curve|picture)\s+)?(?:(?:of|for|given by)\s+)?(?:z|zed|zee|f\s*\(\s*x\s*,\s*y\s*\)|f of x and y)\s*(?:=|equals?\b(?:\s+to\b)?|is\b)\s*(.+)$""")
private val surfaceOf = pattern("""^(?:$order\s+)?(?:me\s+)?(?:(?:the|a)\s+)?(?:3-?d\s+)?(?:surface|graph|plot|function)\s+(?:(?:of|for|given by)\s+)?(.+?)(?:\s+in\s+(?:3-?d|three dimensions))?$""")
private val inDepth = pattern("""^$order\s+(.+?)\s+in\s+(?:3-?d|three dimensions)$""")
private val ends = pattern("""[\s,]*(?:for\s+)?(?:(?:both\s+)?(?:x|x and y)\s+)?(?:goes\s+)?from\s+(\S+)\s+to\s+(\S+)$""")
private val namedSurfaces = listOf(
    pattern("""(?:the |a )?(?:saddle|hyperbolic paraboloid|pringle)(?: (?:surface|shape|point))?""") to "x^2 - y^2",
    pattern("""(?:the |a )?(?:elliptic |circular )?paraboloid|(?:the |a )?bowl""") to "x^2 + y^2",
    pattern("""(?:the |a )?(?:3-?d |two[- ]dimensional |2-?d |bivariate )?(?:gaussian|normal|bell)(?: (?:surface|bump|curve|distribution))?""") to "e^(-(x^2 + y^2)/2)",
    pattern("""(?:the |a )?(?:ripples?|water ripples?|sombrero|mexican hat)""") to "cos(3*sqrt(x^2 + y^2))/(1 + x^2 + y^2)",
    pattern("""(?:the |a )?monkey saddle""") to "x^3 - 3*x*y^2",
    pattern("""(?:the |an? )?(?:egg ?box|egg ?carton)""") to "sin(2*x)*cos(2*y)",
)
private val onlyInSpace = pattern("""^(?:$order\s+)?(?:me\s+)?((?:the |a )?(?:saddle(?: surface| shape| point)?|hyperbolic paraboloid|(?:elliptic |circular )?paraboloid|monkey saddle|(?:3-?d|two[- ]dimensional|bivariate) (?:gaussian|normal|bell)(?: \w+)?|egg ?box))$""")

private fun surface(asked: String): String? {
    val named = onlyInSpace.matchEntire(asked)?.groupValues?.get(1)
    val height = ofHeight.matchEntire(asked)?.groupValues?.get(1)
    var text = named ?: height ?: surfaceOf.matchEntire(asked)?.groupValues?.get(1)?.takeIf { deep.containsMatchIn(asked) || "surface" in asked.lowercase() }
        ?: inDepth.matchEntire(asked)?.groupValues?.get(1) ?: return null
    text = text.replace(pattern("""\s+in\s+(?:3-?d|three dimensions)$"""), "")
    var low = "-3"; var high = "3"
    ends.find(text)?.let { match ->
        val from = Maths.readInSpace(match.groupValues[1])?.takeIf { it.letters.isEmpty() } ?: return null
        val to = Maths.readInSpace(match.groupValues[2])?.takeIf { it.letters.isEmpty() } ?: return null
        if (from.value(emptyMap()) >= to.value(emptyMap())) return null
        low = from.formula(); high = to.formula()
        text = text.removeRange(match.range)
    }
    val known = namedSurfaces.firstOrNull { it.first.matches(text.trim()) }
    val maths = Maths.readInSpace(known?.second ?: text) ?: return null
    if (maths.letters.isEmpty() || "z" in maths.letters) return null
    // "Plot x squared in 3D" is a sheet that is bent one way, and "z = a x y" has a slider.
    val sliders = maths.letters - setOf("x", "y")
    if (sliders.size > 2 || maths.letters.none { it == "x" || it == "y" }) return null
    return picture(
        "Here is z = ${maths.said()}. The colour shows the height: blue is low and red is high. Drag to turn it, and touch it to read a height.", "z = ${maths.printed()}",
        *sliders.map { "slider $it -3 to 3 start 1 \"$it\"" }.toTypedArray(), "surface ${maths.formula()} for x from $low to $high for y from $low to $high",
    )
}

// ---- Planes and spheres ----

private val sides = pattern("""^(?:$order\s+)?(?:me\s+)?(?:(?:the|a)\s+)?(?:(plane|sphere|surface|equation)\s+)?(?:(?:of|for|with equation|given by)\s+)?([^=]*\bz\b[^=]*|[^=]*[xy\d]z[^=]*|[^=]*z[²³^\d][^=]*)\s*(?:=|\bequals?\b)\s*([^=]+)$""")

private fun ball(asked: String): String? {
    val match = sides.matchEntire(asked) ?: return null
    val left = Maths.readInSpace(match.groupValues[2]) ?: return null
    val right = Maths.readInSpace(match.groupValues[3])?.takeIf { it.letters.isEmpty() }?.value(emptyMap())?.takeIf { it > 0 } ?: return null
    if (left.letters != setOf("x", "y", "z")) return null
    val places = listOf(Triple(1.0, 2.0, 3.0), Triple(-1.5, 0.5, 2.0), Triple(0.0, -2.0, 0.3))
    if (places.any { (x, y, z) -> abs(left.value(mapOf("x" to x, "y" to y, "z" to z)) - (x * x + y * y + z * z)) > 1e-9 }) return null
    val r = plain(sqrt(right)); val out = plain(sqrt(right) * 1.4)
    return picture(
        "That’s a sphere around the middle. Its radius is the square root of ${plain(right)}, which is ${if (abs(r.toDouble() * r.toDouble() - right) > 1e-9) "about " else ""}$r.", "x² + y² + z² = ${plain(right)}",
        "space", "axes \"x\" \"y\" \"z\"", "ball 0, 0, 0, $r blue faint", "ring 0, 0, 0, $r blue", "ring 0, 0, 0, $r blue turn pi/2",
        "vector 0, 0, 0, $out, 0, 0 quiet", "vector 0, 0, 0, 0, $out, 0 quiet", "vector 0, 0, 0, 0, 0, $out quiet", "rod 0, 0, 0, $r, 0, 0 orange \"$r\"",
    )
}

private fun plane(asked: String): String? {
    val match = sides.matchEntire(asked) ?: return null
    val left = Maths.readInSpace(match.groupValues[2]) ?: return null
    val right = Maths.readInSpace(match.groupValues[3]) ?: return null
    if (left is Maths.Letter || (left.letters + right.letters).any { it !in setOf("x", "y", "z") }) return null
    fun at(x: Double, y: Double, z: Double) = mapOf("x" to x, "y" to y, "z" to z).let { left.value(it) - right.value(it) }
    val d = -at(0.0, 0.0, 0.0)
    val a = at(1.0, 0.0, 0.0) + d; val b = at(0.0, 1.0, 0.0) + d; val c = at(0.0, 0.0, 1.0) + d
    if (listOf(a, b, c, d).any { !it.isFinite() } || abs(c) < 1e-9) return null
    if (listOf(Triple(2.0, -3.0, 1.5), Triple(-1.0, 4.0, 0.7)).any { (x, y, z) -> abs(at(x, y, z) - (a * x + b * y + c * z - d)) > 1e-6 }) return null
    val name = "${left.printed()} = ${right.printed()}"
    return picture(
        "Here is the plane $name. The arrow is its normal, (${plain(a)}, ${plain(b)}, ${plain(c)}), which is at right angles to it.", "The plane $name", "space", "axes \"x\" \"y\" \"z\"",
        "surface (${plain(d)} - (${plain(a)})*x - (${plain(b)})*y)/(${plain(c)}) from -4 to 4 blue",
        (3 / sqrt(a * a + b * b + c * c)).let { by -> "vector 0, 0, ${plain(r(d / c))}, ${plain(r(a * by))}, ${plain(r(b * by))}, ${plain(r(d / c + c * by))} orange \"normal\"" },
    )
}

private fun r(value: Double) = Math.rint(value * 1000) / 1000

// ---- Vectors and points ----

private const val NUMBER = """\s*([-−]?\d+(?:\.\d+)?)\s*"""
private val triple = Regex("""[(\[<]$NUMBER,$NUMBER,$NUMBER[)\]>]""")
private val joining = pattern("""^(?:$order\s+)?(?:me\s+)?(?:(?:the|a|two|three)\s+)*(?:3-?d\s+)?(vectors?|arrows?|points?|cross product|triangle|plane|tetrahedron|line)\b[\s\w:]*$""")

private fun arrowsInSpace(asked: String): String? {
    val all = triple.findAll(asked).map { match -> match.groupValues.drop(1).map { it.replace('−', '-').toDouble() } }.toList()
    if (all.isEmpty() || all.size > 6) return null
    val first = triple.find(asked)!!.range.first
    val kind = joining.matchEntire(asked.substring(0, first).trim())?.groupValues?.get(1)?.lowercase() ?: return null
    val between = asked.substring(first).replace(triple, " ").trim()
    if (!pattern("""(?:and|,|to|x|×|cross|through|\s)*""").matches(between)) return null
    fun said(of: List<Double>) = "(${of.joinToString(", ") { plain(it) }})"
    fun list(of: List<Double>) = of.joinToString(", ") { plain(it) }
    val inks = listOf("red", "blue", "orange", "purple", "teal", "brown")
    val axes = arrayOf("space", "axes \"x\" \"y\" \"z\"")
    val crossed = kind == "cross product" || pattern("""\b(?:x|×|cross)\b|×""").containsMatchIn(between)
    if (all.size == 2 && crossed) {
        val (a, b) = all
        val n = listOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        if (n.all { abs(it) < 1e-12 }) return null
        val sum = a.zip(b) { p, q -> p + q }
        return picture(
            "The cross product is ${said(n)}. It is at right angles to both vectors, and its length is the area of the shape between them.", "${said(a)} × ${said(b)}", *axes,
            "face 0, 0, 0, ${list(a)}, ${list(sum)}, ${list(b)} yellow faint", "vector 0, 0, 0, ${list(a)} red \"a\"", "vector 0, 0, 0, ${list(b)} blue \"b\"", "vector 0, 0, 0, ${list(n)} green \"a × b\"",
        )
    }
    return when {
        kind.startsWith("vector") || kind.startsWith("arrow") -> picture(
            if (all.size == 1) "That vector is ${plain(r(sqrt(all[0].sumOf { it * it })))} long." else "Here are the ${all.size} vectors, all from the middle.", all.joinToString(" and ") { said(it) }, *axes,
            *all.mapIndexed { i, of -> "vector 0, 0, 0, ${list(of)} ${inks[i]} \"${said(of)}\"" }.toTypedArray(),
        )
        kind.startsWith("point") || all.size < 2 -> picture("Here ${if (all.size == 1) "is the point" else "are the points"}.", all.joinToString(" and ") { said(it) }, *axes, *all.mapIndexed { i, of -> "ball ${list(of)} ${inks[i]} \"${said(of)}\"" }.toTypedArray())
        kind == "line" && all.size == 2 -> picture("The line is ${plain(r(sqrt(all[0].zip(all[1]) { p, q -> (p - q) * (p - q) }.sum())))} long.", "${said(all[0])} to ${said(all[1])}", *axes, "rod ${list(all[0])}, ${list(all[1])} blue", *all.map { "ball ${list(it)} red \"${said(it)}\"" }.toTypedArray())
        kind == "triangle" && all.size == 3 -> picture("Here is the triangle with those corners.", "A triangle in space", *axes, "face ${all.joinToString(", ") { list(it) }} blue", *all.map { "ball ${list(it)} red \"${said(it)}\"" }.toTypedArray())
        kind == "tetrahedron" && all.size == 4 -> picture("Here is the tetrahedron with those corners.", "A tetrahedron", *axes, *(0..3).map { skip -> "face ${all.filterIndexed { i, _ -> i != skip }.joinToString(", ") { list(it) }} ${inks[skip]}" }.toTypedArray())
        else -> null
    }
}

// ---- Solids ----

private class SolidThing(names: String, val say: String, val half: Double, val ink: String, val lines: (x: Double, ink: String) -> List<String>) { val names = names.split('|') }

private fun faces(corners: List<List<Double>>, sides: List<List<Int>>) = { x: Double, ink: String -> sides.map { side -> "face ${side.joinToString(", ") { i -> corners[i].let { "${plain(r(it[0] + x))}, ${plain(r(it[1]))}, ${plain(r(it[2]))}" } }} $ink" } }

private val gold = (1 + sqrt(5.0)) / 2

/** The corners of a body with twenty faces, and the faces that a search for neighbours finds. */
private val twenty by lazy {
    val corners = listOf(-1.0, 1.0).flatMap { a -> listOf(-gold, gold).flatMap { b -> listOf(listOf(0.0, a, b), listOf(a, b, 0.0), listOf(b, 0.0, a)) } }
    fun near(a: Int, b: Int) = abs(corners[a].zip(corners[b]) { p, q -> (p - q) * (p - q) }.sum() - 4) < 1e-6
    corners.map { corner -> corner.map { it * 1.25 } } to corners.indices.flatMap { a -> (a + 1..11).flatMap { b -> (b + 1..11).filter { c -> near(a, b) && near(b, c) && near(a, c) }.map { c -> listOf(a, b, c) } } }
}

private val solidThings by lazy {
    listOf(
        SolidThing("cube", "A cube has 6 square faces, 12 edges and 8 corners.", 2.0, "blue") { x, ink -> listOf("cube ${plain(x)}, 0, 0, 3 $ink") },
        SolidThing("cuboid|rectangular prism|box", "A cuboid has 6 faces that are rectangles, 12 edges and 8 corners.", 2.4, "blue") { x, ink -> listOf("block ${plain(x)}, 0, 0, 4, 2.6, 2 $ink") },
        SolidThing("sphere|ball|globe", "Every place on a sphere is equally far from its middle.", 2.0, "blue") { x, ink -> listOf("ball ${plain(x)}, 0, 0, 1.8 $ink") },
        SolidThing("cylinder|tube", "A cylinder has two round ends and one curved side.", 1.7, "green") { x, ink -> listOf("cylinder ${plain(x)}, 0, 0, 1.4, 3.4 $ink") },
        SolidThing("cone", "A cone has one round foot and narrows to a point. It holds a third as much as a cylinder of the same width and height.", 1.8, "orange") { x, ink -> listOf("cone ${plain(x)}, 0, -1.6, 1.6, 3.4 $ink") },
        SolidThing("pyramid|square pyramid", "This pyramid has a square foot and four triangles that meet at the top.", 2.0, "yellow") { x, ink -> listOf("pyramid ${plain(x)}, 0, -1.4, 3.2, 3 $ink") },
        SolidThing("torus|doughnut|donut|ring doughnut", "A torus is a ring that is round all the way along, like a doughnut.", 2.4, "purple") { x, ink -> listOf("torus ${plain(x)}, 0, 0, 1.6, 0.65 $ink") },
        SolidThing("tetrahedron|triangular pyramid", "A tetrahedron has 4 triangles, 6 edges and 4 corners.", 2.0, "red", faces(listOf(listOf(1.5, 1.5, 1.5), listOf(1.5, -1.5, -1.5), listOf(-1.5, 1.5, -1.5), listOf(-1.5, -1.5, 1.5)), listOf(listOf(0, 1, 2), listOf(0, 3, 1), listOf(0, 2, 3), listOf(1, 3, 2)))),
        SolidThing(
            "octahedron", "An octahedron has 8 triangles, 12 edges and 6 corners.", 2.2, "teal",
            faces(listOf(listOf(2.0, 0.0, 0.0), listOf(-2.0, 0.0, 0.0), listOf(0.0, 2.0, 0.0), listOf(0.0, -2.0, 0.0), listOf(0.0, 0.0, 2.0), listOf(0.0, 0.0, -2.0)), listOf(0, 1).flatMap { a -> listOf(2, 3).flatMap { b -> listOf(4, 5).map { c -> listOf(a, b, c) } } }),
        ),
        SolidThing("icosahedron", "An icosahedron has 20 triangles, 30 edges and 12 corners.", 2.4, "green", faces(twenty.first, twenty.second)),
        SolidThing(
            "triangular prism|prism|wedge", "A triangular prism has 2 triangles and 3 rectangles, 9 edges and 6 corners.", 2.0, "orange",
            faces(listOf(-1.8, 1.8).flatMap { y -> listOf(listOf(-1.5, y, -1.2), listOf(1.5, y, -1.2), listOf(0.0, y, 1.4)) }, listOf(listOf(0, 1, 2), listOf(3, 5, 4), listOf(0, 3, 4, 1), listOf(1, 4, 5, 2), listOf(2, 5, 3, 0))),
        ),
        SolidThing("helix|spiral staircase curve|3d spiral|spiral in space", "A helix goes round and up at a steady rate, like a spring.", 2.0, "red") { x, ink -> listOf("curve ${plain(x)} + 1.5*cos(s), 1.5*sin(s), s/6 - 1.6 for s from 0 to 20 $ink thick") },
    )
}

private val solidPrefix = pattern("""^(?:draw|sketch|show|show me|give me|make|make me|create|visuali[sz]e|see)\s+(?:me\s+)?(?:(?:a |the )?(?:3-?d )?(?:picture|drawing|sketch|model) of\s+)?""")
private val solidOne = pattern("""^(?:(?:a|an|one|the)\s+)?(?:3-?d\s+)?(?:(?:big|small|large|little)\s+)?(?:(${inkNames.joinToString("|")})\s+)?(?:3-?d\s+)?(.+?)(?:\s+in\s+(?:3-?d|three dimensions))?$""")

private fun solids(asked: String): String? {
    val prefix = solidPrefix.find(asked) ?: return null
    val rest = asked.substring(prefix.range.last + 1).trim()
    val pieces = rest.split(pattern("""\s*,\s*(?:and\s+)?|\s+and\s+"""))
    if (pieces.size > 5) return null
    val found = pieces.map { piece ->
        val match = solidOne.matchEntire(piece) ?: return null
        val name = match.groupValues[2].lowercase()
        // A box or a ball beside flat things is drawn with them.
        val thing = solidThings.firstOrNull { name in it.names } ?: return null
        if (name == "box" && !deep.containsMatchIn(asked)) return null
        Triple(thing, name, match.groupValues[1].lowercase().ifEmpty { thing.ink })
    }
    val width = found.sumOf { it.first.half * 2 + 0.6 }
    var x = -width / 2
    val lines = found.flatMap { (thing, name, ink) ->
        val middle = if (found.size == 1) 0.0 else r(x + thing.half + 0.3)
        x += thing.half * 2 + 0.6
        thing.lines(middle, ink) + if (found.size > 1) listOf("note ${plain(middle)}, 0, 2.6 \"${name.replaceFirstChar { it.uppercaseChar() }}\"") else emptyList()
    }
    val title = found.map { it.second }.listed().replaceFirstChar { it.uppercaseChar() }
    return picture(if (found.size == 1) found[0].first.say else "Here they are: ${found.map { it.second }.listed()}. Drag to turn them.", title, "space", *lines.toTypedArray())
}

// ---- Changes ----

private val makeFlat = pattern("""^(?:(?:make|draw|show(?: me)?|have|put|see|turn)\s+)?(?:it|that|this|them)?\s*(?:into\s+|in\s+|as\s+)?(?:flat|2-?d|two dimensions|a flat (?:picture|drawing))(?:\s+instead)?$""")
private val makeDeep = pattern("""^(?:(?:make|draw|show(?: me)?|have|put|see|turn)\s+)?(?:it|that|this|them)?\s*(?:into\s+|in\s+)?(?:3-?d|three dimensions)(?:\s+instead)?$""")
private val lookFrom = pattern("""^(?:(?:show(?: me)?|see|look at|view|draw|turn)\s+)?(?:it|that|this|them)?\s*(?:seen\s+|viewed\s+)?from\s+(?:the\s+)?(above|top|below|bottom|underneath|side|front|back|behind|other side)$""")
private val spin = pattern("""^(?:(?:make|let|have)\s+(?:it|that|this|them)\s+(?:spin|rotate|turn)(?:\s+round|\s+around)?|(?:spin|rotate)(?:\s+(?:it|that|this|them))?(?:\s+round|\s+around)?|keep\s+(?:it\s+)?(?:turning|spinning|rotating))(?:\s+by itself|\s+slowly)?$""")
private val stopSpin = pattern("""^(?:stop|don't)\s+(?:it\s+)?(?:turning|spinning|rotating|spin|turn)(?:\s+it)?$|^(?:make|keep|hold)\s+it\s+still$""")

/** A change to how a picture is seen, such as "make it 2D" or "show it from above", or null for any other. */
internal fun seenOtherwise(asked: String, showing: String): String? {
    val lines = showing.lines().map { it.trim() }.filter { it.isNotEmpty() }
    fun saying(say: String, others: List<String>) = (listOf("say $say") + others.filterNot { it.startsWith("say ") }).joinToString("\n")
    val flat = lines.any { FLAT.matches(it) }
    val scene = inSpace(showing)
    if (!flat && readPicture(showing)?.turns != true || isFractal(showing)) return null
    if (makeFlat.matches(asked)) return if (flat) null else if (scene) saying("Here it is from above.", eye(lines, "tilt 90")) else saying("It’s flat now.", lines + "flat")
    if (makeDeep.matches(asked)) return if (flat) saying("Drag it to turn it.", lines.filterNot { FLAT.matches(it) }) else null
    if (!scene) return null
    if (spin.matches(asked)) return saying("It turns by itself now.", eye(lines, "spin"))
    if (stopSpin.matches(asked)) return saying("It keeps still now.", eye(lines, ""))
    val from = lookFrom.matchEntire(asked)?.groupValues?.get(1)?.lowercase() ?: return null
    return when (from) {
        "above", "top" -> saying("Here it is from above.", eye(lines, "tilt 90"))
        "below", "bottom", "underneath" -> saying("Here it is from below.", eye(lines, "tilt -60"))
        "side" -> saying("Here it is from the side.", eye(lines, "turn 90 tilt 8"))
        "front" -> saying("Here it is from the front.", eye(lines, "turn 0 tilt 8"))
        else -> saying("Here it is from the back.", eye(lines, "turn 180 tilt 12"))
    }
}

private fun eye(lines: List<String>, how: String): List<String> {
    val others = lines.filterNot { it.substringBefore(' ').lowercase() in setOf("space", "3d", "camera") }
    val at = others.indexOfFirst { it.substringBefore(' ') !in setOf("say", "title", "slider", "let") }.let { if (it < 0) others.size else it }
    return others.take(at) + "space $how".trim() + others.drop(at)
}
