package dev.jarvis.astra63.core.memory

import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

// Turns sentences into index terms. Memories and requests go through the same steps, so they always agree.

private val spaces = Regex("\\s+")
private val marks = Regex("\\p{M}+")
private val wordPattern = Regex("[\\p{L}\\p{N}]+(?:[-'][\\p{L}\\p{N}]+)*")

/** Straight apostrophes and single spaces, otherwise as written. */
internal fun tidy(text: String) =
    text.replace('’', '\'').replace('‘', '\'').replace(spaces, " ").trim()

/** Plain English has nothing to take apart. */
internal fun fold(text: String): String {
    val tidied = tidy(text)
    return (if (tidied.all { it < '\u0080' }) tidied else marks.replace(Normalizer.normalize(tidied, Normalizer.Form.NFD), "")).lowercase()
}

/** Lower-case words without accents or possessives. A hyphenated word also gives its parts. */
internal fun plainWords(text: String): List<String> = buildList {
    for (match in wordPattern.findAll(fold(text))) {
        val word = match.value.removeSuffix("'s").removeSuffix("s'")
        if ('-' in word) {
            word.split('-').filterTo(this) { it.isNotEmpty() }
            add(word.replace("-", ""))
        } else {
            add(word.replace("'", ""))
        }
    }
}

private val irregular = """
    be:am,is,are,was,were,been have:has,had do:does,did,done go:goes,went,gone buy:bought get:got,gotten see:saw,seen
    eat:ate,eaten drink:drank,drunk drive:drove,driven fly:flew,flown give:gave,given take:took,taken make:made
    leave:left meet:met pay:paid say:said tell:told teach:taught think:thought bring:brought begin:began,begun
    break:broke,broken speak:spoke,spoken write:wrote,written read:reading run:ran,running swim:swam,swum sleep:slept
    keep:kept lose:lost find:found feel:felt sell:sold send:sent spend:spent build:built lend:lent borrow:borrowed
    owe:owed choose:chose,chosen wear:wore,worn win:won hide:hid,hidden grow:grew,grown know:knew,known
    become:became sing:sang,sung sit:sat stand:stood hear:heard hold:held wake:woke,woken forget:forgot,forgotten
    ride:rode,ridden fall:fell,fallen throw:threw,thrown catch:caught fight:fought light:lit learn:learnt
    dream:dreamt burn:burnt
    child:children person:people man:men woman:women foot:feet tooth:teeth mouse:mice life:lives' wife:wives
    knife:knives shelf:shelves half:halves
    die:dying,died lie:lying tie:tying
""".trim().split(Regex("\\s+")).flatMap { entry ->
    val (base, forms) = entry.split(':')
    forms.split(',').map { it to base }
}.toMap()

private val wholeWords = setOf(
    "evening", "morning", "wedding", "sibling", "ceiling", "building", "during", "hundred", "christmas", "always",
    "training", "bus", "gas", "news", "tennis", "chess", "glasses", "clothes", "species", "series", "london", "paris", "wales",
)

private fun Char.isVowel() = this in "aeiouy"

/** Strips everyday endings: "living", "lives" and "lived" all become "liv". */
internal fun stem(word: String): String {
    irregular[word]?.let { return stem(it) }
    if (word.length <= 3 || word in wholeWords || word.any(Char::isDigit)) return word
    var stem = when {
        word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
        word.endsWith("sses") || word.endsWith("xes") || word.endsWith("ches") || word.endsWith("shes") ||
            word.endsWith("zzes") || word.endsWith("oes") -> word.dropLast(2)
        word.endsWith("ss") || word.endsWith("us") || word.endsWith("is") -> word
        word.endsWith("s") -> word.dropLast(1)
        else -> word
    }
    for (ending in listOf("ing", "ied", "ed")) {
        val rest = stem.removeSuffix(ending)
        if (rest.length == stem.length || rest.length < 2 || rest.none(Char::isVowel) || stem.endsWith("eed")) continue
        stem = if (ending == "ied") rest + "y" else rest
        val last = stem.last()
        if (stem.length > 3 && stem[stem.length - 2] == last && !last.isVowel() && (last !in "lsz" || stem.length > 5)) {
            stem = stem.dropLast(1)
        }
        break
    }
    return if (stem.length > 3) stem.removeSuffix("e") else stem
}

