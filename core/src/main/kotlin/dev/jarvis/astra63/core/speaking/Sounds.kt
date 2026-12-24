package dev.jarvis.astra63.core.speaking

import java.text.Normalizer

/**
 * A sound of speech, and the mouth that makes it: how far the jaw drops, how wide or round the lips are, whether they
 * press together, whether the lower lip goes under the teeth, and how high the tongue is. Each is from 0 to 1.
 *
 * @property ms How long it usually lasts.
 */
internal enum class Phone(val ms: Int, vararg val mouth: Float) {
    AA(130, .90f, .12f, 0f, 0f, 0f, 0f), AE(115, .68f, .48f, 0f, 0f, 0f, 0f), EH(90, .46f, .52f, 0f, 0f, 0f, .05f),
    EE(110, .24f, 1f, 0f, 0f, 0f, .12f), IH(65, .26f, .62f, 0f, 0f, 0f, .10f), OH(130, .58f, 0f, .70f, 0f, 0f, 0f),
    OO(110, .20f, 0f, 1f, 0f, 0f, 0f), UH(65, .40f, .10f, .10f, 0f, 0f, 0f),
    M(75, 0f, .02f, .04f, 1f, 0f, 0f), P(80, 0f, .02f, .04f, 1f, 0f, 0f), F(85, .10f, .20f, 0f, 0f, 1f, 0f), TH(60, .28f, .20f, 0f, 0f, 0f, .55f),
    CH(100, .16f, 0f, .60f, 0f, 0f, .15f), R(65, .20f, 0f, .45f, 0f, 0f, .20f), L(65, .42f, .28f, 0f, 0f, 0f, 1f),
    N(65, .22f, .30f, 0f, 0f, 0f, .92f), T(65, .20f, .34f, 0f, 0f, 0f, .92f), S(100, .10f, .50f, 0f, 0f, 0f, .20f),
    K(75, .24f, .16f, 0f, 0f, 0f, 0f), H(55, .34f, .16f, 0f, 0f, 0f, 0f), W(65, .12f, 0f, 1f, 0f, 0f, 0f),
    Rest(0, 0f, 0f, 0f, 0f, 0f, 0f);
}

private fun phones(names: String): List<Phone> = if (names.isEmpty()) emptyList() else names.split(' ').map(Phone::valueOf)

/** Spelling to sounds: the first rule that fits wins. It is a sketch of English, good enough to read lips by. */
private val RULES = listOf(
    "tion" to "CH UH N", "sion" to "CH UH N", "cious" to "CH UH S", "tious" to "CH UH S", "eigh" to "EH EE", "ough" to "OH", "augh" to "OH", "igh" to "AA EE", "tch" to "CH",
    "sch" to "S K", "th" to "TH", "sh" to "CH", "ch" to "CH", "j" to "CH", "ph" to "F", "wh" to "W", "^wr" to "R", "^kn" to "N", "^ps" to "S", "qu" to "K W",
    "ng" to "N", "ck" to "K", "dg(?=e)" to "CH", "g(?=[eiy])" to "CH", "gh" to "", "mb$" to "M", "ah(?![aeiouy])" to "AA", "c(?=[eiy])" to "S",
    "ee" to "EE", "ea" to "EE", "ie(?=.)" to "EE", "oo" to "OO", "ew" to "OO", "ue$" to "OO", "ui" to "OO", "ou" to "AA OO", "ow$" to "OH OO", "ow" to "AA OO", "oi" to "OH EE", "oy" to "OH EE",
    "ai" to "EH EE", "ay" to "EH EE", "ei" to "EH EE", "ey(?=.)" to "EH EE", "ey$" to "EE", "au" to "OH", "aw" to "OH", "al(?=[kl])" to "OH", "oa" to "OH OO", "ie$" to "AA EE", "eu" to "OO",
    "a(?=tion|[^aeiouwxyr]e(s|d)?$)" to "EH EE", "i(?=[^aeiouwxy]e(s|d)?$)" to "AA EE", "o(?=[^aeiouwxy]e(s|d)?$)" to "OH OO", "u(?=[^aeiouwxy]e(s|d)?$)" to "OO", "e(?=[^aeiouwxy]e(s|d)?$)" to "EE",
    "a(?=r)" to "AA", "[eiu](?=r)" to "UH", "o(?=r)" to "OH", "o(?=ld|st$)" to "OH OO", "i(?=nd$|ld$)" to "AA EE", "o$" to "OH OO", "i$" to "EE",
    "a$" to "UH", "a" to "AE", "e" to "EH", "i" to "IH", "o" to "AA", "u" to "UH", "y" to "IH",
    "m" to "M", "[bp]" to "P", "[fv]" to "F", "w" to "W", "r" to "R", "l" to "L", "n" to "N", "[td]" to "T", "x" to "K S", "[sz]" to "S", "[ckgq]" to "K", "h" to "H",
).map { (letters, sounds) -> Regex(letters) to phones(sounds) }

