package dev.jarvis.astra63.core.looks

// The words for colours, and for things that everyone knows by their colours.

private val PLAIN: Map<String, Int> = """
red e0202c;crimson c41230;scarlet f0281e;maroon 7a1526;burgundy 6e1030;ruby c8102e;cherry c2183a;blood 8a0a12;rust b0441c;brick a63d2f;
orange ff8a1e;amber ffb02e;tangerine ff7a28;peach ffc09a;apricot ffb27a;coral ff6f5a;salmon fa8a78;terracotta c8603c;saffron ff9a2e;pumpkin f07818;carrot f0801e;
yellow ffdc32;gold e8b030;golden e8b030;lemon fff04a;mustard d4a522;honey e8a82c;cream fff3d6;beige e8d9bc;sand dcc79a;ivory fffbea;
green 2fae4e;lime a4e02e;olive 8a8c34;mint 98f0c0;emerald 14a868;jade 28a878;forest green 1f6a38;grass green 58b038;sage 9cb48c;pistachio b4d88a;moss 78904a;khaki bcae74;
teal 128c8c;turquoise 38d8cc;aqua 4ce8e0;cyan 28e0f0;aquamarine 78f0cc;
blue 2f6cf0;navy 14225c;azure 3c98ff;sky blue 86ccff;baby blue a4d8ff;ice blue c4ecff;royal blue 3050e0;cobalt 1c48b8;sapphire 1838a8;denim 4a6ea0;indigo 3c2ca0;ultramarine 2c2cd0;electric blue 2c78ff;
purple 8c3cd8;violet 8a4cf0;lavender c4a8f4;lilac cca4e8;mauve c490c8;plum 803078;magenta e828c0;fuchsia f030b0;amethyst 9c5cd8;aubergine 4c1c44;grape 6c2c98;
pink ff8cc0;hot pink ff3c9c;rose f05a88;blush f8c0c4;bubblegum ff94cc;baby pink ffc8dc;
brown 7c4a28;chocolate 5a3018;chestnut 88442a;tan d2a878;caramel c07c34;coffee 6a4228;copper c8703c;bronze b07c38;mahogany 6c281c;hazel 96703a;cinnamon b4622c;auburn 8c3420;ginger d06a24;blonde ecc878;blond ecc878;brunette 4a2c1c;
grey 8a9098;gray 8a9098;silver c8d0dc;charcoal 3a3e46;slate 58667c;ash b4b4b0;steel 8c9cac;chrome d8e2ee;platinum e6e8ec;smoke 98a0a8;lead 5c6470;
white ffffff;snow f8fcff;pearl f4eee6;milk fdfbf2;bone ece2cc;
black 16161c;jet black 08080c;ebony 1c1814;midnight 101638;midnight blue 141c50;ink 141830;onyx 101014
""".trim().replace("\n", "").split(';').filter { it.isNotBlank() }.associate { entry -> entry.trim().let { it.substringBeforeLast(' ') to it.substringAfterLast(' ').toInt(16) } }