/** Different words for one thing. Each line indexes as its first word. */
/** The same few thousand words make up nearly everything that is ever said. */
private val termsKnown = ConcurrentHashMap<String, String>()

private val sameWord = """
    mum mother mam mom mummy mommy ma
    dad father daddy pa papa
    grandma gran granny nan nana grandmother
    grandad grandpa grandfather gramps granddad
    child kid
    partner spouse
    boss manager supervisor
    friend mate pal buddy
    flatmate housemate roommate
    film movie
    tv telly television
    car motor vehicle
    lorry truck
    bike bicycle
    plane aeroplane airplane
    sofa couch settee
    bin rubbish trash garbage
    fridge refrigerator
    hoover vacuum
    university uni
    doctor gp
    toilet loo
    ill sick poorly unwell
    start begin commence
    end finish expire
    fix repair mend
    warranty guarantee
    holiday vacation
    trip journey
    scared afraid frightened terrified
    job occupation profession career
    author writer
    singer vocalist
    marry wed
    wedding marriage
    like love adore enjoy
    hate dislike detest loathe despise
    favourite favorite
    want wish
    pick choose select decide
    buy purchase
    shop store
    call ring
    phone telephone mobile
    big large huge
    small little tiny
    fast quick
    colour color
    autumn fall
    money cash
    cost price
    garden yard
    flat apartment
    lift elevator
    jumper sweater pullover
    trousers pants
    trainers sneakers
    glasses spectacles specs
    medicine medication meds
    present gift
    photo picture pic photograph
    email mail
    meal dish
    pudding dessert
    crisps chips
    football soccer
    rent lease
    keep store stash
    kilo kilogram kg
    umbrella brolly
    collect fetch
    operation surgery
    contract agreement
    support follow
    divorce separate separated divorced
    fly flight
    horror scary
    come visit
    borrow lend
    lawyer solicitor barrister
    baby newborn
    jab vaccination vaccine
    electricity electric
    wifi broadband internet
""".trim().lines().flatMap { line ->
    val group = line.trim().split(' ')
    group.drop(1).map { stem(it) to stem(group[0]) }
}.toMap()

internal fun term(word: String): String {
    termsKnown[word]?.let { return it }
    val term = stem(word).let { sameWord[it] ?: it }
    if (termsKnown.size >= MOST_KNOWN) termsKnown.clear()
    termsKnown[word] = term
    return term
}

private const val MOST_KNOWN = 20_000

/**
 * Subjects people ask about by name but mention by example: "What's my job?" should find "I'm a nurse".
 * Before the bar are names for the subject itself, after it are examples.
 */
