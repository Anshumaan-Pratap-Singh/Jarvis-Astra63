package dev.jarvis.astra63.core.visual

import dev.jarvis.astra63.core.chat.Exchange

/** The forms a picture can take, and the words that ask for each. */
internal enum class Form(words: String) {
    Moving("animate animation move swing bounce spin turn rotate roll fly fall drive orbit simulate simulation work happen travel go beat flow rise burn grow run"),
    Sliding("slider slide change adjust depend let vary control drag affect effect"),
    Curve("graph plot curve function slope area gradient equation wave rate decay growth interest cool heat acceleration"),
    Bars("chart bar biggest largest tallest longest highest fastest heaviest smallest top most rank ranking number compare size per each"),
    Trend("trend year since time month week history record change population temperature line"),
    Share("pie share made percentage percent proportion spend spending split budget breakdown part"),
    Dates("timeline history war life reign event date century era king queen empire story"),
    Steps("flowchart step process make recipe decide decision how sequence order stage method procedure"),
    Ring("cycle life season loop repeat round stage water carbon rock"),
    Links("diagram connect link web part system structure tree family mind map cause relationship organise organisation network explain body cell plant circuit"),
    Table("table compare comparison versus vs difference between pros cons side better"),
    Shape("draw sketch picture shape house face animal cat dog flag robot person tree flower car boat star circle square triangle robot logo sign scene"),
    Chance("probability chance random dice coin distribution normal spread average mean median deviation sample likely toss flip roll statistic"),
    ;

    /** Worked out late, because [stem] belongs to the file whose examples need these forms first. */
    val words by lazy { words.split(' ').map(::stem).toSet() }
}

/**
 * A request and the picture that answers it well. The model sees the ones nearest to what the owner asked.
 *
 * @property names Other ways to ask for just this picture, which is then drawn as it is.
 * @property about More words that make it a good example.
 */
internal class Example(val request: String, val names: List<String>, val about: String, val forms: List<Form>, source: String) {
    val source = source.trimIndent()
    val asked = stems("$request ${names.joinToString(" ")}")
    val words = asked + stems(about)
}

/** A change to a picture, and the lines that make it. */
internal class ChangeExample(val request: String, source: String, val change: String, changed: String) {
    val source = source.trimIndent()
    val changed = changed.trimIndent()
}

private val small = ("a an the of in on at to for with and or is are was be by it its me my i you show draw make give can could please how what does do that this as from into like look so some " +
    "simple quick little nice good just get see let want visualise visualize picture diagram image drawing sketch animation animate simulate explain plot graph chart why there s t one up out over off about when much many more").split(' ').toSet()

internal fun stem(word: String): String {
    var text = word.removeSuffix("'").removeSuffix("'s")
    for (end in listOf("ing", "es", "ed", "s")) if (text.length > end.length + 2 && text.endsWith(end)) { text = text.dropLast(end.length); break }
    if (text.length > 4 && text.last() == text[text.length - 2] && text.last() !in "aeiouls") text = text.dropLast(1)
    return text.trimEnd('e')
}

private val word = Regex("""[\p{L}\d]+(?:'\p{L}*)?""")

internal fun stems(text: String): Set<String> =
    word.findAll(text.lowercase().replace('’', '\'')).map { it.value }.filter { it !in small && it.removeSuffix("'s") !in small }.map(::stem).toSet()

private val named: Map<Set<String>, Example> by lazy {
    buildMap { for (example in Examples + Library) for (name in example.names + example.request) stems(name).let { if (it.isNotEmpty()) putIfAbsent(it, example) } }
}

/** The same without words such as "detailed", for the names that no two pictures share. */
private val loosely: Map<Set<String>, Example> by lazy {
    named.entries.groupBy { it.key.bare() }.mapNotNull { (words, all) -> all.map { it.value }.distinct().singleOrNull()?.let { words to it } }.toMap()
}

/**
 * A picture from the library, when the request names it and asks for nothing else, such as "show me the solar system"
 * or "a detailed 3D picture of an animal cell".
 */
internal fun readyPicture(request: String): String? {
    val asked = stems(request)
    if (asked.isEmpty()) return null
    return (named[asked] ?: loosely[asked.bare()])?.source?.let { fitted(it, request) }
}

/** The most useful examples for this request, best last, because a small model copies what it read last. */
internal fun examplesFor(request: String, count: Int = 3): List<Example> {
    val words = stems(request)
    val all = word.findAll(request.lowercase()).map { stem(it.value) }.toSet()
    // Rare words say more about what a picture is of than common ones.
    val asked = Form.entries.associateWith { form -> all.count { it in form.words } }
    val ranked = (Examples + Library.filter { it.source.length < LONGEST_EXAMPLE }).map { example ->
        val named = example.asked.count { it in words } * 2.0
        val near = example.words.filter { it in words && it !in example.asked }.sumOf { 2.0 / howCommon.getValue(it) }
        // Shorter ones win when nothing else tells them apart.
        example to named + near + example.forms.maxOf { minOf(2, asked.getValue(it)) } * 1.5 - example.source.length / 5_000.0 + if (example.request in general) 0.5 else 0.0
    }.sortedByDescending { it.second }
    // The first two show the way. The last one shows another way to draw, if any other comes near.
    val best = ranked.take(2).map { it.first }
    val other = ranked.drop(2).takeWhile { it.second > 1 }.map { it.first }.firstOrNull { example -> example.forms.none { form -> best.any { form in it.forms } } }
    return (best + (other ?: ranked[2].first)).take(count).reversed()
}

/** A longer one would leave no room for the others. */
private const val LONGEST_EXAMPLE = 800

/** Good all-round examples, for a request that is like nothing in the library. */
private val general = setOf("Draw a park with trees, a person and a dog", "Draw a castle", "Explain how an email gets to someone with a diagram")

private val howCommon by lazy { (Examples + Library).flatMap { it.words }.groupingBy { it }.eachCount() }

internal fun Example.asExchange() = Exchange(0, request, source)