/** The colours of flags: how they lie, then each of them. */
private val WRITTEN_FLAGS = """
    indian|india|indias=b ff9a2e ffffff 138808;british|uk|union jack|english and scottish|united kingdom|great britain|britain=m 012169 ffffff c8102e;english|england=m ffffff ffffff ce1124;scottish|scotland=m 0065bf 0065bf ffffff;
    welsh|wales=b ffffff c8102e 00ab39;irish|ireland=s 169b62 ffffff ff883e;american|usa|america|us|united states=b b22234 ffffff b22234 ffffff 3c3b6e;canadian|canada=s ff0000 ffffff ff0000;french|france=s 0055a4 ffffff ef4135;
    german|germany=b 181818 dd0000 ffce00;italian|italy=s 009246 ffffff ce2b37;spanish|spain=b aa151b f1bf00 aa151b;dutch|netherlands|holland=b ae1c28 ffffff 21468b;belgian|belgium=s 181818 fdda24 ef3340;swedish|sweden=m 006aa7 006aa7 fecc02;
    russian|russia=b ffffff 0039a6 d52b1e;ukrainian|ukraine=b 0057b7 ffd700;polish|poland=b ffffff dc143c;austrian|austria=b ed2939 ffffff ed2939;hungarian|hungary=b cd2a3e ffffff 436f4d;romanian|romania=s 002b7f fcd116 ce1126;bulgarian|bulgaria=b ffffff 00966e d62612;
    japanese|japan=m ffffff ffffff bc002d;chinese|china=m de2910 de2910 ffde00;pakistani|pakistan=m 01411c 01411c ffffff;bangladeshi|bangladesh=m 006a4e 006a4e f42a41;sri lankan|sri lanka=s 8d2029 ffbe29 00534e eb7400;nepali|nepal=m dc143c 003893 ffffff;
    brazilian|brazil=m 009c3b ffdf00 009c3b 002776;argentinian|argentina=b 74acdf ffffff 74acdf;mexican|mexico=s 006847 ffffff ce1126;jamaican|jamaica=m 009b3a fed100 181818;colombian|colombia=b fcd116 fcd116 003893 ce1126;
    nigerian|nigeria=s 008751 ffffff 008751;kenyan|kenya=b 181818 ffffff bb0000 ffffff 006600;ghanaian|ghana=b ce1126 fcd116 006b3f;south african|south africa=b de3831 ffffff 007a4d ffb612 002395;egyptian|egypt=b ce1126 ffffff 181818;turkish|turkey=m e30a17 e30a17 ffffff;
    greek|greece=b 0d5eaf ffffff;portuguese|portugal=s 006600 ff0000 ff0000;australian|australia=m 00008b 00008b ffffff e4002b;palestinian|palestine=b 181818 ffffff 007a3d ce1126;israeli|israel=b ffffff 0038b8 ffffff 0038b8 ffffff
"""

