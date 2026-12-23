package dev.jarvis.astra63.core.speaking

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

/**
 * Names and words that English spelling leads voices to say wrong, as they sound where they come from. First the word,
 * then its own script, then a spelling that an English voice says nearly right. The downloaded voices can read the
 * script. Each was tried with them, and where the script came out worse it is left out. A name with an English form of
 * its own, such as Plato or Athens, keeps that.
 */
private val SAID = """
Brahma|ब्रह्मा|Brumhaa
Brahman|ब्रह्मन|Bruh-mun
Vishnu|विष्णु|Vish-noo
Shiva||Shi-vah
Krishna||Krish-nah
Rama||Rah-mah
Sita|सीता|See-tah
Lakshmi|लक्ष्मी|Luck-shmee
Saraswati|सरस्वती|Suh-russ-wuh-tee
Parvati||Pahr-vuh-tee
Ganesha|गणेशा|Guh-nay-shah
Hanuman|हनुमान|Huh-noo-mahn
Durga|दुर्गा|Door-gah
Indra|इंद्रा|In-druh
Agni|अग्नि|Ugg-nee
Arjuna|अर्जुना|Ar-joo-nuh
karma||kur-mah
dharma||dhur-mah
moksha|मोक्षा|mohk-shah
nirvana|निर्वाणा|neer-vah-nah
samsara|संसारा|sun-sah-rah
Atman|आत्मन|Aht-mun
Veda|वेदा|Vay-dah
Vedas|वेदाज़|Vay-duz
Rigveda|ऋग्वेदा|Rig-vay-dah
Rig Veda|ऋग्वेदा|Rig-vay-dah
Upanishads|उपनिषद्स|Oo-puh-nee-shuds
Bhagavad Gita|भगवद गीता|Bhuh-guh-vud Gee-tah
Mahabharata|महाभारता|Muh-hah-bhah-ruh-tah
Ramayana|रामायणा|Rah-mah-yuh-nah
Buddha|बुद्धा|Bood-dhah
Gandhi|गांधी|Gahn-dhee
namaste|नमस्ते|nuh-muss-tay
Diwali|दिवाली|Dih-vah-lee
mantra|मंत्रा|mun-truh
chakra||chuck-ruh
Anshumaan|अंशुमान|Un-shoo-mahn
Anshuman|अंशुमान|Un-shoo-mahn
Siva||Shi-vah
Visnu|विष्णु|Vish-noo
Krsna||Krish-nah
Trimurti|त्रिमूर्ति|Trih-moor-tee
Rigvedic|ऋग्वैदिक|Rig-vay-dick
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
Sanskrit|संस्कृत|Sun-skrit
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
Mumbai|मुंबई|Moom-buy
Delhi|दिल्ली|Dill-ee
Kolkata|कोलकाता|Kole-kah-tah
paneer|पनीर|puh-neer
biryani|बिरयानी|beer-yah-nee
Nietzsche||Nee-chuh
Kierkegaard||Keer-kuh-gore
Schrodinger||Shrur-ding-er
Poincare||Pwan-kah-ray
Galois||Gal-wah
Cauchy||Koh-shee
Fourier||Foo-ree-ay
Debussy||Deb-yoo-see
Monet||Moh-nay
Hokusai||Hoh-koo-sigh
Kyoto||Kyoh-toh
Beijing||Bay-jing
Dostoevsky|Достоевский|Dus-tah-yev-skee
Tolstoy|Толстой|Tull-stoy
Tchaikovsky|Чайковский|Chy-koff-skee
Goethe||Gur-tuh
Descartes||Day-cart
Sartre||Sar-truh
Camus||Kah-moo
Rousseau||Roo-soh
Foucault||Foo-koh
Van Gogh||Vun Khokh
Chopin||Shoh-pan
Dvorak||Dvor-zhahk
Beethoven||Bayt-hoh-fun
Mozart||Moht-sart
Wagner||Vahg-ner
Einstein||Ine-shtine
Euler||Oy-ler
Dijkstra||Dyke-strah
Siobhan||Shiv-awn
Niamh||Neev
Saoirse||Seer-shuh
Xi Jinping||Shee Jin-ping
Nguyen||Ngwen
Quixote||Kee-hoh-tay
croissant||kwah-son
karaoke||kah-rah-oh-kay
Versailles||Vair-sigh
Laozi||Lao-dzuh
Lao Tzu||Lao-dzuh
Iran||Ee-rahn
Iraq||Ee-rahk
Louvre||Loov-ruh
""".trim().lines().associate { line -> line.split('|').let { (word, script, sound) -> word.lowercase() to (script to sound) } }

private val WORDS = wordsOf(SAID.keys)

/** [text] with plain letters in the same places, so that Brahmā, Śiva and Dvořák are found too. */
private fun plain(text: String) = if (text.all { it.code < 0x80 }) text else String(CharArray(text.length) { i ->
    val letter = text[i]
    if (letter.code < 0xC0 || letter.code > 0x24F && letter.code !in 0x1E00..0x1EFF) letter
    else Normalizer.normalize(letter.toString(), Normalizer.Form.NFD)[0]
})

/** The script and the sound of a name that Jarvis knows, or null. The script may be empty. */
internal fun known(word: String): Pair<String, String>? = SAID[plain(word).lowercase()]

private fun wordsOf(names: Collection<String>) =
    Regex("(?<![\\p{L}\\p{M}\\d])(?:${names.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\p{M}\\d])", RegexOption.IGNORE_CASE)

/**
 * [text] for a voice that reads letters. [scripts] says whether it can also read the alphabets of other languages. What
 * the owner taught Jarvis to say, in [own], goes before everything else.
 */
fun pronounced(text: String, scripts: Boolean, own: Map<String, String> = emptyMap()): Pronounced {
    val out = StringBuilder()
    val changes = ArrayList<Pronounced.Change>()
    var from = 0
    val words = if (own.isEmpty()) WORDS else wordsOf(SAID.keys + own.keys)
    for (found in words.findAll(plain(text))) {
        val word = found.value.lowercase()
        val (script, sound) = SAID[word] ?: ("" to found.value)
        val taught = own[word]?.takeIf { scripts || it.all { letter -> letter.code < 0x370 } }
        val to = found.range.last + 1
        out.append(text, from, found.range.first)
        val at = out.length
        out.append(taught ?: if (scripts && script.isNotEmpty()) script else sound)
        changes += Pronounced.Change(at, out.length, found.range.first, to)
        from = to
    }
    return if (changes.isEmpty()) Pronounced(text, changes) else Pronounced(out.append(text, from, text.length).toString(), changes)
}
