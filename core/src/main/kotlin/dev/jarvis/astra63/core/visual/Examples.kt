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

    val words = words.split(' ').map(::stem).toSet()
}

/** A request and the picture that answers it well. The model sees one or two that are near what the owner asked. */
internal class Example(val forms: Set<Form>, val request: String, val about: String, source: String) {
    constructor(form: Form, request: String, about: String, source: String) : this(setOf(form), request, about, source)
    constructor(form: Form, second: Form, request: String, about: String, source: String) : this(setOf(form, second), request, about, source)

    val source = source.trimIndent()
    val words = stems("$request $about")
}

/** A change to a picture, and the whole new picture. */
internal class ChangeExample(val request: String, source: String, val change: String, changed: String) {
    val source = source.trimIndent()
    val changed = changed.trimIndent()
}

private val small = "a an the of in on at to for with and or is are was be by it its me my i you show draw make give can could please how what does do that this as from into like look so some".split(' ').toSet()

internal fun stem(word: String): String {
    var text = word
    for (end in listOf("'s", "ing", "es", "ed", "s")) if (text.length > end.length + 2 && text.endsWith(end)) { text = text.dropLast(end.length); break }
    if (text.length > 4 && text.last() == text[text.length - 2] && text.last() !in "aeiouls") text = text.dropLast(1)
    return text.trimEnd('e')
}

internal fun stems(text: String): Set<String> =
    Regex("""[\p{L}\d]+(?:'s)?""").findAll(text.lowercase().replace('’', '\'')).map { it.value }.filter { it !in small }.map(::stem).toSet()

/** The most useful examples for this request, best last, because a small model copies what it read last. */
internal fun examplesFor(request: String, count: Int = 2): List<Example> {
    val words = stems(request)
    val all = Regex("""\p{L}+""").findAll(request.lowercase()).map { stem(it.value) }.toSet()
    // Rare words say more about what a picture is of than common ones.
    val common = Examples.flatMap { it.words }.groupingBy { it }.eachCount()
    val asked = Form.entries.associateWith { form -> all.count { it in form.words } }
    val scored = Examples.map { example ->
        val shared = example.words.filter { it in words }.sumOf { 3.0 / common.getValue(it) }
        example to shared + example.forms.sumOf { minOf(2, asked.getValue(it)) } * 1.5 / example.forms.size
    }.sortedByDescending { it.second }
    val best = scored.first().first
    val rest = scored.drop(1).map { it.first }
    // The second one shows another way to draw, unless nothing else fits.
    val more = rest.firstOrNull { it.forms != best.forms } ?: rest.first()
    return listOf(best, more).take(count).reversed()
}

internal fun Example.asExchange() = Exchange(0, request, source)

