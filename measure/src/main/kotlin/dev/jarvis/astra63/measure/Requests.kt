package dev.jarvis.astra63.measure

/** @property showing The picture on the screen, when the request changes it. [first] is what asked for that picture. */
internal class Request(val text: String, val showing: String? = null, val first: String = "Draw a picture")

/** For trying out the prompt and the examples. Look at these as often as you like. */
internal val practice: List<Request> = """
Draw a robot
Draw a tree with apples on it
Draw a fish
Draw the French flag
Draw a green square with a yellow circle inside it
Draw six blue circles in a ring
Draw a compass showing north, south, east and west
Show me a ferris wheel turning
Animate a fish swimming across the sea
Show me a windmill with turning sails
Simulate a swing and let me change how high it goes
Show me how a lever works
Show me the phases of the moon
Show me a square with a slider for its size
Visualise how sound travels through the air
Chart the five largest countries by area
Show me a pie chart of the world's oceans by size
Graph the temperature of an oven warming up
Show me what happens to a savings account at 5% interest
Give me a timeline of the Tudors
Give me a timeline of the history of the computer
Show me the life cycle of a butterfly
Draw a flowchart for fixing a broken lamp
Explain how a solar panel powers a house with a diagram
Show me how a virus spreads through a crowd
Compare trains and planes in a table
Show me the difference between speed and velocity
Show me what variance means
Show me how the median ignores one huge value
Show me Newton's method for finding a root
What does a water molecule look like
Show me the chances of rolling at least one six as I roll more dice
""".trim().lines().map { Request(it) } + listOf(
    Request("Make the leaves bigger", TREE, "Draw a tree"),
    Request("Add a bird in the sky", TREE, "Draw a tree"),
    Request("Make it night time", TREE, "Draw a tree"),
    Request("Add a slider for how strong the wind is", TREE, "Draw a tree"),
    Request("Add a second car going the other way", CAR, "Animate a car"),
    Request("Swap Spain for Portugal", CHART, "Chart the populations of France, Spain and Italy"),
    Request("Put the biggest first", CHART, "Chart the populations of France, Spain and Italy"),
    Request("Show what happens if I start with twice as much", GROWTH, "Show how savings grow"),
)

/** Never tune anything to these, and never add them to the examples. They say how well Jarvis really draws. */
internal val heldOut: List<Request> = """
Draw a snowman
Draw a sailing boat on the sea
Draw a traffic light
Draw the Japanese flag
Draw a red triangle inside a blue circle
Draw five green dots in a row
Draw a number line from 0 to 10 with 7 marked
Draw a chessboard
Draw a cat
Show me a lighthouse with a turning beam
Animate a car driving along a road
Show me a wheel rolling along the ground
Show me a weight bouncing up and down on a spring
Simulate a ball thrown straight up, and let me change its speed
Show me two waves adding together
Show me how an eclipse happens
Visualise how the tilt of the Earth causes the seasons
Show me a unit circle with the angle moving
Visualise the area of a rectangle when I change its width and height
Draw a right-angled triangle with sides 3, 4 and 5
Show me the vectors (3, 1) and (1, 2) and their sum
Show me the slope of x cubed with a tangent line I can move
Graph how a cup of tea cools down over time
Plot compound interest on £1000 and let me change the rate
Show me radioactive decay with a slider for the half-life
Visualise the birthday problem
Show me what a standard deviation means
Show me the difference between the mean and the median
Show me the chances of each total with two dice
Chart the five longest rivers in the world
Show me a bar chart of the average temperature in London each month
Make a pie chart of how a student might spend 24 hours
Show me how the price of a house has changed since 1980
Give me a timeline of the Second World War
Show me a timeline of Queen Victoria's life
Explain photosynthesis with a diagram
Draw a flowchart for deciding what to have for dinner
Show me the life cycle of a frog
Draw a food chain in the ocean
Show me the four strokes of a car engine
Show me how the heart pumps blood
Show me how a computer's memory, processor and disk connect
What does a carbon atom look like
Compare Android and iPhone in a table
""".trim().lines().map { Request(it) } + listOf(
    Request("Make it faster", SPRING, "Show me a ball going round"),
    Request("Add a slider for the size of the ball", SPRING, "Show me a ball going round"),
    Request("Add a second ball that goes the other way", SPRING, "Show me a ball going round"),
    Request("Make the door green", HUT, "Draw a hut"),
    Request("Add a tree next to it", HUT, "Draw a hut"),
    Request("Add the Moon and some stars", HUT, "Draw a hut"),
    Request("Swap tea for hot chocolate", DRINKS, "Compare tea and coffee"),
    Request("Add a row for the price", DRINKS, "Compare tea and coffee"),
    Request("Add a step for washing up at the end", MEAL, "Draw a flowchart for cooking pasta"),
    Request("Show it as a pie chart", MARKS, "Chart my marks"),
    Request("Add a line for the average", MARKS, "Chart my marks"),
    Request("Make the wave twice as tall and turn it purple", SINE, "Show me a wave"),
)