private val WHOLE = mapOf(
    "the" to "TH UH", "a" to "UH", "i" to "AA EE", "im" to "AA EE M", "me" to "M EE", "he" to "H EE", "she" to "CH EE", "we" to "W EE", "be" to "P EE", "you" to "OO", "your" to "OH R", "to" to "T OO", "two" to "T OO",
    "do" to "T OO", "who" to "H OO", "of" to "UH F", "so" to "S OH OO", "no" to "N OH OO", "go" to "K OH OO", "by" to "P AA EE", "my" to "M AA EE", "why" to "W AA EE", "try" to "T R AA EE",
    "they" to "TH EH EE", "are" to "AA R", "one" to "W UH N", "once" to "W UH N S", "is" to "IH S", "his" to "H IH S", "was" to "W AA S", "what" to "W AA T", "have" to "H AE F", "over" to "OH OO F UH",
    "only" to "OH OO N L EE", "eye" to "AA EE", "eyes" to "AA EE S", "said" to "S EH T", "does" to "T UH S", "some" to "S UH M", "come" to "K UH M", "comes" to "K UH M S", "love" to "L UH F",
    "people" to "P EE P L", "water" to "W OH T UH", "there" to "TH EH R", "their" to "TH EH R", "were" to "W UH R", "earth" to "UH R TH", "great" to "K R EH EE T", "move" to "M OO F", "moves" to "M OO F S",
    "would" to "W OO T", "could" to "K OO T", "should" to "CH OO T", "any" to "EH N EE", "many" to "M EH N EE", "know" to "N OH OO", "how" to "H AA OO", "now" to "N AA OO", "low" to "L OH OO",
    "eight" to "EH EE T", "heart" to "H AA R T", "years" to "EE R S", "year" to "EE R", "because" to "P EE K OH S", "about" to "UH P AA OO T", "into" to "IH N T OO", "hour" to "AA OO R", "pi" to "P AA EE",
).mapValues { phones(it.value) }

private val LETTERS = mapOf(
    'a' to "EH EE", 'b' to "P EE", 'c' to "S EE", 'd' to "T EE", 'e' to "EE", 'f' to "EH F", 'g' to "CH EE", 'h' to "EH EE CH", 'i' to "AA EE", 'j' to "CH EH EE", 'k' to "K EH EE", 'l' to "EH L", 'm' to "EH M",
    'n' to "EH N", 'o' to "OH OO", 'p' to "P EE", 'q' to "K OO", 'r' to "AA R", 's' to "EH S", 't' to "T EE", 'u' to "OO", 'v' to "F EE", 'w' to "T UH P L OO", 'x' to "EH K S", 'y' to "W AA EE", 'z' to "S EH T",
).mapValues { phones(it.value) }