private val subjects: List<Triple<String, Set<String>, Set<String>>> = """
    job: job work employ trade occupation | vet nurse doctor dentist teacher lecturer tutor lawyer solicitor barrister accountant engineer plumber electrician builder carpenter joiner mechanic driver pilot chef baker waiter waitress barista bartender cleaner gardener farmer florist hairdresser barber beautician journalist author editor librarian artist painter designer architect photographer musician actor dancer singer programmer developer analyst scientist researcher chemist pharmacist paramedic midwife carer therapist physiotherapist psychologist surgeon optician receptionist secretary administrator manager director consultant banker cashier salesman estate agent postman courier firefighter policeman policewoman police officer soldier sailor translator interpreter decorator plasterer roofer welder butcher fishmonger tailor nanny childminder apprentice intern freelance freelancer self-employed retired shift
    study: study degree course education qualification | university college school sixth student exam module lecture diploma apprenticeship revise homework dissertation nursery primary secondary academy
    school: school | nursery primary secondary academy college
    home: home live address reside town city village | house flat street road avenue lane cottage bungalow postcode
    food: food eat cuisine snack | breakfast lunch dinner tea supper meal takeaway restaurant curry pasta pizza sushi noodles rice bread cheese meat chicken beef pork lamb fish seafood vegetable fruit salad soup sandwich chocolate cake biscuit pudding crisps roast burger spicy olives mushrooms tomato anchovies vegetables carrots peas broccoli cauliflower cabbage spinach kale onion potato lettuce cucumber beans lentils sprouts apple banana orange strawberry grapes eggs yoghurt cereal porridge
    avoid: avoid eat | allergic allergy intolerant vegetarian vegan coeliac halal kosher lactose teetotal
    diet: diet eat meat gluten dairy | vegetarian vegan pescatarian halal kosher coeliac lactose
    drink: drink | coffee tea water juice beer wine cider gin whisky vodka milk squash cola alcohol pint teetotal sober
    allergy: allergy allergic intolerance intolerant react | penicillin peanut pollen hayfever epipen antihistamine
    health: health medicine condition | doctor dentist hospital surgery clinic appointment tablet prescription inhaler asthma diabetes migraine injury operation physio allergic optician
    music: music listen | song band album singer guitar piano concert gig playlist jazz rock pop classical opera
    instrument: instrument | guitar piano violin cello drum flute clarinet saxophone trumpet trombone keyboard ukulele harp bass banjo oboe recorder
    film: film watch cinema | comedy thriller horror documentary netflix cartoon
    show: show programme series watch | tv netflix episode sitcom drama soap
    book: book read novel | author poetry fiction biography thriller library
    sport: sport exercise | football rugby cricket tennis badminton golf swimming running cycling gym hockey netball basketball yoga pilates climbing boxing karate judo rowing athletics marathon squash snooker darts
    team: team club | united city rovers football rugby cricket supports
    hobby: hobby pastime | knitting painting gardening chess baking climbing photography fishing hiking reading crosswords sewing pottery cooking drawing running cycling swimming collects plays
    travel: travel holiday trip abroad | fly flight airport train ferry hotel hostel passport visa camping cruise beach
    vehicle: car drive | ford vauxhall volkswagen toyota honda nissan bmw audi mercedes skoda seat fiat renault peugeot citroen kia hyundai mazda volvo mini tesla van motorbike
    commute: commute |
    birthday: birthday born birth age old | born
    wedding: wedding anniversary | married marry engaged fiance bride groom honeymoon
    partner: partner | wife husband girlfriend boyfriend fiance fiancee
    child: child | son daughter baby toddler stepson stepdaughter
    sibling: sibling | brother sister twin
    parent: parent | mum dad stepmum stepdad
    pet: pet animal | dog cat puppy kitten rabbit hamster gerbil goldfish parrot budgie tortoise snake horse pony guinea lizard chicken
    breed: breed kind | labrador poodle spaniel terrier retriever collie beagle dachshund greyhound whippet bulldog corgi husky alsatian siamese persian tabby ragdoll bengal cockapoo pug
    colour: colour | red blue green yellow orange purple pink black white grey brown navy maroon beige cream gold silver violet indigo lilac scarlet turquoise
    size: size measure fit | small medium large extra inch
    language: language speak | english french spanish german italian portuguese dutch polish russian arabic hindi urdu punjabi gujarati bengali tamil mandarin cantonese chinese japanese korean turkish greek welsh gaelic irish swedish norwegian danish finnish latin
    faith: religion faith | church mosque temple synagogue christian muslim hindu sikh jewish buddhist catholic
    fear: scared fear phobia | spider heights flying clowns
    like: like favourite keen fond into prefer | mad fan passionate
    hate: hate | cannot stand
    call: name call | known nickname surname
    money: money pay salary wage earn budget | cost owe debt save savings rent mortgage pound quid bill loan
    phone: phone mobile | iphone samsung pixel xiaomi redmi android nokia
    computer: computer laptop pc | macbook dell lenovo thinkpad chromebook desktop ipad tablet
    game: game play console | playstation xbox nintendo switch chess monopoly scrabble minecraft fifa
    clothes: clothes wear | dress shirt jumper trousers jeans jacket coat shoes boots suit hat scarf gloves trainers
    family: family relative |
    herb: herb spice | basil parsley mint thyme rosemary sage dill chilli cumin garlic ginger coriander
    flower: flower plant | rose tulip daisy lily orchid sunflower daffodil peony
    friend: friend | best flatmate colleague neighbour
    sleep: sleep bed | nap insomnia pillow
    wake: wake | alarm early
    drive: licence | driving
    teach: teach | teacher tutor lecturer
    team_role: position | goalkeeper striker defender midfielder captain
""".trim().lines().map { line ->
    val (name, rest) = line.trim().split(": ")
    val (names, examples) = rest.split(" |")
    Triple(name, names.split(' ').map(::term).toSet(), examples.trim().split(' ').filter { it.isNotEmpty() }.map(::term).toSet())
}

