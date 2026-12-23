package dev.jarvis.astra63.core.language

import java.lang.Character.UnicodeScript

/** A language other than English that Jarvis can hear, think, write and say. */
enum class Language(val code: String, val title: String, internal val writing: String = "") {
    Hindi("hi", "Hindi", " in Devanagari script"), Spanish("es", "Spanish"), French("fr", "French"), German("de", "German"),
    Italian("it", "Italian"), Portuguese("pt", "Portuguese"), Dutch("nl", "Dutch"), Turkish("tr", "Turkish"),
    Vietnamese("vi", "Vietnamese"), Russian("ru", "Russian"), Ukrainian("uk", "Ukrainian"), Arabic("ar", "Arabic"),
    Japanese("ja", "Japanese"), Korean("ko", "Korean"),
}

/** Short words that are common in one language. None of them is an English word that people use often. */
private val COMMON = mapOf(
    Language.Hindi to "hai hain kya kaise kaisa kaisi mujhe mera meri mere tum tumhara aap aapka hum nahi nahin kyun kyu kahan kab kaun aur lekin karo karna karte bata batao chahiye tha thi raha rahi wala yeh woh bahut accha acha theek abhi mein haan",
    Language.Spanish to "el los las una unos es está están que qué cuál cómo dónde cuándo quién por para con sin pero como más muy mi mis tu tus su del al lo se y hola gracias buenos buenas puedes quiero tengo hay soy eres hoy mañana cuéntame dime",
    Language.French to "le les une des est sont et ou où que qui quoi quel quelle comment pourquoi quand je tu il elle nous vous ils mon ma mes ton ta ce cette dans avec sans mais très du au aux ne pas plus peux veux suis bonjour merci moi c'est qu'est s'il j'ai raconte dis",
    Language.German to "der das ein eine einen einem ist sind und oder aber wie wo wann warum wer welche ich du er sie wir ihr mein meine dein deine nicht kein keine mit ohne für auf zu zum zur von im es gibt kannst mir mich dir heute morgen bitte danke hallo sehr viele",
    Language.Italian to "il gli una è sono e che chi cosa come dove quando perché quale io tu lui lei noi voi mio mia tuo tua non più molto con senza per di del della nel nella ciao grazie puoi voglio oggi domani dimmi raccontami questo questa",
    Language.Portuguese to "os uma é são e que quem qual como onde quando porque eu tu ele ela nós você vocês meu minha seu sua não mais muito com sem por para do da dos das no na nos nas em olá obrigado obrigada pode quero tenho hoje amanhã conta isso isto está",
    Language.Dutch to "het een zijn en maar hoe waar wanneer waarom wie welke ik jij je hij zij wij jullie mijn jouw niet geen met zonder voor op van naar er kun kan mij vandaag morgen alstublieft dank hallo veel heel wat dit deze",
    Language.Turkish to "bir ve ama ne nasıl nerede zaman neden niçin kim hangi ben sen o biz siz benim senin bu şu değil var yok için ile çok daha mı mi mu mü bugün yarın lütfen teşekkürler merhaba bana sana kaç olacak",
    Language.Vietnamese to "là của và nhưng như thế nào đâu khi tại sao ai tôi bạn anh chị em nó chúng không có với cho trong một những các này đó gì rất hôm nay ngày mai xin cảm ơn chào được",
).mapValues { it.value.split(' ').toSet() }

private val ENGLISH = (
    "the a an is are was were be been am i you he she we they it me my your his her our their what which who where when why how do does did can could will would should have has had " +
        "and or but if so to of in on at by for from with about into not no yes please tell show draw make play set remind this that these those there here some any all more today tomorrow"
    ).split(' ').toSet()

