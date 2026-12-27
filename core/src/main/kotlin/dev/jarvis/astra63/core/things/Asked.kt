package dev.jarvis.astra63.core.things

import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.dyeSaid
import dev.jarvis.astra63.core.looks.blend
import dev.jarvis.astra63.core.looks.brightness

/** Something else that a character can be. [name] has its article, as in "a blue dragon". */
class Form(val name: String, private val make: (Int) -> Cloud) {
    /** It takes a moment to make [many] dots, so don't do it where the app draws. */
    fun cloud(many: Int) = make(many)
}

/** What was found for a request. [instead] is what was asked for, when there is only something like it. */
internal class Found(val form: Form, val instead: String?)

/** What isn't there by itself, but has a near relative. Whoever becomes that says so. */
private val NEAR = near(
    "cow" to "bull|ox|buffalo|bison|yak", "pig" to "boar|hog|warthog", "sheep" to "goat|ram", "rabbit" to "hare", "mouse" to "hamster|squirrel|guinea pig", "duck" to "goose|swan|chicken|hen|rooster|turkey", "eagle" to "phoenix|vulture|griffin",
    "dolphin" to "orca|killer whale|porpoise", "octopus" to "squid|jellyfish|kraken|cuttlefish", "crab" to "lobster|scorpion|crayfish|prawn|shrimp", "crocodile" to "lizard|gecko|chameleon|iguana|komodo dragon", "dinosaur" to "godzilla|velociraptor|raptor|triceratops|stegosaurus|brontosaurus|diplodocus",
    "bee" to "fly|mosquito|dragonfly|hornet", "spider" to "ant|beetle|insect|bug|ladybird|ladybug|cockroach", "monkey" to "gorilla|orangutan|baboon|lemur", "fox" to "wolf|coyote|husky|jackal|werewolf|hyena", "deer" to "moose|antelope|gazelle|elk|impala", "camel" to "llama|alpaca",
    "horse" to "donkey|mule|zebra", "tiger" to "leopard|cheetah|jaguar|panther|lynx", "bear" to "panda|koala", "bird" to "penguin chick|canary|budgie|cuckoo|hummingbird|woodpecker|peacock|flamingo|ostrich",
    "tree" to "bonsai|apple tree|willow", "sunflower" to "daisy|orchid|daffodil|lily|poppy", "apple" to "tomato|orange|peach|pear|cherry|plum", "cake" to "cupcake|muffin", "burger" to "sandwich",
    "saturn" to "jupiter|uranus|neptune|mars|venus|mercury", "volcano" to "mountain|mount everest|everest|mount fuji", "person" to "statue|soldier|baby|girl|boy|dancer|king|queen|knight|ninja|david", "robot" to "transformer|iron man|terminator",
    "bus" to "van|truck|lorry|fire engine|ambulance|minibus|tram", "boat" to "pirate ship|titanic|ferry|canoe|cruise ship|warship", "bicycle" to "motorbike|motorcycle|scooter|moped", "aeroplane" to "concorde|glider|drone|fighter jet", "car" to "jeep|racing car|formula one car|f1 car|van|pickup truck|tractor",
    "house" to "building|hut|barn|church|school|hospital|mansion", "temple" to "museum|bank|acropolis|colosseum", "pyramid" to "sphinx", "taj mahal" to "mosque|cathedral", "skyscraper" to "empire state building|city|big ben|clock tower|burj khalifa|shard|new york",
    "chair" to "throne|stool|sofa|armchair|bench", "teapot" to "kettle|jug", "clock" to "watch|stopwatch", "phone" to "tablet|ipad", "laptop" to "keyboard", "guitar" to "ukulele|banjo|sitar", "violin" to "cello|viola|double bass", "trumpet" to "saxophone|trombone|tuba", "drum" to "tabla|dhol",
    "sword" to "axe|spear|trident|gun", "bottle" to "wine|wine glass", "shoe" to "boot|high heel", "crescent" to "eclipse",
)

