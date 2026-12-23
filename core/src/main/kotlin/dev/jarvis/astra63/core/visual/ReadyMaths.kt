package dev.jarvis.astra63.core.visual

// Ready-made pictures for Probability 1, Analysis 1, and Sets and Numbers. Library.kt says how they are written.

internal const val READY_PROBABILITY = """
# conditional probability | bayes picture | probability of a given b : given event condition reduced sample space
say Once you know that B happened, only B is left. The chance of A is then the share of B that A covers.
title Conditional probability
slider both 0.02 to 0.3 start 0.12 "P(A and B)"
slider b 0.3 to 0.6 start 0.4 "P(B)"
box 5, 2.5, 10, 5 outline
text 7.5, 5.5 "Everything"
box 10*b/2, 2.5, 10*b, 5 blue faint
text 10*b/2, 4.4 "B" blue
box 5*b, 2.5*both/b, 10*b, 5*both/b red "A and B"
readout "P(A given B)" both/b
flat

# bayes theorem | bayes' theorem | bayes rule | medical test | false positives : test disease conditional posterior prior
say Out of 1,000 people, most positive results can come from healthy people when the illness is rare.
title Bayes’ theorem with 1,000 people
slider ill 1 to 200 start 10 "Ill, out of 1,000"
slider hit 50 to 100 start 90 "Ill people found" "%"
slider wrong 0 to 20 start 9 "Healthy people wrongly found" "%"
bars "Ill and positive" ill*hit/100 red, "Ill, missed" ill*(1 - hit/100) orange, "Healthy but positive" (1000 - ill)*wrong/100 blue
readout "Chance of being ill after a positive test" 100*ill*hit/(ill*hit + (1000 - ill)*wrong) "%"

# law of total probability | total probability | partition : cases add up conditional
say Split everything into cases that do not overlap. Weigh the chance of A in each case, and add them up.
title The law of total probability
link "Everything" -> "Case B₁" "P(B₁)"
link "Everything" -> "Case B₂" "P(B₂)"
link "Everything" -> "Case B₃" "P(B₃)"
link "Case B₁" -> "A happens" "P(A | B₁)"
link "Case B₂" -> "A happens" "P(A | B₂)"
link "Case B₃" -> "A happens" "P(A | B₃)"

# independent events | independence : multiply product probability area
say When A and B are independent, the overlap is exactly P(A) times P(B), like the area of a rectangle.
title Independent events
slider a 0.1 to 0.9 start 0.6 "P(A)"
slider b 0.1 to 0.9 start 0.5 "P(B)"
box 3, 3, 6, 6 outline
box 3*a, 3, 6*a, 6 blue faint
box 3, 3*b, 6, 6*b orange faint
box 3*a, 3*b, 6*a, 6*b purple
text 3*a, 6.5 "A" blue
text -0.5, 3*b "B" orange
readout "P(A and B)" a*b
flat

# inclusion exclusion | inclusion-exclusion | addition rule | probability of a or b : union overlap twice
say Adding P(A) and P(B) counts the overlap twice, so take it away once.
title P(A or B)
slider a 0.2 to 0.6 start 0.5 "P(A)"
slider b 0.2 to 0.6 start 0.4 "P(B)"
slider both 0 to 0.2 start 0.15 "P(A and B)"
bars "A only" a - both blue, "Both" both purple, "B only" b - both red, "Neither" 1 - a - b + both grey
readout "P(A or B)" a + b - both

# complement | complement of an event : not happen opposite probability
say Either A happens or it does not, so the two chances add up to 1.
title The complement
slider p 0 to 1 start 0.3 "P(A)"
pie "A" p, "Not A" 1 - p
readout "P(not A)" 1 - p

# sum of two dice | two dice | rolling two dice | total of two dice : roll distribution seven
say Seven is the likeliest total, because six of the 36 pairs make it.
title The total of two dice
bars "2" 1, "3" 2, "4" 3, "5" 4, "6" 5, "7" 6 orange, "8" 5, "9" 4, "10" 3, "11" 2, "12" 1 "of 36"

# sample space of two dice | sample space | outcomes of two dice : pairs grid 36
say Each square is one of the 36 equally likely results. The orange ones add up to your total.
title Two dice
slider total 2 to 12 start 7 "Total"
repeat i from 1 to 6: repeat j from 1 to 6: box i, j, 0.9, 0.9 blue faint
repeat i from 1 to 6: repeat j from 1 to 6: box i, j, 0.9, 0.9 orange when i + j == total
repeat i from 1 to 6: repeat j from 1 to 6: text i, j "{i + j}"
repeat i from 1 to 6: text i, 0.1 "{i}" quiet
repeat i from 1 to 6: text 0.1, i "{i}" quiet
readout "Ways, out of 36" 6 - abs(total - 7)
flat

# birthday problem | birthday paradox | shared birthday : coincidence people same room
say With only 23 people, the chance that two share a birthday is already more than a half.
title The birthday problem
slider n 2 to 60 start 23 "People"
plot 1 - exp(-x*(x - 1)/730) from 1 to 60 blue
plot 0.5 from 1 to 60 quiet dashed
circle n, 1 - exp(-n*(n - 1)/730) red
axes "people" "chance of a shared birthday"
readout "Exact chance" 100*(1 - product(k, 0, n - 1, 1 - k/365)) "%"

# geometric distribution | waiting for the first success : until first heads trials wait
say The first try is always the likeliest place for the first success, and each later one is less likely by the same factor.
title The geometric distribution
slider p 0.05 to 0.9 start 0.3 "Chance each time"
bars p*(1 - p)^(k - 1) for k from 1 to 15
axes "try" "chance"
readout "Average wait" 1/p "tries"

# poisson distribution | poisson : rare events count rate arrivals
say This is the chance of each number of events when they happen at random, at a steady average rate.
title The Poisson distribution
slider rate 0.5 to 12 start 4 "Average number"
bars poisson(k, rate) for k from 0 to 20

# poisson approximation | poisson approximates binomial | binomial and poisson : limit rare many trials law of rare events
say With many tries and a small chance, the binomial in blue is almost the same as the Poisson in orange.
title Binomial and Poisson
slider n 10 to 200 start 20 "Tries"
slider mean 1 to 8 start 4 "Average"
points k, binomial(k, n, mean/n) for k from 0 to 15 blue
points k, poisson(k, mean) for k from 0 to 15 orange
axes "count" "chance"
readout "Chance each time" mean/n

# uniform distribution | continuous uniform : flat equal density
say Every value between a and b is equally likely, so the density is flat and its area is 1.
title The uniform distribution
slider a 0 to 4 start 1 "a"
slider b 5 to 10 start 6 "b"
plot if(x >= a and x <= b, 1/(b - a), 0) from -1 to 11 blue
shade if(x >= a and x <= b, 1/(b - a), 0) from a to b
readout "Average" (a + b)/2
readout "Variance" (b - a)^2/12

# exponential waiting time | memoryless | memoryless property : wait lack memory exponential distribution
say However long you have waited already, the rest of the wait has the same shape. That is what memoryless means.
title No memory of the wait
slider s 0 to 4 start 1.5 "Waited already"
plot exp(-x) from 0 to 8 quiet "at the start"
plot exp(-(x - s)) from s to 8 blue "after waiting"
shade exp(-(x - s)) from s to 8
axes "time" "chance of still waiting"

# cumulative distribution function | cdf | distribution function : pdf density area up to
say The height of the orange curve is the blue area so far.
title Density and distribution function
slider x0 -3 to 3 start 0.8 "x"
plot normal(x, 0, 1) from -4 to 4 blue "density f"
shade normal(x, 0, 1) from -4 to x0
plot 1/(1 + exp(-0.07056*x^3 - 1.5976*x)) from -4 to 4 orange "F(x)"
circle x0, 1/(1 + exp(-0.07056*x0^3 - 1.5976*x0)) red
readout "P(X ≤ x)" 1/(1 + exp(-0.07056*x0^3 - 1.5976*x0))

# discrete cdf | cdf of a die | step function cdf : jump staircase distribution function
say The distribution function of a fair die climbs by a sixth at each whole number.
title The distribution function of a die
repeat i from 0 to 6: line i, i/6, i + 1, i/6 blue thick
repeat i from 1 to 6: line i, (i - 1)/6, i, i/6 quiet dashed
repeat i from 1 to 6: circle i, i/6, 0.07 blue
view 0 to 7, 0 to 1.1
axes "x" "P(X ≤ x)"

# expected value | expectation | mean as a balance point : average centre of mass balance
say The expected value is the point where the weights balance.
title The expected value balances
slider p 0.05 to 0.85 start 0.3 "Weight at 6"
let m = 1*(0.9 - p) + 3*0.1 + 6*p
line 0, 0, 7, 0 thick
box 1, 1.5*(0.9 - p), 0.7, 3*(0.9 - p) blue
box 3, 0.15, 0.7, 0.3 blue
box 6, 1.5*p, 0.7, 3*p blue
polygon m, 0, m - 0.35, -0.7, m + 0.35, -0.7 orange
text 1, -0.4 "1"
text 3, -0.4 "3"
text 6, -0.4 "6"
readout "Expected value" m
flat

# variance | standard deviation | variance and spread : spread deviation squared mean wide narrow
say Both curves have the same mean. A larger standard deviation spreads the values out.
title Spread
slider sd 0.5 to 3 start 2 "Standard deviation"
plot normal(x, 0, 1) from -8 to 8 quiet "sd 1"
plot normal(x, 0, sd) from -8 to 8 blue "yours"
shade normal(x, 0, sd) from -sd to sd
readout "Variance" sd^2

# 68 95 99.7 rule | empirical rule | three sigma rule : normal standard deviations percent within
say About 68% of values lie within one standard deviation, 95% within two, and 99.7% within three.
title 68, 95, 99.7
plot normal(x, 0, 1) from -4 to 4 blue
shade normal(x, 0, 1) from -3 to 3 teal
shade normal(x, 0, 1) from -2 to 2 blue
shade normal(x, 0, 1) from -1 to 1 purple
line -1, 0, -1, 0.242 quiet dashed
line 1, 0, 1, 0.242 quiet dashed
text 0, 0.15 "68%"
axes "standard deviations from the mean" ""

# central limit theorem | clt : average sums normal bell dice samples
say Add up more dice, and the shape of the total closes in on a bell curve, whatever one die looks like.
title The central limit theorem
slider n 1 to 12 start 3 "Dice added up"
let m = 3.5*n
let s = sqrt(35*n/12)
points k, sum(j, 0, floor((k - n)/6), (-1)^j*choose(n, j)*choose(k - 6*j - 1, n - 1))/6^n for k from n to 6*n blue
plot normal(x, m, s) from n - 1 to 6*n + 1 orange
axes "total" "chance"

# markov inequality | markov's inequality : bound tail mean nonnegative
say For a quantity that is never negative, the chance of reaching a is at most the mean divided by a.
title Markov’s inequality
slider a 1 to 8 start 3 "a"
plot min(1, 1/x) from 0.2 to 9 orange "bound: mean / a"
plot exp(-x) from 0 to 9 blue "true chance, exponential"
circle a, min(1, 1/a) orange
circle a, exp(-a) blue
readout "Bound" min(1, 1/a)
readout "Truth" exp(-a)

# chebyshev inequality | chebyshev's inequality | chebyshev : bound variance standard deviations tail
say At most 1 in k squared of the values lie more than k standard deviations from the mean, for any distribution.
title Chebyshev’s inequality
slider k 1 to 5 start 2 "Standard deviations, k"
plot 1/x^2 from 1 to 6 orange "bound: 1/k²"
plot 2/(1 + exp(0.07056*x^3 + 1.5976*x)) from 0 to 6 blue "true for a normal"
circle k, 1/k^2 red
readout "At most" 100/k^2 "%"

# covariance | positive and negative correlation | correlation coefficient : scatter joint two variables rho
say Slide the correlation from −1 to 1, and watch the cloud lean.
title Correlation
slider r -1 to 1 start 0.7 "Correlation"
repeat i from 1 to 120: circle 1.6*(random(i) + random(i + 300) + random(i + 600) - 1.5), r*1.6*(random(i) + random(i + 300) + random(i + 600) - 1.5) + sqrt(1 - r^2)*1.6*(random(i + 900) + random(i + 1200) + random(i + 1500) - 1.5), 0.04 blue
view -2.6 to 2.6, -2.6 to 2.6
axes "X" "Y"

# joint density | bivariate normal | joint distribution : two variables surface normal 3d
say The height shows how likely each pair of values is. The correlation stretches the hill along a slope.
title A joint density
slider r -0.9 to 0.9 start 0.5 "Correlation"
surface exp(-(x^2 - 2*r*x*y + y^2)/(2*(1 - r^2)))/(2*pi*sqrt(1 - r^2)) from -3 to 3

# monty hall | monty hall problem : door goat car switch
say Your first pick is right one time in three. So switching wins two times in three.
title The Monty Hall problem
link "Pick a door" -> "Car behind it" "1/3" green
link "Pick a door" -> "Goat behind it" "2/3" red
link "Car behind it" -> "Switching loses"
link "Car behind it" -> "Staying wins"
link "Goat behind it" -> "Switching wins"
link "Goat behind it" -> "Staying loses"

# gambler's ruin | gamblers ruin : bet money broke random walk fair win probability
say Even a tiny edge for the house makes it much less likely that you reach the goal.
title Gambler’s ruin
slider p 0.4 to 0.6 start 0.48 "Chance to win each bet"
slider n 10 to 100 start 50 "Goal" "£"
let q = (1 - p)/p + 0.0000001
plot (1 - q^x)/(1 - q^n) from 0 to n blue
axes "money at the start (£)" "chance to reach the goal"

# permutations and combinations | permutations | combinations | n choose r : arrange order choose count factorial
say Permutations care about order and combinations do not, so there are r factorial times as many permutations.
title Choosing r things from n
slider n 1 to 10 start 5 "n"
slider r 0 to 10 start 3 "r"
compare "" "Order matters" "Order does not"
row "Name" "Permutations" "Combinations"
row "Formula" "n! / (n − r)!" "n! / (r! (n − r)!)"
row "How many" "{choose(n, r)*fact(r)}" "{choose(n, r)}"

# hypergeometric distribution | drawing without replacement | without replacement : cards balls urn sample finite
say Balls that are not put back change the chances of the next draw. This counts the red ones that you get.
title Drawing without putting back
slider red 1 to 20 start 8 "Red balls, out of 20"
slider n 1 to 10 start 5 "Balls drawn"
bars choose(red, k)*choose(20 - red, n - k)/choose(20, n) for k from 0 to n
readout "Average number of red" n*red/20

# negative binomial distribution | waiting for the third success : wait r successes trials
say This is the chance that the r-th success comes on each try.
title Waiting for several successes
slider r 1 to 5 start 3 "Successes"
slider p 0.2 to 0.8 start 0.5 "Chance each time"
bars if(k < r, 0, choose(k - 1, r - 1)*p^r*(1 - p)^(k - r)) for k from 1 to 18

# markov chain | markov chains : states transition weather random sunny rainy
say Tomorrow depends only on today. The numbers are the chances of moving between the two states.
title A Markov chain
link "Sunny" -> "Rainy" "0.2"
link "Rainy" -> "Sunny" "0.5"
link "Sunny" -> "Sunny" "0.8"
link "Rainy" -> "Rainy" "0.5"

# probability density function | density | area is probability : pdf continuous between
say For a continuous quantity, a chance is an area under the density, never a height.
title A chance is an area
slider a -3 to 0 start -1 "From"
slider b 0 to 3 start 1.5 "To"
plot normal(x, 0, 1) from -4 to 4 blue
shade normal(x, 0, 1) from a to b
readout "P(a < X < b)" 1/(1 + exp(-0.07056*b^3 - 1.5976*b)) - 1/(1 + exp(-0.07056*a^3 - 1.5976*a))

# gamma distribution : waiting shape rate several events sum exponential
say Adding up k separate exponential waits gives this shape. With more of them it looks like a bell.
title The gamma distribution
slider k 1 to 10 start 3 "Waits added up"
slider rate 0.5 to 2 start 1 "Rate"
plot rate^k*x^(k - 1)*exp(-rate*x)/fact(k - 1) from 0.001 to 20 blue
readout "Average" k/rate

# beta distribution : unknown probability prior proportion bayesian
say The beta distribution shows how sure you are about an unknown chance. More data makes it narrower.
title The beta distribution
slider a 1 to 20 start 4 "Successes + 1"
slider b 1 to 20 start 3 "Failures + 1"
plot fact(a + b - 1)/(fact(a - 1)*fact(b - 1))*x^(a - 1)*(1 - x)^(b - 1) from 0 to 1 blue
readout "Average" a/(a + b)

# galton board | quincunx | bean machine : balls pegs bell binomial fall
say Each ball bounces left or right at every peg. Most end up near the middle.
title A Galton board
repeat i from 0 to 7: repeat j from 0 to i: circle j - i/2, 13.5 - i, 0.12 grey
repeat k from 0 to 8: box k - 4, choose(8, k)/28, 0.8, choose(8, k)/14 blue
repeat b from 1 to 5: circle walk(mod(1.4*t + 1.7*b, 9), b + floor((1.4*t + 1.7*b)/9))/2, 14.2 - mod(1.4*t + 1.7*b, 9), 0.17 red
"""