/** Whole messages too short to count words in. */
private val GREETINGS = mapOf(
    Language.Hindi to "namaste|namaskar|shukriya|dhanyavaad|theek hai|haan ji", Language.Spanish to "hola|gracias|buenos días|buenas noches|adiós|sí", Language.French to "bonjour|bonsoir|merci|salut|oui",
    Language.German to "guten tag|guten morgen|danke|danke schön|tschüss|ja|nein", Language.Italian to "ciao|grazie|buongiorno|buonasera|sì", Language.Portuguese to "olá|obrigado|obrigada|bom dia|boa noite|sim|não",
    Language.Turkish to "merhaba|teşekkürler|evet|hayır", Language.Vietnamese to "xin chào|cảm ơn|vâng", Language.Dutch to "goedemorgen|dank je|dank je wel",
).flatMap { (language, all) -> all.split('|').map { it to language } }.toMap()

private val WORD = Regex("[\\p{L}\\p{M}'’]+")

private fun scriptOf(letter: Char): Language? = when (UnicodeScript.of(letter.code)) {
    UnicodeScript.DEVANAGARI -> Language.Hindi
    UnicodeScript.ARABIC -> Language.Arabic
    UnicodeScript.CYRILLIC -> Language.Russian
    UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA -> Language.Japanese
    UnicodeScript.HANGUL -> Language.Korean
    else -> null
}

/**
 * The language of [text], or null for English and for anything that can't be told. A mistake here would answer English
 * in another language, so a few foreign words, or one name in its own script, change nothing.
 */
fun languageOf(text: String): Language? {
    val letters = text.filter(Char::isLetter)
    if (letters.isEmpty()) return null
    val words = WORD.findAll(text.lowercase()).map { it.value.replace('’', '\'') }.toList()
    val scripts = letters.mapNotNull(::scriptOf).groupingBy { it }.eachCount()
    scripts.maxByOrNull { it.value }?.let { (language, count) ->
        // Japanese also uses Chinese characters, which only it has among these.
        val own = count + if (language == Language.Japanese) letters.count { UnicodeScript.of(it.code) == UnicodeScript.HAN } else 0
        val latin = letters.count { UnicodeScript.of(it.code) == UnicodeScript.LATIN }
        if (own >= latin && words.count { it in ENGLISH } < 2) {
            return if (language == Language.Russian && text.any { it in "іїєґІЇЄҐ" }) Language.Ukrainian else language
        }
    }
    GREETINGS[words.joinToString(" ")]?.let { return it }
    val english = words.count { it in ENGLISH }
    // Single letters are more often maths, such as "x and y".
    val long = words.filter { it.length > 1 }
    val (language, count) = COMMON.mapValues { (_, common) -> long.count { it in common } }.maxByOrNull { it.value } ?: return null
    return language.takeIf { count >= 2 && count > english && count * 3 >= words.size }
}

/** Whether [text] is surely English, and not only too short to tell. */
internal fun surelyEnglish(text: String) = languageOf(text) == null && WORD.findAll(text.lowercase()).count { it.value in ENGLISH } >= 2

private val ASKED_FOR = Regex(
    "\\b(?:reply|answer|respond|speak|talk|say|tell|explain|write|translate|describe)\\b.*\\b(?:in|into|to) (${Language.entries.joinToString("|") { it.title }})\\b", RegexOption.IGNORE_CASE,
)

/** The language that an English [request] wants the answer in, as in "tell me a story in Hindi". */
fun languageAskedFor(request: String): Language? =
    ASKED_FOR.find(request)?.groupValues?.get(1)?.let { name -> Language.entries.first { it.title.equals(name, ignoreCase = true) } }

/** Ends a request, so that the model answers in this language although everything else it reads is in English. */
internal fun Language.note() = "(Reply only in $title$writing.)"

/** Keeps to one language through the pieces of a reply, some of which are too short to tell. */
class Tongue {
    private var current: Language? = null

    /** A new reply begins. */
    fun begin() { current = null }

    fun of(piece: String): Language? {
        val told = languageOf(piece)
        if (told != null || surelyEnglish(piece)) current = told
        return current
    }
}
