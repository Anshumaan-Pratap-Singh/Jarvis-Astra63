package dev.jarvis.astra63.core.speaking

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
Brahma|ब्रह्मा|Bruh-mah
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
Dvořák||Dvor-zhahk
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

private val WORDS = Regex("(?<![\\p{L}\\p{M}\\d])(?:${SAID.keys.sortedByDescending { it.length }.joinToString("|")})(?![\\p{L}\\p{M}\\d])", RegexOption.IGNORE_CASE)

/** [text] for a voice that reads letters. [scripts] says whether it can also read the alphabets of other languages. */
fun pronounced(text: String, scripts: Boolean): Pronounced {
    val out = StringBuilder()
    val changes = ArrayList<Pronounced.Change>()
    var from = 0
    for (found in WORDS.findAll(text)) {
        val (script, sound) = SAID.getValue(found.value.lowercase())
        val to = found.range.last + 1
        // An English ending, as in "Brahma's", only fits English letters.
        val owns = text.getOrNull(to).let { it == '\'' || it == '’' }
        out.append(text, from, found.range.first)
        val at = out.length
        out.append(if (scripts && script.isNotEmpty() && !owns) script else sound)
        changes += Pronounced.Change(at, out.length, found.range.first, to)
        from = to
    }
    return if (changes.isEmpty()) Pronounced(text, changes) else Pronounced(out.append(text, from, text.length).toString(), changes)
}
