package dev.jarvis.astra63.core.visual

import dev.jarvis.astra63.core.actions.isCommand
import org.junit.Assert.assertEquals
import org.junit.Test

private val new = """
draw a cat
Draw me a house with a red roof, please.
draw a circle
can you draw a triangle
Could you please sketch a sailing boat?
Hey Saraswati, draw the solar system
drawer a circle
paint a sunset
plot y = x^2
plot x squared
plot why equals x squared
Plot sine x and cos x
graph y equals two x plus one
graph the function x cubed
chart Monday 3, Tuesday 5, Wednesday 4
chart the five biggest countries
visualise a black hole
visualize sign x
Visualise photosynthesis for me
visual eyes the water cycle
can you visualise how a pendulum moves
illustrate how a rainbow forms
animate a bouncing ball
simulate a pendulum
simulate two planets going round a star
diagram the parts of a cell
make a bar chart of rent 700, food 200
make me a pie chart of my spending: rent 700, food 200
give me a timeline of the Second World War
a timeline of the French Revolution
timeline of the Roman Empire
create a diagram of the heart
I want a graph of x squared
I'd like to see a graph of sin x
i want to see how a spring moves
can I see a picture of an atom
show me a picture of a cat
show me a graph of world population
show me a diagram of the water cycle
show me how a pendulum moves
show me how the Moon goes round the Earth
show me how sound travels
show me the solar system
show me the phases of the moon
show me the life cycle of a frog
show me photosynthesis
show me sine x
show me a square inside a circle
show me what a hydrogen atom looks like
show me the difference between the mean and the median
show me the population of the UK since 1900
let me see a sine wave
what does a black hole look like
What does the graph of sin x look like?
what does x cubed look like
what would a square wave look like
what's the graph of x squared
what is the graph of one over x
explain gravity with a picture
explain how a bill becomes law with a diagram
explain supply and demand using a graph
compare tea and coffee in a table
make a table comparing cats and dogs
show the planets by size as a bar chart
a flowchart for making tea
make a flow chart of how to make tea
a mind map of the causes of the First World War
draw a family tree with Ann and Bob as parents of Cat
y = 2x + 1
y equals x squared minus three
graft x squared
show me how to draw a cat
so, um, draw a tree
okay now draw a spiral
let's draw a robot
please could you make an animation of a car driving past
could you make a simulation of rain
I need a histogram of the marks 3, 5, 8
number line from 0 to 10
show me a Venn diagram of cats and dogs
show me interference between two waves
show me a triangle with sides 3, 4 and 5
plot 2x plus 3 from minus 5 to 5
""".trimIndent().lines()

private val fromChat = """
draw that
draw it for me
visualise that
can you visualise it?
show me that as a graph
turn that into a diagram
turn that into a pie chart
chart those numbers
make a picture of that
""".trimIndent().lines()

private val ordinary = """
show me the way to work
draw a conclusion
draw some conclusions from that
what's the graph of my week's worst problem
show me my alarms
show me my memories
show me how to tie a tie
show me the news
show me the weather
show me a recipe for pancakes
show me a joke
show me photos of cats
show me some love
show me where Paris is
show me Leeds on a map
show me the answer
show me the population of France
show me directions to the station
show me what you can do
show me who won
show me restaurants near me
what's the plot of Dracula
summarise the plot of Frankenstein
what does he look like
what does my week look like
what does the weather look like tomorrow
what does a good CV look like
what does success look like
how do I draw a cat
how do you plot a graph in Excel
how to draw
who drew the Mona Lisa
when is the draw for the World Cup
the match ended in a draw
draw the curtains
draw a line under it
draw attention to the last paragraph
draw up a contract
draw on your experience
can you draw
plot twist
plot to take over the world
plot a murder mystery
graph theory is hard
what is graph theory
what is a pie chart
what's a histogram
is a pie chart better than a bar chart
chart a course for success
who is top of the charts
simulate a job interview with me
simulate a conversation with Socrates
picture this
imagine a beach
take a picture
I took a picture of the graph
remember that I like bar charts
remind me to draw a picture for Mum
don't draw anything
write a story about a boy who draws dragons
tell me a story about a painter
explain photosynthesis
how does a pendulum work
how tall is Everest
what is the derivative of x squared
solve x squared minus 3x = 0
why is the sky blue
what's the big picture
what do you see in the picture
draw a card
draw my bath
who paints the best sunsets
paint my bedroom
make me a sandwich
make a list of films
make a note about the graph
send a picture to Mum
open maps
should I use a graph or a table
y are you so slow
why is that
I drew a cat today
my chart shows a problem
translate diagram into French
define graph
""".trimIndent().lines()

