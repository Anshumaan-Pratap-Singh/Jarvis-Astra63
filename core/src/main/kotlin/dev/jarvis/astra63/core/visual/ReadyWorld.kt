package dev.jarvis.astra63.core.visual

// Ready-made pictures for geometry, algebra, computing and everyday things. Library.kt says how they are written.

internal const val READY_WORLD = """
# unit circle | sine and cosine on the unit circle : trigonometry angle radians cos sin
say On a circle of radius 1, the cosine is how far along the point is, and the sine is how far up.
title The unit circle
slider u 0 to 360 start 50 "Angle" "°"
ring 0, 0, 1
line -1.3, 0, 1.3, 0 quiet
line 0, -1.3, 0, 1.3 quiet
line 0, 0, cos(u*deg), sin(u*deg) thick
line 0, 0, cos(u*deg), 0 blue thick "cos"
line cos(u*deg), 0, cos(u*deg), sin(u*deg) red thick "sin"
circle cos(u*deg), sin(u*deg), 0.05
readout "cos" cos(u*deg)
readout "sin" sin(u*deg)
flat

# angles in a triangle | sum of the angles in a triangle : 180 degrees parallel line
say Slide the top corner. The three angles always add up to 180 degrees.
title The angles of a triangle
slider p -3 to 7 start 1 "Top corner"
let a = atan2(4, p)/deg
let b = atan2(4, 5 - p)/deg
polygon 0, 0, 5, 0, p, 4 blue faint
text 0.9, 0.35 "{round(a)}°"
text 4.1, 0.35 "{round(b)}°"
text p, 3.1 "{180 - round(a) - round(b)}°"
view -3 to 8, -0.5 to 4.5
flat

# circle theorems | angle at the centre | inscribed angle : twice circumference arc semicircle
say The angle at the centre is twice the angle at the edge, wherever you put the top point.
title The angle at the centre
slider u 30 to 150 start 75 "Top point" "°"
ring 0, 0, 3
let ax = 3*cos(205 deg)
let ay = 3*sin(205 deg)
let bx = 3*cos(335 deg)
let by = 3*sin(335 deg)
line ax, ay, 0, 0, bx, by blue thick "130°"
line ax, ay, 3*cos(u*deg), 3*sin(u*deg), bx, by orange thick "65°"
circle 3*cos(u*deg), 3*sin(u*deg), 0.12 red
flat

# conic sections | conics | slicing a cone : circle ellipse parabola hyperbola plane
say Tilt a cut through a cone, and you get a circle, an ellipse, a parabola or a hyperbola.
title Conic sections
slider k 0 to 1.6 start 0.4 "Tilt of the cut"
surface sqrt(x^2 + y^2) from -3 to 3 faint blue
surface 1.8 + k*x from -3 to 3 orange faint
readout "Tilt: under 1 an ellipse, over 1 a hyperbola" k

# volume of a sphere | sphere in a cylinder | archimedes sphere and cylinder : two thirds cone volume radius
say A sphere fills exactly two thirds of the cylinder that it just fits into.
title A sphere in a cylinder
space tilt 14
cylinder 0, 0, -2, 2, 4 blue faint
ball 0, 0, 0, 1.95 orange
readout "Share filled" 200/3 "%"

# platonic solids | regular solids : tetrahedron cube octahedron dodecahedron icosahedron
say There are exactly five solids whose faces are all the same regular shape and meet the same way.
title The five Platonic solids
compare "Solid" "Faces" "Corners" "Edges"
row "Tetrahedron" "4 triangles" "4" "6"
row "Cube" "6 squares" "8" "12"
row "Octahedron" "8 triangles" "6" "12"
row "Dodecahedron" "12 pentagons" "20" "30"
row "Icosahedron" "20 triangles" "12" "30"

# mobius strip | möbius strip | moebius strip | mobius band : one side twist topology
say Give a strip half a twist and join its ends. Now it has only one side and one edge.
title A Möbius strip
space spin tilt 30
repeat k from -5 to 5: curve (3 + k*0.2*cos(s/2))*cos(s), (3 + k*0.2*cos(s/2))*sin(s), k*0.2*sin(s/2) for s from 0 to 2*pi blue
repeat k from 0 to 47: line (3 + cos(k*pi/48))*cos(k*pi/24), (3 + cos(k*pi/48))*sin(k*pi/24), sin(k*pi/48), (3 - cos(k*pi/48))*cos(k*pi/24), (3 - cos(k*pi/48))*sin(k*pi/24), -sin(k*pi/48) orange

# vector addition | adding vectors : arrows tip to tail sum parallelogram
say Put the second arrow at the tip of the first. The sum goes from the start to the end.
title Adding vectors
slider x -4 to 4 start 1 "b, across"
slider y -4 to 4 start 3 "b, up"
arrow 0, 0, 3, 1 blue thick "a"
arrow 3, 1, 3 + x, 1 + y orange thick "b"
arrow 0, 0, 3 + x, 1 + y red thick "a + b"
view -2 to 8, -4 to 6
flat

# dot product | scalar product : vectors angle projection perpendicular
say The dot product is the length of one arrow times the shadow of the other on it. At 90 degrees it is 0.
title The dot product
slider u 0 to 180 start 50 "Angle" "°"
arrow 0, 0, 4, 0 blue thick "a"
arrow 0, 0, 3*cos(u*deg), 3*sin(u*deg) orange thick "b"
line 3*cos(u*deg), 3*sin(u*deg), 3*cos(u*deg), 0 quiet dashed
line 0, -0.15, 3*cos(u*deg), -0.15 red thick "shadow"
view -4 to 5, -1 to 4
readout "a · b" 12*cos(u*deg)
flat

# linear transformation | matrix transformation | how a matrix moves space | eigenvectors | determinant : matrix grid stretch shear
say A matrix moves the whole grid, and its columns say where the two arrows go. The area grows by the determinant.
title What a matrix does
slider a -2 to 2 start 1 "a, top left"
slider b -2 to 2 start 0.5 "b, top right"
slider c -2 to 2 start 0 "c, bottom left"
slider d -2 to 2 start 1 "d, bottom right"
repeat k from -4 to 4: line -4*a + k*b, -4*c + k*d, 4*a + k*b, 4*c + k*d blue thin
repeat k from -4 to 4: line k*a - 4*b, k*c - 4*d, k*a + 4*b, k*c + 4*d blue thin
polygon 0, 0, a, c, a + b, c + d, b, d yellow faint
arrow 0, 0, a, c red thick
arrow 0, 0, b, d green thick
view -4 to 4, -4 to 4
readout "Determinant" a*d - b*c
flat

# simultaneous equations | solving simultaneous equations : lines cross intersection linear two unknowns
say Each equation is a line, and the solution is the point where they cross.
title Two equations at once
slider c 1 to 8 start 5 "c in x + y = c"
plot c - x from -2 to 8 blue "x + y = c"
plot 2*x - 1 from -2 to 5 orange "y = 2x − 1"
circle (c + 1)/3, (2*c - 1)/3 red
readout "x" (c + 1)/3
readout "y" (2*c - 1)/3

# completing the square | quadratic formula | discriminant : roots parabola vertex quadratic
say The discriminant tells you how many times the parabola meets the axis.
title y = x² + bx + c
slider b -4 to 4 start 2 "b"
slider c -4 to 6 start -1 "c"
plot x^2 + b*x + c from -6 to 6 blue
circle -b/2, c - b^2/4 red "lowest point"
view -6 to 6, -8 to 10
readout "Discriminant" b^2 - 4*c

# fibonacci spiral | golden ratio | golden spiral | fibonacci sequence | fibonacci : numbers squares shell
say Each square is as wide as the two before it together. The ratio gets close to 1.618.
title The Fibonacci spiral
box 0.5, 0.5, 1, 1 yellow "1"
box -0.5, 0.5, 1, 1 yellow "1"
box 0, -1, 2, 2 orange "2"
box 2.5, -0.5, 3, 3 red "3"
box 1.5, 3.5, 5, 5 purple "5"
box -5, 2, 8, 8 blue "8"
arc 0, 0, 1, 0, pi thick
arc 1, 0, 2, pi, 1.5*pi thick
arc 1, 1, 3, 1.5*pi, 2*pi thick
arc -1, 1, 5, 0, pi/2 thick
arc -1, -2, 8, pi/2, pi thick
flat

# binary search | how binary search works : halve sorted list algorithm log
say Look in the middle and throw away the half that cannot hold it. A million items take only 20 looks.
title Binary search for 23
compare "Look" "Still possible" "Middle" "So"
row "1" "2 5 8 12 16 23 38 56 72" "16" "Go right"
row "2" "23 38 56 72" "38" "Go left"
row "3" "23" "23" "Found"

# bubble sort | sorting algorithm | how sorting works : swap list algorithm order
say Swap neighbours that are the wrong way round. After each pass, one more number at the end is in place.
title Bubble sort
compare "Pass" "The list" "In place"
row "Start" "5 1 4 2 8 3" "none"
row "1" "1 4 2 5 3 8" "8"
row "2" "1 2 4 3 5 8" "5 8"
row "3" "1 2 3 4 5 8" "4 5 8"

# big o notation | time complexity | big o : algorithm fast slow steps log linear quadratic
say What matters is how the work grows as the input grows.
title How much work it takes
plot log2(x) from 1 to 20 green "log n"
plot x from 0 to 20 blue "n"
plot x*log2(x) from 1 to 20 orange "n log n"
plot x^2 from 0 to 10 red "n²"
view 0 to 20, 0 to 90
axes "size of the input, n" "steps"

# binary tree | binary search tree | tree data structure : node root leaf left right computer
say Everything smaller goes to the left and everything larger to the right, so finding a number is quick.
title A binary search tree
link "50" -> "30" "smaller"
link "50" -> "70" "larger"
link "30" -> "20"
link "30" -> "40"
link "70" -> "60"
link "70" -> "80"

# logic gates | and or not gates : boolean computer circuit nand xor
say Every computer is built from gates like these, and NAND alone can make all the others.
title Logic gates
compare "In" "AND" "OR" "XOR" "NAND"
row "0, 0" "0" "0" "0" "1"
row "0, 1" "0" "1" "1" "1"
row "1, 0" "0" "1" "1" "1"
row "1, 1" "1" "1" "0" "0"

# binary numbers | binary | counting in binary : bits base two decimal computer
say Each place is worth twice the one to its right.
title Counting in binary
slider n 0 to 255 start 77 "Number"
repeat k from 0 to 7: box 7 - k, 0, 0.9, 1.2 yellow when mod(floor(n/2^k), 2) == 1
repeat k from 0 to 7: box 7 - k, 0, 0.9, 1.2 outline
repeat k from 0 to 7: text 7 - k, 0 "{mod(floor(n/2^k), 2)}"
repeat k from 0 to 7: text 7 - k, 1 "{2^k}" quiet
flat

# neural network | how a neural network works | deep learning | artificial neural network : ai layers weights learn machine learning
say Each layer mixes the numbers from the one before it. Training slowly changes the strength of every link.
title A neural network
space tilt 14 turn 25
repeat i from 0 to 3: repeat j from 0 to 4: line -4, 0, 1.5*i - 2.25, 0, 0, 1.3*j - 2.6 quiet thin
repeat j from 0 to 4: repeat k from 0 to 1: line 0, 0, 1.3*j - 2.6, 4, 0, 2*k - 1 quiet thin
repeat i from 0 to 3: ball -4, 0, 1.5*i - 2.25, 0.4 blue
repeat j from 0 to 4: ball 0, 0, 1.3*j - 2.6, 0.4 orange
repeat k from 0 to 1: ball 4, 0, 2*k - 1, 0.4 green
note -4, 0, 3.4 "Input" blue
note 0, 0, 3.6 "Hidden layer" orange
note 4, 0, 2.2 "Output" green

# gradient descent | how ai learns : loss valley downhill minimum learning rate training
say To learn, roll downhill on the error. Each step goes the steepest way down.
title Gradient descent
space tilt 50
surface 0.25*x^2 + 0.6*y^2 from -3 to 3
let s = mod(t, 9)
ball 2.7*exp(-0.35*s), 2.4*exp(-0.84*s), 0.25*(2.7*exp(-0.35*s))^2 + 0.6*(2.4*exp(-0.84*s))^2 + 0.2, 0.25 red

# large language model | how you work | how a language model works | transformer | how chatgpt works : ai next word token attention predict
say A language model reads everything so far and guesses the next piece of a word, over and over.
title How a language model writes
cycle "Text so far" -> "Cut into tokens" -> "Attention: which words matter here?" -> "A chance for every next token" -> "Pick one and add it"

# internet | how the internet works | how a web page loads | how a website loads : dns server browser router packet web
say Your browser looks up the address, asks the server for the page and puts the pieces together.
title How a web page reaches you
steps "You type an address" -> "DNS turns the name into a number" -> "Your request goes from router to router" -> "The server sends the page in small packets" -> "The browser puts them together" green

# encryption | public key encryption | how encryption works | https : key lock secret message private cryptography
say Anyone can lock a message with your public key, but only your private key opens it.
title Public-key encryption
link "Message" -> "Locked message" "your public key"
link "Locked message" -> "Anyone on the way" "sees only nonsense" red
link "Locked message" -> "Message again" "your private key" green

# car engine | four stroke engine | internal combustion engine | how an engine works | how a car engine works : piston petrol fuel spark cylinder
say Suck, squeeze, bang, blow. One of the four strokes pushes, and the others get ready for it.
title A four-stroke engine
let a = 2*t
let y = 1.2*cos(a) + sqrt(9 - (1.2*sin(a))^2)
box -1.6, 3.6, 0.3, 5 grey
box 1.6, 3.6, 0.3, 5 grey
box 0, 6, 3.5, 0.3 grey
box 0, (y + 0.6 + 5.8)/2, 2.8, max(0.05, 5.2 - y) orange faint
box 0, y, 2.8, 1.2 blue "Piston"
line 1.2*sin(a), 1.2*cos(a), 0, y black thick
ring 0, 0, 1.2 quiet
circle 0, 0, 0.3 grey
circle 1.2*sin(a), 1.2*cos(a), 0.25 red
star 0, 5.6, 0.7 yellow when mod(a, 4*pi) < 0.5

# aeroplane wing | lift | aerofoil | how a wing works : airfoil air pressure bernoulli push wing
say The wing turns the air downwards, so the air pushes the wing up. The pressure above it is lower.
title How a wing lifts
curve 3*cos(s) - 0.3*cos(2*s), 0.75*sin(s) - 0.18*cos(s) + 0.25*sin(s)^2 for s from 0 to 2*pi blue thick
repeat k from 0 to 4: curve s, 1.3 + 0.45*k + (0.9 - 0.15*k)*exp(-(s + 0.6)^2/5) - 0.25/(1 + exp(-2*(s - 2.5))) for s from -6 to 6 teal
repeat k from 0 to 3: curve s, -1.1 - 0.45*k - (0.35 - 0.08*k)/(1 + exp(-2*(s - 1.5))) for s from -6 to 6 teal
arrow -0.6, 0.6, -0.6, 4 green thick "Lift"
text 4.4, 3.9 "Lower pressure"
text 4.2, -3.2 "Higher pressure"
flat

# wind turbine | how a wind turbine works : blades generator electricity wind power
say The wind turns the blades, and a generator behind them turns that into electricity.
title A wind turbine
space tilt 6 turn 25
rod 0, 0.6, -5, 0, 0.6, 2 grey thick
box 0, 0.7, 2.1, 0.7, 1.7, 0.7 white
ball 0, -0.3, 2.1, 0.35 grey
repeat k from 0 to 2: face 0, -0.35, 2.1, 0.5*cos(t + k*120 deg + 0.35), -0.35, 2.1 + 0.5*sin(t + k*120 deg + 0.35), 3.6*cos(t + k*120 deg), -0.35, 2.1 + 3.6*sin(t + k*120 deg), 0.5*cos(t + k*120 deg - 0.1), -0.35, 2.1 + 0.5*sin(t + k*120 deg - 0.1) blue
disc 0, 0.6, -5, 3 green

# solar panel | how solar panels work | solar cell : photon electron silicon electricity sun light
say Light knocks electrons loose in the silicon. A built-in field pushes them one way, and that is a current.
title A solar cell
box 0, 1.2, 9, 1.2 blue "Silicon with spare electrons"
box 0, -0.2, 9, 1.4 purple "Silicon short of electrons"
box 0, -1.2, 9, 0.4 grey
repeat k from 0 to 3: arrow -4 + 1.6*k, 5, -3 + 1.6*k, 2 yellow thick
repeat k from 0 to 2: circle 2.4 + 0.7*k, -0.4 + 2*mod(t/3 + k/3, 1), 0.17 red
line 4.5, 1.8, 6.4, 1.8, 6.4, -1.2, 4.5, -1.2 orange thick
bulb 6.4, 0.3, 1.6
flat

# bridge | types of bridges | suspension bridge : cable tower road arch beam
say The cables hold the road up, the towers hold the cables up, and the ends are anchored in the ground.
title A suspension bridge
box 0, -3.1, 20, 1 blue
box -5, 0.2, 0.6, 6.4 grey
box 5, 0.2, 0.6, 6.4 grey
curve s, 0.11*s^2 + 0.6 for s from -5 to 5 red thick
line -5, 3.35, -10, -0.6 red thick
line 5, 3.35, 10, -0.6 red thick
repeat k from -9 to 9: line k/2, -0.6, k/2, 0.11*(k/2)^2 + 0.6 red thin
box 0, -0.75, 20, 0.35 black

# guitar | acoustic guitar : string sound hole neck music
say The strings shake the top, and the hollow body makes the sound louder.
title A guitar
circle 0, -2.6, 2.5 orange
circle 0, 0.4, 1.9 orange
box 0, 4, 0.9, 6 brown
box 0, 7.6, 1.3, 1.5 brown
circle 0, -0.7, 0.8 black
box 0, -3.6, 1.8, 0.35 black
repeat k from -2 to 3: line 0.13*k - 0.065, -3.6, 0.13*k - 0.065, 7.2 white thin
repeat k from 0 to 6: line -0.45, 1.9 + 0.75*k, 0.45, 1.9 + 0.75*k grey thin

# ship | sailing boat | sailing ship | boat on the sea : sail sea wave
say A sailing boat rocks on the waves.
title A sailing boat
let r = 0.06*sin(1.3*t)
circle 6, 7, 1.1 yellow
polygon -3, 0 + 3*r, 3.4, 0 - 3*r, 2.4, -1.4, -2.2, -1.4 brown
box 0, 3, 0.2, 6 brown
polygon 0.2, 5.8, 0.2, 0.5, 3, 0.5 white
polygon -0.2, 5.2, -0.2, 0.5, -2.3, 0.5 red
curve s, -1.3 + 0.25*sin(1.5*s - 2*t) for s from -9 to 9 blue thick
curve s, -1.9 + 0.25*sin(1.5*s - 2*t + 1.5) for s from -9 to 9 blue thick
curve s, -2.5 + 0.25*sin(1.5*s - 2*t + 3) for s from -9 to 9 blue thick

# snowman : snow winter carrot hat
say Here is a snowman with a hat, a scarf and a carrot nose.
title A snowman
space tilt 10
ball 0, 0, 0, 2 white
ball 0, 0, 2.7, 1.4 white
ball 0, 0, 4.7, 1 white
torus 0, 0, 3.85, 0.95, 0.2 red
cylinder 0, 0, 5.45, 1.05, 0.15 black
cylinder 0, 0, 5.6, 0.7, 1 black
ball -0.35, -0.9, 5, 0.12 black
ball 0.35, -0.9, 5, 0.12 black
line 0, -0.95, 4.7, 0, -1.9, 4.6 orange thick
repeat k from 0 to 2: ball 0, -1.38, 2.2 + 0.5*k, 0.12 black
line 1.2, 0, 3, 3, -0.3, 4.2 brown thick
line -1.2, 0, 3, -3, -0.3, 4.2 brown thick

# christmas tree : star baubles winter lights
say Here is a Christmas tree with baubles and a star.
title A Christmas tree
space spin tilt 12
cylinder 0, 0, -0.8, 0.4, 0.9 brown
cone 0, 0, 0, 2.4, 2.6 green
cone 0, 0, 1.4, 1.9, 2.3 green
cone 0, 0, 2.7, 1.35, 2 green
repeat k from 0 to 6: ball 2.15*cos(k*0.9), 2.15*sin(k*0.9), 0.25, 0.2 red
repeat k from 0 to 5: ball 1.65*cos(k*1.05 + 0.4), 1.65*sin(k*1.05 + 0.4), 1.7, 0.18 yellow
repeat k from 0 to 4: ball 1.15*cos(k*1.26), 1.15*sin(k*1.26), 3, 0.16 blue
ball 0, 0, 4.85, 0.3 yellow

# rubik's cube | rubiks cube | rubik cube : puzzle colours square
say A Rubik’s cube has about 43 quintillion arrangements, yet any of them can be solved in 20 turns.
title A Rubik’s cube
space turn 35 tilt 25
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.5, -1.5, j - 0.5, i + 0.5, -1.5, j - 0.5, i + 0.5, -1.5, j + 0.5, i - 0.5, -1.5, j + 0.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.5, 1.5, j - 0.5, i + 0.5, 1.5, j - 0.5, i + 0.5, 1.5, j + 0.5, i - 0.5, 1.5, j + 0.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face 1.5, i - 0.5, j - 0.5, 1.5, i + 0.5, j - 0.5, 1.5, i + 0.5, j + 0.5, 1.5, i - 0.5, j + 0.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face -1.5, i - 0.5, j - 0.5, -1.5, i + 0.5, j - 0.5, -1.5, i + 0.5, j + 0.5, -1.5, i - 0.5, j + 0.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.5, j - 0.5, 1.5, i + 0.5, j - 0.5, 1.5, i + 0.5, j + 0.5, 1.5, i - 0.5, j + 0.5, 1.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.5, j - 0.5, -1.5, i + 0.5, j - 0.5, -1.5, i + 0.5, j + 0.5, -1.5, i - 0.5, j + 0.5, -1.5 black
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.45, -1.58, j - 0.45, i + 0.45, -1.58, j - 0.45, i + 0.45, -1.58, j + 0.45, i - 0.45, -1.58, j + 0.45 red
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.45, 1.58, j - 0.45, i + 0.45, 1.58, j - 0.45, i + 0.45, 1.58, j + 0.45, i - 0.45, 1.58, j + 0.45 orange
repeat i from -1 to 1: repeat j from -1 to 1: face 1.58, i - 0.45, j - 0.45, 1.58, i + 0.45, j - 0.45, 1.58, i + 0.45, j + 0.45, 1.58, i - 0.45, j + 0.45 blue
repeat i from -1 to 1: repeat j from -1 to 1: face -1.58, i - 0.45, j - 0.45, -1.58, i + 0.45, j - 0.45, -1.58, i + 0.45, j + 0.45, -1.58, i - 0.45, j + 0.45 green
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.45, j - 0.45, 1.58, i + 0.45, j - 0.45, 1.58, i + 0.45, j + 0.45, 1.58, i - 0.45, j + 0.45, 1.58 white
repeat i from -1 to 1: repeat j from -1 to 1: face i - 0.45, j - 0.45, -1.58, i + 0.45, j - 0.45, -1.58, i + 0.45, j + 0.45, -1.58, i - 0.45, j + 0.45, -1.58 yellow

# great pyramid | pyramids | pyramid of giza | egyptian pyramids | pyramids of giza : egypt desert ancient tomb
say The Great Pyramid was about 147 metres high and was built around 2560 BC.
title The pyramids of Giza
space tilt 16 turn 30
pyramid 0, 0, 0, 4.6, 2.93 orange "Khufu"
pyramid -4.6, 3.4, 0, 4.3, 2.87 orange "Khafre"
pyramid -8, 6, 0, 2.1, 1.3 orange "Menkaure"
disc -4, 3, -0.02, 9 brown faint

# second world war | world war two | world war 2 | ww2 : timeline history hitler
say The war in Europe lasted from September 1939 to May 1945, and ended in Asia that August and September.
title The Second World War
timeline 1939 "Germany invades Poland", 1940 "France falls, and the Battle of Britain is fought", 1941 "Germany invades the Soviet Union; Japan attacks Pearl Harbor", 1943 "Germany surrenders at Stalingrad", 1944 "D-Day landings in Normandy", 1945 "Germany and then Japan surrender"

# first world war | world war one | world war 1 | ww1 : timeline history trenches
say It began in the summer of 1914 and ended on 11 November 1918.
title The First World War
timeline 1914 "Franz Ferdinand is shot, and war begins", 1915 "Gallipoli", 1916 "Verdun and the Somme", 1917 "The United States joins; revolution in Russia", 1918 "The armistice, on 11 November", 1919 "The Treaty of Versailles"

# history of computers | computer history | timeline of computers : turing eniac transistor microprocessor
say In about a century, computers went from an idea on paper to something in every pocket.
title The history of computers
timeline 1936 "Turing describes a universal machine", 1945 "ENIAC runs its first sums", 1947 "The transistor", 1971 "Intel’s 4004, the first microprocessor on sale", 1981 "The IBM PC", 1991 "The first website", 2007 "The iPhone"
"""