/** Written after the last change to the prompt and the examples, so nothing could be fitted to them. */
internal val fresh: List<Request> = """
Draw a duck on a pond
Draw an umbrella
Draw a robot holding a flower
Draw the Olympic rings
Draw a staircase
Draw three houses with a road in front of them
Show me a yo-yo going up and down
Animate a submarine moving under the waves
Show me the hand of a stopwatch going round
Show me how a see-saw balances
Visualise the area of a triangle as its height changes
Show me how changing k moves the graph of x squared plus k
Graph the height of a ball after it is thrown
Show me an exponential distribution with a slider for the rate
Show me how likely I am to win a game at least once in ten tries
Show me what a skewed distribution looks like
Chart the number of days in each month
Show me a pie chart of the food groups in a healthy diet
Show me how internet use has grown since 2000
Give me a timeline of the life of Charles Darwin
Explain how a fridge keeps food cold with a diagram
Show me how a vaccine protects you
Draw a flowchart for getting ready in the morning
Show me the stages of a star's life
Compare electric cars and petrol cars
Show me how a bank account, a card and a shop are connected
Draw a family tree of a king with two sons and a grandson
Show me the rock cycle
""".trim().lines().map { Request(it) } + listOf(
    Request("Make the ball bigger and green", SPRING, "Show me a ball going round"),
    Request("Add a square in the middle", SPRING, "Show me a ball going round"),
    Request("Give it a chimney", HUT, "Draw a hut"),
    Request("Add two windows", HUT, "Draw a hut"),
    Request("Add history, 90 and remove English", MARKS, "Chart my marks"),
    Request("Add water as a third drink", DRINKS, "Compare tea and coffee"),
    Request("Add salting the water before the pasta", MEAL, "Draw a flowchart for cooking pasta"),
    Request("Add a second wave that goes the other way", SINE, "Show me a wave"),
)

private const val TREE = """say Here’s a tree on a hill.
title A tree
line -8, 0, 8, 0 green
box 0, 2, 1, 4 brown "Trunk"
circle 0, 5.5, 2.5 green "Leaves"
circle 6, 8, 1 yellow "Sun""""

private const val CAR = """say The car drives across the page.
title A car
view -10 to 10, -2 to 8
let x = mod(3*t, 24) - 12
line -10, 0, 10, 0 grey
box x, 1.2, 4, 1.2 red "Car"
circle x - 1.2, 0.5, 0.5 black
circle x + 1.2, 0.5, 0.5 black"""

private const val CHART = """say Italy and France are close, and Spain is smaller.
title Population
bars "France" 68, "Spain" 48, "Italy" 59 "million""""

private const val GROWTH = """say Savings grow faster the longer you leave them.
title Savings
slider rate 1 to 10 start 5 "Interest" "%"
plot 100*(1 + rate/100)^x from 0 to 30 green
axes "years" "pounds""""

private const val SPRING = """say The ball goes round and round.
title A ball going round
ring 0, 0, 4 quiet
circle 4*cos(t), 4*sin(t), 0.6 red "Ball""""

private const val HUT = """say Here’s a small hut.
title A hut
line -7, 0, 7, 0 green
box 0, 1.5, 4, 3 brown
polygon -2.6, 3, 2.6, 3, 0, 5 red "Roof"
box 0, 0.9, 1, 1.8 blue "Door""""

private const val DRINKS = """say Coffee has more caffeine than tea.
title Tea and coffee
compare "" "Tea" "Coffee"
row "Caffeine" "40 mg" "95 mg"
row "Time to make" "4 minutes" "5 minutes""""

private const val MEAL = """say Salt the water, and keep an eye on the time.
title Cooking pasta
steps "Boil the water" -> "Add the pasta" -> "Wait ten minutes" -> "Drain it" -> "Eat""""

private const val MARKS = """say Maths is your best mark.
title Your marks
bars "Maths" 82, "English" 61, "Physics" 74"""

private const val SINE = """say Here’s a wave moving along.
title A wave
plot 2*sin(x - t) from 0 to 12 blue"""
