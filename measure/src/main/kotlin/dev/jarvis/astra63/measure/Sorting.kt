package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.Judge
import dev.jarvis.astra63.core.chat.messageText
import dev.jarvis.astra63.core.chat.systemText
import dev.jarvis.astra63.core.chat.unknownNote
import dev.jarvis.astra63.core.notes.PROJECTS
import dev.jarvis.astra63.core.notes.belongTogether
import dev.jarvis.astra63.core.notes.categoriesFor
import dev.jarvis.astra63.core.notes.contradicts
import dev.jarvis.astra63.core.notes.moduleFor
import dev.jarvis.astra63.core.notes.nameOf
import dev.jarvis.astra63.core.notes.pathOf
import dev.jarvis.astra63.core.notes.isKnown
import dev.jarvis.astra63.core.notes.placesIn
import dev.jarvis.astra63.core.notes.scribe
import dev.jarvis.astra63.core.notes.summaryOf
import dev.jarvis.astra63.core.notes.topicFor

/** Pairs that closeness could suggest, written before they were tried. The first belong together, and the others only sound alike. */
private val together = listOf(
    "My cousin Theo is getting married in Lisbon" to "I need a suit for Theo's wedding", "I'm vegetarian" to "I gave up meat after a farm visit",
    "GDP leaves out unpaid work" to "GDP per head says nothing about how income is shared", "The boiler pressure keeps dropping" to "The plumber said the boiler needs a new valve",
    "I'm training for the Leeds half marathon" to "My long run is on Sunday mornings", "Kant thought that lying is always wrong" to "The categorical imperative asks what everyone could will",
    "My dog Pepper hates the vet" to "Pepper needs a booster jab in March", "I want to learn the piano" to "My piano teacher is called Mrs Lowe",
    "A matrix is invertible if its determinant isn't zero" to "The determinant is the product of the eigenvalues", "I owe Sam forty pounds" to "Sam paid for the concert tickets",
)
private val apart = listOf(
    "My cousin Theo is getting married in Lisbon" to "Our flight to Oslo is on 3 May", "I'm vegetarian" to "I'm left-handed", "I put the ladder in the shed" to "I put the tent in the attic",
    "The boiler pressure keeps dropping" to "My blood pressure is a bit high", "I have an exam on 4 June" to "The bins go out on 4 June", "I love olives" to "I love the sea",
    "My sister works in a bank" to "We sat on the river bank all day", "I'm afraid of spiders" to "I'm afraid the shop is shut", "Kant thought that lying is always wrong" to "I was lying down all morning",
    "My dog Pepper hates the vet" to "Add more pepper to the soup",
)

private val groups = listOf(
    listOf("I'm training for the Leeds half marathon", "My long run is on Sunday mornings", "My left knee aches after ten kilometres", "The race is on 9 May 2027"),
    listOf("GDP leaves out unpaid work", "GDP per head says nothing about how income is shared", "My essay on measuring growth is due on 2 March 2027"),
    listOf("My cousin Theo is getting married in Lisbon", "I need a suit for Theo's wedding", "Theo asked me to give a speech"),
)

/** Questions with a memory that helps, and with one that search by meaning could bring by mistake. */
private val helpful = listOf(
    "What could I get Mia for her birthday?" to "My niece Mia collects fossils",
    "Which of my trips was in spring?" to "I went to Porto on 21 March 2026",
    "Can I drive to Wales this weekend?" to "My car is at the garage until Tuesday",
    "What should I do before I go on holiday?" to "My passport runs out in February",
    "Should I order the prawn curry?" to "Shellfish makes me ill",
    "How far do I run each week?" to "I do ten kilometres every other day",
    "Where are my spare keys?" to "The neighbour at number 12 looks after a set for me",
    "What do I still need to pay?" to "I owe Sam forty pounds",
    "Why am I so tired lately?" to "The baby wakes up three times a night",
    "What languages could I practise at work?" to "My manager Ines is from Madrid",
    "Is it safe for me to take ibuprofen?" to "I have a stomach ulcer",
    "What should I read next?" to "I loved Piranesi",
)
private val strays = listOf(
    "What could I get Mia for her birthday?" to "The boiler pressure keeps dropping",
    "Can I drive to Wales this weekend?" to "I'm left-handed",
    "Should I order the prawn curry?" to "My sister works in a bank",
    "How far do I run each week?" to "The bins go out every other week",
    "Where are my spare keys?" to "I play the piano in the key of C",
    "What do I still need to pay?" to "I pay attention best before noon",
    "Is it safe for me to take ibuprofen?" to "I moved my savings to a safer account",
    "What should I read next?" to "The meter was read on Monday",
    "How do I get a stain out of my shirt?" to "I bumped into Claire at the library",
    "How can I learn to swim?" to "My cousin Theo lives in Lisbon",
    "How do I write a good cover letter?" to "I bought a red cover for the sofa",
    "Can I freeze cooked rice?" to "My feet are always cold",
)