internal val Examples: List<Example> = listOf(
    Example(
        Form.Moving, "Show me the Moon going round the Earth", "orbit planet space satellite sun",
        """
        say The Moon goes round the Earth about once every 27 days.
        title The Moon’s orbit
        slider speed 0 to 3 start 1 "Speed" "×"
        ring 0, 0, 6 quiet
        circle 0, 0, 1.5 blue "Earth"
        circle 6*cos(t*speed), 6*sin(t*speed), 0.5 grey "Moon"
        """,
    ),
    Example(
        Form.Moving, "Draw the inner planets going round the Sun", "solar system planet orbit space mercury venus earth mars speed",
        """
        say The planets near the Sun go round it faster than the ones far away.
        title The inner planets
        circle 0, 0, 1 yellow "Sun"
        repeat i from 1 to 4: ring 0, 0, 2*i quiet
        circle 2*cos(2*t), 2*sin(2*t), 0.2 grey "Mercury"
        circle 4*cos(1.2*t), 4*sin(1.2*t), 0.35 orange "Venus"
        circle 6*cos(0.8*t), 6*sin(0.8*t), 0.4 blue "Earth"
        circle 8*cos(0.5*t), 8*sin(0.5*t), 0.3 red "Mars"
        """,
    ),
    Example(
        Form.Moving, Form.Sliding, "Show me how a pendulum swings and let me change its length", "string clock swing gravity period rope",
        """
        say A longer pendulum swings more slowly.
        title A pendulum
        slider length 1 to 8 start 5 "Length" "m"
        let angle = 0.5*cos(t*sqrt(9.8/length))
        line -3, 5, 3, 5 brown
        line 0, 5, length*sin(angle), 5 - length*cos(angle)
        circle length*sin(angle), 5 - length*cos(angle), 0.5 red
        """,
    ),
    Example(
        Form.Moving, Form.Sliding, "Animate a bouncing ball", "gravity drop jump height bounce",
        """
        say The ball slows as it climbs and speeds up as it falls.
        title A bouncing ball
        slider height 1 to 8 start 5 "Height" "m"
        let p = mod(t, 2) - 1
        line -5, 0, 5, 0 green
        circle 0, 0.5 + height*(1 - p^2), 0.5 orange "Ball"
        """,
    ),
    Example(
        Form.Curve, Form.Sliding, "Show me a wave moving, with sliders for its height and wavelength", "sound light water sea frequency amplitude ripple",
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
        Form.Moving, Form.Sliding, "Simulate firing a cannonball and let me change the angle", "projectile throw kick gun arrow launch path distance range",
        """
        say Forty-five degrees sends the ball the furthest.
        title Firing a cannonball
        slider angle 10 to 80 start 45 "Angle" "°"
        let vx = 10*cos(angle*pi/180)
        let vy = 10*sin(angle*pi/180)
        let flight = 2*vy/9.8
        let s = mod(t, flight)
        line 0, 0, 11, 0 green
        curve vx*k, vy*k - 4.9*k^2 for k from 0 to flight quiet
        circle vx*s, vy*s - 4.9*s^2, 0.25 red
        readout "Distance" vx*flight "m"
        """,
    ),
    Example(
        Form.Moving, "Show a rocket taking off", "space launch fly up flame ship smoke plane move sky",
        """
        say The rocket pushes hot gas down, and that pushes the rocket up.
        title A rocket taking off
        view -8 to 8, 0 to 16
        let h = 1 + mod(t^2, 14)
        line -8, 0, 8, 0 green
        box 0, h + 1.5, 1.4, 3 grey
        polygon -0.7, h + 3, 0.7, h + 3, 0, h + 4.5 red
        polygon -0.5, h, 0.5, h, 0, h - 1.5 - 0.3*sin(20*t) orange
        circle 0, h + 2, 0.3 blue
        """,
    ),
    Example(
        Form.Moving, "Show me a clock with moving hands", "time wheel turn hour minute second face spin",
        """
        say The long hand goes round twelve times while the short hand goes round once.
        title A clock
        ring 0, 0, 5
        repeat i from 1 to 12: circle 4.4*sin(i*pi/6), 4.4*cos(i*pi/6), 0.15
        line 0, 0, 4*sin(t), 4*cos(t) blue
        line 0, 0, 2.5*sin(t/12), 2.5*cos(t/12) red
        circle 0, 0, 0.2
        """,
    ),
    Example(
        Form.Moving, "Simulate rain falling", "snow weather cloud drop storm many particles",
        """
        say Each drop falls at the same speed, but they all start at different heights.
        title Rain
        view -8 to 8, 0 to 12
        box 0, 11, 9, 1.5 grey
        repeat i from 1 to 40: line 16*random(i) - 8, 10 - mod(6*t + 10*random(i + 50), 10), 16*random(i) - 8, 9.5 - mod(6*t + 10*random(i + 50), 10) blue
        line -8, 0, 8, 0 green
        """,
    ),
    Example(
        Form.Moving, Form.Shape, "Draw an atom of helium", "nucleus electron proton neutron chemistry physics molecule",
        """
        say Two electrons go round a nucleus of two protons and two neutrons.
        title A helium atom
        ring 0, 0, 5 quiet
        circle -0.4, 0.4, 0.5 red "Proton"
        circle 0.4, -0.4, 0.5 red
        circle 0.4, 0.4, 0.5 grey "Neutron"
        circle -0.4, -0.4, 0.5 grey
        circle 5*cos(2*t), 5*sin(2*t), 0.3 blue "Electron"
        circle -5*cos(2*t), -5*sin(2*t), 0.3 blue
        """,
    ),
    Example(
        Form.Shape, "Draw a house with a red roof", "building home door window castle tower barn",
        """
        say Here’s a house with a red roof and two windows.
        title A house
        line -7, 0, 7, 0 green
        box 0, 2, 6, 4 yellow
        polygon -3.6, 4, 3.6, 4, 0, 7 red
        box 0, 1, 1.2, 2 brown
        box -2, 2.6, 1, 1 blue
        box 2, 2.6, 1, 1 blue
        """,
    ),
    Example(
        Form.Shape, "Draw a smiley face", "head eyes mouth smile person emoji sad happy cat animal",
        """
        say Here’s a happy face.
        title A smiley face
        circle 0, 0, 5 yellow
        circle -1.8, 1.5, 0.5 black
        circle 1.8, 1.5, 0.5 black
        curve 3*cos(s), 3*sin(s) for s from pi + 0.4 to 2*pi - 0.4 black
        """,
    ),
    Example(
        Form.Shape, "Draw a flower", "plant petal garden tree nature leaf rose pattern",
        """
        say Here’s a pink flower with eight petals.
        title A flower
        line 0, 0, 0, -8 green
        repeat i from 1 to 8: circle 2.2*cos(i*pi/4), 2.2*sin(i*pi/4), 1.1 pink
        circle 0, 0, 1.5 yellow
        """,
    ),
    Example(
        Form.Shape, Form.Curve, "Draw a spiral", "pattern shell galaxy curl swirl art parametric",
        """
        say The spiral moves out by the same amount on every turn.
        title A spiral
        curve 0.3*s*cos(s), 0.3*s*sin(s) for s from 0 to 25 purple
        """,
    ),
    Example(
        Form.Moving, Form.Shape, "Draw a beating heart", "love pulse blood",
        """
        say Here’s a heart, beating about once a second.
        title A beating heart
        let b = 0.3 + 0.02*sin(6*t)
        curve b*16*sin(s)^3, b*(13*cos(s) - 5*cos(2*s) - 2*cos(3*s) - cos(4*s)) for s from 0 to 2*pi red
        """,
    ),
    Example(
        Form.Sliding, Form.Shape, "Show me how the area of a circle depends on its radius", "size measure formula geometry square rectangle volume",
        """
        say Double the radius, and the area is four times as big.
        title The area of a circle
        slider r 1 to 5 start 3 "Radius" "cm"
        circle 0, 0, r teal
        line 0, 0, r, 0 white
        text r/2, 0.4 "r" white
        readout "Area" pi*r^2 "cm²"
        """,
    ),
    Example(
        Form.Sliding, Form.Shape, "Show me Pythagoras’ theorem", "triangle side right angle geometry length hypotenuse",
        """
        say The square of the longest side equals the squares of the other two added together.
        title Pythagoras’ theorem
        slider a 1 to 6 start 4 "a"
        slider b 1 to 6 start 3 "b"
        polygon 0, 0, a, 0, 0, b blue
        text a/2, -0.5 "a"
        text -0.5, b/2 "b"
        text a/2 + 0.5, b/2 + 0.5 "c"
        readout "c" sqrt(a^2 + b^2)
        """,
    ),
    Example(
        Form.Shape, "Show me the forces on a book on a table", "arrow vector push pull weight gravity physics sum",
        """
        say The table pushes up exactly as hard as gravity pulls down, so the book stays still.
        title Forces on a book
        box 0, -0.5, 10, 1 brown "Table"
        box 0, 0.5, 4, 1 blue
        arrow 0, 1, 0, 5 green "Push from the table"
        arrow 0, 0.5, 0, -4 red "Gravity"
        """,
    ),
    Example(
        Form.Shape, "Draw a Venn diagram of birds and swimmers", "overlap both sets set common circles",
        """
        say Penguins and ducks are birds that can swim, so they belong in the middle.
        title Birds and swimmers
        ring -2, 0, 4 blue
        ring 2, 0, 4 orange
        text -2, 4.6 "Birds" blue
        text 2, 4.6 "Swimmers" orange
        text -4, 0 "Robin"
        text 0, 0.6 "Penguin"
        text 0, -0.6 "Duck"
        text 4, 0 "Shark"
        """,
    ),
    Example(
        Form.Curve, Form.Sliding, "Show me the slope of x squared at a point I can move", "derivative tangent gradient calculus differentiation steep",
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
        Form.Curve, Form.Sliding, "Show me the area under a curve", "integral integration calculus sum shade",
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
        Form.Chance, Form.Curve, "Show me what the mean and standard deviation do to a bell curve", "normal distribution gaussian statistics spread average variance",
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
        Form.Chance, Form.Bars, "What are the chances of each number of heads in four coin tosses", "binomial flip luck fair",
        """
        say Two heads is the most likely result with a fair coin.
        title Heads in four tosses
        slider p 0 to 1 start 0.5 "Chance of heads"
        bars "0" (1 - p)^4, "1" 4*p*(1 - p)^3, "2" 6*p^2*(1 - p)^2, "3" 4*p^3*(1 - p), "4" p^4
        """,
    ),
    Example(
        Form.Chance, Form.Moving, "Show me lots of random points landing in a square and a circle", "monte carlo pi dart scatter dots simulation many estimate",
        """
        say About 79 in every 100 points land inside the circle, which gives a way to work out pi.
        title Random points
        ring 0, 0, 5 orange
        repeat i from 1 to 150: circle 10*random(i) - 5, 10*random(i + 200) - 5, if(i < 10*t, 0.1, 0) blue
        """,
    ),
    Example(
        Form.Curve, Form.Sliding, "How fast does a population of rabbits grow", "exponential growth decay money interest doubling half life rate virus",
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
        Form.Curve, "Explain supply and demand with a graph", "price economics market cross two lines equilibrium cost sell buy",
        """
        say The price settles where the two lines cross, when people want to buy exactly as much as is for sale.
        title Supply and demand
        plot 10 - x from 0 to 10 blue "Demand"
        plot x from 0 to 10 orange "Supply"
        circle 5, 5, 0.25 red "Price"
        axes "quantity" "price"
        """,
    ),
    Example(
        Form.Bars, "Chart the tallest mountains", "biggest largest highest longest countries rivers buildings animals fastest world top",
        """
        say Everest is the tallest, about 240 metres ahead of K2.
        title The tallest mountains
        bars "Everest" 8849, "K2" 8611, "Kangchenjunga" 8586, "Lhotse" 8516, "Makalu" 8485 "m"
        """,
    ),
    Example(
        Form.Trend, "Show me how the world’s population has grown", "people since over time years history change rise",
        """
        say The world has gone from about 2.5 billion people in 1950 to 8 billion in 2022.
        title World population
        trend "1950" 2.5, "1970" 3.7, "1990" 5.3, "2010" 7, "2022" 8 "billion"
        """,
    ),
    Example(
        Form.Share, "Make a pie chart of what air is made of", "gas nitrogen oxygen share percentage budget time day spend",
        """
        say Air is mostly nitrogen. Only about a fifth of it is oxygen.
        title What air is made of
        pie "Nitrogen" 78, "Oxygen" 21, "Other gases" 1 "%"
        """,
    ),
    Example(
        Form.Dates, "Give me a timeline of the race to the Moon", "space history years events war reign century",
        """
        say It took twelve years to get from the first satellite to people on the Moon.
        title The race to the Moon
        timeline 1957 "Sputnik goes into orbit", 1961 "Gagarin goes round the Earth", 1965 "The first spacewalk", 1969 "People land on the Moon"
        """,
    ),
    Example(
        Form.Steps, "Draw a flowchart for making tea", "process how recipe order cook instructions method",
        """
        say Good tea needs boiling water and four minutes of patience.
        title Making tea
        steps "Boil the water" -> "Warm the pot" -> "Add the tea" -> "Wait four minutes" -> "Pour"
        """,
    ),
    Example(
        Form.Ring, "Show me the water cycle", "rain sea cloud river weather nature evaporation",
        """
        say The same water goes round and round between the sea, the sky and the land.
        title The water cycle
        cycle "Sea" -> "Vapour rises" -> "Clouds" -> "Rain" -> "Rivers"
        """,
    ),
    Example(
        Form.Links, "Draw a food web for a pond", "eat animal chain energy nature system explain diagram connected parts",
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
        Form.Links, "Draw a family tree with Ann and Bob as the parents of Cat and Dan", "children mother father relatives organisation company",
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
        Form.Table, "Compare cats and dogs", "table versus difference between pets pros cons better",
        """
        say Cats look after themselves more, and dogs need more of your time.
        title Cats and dogs
        compare "" "Cats" "Dogs"
        row "Exercise" "A little play" "A walk every day"
        row "Left alone" "Usually fine" "Not for long"
        row "Training" "Hard" "Easy"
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
        title The Earth, Mars and the Sun
        circle 0, 0, 1.5 orange "Sun"
        circle 6*cos(t), 6*sin(t), 0.5 blue "Earth"
        circle 9*cos(0.53*t), 9*sin(0.53*t), 0.4 red "Mars"
        """,
    ),
)