/** Things with more than one colour: what they are called, how the colours lie, and the colours. */
private val MANY: Map<String, Dye> = buildMap {
    fun put(names: String, pattern: Pattern, vararg colours: Int) = names.split('|').forEach { put(it, Dye(colours.toList(), pattern)) }
    put("rainbow|rainbows|every colour|all colours|all the colours|all colours of the rainbow|the colours of the rainbow|multicoloured|multi coloured|colourful|psychedelic|disco|pride", Pattern.Down, 0xE8202C, 0xFF8A1E, 0xFFDC32, 0x2FAE4E, 0x2F6CF0, 0x4B2CC0, 0xA03CE0)
    put("fire|flames|flame|fiery|on fire|flaming", Pattern.Down, 0xFFF0A0, 0xFFC832, 0xFF7A14, 0xE02808, 0x7A0E08)
    put("lava|magma|molten|volcano", Pattern.Mixed, 0xFF5A0A, 0x2A1010, 0xE02808, 0x401410, 0xFFB428, 0x301212)
    put("ice|icy|frost|frosty|frozen|crystal|glass|diamond|diamonds", Pattern.Mixed, 0xF4FCFF, 0xC4ECFF, 0x9CD8FF, 0xE4F6FF, 0x7CC0F4)
    put("water|ocean|sea|the ocean|the sea|waves|underwater", Pattern.Down, 0xA8F0F0, 0x38C8E0, 0x1888D0, 0x1450A8, 0x0C2C78)
    put("sunset|sunrise|dawn|dusk", Pattern.Down, 0x3C2C80, 0x9C3C98, 0xF0587C, 0xFF9450, 0xFFD878)
    put("galaxy|space|the night sky|night sky|nebula|cosmic|cosmos|universe|starry", Pattern.Mixed, 0x28185C, 0x5C2CA8, 0xC04CD0, 0x3C5CE0, 0xFFFFFF, 0x181038, 0x78C8FF)
    put("aurora|northern lights|the northern lights", Pattern.Down, 0x2C1C6C, 0x3C78C8, 0x38E0A0, 0xA0F88C, 0x18A890)
    put("forest|jungle|leaves|leafy|nature|spring", Pattern.Mixed, 0x2E7D32, 0x58A83C, 0x1F5A2C, 0x9CC83C, 0x7C5428)
    put("autumn|fall|autumn leaves", Pattern.Mixed, 0xC8481C, 0xF08C20, 0xE8B830, 0x8C2C18, 0x9C6428)
    put("marble|marbled", Pattern.Mixed, 0xF8F6F2, 0xE8E4DE, 0xFFFFFF, 0xC8C4C0, 0xF2EEE8)
    put("stone|rock|granite|concrete|statue|clay", Pattern.Mixed, 0xA8A49C, 0x8C8880, 0xBCB8AE, 0x78746C)
    put("wood|wooden|oak", Pattern.Rings, 0x9C6430, 0x7C4A22, 0xB47C44, 0x8A5628)
    put("camouflage|camo|army|military", Pattern.Spots, 0x5C6B3C, 0x34402A, 0x8C7C50, 0x22281C)
    put("candy|sweets|unicorn|cotton candy|candyfloss|pastel|pastels|pastel colours", Pattern.Down, 0xFFC8E4, 0xE0C8FF, 0xC4E0FF, 0xC4FFE4, 0xFFF4C0)
    put("neon|neon colours|neon lights|cyberpunk|synthwave|vaporwave", Pattern.Across, 0xFF2CC8, 0xA02CFF, 0x2C6CFF, 0x20F0FF)
    put("christmas|christmassy|festive", Pattern.Stripes, 0xD01C2C, 0xF8F8F8, 0x1C8C3C, 0xF8F8F8)
    put("halloween|spooky", Pattern.Mixed, 0xFF7A14, 0x1A1420, 0x7C2CB8, 0xFF9A2E)
    put("zebra|a zebra", Pattern.Stripes, 0xF8F8F8, 0x141418)
    put("tiger|tiger stripes|a tiger", Pattern.Bars, 0xF08820, 0x1C1410)
    put("leopard|leopard print|leopard spots|cheetah|jaguar|giraffe", Pattern.Spots, 0xE0A850, 0x3C2414)
    put("dalmatian|cow|cow print|dice", Pattern.Spots, 0xFAFAFA, 0x18181C)
    put("ladybird|ladybug", Pattern.Spots, 0xD81C24, 0x141418)
    put("bee|bumblebee|wasp", Pattern.Bars, 0xFFD028, 0x1A1614)
    put("watermelon", Pattern.Down, 0x1F7A34, 0xE8F4D8, 0xF0405C, 0xE8304C, 0xF0405C)
    put("strawberry", Pattern.Spots, 0xE0243C, 0xFFE080)
    put("chessboard|chess|checkers|checkered|chequered", Pattern.Mixed, 0xF4F4F4, 0x18181C)
    put("matrix|the matrix|hacker", Pattern.Mixed, 0x28FF5C, 0x0C7C2C, 0x14B844, 0x083C18)
    put("peacock", Pattern.Rings, 0x1C48C0, 0x14A8A0, 0x2FAE4E, 0xE8B030)
    put("toxic|radioactive|acid", Pattern.Mixed, 0xB4FF14, 0x6CE800, 0xE0FF64, 0x3C9C00)
    put("royal", Pattern.Mixed, 0x6C2CB0, 0x8C3CD8, 0xE8B030)
    put("dirt|mud|muddy|earth", Pattern.Mixed, 0x6C4824, 0x503418, 0x8C6438)
    for (flag in WRITTEN_FLAGS.replace("\n", "").split(';')) {
        val (names, spec) = flag.trim().split('=')
        val parts = spec.split(' ')
        val dye = Dye(parts.drop(1).map { it.toInt(16) }, when (parts[0]) { "b" -> Pattern.Bars; "s" -> Pattern.Halves; else -> Pattern.Mixed })
        for (name in names.split('|')) { put("$name flag", dye); put("the $name flag", dye); put("the flag of $name", dye); put("colours of the $name flag", dye); put("the colours of the $name flag", dye); put("$name colours", dye); put("$name flag colours", dye) }
    }
}