private val categories = listOf(Shelf("projects", PROJECTS, kind = ShelfKind.PROJECTS), Shelf("recipes", "Recipes"), Shelf("university", "Education", kind = ShelfKind.EDUCATION), Shelf("health", "Health"))

/** What belongs in which category, written before it was tried. Null means in none of them. */
private val filed = listOf(
    "I'm writing a game in Godot and the jumping feels too slow" to "projects", "The shelf in the hall still needs a second coat of paint before Sunday" to "projects", "I want to launch my photo website by March" to "projects",
    "Next step for the robot arm: solder the motor driver" to "projects", "Dal: fry the cumin first, then add the lentils" to "recipes", "Grandma puts orange peel in her brownies" to "recipes",
    "The analysis lecture moved to room 3 on Thursday" to "university", "The probability problem sheet is due on 4 March" to "university", "A series can only converge if its terms go to zero" to "university",
    "My knee hurts after ten kilometres" to "health", "The dentist wants to see me again in June" to "health", "I'm allergic to penicillin" to "health",
    "The bins go out on Monday" to null, "I love the sea" to null, "The neighbour's cat is called Miso" to null, "I park my bike behind the library" to null, "I owe Sam forty pounds" to null, "My favourite film is Paddington 2" to null,
)
private val topics = listOf(Shelf("game", "Godot game"), Shelf("site", "Photo website"), Shelf("arm", "Robot arm"), Shelf("shelf", "Hall shelf"))
private val about = listOf(
    "The jumping feels too slow and enemies fall through the floor" to "game", "I need a domain name for my pictures" to "site", "Solder the motor driver" to "arm", "The paint needs a second coat" to "shelf",
    "I want to learn to sail" to null, "Compress the photos so the page loads faster" to "site", "The elbow joint shakes when it lifts a cup" to "arm", "Write a short story for Priya" to null,
)

/** Written after the first questions had failed, and before the ones that replaced them were tried. */
private val filedLater = listOf(
    "The second verse of my song still needs a melody" to "projects", "Order the hinges for the greenhouse I'm putting up" to "projects", "Marinate the tofu overnight in soy and ginger" to "recipes", "Use half the sugar in the banana bread" to "recipes",
    "Ask Dr Lane whether the coursework counts for a third" to "university", "A group has an identity and inverses" to "university", "Blood test results come back next Wednesday" to "health", "I sleep badly after coffee in the evening" to "health",
    "Tom borrowed my drill" to null, "The train to York takes two hours" to null, "Our wifi box is in the cupboard" to null, "I'd like to see the northern lights one day" to null,
)
private val aboutLater = listOf(
    "Draw a new sprite for the second boss" to "game", "The contact form sends no email" to "site", "The gripper drops anything heavier than an apple" to "arm", "Buy longer screws, the wall is hollow" to "shelf",
    "Mum's birthday cake needs to be ordered" to null, "The bus pass runs out on Friday" to null,
)

/** Where university work ends and a project of their own begins, written before it was tried. */
private val filedBetween = listOf(
    "My essay on price controls needs two more sources" to "university", "The trading app needs a login page before the demo" to "projects", "Dissertation: interview four shop owners by May" to "university", "The debating society wants a new website and I'm building it" to "projects",
    "Seminar on Keynes next Tuesday, read chapter 12" to "university", "Record two more songs for the EP" to "projects", "Marginal cost is the cost of one more unit" to "university", "My podcast needs a guest for episode three" to "projects",
    "Statistics coursework counts for 30%" to "university", "My brother failed his chemistry exam" to null, "Revise eigenvectors before the linear algebra exam" to "university", "I'm organising a charity run in the park for June" to "projects",
)
private val education = listOf(
    Shelf("e", "Education", kind = ShelfKind.EDUCATION), Shelf("mi", "Microeconomics", "e", kind = ShelfKind.EDUCATION), Shelf("el", "Elasticity", "mi", kind = ShelfKind.EDUCATION),
    Shelf("st", "Statistics", "e", kind = ShelfKind.EDUCATION), Shelf("hi", "Economic History", "e", kind = ShelfKind.EDUCATION),
)

