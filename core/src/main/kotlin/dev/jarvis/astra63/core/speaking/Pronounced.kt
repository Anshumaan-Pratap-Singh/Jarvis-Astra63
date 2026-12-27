package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.language.languageOf
import java.text.Normalizer

/**
 * Words as a voice should read them. [text] is what the voice gets, and [placeOf] finds the place in the original that
 * it is reading, so the screen and the mouth keep following the original.
 */
class Pronounced internal constructor(val text: String, private val changes: List<Change>) {
    internal class Change(val at: Int, val end: Int, val from: Int, val to: Int)

    fun placeOf(at: Int): Int {
        val last = changes.lastOrNull { it.at <= at } ?: return at
        return if (at < last.end) last.from else last.to + at - last.end
    }
}

/** Letters of an English text that are said as [native], which is in the language with this [code]. */
class Regional(val letters: IntRange, val native: String, val code: String)

/** What an English voice reads, and the places whose sound comes from another language instead. */
class Mixed(val text: String, val parts: List<Regional>)

/**
 * Names and words that English spelling leads voices to say wrong. First the word, then how it is written where it comes
 * from, with the language where the script alone doesn't tell, and then a spelling that an English voice says nearly
 * right. The downloaded voices say the second in its own language, and the phone's voice reads the third. Brahma is
 * written as Hindi speakers say it, with the m before the h. A name with an English form of its own, such as Plato or
 * Athens, keeps that.
 *
 * Last comes what the downloaded voices make of the English spelling, where that isn't what [soundsOf] makes of it, word by
 * word. Nobody hears it. It is how the place of the name is found in a sentence, see [spliced].
 */