internal const val READY_ANALYSIS = """
# limit of a sequence | convergent sequence | epsilon n definition | epsilon n | convergence of a sequence : converge tends epsilon tail
say However thin you make the band, from some point on every term stays inside it.
title aₙ = 1 + (−1)ⁿ/n tends to 1
slider eps 0.05 to 0.8 start 0.25 "ε"
shade 1 - eps, 1 + eps from 0 to 30 orange
plot 1 from 0 to 30 quiet dashed
points n, 1 + (-1)^n/n for n from 1 to 30 blue
line 1/eps, 0, 1/eps, 2 red dashed
axes "n" "aₙ"
readout "N" floor(1/eps)

# epsilon delta | epsilon delta definition | epsilon-delta | limit of a function : continuity limit definition close
say Pick any ε for the height. Then there is a δ so that every x within δ of 1 lands inside the band.
title ε and δ for x² at 1
slider eps 0.1 to 0.9 start 0.5 "ε"
let d = sqrt(1 + eps) - 1
plot x^2 from 0 to 2 blue
shade 1 - eps, 1 + eps from 0 to 2 orange
line 1 - d, 0, 1 - d, (1 - d)^2 green dashed
line 1 + d, 0, 1 + d, (1 + d)^2 green dashed
circle 1, 1 red
readout "δ that works" d

# bounded monotone sequence | monotone convergence | monotone convergence theorem | monotone sequence : increasing bounded above supremum
say A sequence that only climbs and never passes a ceiling must close in on its least upper bound.
title Increasing and bounded
points n, 2 - 2/n for n from 1 to 30 blue
plot 2 from 0 to 30 red dashed "least upper bound"
axes "n" "aₙ"

# bolzano weierstrass | bolzano weierstrass theorem | bolzano-weierstrass : bounded subsequence convergent
say The whole sequence keeps jumping. But it is bounded, so some subsequence converges, such as the even terms in red.
title Bolzano–Weierstrass
points 2*n - 1, -1 + 1/(2*n - 1) for n from 1 to 15 blue
points 2*n, 1 - 1/(2*n) for n from 1 to 15 red
plot 1 from 0 to 30 quiet dashed
plot -1 from 0 to 30 quiet dashed
axes "n" "aₙ"

# cauchy sequence | cauchy sequences : close together terms complete
say In a Cauchy sequence the terms get as close to each other as you like, once you go far enough along.
title A Cauchy sequence
slider m 1 to 25 start 6 "From term"
points n, 1 + cos(2*n)/n for n from 1 to 30 blue
shade 1 - 1/m, 1 + 1/m from m to 30 orange
axes "n" "aₙ"
readout "Terms after this differ by at most" 2/m

# geometric series | sum of a geometric series | infinite geometric series : ratio converge powers partial sums
say Each step covers half of what is left, so the total never passes 1.
title ½ + ¼ + ⅛ + … = 1
box 0.5, 1, 1, 2 blue "1/2"
box 1.5, 0.5, 1, 1 orange "1/4"
box 1.25, 1.5, 0.5, 1 green "1/8"
box 1.75, 1.25, 0.5, 0.5 purple
box 1.625, 1.75, 0.25, 0.5 red
box 1.875, 1.625, 0.25, 0.25 yellow
box 1, 1, 2, 2 outline
flat

# harmonic series | harmonic series diverges : diverge log slowly infinite sum
say The harmonic series grows without end, but very slowly, much like the natural logarithm.
title 1 + 1/2 + 1/3 + …
slider n 2 to 60 start 20 "Terms"
points k, sum(i, 1, k, 1/i) for k from 1 to n blue
plot ln(x) + 0.5772 from 1 to n orange
axes "terms" "total"
readout "Total" sum(i, 1, n, 1/i)

# basel problem | sum of 1/n^2 : squares pi series converge
say The sum of one over the squares creeps up to π²/6.
title 1 + 1/4 + 1/9 + … = π²/6
points k, sum(i, 1, k, 1/i^2) for k from 1 to 40 blue
plot pi^2/6 from 0 to 40 red dashed "π²/6"
axes "terms" "total"

# alternating series | alternating harmonic series | leibniz test : signs converge conditional
say The totals jump over the limit and back, by less each time, and close in on ln 2.
title 1 − 1/2 + 1/3 − 1/4 + …
trend sum(i, 1, k, (-1)^(i + 1)/i) for k from 1 to 24
axes "terms" "total"

# absolute and conditional convergence | absolute convergence : series compare absolutely conditionally
say A series converges absolutely when it still converges with every sign made positive.
title Absolute and conditional convergence
compare "" "Absolute" "Conditional"
row "Example" "1 − 1/4 + 1/9 − …" "1 − 1/2 + 1/3 − …"
row "With all signs +" "Converges" "Diverges"
row "Changing the order" "Same total" "Can give any total"

# convergence tests | tests for convergence | series tests : ratio root comparison integral
say Try these from the top. The first one that fits usually settles it.
title Does the series converge?
steps "Do the terms tend to 0? If not, it diverges" -> "Powers or factorials? Use the ratio test" -> "Signs alternate and shrink? Use the alternating test" -> "Looks like 1/nᵖ? Compare: it converges only for p > 1" -> "Decreasing function? Try the integral test"

# squeeze theorem | sandwich theorem | sandwich rule : between bounds limit oscillate
say The blue curve is trapped between two curves that both reach 0, so it must reach 0 too.
title The squeeze theorem
plot x^2*sin(1/x) from -0.5 to 0.5 blue "x² sin(1/x)"
plot x^2 from -0.5 to 0.5 orange "x²"
plot -x^2 from -0.5 to 0.5 orange "−x²"

# intermediate value theorem | ivt : continuous crosses root between values
say A continuous curve that starts below a height and ends above it must cross it somewhere.
title The intermediate value theorem
slider h -1.5 to 3.5 start 1 "Height"
plot x^3 - 2*x from -1.8 to 2.2 blue
plot h from -1.8 to 2.2 orange dashed
circle -1.8, -2.232 green "start"
circle 2.2, 6.248 green "end"

# extreme value theorem : continuous closed interval maximum minimum attained bounded
say On a closed interval, a continuous function reaches a highest and a lowest value.
title The extreme value theorem
plot sin(2*x) + x/2 from 0 to 4 blue
circle 0.912, 1.424 red "highest up to here"
circle 4, 2.989 red "maximum"
circle 2.23, 0.147 quiet
circle 0, 0 green "minimum"

# rolle's theorem | rolles theorem : flat tangent equal ends derivative zero
say If a smooth curve starts and ends at the same height, it is flat somewhere in between.
title Rolle’s theorem
plot 4 - (x - 2)^2 from 0 to 4 blue
plot 4 from 1 to 3 orange dashed "slope 0"
circle 0, 0 green
circle 4, 0 green
circle 2, 4 red "c"

# taylor series | taylor polynomials | taylor polynomial | maclaurin series : approximate polynomial terms sine
say Each extra term makes the polynomial match sine for longer.
title Taylor polynomials for sin x
slider n 1 to 9 start 3 "Terms"
plot sin(x) from -8 to 8 blue "sin x"
plot clamp(sum(k, 0, n - 1, (-1)^k*x^(2*k + 1)/fact(2*k + 1)), -3, 3) from -8 to 8 orange "polynomial"

# newton's method | newton raphson | newton-raphson : root tangent iterate approximation
say Follow the tangent down to the axis, and start again from there. It closes in on the root very fast.
title Newton’s method for x² = 2
slider a 1 to 3 start 2.8 "First guess"
let b = (a + 2/a)/2
let c = (b + 2/b)/2
plot x^2 - 2 from 0 to 3.2 blue
line a, 0, a, a^2 - 2 quiet dashed
line a, a^2 - 2, b, 0 orange
line b, 0, b, b^2 - 2 quiet dashed
line b, b^2 - 2, c, 0 red
circle a, 0 orange "1"
circle b, 0 red "2"
readout "After two steps" c

# continuous but not differentiable | absolute value | not differentiable : corner modulus derivative left right
say The curve has no break at 0, but its slope jumps from −1 to 1, so it has no derivative there.
title |x| at 0
plot abs(x) from -3 to 3 blue
circle 0, 0 red "corner"
text -2, 2.6 "slope −1"
text 2, 2.6 "slope 1"

# jump discontinuity | types of discontinuity | discontinuity | discontinuities : jump removable essential infinite
say A function can fail to be continuous by a hole, a jump, a blow-up, or by wobbling for ever.
title Kinds of discontinuity
compare "Kind" "What happens" "Example at 0"
row "Removable" "One point is wrong or missing" "sin(x)/x"
row "Jump" "Left and right limits differ" "sign(x)"
row "Infinite" "It grows without end" "1/x²"
row "Oscillating" "It never settles" "sin(1/x)"

# sin 1/x | sin(1/x) | topologist's sine curve : oscillate limit does not exist
say Near 0 it swings between −1 and 1 faster and faster, so it has no limit there.
title sin(1/x)
plot sin(1/x) from -0.6 to 0.6 blue

# uniform continuity | uniformly continuous : delta same everywhere epsilon
say For x² the same step along makes a bigger and bigger jump up. So no single δ works everywhere.
title x² is not uniformly continuous
slider p 0 to 5 start 3 "Where"
plot x^2 from 0 to 6 blue
line p, p^2, p + 0.5, p^2 green thick
line p + 0.5, p^2, p + 0.5, (p + 0.5)^2 red thick
readout "Rise for a step of 0.5" p + 0.25

# pointwise and uniform convergence | uniform convergence | pointwise convergence : functions sequence powers
say Each point settles, but the limit has a jump at 1. So the convergence is pointwise and not uniform.
title xⁿ on [0, 1]
slider n 1 to 60 start 5 "n"
plot x from 0 to 1 quiet
plot x^2 from 0 to 1 quiet
plot x^n from 0 to 1 blue
circle 1, 1 red

# limit superior and limit inferior | lim sup | limsup and liminf | limsup | liminf : largest smallest limit subsequence
say The terms never settle, but their peaks sink to 1 and their dips rise to −1.
title lim sup and lim inf
points n, (-1)^n*(1 + 2/n) for n from 1 to 40 blue
plot 1 + 2/x from 1 to 40 orange "highest from here on"
plot -1 - 2/x from 1 to 40 green "lowest from here on"
plot 1 from 0 to 40 quiet dashed
plot -1 from 0 to 40 quiet dashed

# supremum and infimum | supremum | infimum | least upper bound : bounded set max min completeness
say The open interval has no largest number, but it has a least upper bound, 3, and a greatest lower bound, 1.
title Supremum and infimum of (1, 3)
line -0.5, 0, 5, 0
line 1, 0, 3, 0 blue thick
ring 1, 0, 0.1 blue
ring 3, 0, 0.1 blue
text 1, -0.5 "1 = inf"
text 3, -0.5 "3 = sup"
arrow 4.5, 0.8, 3.1, 0.15 orange
text 4.3, 1.1 "upper bounds"
flat

# archimedean property : natural numbers bigger real epsilon 1/n
say However small ε is, some 1/n is smaller. So there is no smallest positive number.
title The Archimedean property
slider eps 0.03 to 0.6 start 0.15 "ε"
points n, 1/n for n from 1 to 40 blue
plot eps from 0 to 40 orange dashed "ε"
readout "First n with 1/n < ε" floor(1/eps) + 1

# triangle inequality : distance absolute value sides add
say Going by way of another point is never shorter: |a + b| is at most |a| + |b|.
title The triangle inequality
slider u -170 to 170 start 60 "Angle" "°"
let x = 3*cos(u*deg)
let y = 3*sin(u*deg)
arrow 0, 0, 4, 0 blue "a"
arrow 4, 0, 4 + x, y orange "b"
arrow 0, 0, 4 + x, y red "a + b"
view -1 to 8, -4 to 4
readout "|a| + |b|" 7
readout "|a + b|" sqrt((4 + x)^2 + y^2)
flat

# exponential function as a limit | limit definition of e | euler's number | what e is : compound interest n growth
say Take the interest more and more often, and one pound at 100% grows to e, about 2.718.
title (1 + 1/n)ⁿ tends to e
slider n 1 to 60 start 4 "n"
plot (1 + 1/x)^x from 0.1 to 60 blue
plot e from 0 to 60 red dashed "e"
circle n, (1 + 1/n)^n orange
readout "(1 + 1/n)ⁿ" (1 + 1/n)^n

# radius of convergence | power series : converge interval centre
say Inside the radius of convergence the power series settles down. Outside it blows up.
title 1 + x + x² + … and 1/(1 − x)
slider n 1 to 20 start 6 "Terms"
plot 1/(1 - x) from -2 to 0.9 blue "1/(1 − x)"
plot clamp(sum(k, 0, n, x^k), -8, 12) from -2 to 1.3 orange "series"
line -1, -8, -1, 12 quiet dashed
line 1, -8, 1, 12 quiet dashed
view -2 to 1.5, -8 to 12

# fundamental theorem of calculus : integral derivative area rate
say The area so far grows as fast as the curve is high. So differentiating the area gives the curve back.
title The fundamental theorem of calculus
slider p 0 to 6 start 2.5 "Up to"
plot 1 + sin(x) from 0 to 6.5 blue "f"
shade 1 + sin(x) from 0 to p
plot x + 1 - cos(x) from 0 to 6.5 orange "area so far"
circle p, p + 1 - cos(p) orange
circle p, 1 + sin(p) red
readout "Area" p + 1 - cos(p)
readout "Slope of the area" 1 + sin(p)

# upper and lower sums | darboux sums | upper sums and lower sums : riemann integrable partition rectangles
say The true area lies between the lower and the upper rectangles. A finer partition brings them together.
title Upper and lower sums for x²
slider n 1 to 30 start 6 "Strips"
repeat i from 0 to n - 1: box 2*(i + 0.5)/n, 2*((i + 1)/n)^2, 2/n, 4*((i + 1)/n)^2 orange faint
repeat i from 0 to n - 1: box 2*(i + 0.5)/n, 2*(i/n)^2, 2/n, 4*(i/n)^2 blue
plot x^2 from 0 to 2 red
readout "Lower" sum(i, 0, n - 1, 8*i^2/n^3)
readout "Upper" sum(i, 0, n - 1, 8*(i + 1)^2/n^3)

# derivative as a limit | secant and tangent | secant line | definition of the derivative : difference quotient h slope
say Bring h towards 0, and the line through two points becomes the tangent.
title The derivative as a limit
slider h 0.01 to 2 start 1.5 "h"
plot x^2/2 from -1 to 4 blue
plot 0.5 + (1 + h/2)*(x - 1) from -1 to 4 orange
circle 1, 0.5 red
circle 1 + h, (1 + h)^2/2 red
readout "Slope" 1 + h/2

# comparison of growth | growth rates | how fast functions grow : log linear polynomial exponential factorial
say In the long run, exponentials beat every power, and powers beat logarithms.
title Which grows fastest?
plot ln(x) from 0.2 to 6 green "ln x"
plot x from 0 to 6 teal "x"
plot x^2 from 0 to 6 blue "x²"
plot e^x from 0 to 4 red "eˣ"
view 0 to 6, 0 to 40

# recursive sequence | cobweb diagram | cobweb : fixed point iterate iteration
say Bounce between the curve and the diagonal. Each bounce is one step, and here it settles where they cross.
title A cobweb for x → cos x
slider a 0 to 1.5 start 0.2 "Start"
let b = cos(a)
let c = cos(b)
let d = cos(c)
let k = cos(d)
plot cos(x) from 0 to 1.6 blue
plot x from 0 to 1.6 quiet
line a, 0, a, b, b, b, b, c, c, c, c, d, d, d, d, k red
"""