/** The same thing in another colour. */
private val COLOURED = near(
    "bird=black" to "crow|raven|blackbird", "bird=green" to "parrot|parakeet", "bird=white" to "dove|white dove", "bird=blue" to "bluebird|kingfisher", "bear=white" to "polar bear", "duck=yellow" to "duckling|chick|rubber duck", "football=orange" to "basketball", "football=lime" to "tennis ball",
    "diamond=red" to "ruby", "diamond=green" to "emerald", "diamond=blue" to "sapphire", "submarine=yellow" to "yellow submarine", "car=red" to "ferrari", "car=yellow" to "lamborghini|taxi", "car=silver" to "tesla|aston martin|porsche", "apple=green" to "green apple|granny smith", "apple=red" to "red apple",
    "rocket=silver" to "starship", "dog=gold" to "golden retriever|labrador", "person=marble" to "greek statue|marble statue", "person=gold" to "oscar|golden statue", "heart=gold" to "heart of gold", "horse=black" to "black beauty", "spider=black" to "black widow", "tree=pink" to "cherry blossom|cherry blossom tree|cherry tree|sakura",
)

private fun near(vararg all: Pair<String, String>) = buildMap { for ((to, names) in all) for (name in names.split('|')) put(name, to) }

private val BY_NAME by lazy { buildMap { for (thing in Things.all) for (name in thing.names) putIfAbsent(name, thing) } }

private val ARTICLE = Regex("^(?:an?|the|some|one|my|your|his) ")

/** What doesn't change which thing it is. */
private val OPINION = Regex("^(?:(?:very|really|super|big|huge|giant|large|gigantic|massive|enormous|little|small|tiny|mini|cute|scary|fierce|friendly|beautiful|pretty|lovely|nice|cool|awesome|amazing|epic|majestic|magnificent|real|realistic|proper|detailed|3-?d|three dimensional|solid|flying|roaring|sitting|standing|old|young|baby|happy|angry|mighty|fluffy|fat|perfect|simple|single|whole|full|model|figure|wild) )+")
private val SOLID = Regex(" (?:in (?:3-?d|three dimensions|space)|3-?d|model|shape|please|for me|now)$")

/** What kind of thing it is, said behind it, as in "a lotus flower". */
private val KIND = Regex(" (?:flower|blossom|plant|animal|bird|fruit|vegetable|creature|monster|insect|building|monument|instrument|toy|vehicle|symbol|sign|planet)s?$")
/** The same in front of it, as in "the planet Mars". */
private val KIND_FIRST = Regex("^(?:planet|lord|god|goddess) (?=\\w)")

/** Words that say it is more than one thing. */
private val JOINS = setOf("a", "an", "the", "of", "on", "in", "at", "to", "with", "and", "or", "for", "from", "under", "over", "by", "my", "your")
/** Their last word says nothing about how they look. */
private val MISNAMED = setOf("hot dog", "corn dog", "prairie dog", "sea lion", "sea horse", "guinea pig", "ant lion", "tv star", "movie star", "pop star", "rock star", "film star", "book worm", "love letter")
private val IN_COLOUR = Regex("^(.+?) (?:in|made (?:out )?of|made from|that is|which is|coloured|with) (.+)$")

/** The thing that [words], such as "a big blue dragon", name. With [near] it may also be something that only looks like it. */
internal fun formNamed(words: String, near: Boolean = true): Found? {
    var text = words.lowercase().replace('’', '\'').trim(' ', '.', '!', '?', ',')
    val article = if (text.startsWith("the ")) "the " else null
    while (true) text = text.replace(SOLID, "").replace(ARTICLE, "").takeIf { it != text } ?: break
    val said = text
    thing(text, article, near)?.let { return it }
    text = text.replace(OPINION, "")
    thing(text, article, near)?.let { return it }
    // "Blue dragon" and "dragon made of gold".
    val parts = text.split(' ')
    for (n in minOf(parts.size - 1, 6) downTo 1) {
        val dye = dyeSaid(parts.take(n).joinToString(" ").removeSuffix(" coloured").removeSuffix(" colored")) ?: continue
        thing(parts.drop(n).joinToString(" ").replace(OPINION, ""), article, near)?.let { return it.dyed(dye, parts.take(n).joinToString(" "), said) }
    }
    IN_COLOUR.matchEntire(text)?.let { match ->
        val dye = dyeSaid(match.groupValues[2]) ?: return null
        return thing(match.groupValues[1], article, near)?.dyed(dye, null, said)
    }
    val bare = text.replace(KIND, "").replace(KIND_FIRST, "")
    if (bare != text) formNamed(bare, near)?.let { return it }
    // "A wedding cake" is at least a cake.
    if (near && parts.size in 2..3 && text !in MISNAMED && parts.none(JOINS::contains)) thing(parts.last(), null, near = true)?.let { return Found(it.form, plainly(said, article)) }
    return null
}

