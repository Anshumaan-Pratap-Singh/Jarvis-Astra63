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
 */
private val SAID = """
Brahma|ब्रम्हा|Brumhaa
Brahman|ब्रह्मन|Bruh-mun
Vishnu|विष्णु|Vish-noo
Shiva|शिवा|Shivah
Krishna|कृष्णा|Krish-nah
Rama|रामा|Rah-mah
Sita|सीता|See-tah
Lakshmi|लक्ष्मी|Luck-shmee
Saraswati|सरस्वती|Suh-russ-wuh-tee
Parvati|पार्वती|Pahr-vuh-tee
Ganesha|गणेशा|Guh-nay-shah
Hanuman|हनुमान|Huh-noo-mahn
Durga|दुर्गा|Door-gah
Indra|इंद्रा|In-druh
Agni|अग्नि|Ugg-nee
Arjuna|अर्जुना|Ar-joo-nuh
karma|कर्मा|kur-mah
dharma|धर्मा|dhur-mah
moksha|मोक्षा|mohk-shah
nirvana|निर्वाणा|neer-vah-nah
samsara|संसारा|sun-sah-rah
Atman|आत्मन|Aht-mun
Veda|वेदा|Vay-dah
Vedas|वेदाज़|Vay-duz
Rigveda|रिग्वेदा|Rig-vay-dah
Rig Veda|रिग्वेदा|Rig-vay-dah
Upanishads|उपनिषद्स|Oo-puh-nee-shuds
Bhagavad Gita|भगवद गीता|Bhuh-guh-vud Gee-tah
Mahabharata|महाभारता|Muh-hah-bhah-ruh-tah
Ramayana|रामायणा|Rah-mah-yuh-nah
Buddha|बुद्धा|Bood-dhah
Gandhi|गांधी|Gahn-dhee
namaste|नमस्ते|nuh-muss-tay
Diwali|दिवाली|Dih-vah-lee
mantra|मंत्रा|mun-truh
chakra|चक्रा|chuck-ruh
Anshumaan|अंशुमान|Un-shoo-mahn
Anshuman|अंशुमान|Un-shoo-mahn
Siva|शिवा|Shivah
Shiv|शिव|
Visnu|विष्णु|Vish-noo
Krsna|कृष्णा|Krish-nah
Trimurti|त्रिमूर्ति|Trih-moor-tee
Rigvedic|रिग्वैदिक|Rig-vay-dick
Vedic|वैदिक|Vay-dick
Yajurveda|यजुर्वेदा|Yuh-joor-vay-dah
Samaveda|सामवेदा|Sah-muh-vay-dah
Atharvaveda|अथर्ववेदा|Uh-thur-vuh-vay-dah
Purana|पुराणा|Poo-rah-nah
Upanishad|उपनिषद|Oo-puh-nee-shud
Gita|गीता|Gee-tah
Shakti|शक्ति|Shuck-tee
Kali|काली|Kah-lee
Radha|राधा|Rah-dhah
Ganesh|गणेश|Guh-naysh
Ravana|रावणा|Rah-vuh-nah
Lakshmana|लक्ष्मणा|Luck-shmuh-nah
Garuda|गरुड़ा|Guh-roo-dah
Nandi|नंदी|Nun-dee
Surya|सूर्या|Soor-yah
Varuna|वरुणा|Vuh-roo-nah
Vayu|वायु|Vah-yoo
Yama|यमा|Yuh-mah
Kartikeya|कार्तिकेया|Kar-tih-kay-yah
Kailash|कैलाश|Kai-lahsh
Ganga|गंगा|Gun-gah
Varanasi|वाराणसी|Vah-rah-nuh-see
Ayurveda|आयुर्वेदा|Ah-yoor-vay-dah
ahimsa|अहिंसा|uh-him-sah
puja|पूजा|poo-jah
ashram|आश्रम|ahsh-rum
prana|प्राणा|prah-nah
bhakti|भक्ति|bhuck-tee
sutra|सूत्रा|soo-truh
Sanskrit|सन्स्कृत|Sun-skrit
Holi|होली|Hoh-lee
Navaratri|नवरात्रि|Nuh-vuh-rah-tree
Ashoka|अशोका|Uh-shoh-kah
Chandragupta|चंद्रगुप्ता|Chun-druh-goop-tah
Aryabhata|आर्यभट्टा|Ar-yuh-bhut-tah
Ramanujan|रामानुजन|Rah-mah-noo-jun
Tagore|टैगोर|Tuh-gore
Nehru|नेहरू|Nay-roo
Shah Rukh|शाहरुख|Shah-rookh
Taj Mahal|ताज महल|Tahj Muh-hull
Mumbai|मुम्बई|Moom-buy
Delhi|दिल्ली|Dill-ee
Kolkata|कोलकाता|Kole-kah-tah
paneer|पनीर|puh-neer
biryani|बिरयानी|beer-yah-nee
Nietzsche|de:Nietzsche|Neechuh
Kierkegaard|da:Kirkegård|Keer-kuh-gore
Schrodinger|de:Schrödinger|Shrur-ding-er
Poincare|fr:Poincaré|Pwan-kah-ray
Galois|fr:Galois|Gal-wah
Cauchy|fr:Cauchy|Kohshee
Fourier|fr:Fourier|Foo-ree-ay
Debussy|fr:Debussy|Deb-yoo-see
Monet|fr:Monet|Moh-nay
Hokusai|ja:ほくさい|Hoh-koo-sigh
Kyoto|ja:京都|Kyoh-toh
Beijing||Bay-jing
Dostoevsky|Достоевский|Dus-tah-yev-skee
Tolstoy|Толстой|Tull-stoy
Tchaikovsky|Чайковский|Chy-koff-skee
Goethe|de:Goethe|Gur-tuh
Descartes|fr:Descartes|
Sartre|fr:Sartre|
Camus|fr:Camus|
Rousseau|fr:Rousseau|Roo-soh
Foucault|fr:Fouco|Foo-koh
Van Gogh|nl:Van Gogh|Vun Khokh
Dvorak|cs:Dvořák|Dvor-zhahk
Chopin|fr:Chopin|
Beethoven|de:Beethoven|
Mozart|de:Mozart|Moht-sart
Wagner|de:Wagner|Vahgner
Einstein|de:Einstein|Ine-shtine
Euler|de:Euler|Oy-ler
Dijkstra|nl:Dijkstra|Dyke-strah
Poisson|fr:Poisson|Pwah-sonn
Fibonacci|it:Fibonacci|Fibbo-nah-chee
Laplace|fr:Laplace|Luh-plahss
Lagrange|fr:Lagrange|Luh-grahnzh
Lebesgue|fr:Lebègue|Luh-beg
Fermat|fr:Ferma|Fair-mah
Noether|de:Nöter|Nur-ter
Bach|de:Bach|
Riemann|de:Riemann|Ree-mahn
Gauss|de:Gauß|Gowss
Leibniz|de:Leibniz|Lipe-nits
Godel|de:Gödel|Gur-dle
Heisenberg|de:Heisenberg|High-zen-bairk
Pascal|fr:Pascal|
Markov|Марков|Mar-koff
Chebyshev|Чебышёв|Cheh-bih-shoff
Kolmogorov|Колмогоров|Kul-muh-gore-uff
Voltaire|fr:Voltaire|
Cezanne|fr:Cézanne|Say-zahn
Caravaggio|it:Caravaggio|Kah-rah-vah-joe
Machiavelli|it:Machiavelli|Mah-kya-vell-ee
Siobhan||Shivawn
Niamh||Neev
Saoirse||Seershuh
Xi Jinping||Shee Jin-ping
Nguyen|vi:Nguyễn|Ngwen
Quixote|es:Quijote|Kee-hoh-tay
croissant|fr:croissant|kwah-son
karaoke|カラオケ|kah-rah-oh-kay
Versailles|fr:Versailles|Vair-sigh
Louvre|fr:Louvre|
Laozi||Laodzuh
Lao Tzu||Laodzuh
Iran||Eerahn
Iraq||Eerahk
""".trim().lines().associate { line -> line.split('|').let { (word, native, sound) -> word.lowercase() to (native to sound.ifEmpty { word }) } }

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

/** An English voice says something in place of words that it can't read, and it is never heard. */
private const val STAND_IN = "Amara"

private val NATIVES = SAID.entries.filter { it.value.first.isNotEmpty() }.associate { (word, ways) -> ways.first to word.replaceFirstChar(Char::uppercase) }

private fun regional(letters: IntRange, native: String): Regional? =
    if (native.getOrNull(2) == ':') Regional(letters, native.substring(3), native.substring(0, 2))
    else languageOf(native)?.let { Regional(letters, native, it.code) }

/**
 * [text] for the downloaded voices, which speak many languages, but only one at a time without an accent. So the names in
 * it, and words in other alphabets, are left for them to say on their own, and English words that they would get wrong are
 * [respelled]. What the owner taught Jarvis to say, in [own], goes before everything else.
 */
fun mixed(text: String, own: Map<String, String> = emptyMap()): Mixed {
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
    return Mixed(out.append(respelled(text.substring(from))).toString(), parts)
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