internal val Examples: List<Example> = listOf(
    Example(
        "Show me the Moon going round the Earth", listOf("moon going round the earth", "moon orbit", "moon's orbit", "earth and the moon", "moon orbiting the earth", "orbit of the moon"),
        "planet space satellite", listOf(Form.Moving, Form.Sliding),
        """
        say The Moon goes round the Earth about once every 27 days.
        title The Moon’s orbit
        slider speed 0 to 3 start 1 "Speed" "×"
        space tilt 25
        ring 0, 0, 0, 6 quiet dashed
        ball 0, 0, 0, 1.6 blue "Earth"
        ball 6*cos(t*speed), 6*sin(t*speed), 0, 0.55 grey "Moon"
        """,
    ),
    Example(
        "Draw the planets going round the Sun", listOf("solar system", "planets", "planets going round the sun", "planets orbiting the sun"),
        "orbit space mercury venus earth mars jupiter saturn", listOf(Form.Moving),
        """
        say Eight planets go round the Sun. The nearer ones go faster. The distances here are squeezed to fit.
        title The solar system
        space tilt 32
        ball 0, 0, 0, 0.8 yellow "Sun"
        repeat i from 1 to 8: ring 0, 0, 0, 1 + i quiet thin
        ball 2*cos(4.1*t), 2*sin(4.1*t), 0, 0.14 grey "Mercury"
        ball 3*cos(1.6*t + 1), 3*sin(1.6*t + 1), 0, 0.24 orange "Venus"
        ball 4*cos(t + 2), 4*sin(t + 2), 0, 0.25 blue "Earth"
        ball 5*cos(0.53*t + 3.6), 5*sin(0.53*t + 3.6), 0, 0.18 red "Mars"
        ball 6*cos(0.2*t + 5), 6*sin(0.2*t + 5), 0, 0.5 brown "Jupiter"
        ball 7*cos(0.14*t), 7*sin(0.14*t), 0, 0.42 yellow "Saturn"
        ball 8*cos(0.09*t + 2), 8*sin(0.09*t + 2), 0, 0.32 teal "Uranus"
        ball 9*cos(0.06*t + 4), 9*sin(0.06*t + 4), 0, 0.32 blue "Neptune"
        """,
    ),
    Example(
        "Show me how a pendulum swings and let me change its length", listOf("pendulum", "swinging pendulum", "pendulum moving", "pendulum swinging", "pendulum works", "pendulum swings", "pendulum moves"),
        "string clock gravity period rope hang", listOf(Form.Moving, Form.Sliding),
        """
        say A longer pendulum swings more slowly.
        title A pendulum
        slider length 1 to 8 start 5 "Length" "m"
        let angle = 0.5*cos(t*sqrt(9.8/length))
        line -3, 5, 3, 5 brown thick
        line 0, 5, length*sin(angle), 5 - length*cos(angle)
        circle length*sin(angle), 5 - length*cos(angle), 0.5 red
        """,
    ),
    Example(
        "Animate a bouncing ball", listOf("bouncing ball", "ball bouncing", "ball bounce"),
        "gravity drop jump height", listOf(Form.Moving, Form.Sliding),
        """
        say The ball slows as it climbs and speeds up as it falls.
        title A bouncing ball
        slider height 1 to 8 start 5 "Height" "m"
        let p = mod(t, 2) - 1
        line -5, 0, 5, 0 green thick
        circle 0, 0.5 + height*(1 - p^2), 0.5 orange
        """,
    ),
    Example(
        "Show me a wave moving, with sliders for its height and wavelength", listOf("wave", "moving wave", "wave moving", "travelling wave", "wave travels", "waves"),
        "sound light water sea frequency amplitude ripple", listOf(Form.Curve, Form.Sliding, Form.Moving),
        """
        say A shorter wavelength fits more waves into the same space.
        title A moving wave
        slider height 0.5 to 3 start 2 "Height"
        slider wavelength 1 to 6 start 3 "Wavelength"
        plot height*sin(2*pi*(x - t)/wavelength) from 0 to 12 blue
        axes "distance" "height"
        """,
    ),
    Example(
        "Simulate firing a cannonball and let me change the angle", listOf("cannonball", "projectile", "projectile motion", "throwing a ball"),
        "throw kick gun launch path distance range far", listOf(Form.Moving, Form.Sliding),
        """
        say Forty-five degrees sends the ball the furthest.
        title Firing a cannonball
        slider angle 10 to 80 start 45 "Angle" "°"
        let vx = 10*cos(angle*deg)
        let vy = 10*sin(angle*deg)
        let flight = 2*vy/9.8
        let now = mod(t, flight)
        line 0, 0, 11, 0 green thick
        curve vx*s, vy*s - 4.9*s^2 for s from 0 to flight quiet dashed
        circle vx*now, vy*now - 4.9*now^2, 0.25 red
        readout "Distance" vx*flight "m"
        """,
    ),
    Example(
        "Show a rocket taking off", listOf("rocket", "rocket taking off", "rocket launch", "rocket launching"),
        "space fly up flame ship smoke lift", listOf(Form.Moving, Form.Shape),
        """
        say Hot gas rushes down, and that pushes the rocket up.
        title A rocket taking off
        view -8 to 8, 0 to 16
        let h = mod(0.5*t^2, 14)
        line -8, 0, 8, 0 green thick
        rocket 0, h, 4 "To the Moon"
        cloud -5, 12, 3
        cloud 5, 9, 2
        """,
    ),
    Example(
        "Animate a plane flying over the mountains", listOf("plane flying", "flying plane", "aeroplane flying"),
        "move across travel pass sky fly land", listOf(Form.Moving, Form.Shape),
        """
        say The plane crosses the sky from left to right.
        title Over the mountains
        view -10 to 10, 0 to 12
        let x = mod(3*t, 26) - 13
        mountain -6, 0, 5
        mountain 1, 0, 7
        mountain 7, 0, 4
        plane x, 9.5, 4 red
        line -10, 0, 10, 0 green thick
        """,
    ),
    Example(
        "Show me fish swimming in a tank", listOf("fish tank", "aquarium", "fish swimming", "fish swimming in a tank"),
        "water move bubbles side", listOf(Form.Moving, Form.Shape),
        """
        say The big fish glides slowly, and the small ones dart about.
        title A fish tank
        box 0, 0, 16, 10 teal faint
        line -8, 5, -8, -5, 8, -5, 8, 5 thick
        fish 5*sin(t/2), 1, 4 orange
        fish 6*sin(t), -2, 2 red
        fish -6*sin(1.3*t), 3, 1.5 yellow
        repeat i from 1 to 6: circle -5 + 0.3*sin(3*t + i), mod(t + 1.6*i, 9) - 4.5, 0.15 white
        """,
    ),
    Example(
        "Show me a clock with moving hands", listOf("clock", "clock ticking", "ticking clock", "clock face"),
        "time hour minute turn round face", listOf(Form.Moving, Form.Shape),
        """
        say The long hand goes round twelve times while the short hand goes round once.
        title A clock
        ring 0, 0, 5 thick
        repeat i from 1 to 12: text 4.1*sin(i*30 deg), 4.1*cos(i*30 deg) "{i}"
        line 0, 0, 3.3*sin(t), 3.3*cos(t) red
        line 0, 0, 2.2*sin(t/12), 2.2*cos(t/12) thick
        circle 0, 0, 0.25
        """,
    ),
    Example(
        "Show me two gears turning", listOf("gears", "cogs", "gears turning", "gears work", "two gears", "how gears work"),
        "wheel machine teeth turn spin rotate cog engine", listOf(Form.Moving),
        """
        say The small gear has half as many teeth, so it turns twice as fast, and the other way.
        title Two gears
        gear 0, 0, 4, 24 turn t/2
        gear 6, 0, 2, 12 blue turn 15 deg - t
        text 0, -5.4 "24 teeth"
        text 6, -5.4 "12 teeth" blue
        """,
    ),
    Example(
        "Show me a fan with spinning blades", listOf("fan", "spinning fan", "propeller"),
        "wheel spokes turn rotate sails blade wind round", listOf(Form.Moving, Form.Shape),
        """
        say Four blades turn round the middle and push the air along.
        title A fan
        ring 0, 0, 5 thick
        repeat i from 1 to 4: line 0, 0, 4.5*cos(2*t + i*90 deg), 4.5*sin(2*t + i*90 deg) blue thick
        repeat i from 1 to 4: circle 3.2*cos(2*t + i*90 deg), 3.2*sin(2*t + i*90 deg), 1 blue
        circle 0, 0, 0.6
        box 0, -7, 0.6, 4
        box 0, -9, 5, 0.6
        """,
    ),
    Example(
        "Simulate rain falling", listOf("rain", "rain falling", "falling rain", "raining"),
        "snow weather cloud drop storm many particles", listOf(Form.Moving),
        """
        say Every drop falls at the same speed, but they all start at different heights.
        title Rain
        view -8 to 8, 0 to 12
        repeat i from 1 to 40: line 16*random(i) - 8, 10 - mod(6*t + 10*random(i + 50), 10), 16*random(i) - 8, 9.5 - mod(6*t + 10*random(i + 50), 10) blue
        cloud -4, 11, 6
        cloud 3, 11, 7
        line -8, 0, 8, 0 green thick
        """,
    ),
    Example(
        "Show me how the particles of a gas move, and let me heat it", listOf("gas", "gas particles", "particles in a gas", "particles of a gas"),
        "molecule atom heat temperature crowd people bounce box spread random air sound", listOf(Form.Moving, Form.Sliding),
        """
        say The hotter the gas, the faster its particles move and the harder they hit the walls.
        title A gas in a box
        slider heat 0.2 to 3 start 1 "Heat"
        box 0, 0, 12, 12 outline
        repeat i from 1 to 30: circle 5.6*sin(heat*t*random(i) + 6*random(i + 40)), 5.6*cos(heat*t*random(i + 80) + 6*random(i + 120)), 0.25 red
        """,
    ),
    Example(
        "Simulate a race between a tortoise and a hare", listOf("race"),
        "run faster slower compare speed two runners overtake", listOf(Form.Moving),
        """
        say The hare is quicker, but it stops for a sleep, so the tortoise wins.
        title The tortoise and the hare
        let time = mod(t, 14)
        let hare = if(time < 3, 4*time, 12 + max(0, time - 12)*4) - 10
        let tortoise = min(1.7*time, 20) - 10
        line -10, 0, 10, 0 green thick
        line 10, 0, 10, 4 red "Finish"
        circle tortoise, 0.8, 0.7 green "Tortoise"
        circle hare, 2.6, 0.5 brown "Hare"
        """,
    ),
    Example(
        "Draw an atom of helium", listOf("helium atom", "atom", "atom of helium"),
        "nucleus electron proton neutron chemistry physics molecule element", listOf(Form.Shape, Form.Moving),
        """
        say Two electrons go round a nucleus of two protons and two neutrons.
        title A helium atom
        space tilt 25
        ball 0.4, 0, 0.35, 0.5 red "Proton"
        ball -0.4, 0, -0.35, 0.5 red
        ball -0.4, 0.1, 0.4, 0.5 grey "Neutron"
        ball 0.4, 0.1, -0.4, 0.5 grey
        ring 0, 0, 0, 4 quiet dashed
        ball 4*cos(2*t), 4*sin(2*t), 0, 0.25 blue "Electron"
        ball -4*cos(2*t), -4*sin(2*t), 0, 0.25 blue
        """,
    ),
    Example(
        "Draw a molecule of carbon dioxide", listOf("carbon dioxide", "carbon dioxide molecule", "co2", "co2 molecule"),
        "atom oxygen hydrogen bond chemistry structure", listOf(Form.Shape),
        """
        say One carbon atom sits in the middle, joined to an oxygen atom on each side.
        title Carbon dioxide
        space spin tilt 12
        rod -2.2, 0, 0.25, 2.2, 0, 0.25 grey thick
        rod -2.2, 0, -0.25, 2.2, 0, -0.25 grey thick
        ball 0, 0, 0, 1 black "Carbon"
        ball -2.4, 0, 0, 0.9 red "Oxygen"
        ball 2.4, 0, 0, 0.9 red "Oxygen"
        """,
    ),
    Example(
        "Draw a park with trees, a person and a dog", listOf("park"),
        "scene garden place outside sky ground people animals street village farm", listOf(Form.Shape),
        """
        say Someone is out with their dog on a sunny day.
        title A walk in the park
        line -10, 0, 10, 0 green thick
        tree -7, 0, 6
        tree 7, 0, 5
        person -1, 0, 3.5
        dog 2, 0, 2.5
        flower -3.5, 0, 1.5 pink
        sun 6, 9, 3
        cloud -2, 8.5, 4
        """,
    ),
    Example(
        "Draw a house by the sea at night", listOf("night sky", "stars", "night"),
        "moon star dark scene beach island", listOf(Form.Shape),
        """
        say The Moon is up, and there is a light on in the house.
        title A house by the sea
        box 0, 4, 20, 14 blue
        box 0, -5, 20, 4 teal
        repeat i from 1 to 25: circle 19*random(i) - 9.5, 4 + 7*random(i + 60), 0.08 white
        moon 6, 8, 2.5 yellow
        house -5, -3, 5 brown
        boat 4, -4, 4
        """,
    ),
    Example(
        "Draw a castle", listOf("castle", "fort"),
        "building tower wall flag bridge church knight", listOf(Form.Shape),
        """
        say Two towers stand on each side of the gate.
        title A castle
        line -8, 0, 8, 0 green thick
        box 0, 2.5, 8, 5 grey
        box -4.5, 3.5, 2.5, 7 grey
        box 4.5, 3.5, 2.5, 7 grey
        repeat i from 0 to 4: box -3 + 1.5*i, 5.4, 0.8, 0.8 grey
        polygon -6, 7, -3, 7, -4.5, 9.5 red
        polygon 3, 7, 6, 7, 4.5, 9.5 red
        box 0, 1.4, 2, 2.8 brown
        box -4.5, 4.5, 0.6, 1.2 yellow
        box 4.5, 4.5, 0.6, 1.2 yellow
        """,
    ),
    Example(
        "Draw a smiley face", listOf("smiley face", "smiley", "happy face", "face", "smile"),
        "head eyes mouth emoji sad person", listOf(Form.Shape),
        """
        say Here’s a happy face.
        title A smiley face
        circle 0, 0, 5 yellow
        circle -1.8, 1.5, 0.5 black
        circle 1.8, 1.5, 0.5 black
        curve 3*cos(s), 3*sin(s) for s from pi + 0.4 to 2*pi - 0.4 black thick
        """,
    ),
    Example(
        "Draw a flower", listOf("flower", "daisy", "flower with petals"),
        "plant petal garden nature leaf rose pattern", listOf(Form.Shape),
        """
        say Here’s a pink flower with eight petals.
        title A flower
        line 0, 0, 0, -8 green thick
        ellipse 1, -5, 1, 0.4 green turn 30 deg
        repeat i from 1 to 8: circle 2.2*cos(i*45 deg), 2.2*sin(i*45 deg), 1.1 pink
        circle 0, 0, 1.5 yellow
        """,
    ),
    Example(
        "Draw an ice cream", listOf("ice cream", "ice cream cone"),
        "food sweet cake cone drink fruit", listOf(Form.Shape),
        """
        say Two scoops, strawberry on top of vanilla.
        title An ice cream
        polygon -1.8, 0, 1.8, 0, 0, -6 brown
        circle 0, 1, 2 yellow
        circle 0, 3.6, 1.7 pink
        circle 0, 5.6, 0.4 red
        """,
    ),
    Example(
        "Draw the flag of Italy", listOf("italian flag", "flag of italy", "italy's flag"),
        "stripes country colours red white green", listOf(Form.Shape),
        """
        say The Italian flag has three upright stripes: green, white and red.
        title The flag of Italy
        box -3, 0, 3, 6 green
        box 0, 0, 3, 6 white
        box 3, 0, 3, 6 red
        """,
    ),
    Example(
        "Draw a target with three rings", listOf("target", "bullseye", "dartboard"),
        "circle inside another inside bigger smaller middle nested archery", listOf(Form.Shape),
        """
        say The biggest circle goes down first, and each smaller one sits on top of it.
        title A target
        circle 0, 0, 5 red
        circle 0, 0, 3.4 white
        circle 0, 0, 1.8 red
        text 0, -6 "Aim for the middle"
        """,
    ),
    Example(
        "Draw a square with a star inside it", listOf("star inside a square"),
        "circle triangle shape inside within contains put", listOf(Form.Shape),
        """
        say The yellow star sits in the middle of the purple square.
        title A star in a square
        box 0, 0, 10, 10 purple
        star 0, 0, 3.5 yellow
        """,
    ),
    Example(
        "Draw six dots in a ring", listOf("ring of dots", "six dots in a ring", "circle of dots"),
        "arrange around circles row pattern equally spaced", listOf(Form.Shape),
        """
        say Six dots, spaced evenly round a ring.
        title Six dots
        repeat i from 1 to 6: circle 4*cos(i*60 deg), 4*sin(i*60 deg), 0.8 blue
        """,
    ),
    Example(
        "Draw a game of noughts and crosses", listOf("noughts and crosses", "tic tac toe"),
        "board grid squares game row column table", listOf(Form.Shape),
        """
        say Crosses can win here by taking the bottom right corner.
        title Noughts and crosses
        line -1, -3, -1, 3 thick
        line 1, -3, 1, 3 thick
        line -3, -1, 3, -1 thick
        line -3, 1, 3, 1 thick
        text -2, 2 "X" red size 40
        text 0, 0 "X" red size 40
        text 2, 2 "O" blue size 40
        text -2, -2 "O" blue size 40
        """,
    ),
    Example(
        "Show the four directions on a compass", listOf("compass", "compass directions", "points of a compass", "north south east and west"),
        "north south east west map arrows around labels places", listOf(Form.Shape),
        """
        say North is up, and east is on the right.
        title A compass
        ring 0, 0, 5 thick
        arrow 0, 0, 0, 4 red
        line 0, 0, 0, -4
        line -4, 0, 4, 0
        text 0, 6 "North" red
        text 6.6, 0 "East"
        text 0, -6 "South"
        text -6.8, 0 "West"
        """,
    ),
    Example(
        "Draw a spiral", listOf("spiral"),
        "pattern shell galaxy curl swirl art parametric", listOf(Form.Shape, Form.Curve),
        """
        say The spiral moves out by the same amount on every turn.
        title A spiral
        curve 0.3*s*cos(s), 0.3*s*sin(s) for s from 0 to 25 purple
        """,
    ),
    Example(
        "Draw a beating heart", listOf("beating heart", "heart", "heart beating", "love heart"),
        "love pulse", listOf(Form.Shape, Form.Moving),
        """
        say Here’s a heart, beating about once a second.
        title A beating heart
        heart 0, 0, 4 + 0.3*sin(6*t) red
        """,
    ),
    Example(
        "Show me the double helix of DNA", listOf("dna", "double helix", "dna double helix"),
        "biology gene strand twist body", listOf(Form.Shape, Form.Moving),
        """
        say Two strands wind round each other, joined by pairs of bases.
        title DNA
        space spin tilt 8
        curve 2*cos(s), 2*sin(s), 0.7*s for s from 0 to 12 blue thick
        curve -2*cos(s), -2*sin(s), 0.7*s for s from 0 to 12 red thick
        repeat k from 0 to 20: rod 2*cos(0.6*k), 2*sin(0.6*k), 0.42*k, 0, 0, 0.42*k green
        repeat k from 0 to 20: rod 0, 0, 0.42*k, -2*cos(0.6*k), -2*sin(0.6*k), 0.42*k yellow
        note 3.4, 0, 8 "Sugar and phosphate"
        note -3.4, 0, 1 "Bases in pairs"
        """,
    ),
    Example(
        "Show me the layers of the Earth", listOf("layers of the earth", "inside of the earth", "structure of the earth", "earth's layers"),
        "inside planet core crust mantle cut section parts", listOf(Form.Shape),
        """
        say Under a thin crust there is hot rock, and in the middle a core of iron.
        title Inside the Earth
        circle 0, 0, 5 brown
        circle 0, 0, 4.7 red
        circle 0, 0, 2.8 orange
        circle 0, 0, 1.2 yellow
        text 0, 0 "Inner core" black size 12
        text 0, 2 "Outer core" black size 14
        text 0, 3.8 "Mantle" white
        text 0, 5.6 "Crust"
        """,
    ),
    Example(
        "Show me why there are tides", listOf("tides", "tides work", "why there are tides", "the tide"),
        "moon sea pull gravity earth water ocean coast day", listOf(Form.Moving, Form.Shape),
        """
        say The Moon pulls the sea into two bulges. As the Earth turns, each coast passes through both.
        title Tides
        ellipse 0, 0, 3.4, 2.4 teal faint
        circle 0, 0, 2 blue "Earth"
        circle 8, 0, 0.7 grey "Moon"
        arrow 6.8, 0, 4, 0 "Pull"
        circle 2*cos(t/2), 2*sin(t/2), 0.22 red "You"
        """,
    ),
    Example(
        "Show me the forces on a flying plane", listOf("forces on a plane", "how a plane flies"),
        "arrow push pull lift weight thrust drag gravity physics lever balance book table", listOf(Form.Shape),
        """
        say In level flight, lift balances weight, and thrust balances drag.
        title Forces on a plane
        plane 0, 0, 5
        arrow 0, 0.8, 0, 4.5 green "Lift"
        arrow 0, -0.8, 0, -4.5 red "Weight"
        arrow 3, 0, 7, 0 blue "Thrust"
        arrow -3, 0, -7, 0 orange "Drag"
        """,
    ),
    Example(
        "Draw a simple electric circuit with a battery and a bulb", listOf("electric circuit", "circuit", "simple circuit"),
        "electricity wire switch current power light energy", listOf(Form.Shape),
        """
        say The current goes round the loop, from the battery through the bulb and back.
        title An electric circuit
        line -5, 0, -5, 5, -1, 5 thick
        line 1, 5, 5, 5, 5, 0, 1, 0 thick
        line -1, 0, -5, 0 thick
        bulb 0, 4.3, 3
        box 0, 0, 2.4, 1 red "Battery"
        arrow -3.6, 5.8, -2, 5.8 blue "Current"
        """,
    ),
    Example(
        "Show me solids, liquids and gases as particles", listOf("states of matter", "solids liquids and gases", "solid liquid and gas"),
        "matter particle molecule atom three side by side heat ice water steam", listOf(Form.Shape),
        """
        say In a solid the particles are packed in rows, in a liquid they touch but can move, and in a gas they fly about.
        title Three states of matter
        box -7, 0, 5, 5 outline
        box 0, 0, 5, 5 outline
        box 7, 0, 5, 5 outline
        repeat i from 0 to 11: circle -8.5 + mod(i, 4), -2 + floor(i/4), 0.48 blue
        repeat i from 0 to 11: circle -1.8 + 1.1*mod(i, 4) + 0.2*sin(2*t + i), -2 + 0.9*floor(i/4) + 0.1*sin(3*t + 2*i), 0.45 teal
        repeat i from 1 to 6: circle 7 + 2*sin(t*(1 + random(i)) + i), 2*cos(t*(1 + random(i + 9)) + 2*i), 0.4 red
        text -7, 3.4 "Solid"
        text 0, 3.4 "Liquid"
        text 7, 3.4 "Gas"
        """,
    ),
    Example(
        "Draw a Venn diagram of birds and swimmers", listOf("venn diagram"),
        "overlap both sets set common circles intersection union", listOf(Form.Shape),
        """
        say Penguins and ducks are birds that can swim, so they belong in the middle.
        title Birds and swimmers
        ring -2, 0, 4 blue thick
        ring 2, 0, 4 orange thick
        text -3, 4.8 "Birds" blue
        text 3, 4.8 "Swimmers" orange
        text -4, 0 "Robin"
        text 0, 0.7 "Penguin"
        text 0, -0.7 "Duck"
        text 4, 0 "Shark"
        """,
    ),
    Example(
        "Show me how the area of a circle depends on its radius", listOf("area of a circle", "circle area"),
        "size measure formula geometry square volume bigger smaller", listOf(Form.Sliding, Form.Shape),
        """
        say Double the radius, and the area is four times as big.
        title The area of a circle
        slider r 1 to 5 start 3 "Radius" "cm"
        circle 0, 0, r teal
        line 0, 0, r, 0 white thick
        text r/2, 0.4 "r" white
        readout "Area" pi*r^2 "cm²"
        """,
    ),
    Example(
        "Show me Pythagoras’ theorem", listOf("pythagoras", "pythagoras theorem", "pythagoras' theorem", "pythagorean theorem"),
        "triangle side right angle geometry length hypotenuse square", listOf(Form.Sliding, Form.Shape),
        """
        say The square of the longest side equals the squares of the other two added together.
        title Pythagoras’ theorem
        slider a 1 to 6 start 4 "a"
        slider b 1 to 6 start 3 "b"
        polygon 0, 0, a, 0, 0, b blue
        text a/2, -0.5 "a = {a}"
        text -1, b/2 "b = {b}"
        text a/2 + 0.8, b/2 + 0.6 "c"
        readout "c" sqrt(a^2 + b^2)
        """,
    ),
    Example(
        "Show me what m and c do to the line y = mx + c", listOf("straight line", "equation of a line", "equation of a straight line", "y = mx + c"),
        "gradient intercept linear function algebra change", listOf(Form.Curve, Form.Sliding),
        """
        say The number m sets how steep the line is, and c is where it crosses the y axis.
        title y = mx + c
        slider m -3 to 3 start 1 "m"
        slider c -5 to 5 start 2 "c"
        plot m*x + c from -6 to 6 blue
        circle 0, c, 0.2 red "c"
        """,
    ),
    Example(
        "Show me the slope of x squared at a point I can move", listOf("derivative", "tangent", "tangent line", "slope of a curve", "derivative of x squared", "differentiation"),
        "gradient calculus steep rate root newton", listOf(Form.Curve, Form.Sliding),
        """
        say The slope of x squared is always twice x.
        title The slope of x²
        slider p -2 to 2 start 1 "Point"
        plot x^2 from -3 to 3 blue "x²"
        plot p^2 + 2*p*(x - p) from -3 to 3 orange "tangent"
        circle p, p^2, 0.12 red
        readout "Slope" 2*p
        """,
    ),
    Example(
        "Show me the area under a curve", listOf("area under a curve", "integral", "integration", "area under the curve"),
        "calculus sum shade definite", listOf(Form.Curve, Form.Sliding),
        """
        say The integral is the area between the curve and the axis.
        title The area under x²
        slider b 0 to 3 start 2 "Up to"
        plot x^2 from 0 to 3 blue
        shade x^2 from 0 to b
        readout "Area" b^3/3
        """,
    ),
    Example(
        "Show me how rectangles add up to an integral", listOf("riemann sum", "riemann sums"),
        "area rectangles approximate calculus strips trapezium bars under limit", listOf(Form.Curve, Form.Sliding),
        """
        say The thinner the rectangles, the closer their total gets to the real area.
        title Rectangles under x²
        slider n 2 to 40 start 8 "Rectangles"
        repeat i from 0 to n - 1: box 3*(i + 0.5)/n, 4.5*((i + 0.5)/n)^2, 3/n, 9*((i + 0.5)/n)^2 teal
        plot x^2 from 0 to 3 blue
        readout "Total" sum(i, 0, n - 1, 3/n*(3*(i + 0.5)/n)^2)
        """,
    ),
    Example(
        "Build a square wave from sine waves", listOf("square wave", "fourier series", "fourier"),
        "sum add series harmonics sound music terms approximation", listOf(Form.Curve, Form.Sliding),
        """
        say Add more sine waves, and the sum gets closer and closer to a square wave.
        title A square wave from sines
        slider n 1 to 25 start 3 "Sine waves"
        plot 4/pi*sum(k, 1, n, sin((2*k - 1)*x)/(2*k - 1)) from 0 to 4*pi
        """,
    ),
    Example(
        "Show me how a circle makes a sine wave", listOf("circle makes a sine wave", "where sine comes from", "sine and the circle"),
        "trigonometry angle round height rotate cos", listOf(Form.Moving, Form.Curve),
        """
        say As a point goes round a circle, its height draws a sine wave.
        title A circle makes a wave
        ring -2, 0, 1
        line -2, 0, -2 + cos(t), sin(t)
        line -2 + cos(t), sin(t), 0, sin(t) quiet dashed
        curve s, sin(t - s) for s from 0 to 2*pi blue
        circle -2 + cos(t), sin(t), 0.09 red
        circle 0, sin(t), 0.09 red
        """,
    ),
    Example(
        "Show me what the mean and standard deviation do to a bell curve", listOf("bell curve", "normal distribution", "gaussian", "gaussian distribution"),
        "statistics spread average variance shape", listOf(Form.Chance, Form.Curve),
        """
        say The mean moves the curve along, and the standard deviation makes it wider and flatter.
        title The bell curve
        slider mean -3 to 3 start 0 "Mean"
        slider sd 0.5 to 3 start 1 "Standard deviation"
        plot normal(x, mean, sd) from -8 to 8 blue
        shade normal(x, mean, sd) from mean - sd to mean + sd
        """,
    ),
    Example(
        "Show me how many heads to expect when I toss coins", listOf("binomial distribution", "coin tosses", "tossing coins", "coin flips"),
        "flip luck fair probability number successes", listOf(Form.Chance, Form.Bars),
        """
        say More tosses make the hump smoother and narrower.
        title Tossing coins
        slider n 2 to 40 start 20 "Tosses"
        slider p 0 to 1 start 0.5 "Chance of heads"
        bars binomial(k, n, p) for k from 0 to n
        """,
    ),
    Example(
        "Show me the chance that it rains at least once as the days go by", listOf("chance of at least one"),
        "probability never happens any more tries increase least roll dice again repeated", listOf(Form.Chance, Form.Curve),
        """
        say Even a small daily chance adds up. Slide it and see.
        title Rain at least once
        slider p 0.01 to 0.5 start 0.1 "Chance each day"
        plot 1 - (1 - p)^x from 0 to 30 blue
        axes "days" "chance of rain by then"
        readout "After a week" 100*(1 - (1 - p)^7) "%"
        """,
    ),
    Example(
        "Show me the law of large numbers with coin tosses", listOf("law of large numbers"),
        "average settle long run many random toss converge proportion", listOf(Form.Chance, Form.Curve),
        """
        say Early on the share of heads jumps about. After hundreds of tosses it settles near a half.
        title The share of heads
        slider go 1 to 20 start 3 "Try another"
        plot 0.5 + walk(x, go)/(2*x) from 5 to 400 blue
        plot 0.5 from 5 to 400 quiet dashed
        axes "tosses" "share of heads"
        """,
    ),
    Example(
        "Show me lots of random points landing in a square and a circle", listOf("monte carlo", "monte carlo pi", "estimate pi"),
        "dart scatter dots simulation many estimate random", listOf(Form.Chance, Form.Moving),
        """
        say About 79 in every 100 points land inside the circle, which gives a way to work out pi.
        title Random points
        box 0, 0, 10, 10 outline
        ring 0, 0, 5 orange thick
        repeat i from 1 to 150: circle 10*random(i) - 5, 10*random(i + 200) - 5, 0.1 blue when i < 10*t
        """,
    ),
    Example(
        "Show me a random walk", listOf("random walk", "random walks"),
        "chance steps stock price drunk stagger", listOf(Form.Chance, Form.Curve, Form.Sliding),
        """
        say At every step it goes up or down by one, at random. It often strays a long way.
        title A random walk
        slider start 1 to 20 start 3 "Try another"
        plot walk(x, start) from 0 to 200
        axes "steps" "distance"
        """,
    ),
    Example(
        "Draw a tree diagram for tossing a coin twice", listOf("tree diagram", "probability tree"),
        "probability branches outcomes heads tails", listOf(Form.Chance, Form.Links),
        """
        say There are four equally likely results, so two heads has a chance of a quarter.
        title Tossing a coin twice
        link "Start" -> "Heads" "1/2"
        link "Start" -> "Tails" "1/2"
        link "Heads" -> "Heads, heads" "1/2"
        link "Heads" -> "Heads, tails" "1/2"
        link "Tails" -> "Tails, heads" "1/2"
        link "Tails" -> "Tails, tails" "1/2"
        """,
    ),
    Example(
        "Plot my revision hours against my marks: 1 42, 2 48, 3 55, 4 53, 5 64, 6 70, 8 78", listOf("scatter graph", "scatter plot", "correlation"),
        "points data two things relationship against line best fit trend height weight", listOf(Form.Chance, Form.Curve),
        """
        say Each extra hour goes with about five more marks.
        title Revision and marks
        points 1 42, 2 48, 3 55, 4 53, 5 64, 6 70, 8 78
        plot 37.4 + 5.2*x from 0 to 9 quiet dashed
        axes "hours" "marks"
        """,
    ),
    Example(
        "Draw Pascal’s triangle", listOf("pascal's triangle", "pascals triangle"),
        "numbers pattern rows binomial coefficients maths add", listOf(Form.Shape),
        """
        say Each number is the sum of the two above it.
        title Pascal’s triangle
        repeat n from 0 to 6: repeat k from 0 to n: text 1.6*(k - n/2), -n "{choose(n, k)}"
        """,
    ),
    Example(
        "How fast does a population of rabbits grow", listOf("exponential growth", "population growth", "rabbits"),
        "doubling virus bacteria spread increase rate multiply money interest savings investment decay half life", listOf(Form.Curve, Form.Sliding),
        """
        say The more rabbits there are, the faster they multiply.
        title Growing numbers of rabbits
        slider r 0.1 to 1 start 0.5 "Growth each year"
        plot 10*exp(r*x) from 0 to 6 green
        axes "years" "rabbits"
        readout "After six years" 10*exp(6*r)
        """,
    ),
    Example(
        "Graph how a phone charges, quickly at first and then more slowly", listOf("battery charging", "phone charging"),
        "warm heat hot cold temperature fill approach level settle slow time curve rise fall reach limit room", listOf(Form.Curve, Form.Sliding),
        """
        say The nearer the battery is to full, the more slowly it charges.
        title Charging a phone
        slider speed 0.5 to 3 start 1 "Charger"
        plot 100*(1 - exp(-speed*x/40)) from 0 to 180 green
        axes "minutes" "battery (%)"
        readout "After an hour" 100*(1 - exp(-1.5*speed)) "%"
        """,
    ),
    Example(
        "Show supply and demand, and let me change them", listOf("supply and demand", "supply and demand curve", "supply and demand curves"),
        "price economics market cross two lines equilibrium cost sell buy", listOf(Form.Curve, Form.Sliding),
        """
        say The price settles where the lines cross. When more people want something, the price goes up.
        title Supply and demand
        slider demand 6 to 14 start 10 "Demand"
        let q = (demand - 1)/2
        plot 1 + x from 0 to 12 green "Supply"
        plot demand - x from 0 to 12 blue "Demand"
        circle q, 1 + q red
        axes "how many" "price (£)"
        readout "Price" 1 + q "£"
        """,
    ),
    Example(
        "Which languages have the most speakers", listOf("languages", "most spoken languages"),
        "biggest largest highest popular people world top", listOf(Form.Bars),
        """
        say English and Mandarin are far ahead of the rest.
        title Speakers, in millions
        bars "English" 1500, "Mandarin Chinese" 1200, "Hindi" 610, "Spanish" 560, "French" 310
        """,
    ),
    Example(
        "Chart the tallest mountains", listOf("tallest mountains", "highest mountains"),
        "biggest largest highest countries buildings animals fastest world top five area", listOf(Form.Bars),
        """
        say Everest is the tallest, about 240 metres ahead of K2.
        title The tallest mountains
        bars "Everest" 8849, "K2" 8611, "Kangchenjunga" 8586, "Lhotse" 8516, "Makalu" 8485 "m"
        """,
    ),
    Example(
        "Show me how the world’s population has grown", listOf("world population", "population of the world"),
        "people since over time years history change rise", listOf(Form.Trend),
        """
        say The world has gone from about 2.5 billion people in 1950 to 8 billion in 2022.
        title World population
        trend "1950" 2.5, "1970" 3.7, "1990" 5.3, "2010" 7, "2022" 8 "billion"
        """,
    ),
    Example(
        "My sleep this week was 6.5, 7, 5.5, 8, 7.5, 9 and 8 hours", listOf("sleep"),
        "week days each day daily line improving better monday", listOf(Form.Trend),
        """
        say Apart from Wednesday, your sleep has been getting longer.
        title Your sleep
        trend "Mon" 6.5, "Tue" 7, "Wed" 5.5, "Thu" 8, "Fri" 7.5, "Sat" 9, "Sun" 8 "hours"
        """,
    ),
    Example(
        "Make a pie chart of what air is made of", listOf("air", "what air is made of", "gases in the air"),
        "gas nitrogen oxygen share percentage composition", listOf(Form.Share),
        """
        say Air is mostly nitrogen. Only about a fifth of it is oxygen.
        title What air is made of
        pie "Nitrogen" 78, "Oxygen" 21, "Other gases" 1 "%"
        """,
    ),
    Example(
        "I spend 640 on rent, 220 on food, 90 on travel and save 150. Draw it", listOf("budget"),
        "money spending month cost bills income where goes", listOf(Form.Share),
        """
        say Rent takes more than half of what you spend each month.
        title Your month
        pie "Rent" 640, "Food" 220, "Travel" 90, "Savings" 150 "£"
        """,
    ),
    Example(
        "Give me a timeline of the race to the Moon", listOf("race to the moon", "space race", "moon landings", "history of space travel"),
        "space history years events war reign century invention life computer", listOf(Form.Dates),
        """
        say It took twelve years to get from the first satellite to people on the Moon.
        title The race to the Moon
        timeline 1957 "Sputnik goes into orbit", 1961 "Gagarin goes round the Earth", 1965 "The first spacewalk", 1969 "People land on the Moon"
        """,
    ),
    Example(
        "Draw a flowchart for making tea", listOf("making tea", "tea", "how to make tea"),
        "process recipe order cook instructions method fix repair", listOf(Form.Steps),
        """
        say Good tea needs boiling water and four minutes of patience.
        title Making tea
        steps "Boil the water" -> "Warm the pot" -> "Add the tea" -> "Wait four minutes" -> "Pour"
        """,
    ),
    Example(
        "How does a bill become law in the UK", listOf("bill becomes law", "bill becomes a law", "how a bill becomes law", "law is made", "laws are made"),
        "parliament government stage happens after explain order works", listOf(Form.Steps),
        """
        say A bill must pass both Houses of Parliament and then be signed by the King.
        title How a bill becomes law
        steps "First reading" "The bill is introduced" -> "Second reading" "MPs debate the main idea" -> "Committee stage" "A small group checks every line" -> "Third reading" "The final vote in the Commons" -> "House of Lords" "The same stages again" -> "Royal Assent" "The King agrees, and it becomes law"
        """,
    ),
    Example(
        "Show me the water cycle", listOf("water cycle", "the water cycle", "rain cycle"),
        "rain sea cloud river weather nature evaporation life stages grows", listOf(Form.Ring),
        """
        say The same water goes round and round between the sea, the sky and the land.
        title The water cycle
        cycle "Sea" -> "Vapour rises" -> "Clouds" -> "Rain" -> "Rivers"
        """,
    ),
    Example(
        "Draw a food web for a pond", listOf("food web", "pond food web"),
        "eat animal energy nature system explain diagram connected parts", listOf(Form.Links),
        """
        say Energy starts with the Sun and passes along to whatever eats what.
        title A pond’s food web
        link "Sun" -> "Water plants" "light"
        link "Water plants" -> "Insects" "eaten by"
        link "Water plants" -> "Snails" "eaten by"
        link "Insects" -> "Frogs" "eaten by"
        link "Snails" -> "Fish" "eaten by"
        link "Frogs" -> "Heron" "eaten by"
        link "Fish" -> "Heron" "eaten by"
        """,
    ),
    Example(
        "Explain how an email gets to someone with a diagram", listOf("email", "how email works"),
        "internet send message works system machine power energy flows inside parts connect through house", listOf(Form.Links),
        """
        say Your phone hands the email to a server, and servers pass it along until the other phone collects it.
        title How an email travels
        link "Your phone" -> "Your mail server" "sends it"
        link "Your mail server" -> "Address book" "asks where to go"
        link "Your mail server" -> "Their mail server" "passes it on"
        link "Their mail server" -> "Their phone" "delivers it"
        """,
    ),
    Example(
        "Draw a family tree with Ann and Bob as the parents of Cat and Dan", listOf("family tree"),
        "children mother father relatives organisation company people", listOf(Form.Links),
        """
        say Ann and Bob have two children, Cat and Dan.
        title A family tree
        link "Ann" -> "Cat"
        link "Bob" -> "Cat"
        link "Ann" -> "Dan"
        link "Bob" -> "Dan"
        """,
    ),
    Example(
        "Compare cats and dogs", listOf("cats and dogs", "cats versus dogs", "cats vs dogs"),
        "table versus difference between pets pros cons better", listOf(Form.Table),
        """
        say Cats look after themselves more, and dogs need more of your time.
        title Cats and dogs
        compare "" "Cats" "Dogs"
        row "Exercise" "A little play" "A walk every day"
        row "Left alone" "Usually fine" "Not for long"
        row "Training" "Hard" "Easy"
        """,
    ),
    Example(
        "Show me the difference between weather and climate", listOf("weather and climate"),
        "compare meaning explain two words similar mean versus", listOf(Form.Table),
        """
        say Weather is what happens today, and climate is what usually happens.
        title Weather and climate
        compare "" "Weather" "Climate"
        row "How long" "Hours or days" "Thirty years or more"
        row "Example" "It is raining in Leeds" "Leeds gets rain in most weeks"
        row "Changes" "Quickly" "Slowly"
        """,
    ),
)

internal val ChangeExamples: List<ChangeExample> = listOf(
    ChangeExample(
        "Draw the Sun and the Earth",
        """
        say The Earth goes round the Sun once a year.
        title The Earth and the Sun
        circle 0, 0, 1.5 yellow "Sun"
        circle 6*cos(t), 6*sin(t), 0.5 blue "Earth"
        """,
        "Make the Sun orange and add Mars, further out and slower",
        """
        say The Sun is orange now, and Mars takes nearly twice as long as the Earth to go round.
        circle 0, 0, 1.5 orange "Sun"
        circle 9*cos(0.53*t), 9*sin(0.53*t), 0.4 red "Mars"
        """,
    ),
    ChangeExample(
        "Draw a balloon",
        """
        say Here’s a red balloon on a string.
        title A balloon
        line 0, 0, 0, -6
        circle 0, 2, 2 red "Balloon"
        """,
        "Add a slider for how big it is",
        """
        say Slide it to blow the balloon up.
        slider size 0.5 to 5 start 2 "Size"
        circle 0, size, size red "Balloon"
        """,
    ),
)