private val SHADES = mapOf(
    "light" to (0xFFFFFF to 0.42f), "pale" to (0xFFFFFF to 0.55f), "soft" to (0xFFFFFF to 0.38f), "pastel" to (0xFFFFFF to 0.55f), "faded" to (0xB8B8B8 to 0.45f), "dark" to (0x000000 to 0.48f), "deep" to (0x000000 to 0.35f),
    "dull" to (0x707070 to 0.40f), "dusty" to (0xA09890 to 0.40f),
)
private val STRONG = setOf("bright", "vivid", "neon", "electric", "hot", "glowing", "shiny", "metallic", "fluorescent", "luminous")

/** The most vivid relative of a colour. */
private fun vivid(rgb: Int): Int {
    val parts = IntArray(3) { rgb shr (16 - 8 * it) and 255 }
    val low = parts.min(); val high = parts.max()
    if (high - low < 12) return blend(rgb, 0xFFFFFF, 0.3f)
    return parts.fold(0) { sum, part -> (sum shl 8) or ((part - low * 0.75f) * 255 / (high - low * 0.75f)).toInt().coerceIn(0, 255) }
}

/** The most words that the name of a colour has. */
internal const val LONGEST_COLOUR = 7

/** What [words], such as "dark green" or "sunset", say about colour, or null. They must say nothing else. */
internal fun colourNamed(words: List<String>): Dye? {
    val text = words.joinToString(" ") { if (it == "colors" || it == "colour" || it == "color") "colours" else it }
    MANY[text]?.let { return it }
    PLAIN[text]?.let { return Dye(it) }
    if (words.size < 2) return if (text.endsWith("ish")) (PLAIN[text.dropLast(3)] ?: PLAIN[text.dropLast(4)] ?: PLAIN[text.dropLast(3) + "e"])?.let { Dye(blend(it, 0x909090, 0.25f)) } else null
    val rest = colourNamed(words.drop(1)) ?: return mixture(words)
    SHADES[words[0]]?.let { (to, share) -> return rest.copy(colours = rest.colours.map { blend(it, to, share) }) }
    return if (words[0] in STRONG) rest.copy(colours = rest.colours.map(::vivid)) else if (words[0] == "very" || words[0] == "really") rest else mixture(words)
}

/** "Blue green" and "reddish brown". */
private fun mixture(words: List<String>): Dye? {
    if (words.size != 2) return null
    val first = colourNamed(words.take(1)) ?: return null
    val second = PLAIN[words[1]] ?: return null
    return if (first.colours.size == 1) Dye(blend(second, first.colours[0], if (words[0].endsWith("ish")) 0.3f else 0.45f)) else null
}

/** One word for a colour, the nearest that there is one for. */
fun nameOf(rgb: Int): String = NAMED.minBy { (_, other) ->
    val r = (rgb shr 16 and 255) - (other shr 16 and 255); val g = (rgb shr 8 and 255) - (other shr 8 and 255); val b = (rgb and 255) - (other and 255)
    3 * r * r + 5 * g * g + 2 * b * b
}.first

private val NAMED = listOf("red", "maroon", "orange", "peach", "yellow", "gold", "cream", "green", "lime", "olive", "mint", "forest green", "teal", "turquoise", "blue", "navy", "sky blue", "indigo", "purple", "lavender", "magenta", "pink", "hot pink", "brown", "tan", "grey", "silver", "charcoal", "white", "black").map { it to PLAIN.getValue(it) }

/** The words that name a country or whoever lives there. */
internal val FLAGS: Set<String> by lazy { WRITTEN_FLAGS.replace("\n", "").split(';').flatMap { it.substringBefore('=').trim().split('|', ' ') }.filter { it.isNotEmpty() && it !in setOf("and", "jack", "states", "us") }.toSet() }