private val ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
private val TENS = "zero ten twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
private val ACCENTS = Regex("\\p{Mn}+")
private val NUMBER = Regex("\\d+(?:,\\d{3})*(?:\\.\\d+)?")
private val PARTS = Regex("[a-z]+|\\d+(?:,\\d{3})*(?:\\.\\d+)?|[%°£$€&+=]")
private val SIGNS = mapOf("%" to "per cent", "°" to "degrees", "£" to "pounds", "$" to "dollars", "€" to "euros", "&" to "and", "+" to "plus", "=" to "equals")

private fun count(number: Long): String = when {
    number < 20 -> ONES[number.toInt()]
    number < 100 -> TENS[(number / 10).toInt()] + if (number % 10 > 0) " ${ONES[(number % 10).toInt()]}" else ""
    number < 1_000 -> "${count(number / 100)} hundred" + if (number % 100 > 0) " and ${count(number % 100)}" else ""
    else -> listOf(1_000_000_000_000 to "trillion", 1_000_000_000L to "billion", 1_000_000L to "million", 1_000L to "thousand").first { number >= it.first }.let { (size, name) ->
        "${count(number / size)} $name" + if (number % size > 0) " ${count(number % size)}" else ""
    }
}

/** A number as people say it. Four digits from 1100 to 2099 are most likely a year. */
private fun counted(digits: String): String {
    val whole = digits.substringBefore('.').replace(",", "")
    val after = digits.substringAfter('.', "").map { ONES[it - '0'] }
    val number = whole.toLongOrNull()
    val said = when {
        number == null || number >= 1_000_000_000_000_000 || whole.length > 1 && whole[0] == '0' -> whole.map { ONES[it - '0'] }.joinToString(" ")
        ',' !in digits && after.isEmpty() && (number in 1100..1999 || number in 2010..2099) ->
            "${count(number / 100)} ${if (number % 100 == 0L) "hundred" else if (number % 100 < 10) "oh ${count(number % 100)}" else count(number % 100)}"
        else -> count(number)
    }
    return if (after.isEmpty()) said else "$said point ${after.joinToString(" ")}"
}

private fun spelled(word: String): List<Phone> {
    WHOLE[word]?.let { return it }
    val all = ArrayList<Phone>()
    var vowels = 0
    var i = 0
    while (i < word.length) {
        val left = word.length - i
        if (left == 1 && word[i] == 'e' && vowels > 0) break
        if (left == 1 && word[i] == 'y' && i > 1) {
            all += if (vowels > 0) listOf(Phone.EE) else listOf(Phone.AA, Phone.EE)
            break
        }
        if (left == 2 && vowels > 0 && word[i] == 'e' && (word[i + 1] == 'd' && word[i - 1] !in "td" || word[i + 1] == 's' && word[i - 1] !in "szxhcg")) {
            all += if (word[i + 1] == 'd') Phone.T else Phone.S
            break
        }
        var step = 1
        // A rule may look at the letters after its own, and at the start of the word only when it says so.
        for ((letters, sounds) in RULES) {
            if (letters.pattern[0] == '^' && i > 0) continue
            val hit = letters.matchAt(word, i) ?: continue
            all += sounds
            if (word[i] in "aeiouy") vowels++
            step = hit.value.length.coerceAtLeast(1)
            break
        }
        i += step
    }
    return all
}