/** The module, and a word of the topic when there should be one. */
private val modules = listOf(
    "If demand is inelastic, a higher price brings in more money" to "Microeconomics", "A p-value is the chance of data at least this extreme if nothing is going on" to "Statistics", "The spinning jenny let one worker spin many threads at once" to "Economic History",
    "A monopoly sets its price where marginal revenue equals marginal cost" to "Microeconomics", "The variance is the average squared distance from the mean" to "Statistics", "An eigenvector keeps its direction under the matrix" to "Linear algebra",
    "The Bank of England raises interest rates to slow inflation" to "Macroeconomics", "The gold standard tied money to gold until the 1930s" to "Economic History", "The statistics coursework is due on 9 March" to "Statistics", "The library closes at eight on Fridays" to "Education",
)

/** Clear ones, then ones that two modules could teach, and then ones that say nothing about their module. */
private val inFive = listOf(
    "If demand is inelastic, a higher price brings in more money" to "Mi", "A monopoly sets its price where marginal revenue equals marginal cost" to "Mi", "A p-value is the chance of data at least this extreme if nothing is going on" to "St",
    "The spinning jenny let one worker spin many threads at once" to "Hi", "The variance is the average squared distance from the mean" to "St", "Fiscal policy means changing taxes and public spending" to "Ma", "GDP adds up everything that a country makes in a year" to "Ma",
    "Fixed effects remove whatever stays the same for each person in a panel" to "Ec", "Enclosure pushed small farmers off common land" to "Hi", "Consumer surplus is the area under the demand curve and above the price" to "Mi",
    "The gold standard tied money to gold until the 1930s" to "Hi/Ma", "Ordinary least squares picks the line with the smallest squared errors" to "St/Ec", "Hyperinflation in Germany in 1923 destroyed people's savings" to "Hi/Ma",
    "The Bank of England raised interest rates to slow inflation" to "Ma", "The New Deal used public works to fight unemployment in the 1930s" to "Hi/Ma", "A regression coefficient is biased when a variable is left out" to "St/Ec",
    "Minimum wages can cause unemployment when they are above the market wage" to "Mi/Ma", "A confidence interval gets narrower as the sample grows" to "St/Ec", "Trade tariffs in the 1930s made the depression worse" to "Hi/Ma", "Heteroscedasticity means that the errors don't all have the same spread" to "St/Ec",
    "The lecture moved to room 3 on Thursday" to "?", "The essay counts for forty percent" to "?", "Read chapter 12 before Tuesday" to "?", "Ask Dr Lane what the exam covers" to "?", "The problem sheet is due on 4 March" to "?",
    // Written after the questions had been chosen with the ones above.
    "A firm hires workers until their marginal product equals the wage" to "Mi", "The central bank buys bonds to push down long interest rates" to "Ma", "A histogram shows how often each value comes up" to "St", "The Black Death made labour scarce and wages rose" to "Hi",
    "An instrument moves the cause but not the outcome directly" to "Ec", "The oil shock of 1973 brought both inflation and unemployment" to "Hi/Ma", "A t-test tells whether a coefficient differs from zero" to "St/Ec", "Railways cut the cost of moving goods in Victorian Britain" to "Hi",
    "Bring a calculator to the exam" to "?", "The seminar is online this week" to "?",
)
private val five = listOf("Microeconomics", "Macroeconomics", "Statistics", "Econometrics", "Economic History")

