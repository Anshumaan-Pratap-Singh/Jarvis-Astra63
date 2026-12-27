package dev.jarvis.astra63.core.visual

// Ready-made pictures for physics, chemistry, biology, space and the Earth. Library.kt says how they are written.

internal const val READY_PHYSICS = """
# electromagnetic wave | electromagnetic waves | light wave | em wave : electric magnetic field perpendicular travel
say The electric and magnetic fields swing at right angles to each other and to the way the light travels.
title An electromagnetic wave
space turn -35 tilt 20
arrow -7, 0, 0, 8, 0, 0 line
note 7, 0, -1.4 "Travels this way"
curve s, 0, 1.8*sin(s - 2*t) for s from -6 to 6 red thick
curve s, 1.8*sin(s - 2*t), 0 for s from -6 to 6 blue thick
repeat k from -12 to 12: line k/2, 0, 0, k/2, 0, 1.8*sin(k/2 - 2*t) red thin
repeat k from -12 to 12: line k/2, 0, 0, k/2, 1.8*sin(k/2 - 2*t), 0 blue thin
note -6, 0, 2.5 "Electric field" red
note -6, 2.6, 0 "Magnetic field" blue

# magnetic field of a bar magnet | bar magnet | magnetic field lines | magnetic field : north south poles
say Field lines leave the north pole and come back in at the south pole. Here they are all the way round.
title The field of a bar magnet
space tilt 15
box 0, 0, 0.8, 0.8, 0.8, 1.6 red "N"
box 0, 0, -0.8, 0.8, 0.8, 1.6 blue "S"
repeat a from 0 to 5: curve 4.5*sin(s)^3*cos(a*pi/3), 4.5*sin(s)^3*sin(a*pi/3), 4.5*sin(s)^2*cos(s) for s from 0.35 to pi - 0.35 orange
repeat a from 0 to 5: curve 2.6*sin(s)^3*cos(a*pi/3 + 0.5), 2.6*sin(s)^3*sin(a*pi/3 + 0.5), 2.6*sin(s)^2*cos(s) for s from 0.6 to pi - 0.6 orange thin

# electric field of a dipole | electric field | electric field lines | dipole : charge positive negative
say Field lines start on the positive charge and end on the negative one.
title Two opposite charges
space tilt 15
ball 0, 0, 2, 0.45 red "+"
ball 0, 0, -2, 0.45 blue "−"
repeat a from 0 to 5: repeat k from 1 to 3: curve k*1.1*cos(s)*cos(a*pi/3), k*1.1*cos(s)*sin(a*pi/3), 2*sin(s) for s from -1.45 to 1.45 orange thin
line 0, 0, 1.6, 0, 0, -1.6 orange thin

# solenoid | electromagnet : coil current magnetic field wire iron
say A current through the coil makes a magnetic field that runs straight along the middle.
title An electromagnet
space tilt 18
curve s/6 - 3.2, 1.2*cos(2*s), 1.2*sin(2*s) for s from 0 to 38 orange thick
cylinder -4, 0, 0, 0.6, 0.6 grey
rod -4.3, 0, 0, 4.3, 0, 0 grey thick
note -4, 0, 1.2 "Iron core"
arrow -2.5, 0, 0, 5.8, 0, 0 blue "Field"

# electric motor | motor | how an electric motor works : coil magnet spin current commutator
say The magnets push one side of the coil up and the other side down, so it keeps turning.
title An electric motor
space tilt 22 turn 25
box -4, 0, 0, 1.4, 4, 3 red "N"
box 4, 0, 0, 1.4, 4, 3 blue "S"
let a = 1.5*t
line 2*cos(a), -1.6, 2*sin(a), 2*cos(a), 1.6, 2*sin(a) orange thick
line -2*cos(a), -1.6, -2*sin(a), -2*cos(a), 1.6, -2*sin(a) orange thick
line 2*cos(a), 1.6, 2*sin(a), -2*cos(a), 1.6, -2*sin(a) orange thick
line 2*cos(a), -1.6, 2*sin(a), 0.25*cos(a), -1.6, 0.25*sin(a) orange thick
line -2*cos(a), -1.6, -2*sin(a), -0.25*cos(a), -1.6, -0.25*sin(a) orange thick
line 0, -3.4, 0, 0, -1.6, 0 grey thick
note 0, -3.6, 0.7 "Commutator"
note 0, 1.8, 2.6 "Coil"

# reflection | law of reflection | mirror : light ray angle incidence
say Light bounces off a mirror at the same angle as it came in.
title Reflection
slider u 10 to 80 start 45 "Angle" "°"
line -5, 0, 5, 0 thick "Mirror"
line 0, 0, 0, 4.5 quiet dashed
arrow -5*sin(u*deg), 5*cos(u*deg), 0, 0 orange "In"
arrow 0, 0, 5*sin(u*deg), 5*cos(u*deg) red "Out"
flat

# refraction | snell's law | snells law : light bend water glass angle
say Light slows down in water, so it bends towards the upright line as it goes in.
title Refraction
slider u 0 to 85 start 45 "Angle in air" "°"
slider n 1 to 2.4 start 1.33 "Refractive index"
box 0, -2.5, 10, 5 blue faint
line 0, -4.5, 0, 4.5 quiet dashed
arrow -4.5*sin(u*deg), 4.5*cos(u*deg), 0, 0 orange
line 0, 0, 4.5*sin(asin(sin(u*deg)/n)), -4.5*cos(asin(sin(u*deg)/n)) red
text 3.4, 1 "Air"
text -3.4, -1 "Water or glass"
readout "Angle inside" asin(sin(u*deg)/n)/deg "°"
flat

# prism | light through a prism | rainbow from a prism | dispersion : colours spectrum white light split newton
say Glass bends violet light more than red, so white light spreads out into its colours.
title White light through a prism
polygon -2, -1.7, 2, -1.7, 0, 1.8 teal faint
line -6, -1.2, -1, 0 yellow thick
repeat k from 0 to 6: line -1, 0, 0.9, 0.22 - 0.04*k quiet thin
line 0.9, 0.22, 6, -0.6 red thick
line 0.92, 0.18, 6, -1 orange thick
line 0.94, 0.14, 6, -1.4 yellow thick
line 0.96, 0.1, 6, -1.8 green thick
line 0.98, 0.06, 6, -2.2 blue thick
line 1, 0.02, 6, -2.6 purple thick
text -5, -0.3 "White light"
flat

# convex lens | converging lens | lens | how a lens works | magnifying glass : focus image ray focal length
say Rays from a far thing meet at the focus. Slide the object nearer, and its image moves away and grows.
title A converging lens
slider d 3 to 9 start 6 "Object distance"
let f = 2
let i = f*d/(d - f)
ellipse 0, 0, 0.35, 2.6 teal faint
line -9, 0, 9, 0 quiet
arrow -d, 0, -d, 1.4 blue thick "Object"
arrow i, 0, i, -1.4*i/d red thick "Image"
line -d, 1.4, 0, 1.4, i, -1.4*i/d orange thin
line -d, 1.4, i, -1.4*i/d orange thin
circle f, 0, 0.1 black "F"
circle -f, 0, 0.1 black "F"
view -9.5 to 9.5, -4.5 to 3.5
readout "Image distance" i
flat

# doppler effect | doppler : sound siren wave pitch moving source
say The waves bunch up in front of a moving siren, so it sounds higher. Behind it they spread out.
title The Doppler effect
slider v 0 to 0.9 start 0.5 "Speed, compared with sound"
let time = mod(t, 8)
repeat k from 0 to 7: ring v*k - 3, 0, max(0.01, time - k) blue when time > k
circle v*time - 3, 0, 0.25 red "Siren"
view -9 to 9, -6 to 6
flat

# interference | double slit | double slit experiment | young's slits | interference pattern : waves light quantum two sources
say Where two waves arrive in step they add up. Where they are out of step they cancel.
title Two sources of waves
surface 0.35*(cos(4*sqrt((x - 1)^2 + y^2) - 4*t) + cos(4*sqrt((x + 1)^2 + y^2) - 4*t)) from -4 to 4

# standing wave | standing waves | guitar string | harmonics : string node vibrate note
say Only whole numbers of humps fit on the string. Each one is a harmonic.
title A standing wave
slider n 1 to 8 start 3 "Humps"
plot sin(n*pi*x/10)*cos(3*t) from 0 to 10 blue
plot sin(n*pi*x/10) from 0 to 10 quiet dashed
plot -sin(n*pi*x/10) from 0 to 10 quiet dashed
circle 0, 0 red
circle 10, 0 red

# sound wave | sound waves | longitudinal wave : air pressure compress particles travel
say Sound is squashed and stretched air moving along. Each particle only shakes to and fro.
title A sound wave
repeat i from 0 to 60: repeat j from 0 to 4: circle i/4 + 0.35*sin(i/4*1.6 - 3*t), j*0.7 + 0.25*mod(i, 2), 0.08 blue
arrow 3, -1, 11, -1 orange "The sound travels"
flat

# electromagnetic spectrum | light spectrum | the spectrum : radio microwave infrared visible ultraviolet x-ray gamma wavelength
say They are all the same kind of wave. The shorter the wavelength, the more energy each packet carries.
title The electromagnetic spectrum
compare "Kind" "Wavelength" "Used for"
row "Radio" "Over 10 cm" "Broadcasting"
row "Microwave" "1 mm to 10 cm" "Ovens, phones, radar"
row "Infrared" "700 nm to 1 mm" "Remote controls, heat cameras"
row "Visible" "400 to 700 nm" "Seeing"
row "Ultraviolet" "10 to 400 nm" "Killing germs"
row "X-ray" "0.01 to 10 nm" "Seeing bones"
row "Gamma" "Under 0.01 nm" "Treating cancer"

# newton's laws | newton's laws of motion | laws of motion : force acceleration reaction inertia three
say These three laws explain almost every movement that you can see.
title Newton’s laws of motion
compare "Law" "It says" "Example"
row "First" "Nothing changes speed without a force" "A puck slides on over ice"
row "Second" "Force = mass × acceleration" "An empty trolley is easier to push"
row "Third" "Every push has an equal push back" "Gas goes down, the rocket goes up"

# inclined plane | block on a slope | forces on a slope : friction gravity normal ramp slide
say The steeper the slope, the more of the weight pulls along it.
title A block on a slope
slider u 5 to 60 start 30 "Slope" "°"
let c = cos(u*deg)
let s = sin(u*deg)
polygon 0, 0, 8*c, 0, 8*c, 8*s grey
box 4*c - 0.6*s, 4*s + 0.6*c, 1.6, 1.2 blue turn u*deg
arrow 4*c - 0.6*s, 4*s + 0.6*c, 4*c - 0.6*s, 4*s + 0.6*c - 3 red "Weight"
arrow 4*c - 0.6*s, 4*s + 0.6*c, 4*c - 0.6*s - 3*c*s, 4*s + 0.6*c + 3*c*c green "Push from the slope"
arrow 4*c - 0.6*s, 4*s + 0.6*c, 4*c - 0.6*s - 3*s*c, 4*s + 0.6*c - 3*s*s orange "Along the slope"
view -3 to 9, -2 to 9
readout "Share of the weight along the slope" 100*s "%"
flat

# lever | levers | seesaw : balance fulcrum pivot moment torque
say A lever balances when weight times distance is the same on both sides.
title A lever
slider d 1 to 5 start 4 "Distance of the small weight"
let tip = clamp((2*d - 6)*0.06, -0.2, 0.2)
line -5*cos(tip), -5*sin(tip), 5*cos(tip), 5*sin(tip) brown thick
polygon 0, 0, -0.7, -1.6, 0.7, -1.6 grey
box 2*cos(tip) - 0.6*sin(tip), 2*sin(tip) + 0.7, 1.2, 1.2 red turn tip "3 kg"
box -d*cos(tip), -d*sin(tip) + 0.6, 1, 1 blue turn tip "2 kg"
readout "Left" 2*d
readout "Right" 6

# pulley | pulleys | block and tackle : rope lift force weight wheel
say With two ropes holding the weight, you pull with half the force, but over twice the distance.
title A pulley that halves the force
let h = 0.8*sin(t)
line -3, 5, 4, 5 thick
ring 1.5, 3.8, 0.7 grey thick
line 1.5, 5, 1.5, 3.8 grey
ring 0, 0.5 + h, 0.8 blue thick
line -0.8, 5, -0.8, 0.5 + h orange
line 0.8, 0.5 + h, 0.8, 3.8 orange
line 2.2, 3.8, 2.2, 0.6 - 2*h orange
arrow 2.2, 0.6 - 2*h, 2.2, -1 - 2*h red "Pull"
box 0, -1.4 + h, 1.8, 1.4 grey "Weight"
line 0, 0.5 + h, 0, -0.7 + h grey

# gyroscope | spinning top | precession : spin angular momentum wheel
say Gravity tries to tip the spinning top over. Because it spins, it swings slowly round instead.
title A spinning top
space tilt 18
let a = 0.8*t
line 0, 0, 0, 3*sin(0.4)*cos(a), 3*sin(0.4)*sin(a), 3*cos(0.4) grey thick
ball 1.7*sin(0.4)*cos(a), 1.7*sin(0.4)*sin(a), 1.7*cos(0.4), 0.9 red
arrow 0, 0, 0, 4.4*sin(0.4)*cos(a), 4.4*sin(0.4)*sin(a), 4.4*cos(0.4) blue "Spin"
ring 0, 0, 4.4*cos(0.4), 4.4*sin(0.4) quiet dashed
ring 0, 0, 0, 1 quiet

# newton's cradle | newtons cradle : collision momentum balls swing
say The push passes through the balls, so the last one flies out as fast as the first came in.
title Newton’s cradle
space tilt 12 turn 20
let a = 0.7*sin(2.2*t)
rod -3, -1, 3, 3, -1, 3 grey
rod -3, 1, 3, 3, 1, 3 grey
repeat k from -1 to 1: ball k, 0, 0, 0.5 grey
repeat k from -1 to 1: line k, 0, 0, k, -1, 3 thin
repeat k from -1 to 1: line k, 0, 0, k, 1, 3 thin
ball -2 + 3*sin(min(a, 0)), 0, 3 - 3*cos(min(a, 0)), 0.5 blue
line -2 + 3*sin(min(a, 0)), 0, 3 - 3*cos(min(a, 0)), -2, -1, 3 thin
line -2 + 3*sin(min(a, 0)), 0, 3 - 3*cos(min(a, 0)), -2, 1, 3 thin
ball 2 + 3*sin(max(a, 0)), 0, 3 - 3*cos(max(a, 0)), 0.5 red
line 2 + 3*sin(max(a, 0)), 0, 3 - 3*cos(max(a, 0)), 2, -1, 3 thin
line 2 + 3*sin(max(a, 0)), 0, 3 - 3*cos(max(a, 0)), 2, 1, 3 thin

# curved spacetime | spacetime | gravity well | general relativity | how gravity bends space : einstein mass bend black hole
say Mass bends space, and things follow the bend. This flat sheet stands in for all of space.
title How mass bends space
slider m 0.2 to 2 start 1 "Mass"
space tilt 38
surface -m*1.6/sqrt(x^2 + y^2 + 0.5) from -4 to 4
ball 2.4*cos(t), 2.4*sin(t), -m*1.6/2.5 + 0.25, 0.22 blue

# black hole | black holes : gravity event horizon accretion disc light escape
say Nothing gets out from inside the event horizon, not even light. Hot gas glows as it spirals round.
title A black hole
space tilt 14
ball 0, 0, 0, 1.4 black "Event horizon"
repeat k from 1 to 12: ring 0, 0, 0, 2 + 0.16*k orange
repeat k from 1 to 4: ring 0, 0, 0, 3.95 + 0.14*k red
repeat k from 0 to 24: ball (2.1 + 0.09*k)*cos(3*t*(2.5/(2.1 + 0.09*k))^1.5 + 2.4*k), (2.1 + 0.09*k)*sin(3*t*(2.5/(2.1 + 0.09*k))^1.5 + 2.4*k), 0, 0.07 yellow
arrow 0, 0, 1.4, 0, 0, 4.5 blue "Jet"
arrow 0, 0, -1.4, 0, 0, -4.5 blue

# special relativity | time dilation | light clock : moving clock slow speed of light lorentz
say The faster a clock moves past you, the slower you see it tick.
title Time dilation
slider v 0 to 0.99 start 0.8 "Speed, compared with light"
plot 1/sqrt(1 - x^2) from 0 to 0.99 blue
circle v, 1/sqrt(1 - v^2) red
axes "speed (1 = light)" "times slower"
readout "One second on it takes" 1/sqrt(1 - v^2) "s"

# nuclear fission | fission | chain reaction : uranium neutron split energy reactor
say A neutron splits a uranium nucleus. The new neutrons split more, so it can become a chain reaction.
title Nuclear fission
link "Neutron" -> "Uranium-235" "hits"
link "Uranium-235" -> "Two smaller nuclei" "splits"
link "Uranium-235" -> "Energy" "gives off" red
link "Uranium-235" -> "Two or three new neutrons" "gives off"
link "Two or three new neutrons" -> "More uranium-235" "hit"

# nuclear fusion | fusion | how the sun shines : hydrogen helium star energy join
say In the Sun, hydrogen nuclei join in steps to make helium, and a little mass turns into energy.
title Fusion in the Sun
steps "Two protons join and make deuterium" -> "Another proton joins: helium-3" -> "Two helium-3 nuclei meet" -> "They make helium-4 and free two protons" -> "Lost mass comes out as energy" red

# radioactive decay | half life | half-life : exponential nucleus atoms decay carbon dating
say After each half-life, half of what was left has gone.
title Half-life
slider h 1 to 10 start 3 "Half-life" "years"
plot 100*0.5^(x/h) from 0 to 30 blue
line 0, 50, h, 50, h, 0 quiet dashed
circle h, 50 red
axes "years" "% left"
readout "Left after 10 years" 100*0.5^(10/h) "%"

# photoelectric effect : light electron metal photon einstein
say Each photon can knock out one electron, but only if it has enough energy. Brighter red light still does nothing.
title The photoelectric effect
compare "Light" "Each photon" "On zinc"
row "Bright red" "Little energy" "No electrons"
row "Dim ultraviolet" "Enough energy" "A few electrons"
row "Bright ultraviolet" "Enough energy" "Many electrons"

# hydrogen atom | bohr model | energy levels : electron jump photon orbit
say An electron can only be on certain levels. When it drops down, the energy leaves as light.
title Bohr’s model of hydrogen
let up = mod(t, 6) < 3
space tilt 35
ball 0, 0, 0, 0.35 red "Proton"
repeat n from 1 to 3: ring 0, 0, 0, 1.3*n quiet
ball if(up, 3.9, 2.6)*cos(2*t), if(up, 3.9, 2.6)*sin(2*t), 0, 0.2 blue "Electron"
note 1.3, 0, 0.35 "n = 1"
note 2.6, 0, 0.35 "n = 2"
note 3.9, 0, 0.35 "n = 3"

# atomic orbitals | orbitals | p orbital | s and p orbitals : electron cloud quantum shape probability
say Orbitals show where an electron is likely to be. An s orbital is round, and a p orbital has two lobes.
title s and p orbitals
space tilt 15
ball -3.5, 0, 0, 1.2 blue "s"
ball 0, 0, 1.05, 0.9 red
ball 0, 0, -1.05, 0.9 orange
note 0, 0, 2.4 "p, upright"
ball 3.5, 0, 0, 0.9 red
ball 5.6, 0, 0, 0.9 orange
note 4.55, 0, 1.4 "p, sideways"

# ohm's law | ohms law | voltage current and resistance : volts amps ohms circuit
say More voltage pushes more current through. More resistance holds it back.
title Ohm’s law
slider v 0 to 12 start 6 "Voltage" "V"
slider r 1 to 20 start 4 "Resistance" "Ω"
plot x/r from 0 to 12 blue
circle v, v/r red
axes "voltage (V)" "current (A)"
readout "Current" v/r "A"
readout "Power" v^2/r "W"

# series and parallel circuits | series and parallel | parallel circuit | series circuit : bulb battery resistance current
say In series they share the voltage. In parallel each one gets all of it.
title Series and parallel
compare "" "In series" "In parallel"
row "Current" "The same everywhere" "Splits between the branches"
row "Voltage" "Shared out" "The same on each branch"
row "Resistance" "R₁ + R₂" "Less than the smaller one"
row "One bulb breaks" "All go out" "The others stay on"

# rc circuit | capacitor charging | capacitor | charging a capacitor : resistor time constant voltage
say A capacitor fills fast at first and then ever more slowly. After one time constant it is 63% full.
title Charging a capacitor
slider tau 0.5 to 5 start 2 "Time constant RC" "s"
plot 100*(1 - exp(-x/tau)) from 0 to 15 blue "charging"
plot 100*exp(-x/tau) from 0 to 15 orange "discharging"
circle tau, 63.2 red
axes "seconds" "% of full charge"

# transistor | how a transistor works : switch gate source drain semiconductor mosfet current
say A small voltage on the gate opens a path, so a transistor is a switch with no moving parts.
title A field-effect transistor
slider v 0 to 5 start 3 "Gate voltage" "V"
box 0, -1.5, 10, 3 yellow faint
box -3.6, -0.6, 2, 1.2 blue "Source"
box 3.6, -0.6, 2, 1.2 blue "Drain"
box 0, 0.15, 5, 0.3 white
box 0, 0.7, 5, 0.8 grey "Gate"
line -2.6, -0.25, 2.6, -0.25 green thick when v > 1
repeat k from 0 to 7: circle -2.6 + mod(1.5*t + 0.65*k, 5.2), -0.25, 0.12 red when v > 1
readout "It is on" v > 1
flat

# buoyancy | archimedes principle | why things float | floating : float sink density water push
say Water pushes up with the weight of the water that is pushed aside. Light things float higher.
title Floating
slider d 0.1 to 1 start 0.6 "Density, compared with water"
box 0, -2, 10, 4 blue faint
box 0, 1.2 - 2.4*d + 0.1*sin(2*t), 2.4, 2.4 brown
arrow 0, 1.2 - 2.4*d, 0, -1.2 - 2.4*d red "Weight"
arrow 1.7, -1.5, 1.7, 0.9 green "Push from the water"
readout "Under water" 100*d "%"

# heat transfer | conduction convection and radiation | conduction convection radiation : heat travel hot cold
say Heat always moves from hot to cold, in one of these three ways.
title How heat travels
compare "Way" "How" "Example"
row "Conduction" "Particles bump into each other" "A spoon in hot tea"
row "Convection" "Hot fluid rises and cold sinks" "A radiator warms a room"
row "Radiation" "Infrared waves, even through nothing" "The Sun warms you"

# convection current | convection : hot rises cold sinks boiling water pan
say Hot water rises, cools at the top and sinks again at the sides.
title Convection in a pan
box 0, 0, 8, 5 blue faint
box 0, -2.8, 8, 0.4 red
repeat k from 0 to 7: circle 2 + 1.5*cos(t + k*pi/4), 1.8*sin(t + k*pi/4), 0.2 red when sin(t + k*pi/4 + pi/2) < 0
repeat k from 0 to 7: circle 2 + 1.5*cos(t + k*pi/4), 1.8*sin(t + k*pi/4), 0.2 blue when sin(t + k*pi/4 + pi/2) >= 0
repeat k from 0 to 7: circle -2 - 1.5*cos(t + k*pi/4), 1.8*sin(t + k*pi/4), 0.2 red when sin(t + k*pi/4 + pi/2) < 0
repeat k from 0 to 7: circle -2 - 1.5*cos(t + k*pi/4), 1.8*sin(t + k*pi/4), 0.2 blue when sin(t + k*pi/4 + pi/2) >= 0

# carnot cycle | heat engine | how a heat engine works : steam engine efficiency hot cold work
say An engine takes heat from something hot, turns part of it into work, and must give the rest to something cold.
title The best possible engine
slider hot 350 to 1500 start 800 "Hot side" "K"
slider cold 250 to 340 start 300 "Cold side" "K"
link "Hot side, {hot} K" red -> "Engine" "heat in"
link "Engine" -> "Work" "at most {round(100*(1 - cold/hot))}%" green
link "Engine" -> "Cold side, {cold} K" "waste heat"
"""