/** How the letters of other alphabets sound. A bare Hindi consonant is followed by a short a, except at the end of a word. */
private val OTHERS: Map<Char, List<Phone>> = (
    "अ=UH आ=AA इ=IH ई=EE उ=OO ऊ=OO ऋ=R+IH ए=EH+EE ऐ=EH ओ=OH ऑ=OH औ=OH ा=AA ि=IH ी=EE ु=OO ू=OO ृ=R+IH े=EH+EE ै=EH ो=OH ॉ=OH ौ=OH ं=N ँ=N ः=H " +
        "क=K ख=K ग=K घ=K ङ=N च=CH छ=CH ज=CH झ=CH ञ=N ट=T ठ=T ड=T ढ=T ण=N त=T थ=T द=T ध=T न=N प=P फ=F ब=P भ=P म=M य=EE र=R ल=L व=F श=CH ष=CH स=S ह=H " +
        "а=AA б=P в=F г=K ґ=K д=T е=EH ё=OH є=EH ж=CH з=S и=IH і=EE ї=EE й=EE к=K л=L м=M н=N о=OH п=P р=R с=S т=T у=OO ф=F х=H ц=T+S ч=CH ш=CH щ=CH ы=IH э=EH ю=OO я=AA " +
        "ا=AA أ=AE إ=IH آ=AA ب=P ت=T ث=TH ج=CH ح=H خ=K د=T ذ=TH ر=R ز=S س=S ش=CH ص=S ض=T ط=T ظ=TH ع=AA غ=K ف=F ق=K ك=K ل=L م=M ن=N ه=H و=OO ي=EE ى=AA ة=UH"
    ).split(' ').associate { it[0] to phones(it.substring(2).replace('+', ' ')) }

private const val HINDI_CONSONANTS = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह"
private val KOREAN_VOWELS = phones("AA AE AA AE UH EH UH EH OH AA AE EH OH OO UH EH EE OO IH EE EE")

/** The sounds of a word in another alphabet, or none when it is in this one. */
private fun foreign(word: String): List<Phone> {
    val letters = Normalizer.normalize(word, Normalizer.Form.NFC).lowercase()
    val all = ArrayList<Phone>()
    letters.forEachIndexed { i, letter ->
        val next = letters.getOrNull(i + 1)
        when {
            letter in OTHERS -> {
                all += OTHERS.getValue(letter)
                if (letter in HINDI_CONSONANTS && next != null && (next in HINDI_CONSONANTS || next in "ंँः")) all += Phone.UH
            }
            // A Korean letter is a whole syllable, whose vowel can be worked out from its number.
            letter in '가'..'힣' -> { all += Phone.T; all += KOREAN_VOWELS[(letter - '가') / 28 % 21] }
            // A Japanese or Chinese sign is about one syllable. Which one takes a dictionary, so the mouth only keeps time.
            letter in '\u3040'..'\u30ff' || letter in '\u3400'..'\u9fff' -> { all += Phone.T; all += if (letter.code % 2 == 0) Phone.AA else Phone.OH }
        }
    }
    return all
}

/** The sounds of one word as it is written, which may have marks, digits or several parts. */
internal fun soundsOf(word: String): List<Phone> {
    val bare = word.filter(Char::isLetter)
    if (bare.isNotEmpty() && bare[0].code > 0x36F && bare != "π") foreign(word).takeIf { it.isNotEmpty() }?.let { all -> return all.filterIndexed { i, phone -> i == 0 || all[i - 1] != phone } }
    // Letters that are said one by one, such as DNA.
    if (bare.length in 2..5 && bare.all(Char::isUpperCase) && word.none(Char::isDigit) && bare.all { it in 'A'..'Z' }) return bare.lowercase().flatMap { LETTERS.getValue(it) }
    val plain = ACCENTS.replace(Normalizer.normalize(word, Normalizer.Form.NFD), "").lowercase().replace("π", "pi").replace(Regex("(?<=[a-z])['’](?=[a-z])"), "")
    val all = PARTS.findAll(plain).flatMap { part ->
        val text = part.value
        when {
            NUMBER.matches(text) -> counted(text).split(' ').flatMap(::spelled)
            text in SIGNS -> SIGNS.getValue(text).split(' ').flatMap(::spelled)
            text.length == 1 && text != "a" && text != "s" -> LETTERS.getValue(text[0])
            else -> spelled(text)
        }
    }.toList()
    return all.filterIndexed { i, phone -> i == 0 || all[i - 1] != phone }
}