private val subjectsByName = subjects.flatMap { (name, names, _) -> names.map { it to name } }
    .groupBy({ it.first }, { it.second })
private val subjectsByExample = subjects.flatMap { (name, _, examples) -> examples.map { it to name } }
    .groupBy({ it.first }, { it.second })

/** Nouns that say what someone does. */
internal val jobWords = """
    vet nurse doctor dentist teacher lecturer tutor lawyer solicitor barrister accountant engineer plumber electrician builder
    carpenter joiner mechanic driver pilot chef cook baker waiter waitress barista bartender cleaner gardener farmer florist
    hairdresser barber beautician journalist author writer editor librarian artist painter designer architect photographer musician
    actor actress dancer singer programmer developer analyst scientist researcher chemist pharmacist paramedic midwife carer
    therapist physiotherapist physio psychologist surgeon optician receptionist secretary administrator manager director consultant
    banker cashier salesman agent postman courier firefighter policeman policewoman officer soldier sailor
    translator interpreter decorator plasterer roofer welder butcher fishmonger tailor nanny childminder apprentice intern
    freelancer surveyor headteacher professor judge radiographer podiatrist economist statistician mathematician biologist physicist
""".trim().split(Regex("\\s+"))

/** @property needs [pattern] can only match a text that has one of these in it. Looking for them first takes a fraction of the time. */
internal class Phrase(needs: String, val pattern: Regex, val meaning: String) {
    private val needs = needs.split('|')

    fun replace(text: String) = if (needs.any { it in text }) pattern.replace(text, meaning) else text
}