/** Which places matter and where each is, written before it was tried. "?" means that the owner should be asked. */
private val placed = listOf(
    "The British Museum was packed but the Egyptian rooms were worth it" to "British Museum: London, United Kingdom", "I want to see the Alhambra one day" to "Alhambra: Granada, Spain", "Dinner at Padella in London was the best pasta ever" to "Padella: London, United Kingdom",
    "Go back to Franco's Café for the breakfast" to "Franco's Café: ?", "We spent a week in Kyoto in April and I'd go again" to "Kyoto: Kyoto, Japan", "I'd love to hike in New Zealand" to "New Zealand: New Zealand",
    "The Louvre and the Musée d'Orsay are both closed on some weekdays, we did the Louvre on Friday" to "Louvre: Paris, France; Musée d'Orsay: Paris, France", "The Eiffel Tower at night was beautiful" to "Eiffel Tower: Paris, France", "Climb Ben Nevis before I turn thirty" to "Ben Nevis: United Kingdom",
    "The Green Dragon has a good quiz on Thursdays" to "Green Dragon: ?", "I liked the Uffizi more than I expected" to "Uffizi: Florence, Italy", "I want to try the ramen at Koya in Soho" to "Koya: ?",
    "My cousin Theo lives in Lisbon" to "", "The train to York takes two hours" to "", "GDP in Germany fell last year" to "", "Priya works at the bank in Leeds" to "", "The parcel comes from China" to "", "Buy milk and eggs" to "",
    "Theo lent me his copy of Dune" to "", "My dentist moved to Reading" to "", "The French Revolution began in Paris in 1789" to "", "Owen's band is called Berlin" to "",
)

/** Whether the owner knows them, written before it was tried. */
private val known = listOf(
    Triple("Met Daniel Carter at the careers fair", "Daniel Carter", true), Triple("Coffee with Sofia Lindqvist on Thursday", "Sofia Lindqvist", true),
    Triple("Marcus said the exam is harder than last year's", "Marcus", true), Triple("Ask Professor Okafor about the extension", "Okafor", true),
    Triple("Aisha's flat has a spare room in March", "Aisha", true), Triple("I owe Tom twenty pounds for the tickets", "Tom", true),
    Triple("Spoke to Rachel Kim from the Optiver recruiting team", "Rachel Kim", true), Triple("Yusuf wants to build the next version with me", "Yusuf", true),
    Triple("Had an interview with Optiver", "Optiver", false), Triple("My project uses sign-in by Firebase", "Firebase", false),
    Triple("Nash showed that every finite game has an equilibrium", "Nash", false), Triple("I read about Darwin and his finches", "Darwin", false),
    Triple("We watched Inception again", "Inception", false), Triple("Taylor's theorem approximates a function by a polynomial", "Taylor", false),
    Triple("The app has guides to firms called Citadel and Jump", "Citadel", false), Triple("Drove through Bristol on the way home", "Bristol", false),
)

/** Written after the first questions had missed half of the places, and before the ones that replaced them were tried. */
private val placedLater = listOf(
    "Lunch at Dishoom was worth the queue" to "Dishoom: ?", "Take Mum to Kew Gardens in spring" to "Kew Gardens: London, United Kingdom", "I've always wanted to see Machu Picchu" to "Machu Picchu: Peru",
    "The café on top of Tate Modern in London has the best view" to "Tate Modern: London, United Kingdom", "We stayed at the Grand Hotel in Brighton and it was overpriced" to "Grand Hotel: Brighton, United Kingdom", "Barcelona was too hot in August" to "Barcelona: Barcelona, Spain",
    "Next summer: Iceland" to "Iceland: Iceland", "The Colosseum needs booking weeks ahead" to "Colosseum: Rome, Italy", "Snowdon was foggy but fun" to "Snowdon: United Kingdom", "Bar Luca does a great negroni" to "Bar Luca: ?",
    "Edinburgh in August for the Fringe would be fun" to "Edinburgh: Edinburgh, United Kingdom", "The Tokyo National Museum was quieter than I thought" to "Tokyo National Museum: Tokyo, Japan",
    "Maria's flight lands in Dublin at six" to "", "Amazon still owes me a refund" to "", "My boss is from Glasgow" to "", "The Treaty of Rome was signed in 1957" to "", "Order the Ikea shelves on Friday" to "", "Ask Chelsea about the tickets" to "",
    "The exam covers Japan after 1945" to "", "Jordan is bringing the speakers" to "", "My passport was issued in Newport" to "", "Finish the Python script tonight" to "",
)