private val TABLE = """
Brahma|ब्रम्हा|Brumhaa
Brahman|ब्रह्मन|Bruh-mun
Vishnu|विष्णु|Vish-noo|F IH CH N OO
Shiva|शिवा|Shivah
Krishna|कृष्णा|Krish-nah
Rama|रामा|Rah-mah
Sita|सीता|See-tah
Lakshmi|लक्ष्मी|Luck-shmee|L AA K CH M EE
Saraswati|सरस्वती|Suh-russ-wuh-tee
Parvati|पार्वती|Pahr-vuh-tee
Ganesha|गणेशा|Guh-nay-shah|K UH N EH CH UH
Hanuman|हनुमान|Huh-noo-mahn|H AA N OO M UH N
Durga|दुर्गा|Door-gah|T OH R K UH
Indra|इंद्रा|In-druh
Agni|अग्नि|Ugg-nee|AA K N EE
Arjuna|अर्जुना|Ar-joo-nuh|AA R CH OO N UH
karma|कर्मा|kur-mah
dharma|धर्मा|dhur-mah|T AA R M UH
moksha|मोक्षा|mohk-shah|M AA K CH UH
nirvana|निर्वाणा|neer-vah-nah|N UH R F AA N UH
samsara|संसारा|sun-sah-rah
Atman|आत्मन|Aht-mun
Veda|वेदा|Vay-dah
Vedas|वेदाज़|Vay-duz
Rigveda|रिग्वेदा|Rig-vay-dah
Rig Veda|रिग्वेदा|Rig-vay-dah
Upanishads|उपनिषद्स|Oo-puh-nee-shuds|UH P AA N IH CH AA T S
Bhagavad Gita|भगवद गीता|Bhuh-guh-vud Gee-tah|P AA K UH F AA T, K EE T UH
Mahabharata|महाभारता|Muh-hah-bhah-ruh-tah|M UH H AA P UH R AA T UH
Ramayana|रामायणा|Rah-mah-yuh-nah|R AA M AA EE AA N UH
Buddha|बुद्धा|Bood-dhah|P OO T UH
Gandhi|गांधी|Gahn-dhee|K EH N T EE
namaste|नमस्ते|nuh-muss-tay|N AA M UH S T
Diwali|दिवाली|Dih-vah-lee
mantra|मंत्रा|mun-truh
chakra|चक्रा|chuck-ruh
Anshumaan|अंशुमान|Un-shoo-mahn|EH N CH OO M AA N
Anshuman|अंशुमान|Un-shoo-mahn|EH N CH OO M AA N
Siva|शिवा|Shivah
Shiv|शिव|
Visnu|विष्णु|Vish-noo|F IH S N OO
Krsna|कृष्णा|Krish-nah
Trimurti|त्रिमूर्ति|Trih-moor-tee
Rigvedic|रिग्वैदिक|Rig-vay-dick
Vedic|वैदिक|Vay-dick
Yajurveda|यजुर्वेदा|Yuh-joor-vay-dah|EE UH CH UH R F EH T UH
Samaveda|सामवेदा|Sah-muh-vay-dah|S EH M UH F EH T UH
Atharvaveda|अथर्ववेदा|Uh-thur-vuh-vay-dah|AE TH AA R F EH EE F IH T UH
Purana|पुराणा|Poo-rah-nah
Upanishad|उपनिषद|Oo-puh-nee-shud|UH P AA N IH CH AA T
Gita|गीता|Gee-tah|K EE T UH
Shakti|शक्ति|Shuck-tee|CH AA K T EE
Kali|काली|Kah-lee|K AA L EE
Radha|राधा|Rah-dhah|R AA T UH
Ganesh|गणेश|Guh-naysh|K UH N EH CH
Ravana|रावणा|Rah-vuh-nah|R UH F AA N UH
Lakshmana|लक्ष्मणा|Luck-shmuh-nah|L AA K CH M UH N UH
Garuda|गरुड़ा|Guh-roo-dah
Nandi|नंदी|Nun-dee|N AA N T EE
Surya|सूर्या|Soor-yah|S OO R EE UH
Varuna|वरुणा|Vuh-roo-nah
Vayu|वायु|Vah-yoo
Yama|यमा|Yuh-mah|EE AA M UH
Kartikeya|कार्तिकेया|Kar-tih-kay-yah|K AA R T IH K EE UH
Kailash|कैलाश|Kai-lahsh|K AA EE L AA CH
Ganga|गंगा|Gun-gah|K EH N K UH
Varanasi|वाराणसी|Vah-rah-nuh-see|F UH R AA N AA S EE
Ayurveda|आयुर्वेदा|Ah-yoor-vay-dah
ahimsa|अहिंसा|uh-him-sah|UH H IH M S UH
puja|पूजा|poo-jah
ashram|आश्रम|ahsh-rum
prana|प्राणा|prah-nah
bhakti|भक्ति|bhuck-tee|P AA K T EE
sutra|सूत्रा|soo-truh|S OO T R UH
Sanskrit|सन्स्कृत|Sun-skrit
Holi|होली|Hoh-lee|H OH OO L EE
Navaratri|नवरात्रि|Nuh-vuh-rah-tree|N EH F UH R AA T R EE
Ashoka|अशोका|Uh-shoh-kah
Chandragupta|चंद्रगुप्ता|Chun-druh-goop-tah|CH EH N T R UH K AA P T UH
Aryabhata|आर्यभट्टा|Ar-yuh-bhut-tah|AA R EE UH P AA T UH
Ramanujan|रामानुजन|Rah-mah-noo-jun|R UH M AA N OO CH AA N
Tagore|टैगोर|Tuh-gore|T UH K OH R
Nehru|नेहरू|Nay-roo|N EH R OO
Shah Rukh|शाहरुख|Shah-rookh|CH AA, R OO K
Taj Mahal|ताज महल|Tahj Muh-hull|T AA CH, M UH H AA L
Mumbai|मुम्बई|Moom-buy|M UH M P AA EE
Delhi|दिल्ली|Dill-ee
Kolkata|कोलकाता|Kole-kah-tah|K OH L K AA T UH
paneer|पनीर|puh-neer
biryani|बिरयानी|beer-yah-nee|P EH R EE AA N EE
Nietzsche|de:Nietzsche|Neechuh|N EE T CH IH
Kierkegaard|da:Kirkegård|Keer-kuh-gore|K EE R K K AA R T
Schrodinger|de:Schrödinger|Shrur-ding-er|CH R OH T IH N UH R
Poincare|fr:Poincaré|Pwan-kah-ray|P OH EE N K EH R
Galois|fr:Galois|Gal-wah|K UH L OH EE S
Cauchy|fr:Cauchy|Kohshee|K AA OO CH EE
Fourier|fr:Fourier|Foo-ree-ay|F OH R EE UH R
Debussy|fr:Debussy|Deb-yoo-see|T UH P OH S EE
Monet|fr:Monet|Moh-nay|M OH N IH T
Hokusai|ja:ほくさい|Hoh-koo-sigh|H OH OO K UH S AA EE
Kyoto|ja:京都|Kyoh-toh|K EE AA OO T OH
Beijing||Bay-jing
Dostoevsky|Достоевский|Dus-tah-yev-skee|T AA S T OH EH F S K EE
Tolstoy|Толстой|Tull-stoy|T OH L S T OH EE
Tchaikovsky|Чайковский|Chy-koff-skee
Goethe|de:Goethe|Gur-tuh|K OH TH
Descartes|fr:Descartes|
Sartre|fr:Sartre|
Camus|fr:Camus|
Rousseau|fr:Rousseau|Roo-soh|R OO S OH OO
Foucault|fr:Fouco|Foo-koh|F UH R K OH L T
Van Gogh|nl:Van Gogh|Vun Khokh|F EH N, K OH OO
Dvorak|cs:Dvořák|Dvor-zhahk|T F OH R AA K
Chopin|fr:Chopin|
Beethoven|de:Beethoven||P EH EE T OH OO F UH N
Mozart|de:Mozart|Moht-sart|M OH OO T S AA R T
Wagner|de:Wagner|Vahgner
Einstein|de:Einstein|Ine-shtine|AA EE N S T AA EE N
Euler|de:Euler|Oy-ler
Dijkstra|nl:Dijkstra|Dyke-strah
Poisson|fr:Poisson|Pwah-sonn|P OH EE S UH N
Fibonacci|it:Fibonacci|Fibbo-nah-chee
Laplace|fr:Laplace|Luh-plahss
Lagrange|fr:Lagrange|Luh-grahnzh|L UH K R EH EE N CH
Lebesgue|fr:Lebègue|Luh-beg
Fermat|fr:Ferma|Fair-mah|F UH R M EH T
Noether|de:Nöter|Nur-ter
Bach|de:Bach||P AA K
Riemann|de:Riemann|Ree-mahn
Gauss|de:Gauß|Gowss
Leibniz|de:Leibniz|Lipe-nits
Godel|de:Gödel|Gur-dle|K OH T UH L
Heisenberg|de:Heisenberg|High-zen-bairk
Pascal|fr:Pascal|
Markov|Марков|Mar-koff|M AA R K OH F
Chebyshev|Чебышёв|Cheh-bih-shoff|CH EH P EE CH EH F
Kolmogorov|Колмогоров|Kul-muh-gore-uff|K OH L M OH K UH R OH F
Voltaire|fr:Voltaire|
Cezanne|fr:Cézanne|Say-zahn
Caravaggio|it:Caravaggio|Kah-rah-vah-joe|K EH R UH F EH CH EE OH
Machiavelli|it:Machiavelli|Mah-kya-vell-ee|M AA K EE UH F EH L EE
Siobhan||Shivawn
Niamh||Neev
Saoirse||Seershuh
Xi Jinping||Shee Jin-ping
Nguyen|vi:Nguyễn|Ngwen|IH N K OO UH N
Quixote|es:Quijote|Kee-hoh-tay|K W IH K S OH T
croissant|fr:croissant|kwah-son|K R OH EE S EH N T
karaoke|カラオケ|kah-rah-oh-kay|K UH R OH OO K
Versailles|fr:Versailles|Vair-sigh|F UH S EH EE L S
Louvre|fr:Louvre||L OO F R UH
Laozi||Laodzuh
Lao Tzu||Laodzuh
Iran||Eerahn
Iraq||Eerahk
""".trim().lines().map { it.split('|') }