/** Phrases whose separate words would mislead the index. */
internal val phrases = listOf(
    Phrase("stand|bear|abide", Regex("\\b(can't|cannot|can not|couldn't|cant) (stand|bear|abide)\\b"), "hate"),
    Phrase("like|enjoy|fancy", Regex("\\b(don't|do not|doesn't|does not|didn't|dont) (really )?(like|enjoy|fancy)\\b"), "hate"),
    Phrase("fan of|keen on|fond of|mad about|crazy about|passionate about|obsessed with", Regex("\\b(big |huge |massive )?(fan of|keen on|fond of|mad about|crazy about|passionate about|obsessed with)\\b"), "like"),
    Phrase("into", Regex("\\b(is|am|are|was|be|'m|'s|'re|really) into\\b"), "is like"),
    Phrase("into", Regex("\\bwho('s| is| are) (.+?) into\\b"), "$2 like"),
    Phrase("into", Regex("\\bwhat('s| is| are|s) (.+?) into\\b"), "$2 like"),
    Phrase("interest|a passion for", Regex("\\b(interested in|interests|a passion for)\\b"), "like"),
    Phrase("moved|moving|relocat", Regex("\\b(moved|moving|relocated|relocating) (in )?(to|with)\\b"), "$1 home"),
    Phrase("go out with|going out with|dating|in a relationship with", Regex("\\b(going out with|go out with|dating|in a relationship with)\\b"), "partner"),
    Phrase("up", Regex("\\b(get|gets|getting|got) up\\b"), "wake"),
    Phrase("up", Regex("\\b(pick|picks|picking|picked) up\\b"), "collect"),
    Phrase("out", Regex("\\b(run|runs|running|ran) out\\b"), "end"),
    Phrase("a living|for work|a job", Regex("\\b(for a living|for work|for a job|as a job)\\b"), "occupation"),
    Phrase("what d", Regex("\\bwhat (does|did|do) ((?:(?!(?:want|like|need|have|has|plan|promise|agree|decide|on|in|at)\\b)[\\w']+ )+)do\\??$"), "$2 occupation"),
    Phrase("job ", Regex("\\bjob (title|role)\\b"), "job"),
    Phrase("job|occupation|profession", Regex("\\b(my|his|her|their|\\w+'s) (job|occupation|profession)\\b"), "$1 occupation"),
    Phrase(" a", Regex("\\b(am|is|'m|used to be) (an? (?:[\\w-]+ ){0,3}?[\\w-]+)(?=$| (?:with|at|in|for|who|and|on|near|from)\\b)"), "$2 occupation"),
    // What people do, whether or not the word "job" comes up.
    Phrase("work", Regex("\\b(works?) (as|for|at|in)\\b"), "$1 occupation"),
    Phrase(" a", Regex("\\b(am|is|'m|are|was) an? ((?:[\\w-]+ ){0,2}(?:${jobWords.joinToString("|")}))\\b"), "$2 occupation"),
    Phrase("run|own|manage", Regex("\\b(runs?|owns?|manages?) (an?|the|her|his|their) (?!marathon|race|bath|mile|half|temperature)"), "$1 occupation "),
    Phrase("drive", Regex("\\b(drives?) an? ((?:\\w+ )?(?:lorry|truck|taxi|cab|minicab|bus|coach|tram|train|van|ambulance|tractor))\\b"), "$2 occupation"),
    Phrase("eat|drink|have", Regex("\\b(can't|cannot|can not|cant|doesn't|don't|does not|do not|won't|never) (eats?|drinks?|have)\\b"), "avoid"),
    Phrase("turn", Regex("\\bturn(s|ing|ed)? (\\d+|one|two|three|four|five|six|seven|eight|nine|ten|\\w+teen|(?:twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)(?:[- ]\\w+)?)\\b"), "birthday $2"),
    Phrase(" old", Regex("\\b(years?|months?|weeks?) old\\b"), "birthday"),
    Phrase("come|coming", Regex("\\b(come|comes|coming) (to stay|to visit|to see|over|round|down)\\b"), "$1"),
    Phrase("blood", Regex("\\bblood (type|group)\\b"), "bloodtype"),
    Phrase("pay", Regex("\\bpay ?day\\b"), "pay"),
    Phrase("time", Regex("\\bbed ?time\\b"), "sleep"),
    Phrase("town hall", Regex("\\btown hall\\b"), "townhall"),
    Phrase("feel about", Regex("\\bfeel about\\b"), "like"),
    Phrase("rather", Regex("\\brather\\b"), "prefer"),
    Phrase("annual leave|time off|days off", Regex("\\b(annual leave|time off|days off)\\b"), "holiday"),
    Phrase("shop", Regex("\\b(food|weekly|big|grocery) shop(ping)?\\b"), "groceries"),
    Phrase(" up", Regex("\\b(grew|grow|growing) up\\b"), "childhood"),
    Phrase("brought up", Regex("\\bbrought up\\b"), "childhood"),
    Phrase("born", Regex("\\bwhere (?:was|were) (.+?) born\\b"), "$1 birthplace"),
    Phrase("born", Regex("\\bborn (?:in|at)\\b(?! (?:the )?(?:\\d|january|february|march|april|may|june|july|august|september|october|november|december))"), "birthplace"),
    Phrase("split up|broke", Regex("\\bsplit up|broke up|broken up\\b"), "separate"),
    Phrase("half|step|god|great", Regex("\\b(half|step|god|great)[- ](brother|sister|mum|dad|mother|father|son|daughter|grandma|grandad)"), "$1$2 $2"),
    Phrase("fi", Regex("\\bwi[- ]fi\\b"), "wifi"),
    Phrase("to ", Regex("\\bto (work|the office|school|college|uni|university)\\b"), "commute $1"),
    Phrase("how old", Regex("\\bhow old\\b"), "birthday"),
    Phrase("in-law|in law", Regex("\\bmother[- ]in[- ]law\\b"), "motherinlaw"),
    Phrase("in-law|in law", Regex("\\bfather[- ]in[- ]law\\b"), "fatherinlaw"),
    Phrase("after", Regex("\\b(look|looks|looking) after\\b"), "care"),
    Phrase("birth|b-day", Regex("\\b(birth ?day|b-day)\\b"), "birthday"),
)