/** What [being], such as "a blue dragon", is in another colour. */
internal fun repainted(being: String, dye: Dye, word: String): Found? {
    val parts = being.replace(ARTICLE, "").split(' ')
    // Without the colour that it has now.
    val bare = (parts.size - 1 downTo 1).firstOrNull { dyeSaid(parts.take(it).joinToString(" ")) != null }?.let { parts.drop(it) } ?: parts
    val article = if (being.startsWith("the ")) "the " else null
    return thing(bare.joinToString(" ").lowercase(), article, near = false)?.dyed(dye, word, being)
}

private fun Found.dyed(dye: Dye, first: String?, said: String): Found {
    val plain = form.name.substringAfter(' ')
    val name = if (first != null) "$first $plain" else if (instead == null) said else "$plain ${said.substringAfter(' ')}"
    return Found(Form((if (form.name.startsWith("the ")) "the " else articled("")) .let { if (it == "the ") it + name else articled(name) }) { form.cloud(it).recoloured(dye) }, instead)
}

private fun articled(name: String) = if (name.isEmpty()) "" else (if (name[0] in "aeiou" && !name.startsWith("uni") && !name.startsWith("eu")) "an " else "a ") + name

private fun thing(text: String, article: String?, near: Boolean): Found? {
    for (name in listOf(text, text.removeSuffix("s"), text.removeSuffix("es"), text.removeSuffix("ies") + "y", text.removeSuffix("ves") + "f").distinct()) {
        KEPT[name]?.let { kept -> return Found(Form(kept.called(name, article), kept::cloud), null) }
        COLOURED[name]?.split('=')?.let { (thing, colour) -> return Found(Form(plainly(name, article)) { BY_NAME.getValue(thing).cloud(it).recoloured(checkNotNull(dyeSaid(colour))) }, null) }
        NEAR[name]?.let { other -> return if (near) Found(Form(plainly(other, null)) { BY_NAME.getValue(other).cloud(it) }, plainly(name, article)) else null }
        BY_NAME[name]?.let { thing -> return Found(Form(plainly(name, article), thing::cloud), null) }
    }
    return null
}

/** There is only one of these, so they are never "a sun". */
private val ONLY = setOf("sun", "moon", "earth", "taj mahal", "eiffel tower", "great pyramid", "parthenon", "golden gate bridge", "world", "titanic", "sphinx")
private val NAMES = mapOf("eiffel tower" to "Eiffel Tower", "taj mahal" to "Taj Mahal", "earth" to "Earth", "saturn" to "Saturn", "parthenon" to "Parthenon", "golden gate bridge" to "Golden Gate Bridge", "dna" to "DNA", "ferrari" to "Ferrari", "lamborghini" to "Lamborghini", "tesla" to "Tesla", "christmas tree" to "Christmas tree",
    "jupiter" to "Jupiter", "mars" to "Mars", "venus" to "Venus", "neptune" to "Neptune", "uranus" to "Uranus", "mercury" to "Mercury", "everest" to "Everest", "mount everest" to "Mount Everest", "mount fuji" to "Mount Fuji", "titanic" to "Titanic", "ufo" to "UFO", "tv" to "TV", "godzilla" to "Godzilla", "big ben" to "Big Ben")