private val SAID = TABLE.associate { (word, native, sound) -> word.lowercase() to (native to sound.ifEmpty { word }) }

/** An English voice says something in place of words that it can't read, and it is never heard. */
private const val STAND_IN = "Amara"

private val HEARD: Map<String, List<Phone>> = (TABLE.filter { it.size > 3 }.flatMap { it[0].split(' ').zip(it[3].split(", ")) } + (STAND_IN to "AA M AA R UH"))
    .associate { (word, sounds) -> word.lowercase() to sounds.split(' ').map(Phone::valueOf) }

/** The sounds of a [word] as an English voice reads it from its letters. */
internal fun readInEnglish(word: String): List<Phone> = HEARD[plain(word).lowercase()] ?: soundsOf(word)

private val WORDS = wordsOf(SAID.keys)

/** [text] with plain letters in the same places, so that Brahmā, Śiva and Dvořák are found too. */
private fun plain(text: String) = if (text.all { it.code < 0x80 }) text else String(CharArray(text.length) { i ->
    val letter = text[i]
    if (letter.code < 0xC0 || letter.code > 0x24F && letter.code !in 0x1E00..0x1EFF) letter
    else Normalizer.normalize(letter.toString(), Normalizer.Form.NFD)[0]
})

/** How a name that Jarvis knows is written where it comes from, and its sound, or null. The first may be empty. */
internal fun known(word: String): Pair<String, String>? = SAID[plain(word).lowercase()]?.let { (native, sound) -> native.substringAfter(':') to sound }