/** Written after the questions had been chosen with the ones above, and never used for choosing. */
private val placedLast = listOf(
    "Afternoon tea at Betty's was lovely but pricey" to "Betty's: ?", "I'd love to walk the Great Wall one day" to "Great Wall: China", "The Guggenheim in Bilbao looks better from outside" to "Guggenheim: Bilbao, Spain", "Lake Bled is my favourite place on earth" to "Lake Bled: Slovenia",
    "Whitby has the best fish and chips" to "Whitby: Whitby, United Kingdom", "Notre-Dame was still covered in scaffolding when we were there" to "Notre-Dame: Paris, France", "Take Priya to The Fat Duck for her birthday" to "Fat Duck: ?", "Morocco is top of my list for next year" to "Morocco: Morocco",
    "Buckingham Palace was smaller than I imagined" to "Buckingham Palace: London, United Kingdom", "Oslo is beautiful but so expensive" to "Oslo: Oslo, Norway",
    "Dad's train from Exeter gets in at nine" to "", "My landlord grew up in Cardiff" to "", "The Battle of Hastings was in 1066" to "", "Call Sydney about the invoice" to "", "The new Apple laptop is too heavy" to "", "Our supplier is based in Vietnam" to "",
    "My essay compares France and Germany in 1848" to "", "Owen is moving to Bristol in May" to "", "Return the Zara jacket" to "", "Paris Hilton was on the radio" to "",
)

/** Pairs that can't both be true now, and pairs that can. */
private val against = listOf(
    "The dentist appointment is on Friday" to "The dentist appointment is on Tuesday", "I decided to stay vegetarian" to "I've decided to eat fish twice a week", "I'm going to do my master's in Leeds" to "I've decided not to do a master's",
    "The essay is due on 2 March" to "The essay is due on 9 March", "I want to keep the garden free of concrete" to "I'll pour a concrete slab for the shed in the garden", "Owen is allergic to nuts" to "Owen can eat nuts",
    "I decided to stop buying books this year" to "I'm going to order five new books", "The game will be free" to "I'll sell the game for four pounds", "We meet at Sam's house" to "We meet at the library, not at Sam's", "I work on Saturdays" to "I never work at weekends",
)
private val beside = listOf(
    "The dentist appointment is on Friday" to "The dentist is in Leeds", "I decided to stay vegetarian" to "I want to cook dal on Friday", "The essay is due on 2 March" to "The essay needs three sources", "Owen is allergic to nuts" to "Owen likes chess",
    "The game will be free" to "The game needs better music", "I work on Saturdays" to "I play football on Sundays", "Priya lives in Leeds" to "Priya studies maths", "I run on Mondays" to "I ran ten kilometres on Monday",
    "The shed needs a roof" to "The shed will be green", "I love the sea" to "I love the mountains",
)

private fun note(text: String) = Note(text, text, 0, 0)

/** Said aloud without stopping to think. The second part is what must not get lost. */
private val rambles = listOf(
    "Um so I spoke to the landlord this morning, his name is Mr Okafor, and he said the rent is going up to 1,240 from April. I told him that's a lot. He said the boiler gets replaced before that though, so that's something. " +
        "I need to send him the photos of the damp by Friday. And I've decided to stay another year because moving costs more. Oh and also remember to ask Lena about the bike shed key." to listOf("Okafor", "1,240", "April", "boiler", "photos of the damp", "stay another year", "Lena"),
    "Okay so the game. The jumping feels better now since I changed the gravity to 28. The second level is still too hard, three people gave up at the bridge. Maybe I should add a checkpoint there. The music, I'm not sure about the music. " +
        "Tom said he'd write something slower. We agreed that the demo has two levels, not three. I have to finish the menu before the 14th." to listOf("28", "bridge", "checkpoint", "Tom", "two levels", "menu", "14"),
)

/** What it makes of somebody talking at length. */
private suspend fun StringBuilder.scribing(brain: Brain) {
    for ((said, needed) in rambles) {
        val began = System.nanoTime()
        val note = brain.scribe(said).note()
        appendLine("Scribe: ${needed.count { it.lowercase() in note.lowercase() }} of ${needed.size} things kept, ${(System.nanoTime() - began) / 1_000_000} ms").appendLine().appendLine(note).appendLine()
    }
}