private val monthNames = listOf(
    "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november",
    "december",
)
private val dayNames = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

/** Words that carry no subject of their own. Kept out of the index and out of requests. */
internal val emptyWords = """
    a an the this that these those there here it its i im ive id ill me my mine myself we us our ours were weve you your
    yours youre he him his hes she her hers shes they them their theirs theyre one ones s t
    be am is are was were been being isnt arent wasnt werent do does did dont doesnt didnt done doing have has had havent
    hasnt hadnt having will would shall should can could may might must cant cannot couldnt wont wouldnt shouldnt
    and or but so if then than because as of at by for from in into on onto to up down out off over under with without
    due about above after again before between through during until since while per via
    what whats which who whos whom whose when whens where wheres why whys how hows
    often long much many not no yes yeah ok okay please thanks thank hey hi hello jarvis just only very really quite too also even still ever
    never already yet now actually basically maybe perhaps any anything anyone some something someone every all both each
    wrong usual few more most other another such own same lot lots bit kind sort type thing things stuff way
    tell told say said mention mentioned remember remind know known think thought let lets
""".trim().split(Regex("\\s+")).toSet()

/** Verbs so common that missing one says little. */
internal val lightTerms = """
    go get have make take put use come give see want need keep let try look seem turn set next last new old good best
    time day year week month today normally usually often currently exactly again back ago
    bring happen plan call buy stay bad place trip feel
""".trim().split(Regex("\\s+")).map(::term).toSet()

/** Terms in order, without empty words. */
internal fun terms(text: String): List<String> {
    var plain = fold(text)
    for (phrase in phrases) plain = phrase.replace(plain)
    return plainWords(plain).filter { it !in emptyWords }.map(::term)
}

internal fun subjectsNamedBy(term: String): List<String> = subjectsByName[term].orEmpty()

private val clock = Regex("\\b\\d{1,2}(st|nd|rd|th)\\b|\\b\\d{1,2}([:.]\\d\\d)? ?(am|pm|o'clock)\\b|\\b(half|quarter) (past|to)\\b|\\bat (\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|noon|midnight)\\b")
private val placeHint = Regex(
    "\\b(?:live|lives|lived|living|based) |\\b(?:in|at|to|from|under|behind|near|on|inside|outside|above|below|beside|by|around|next to|into|through) " +
        "(?!\\d|(?:early |late |the week|the weekend|the (?:first|last|morning|afternoon|evening|end)|a (?:day|week|month|year)|" +
        "half|quarter|noon|midnight|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|weekdays|weekends|" +
        "christmas|easter|my own|me|him|her|them|it|be|do|go|have|get|learn|${(monthNames + dayNames).joinToString("|")}))",
)
private val namesAsExamples = setOf("language", "vehicle", "breed", "phone", "computer", "game", "team", "faith", "travel", "school", "study")
private val properName = Regex("(?<=[\\p{L}\\p{N},] )\\p{Lu}[\\p{L}-]+")

/** What a memory is about, including subjects it only gives an example of. */
internal fun topics(text: String, terms: List<String> = terms(text)): Set<String> = buildSet {
    // Keith Baker need not bake, but French is still a language.
    val names = properName.findAll(text).map { term(it.value.lowercase()) }.toSet()
    for (term in terms) {
        subjectsByName[term]?.let(::addAll)
        subjectsByExample[term]?.let { found -> addAll(if (term in names) found.filter { it in namesAsExamples } else found) }
        if (term in monthTerms || term in dayTerms || term.length == 4 && term.toIntOrNull() in 1900..2100) add("date")
    }
    val plain = fold(text)
    if (clock.containsMatchIn(plain)) add("date")
    if (placeHint.containsMatchIn(plain)) add("place")
}