private const val PENDULUM = "say A pendulum swings back and forth.\ntitle A pendulum\nslider length 0.5 to 3 start 1 \"Length\" \"m\"\n" +
    "line 0, 3, length*sin(0.5*cos(t)), 3 - length*cos(0.5*cos(t))\ncircle length*sin(0.5*cos(t)), 3 - length*cos(0.5*cos(t)), 0.3 red \"Weight\""

private val change = """
make it faster
Make it red.
make the line thicker
make the weight blue
make it bigger please
can you make it slower
could you make the weight twice as big
add a slider for the length
add a title
add Sunday, 7
add another ball
add cos x
add labels
also add a moon
and add a second one
in blue
in blue please
blue
now in green
zoom in
zoom out a bit
zoom in on the top
now with cos
with cos instead
with bigger labels
without the labels
remove the slider
take away the grid
get rid of the title
change the colour to purple
change Monday to 5
change it to a pie chart
swap tea for hot chocolate
as a pie chart
now as a line graph
show it as a bar chart
show it from 0 to 10
from 0 to 10
from minus 5 to 5
faster
a bit faster
much slower
twice as fast
too fast
it's too fast
bigger
rotate it
flip it upside down
turn it into a pie chart
turn it blue
the weight should be yellow
what if the length doubled?
what about in red
how about a pie chart
draw a tree next to it
plot cos x as well
plot cos x on the same graph
draw it bigger
draw it again with a longer string
label the axes
call it My pendulum
double the length
move the weight to the left
slow it down
speed it up
use a dashed line
fewer dots
more bars
it should go the other way
start again
try again
undo that
no, make it green
actually make it orange
and make it bounce
sort them by size
no, faster
I want it bigger
I'd like it in blue
put a sun in the corner
give it a slider for the angle
remove the weight
let me change the length
""".trimIndent().lines()

private val newWhileShowing = """
draw a house
draw me a cat
now draw a snowman
plot x cubed
visualise a black hole
show me a timeline of the Tudors
show me the water cycle
chart Monday 3, Tuesday 5
""".trimIndent().lines()

private val ordinaryWhileShowing = """
thanks
that's great
why does it move like that
what does the red line mean
how tall is Everest
what's 2 plus 2
add milk to my shopping list
add 5 and 7
tell me more
what is the capital of France
and what about Spain
make me a sandwich
turn off the torch
turn on the lights
change the subject
move on
who invented it
is that right
how fast is light
what does length mean
use simpler words
show me my alarms
good night
no thanks
it's cold today
more about pendulums
set a timer for 5 minutes
explain it
what if it rains tomorrow
clear the chat
what would you do
in 1945 what happened
""".trimIndent().lines()

class AskingTest {
    private fun check(phrases: List<String>, wish: Wish?, showing: String? = null) =
        assertEquals("", phrases.filter { pictureWish(it, showing) != wish }.joinToString("\n") { "$it  ->  ${pictureWish(it, showing)}" })

    @Test fun seesARequestForAPicture() = check(new, Wish.New)
    @Test fun seesARequestAboutTheChat() = check(fromChat, Wish.NewFromChat)
    @Test fun leavesOrdinaryRequestsAlone() = check(ordinary, null)
    @Test fun seesAChangeOnlyWhenAPictureIsShowing() {
        check(change, Wish.Change, PENDULUM)
        // Without a picture, most of these are not about one. "Draw it bigger" still is.
        assertEquals("", change.filter { pictureWish(it) == Wish.Change }.joinToString("\n"))
    }
    @Test fun aNewPictureIsNotAChange() = check(newWhileShowing, Wish.New, PENDULUM)
    @Test fun ordinaryTalkIsNotAChange() = check(ordinaryWhileShowing, null, PENDULUM)

    /** Phone commands run first, so a request for a picture must not look like one. */
    @Test fun phoneCommandsDoNotTakePictureRequests() =
        assertEquals("", (new + fromChat + change + newWhileShowing).filter(::isCommand).joinToString("\n"))
}