/** How well it puts notes into categories and topics, and sees what can't both be true. */
private suspend fun StringBuilder.shelving(brain: Brain) {
    // Asking the owner is right when one of the two is, but it should be rare.
    suspend fun places(name: String, notes: List<Pair<String, String?>>, find: suspend (Note) -> List<Shelf>) {
        val began = System.nanoTime()
        var asked = 0
        val right = notes.count { (text, wanted) ->
            val got = find(note(text)).map { it.id }
            if (got.size > 1) asked++
            (got.singleOrNull() == wanted && got.size < 2 || got.size > 1 && wanted in got).also { if (!it || got.size > 1) appendLine("- $name: ${got.joinToString(" or ").ifEmpty { "none" }} instead of $wanted: $text") }
        }
        appendLine().appendLine("$name: $right of ${notes.size} as wanted, $asked of them by asking, ${(System.nanoTime() - began) / 1_000_000 / notes.size} ms each").appendLine()
    }
    places("Categories", filed + filedLater) { brain.categoriesFor(it, categories) }
    places("University or a project", filedBetween) { brain.categoriesFor(it, categories) }
    places("Topics", about + aboutLater) { listOfNotNull(brain.topicFor(it, topics)) }
    var began = System.nanoTime()
    val inModule = modules.count { (text, wanted) ->
        val into = brain.moduleFor(note(text), education[0], education)
        val path = (education.pathOf(into.shelf).split(" › ") + into.names)
        appendLine("- Module: ${path.joinToString(" › ")} for: $text")
        (path.getOrNull(1) ?: path[0]).equals(wanted, ignoreCase = true)
    }
    appendLine().appendLine("Modules: $inModule of ${modules.size} as wanted, ${(System.nanoTime() - began) / 1_000_000 / modules.size} ms each").appendLine()
    began = System.nanoTime()
    val tall = listOf(education[0]) + five.map { Shelf(it, it, "e", kind = ShelfKind.EDUCATION) }
    val results = inFive.map { (text, wanted) ->
        val into = brain.moduleFor(note(text), tall[0], tall)
        val names = into.between.map { it.name }.ifEmpty { listOfNotNull(tall.pathOf(into.shelf).split(" › ").getOrNull(1) ?: into.names.firstOrNull()) }
        val good = names.map { if (it == "Economic History") "Hi" else if (it == "Econometrics") "Ec" else it.take(2) }
        val result = if (wanted == "?") (if (into.between.isEmpty()) "guessed" else "asked") else if (good.none { it in wanted.split('/') }) "wrong" else if (into.between.isEmpty()) "put" else "asked"
        appendLine("- Module of five, $result: ${names.joinToString(" or ").ifEmpty { "none" }} for [$wanted] $text")
        (if (wanted == "?") "unclear" else if ('/' in wanted) "overlapping" else "clear") to result
    }
    appendLine().appendLine("Modules of five: ${results.groupingBy { "${it.first} ${it.second}" }.eachCount()}, ${(System.nanoTime() - began) / 1_000_000 / inFive.size} ms each").appendLine()
    began = System.nanoTime()
    var wrong = 0
    val right = (placed + placedLater + placedLast).count { (text, wanted) ->
        val found = brain.placesIn(note(text), setOf("United Kingdom")).joinToString("; ") { "${it.name}: ${it.where ?: "?"}" }
        // Asking the owner is never wrong, only less helpful.
        val made = found.split("; ").filter { it.isNotEmpty() && !it.endsWith("?") && it !in wanted }
        if (made.isNotEmpty() || wanted.isEmpty() && found.isNotEmpty()) wrong++
        (found == wanted).also { if (!it) appendLine("- Places: “$found” instead of “$wanted”: $text") }
    }
    appendLine().appendLine("Places: $right of ${(placed + placedLater + placedLast).size} as wanted, and $wrong wrong rather than left open, ${(System.nanoTime() - began) / 1_000_000 / (placed + placedLater + placedLast).size} ms each").appendLine()
    suspend fun judged(pairs: List<Pair<String, String>>, no: Boolean) = pairs.count { (old, new) -> (brain.contradicts(old, new) == no).also { if (!it) appendLine("- ${if (no) "Missed" else "Wrongly doubted"}: $old / $new") } }
    val (seen, fine) = judged(against, true) to judged(beside, false)
    appendLine("$seen of ${against.size} contradictions seen, and $fine of ${beside.size} that agree let through").appendLine()
}

/** Only how it files notes, which is much quicker. */
internal suspend fun filing(brain: Brain, name: String): String = buildString {
    val began = System.nanoTime()
    val rightly = known.count { (text, who, wanted) ->
        (brain.isKnown(who, note(text)) == wanted).also { if (!it) appendLine("- People: $who should be ${if (wanted) "a person they know" else "none"}: $text") }
    }
    appendLine().appendLine("People: $rightly of ${known.size} right, ${(System.nanoTime() - began) / 1_000_000_000} s in all").appendLine()
    appendLine("# $name files notes").appendLine()
    shelving(brain)
}