internal const val READY_LIFE = """
# water molecule | molecule of water | h2o | structure of water : hydrogen oxygen bond angle polar
say Oxygen pulls the shared electrons towards itself, so water has a slightly negative and a slightly positive side.
title A water molecule
space tilt 12
ball 0, 0, 0, 1.2 red "Oxygen"
ball 1.6, 0, -1.24, 0.75 white "Hydrogen"
ball -1.6, 0, -1.24, 0.75 white
line 0, 0, 0, 1.6, 0, -1.24 grey thick
line 0, 0, 0, -1.6, 0, -1.24 grey thick
note 0, 0, -1.7 "104.5°"

# methane | methane molecule | ch4 | tetrahedral molecule : carbon hydrogen tetrahedron
say The four hydrogen atoms keep as far apart as they can, which makes a tetrahedron.
title Methane, CH₄
space spin tilt 15
let r = 1.25
ball 0, 0, 0, 0.9 black "Carbon"
ball r, r, r, 0.6 white "Hydrogen"
ball -r, -r, r, 0.6 white
ball r, -r, -r, 0.6 white
ball -r, r, -r, 0.6 white
line 0, 0, 0, r, r, r grey thick
line 0, 0, 0, -r, -r, r grey thick
line 0, 0, 0, r, -r, -r grey thick
line 0, 0, 0, -r, r, -r grey thick

# ammonia | ammonia molecule | nh3 : nitrogen hydrogen pyramid lone pair
say A lone pair of electrons on top pushes the three hydrogen atoms down into a pyramid.
title Ammonia, NH₃
space spin tilt 15
ball 0, 0, 0.3, 1 blue "Nitrogen"
repeat k from 0 to 2: ball 1.7*cos(k*120 deg), 1.7*sin(k*120 deg), -0.5, 0.65 white
repeat k from 0 to 2: line 0, 0, 0.3, 1.7*cos(k*120 deg), 1.7*sin(k*120 deg), -0.5 grey thick
ball 0, 0, 1.8, 0.55 yellow faint "Lone pair"

# benzene | benzene ring | benzene molecule : carbon hydrogen aromatic hexagon
say Six carbon atoms make a flat ring, and they share some of their electrons all the way round it.
title Benzene, C₆H₆
space tilt 35
repeat k from 0 to 5: ball 2*cos(k*60 deg), 2*sin(k*60 deg), 0, 0.5 black
repeat k from 0 to 5: ball 3.4*cos(k*60 deg), 3.4*sin(k*60 deg), 0, 0.32 white
repeat k from 0 to 5: line 2*cos(k*60 deg), 2*sin(k*60 deg), 0, 2*cos((k + 1)*60 deg), 2*sin((k + 1)*60 deg), 0 grey thick
repeat k from 0 to 5: line 2*cos(k*60 deg), 2*sin(k*60 deg), 0, 3.4*cos(k*60 deg), 3.4*sin(k*60 deg), 0 grey thick
ring 0, 0, 0.6, 1.4 orange
ring 0, 0, -0.6, 1.4 orange
note 0, 0, 2.2 "Shared electrons"

# salt crystal | sodium chloride | ionic lattice | crystal lattice | crystal structure : ions cube sodium chlorine ionic
say Sodium and chloride ions take turns in every direction, which is why salt grains are little cubes.
title A salt crystal
space tilt 20 turn 30
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, -1.4, 0.62 green when mod(i + j, 2) == 1
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, -1.4, 0.38 purple when mod(i + j, 2) == 0
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, 0, 0.62 green when mod(i + j, 2) == 0
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, 0, 0.38 purple when mod(i + j, 2) == 1
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, 1.4, 0.62 green when mod(i + j, 2) == 1
repeat i from -1 to 1: repeat j from -1 to 1: ball 1.4*i, 1.4*j, 1.4, 0.38 purple when mod(i + j, 2) == 0
note 0, 0, 2.5 "Purple: sodium. Green: chloride"

# diamond and graphite | graphite and diamond | allotropes of carbon : carbon layers hard soft structure
say Both are pure carbon. Only the way the atoms join is different.
title Diamond and graphite
compare "" "Diamond" "Graphite"
row "Each atom joins to" "4 others" "3 others"
row "Shape" "One strong framework" "Flat sheets that slide"
row "Hardness" "The hardest natural material" "Soft enough to write with"
row "Electricity" "Does not conduct" "Conducts"

# graphene | graphite layer : carbon sheet hexagon honeycomb
say Graphene is one layer of carbon atoms in a honeycomb. Many layers together make graphite.
title Graphene
space tilt 35
repeat i from -2 to 2: repeat j from -1 to 1: ball 1.732*i + 0.866*mod(j, 2), 3*j/2, 0, 0.24 black
repeat i from -2 to 2: repeat j from -1 to 1: ball 1.732*i + 0.866*mod(j, 2), 3*j/2 + 1, 0, 0.24 black
repeat i from -2 to 2: repeat j from -1 to 1: line 1.732*i + 0.866*mod(j, 2), 3*j/2, 0, 1.732*i + 0.866*mod(j, 2), 3*j/2 + 1, 0 grey
repeat i from -2 to 2: repeat j from -1 to 1: line 1.732*i + 0.866*mod(j, 2), 3*j/2, 0, 1.732*i + 0.866*mod(j, 2) + 0.866, 3*j/2 - 0.5, 0 grey
repeat i from -2 to 2: repeat j from -1 to 1: line 1.732*i + 0.866*mod(j, 2), 3*j/2, 0, 1.732*i + 0.866*mod(j, 2) - 0.866, 3*j/2 - 0.5, 0 grey

# ionic and covalent bonds | chemical bonds | types of bonds | covalent bond | ionic bond : metallic electron share give
say Atoms join by sharing, giving away or pooling their outer electrons.
title Kinds of chemical bond
compare "" "Ionic" "Covalent" "Metallic"
row "Electrons" "Given away" "Shared by two atoms" "Pooled by all"
row "Between" "Metal and non-metal" "Non-metals" "Metals"
row "Example" "Salt" "Water" "Copper"

# ph scale | acids and bases | ph : acid alkali neutral lemon soap
say Each step on the scale means ten times more, or ten times less, acid.
title The pH scale
bars "Stomach acid" 1.5 red, "Lemon juice" 2 red, "Coffee" 5 orange, "Milk" 6.6 yellow, "Pure water" 7 green, "Blood" 7.4 teal, "Baking soda" 8.3 blue, "Bleach" 12.5 purple "pH"

# activation energy | catalyst | reaction energy | exothermic reaction : enzyme energy barrier reaction profile
say A catalyst lowers the hill, so more molecules get over it. The start and the end stay the same.
title How a catalyst helps
slider help 0 to 3 start 1.8 "Catalyst"
plot 3 - 2/(1 + exp(-2*(x - 5))) + 4*exp(-(x - 4.5)^2) from 0 to 10 quiet dashed "without"
plot 3 - 2/(1 + exp(-2*(x - 5))) + (4 - help)*exp(-(x - 4.5)^2) from 0 to 10 blue "with"
axes "reaction" "energy"

# animal cell | cell | parts of a cell | structure of a cell | inside a cell | human cell : nucleus mitochondria membrane organelle biology
say The nucleus holds the DNA, the mitochondria release energy, and the ribosomes build proteins.
title An animal cell
space tilt 28
ball 0, 0, 0, 3.6 pink faint
ball 0.5, 0.2, 0, 1.2 purple "Nucleus"
ball 0.8, -0.5, 0.8, 0.45 blue
rod -2.2, -0.6, -0.4, -1.5, -1, -0.3 orange thick "Mitochondrion"
rod 1.6, -1.8, 0.4, 2.2, -1.3, 0.7 orange thick
rod -0.6, -2, -1.4, 0.2, -2.3, -1.3 orange thick
repeat k from 0 to 3: torus -1.3, -0.6, 1.2 + 0.18*k, 0.75 - 0.1*k, 0.09 green
note -1.6, -0.6, 2.5 "Golgi body"
repeat k from 1 to 14: ball 2.6*sin(2.4*k)*sqrt(1 - (k/7.5 - 1)^2), 2.6*cos(2.4*k)*sqrt(1 - (k/7.5 - 1)^2), 2.4*(k/7.5 - 1), 0.1 red
note 1.6, 0, 3.6 "Membrane"
note 2.6, -1, -1.9 "Ribosomes"

# plant cell | parts of a plant cell | structure of a plant cell : chloroplast vacuole wall nucleus biology
say Unlike an animal cell, it has a stiff wall, green chloroplasts that catch light, and a large store of water.
title A plant cell
space tilt 24 turn 25
box 0, 0, 0, 7, 4, 4.6 green faint
box 0.6, 0.2, 0, 3.6, 2.4, 2.8 blue faint "Vacuole"
ball -2.4, -0.4, 0.6, 0.8 purple "Nucleus"
ball -2.2, -1, -1.3, 0.42 green "Chloroplast"
ball 2.8, -1, 1.4, 0.42 green
ball 2.8, -1, -1.2, 0.42 green
ball 0, -1.4, 1.8, 0.42 green
ball 0.4, -1.4, -1.8, 0.42 green
rod -1.5, -1.5, 1.7, -0.9, -1.5, 1.9 orange thick "Mitochondrion"
note 3.6, 0, 2.8 "Cell wall"

# bacteria | bacterium | bacterial cell : flagellum dna ring prokaryote wall
say A bacterium has no nucleus. Its DNA is a loose ring, and a turning tail drives it along.
title A bacterium
space tilt 14
cylinder 0, 0, 0, 1.3, 2.6 green faint
ball 0, 0, 1.3, 1.3 green faint
ball 0, 0, -1.3, 1.3 green faint
torus 0, 0, 0.4, 0.6, 0.1 red "DNA"
repeat k from 1 to 12: ball 0.9*cos(2.4*k), 0.9*sin(2.4*k), 0.2*k - 1.3, 0.09 blue
curve 0.35*sqrt(s)*cos(3*s - 6*t), 0.35*sqrt(s)*sin(3*s - 6*t), -2.6 - 0.8*s for s from 0 to 4 orange thick
note 2, 0, -4 "Tail" orange
note 2.2, 0, 1.6 "Wall" green
note 2.2, 0, -1 "Ribosomes" blue

# virus | coronavirus | structure of a virus : spike protein rna shell capsid
say A virus is a set of instructions in a shell. Its spikes fit locks on your cells and let it in.
title A coronavirus
space spin tilt 15
ball 0, 0, 0, 2.2 grey "Shell"
repeat k from 1 to 40: ball 2.65*sin(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2.65*cos(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2.65*(k/20.5 - 1), 0.24 red
repeat k from 1 to 40: line 2*sin(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2*cos(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2*(k/20.5 - 1), 2.6*sin(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2.6*cos(2.4*k)*sqrt(1 - (k/20.5 - 1)^2), 2.6*(k/20.5 - 1) red
note 0, 0, 3.5 "Spikes" red

# neuron | nerve cell | how a neuron works : brain synapse axon dendrite signal nerve
say Signals come in through the branches, and one pulse runs down the long axon to the next cell.
title A nerve cell
space tilt 15
ball -4, 0, 0, 0.9 purple "Cell body"
repeat k from 0 to 6: line -4, 0, 0, -4 + 1.9*cos(0.7*k + 1.1), 1.2*sin(2*k), 1.9*sin(0.7*k + 1.1) purple
line -3.2, 0, 0, 4.4, 0, 0 orange thick
repeat k from 0 to 4: rod -2.6 + 1.35*k, 0, 0, -1.6 + 1.35*k, 0, 0 blue thick
repeat k from -2 to 2: line 4.4, 0, 0, 5.6, 0.4*k, 0.5*k orange
repeat k from -2 to 2: ball 5.6, 0.4*k, 0.5*k, 0.14 red
ball -3.2 + mod(3*t, 7.6), 0, 0.35, 0.22 yellow "Signal"
note 0.8, 0, 1 "Axon"
note 5.6, 0, 1.8 "To the next cell"

# photosynthesis | how plants make food | how photosynthesis works : leaf light carbon dioxide water oxygen sugar chlorophyll
say Plants use light to turn water and carbon dioxide into sugar and oxygen.
title Photosynthesis
link "Sunlight" yellow -> "Leaf" green
link "Water" blue -> "Leaf" "from the roots"
link "Carbon dioxide" -> "Leaf" "from the air"
link "Leaf" -> "Sugar" "food"
link "Leaf" -> "Oxygen" "into the air"

# respiration | aerobic respiration | cellular respiration | cell respiration : energy glucose oxygen atp mitochondria
say Your cells use oxygen to release the energy in sugar. It is photosynthesis the other way round.
title Respiration
link "Glucose" orange -> "Mitochondria"
link "Oxygen" blue -> "Mitochondria"
link "Mitochondria" -> "Energy as ATP" red
link "Mitochondria" -> "Carbon dioxide" "breathed out"
link "Mitochondria" -> "Water"

# human heart | parts of the heart | how the heart works | heart pumps blood : blood atrium ventricle circulation chamber pump
say The right side sends blood to the lungs, and the left side sends it round the body.
title How blood goes round
cycle "Right atrium" blue -> "Right ventricle" blue -> "Lungs: takes in oxygen" purple -> "Left atrium" red -> "Left ventricle" red -> "Body: uses the oxygen" purple

# digestive system | digestion | how digestion works : stomach intestine food mouth liver
say Food takes one to three days to pass through. Most of the goodness is taken in by the small intestine.
title The way food goes
steps "Mouth: chewed and mixed with saliva" -> "Oesophagus: pushed down" -> "Stomach: churned in acid" -> "Small intestine: food is absorbed" -> "Large intestine: water is absorbed" -> "Rectum: waste leaves"

# lungs | breathing | how breathing works | how lungs work : diaphragm air oxygen chest breathe
say The diaphragm moves down, the lungs grow, and air flows in. When it moves up, the air goes out.
title Breathing
let a = 0.5 + 0.5*sin(1.4*t)
box 0, 3.6, 0.5, 3 grey
line 0, 2.4, -1.4, 1.4 grey thick
line 0, 2.4, 1.4, 1.4 grey thick
ellipse -1.7, 0.2 - 0.2*a, 1.2 + 0.25*a, 2 + 0.3*a pink
ellipse 1.7, 0.2 - 0.2*a, 1.2 + 0.25*a, 2 + 0.3*a pink "Lungs"
curve s, -2.2 - 0.7*a + (1 - a)*0.7*cos(s*0.45) for s from -3.4 to 3.4 red thick
text 0, -3.7 "Diaphragm" red

# eye | human eye | parts of the eye | how the eye works : lens retina pupil cornea light see
say The cornea and the lens bend light so that a sharp, upside-down picture lands on the retina.
title The eye
circle 0, 0, 3 white
arc 0, 0, 2.85, -2, 2 red thick
circle -2.75, 0, 0.9 teal faint
ellipse -1.9, 0, 0.35, 0.95 blue
line 2.9, -0.5, 4.6, -1 yellow thick
arrow -7, 1.2, -7, -1.2 green thick
line -7, 1.2, -1.9, 0, 2.7, -0.65 orange
line -7, -1.2, -1.9, 0, 2.7, 0.65 orange
text -1.3, 1.5 "Lens"
text -3.4, 1.7 "Cornea"
text 1.6, 1.4 "Retina"
text 4.7, -1.6 "Optic nerve"
flat

# ear | human ear | how the ear works | how hearing works : sound eardrum cochlea bones hear
say Sound shakes the eardrum, tiny bones make the shaking stronger, and hair cells turn it into nerve signals.
title How you hear
steps "Sound goes down the ear canal" -> "The eardrum shakes" -> "Three tiny bones pass it on" -> "Fluid moves in the cochlea" -> "Hair cells send signals to the brain"

# tooth | teeth | parts of a tooth : enamel dentine pulp root gum
say Hard enamel protects the softer dentine, and the pulp inside holds the nerves and blood.
title Inside a tooth
polygon -2, 3, 2, 3, 2.2, 0.8, 1.6, -4, 0.7, -4, 0, -1.2, -0.7, -4, -1.6, -4, -2.2, 0.8 white
polygon -1.5, 2.3, 1.5, 2.3, 1.7, 0.8, 1.2, -3.6, 0.9, -3.6, 0, -0.6, -0.9, -3.6, -1.2, -3.6, -1.7, 0.8 yellow
polygon -0.8, 1.5, 0.8, 1.5, 1, 0.6, 1.05, -3.2, 0, 0.2, -1.05, -3.2, -1, 0.6 red
box -3.4, -1, 2.2, 1.6 pink "Gum"
box 3.4, -1, 2.2, 1.6 pink
arrow 4, 3.2, 1.95, 2.8
text 5, 3.3 "Enamel"
arrow 4, 2, 1.4, 1.9
text 5, 2 "Dentine"
arrow -4, 2, -0.6, 1.1
text -4.8, 2.2 "Pulp"
flat

# leaf | parts of a leaf | inside a leaf : stomata veins chlorophyll layers
say Light goes in at the top. Air goes in and out through tiny holes underneath, called stomata.
title Across a leaf
box 0, 3, 10, 0.3 yellow
box 0, 2.55, 10, 0.5 green faint
repeat k from 0 to 9: box k - 4.5, 1.3, 0.8, 1.9 green
repeat k from 0 to 8: circle k*1.1 - 4.4, -0.4 + 0.4*mod(k, 2), 0.42 green
box -3, -1.55, 4, 0.5 green faint
box 3, -1.55, 4, 0.5 green faint
arrow 0, -2.8, 0, -1.2 blue "Air"
text -7, 3 "Waxy layer"
text -7, 1.3 "Light catchers"
text -7, -0.4 "Air spaces"
text 2.6, -2.4 "Stoma"
flat

# mitosis | cell division | stages of mitosis : chromosome split prophase metaphase anaphase telophase
say One cell copies its chromosomes and splits into two cells that are the same.
title Mitosis
steps "Interphase: the DNA is copied" -> "Prophase: chromosomes thicken" -> "Metaphase: they line up in the middle" -> "Anaphase: the copies are pulled apart" -> "Telophase: two nuclei form" -> "The cell splits in two" green

# mitosis and meiosis | meiosis and mitosis | meiosis : division sex cells chromosome difference
say Mitosis makes copies for growth. Meiosis makes sperm and egg cells, which are all different.
title Mitosis and meiosis
compare "" "Mitosis" "Meiosis"
row "Divisions" "One" "Two"
row "Makes" "2 cells" "4 cells"
row "Chromosomes in people" "46 in each" "23 in each"
row "The new cells are" "The same" "All different"

# protein synthesis | dna to protein | transcription and translation : rna ribosome amino acid gene
say A gene is copied into messenger RNA, and a ribosome reads that three letters at a time to build a protein.
title From DNA to protein
steps "DNA" -> "mRNA copy, made in the nucleus" -> "Ribosome reads three letters at a time" -> "tRNA brings each amino acid" -> "Protein" green

# punnett square | genetics | inheritance | dominant and recessive : gene allele parents children eye
say When both parents carry one B and one b, a quarter of the children on average have bb.
title A Punnett square for Bb × Bb
compare "" "B" "b"
row "B" "BB" "Bb"
row "b" "Bb" "bb"

# natural selection | evolution | how evolution works | survival of the fittest : darwin species adapt gene
say Nobody chooses. The ones that suit their surroundings simply leave more young.
title Natural selection
cycle "Young ones differ a little" -> "More are born than can live" -> "Those that fit best survive" -> "They pass on their genes"

# food chain | energy pyramid | food pyramid | trophic levels : producer consumer predator energy
say Only about a tenth of the energy passes to each next level, so there are few top hunters.
title An energy pyramid
box 0, 0, 10, 1.6 green "Plants: 100%"
box 0, 1.8, 6.6, 1.6 yellow "Plant eaters: 10%"
box 0, 3.6, 4.2, 1.6 orange "Hunters: 1%"
box 0, 5.4, 2.4, 1.6 red "0.1%"

# carbon cycle : carbon dioxide plants fossil fuel ocean air
say Carbon goes round between the air, living things, the sea and the ground. Burning fuel adds more to the air.
title The carbon cycle
link "Carbon dioxide in the air" -> "Plants" "photosynthesis" green
link "Plants" -> "Animals" "eaten"
link "Animals" -> "Carbon dioxide in the air" "breathing"
link "Animals" -> "Soil and fuel" "decay"
link "Soil and fuel" -> "Carbon dioxide in the air" "burning" red

# nitrogen cycle : bacteria soil plants nitrate air
say Plants cannot use nitrogen from the air. Bacteria turn it into nitrates that roots can take in.
title The nitrogen cycle
cycle "Nitrogen in the air" -> "Bacteria fix it in the soil" -> "Plants take in nitrates" -> "Animals eat plants" -> "Waste and dead things rot" -> "Other bacteria release nitrogen"

# butterfly life cycle | life cycle of a butterfly | butterfly : caterpillar egg chrysalis metamorphosis
say A caterpillar takes itself apart inside the chrysalis and is rebuilt as a butterfly.
title The life of a butterfly
cycle "Egg" yellow -> "Caterpillar" green -> "Chrysalis" brown -> "Butterfly" orange

# frog life cycle | life cycle of a frog | frog : tadpole spawn froglet amphibian
say A tadpole breathes with gills in the water. As it grows legs, it also grows lungs.
title The life of a frog
cycle "Frogspawn" -> "Tadpole with gills" -> "Tadpole with legs" -> "Froglet with lungs" -> "Adult frog"

# predator and prey | lotka volterra | foxes and rabbits : population cycle ecology
say More rabbits mean more foxes, and more foxes mean fewer rabbits. The foxes always follow a little later.
title Rabbits and foxes
plot 50 + 30*sin(x) from 0 to 20 blue "rabbits"
plot 30 + 15*sin(x - 1.4) from 0 to 20 red "foxes"
axes "years" "how many"

# vaccine | how a vaccine works | immune system | immunity : antibody virus antigen memory cell
say A vaccine shows your body a harmless piece of a germ, so that it is ready for the real one.
title How a vaccine works
steps "A harmless piece of the germ goes in" -> "White blood cells notice it" -> "They make antibodies that fit it" -> "Memory cells stay for years" -> "The real germ is beaten quickly" green
"""

