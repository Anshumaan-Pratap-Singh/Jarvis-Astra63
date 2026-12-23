package dev.jarvis.astra63.core.looks

// Well-known people. A character keeps his own face, so these are the hair, the clothes and the build that people know
// them by. A beard or a moustache that they never had gets the colour of the skin.

private val WRITTEN = """
Abraham Lincoln, abe lincoln, honest abe, president lincoln, lincoln = skin: peach; hair: black; beard: black; moustache: peach; eyebrows: black; wear: top hat; wear: bow tie | black; height: 1.15; width: 0.86
George Washington, president washington = skin: peach; hair: white; beard: peach; moustache: peach; eyebrows: grey; wear: scarf | white
Benjamin Franklin, ben franklin = skin: peach; hair: grey; beard: peach; moustache: peach; eyebrows: grey; wear: glasses; wear: scarf | white
Barack Obama, obama, president obama = skin: brown; hair: black; beard: brown; moustache: brown; eyebrows: black; ears: 1.4; wear: tie | navy
John F Kennedy, john kennedy, jfk, president kennedy, kennedy = skin: peach; hair: brown; beard: peach; moustache: peach; eyebrows: brown; wear: tie | navy
Donald Trump, trump, president trump = skin: peach; hair: blonde; beard: peach; moustache: peach; eyebrows: blonde; wear: tie | red
Joe Biden, biden, president biden = skin: peach; hair: white; beard: peach; moustache: peach; eyebrows: white; wear: sunglasses; wear: tie | blue
Winston Churchill, churchill = skin: peach; hair: grey; beard: peach; moustache: peach; eyebrows: grey; wear: bowler hat; wear: bow tie | navy; width: 1.15
Queen Elizabeth, queen elizabeth ii, the queen of england = skin: peach; hair: white; beard: peach; moustache: peach; lips: red; wear: crown; wear: necklace | white
King Charles, charles iii, prince charles = skin: peach; hair: grey; beard: peach; moustache: peach; ears: 1.6; wear: crown
Mahatma Gandhi, gandhi, ghandi, mahatma ghandi, gandhiji = skin: tan; beard: tan; moustache: grey; eyebrows: grey; wear: bald cap; wear: glasses; width: 0.88; ears: 1.3
Narendra Modi, modi, modi ji = skin: tan; hair: white; beard: white; moustache: white; eyebrows: grey; wear: glasses
Rabindranath Tagore, tagore = skin: tan; hair: white; beard: white; moustache: white; eyebrows: white
Srinivasa Ramanujan, ramanujan = skin: tan; hair: black; beard: tan; moustache: tan; eyebrows: black; wear: tie | black
Swami Vivekananda, vivekananda = skin: tan; beard: tan; moustache: tan; eyebrows: black; wear: turban | orange
Shah Rukh Khan, shahrukh khan, srk = skin: tan; hair: black; beard: tan; moustache: tan; eyebrows: black; wear: sunglasses
Nelson Mandela, mandela = skin: brown; hair: white; beard: brown; moustache: brown; eyebrows: grey; wear: necklace
Martin Luther King, martin luther king jr, mlk, dr king = skin: brown; hair: black; beard: brown; moustache: black; eyebrows: black; wear: tie | black
Muhammad Ali, mohammed ali = skin: brown; hair: black; beard: brown; moustache: brown; eyebrows: black
Napoleon Bonaparte, napoleon = skin: peach; hair: brown; beard: peach; moustache: peach; eyebrows: brown; wear: pirate hat; wear: scarf | white
Cleopatra, queen cleopatra = skin: tan; beard: tan; moustache: tan; eyebrows: black; lips: red; wear: wig | black; wear: necklace; eyes: lime
Genghis Khan, chinggis khan = skin: tan; hair: black; beard: black; moustache: black; eyebrows: black; wear: viking helmet
Leonardo da Vinci, da vinci, leonardo = skin: peach; hair: grey; beard: grey; moustache: grey; eyebrows: grey; wear: beanie | dark red
Michelangelo = skin: peach; hair: brown; beard: grey; moustache: grey; eyebrows: brown
Vincent van Gogh, van gogh, vincent = skin: peach; hair: ginger; beard: ginger; moustache: ginger; eyebrows: ginger; eyes: green; wear: hat | gold; background: royal blue
Salvador Dali, dali, salvador dalí, dalí = skin: peach; hair: black; beard: peach; moustache: peach; eyebrows: black; wear: handlebar moustache | black
Pablo Picasso, picasso = skin: tan; beard: tan; moustache: tan; eyebrows: grey; wear: bald cap; wear: scarf | navy
Frida Kahlo, frida, kahlo = skin: tan; hair: black; beard: tan; moustache: tan; eyebrows: black; lips: red; wear: flower crown; wear: earrings; wear: necklace
Andy Warhol, warhol = skin: peach; hair: white; beard: peach; moustache: peach; wear: glasses; background: hot pink
Isaac Newton, sir isaac newton, newton = skin: peach; beard: peach; moustache: peach; eyebrows: grey; wear: wig | grey; wear: scarf | white
Galileo Galilei, galileo = skin: peach; hair: grey; beard: grey; moustache: grey; eyebrows: grey; wear: ruff
Charles Darwin, darwin = skin: peach; beard: white; moustache: white; eyebrows: white; wear: bald cap
Nikola Tesla, tesla = skin: peach; hair: black; beard: peach; moustache: black; eyebrows: black; wear: bow tie | black; width: 0.88; background: midnight
Thomas Edison, edison = skin: peach; hair: grey; beard: peach; moustache: peach; eyebrows: grey; wear: bow tie | black
Marie Curie, madame curie, curie = skin: peach; beard: peach; moustache: peach; wear: bun | brown; background: dark green
Alan Turing, turing = skin: peach; hair: dark brown; beard: peach; moustache: peach; eyebrows: dark brown; wear: tie
Stephen Hawking, hawking = skin: peach; hair: brown; beard: peach; moustache: peach; eyebrows: brown; wear: glasses; background: galaxy
Carl Sagan, sagan = skin: peach; hair: dark brown; beard: peach; moustache: peach; eyebrows: dark brown; wear: scarf | orange; background: galaxy
Sigmund Freud, freud = skin: peach; hair: grey; beard: white; moustache: white; eyebrows: grey; wear: glasses; wear: pipe; wear: bow tie | black
Karl Marx, marx = skin: peach; hair: grey; beard: grey; moustache: charcoal; eyebrows: charcoal; wear: bow tie | black; width: 1.12
Friedrich Nietzsche, nietzsche, nietzche = skin: peach; hair: dark brown; beard: peach; moustache: dark brown; eyebrows: dark brown; wear: handlebar moustache | dark brown
Socrates = skin: peach; hair: grey; beard: grey; moustache: grey; eyebrows: grey; nose: 1.4; width: 1.1
Aristotle = skin: peach; hair: brown; beard: brown; moustache: brown; eyebrows: brown
Confucius = skin: tan; hair: black; beard: white; moustache: white; eyebrows: white; wear: bun | black
Marcus Aurelius = skin: marble; hair: marble; beard: marble; moustache: marble; wear: laurel wreath | gold
Charles Dickens, dickens = skin: peach; hair: brown; beard: brown; moustache: brown; eyebrows: brown; wear: bow tie | black
Mark Twain, twain = skin: peach; hair: white; beard: peach; moustache: white; eyebrows: white; wear: bow tie | black
Edgar Allan Poe, poe = skin: pale grey; hair: black; beard: pale grey; moustache: black; eyebrows: black; wear: scarf | black; background: black
Wolfgang Amadeus Mozart, mozart = skin: peach; hair: white; beard: peach; moustache: peach; eyebrows: brown; wear: scarf | white
Ludwig van Beethoven, beethoven = skin: peach; hair: grey; beard: peach; moustache: peach; eyebrows: grey; wear: scarf | red
Johann Sebastian Bach, bach = skin: peach; beard: peach; moustache: peach; eyebrows: grey; wear: wig | white
Charlie Chaplin, chaplin, charles chaplin = skin: snow; hair: black; beard: snow; moustache: black; eyebrows: black; wear: bowler hat; wear: bow tie | black
Marilyn Monroe, marilyn, monroe = skin: peach; hair: blonde; beard: peach; moustache: peach; eyebrows: brown; lips: red; wear: earrings; wear: necklace | white
Alfred Hitchcock, hitchcock = skin: peach; beard: peach; moustache: peach; eyebrows: brown; wear: bald cap; wear: tie | black; width: 1.25
Bruce Lee = skin: tan; hair: black; beard: tan; moustache: tan; eyebrows: black; background: yellow
Mr Bean, rowan atkinson = skin: peach; hair: dark brown; beard: peach; moustache: peach; eyebrows: dark brown; wear: tie | red; ears: 1.4
Michael Jackson, mj = skin: peach; hair: black; beard: peach; moustache: peach; eyebrows: black; wear: hat | black
Freddie Mercury = skin: tan; hair: black; beard: tan; moustache: black; eyebrows: black; background: gold
John Lennon, lennon = skin: peach; beard: peach; moustache: peach; eyebrows: brown; wear: wig | brown; wear: glasses
Bob Marley, marley = skin: brown; beard: black; moustache: black; eyebrows: black; wear: wig | black; background: green, gold, red
David Bowie, bowie, ziggy stardust = skin: peach; hair: ginger; beard: peach; moustache: peach; eyes: electric blue; background: red
Jimi Hendrix, hendrix = skin: brown; beard: brown; moustache: black; eyebrows: black; wear: afro; background: purple
Snoop Dogg, snoop = skin: brown; beard: black; moustache: black; eyebrows: black; wear: wig | black; wear: sunglasses; wear: necklace
Taylor Swift = skin: peach; hair: blonde; beard: peach; moustache: peach; eyebrows: brown; lips: red; wear: wig | blonde
Beyonce, beyoncé = skin: tan; beard: tan; moustache: tan; eyebrows: dark brown; wear: wig | gold; wear: earrings
Steve Jobs, jobs = skin: peach; hair: grey; beard: grey; moustache: grey; eyebrows: grey; wear: glasses; wear: scarf | black
Bill Gates, gates = skin: peach; hair: brown; beard: peach; moustache: peach; eyebrows: brown; wear: glasses
Elon Musk, musk = skin: peach; hair: dark brown; beard: peach; moustache: peach; eyebrows: dark brown; background: galaxy
Mark Zuckerberg, zuckerberg = skin: peach; hair: ginger; beard: peach; moustache: peach; eyebrows: ginger; wear: vr headset
Lionel Messi, messi = skin: peach; hair: brown; beard: brown; moustache: brown; eyebrows: brown; background: sky blue, white
Cristiano Ronaldo, ronaldo = skin: tan; hair: black; beard: tan; moustache: tan; eyebrows: black; background: red
Mario, super mario = skin: peach; hair: brown; beard: peach; moustache: dark brown; eyebrows: dark brown; nose: 1.7; wear: cap | red; width: 1.15
Luigi = skin: peach; hair: brown; beard: peach; moustache: dark brown; eyebrows: dark brown; nose: 1.6; wear: cap | green; height: 1.12
Harry Potter = skin: peach; hair: black; beard: peach; moustache: peach; eyebrows: black; eyes: green; wear: glasses; wear: scarf
Voldemort, lord voldemort = skin: pale grey; beard: pale grey; moustache: pale grey; eyebrows: pale grey; eyes: red; nose: 0.4; wear: bald cap; background: dark green
Yoda, master yoda = skin: green; hair: white; beard: green; moustache: green; eyebrows: white; ears: 2.4; size: 0.85
Darth Vader, vader = all: black; eyes: red; wear: viking helmet | black; wear: cape | black; background: charcoal
Shrek = skin: lime; beard: lime; moustache: lime; eyebrows: brown; wear: bald cap; ears: 1.6; nose: 1.4; width: 1.2
Thanos = skin: purple; beard: purple; moustache: purple; eyebrows: purple; wear: bald cap; width: 1.2; background: galaxy
Popeye = skin: peach; beard: peach; moustache: peach; eyebrows: brown; wear: cap | white; wear: pipe
Willy Wonka, wonka = skin: peach; hair: brown; beard: peach; moustache: peach; eyebrows: brown; wear: top hat | brown; wear: bow tie | gold
"""

