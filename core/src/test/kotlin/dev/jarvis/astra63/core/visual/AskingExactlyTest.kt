package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingExactlyTest {
    private fun drawn(request: String) = exactPicture(request)?.lines()?.filter { !it.startsWith("say ") && !it.startsWith("title ") }
    private fun say(request: String) = exactPicture(request)?.lines()?.first()?.removePrefix("say ")

    private fun check(vararg cases: Pair<String, String?>) = assertEquals(
        "", cases.filter { (request, line) -> drawn(request)?.joinToString("\n") != line }.joinToString("\n") { "${it.first}\n   ${drawn(it.first)}" },
    )

    @Test fun readsTypedAndSpokenFormulas() = check(
        "plot x^2 - 3x" to "plot x^2 - 3*x from -2 to 5 blue",
        "Plot x squared minus three x." to "plot x^2 - 3*x from -2 to 5 blue",
        "plot why equals x squared" to "plot x^2 from -5 to 5 blue",
        "plot x² − 4" to "plot x^2 - 4 from -4 to 4 blue",
        "plot x square plus ex" to "plot x^2 + x from -2 to 1 blue",
        "visualize sign x" to "plot sin(x) from -2*pi to 2*pi blue",
        "plot two sine of x" to "plot 2*sin(x) from -2*pi to 2*pi blue",
        "plot 3 sin 2x" to "plot 3*sin(2*x) from -2*pi to 2*pi blue",
        "plot sin(x)/x" to "plot sin(x)/x from -2*pi to 2*pi blue",
        "plot sinx + cosx" to "plot sin(x) + cos(x) from -2*pi to 2*pi blue",
        "plot sine squared x" to "plot sin(x)^2 from -2*pi to 2*pi blue",
        "plot e to the minus x squared" to "plot e^(-x^2) from -3 to 3 blue",
        "plot e^(-x^2)" to "plot e^(-x^2) from -3 to 3 blue",
        "plot e^2x" to "plot e^(2*x) from -3 to 3 blue",
        "plot one over x" to "plot 1/x from -5 to 5 blue",
        "plot x minus one all over x" to "plot (x - 1)/x from -5 to 5 blue",
        "plot the square root of x" to "plot sqrt(x) from 0 to 10 blue",
        "plot the natural log of x" to "plot ln(x) from 0 to 10 blue",
        "plot |x - 2| + 1" to "plot abs(x - 2) + 1 from -1 to 3 blue",
        "plot x to the fourth" to "plot x^4 from -5 to 5 blue",
        "plot minus x squared plus two point five" to "plot -x^2 + 2.5 from -4 to 4 blue",
        "graph x squared minus one hundred" to "plot x^2 - 100 from -20 to 20 blue",
        "draw a parabola" to "plot x^2 from -5 to 5 blue",
        "y = 2x + 1" to "plot 2*x + 1 from -5 to 5 blue",
        "what does the graph of sin x look like?" to "plot sin(x) from -2*pi to 2*pi blue",
        "what's the graph of x squared" to "plot x^2 from -5 to 5 blue",
    )

    @Test fun readsInverseAndHyperbolicFunctionsHoweverTheyAreHeard() {
        for (request in listOf(
            "Could you plot arc sign of X?", "plot arcsine x", "plot arcsin(x)", "plot arc sine of x", "draw the inverse sine of x", "plot sin^-1(x)", "plot sin⁻¹ x", "graph arc sin x",
            "plot sine inverse x", "plot the graph of arcsine x again", "Draw the arc sign of x again and remember when I ask for something like this, never explain it only explain it if I specifically ask you to.",
            "plot arcsine of x, don't explain it", "Plot arcsine of x. Never explain it.",
        )) assertEquals(request, listOf("plot asin(x) from -1 to 1 blue"), drawn(request))
        check(
            "plot arc cosine x" to "plot acos(x) from -1 to 1 blue",
            "plot arctan of x" to "plot atan(x) from -5 to 5 blue",
            "plot arc tan 2x" to "plot atan(2*x) from -5 to 5 blue",
            "plot sec x" to "plot sec(x) from -2*pi to 2*pi blue",
            "plot cotangent of x" to "plot cot(x) from -2*pi to 2*pi blue",
            "plot sinh x" to "plot sinh(x) from -3 to 3 blue",
            "plot hyperbolic sine of x" to "plot sinh(x) from -3 to 3 blue",
            "plot inverse hyperbolic tan x" to "plot atanh(x) from -1 to 1 blue",
            "plot sign of x" to "plot sin(x) from -2*pi to 2*pi blue",
            "plot one over sine x" to "plot 1/sin(x) from -2*pi to 2*pi blue",
        )
        assertEquals("Here’s arcsine x. It crosses zero at 0.", say("plot arc sign x"))
        assertTrue("title y = arcsin x" in exactPicture("plot arcsine x")!!)
    }

    @Test fun readsRangesColoursAndSeveralCurves() = check(
        "plot x^3 - 3x + 1 in red" to "plot x^3 - 3*x + 1 from -4 to 4 red",
        "plot sin x from minus pi to pi in green" to "plot sin(x) from -pi to pi green",
        "plot x squared between minus 3 and 3" to "plot x^2 from -3 to 3 blue",
        "plot x squared for x from zero to ten" to "plot x^2 from 0 to 10 blue",
        "plot x^2 for -3 < x < 3" to "plot x^2 from -3 to 3 blue",
        "graph sin x and cos x from 0 to 2 pi" to "plot sin(x) from 0 to 2*pi blue \"sin x\"\nplot cos(x) from 0 to 2*pi orange \"cos x\"",
        "plot sine x in red and cosine x in blue" to "plot sin(x) from -2*pi to 2*pi red \"sin x\"\nplot cos(x) from -2*pi to 2*pi blue \"cos x\"",
    )

    @Test fun lettersBecomeSliders() {
        check("plot a sin(bx)" to "slider a -5 to 5 start 1 \"a\"\nslider b -5 to 5 start 1 \"b\"\nplot a*sin(b*x) from -2*pi to 2*pi blue")
        assertEquals("Here’s m x plus c. Slide m and c to change it.", say("plot y = mx + c"))
    }

    @Test fun saysWhereTheCurveCrossesAndTurns() {
        assertEquals("Here’s x squared minus 3 x. It crosses zero at 0 and 3 and turns at 1.5.", say("plot x^2 - 3x"))
        assertEquals("Here’s x squared. It turns at 0.", say("plot x^2"))
        assertEquals("Here’s x cubed minus 3 x plus 1. It crosses zero at about minus 1.88, about 0.35 and about 1.53 and turns at minus 1 and 1.", say("plot x^3 - 3x + 1"))
        assertEquals("Here’s 1 over x.", say("plot 1/x"))
    }

    @Test fun readsNumbersAndLabels() = check(
        "chart Monday 3, Tuesday 5, Wednesday 4" to "bars \"Monday\" 3, \"Tuesday\" 5, \"Wednesday\" 4",
        "chart monday three tuesday five wednesday four" to "bars \"Monday\" 3, \"Tuesday\" 5, \"Wednesday\" 4",
        "bar chart with 3 on Monday, 5 on Tuesday" to "bars \"Monday\" 3, \"Tuesday\" 5",
        "pie chart of rent 700, food 200" to "pie \"Rent\" 700, \"Food\" 200",
        "Make me a pie chart of my spending: rent £700, food £200 and fun £100" to "pie \"Rent\" 700, \"Food\" 200, \"Fun\" 100 \"£\"",
        "chart sales: January 1,200, February 1,500" to "bars \"January\" 1200, \"February\" 1500",
        "line graph of 2019 3, 2020 5, 2021 9" to "trend \"2019\" 3, \"2020\" 5, \"2021\" 9",
        "line graph of 3, 5, 8, 2" to "trend \"1\" 3, \"2\" 5, \"3\" 8, \"4\" 2",
        "bar chart of tea 40%, coffee 60%" to "bars \"Tea\" 40, \"Coffee\" 60 \"%\"",
        "plot (1,2), (2,3.5) and (4, 1)" to "points 1 2, 2 3.5, 4 1",
        "timeline: 1914 war begins, 1918 armistice" to "timeline 1914 \"War begins\", 1918 \"Armistice\"",
        "draw a diagram rain -> river -> sea -> rain" to "cycle \"Rain\" -> \"River\" -> \"Sea\"",
        "draw idea -> plan -> launch" to "steps \"Idea\" -> \"Plan\" -> \"Launch\"",
    )

    @Test fun readsSimpleShapesAndThings() = check(
        "draw a cat" to "cat 0, 0, 6\nline -6, 0, 6, 0 green thick",
        "draw me a red car" to "car 0, 0, 6 red\nline -6, 0, 6, 0 green thick",
        "draw a star" to "star 0, 0, 3",
        "draw a square with a star inside it" to "box 0, 0, 9, 9 blue\nstar 0, 0, 2.2 yellow\nflat",
        "draw a bird above a tree" to "tree 0, 0, 4\nbird 0, 4.5, 4",
        "draw two hearts and a blue star" to "heart -4.4, 0, 1.2\nheart 0, 0, 1.2\nstar 4.4, 0, 1.2 blue",
        "draw four circles in a ring" to "circle 0, 5, 1.1\ncircle 5, 0, 1.1\ncircle 0, -5, 1.1\ncircle -5, 0, 1.1\nflat",
    )

    @Test fun readsDistributions() {
        assertTrue("plot normal(x, mean, sd) from -7 to 17 blue" in drawn("plot a normal distribution with mean 5 and standard deviation 2")!!)
        assertTrue(drawn("plot the binomial distribution with n = 4 and p = 0.3")!!.last().endsWith("\"4\" choose(4, 4)*p^4*(1 - p)^0"))
        assertTrue(drawn("show me the poisson distribution")!!.first().startsWith("slider m 0.1 to 10 start 3"))
    }

    @Test fun leavesTheRestToTheModel() {
        for (request in listOf(
            "draw a dragon", "draw a cat on a mat", "draw a cup of tea", "draw a circle in the sand", "draw x", "plot the population of France", "chart the five longest rivers", "graph my mood",
            "plot x = 3", "plot the path of a ball", "chart rent and food", "timeline of the Tudors", "plot x^2 and the weather", "plot sin x from 5 to 1",
            "draw a house from 3 boxes", "show me the normal distribution of heights in Britain", "plot 2 3", "plot xy",
        )) assertNull(request, exactPicture(request))
    }

    @Test fun writesFormulasThreeWays() {
        val maths = Maths.read("(x + 1)^2/3 - 2 sin(3x)")!!
        assertEquals("(x + 1)^2/3 - 2*sin(3*x)", maths.formula())
        assertEquals("(x + 1)²/3 − 2 sin 3x", maths.printed())
        assertEquals("x plus 1 squared over 3 minus 2 sine 3 x", maths.said())
        assertEquals("−x/2", Maths.read("-x/2")!!.printed())
    }
}