internal const val READY_SPACE = """
# saturn | rings of saturn | saturn's rings : planet ring ice moon
say Saturn’s rings are pieces of ice and rock. They are very wide, but mostly only tens of metres thick.
title Saturn
space tilt 20
ball 0, 0, 0, 1.8 yellow
repeat k from 0 to 10: ring 0, 0, 0, 2.3 + 0.13*k orange
repeat k from 0 to 5: ring 0, 0, 0, 3.8 + 0.12*k grey
ball 5.4*cos(0.6*t), 5.4*sin(0.6*t), 0, 0.16 grey "Moon"
note 2.6, -3.2, -0.5 "Rings"

# seasons | why there are seasons | reason for the seasons | what causes the seasons : earth tilt sun summer winter axis
say The Earth’s axis leans the same way all year. Where it leans towards the Sun, it is summer.
title Why we have seasons
space tilt 25
ball 0, 0, 0, 1 yellow "Sun"
ring 0, 0, 0, 5 quiet dashed
repeat k from 0 to 3: ball 5*cos(k*pi/2), 5*sin(k*pi/2), 0, 0.6 blue
repeat k from 0 to 3: line 5*cos(k*pi/2) + 0.45, 5*sin(k*pi/2), -1.05, 5*cos(k*pi/2) - 0.45, 5*sin(k*pi/2), 1.05 red thick
note 5, 0, 1.7 "June: northern summer"
note -5, 0, 1.7 "December: northern winter"
note 0, 5, 1.7 "September"
note 0, -5, 1.7 "March"

# phases of the moon | moon phases | lunar phases : new full crescent quarter month
say We see the lit half of the Moon from a different side each night. That takes 29½ days to come round.
title The phases of the Moon
cycle "New moon" -> "Waxing crescent" -> "First quarter" -> "Waxing gibbous" -> "Full moon" yellow -> "Waning gibbous" -> "Last quarter" -> "Waning crescent"

# solar eclipse | eclipse of the sun | eclipse : moon shadow sun total
say The Moon comes between the Sun and the Earth, and its shadow falls on a small part of the Earth.
title A solar eclipse
space tilt 12 turn 10
ball -6, 0, 0, 1.6 yellow "Sun"
ball 2, 0, 0, 0.42 grey "Moon"
ball 5.5, 0, 0, 1 blue "Earth"
line -6, 0, 1.6, 4.6, 0, 0.12 orange thin
line -6, 0, -1.6, 4.6, 0, -0.12 orange thin
ball 4.55, 0, 0, 0.16 black "Shadow"

# lunar eclipse | eclipse of the moon | blood moon : earth shadow full moon red
say The Earth comes between the Sun and the Moon. Light bent through our air turns the Moon red.
title A lunar eclipse
space tilt 12 turn 10
ball -6, 0, 0, 1.6 yellow "Sun"
ball 1.5, 0, 0, 1 blue "Earth"
ball 5, 0, 0, 0.42 red "Moon"
line -6, 0, 1.6, 6.5, 0, 0.6 orange thin
line -6, 0, -1.6, 6.5, 0, -0.6 orange thin

# galaxy | milky way | spiral galaxy : star arms sun hole centre
say Our galaxy is a disc of 100 to 400 billion stars. The Sun is about halfway out from the middle.
title The Milky Way
space tilt 40 spin
ball 0, 0, 0, 0.7 yellow
repeat i from 1 to 90: ball (0.7 + i/22)*cos(i/14) + 0.35*(random(i) - 0.5), (0.7 + i/22)*sin(i/14) + 0.35*(random(i + 200) - 0.5), 0.3*(random(i + 400) - 0.5), 0.07 blue
repeat i from 1 to 90: ball -(0.7 + i/22)*cos(i/14) + 0.35*(random(i + 600) - 0.5), -(0.7 + i/22)*sin(i/14) + 0.35*(random(i + 800) - 0.5), 0.3*(random(i + 900) - 0.5), 0.07 purple
ball 2.6*cos(2.99), 2.6*sin(2.99), 0, 0.13 red "Sun"

# life cycle of a star | star life cycle | how stars die : nebula red giant white dwarf supernova black hole neutron
say What a star becomes at the end depends on how heavy it was at the start.
title The life of a star
link "Cloud of gas" -> "Young star"
link "Young star" -> "Star like the Sun" "lighter"
link "Young star" -> "Massive star" "heavier"
link "Star like the Sun" -> "Red giant" red
link "Red giant" -> "White dwarf"
link "Massive star" -> "Red supergiant" red
link "Red supergiant" -> "Supernova" orange
link "Supernova" -> "Neutron star or black hole"

# kepler's laws | keplers laws | elliptical orbit | planetary orbit : ellipse planet area faster nearer sun
say A planet moves along an ellipse, and goes faster when it is nearer the Sun.
title Kepler’s ellipse
slider c 0 to 0.8 start 0.6 "How stretched"
let m = mod(t, 2*pi)
let u1 = m + c*sin(m + c*sin(m + c*sin(m)))
let u = u1 - (u1 - c*sin(u1) - m)/(1 - c*cos(u1))
curve 4*cos(s), 4*sqrt(1 - c^2)*sin(s) for s from 0 to 2*pi quiet
circle 4*c, 0, 0.45 yellow "Sun"
circle 4*cos(u), 4*sqrt(1 - c^2)*sin(u), 0.2 blue "Planet"
line 4*c, 0, 4*cos(u), 4*sqrt(1 - c^2)*sin(u) quiet dashed
flat

# size of the planets | planet sizes | planets by size : diameter compare jupiter earth
say Eleven Earths would fit side by side across Jupiter.
title How wide the planets are
bars "Mercury" 4.9 grey, "Venus" 12.1 orange, "Earth" 12.8 blue, "Mars" 6.8 red, "Jupiter" 143 brown, "Saturn" 120.5 yellow, "Uranus" 51.1 teal, "Neptune" 49.5 blue "thousand km"

# distance of the planets | distances from the sun | how far the planets are : astronomical unit
say Neptune is thirty times further from the Sun than we are.
title Distance from the Sun
bars "Mercury" 0.39, "Venus" 0.72, "Earth" 1 blue, "Mars" 1.52 red, "Jupiter" 5.2, "Saturn" 9.6, "Uranus" 19.2, "Neptune" 30 "× Earth’s"

# satellite orbit | geostationary orbit | how satellites stay up : gravity fall round speed
say A satellite is always falling, but it moves sideways so fast that it keeps missing the Earth.
title A satellite
space tilt 25
ball 0, 0, 0, 1.9 blue "Earth"
ring 0, 0, 0, 4 quiet dashed
box 4*cos(t), 4*sin(t), 0, 0.4, 0.4, 0.4 grey
box 4*cos(t), 4*sin(t), 0.55, 0.3, 0.1, 0.5 orange
box 4*cos(t), 4*sin(t), -0.55, 0.3, 0.1, 0.5 orange
arrow 4*cos(t), 4*sin(t), 0, 4*cos(t) - 1.6*sin(t), 4*sin(t) + 1.6*cos(t), 0 green "Speed"
arrow 4*cos(t), 4*sin(t), 0, 2.7*cos(t), 2.7*sin(t), 0 red "Gravity"

# volcano | how a volcano works | how volcanoes erupt : magma lava eruption vent crust
say Hot rock rises because it is lighter. Gas in it makes it burst out of the top.
title A volcano
polygon -7, 0, -1, 5, 1, 5, 7, 0 brown
box 0, -1, 16, 2 grey
ellipse 0, -2.6, 3.6, 1.2 red "Magma"
box 0, 1.7, 0.8, 6.6 orange
repeat k from 0 to 14: circle (random(k) - 0.5)*5*mod(t/2 + k/15, 1), 5 + 9*mod(t/2 + k/15, 1) - 8*mod(t/2 + k/15, 1)^2, 0.2 red
polygon 1, 5, 0.3, 5, 3.4, 2.2, 3.9, 2.6 red
text 5.6, 3.2 "Lava"
text -2, 3.2 "Vent"

# plate tectonics | tectonic plates | plate boundaries : earthquake mountain crust ridge subduction
say The plates move a few centimetres a year, about as fast as your nails grow.
title Where plates meet
compare "They" "What happens" "Example"
row "Move apart" "New crust forms" "The mid-Atlantic ridge"
row "Collide, sea under land" "Volcanoes and deep trenches" "The Andes"
row "Collide, land and land" "Mountains fold up" "The Himalayas"
row "Slide past" "Earthquakes" "The San Andreas fault"

# subduction | subduction zone : plate ocean trench volcano magma sink
say The heavier sea floor sinks under the land. Water from it melts the rock above, and that feeds volcanoes.
title Subduction
box -4, 1.6, 8, 0.9 blue faint "Sea"
polygon -8, 1.2, -0.5, 1.2, 4.5, -4, 3.3, -4.6, -1, 0.1, -8, 0.1 grey
polygon -0.3, 1.2, 0.8, 2.2, 8, 2.2, 8, -0.4, 1.6, -0.4 brown
polygon 3.4, 2.2, 4.4, 4, 5.4, 2.2 red
line 4.2, -2.8, 4.4, 3.8 orange thick
arrow -7, 0.6, -4, 0.6 white
text -5, -0.6 "Ocean plate"
text 6.4, 0.8 "Land plate"
text 6, 4 "Volcano"

# rock cycle : igneous sedimentary metamorphic magma heat pressure
say Over millions of years, any rock can turn into any other kind.
title The rock cycle
link "Magma" red -> "Igneous rock" "cools"
link "Igneous rock" -> "Sediment" "wears away"
link "Sediment" -> "Sedimentary rock" "pressed together"
link "Sedimentary rock" -> "Metamorphic rock" "heat and pressure"
link "Metamorphic rock" -> "Magma" "melts"

# greenhouse effect | global warming | how the greenhouse effect works : climate carbon dioxide heat atmosphere sun
say Sunlight comes in, but part of the heat going out is caught by gases in the air. More gas catches more heat.
title The greenhouse effect
box 0, -3.5, 14, 1.4 green "Ground"
box 0, 1.4, 14, 0.8 teal faint "Greenhouse gases"
circle -6, 5, 0.9 yellow "Sun"
arrow -5.2, 4.2, -3, -2.7 yellow thick
arrow -1.5, -2.7, 0.3, 4.6 red
arrow 1.8, -2.7, 3, 1 red
arrow 3.2, 1, 4.6, -2.6 red thick
text 0.9, 5 "Some heat escapes"
text 5.3, -0.6 "Some comes back"
flat

# layers of the atmosphere | atmosphere : troposphere stratosphere mesosphere thermosphere height air
say All our weather is in the lowest layer. The ozone that shields us is in the one above it.
title The layers of the atmosphere
compare "Layer" "Height" "There you find"
row "Exosphere" "Over 700 km" "Almost nothing"
row "Thermosphere" "85 to 700 km" "Northern lights, the space station"
row "Mesosphere" "50 to 85 km" "Shooting stars burning up"
row "Stratosphere" "12 to 50 km" "Ozone, passenger jets at the bottom"
row "Troposphere" "0 to 12 km" "Weather, and us"

# tornado | how a tornado forms : wind storm spin funnel
say Warm wet air rises through a turning storm. The spin tightens and speeds up, like a skater pulling in their arms.
title A tornado
space tilt 10
repeat k from 0 to 26: ring 0.25*sin(k/5 + t), 0.25*cos(k/5 + t), k/5, 0.35 + 0.004*k^2 grey
repeat k from 0 to 26: ball (0.35 + 0.004*k^2)*cos(5*t + k) + 0.25*sin(k/5 + t), (0.35 + 0.004*k^2)*sin(5*t + k) + 0.25*cos(k/5 + t), k/5, 0.09 brown
disc 0, 0, -0.1, 4 green

# hurricane | cyclone | how a hurricane forms : storm eye sea wind warm typhoon
say Warm sea water feeds it, and the turning Earth makes it spin. In the eye it is almost calm.
title How a hurricane grows
cycle "Sun warms the sea above 26 °C" orange -> "Wet air rises" -> "Vapour turns to cloud and gives off heat" red -> "Pressure falls, so more air rushes in" -> "The Earth’s turning makes it spin"

# rainbow | how a rainbow forms : light raindrop sun colours refraction
say Sunlight bends into each drop, bounces off its back, and comes out split into colours, at about 42 degrees.
title A rainbow
arc 0, 0, 6, 0, pi red thick
arc 0, 0, 5.65, 0, pi orange thick
arc 0, 0, 5.3, 0, pi yellow thick
arc 0, 0, 4.95, 0, pi green thick
arc 0, 0, 4.6, 0, pi blue thick
arc 0, 0, 4.25, 0, pi purple thick
box 0, -0.6, 15, 1.2 green
cloud 5.8, 0.6, 2.4
cloud -5.8, 0.6, 2.4

# lightning | how lightning works | thunder and lightning : storm cloud charge electric spark
say Ice rubbing together charges the cloud. When the charge is strong enough, it leaps to the ground.
title Lightning
ellipse 0, 5, 4.4, 1.3 grey
repeat k from -3 to 3: text 1.1*k, 5.5 "+" red
repeat k from -3 to 3: text 1.1*k, 4.3 "−" blue
box 0, -0.5, 14, 1 green
line 0.5, 3.8, -0.4, 2.6, 0.5, 2.3, -0.5, 0.9, 0.4, 0.8, -0.1, 0 yellow thick when mod(t, 2) < 0.5
repeat k from -3 to 3: text 1.6*k, 0.3 "+" red

# latitude and longitude | globe : lines earth map equator meridian
say Latitude says how far north or south you are. Longitude says how far east or west.
title Latitude and longitude
space tilt 20 turn 20
ball 0, 0, 0, 2.95 blue
repeat k from -2 to 2: ring 0, 0, 3*sin(k*30 deg), 3*cos(k*30 deg) orange
repeat k from 0 to 5: curve 3*cos(s)*cos(k*30 deg), 3*cos(s)*sin(k*30 deg), 3*sin(s) for s from 0 to 2*pi green
note 3.4, 0, 0 "Equator" orange
note 0, 0, 3.6 "North Pole"

# earth's magnetic field | magnetic field of the earth : compass core pole aurora solar wind
say Moving iron in the outer core makes the field. It turns away most of the wind of particles from the Sun.
title The Earth’s magnetic field
space tilt 12
ball 0, 0, 0, 1 blue "Earth"
repeat a from 0 to 5: curve 5*sin(s)^3*cos(a*pi/3), 5*sin(s)^3*sin(a*pi/3), 5*sin(s)^2*cos(s) for s from 0.47 to pi - 0.47 orange
repeat a from 0 to 5: curve 2.8*sin(s)^3*cos(a*pi/3 + 0.5), 2.8*sin(s)^3*sin(a*pi/3 + 0.5), 2.8*sin(s)^2*cos(s) for s from 0.65 to pi - 0.65 orange thin
line 0.2, 0, 1.6, -0.2, 0, -1.6 red thick
"""