internal val broader = mapOf(
    "parent" to "mum dad stepmum stepdad", "sibling" to "brother sister twin", "child" to "son daughter",
    "partner" to "wife husband girlfriend boyfriend fiance fiancee", "grandparent" to "grandma grandad",
).flatMap { (group, members) -> members.split(' ').map { term(it) to term(group) } }.toMap()

internal val monthTerms = monthNames.map(::term).toSet()
internal val dayTerms = dayNames.map(::term).toSet() + dayNames.map { term(it + "s") }

private val respellings = listOf(
    "^(?:kn|gn)" to "n", "^wr" to "r", "^ps" to "s", "^x" to "s", "^wh" to "w", "ph" to "f", "tch" to "ch", "sch" to "sh",
    "chr" to "kr", "ck" to "k", "gh" to "", "(?<=[aeiou])h(?=[^aeiou]|$)" to "", "x" to "ks", "q" to "k", "dg" to "j", "[ct]ion" to "shn", "c(?=[eiy])" to "s",
    "[cs]h" to "§", "c" to "k", "th" to "t", "z" to "s", "ou|oo|ew(?=[^aeiouy]|$)" to "u", "ee|ea|ie" to "i", "ai|ay|ei|ey" to "a", "(?<=.)y" to "i",
    "(?<=[^aeiou]{1})e$" to "", "(.)\\1+" to "$1",
).map { (from, to) -> Regex(from) to to }

/** Irish and Welsh names that English spelling rules get wrong. */
private val saidLike = mapOf(
    "siobhan" to "shivon", "niamh" to "neev", "saoirse" to "seersha", "aoife" to "eefa", "sean" to "shaun", "caoimhe" to "keeva",
    "eoin" to "owen", "eoghan" to "owen", "aisling" to "ashling", "roisin" to "rosheen", "ciara" to "keera", "oisin" to "osheen",
    "sinead" to "shinade", "grainne" to "gronya", "tadhg" to "tige", "maeve" to "mave", "rhys" to "reece", "sian" to "sharn",
    "cerys" to "kerris", "ghislaine" to "gislane",
)

/** Spells a word more like it sounds, so "Christoph" and "Krystof" agree. */
private fun respell(word: String): String {
    var text = fold(word).filter(Char::isLetter).let { saidLike[it] ?: it }
    for ((from, to) in respellings) text = from.replace(text, to)
    return text.replace('§', 'x')
}

/** The consonants of a word as it sounds. Similar names share a code, so the index can find them. */
internal fun sound(word: String): String {
    val spelling = respell(word)
    if (spelling.isEmpty()) return ""
    val rest = spelling.drop(1).filter { it !in "aeiouhwy" }
    return ((if (spelling[0] in "aeiou") 'a' else spelling[0]) + rest)
        .replace('d', 't').replace('v', 'f').replace('b', 'p').replace('g', 'k').replace('j', 'x').replace(Regex("(.)\\1+"), "$1")
}

/** How alike two spellings are, from 0 to 1. */
internal fun likeness(first: String, second: String): Double {
    var previous = IntArray(second.length + 1) { it }
    for (i in first.indices) {
        val current = IntArray(second.length + 1)
        current[0] = i + 1
        for (j in second.indices) {
            current[j + 1] = minOf(
                previous[j + 1] + 1, current[j] + 1, previous[j] + if (first[i] == second[j]) 0 else 1,
            )
        }
        previous = current
    }
    return 1 - previous[second.length].toDouble() / maxOf(first.length, second.length, 1)
}

/** Whether one name could be a mishearing of the other. */
internal fun soundAlike(first: String, second: String): Boolean =
    sound(first) == sound(second) && likeness(respell(first), respell(second)) >= if (maxOf(first.length, second.length) < 6) 0.85 else 0.75

/** Never less than a small model's own count for ordinary English. */
internal fun estimateTokens(text: String): Int = (text.toByteArray().size + 2) / 3 + 1