internal const val READY_SETS = """
# union | union of two sets | a union b : or set venn either
say The union holds everything that is in A, in B, or in both.
title A ∪ B
circle -1.5, 0, 2.6 blue
circle 1.5, 0, 2.6 blue
text -2.6, 0 "A"
text 2.6, 0 "B"
flat

# intersection | intersection of two sets | a intersection b : and both set venn
say The intersection holds only what is in both A and B.
title A ∩ B
repeat i from -16 to 16: line -max(0, sqrt(max(0, 6.76 - (i/8)^2)) - 1.5), i/8, max(0, sqrt(max(0, 6.76 - (i/8)^2)) - 1.5), i/8 purple thick
ring -1.5, 0, 2.6 blue
ring 1.5, 0, 2.6 orange
text -2.6, 0 "A"
text 2.6, 0 "B"
flat

# set difference | difference of two sets | a minus b : complement without set venn
say A without B keeps what is in A and takes away the part that is also in B.
title A ∖ B
circle -1.5, 0, 2.6 blue
circle 1.5, 0, 2.6 white
ring 1.5, 0, 2.6 orange
text -2.6, 0 "A"
text 2.6, 0 "B"
flat

# three set venn diagram | venn diagram of three sets | three circle venn diagram : a b c overlap regions eight
say Three sets split everything into eight regions, counting the one outside them all.
title Three sets
circle -1.4, 0.9, 2.3 blue faint
circle 1.4, 0.9, 2.3 red faint
circle 0, -1.5, 2.3 green faint
text -2.4, 1.6 "A"
text 2.4, 1.6 "B"
text 0, -2.8 "C"
text 0, 0.1 "all three"
flat

# de morgan's laws | de morgan laws | de morgan : complement union intersection not and or
say Not in the union means outside both. Not in the intersection means outside at least one.
title De Morgan’s laws
compare "" "Is the same as" "In words"
row "(A ∪ B)ᶜ" "Aᶜ ∩ Bᶜ" "In neither"
row "(A ∩ B)ᶜ" "Aᶜ ∪ Bᶜ" "Not in both"
row "not (P or Q)" "not P and not Q" "Both fail"
row "not (P and Q)" "not P or not Q" "At least one fails"

# number systems | types of numbers | natural integer rational real complex | sets of numbers : naturals integers rationals reals nested
say Each kind of number sits inside the next one.
title The number systems
box 0, 0, 16, 11 purple faint
box -0.4, -0.5, 13.6, 9 blue faint
box -0.8, -1, 11.2, 7 teal faint
box -1.2, -1.5, 8.8, 5 green faint
box -1.6, -2, 6.4, 3 yellow
text -1.6, -2 "ℕ  1, 2, 3"
text -1.6, 0.2 "ℤ  −2, 0"
text -1.6, 1.8 "ℚ  ½, −0.75"
text -1.6, 3.3 "ℝ  √2, π"
text -1.6, 4.8 "ℂ  i, 2 + 3i"
flat

# injective surjective and bijective | injection surjection bijection | injective surjective bijective | types of functions : one to one onto map
say Injective means no two arrows meet. Surjective means every target is hit. Bijective means both.
title Injective, surjective, bijective
text -6, 3.6 "Injective"
text 0, 3.6 "Surjective"
text 6, 3.6 "Bijective"
repeat k from 0 to 1: circle -7, 1.5 - 2*k, 0.2 blue
repeat k from 0 to 2: circle -5, 2 - 1.5*k, 0.2 orange
repeat k from 0 to 1: arrow -6.7, 1.5 - 2*k, -5.3, 2 - 1.5*k
repeat k from 0 to 2: circle -1, 2 - 1.5*k, 0.2 blue
repeat k from 0 to 1: circle 1, 1.5 - 2*k, 0.2 orange
arrow -0.7, 2, 0.7, 1.55
arrow -0.7, 0.5, 0.7, 1.35
arrow -0.7, -1, 0.7, -0.6
repeat k from 0 to 2: circle 5, 2 - 1.5*k, 0.2 blue
repeat k from 0 to 2: circle 7, 2 - 1.5*k, 0.2 orange
repeat k from 0 to 2: arrow 5.3, 2 - 1.5*k, 6.7, 2 - 1.5*k
flat

# composition of functions | composite function | function composition : g of f chain map
say First do f, then do g to the result. Together that is g after f.
title g ∘ f
link "x in A" -> "f(x) in B" "f"
link "f(x) in B" -> "g(f(x)) in C" "g"
link "x in A" -> "g(f(x)) in C" "g ∘ f"

# inverse function | inverse functions : undo reflect swap y equals x
say The inverse swaps x and y, so its graph is the mirror image in the line y = x.
title A function and its inverse
plot e^x from -4 to 2 blue "eˣ"
plot ln(x) from 0.02 to 7 orange "ln x"
plot x from -4 to 7 quiet dashed
view -4 to 7, -4 to 7

# equivalence relation | equivalence relations | equivalence classes : reflexive symmetric transitive partition
say An equivalence relation is reflexive, symmetric and transitive. It cuts the set into classes that do not overlap.
title Equivalence relations
compare "It must be" "Meaning" "Same remainder by 3"
row "Reflexive" "a ~ a" "4 ~ 4"
row "Symmetric" "a ~ b gives b ~ a" "4 ~ 7 and 7 ~ 4"
row "Transitive" "a ~ b, b ~ c gives a ~ c" "1 ~ 4, 4 ~ 7, so 1 ~ 7"

# congruence classes | residue classes | integers modulo n | integers mod 3 : modular remainder classes
say Numbers in the same column leave the same remainder when you divide by 3.
title The integers modulo 3
repeat i from 0 to 5: repeat j from 0 to 2: text 3*j, -i "{3*i + j}"
text 0, 1.2 "remainder 0" red
text 3, 1.2 "remainder 1" green
text 6, 1.2 "remainder 2" blue
box 0, -2.5, 2.4, 6.4 red outline
box 3, -2.5, 2.4, 6.4 green outline
box 6, -2.5, 2.4, 6.4 blue outline
flat

# modular arithmetic | clock arithmetic : mod remainder wrap round
say Counting goes round and round. The remainder is where you stop.
title Clock arithmetic
slider m 2 to 12 start 5 "Modulus"
slider n 0 to 60 start 17 "Number"
ring 0, 0, 3 quiet
repeat k from 0 to m - 1: text 3.6*sin(2*pi*k/m), 3.6*cos(2*pi*k/m) "{k}"
repeat k from 0 to m - 1: circle 3*sin(2*pi*k/m), 3*cos(2*pi*k/m), 0.12 blue
arrow 0, 0, 2.7*sin(2*pi*n/m), 2.7*cos(2*pi*n/m) red thick
readout "Remainder" mod(n, m)
flat

# proof by induction | mathematical induction | induction | dominoes : base case step domino
say Knock over the first one, and show that each one knocks over the next. Then they all fall.
title Proof by induction
repeat i from 0 to 9: line i, 0, i + 2*sin(clamp(1.4*mod(t, 9) - i, 0, 1.0)), 2*cos(clamp(1.4*mod(t, 9) - i, 0, 1.0)) blue thick
line -1, 0, 12, 0
text 0, -0.6 "n = 1"
text 5, -0.6 "n → n + 1"

# sum of the first n numbers | triangular numbers | sum of natural numbers : gauss formula half n n plus one
say Two copies of the staircase make a rectangle, n by n + 1. So the sum is half of n(n + 1).
title 1 + 2 + … + n
slider n 1 to 10 start 5 "n"
repeat i from 1 to n: repeat j from 1 to i: box i, j, 0.9, 0.9 blue
repeat i from 1 to n: repeat j from i + 1 to n + 1: box i, j, 0.9, 0.9 orange faint
readout "Sum" n*(n + 1)/2
flat

# sum of odd numbers | odd numbers make squares : square numbers pattern gnomon
say Each odd number wraps round the square before it. So the first n odd numbers add up to n squared.
title Odd numbers make squares
slider n 1 to 8 start 5 "n"
repeat i from 1 to n: repeat j from 1 to n: circle i, j, 0.4 blue when mod(max(i, j), 2) == 0
repeat i from 1 to n: repeat j from 1 to n: circle i, j, 0.4 orange when mod(max(i, j), 2) == 1
readout "Sum" n^2
flat

# rationals are countable | countability of the rationals | countable set | cantor's zigzag | countable rationals : count zigzag list infinite fractions
say Follow the zigzag, and you reach every positive fraction in the end. So the rationals can be listed.
title Counting the fractions
repeat i from 1 to 5: repeat j from 1 to 5: text 2*i, -2*j "{i}/{j}"
arrow 2.4, -2, 3.6, -2 red
arrow 3.6, -2.4, 2.4, -3.6 red
arrow 2, -4.4, 2, -5.6 red
arrow 2.4, -5.6, 3.6, -4.4 red
arrow 4.4, -3.6, 5.6, -2.4 red
arrow 6.4, -2, 7.6, -2 red
arrow 7.6, -2.4, 6.4, -3.6 red
arrow 5.6, -4.4, 4.4, -5.6 red
arrow 3.6, -6.4, 2.4, -7.6 red
flat

# cantor's diagonal argument | cantor diagonal | uncountable reals | reals are uncountable : diagonal list digits uncountable infinity
say Change every digit on the diagonal. The new number differs from each number on the list, so no list has them all.
title Cantor’s diagonal argument
repeat i from 1 to 6: text -1.6, -i "0."
repeat i from 1 to 6: repeat j from 1 to 6: text j, -i "{floor(10*random(7*i + j))}" quiet when i != j
repeat i from 1 to 6: text i, -i "{floor(10*random(8*i))}" red
repeat i from 1 to 6: ring i, -i, 0.42 red
text -1.6, -7.6 "0."
repeat i from 1 to 6: text i, -7.6 "{mod(floor(10*random(8*i)) + 1, 10)}" green
text 9, -7.6 "not on the list" green
flat

# power set : subsets set all two to the n
say A set with three members has 2³ = 8 subsets, counting the empty one and itself.
title The subsets of {a, b, c}
link "a, b, c" -> "a, b"
link "a, b, c" -> "a, c"
link "a, b, c" -> "b, c"
link "a, b" -> "a"
link "a, b" -> "b"
link "a, c" -> "a"
link "a, c" -> "c"
link "b, c" -> "b"
link "b, c" -> "c"
link "a" -> "∅"
link "b" -> "∅"
link "c" -> "∅"

# cartesian product : pairs grid ordered product sets
say The product holds every pair, with its first part from A and its second from B.
title {1, 2, 3, 4} × {a, b, c}
repeat i from 1 to 4: repeat j from 1 to 3: circle 2*i, 2*j, 0.22 blue
repeat i from 1 to 4: text 2*i, 0.8 "{i}"
text 0.7, 2 "a"
text 0.7, 4 "b"
text 0.7, 6 "c"
flat

# truth table | truth tables | logical connectives | implication : and or not implies logic
say “P implies Q” is false only when P is true and Q is false.
title A truth table
compare "P, Q" "P and Q" "P or Q" "P ⇒ Q"
row "True, true" "True" "True" "True"
row "True, false" "False" "True" "False"
row "False, true" "False" "True" "True"
row "False, false" "False" "False" "True"

# quantifiers | for all and there exists | negating quantifiers : logic negate statement
say To deny “for all”, find one that fails. To deny “there exists”, show that every one fails.
title Quantifiers and how to negate them
compare "Statement" "Its negation"
row "∀x P(x)" "∃x not P(x)"
row "∃x P(x)" "∀x not P(x)"
row "∀x ∃y P(x, y)" "∃x ∀y not P(x, y)"
row "P ⇒ Q" "P and not Q"

# methods of proof | proof techniques | types of proof : contradiction contrapositive direct induction
say There are four main ways to prove that P implies Q.
title Ways to prove it
compare "Method" "Start from" "Show"
row "Direct" "P is true" "Q is true"
row "Contrapositive" "Q is false" "P is false"
row "Contradiction" "P is true and Q is false" "Something impossible"
row "Induction" "The case n" "The case n + 1"

# square root of 2 is irrational | irrationality of root 2 | root 2 is irrational : proof contradiction even
say Suppose that it were a fraction in lowest terms. Then both halves would be even, which cannot be.
title √2 is irrational
steps "Suppose √2 = a/b in lowest terms" -> "Then a² = 2b², so a is even" -> "Write a = 2c, so b² = 2c²" -> "Then b is even too" -> "But a/b was in lowest terms: contradiction" red

# infinitely many primes | euclid's proof | infinitude of primes : prime numbers proof endless
say Multiply all the primes you know and add 1. None of them divides the result, so there is always another prime.
title There is no last prime
steps "Suppose p₁, …, pₙ are all the primes" -> "Let N = p₁ × … × pₙ + 1" -> "Each pᵢ leaves remainder 1" -> "But some prime divides N" -> "So the list was not complete" green

# euclidean algorithm | greatest common divisor | euclid's algorithm | gcd : highest common factor remainder divide
say Keep dividing by the remainder. The last remainder that is not 0 is the greatest common divisor.
title The Euclidean algorithm for 252 and 105
steps "252 = 2 × 105 + 42" -> "105 = 2 × 42 + 21" -> "42 = 2 × 21 + 0" -> "So the gcd is 21" green

# sieve of eratosthenes | prime numbers | primes : sieve multiples cross out
say Cross out the multiples of 2, 3, 5 and 7. What is left up to 100 is prime.
title The sieve of Eratosthenes
repeat i from 0 to 9: repeat j from 1 to 10: text j, -i "{10*i + j}" quiet
repeat i from 0 to 9: repeat j from 1 to 10: ring j, -i, 0.45 blue when 10*i + j > 1 and (10*i + j < 8 and 10*i + j != 4 and 10*i + j != 6 or mod(10*i + j, 2) > 0 and mod(10*i + j, 3) > 0 and mod(10*i + j, 5) > 0 and mod(10*i + j, 7) > 0)
flat

# prime factorisation | factor tree | prime factors : factorization multiply unique
say Keep splitting until only primes are left. The order does not matter: you always get the same primes.
title The prime factors of 360
link "360" -> "36"
link "360" -> "10"
link "36" -> "4"
link "36" -> "9"
link "10" -> "2" green
link "10" -> "5" green
link "4" -> "2 × 2" green
link "9" -> "3 × 3" green

# complex plane | argand diagram | complex numbers | complex number : real imaginary modulus argument
say A complex number is a point. Its modulus is how far it is from 0, and its argument is the angle.
title The complex plane
slider a -4 to 4 start 3 "Real part"
slider b -4 to 4 start 2 "Imaginary part"
arrow 0, 0, a, b blue thick
line a, 0, a, b quiet dashed
line 0, b, a, b quiet dashed
circle a, b red "z"
view -5 to 5, -5 to 5
axes "real" "imaginary"
readout "Modulus" sqrt(a^2 + b^2)
readout "Argument" atan2(b, a)/deg "°"

# roots of unity | nth roots of unity : complex circle polygon
say The n solutions of zⁿ = 1 sit evenly round the unit circle.
title Roots of unity
slider n 2 to 16 start 6 "n"
ring 0, 0, 3 quiet
repeat k from 0 to n - 1: line 3*cos(2*pi*k/n), 3*sin(2*pi*k/n), 3*cos(2*pi*(k + 1)/n), 3*sin(2*pi*(k + 1)/n) blue
repeat k from 0 to n - 1: circle 3*cos(2*pi*k/n), 3*sin(2*pi*k/n), 0.14 red
text 3.5, 0 "1"
flat

# multiplying complex numbers | complex multiplication | euler's formula : rotate angle add modulus polar
say Multiplying complex numbers multiplies their lengths and adds their angles.
title Multiplying is turning
slider u 0 to 180 start 30 "First angle" "°"
slider v 0 to 180 start 60 "Second angle" "°"
ring 0, 0, 3 quiet dashed
arrow 0, 0, 3*cos(u*deg), 3*sin(u*deg) blue "z"
arrow 0, 0, 3*cos(v*deg), 3*sin(v*deg) orange "w"
arrow 0, 0, 3*cos((u + v)*deg), 3*sin((u + v)*deg) red "zw"
readout "Angle of zw" u + v "°"
flat

# hilbert's hotel | hilbert hotel | infinite hotel : infinity rooms guest shift countable
say The hotel is full, but if every guest moves up one room, there is space for one more.
title Hilbert’s hotel
repeat i from 1 to 8: box 2*i, 1, 1.7, 2 brown outline
repeat i from 1 to 8: text 2*i, 2.5 "{i}"
repeat i from 1 to 7: circle 2*i + 2*clamp(mod(t, 5) - 1, 0, 1), 0.8, 0.45 blue
circle 2*clamp(mod(t, 5) - 2.5, 0, 1), 0.8, 0.45 red
text 18, 1 "…"

# binomial theorem | expanding brackets | binomial expansion : coefficients power choose pascal
say The coefficients are the numbers in a row of Pascal’s triangle.
title The coefficients of (1 + x)ⁿ
slider n 1 to 14 start 6 "n"
bars choose(n, k) for k from 0 to n
readout "They add up to" 2^n

# fundamental theorem of algebra | roots of a polynomial | polynomial roots : degree roots complex zeros
say A polynomial of degree 3 has at most three real roots. Slide it up or down, and two can meet and vanish.
title The roots of x³ − 3x + c
slider c -4 to 4 start 0 "c"
plot x^3 - 3*x + c from -2.6 to 2.6 blue
plot 0 from -2.6 to 2.6 quiet
"""