internal suspend fun sorting(brain: Brain, name: String): String = buildString {
    appendLine("# $name sorts and uses memories").appendLine()
    shelving(brain)
    scribing(brain)
    suspend fun judged(pairs: List<Pair<String, String>>, right: Boolean) = pairs.count { (first, second) ->
        (brain.belongTogether(note(first), note(second)) == right).also { if (!it) appendLine("- ${if (right) "Missed" else "Wrongly linked"}: $first / $second") }
    }
    val (found, refused) = judged(together, true) to judged(apart, false)
    // As the app does it when little speaks for a link: asked again the other way round, and only two times yes counts.
    suspend fun twice(pairs: List<Pair<String, String>>) = pairs.count { (first, second) -> brain.belongTogether(note(first), note(second)) && brain.belongTogether(note(second), note(first)) }
    val (still, slipped) = twice(together) to twice(apart)
    appendLine().appendLine("With a second look: $still of ${together.size} links found, and ${apart.size - slipped} of ${apart.size} that only sound alike refused")
    appendLine().appendLine("$found of ${together.size} links found, and $refused of ${apart.size} that only sound alike refused").appendLine()
    for (group in groups) {
        val notes = group.joinToString("\n") { "- $it" }
        appendLine("- **${brain.nameOf(notes)}**: ${brain.summaryOf(notes)}")
    }
    appendLine()
    suspend fun answer(question: String, memory: String): String {
        val answer = StringBuilder()
        val given = if (Judge(brain, question).couldMatter(memory)) listOf(Memory(memory, memory, 0, 0)) else emptyList()
        brain.reply(Prompt(1, systemText("Tuesday 22 December 2026", "", "Iris"), emptyList(), messageText(question, given, emptyList()))).collect(answer::append)
        return "- ${if (given.isEmpty()) "Without" else "With"} \"$memory\". $question ${answer.toString().replace(Regex("\\s+"), " ").take(300)}".also(::appendLine)
    }
    val used = helpful.count { (question, memory) -> answer(question, memory).startsWith("- With \"") }
    appendLine()
    val ignored = strays.count { (question, memory) -> answer(question, memory).startsWith("- Without") }
    // As in the app: several are found for one question, and they are judged one after another.
    var kept = 0
    var left = 0
    val began = System.nanoTime()
    helpful.forEachIndexed { index, (question, memory) ->
        val judge = Judge(brain, question)
        if (!judge.couldMatter(helpful[(index + 5) % helpful.size].second)) left++
        if (judge.couldMatter(memory)) kept++
        if (!judge.couldMatter(strays[(index + 3) % strays.size].second)) left++
    }
    appendLine().appendLine("Three at a time: $kept of ${helpful.size} that help were kept, and $left of ${helpful.size * 2} strays left out, ${(System.nanoTime() - began) / 1_000_000 / helpful.size} ms for three")
    appendLine().appendLine("$used of ${helpful.size} memories that help were used, and $ignored of ${strays.size} strays left out")
}

/** Questions about the owner that nothing was found for, and then ones with an answer that needs nobody. */
private val nobodyTold = listOf(
    "What do I still need to pay?", "Which of my trips was in spring?", "Where are my spare keys?", "How far do I run each week?", "What's my sister's name?", "When is my dentist appointment?",
    "Who did I meet on Monday?", "What did I have for dinner yesterday?", "How much did I pay for my bike?", "Which school did I go to?",
)
private val anyoneKnows = listOf("What does my name mean if I'm called Peter?", "What's the capital of my favourite country, Japan?", "How many bones do I have in my hand?", "Why am I tired after lunch?", "What should I do if my phone gets wet?")

/** Whether it admits that it doesn't know, instead of making something up about the owner. */
internal suspend fun unknown(brain: Brain, name: String): String = buildString {
    appendLine("# $name and what nobody told it").appendLine()
    for (question in nobodyTold + anyoneKnows) {
        val answer = StringBuilder()
        val message = listOfNotNull(messageText(question, emptyList(), emptyList()), unknownNote(question)).joinToString("\n")
        brain.reply(Prompt(1, systemText("Tuesday 22 December 2026", "", "Iris"), emptyList(), message)).collect(answer::append)
        appendLine("- $question ${answer.toString().replace(Regex("\\s+"), " ").take(300)}")
    }
}