/** Someone whom a character can dress up as. [lines] say what that takes. */
internal class Person(val name: String, val lines: String)

private val PEOPLE: Map<String, Person> by lazy {
    buildMap {
        for (line in WRITTEN.lines()) if ('=' in line) {
            val names = line.substringBefore('=').split(',').map { it.trim() }
            val person = Person(names[0], line.substringAfter('=').split(';').joinToString("\n") { it.trim() })
            for (name in names) put(name.lowercase(), person)
        }
    }
}

/** Everyone in the list, once. */
internal fun people(): List<Person> = PEOPLE.values.distinct()

/** Whom [who] means. A long name may be cut short or slightly wrong, as in "abe linc", because speech is often heard like that. */
internal fun personCalled(who: String): Person? {
    val name = who.lowercase().replace('’', '\'').replace(".", "").removeSuffix("'s").trim()
    PEOPLE[name]?.let { return it }
    if (name.length < 6) return null
    val begun = if (' ' in name) PEOPLE.filterKeys { it.startsWith(name) }.values.distinct() else emptyList()
    if (begun.size == 1) return begun[0]
    return PEOPLE.entries.filter { (known, _) -> known.length > 5 && known[0] == name[0] && distance(known, name) <= if (name.length < 9) 1 else 2 }.map { it.value }.distinct().singleOrNull()
}

