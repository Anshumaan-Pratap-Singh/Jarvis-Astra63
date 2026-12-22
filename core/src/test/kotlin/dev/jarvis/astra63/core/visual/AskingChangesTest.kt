package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val ORBIT = """say The Moon goes round the Earth.
title The Moon’s orbit
slider speed 0 to 3 start 1 "Speed"
circle 0, 0, 1.5 blue "Earth"
circle 6*cos(t*speed), 6*sin(t*speed), 0.5 grey "Moon""""

private const val SINE = "say Here’s sine x.\ntitle y = sin x\nplot sin(x) from 0 to 10 blue"
private const val WEEK = "say Tuesday was busy.\ntitle Your week\nbars \"Monday\" 3, \"Tuesday\" 5, \"Friday\" 4 \"km\""
private const val BALLS = "title Balls\nlet height = 5\ncircle 0, height*abs(sin(t)), 0.5 red \"Ball\"\ncircle 2, 3*abs(sin(2*t)), 0.5 \"Small ball\""
private const val WAR = "title The war\ntimeline 1914 \"War begins\", 1917 \"America joins\""

class AskingChangesTest {
    /** The lines that are new, without what Jarvis says about them. */
    private fun changed(request: String, source: String) =
        exactChange(request, source)?.lines()?.filter { it !in source.lines() && !it.startsWith("say ") }?.joinToString("\n")

    private fun check(source: String, vararg cases: Pair<String, String>) = assertEquals(
        "", cases.filter { changed(it.first, source) != it.second }.joinToString("\n") { "${it.first}\n${changed(it.first, source)}" },
    )

    @Test fun changesWhatIsNamed() = check(
        ORBIT,
        "make it faster" to "slider speed 0 to 3 start 1.5 \"Speed\"",
        "it's too fast" to "slider speed 0 to 3 start 0.6667 \"Speed\"",
        "make the Moon red" to "circle 6*cos(t*speed), 6*sin(t*speed), 0.5 red \"Moon\"",
        "the Earth should be green" to "circle 0, 0, 1.5 green \"Earth\"",
        "make the Earth twice as big" to "circle 0, 0, 3 blue \"Earth\"",
        "remove the slider" to "let speed = 1",
        "call it My moon" to "title My moon",
    )

    @Test fun removesWhatIsNamed() = assertEquals(ORBIT.lines().size - 1, exactChange("remove the Moon", ORBIT)!!.lines().size)

    @Test fun changesCurves() = check(
        SINE,
        "in red please" to "plot sin(x) from 0 to 10 red",
        "from minus pi to pi" to "plot sin(x) from -pi to pi blue",
        "zoom in" to "plot sin(x) from 2.5 to 7.5 blue",
        "now with cos" to "title y = cos x\nplot cos(x) from 0 to 10 blue",
        "now x squared" to "title y = x²\nplot x^2 from 0 to 10 blue",
        "add cos x" to "plot sin(x) from 0 to 10 blue \"sin x\"\nplot cos(x) from 0 to 10 orange \"cos x\"",
        "plot cos x as well" to "plot sin(x) from 0 to 10 blue \"sin x\"\nplot cos(x) from 0 to 10 orange \"cos x\"",
    )

    @Test fun changesCharts() = check(
        WEEK,
        "add Sunday, 7" to "bars \"Monday\" 3, \"Tuesday\" 5, \"Friday\" 4, \"Sunday\" 7 \"km\"",
        "add Saturday six and Sunday seven" to "bars \"Monday\" 3, \"Tuesday\" 5, \"Friday\" 4, \"Saturday\" 6, \"Sunday\" 7 \"km\"",
        "change Monday to 5" to "bars \"Monday\" 5, \"Tuesday\" 5, \"Friday\" 4 \"km\"",
        "Monday is 6 now" to "bars \"Monday\" 6, \"Tuesday\" 5, \"Friday\" 4 \"km\"",
        "remove Tuesday" to "bars \"Monday\" 3, \"Friday\" 4 \"km\"",
        "show it as a pie chart" to "pie \"Monday\" 3, \"Tuesday\" 5, \"Friday\" 4 \"km\"",
        "make it a line graph" to "trend \"Monday\" 3, \"Tuesday\" 5, \"Friday\" 4 \"km\"",
    )

    @Test fun changesMovement() = check(
        BALLS,
        "twice as fast" to "circle 0, height*abs(sin((2*t))), 0.5 red \"Ball\"\ncircle 2, 3*abs(sin(4*t)), 0.5 \"Small ball\"",
        "make the small ball slower" to "circle 2, 3*abs(sin(1.3333*t)), 0.5 \"Small ball\"",
        "add a slider for the height" to "slider height 1.25 to 15 start 5 \"Height\"",
        "add a slider for the speed" to "slider speed 0 to 3 start 1 \"Speed\" \"×\"\ncircle 0, height*abs(sin((t*speed))), 0.5 red \"Ball\"\ncircle 2, 3*abs(sin(2*(t*speed))), 0.5 \"Small ball\"",
    )

    @Test fun addsDatesInOrder() = check(
        WAR,
        "add the end of the war in 1918" to "timeline 1914 \"War begins\", 1917 \"America joins\", 1918 \"The end of the war\"",
        "add 1915 Gallipoli" to "timeline 1914 \"War begins\", 1915 \"Gallipoli\", 1917 \"America joins\"",
    )

    @Test fun leavesTheRestToTheModel() {
        for ((request, source) in listOf(
            "add Mars" to ORBIT, "make it look nicer" to ORBIT, "in blue" to ORBIT, "add a comet" to ORBIT, "zoom in" to ORBIT, "remove the Sun" to ORBIT,
            "add a slider for the amplitude" to SINE, "add the average" to WEEK, "make it faster" to WEEK, "add a cat" to WAR, "make it a pie chart" to SINE,
        )) assertNull("$request: ${exactChange(request, source)}", exactChange(request, source))
    }

    @Test fun recognisesAnUnchangedPicture() {
        assertEquals(true, drawsTheSame(ORBIT, ORBIT.replace("goes round", "travels round").replace("0, 0, 1.5", "0,0, 1.5")))
        assertEquals(false, drawsTheSame(ORBIT, ORBIT.replace("blue", "green")))
    }
}
