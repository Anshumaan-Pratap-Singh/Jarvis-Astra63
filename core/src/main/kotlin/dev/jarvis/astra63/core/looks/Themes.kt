package dev.jarvis.astra63.core.looks

// What it takes to look like someone. Each line is written as Look.read reads it, with words for the colours.

private val WRITTEN = """
devil, the devil, demon, satan = skin: crimson; hair: black; beard: black; moustache: black; eyebrows: black; eyes: yellow; wear: horns
angel, an angel = all: white; hair: gold; wear: halo; wear: wings; brightness: 1.2
robot, android, cyborg, machine, terminator = all: silver; eyes: red; hair: steel; wear: antennae | grey
zombie, undead, walking dead = skin: sage; hair: charcoal; beard: moss; eyes: yellow; lips: maroon; teeth: mustard; brightness: 0.85
clown, jester, joker, the joker = skin: white; hair: green; lips: red; eyebrows: black; beard: orange; wear: clown nose; wear: bow tie
pirate, captain, captain hook, jack sparrow = skin: tan; hair: dark brown; beard: dark brown; moustache: dark brown; eyebrows: dark brown; wear: pirate hat; wear: eye patch; wear: earrings
king, emperor, prince = wear: crown; wear: cape; beard: grey
queen, princess, empress = wear: crown; wear: necklace; lips: red; hair: blonde
wizard, gandalf, merlin, dumbledore, sorcerer, magician = beard: white; hair: white; moustache: white; eyebrows: white; wear: wizard hat
witch, hag = skin: green; hair: black; wear: wizard hat | black; nose: 1.8; eyes: yellow
alien, martian, extraterrestrial = skin: bright green; hair: lime; beard: lime; eyebrows: lime; eyes: black; wear: antennae
ghost, spirit, spook, phantom = all: ice blue; solid: 0.38; eyes: white
vampire, dracula, count dracula = skin: pale grey; hair: black; beard: black; moustache: black; eyebrows: black; eyes: red; lips: blood; wear: fangs; wear: cape | black
hulk, the hulk, incredible hulk, the incredible hulk = skin: green; hair: black; beard: black; eyebrows: black; width: 1.2; size: 1.2
smurf, a smurf, avatar = skin: sky blue; hair: navy; beard: white; wear: beanie | white
statue, marble statue, sculpture, stone statue = all: marble; eyes: white
gold statue, golden statue, midas, oscar = all: gold; eyes: gold; brightness: 1.25
santa, santa claus, father christmas, saint nicholas = skin: peach; beard: white; hair: white; moustache: white; eyebrows: white; lips: red; wear: santa hat
elf, christmas elf = skin: peach; hair: ginger; ears: 1.9; wear: santa hat | green
reindeer, rudolph = all: brown; wear: antlers; wear: clown nose
christmas tree = all: forest green; halo: christmas; wear: clown nose
snowman, frosty = all: snow; eyes: black; wear: top hat; wear: scarf; nose: 1.7
viking, thor, ragnar, warrior = hair: ginger; beard: ginger; moustache: ginger; eyebrows: ginger; skin: peach; wear: viking helmet
cowboy, sheriff, cowgirl, john wayne = skin: tan; hair: brown; beard: brown; moustache: brown; wear: cowboy hat; wear: bandana
astronaut, spaceman, cosmonaut = wear: space helmet; background: galaxy
superhero, batman, zorro, robin, spider-man = wear: mask; wear: cape
superman = hair: black; wear: cape | red; skin: peach
detective, sherlock, sherlock holmes, gangster, mobster = wear: hat; wear: pipe; beard: brown; hair: brown
gentleman, lord, victorian gentleman, monopoly man = wear: top hat; wear: monocle; wear: bow tie
businessman, office worker, banker, accountant, lawyer = skin: peach; hair: brown; wear: glasses; wear: tie
professor, scientist, teacher, nerd, geek, scholar, academic, librarian = wear: glasses; wear: bow tie
graduate, student = wear: graduation cap; wear: glasses
chef, cook, baker = skin: peach; hair: brown; wear: chef's hat; wear: scarf
doctor, surgeon, nurse, dentist = wear: surgical mask; wear: glasses
dj, gamer, streamer, musician, producer = wear: headphones; wear: sunglasses; background: neon
rockstar, rock star, elvis, rapper, celebrity, film star, movie star = hair: black; wear: sunglasses; wear: necklace
punk, punk rocker, rocker = wear: mohawk; wear: nose ring; hair: black; eyes: lime
hippie, hippy, flower child, hippy girl = all: rainbow; wear: flower crown; wear: glasses
emo, goth, gothic = skin: white; hair: black; beard: black; eyebrows: black; lips: black; eyes: purple; background: black
ninja, spy, assassin, burglar, thief = wear: bandana | black; wear: ninja mask | black; background: charcoal
samurai = hair: black; beard: black; wear: bun | black; wear: bandana | red
roman, roman emperor, caesar, julius caesar, greek god, zeus, olympian = wear: laurel wreath | gold; all: marble
greek, philosopher, ancient greek = wear: laurel wreath
mexican, mariachi = skin: tan; hair: black; beard: black; moustache: black; wear: sombrero
maharaja, raja, indian king, sikh, sultan, punjabi = skin: tan; wear: turban; wear: necklace; beard: black; moustache: black
indian groom, groom = skin: tan; wear: turban | red; wear: garland
bride, hawaiian, hula dancer = wear: flower crown; wear: garland
cat, kitty, kitten = wear: cat ears; eyes: lime
bunny, rabbit, easter bunny = all: white; wear: bunny ears; eyes: pink
unicorn, a unicorn = all: candy; wear: unicorn horn
tiger = all: tiger; wear: cat ears | orange; eyes: lime
leopard, cheetah, jaguar = all: leopard; wear: cat ears | gold; eyes: lime
zebra = all: zebra
ladybird, ladybug, insect = all: ladybird; wear: antennae | black
bee, bumblebee = all: bee; wear: antennae | black; wear: wings
strawberry = all: strawberry; hair: green
pumpkin, jack o lantern, jack-o'-lantern = all: orange; eyes: yellow; hair: green; background: midnight
simpson, homer, homer simpson, bart simpson, emoji, minion, a minion = skin: yellow; hair: brown; wear: goggles
shakespeare, william shakespeare = skin: peach; hair: brown; beard: brown; moustache: brown; wear: ruff
einstein, albert einstein = skin: peach; hair: white; wear: afro | white; moustache: grey; beard: grey
steampunk, inventor = all: bronze; wear: goggles; wear: top hat | brown
fire, flame, human torch, flames = all: fire; eyes: yellow; halo: fire; moving colours: yes; background: dark maroon
ice, ice king, frost, night king = all: ice; eyes: electric blue; halo: snow
water, ocean, sea = all: water; moving colours: yes
galaxy, space, night sky, universe = all: galaxy; eyes: white; background: midnight
rainbow, disco ball, disco = all: rainbow; moving colours: yes
matrix, the matrix, hacker = all: matrix; eyes: lime; background: black; wear: sunglasses
hologram, a hologram, star wars hologram = all: cyan; solid: 0.6; brightness: 1.2
sunset = all: sunset; background: plum
forest, nature, jungle, druid, tree = all: forest; wear: laurel wreath
autumn = all: autumn; background: brown
halloween = all: halloween; wear: wizard hat | black; background: black
christmas = all: christmas; wear: santa hat
valentine, cupid, love, valentine's day = all: pink; wear: heart glasses; wear: halo; lips: red
barbie, barbie doll = skin: peach; hair: blonde; lips: hot pink; beard: hot pink; wear: heart glasses; background: hot pink
birthday, birthday boy, party animal = wear: party hat; halo: rainbow
baby = skin: baby pink; beard: baby pink; hair: blonde; size: 0.75; wear: bow
old man, grandpa, grandfather, grandad = hair: white; beard: white; eyebrows: white; moustache: white; wear: glasses
young man, teenager, younger = skin: peach; hair: brown; beard: brown; moustache: brown; eyebrows: brown; wear: cap
human, real person, real human, person, normal human, man, normal person = skin: peach; hair: brown; beard: brown; moustache: brown; eyebrows: brown; lips: rose; eyes: blue
elton john = wear: star glasses; hair: ginger; background: purple
buddha, gautama = all: gold; wear: bun | gold
shiva, lord shiva, shiv = skin: sky blue; hair: dark brown; wear: bun | dark brown; wear: garland; beard: brown
krishna, lord krishna = skin: royal blue; hair: black; wear: crown; wear: garland; background: gold
skeleton, skull, grim reaper = all: bone; eyes: black; background: black
"""

/** Everyone that a character can dress up as, by each of their names. What they look like is written in lines. */
internal val THEMES: Map<String, String> by lazy {
    buildMap {
        for (line in WRITTEN.lines()) if ('=' in line) {
            val spec = line.substringAfter('=').split(';').joinToString("\n") { it.trim() }
            for (name in line.substringBefore('=').split(',')) put(name.trim().removePrefix("a ").removePrefix("an "), spec)
        }
    }
}

/** The words in [THEMES] and among the flags that are written with a capital letter. */
internal val PROPER: Set<String> by lazy {
    ("satan jack sparrow hook gandalf merlin dumbledore martian dracula avatar midas oscar santa claus christmas saint nicholas rudolph frosty thor ragnar john wayne batman zorro robin superman sherlock holmes victorian elvis caesar julius roman greek zeus mexican maharaja indian sikh punjabi hawaiian easter " +
        "simpson homer bart shakespeare william einstein albert halloween valentine barbie elton buddha gautama shiva shiv krishna lord lantern's valentine's").split(' ').toSet() - setOf("lord", "lantern's") + FLAGS
}