private fun wordsOf(names: Collection<String>) =
    Regex("(?<![\\p{L}\\p{M}\\d])(?:${names.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\p{M}\\d])", RegexOption.IGNORE_CASE)

/** The runs of words in [text] that are in the alphabet of another language that the voices speak. */
private fun scripts(text: String): List<IntRange> {
    fun foreign(letter: Char) = languageOf(letter.toString()) != null
    val runs = ArrayList<IntRange>()
    var at = 0
    while (at < text.length) {
        if (!foreign(text[at])) { at++; continue }
        val from = at
        var end = at
        // Marks and signs belong to the letter before them, and a single space may stand between two words.
        while (at < text.length && (foreign(text[at]) || text[at].code > 0x36F && !text[at].isWhitespace() && text[at] !in OTHER_MARKS || (text[at] == ' ' || text[at] == '-') && at + 1 < text.length && foreign(text[at + 1]))) {
            if (text[at] != ' ' && text[at] != '-') end = at
            at++
        }
        runs += from..end
    }
    return runs
}

/** They follow a word without belonging to it. */
private const val OTHER_MARKS = "‘’“”–—…•।॥。、，！？؟،€→"

private val NATIVES = SAID.entries.filter { it.value.first.isNotEmpty() }.associate { (word, ways) -> ways.first to word.replaceFirstChar(Char::uppercase) }

private fun regional(letters: IntRange, native: String): Regional? =
    if (native.getOrNull(2) == ':') Regional(letters, native.substring(3), native.substring(0, 2))
    else languageOf(native)?.let { Regional(letters, native, it.code) }

/**
 * [written] for the downloaded voices, which speak many languages, but only one at a time without an accent. So the names in
 * it, and words in other alphabets, are left for them to say on their own, and English words that they would get wrong are
 * [respelled]. Figures and signs are in words as well. What the owner taught Jarvis to say, in [own], goes before everything else.
 */
fun mixed(written: String, own: Map<String, String> = emptyMap()): Mixed {
    val text = figuresRead(written)
    val out = StringBuilder()
    val parts = ArrayList<Regional>()
    var from = 0
    fun put(at: Int, to: Int, read: String, native: String?) {
        if (at < from) return
        out.append(respelled(text.substring(from, at)))
        native?.let { regional(out.length until out.length + read.length, it) }?.let { parts += it }
        out.append(read)
        from = to
    }
    val words = if (own.isEmpty()) WORDS else wordsOf(SAID.keys + own.keys)
    val names = words.findAll(plain(text)).map { found ->
        val word = found.value.lowercase()
        val (native, sound) = SAID[word] ?: ("" to found.value)
        val taught = own[word]?.takeIf { !it.equals(word, ignoreCase = true) }
        val foreign = taught?.any { it.code >= 0x370 } == true
        val shown = text.substring(found.range)
        Triple(found.range, if (taught != null && !foreign) taught else if (native.isEmpty() && !foreign) sound else shown, if (foreign) taught else native.takeIf { it.isNotEmpty() && taught == null })
    }
    val scripts = scripts(text).map { range -> text.substring(range).let { Triple(range, NATIVES[it] ?: STAND_IN, it) } }
    for ((range, read, native) in (names.toList() + scripts).sortedBy { it.first.first }) put(range.first, range.last + 1, read, native)
    return Mixed(out.append(respelled(text.substring(from))).toString().replace(GLUE, ' '), parts)
}

/** [text] for a voice that only reads English. What the owner taught Jarvis to say, in [own], goes before everything else. */
fun pronounced(text: String, own: Map<String, String> = emptyMap()): Pronounced {
    val out = StringBuilder()
    val changes = ArrayList<Pronounced.Change>()
    var from = 0
    val words = if (own.isEmpty()) WORDS else wordsOf(SAID.keys + own.keys)
    for (found in words.findAll(plain(text))) {
        val word = found.value.lowercase()
        val sound = own[word]?.takeIf { it.all { letter -> letter.code < 0x370 } } ?: SAID[word]?.second ?: found.value
        val to = found.range.last + 1
        out.append(text, from, found.range.first)
        val at = out.length
        out.append(sound)
        changes += Pronounced.Change(at, out.length, found.range.first, to)
        from = to
    }
    return if (changes.isEmpty()) Pronounced(text, changes) else Pronounced(out.append(text, from, text.length).toString(), changes)
}