/** How many letters have to change to get from one to the other. */
private fun distance(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2) return 3
    var row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val next = IntArray(b.length + 1)
        next[0] = i
        for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        row = next
    }
    return row[b.length]
}

private val FIRST_NAMES = ("james john robert michael william david richard joseph thomas charles christopher daniel matthew anthony mark donald steven paul andrew joshua kenneth kevin brian george timothy ronald edward jason jeffrey ryan jacob gary nicholas eric jonathan stephen larry justin scott brandon " +
    "benjamin samuel gregory alexander frank patrick raymond jack dennis jerry tyler aaron jose adam nathan henry douglas zachary peter kyle walter ethan jeremy harold keith christian roger noah gerald carl terry sean austin arthur lawrence jesse dylan bryan joe jordan billy bruce albert willie gabriel " +
    "logan alan juan wayne roy ralph randy eugene vincent bobby russell louis philip johnny tom tim jim bill bob ben sam max leo oscar hugo felix simon ian neil graham colin nigel gordon boris tony rishi keir liz theresa margaret elizabeth mary patricia jennifer linda barbara susan jessica sarah karen " +
    "nancy lisa betty sandra ashley emily kimberly donna michelle carol amanda melissa deborah stephanie rebecca laura sharon cynthia kathleen amy angela anna emma ruth katherine christine helen samantha julia nicole olivia sophia grace rose victoria lady kate meghan diana selena ariana rihanna adele billie " +
    "vladimir volodymyr emmanuel angela xi kim fidel che mao lenin joseph adolf narendra rahul amitabh salman aamir hrithik deepika priyanka virat sachin ms ratan indira jawaharlal sardar subhas bhagat rani lata kylian neymar roger rafael serena usain lebron kobe tiger leonardo brad angelina keanu dwayne " +
    "morgan denzel will chris robert scarlett natalie zendaya timothee pedro ozzy mick keith ringo paul kanye drake travis kendrick jay elton sam greta malala jane oprah ellen ludwig wolfgang johann immanuel rene blaise ernest erwin niels max richard ada grace rosalind katherine").split(' ').toSet()
private val TITLES = Regex("^(?:president|king|queen|prince|princess|sir|dame|mr|mrs|ms|miss|dr|doctor|pope|saint|chancellor|prime minister|emperor|empress|general|captain|lord|lady|guru|swami) (?!of\\b)[\\p{L}'’.-]+(?: [\\p{L}'’.-]+){0,3}$", RegexOption.IGNORE_CASE)

/** Whether [who] is probably somebody's name and not a thing. */
internal fun seemsPerson(who: String): Boolean {
    if (personCalled(who) != null || TITLES.matches(who)) return true
    val words = who.lowercase().split(' ')
    return words.size in 2..4 && words[0] in FIRST_NAMES && words.none { it in setOf("the", "of", "a", "an", "and", "or", "in", "with") }
}