private val BARE = setOf("saturn", "jupiter", "mars", "venus", "neptune", "uranus", "mercury", "dna", "earth", "paris", "everest", "mount everest", "mount fuji", "godzilla", "big ben", "new york", "iron man", "lightning", "fire", "wine", "glasses", "sunglasses", "spectacles", "coffee", "tea", "drums")

/** By its other names it is called as was asked, unless there is only one of it. */
private fun Kept.called(name: String, article: String?): String = written?.takeIf { name == names.first() || !it.startsWith("a ") && !it.startsWith("an ") } ?: plainly(name, article)

private fun plainly(name: String, article: String?): String {
    val written = NAMES[name] ?: name
    return if (name in BARE && !(name == "earth" && article != null)) written else if (article != null || name in ONLY) "the $written" else if (name == "ufo") "a UFO" else articled(written)
}

/** The same with [dye] in place of the colour that most of it has. Lighter and darker places stay so. */
internal fun Cloud.recoloured(dye: Dye): Cloud {
    if (size == 0) return this
    fun part(rgb: Int, k: Int) = rgb shr (16 - 8 * k) and 255
    fun top(rgb: Int) = (0..2).maxOf { part(rgb, it) }.coerceAtLeast(1)
    val seen = colours.toList().groupingBy { it }.eachCount()
    // What was photographed has one colour in many shades, so there
    // the most common kind of colour counts, in all its shades, and rather a strong one than black, white or grey.
    val shaded = seen.size > 40
    val main = if (!shaded) seen.maxBy { it.value }.key else {
        // A blue tulip has blue petals and not a blue stem.
        fun strong(rgb: Int) = top(rgb) > 60 && (0..2).minOf { part(rgb, it) } * 2 < top(rgb)
        val (green, other) = seen.entries.partition { part(it.key, 1) > maxOf(part(it.key, 0), part(it.key, 2)) }
        val petals = other.filter { strong(it.key) }
        val these = if (petals.sumOf { it.value } * 2 > green.sumOf { it.value }) petals else seen.entries
        val kind = these.groupBy { (rgb, _) -> (0..2).map { part(rgb, it) / 52 } }.maxBy { (kind, same) -> same.sumOf { it.value } * (1 + kind.max() - kind.min()) }.value
        val many = kind.sumOf { it.value }
        (0..2).fold(0) { rgb, k -> rgb shl 8 or (kind.sumOf { part(it.key, k).toLong() * it.value } / many).toInt() }
    }
    /** How different the two are when both are equally bright. What is nearly black is like nothing else. */
    fun apart(rgb: Int) = if (top(rgb) * 5 < top(main)) 255f else (0..2).maxOf { kotlin.math.abs(part(rgb, it) / top(rgb).toFloat() - part(main, it) / top(main).toFloat()) } * 200
    var low = Float.MAX_VALUE; var high = -Float.MAX_VALUE; var reach = 1e-6f
    for (i in 0 until size) { low = minOf(low, at[i * 3 + 1]); high = maxOf(high, at[i * 3 + 1]); reach = maxOf(reach, kotlin.math.abs(at[i * 3])) }
    val tall = maxOf(high - low, 1e-6f)
    var seed = 11
    return Cloud(at, ways, IntArray(size) { i ->
        seed = seed * 1103515245 + 12345
        val old = colours[i]
        val far = (0..2).maxOf { kotlin.math.abs(part(old, it) - part(main, it)) }.toFloat().let { if (shaded) minOf(it, apart(old)) else it }
        val share = (1 - (far - 46) / 40f).coerceIn(0f, 1f)
        if (share == 0f) old else {
            val shade = (brightness(old) + 0.12f) / (brightness(main) + 0.12f)
            val new = dye.at(at[i * 3] / reach, 2 * (at[i * 3 + 1] - low) / tall - 1, (seed ushr 8 and 0xffff) / 65536f)
            blend(old, if (shade < 1) blend(0x000000, new, shade.coerceAtLeast(0.35f)) else blend(new, 0xFFFFFF, ((shade - 1) * 0.5f).coerceIn(0f, 0.5f)), share)
        }
    }, apart)
}
