package dev.jarvis.astra63.core.looks

/**
 * Somebody's head, from a scan of a statue of him. Any character can take it on, and then it talks, blinks and smiles as
 * his own does.
 *
 * @property id What it is called in a [Look], and what its file is called.
 * @param colours What colours he had when he lived, as far as anyone wrote that down. Until the owner asks for them he
 * stays as he was carved.
 */
class Face(val id: String, val name: String, colours: String) {
    internal val natural: Map<Part, Dye> = colours.split("; ").associate { one -> Part.entries.first { it.word == one.substringBefore(':') } to Dye.read(one.substringAfter(": "))!! }

    /** What of it can have a colour of its own. */
    val parts: Set<Part> = setOf(Part.All, Part.Teeth, Part.Room) + natural.keys

    override fun toString() = id
}

/** Everyone whose statue Jarvis has. */
val FACES: List<Face> = listOf(
    Face("lincoln", "Abraham Lincoln", "skin: #e8bd98; hair: #4a3a32; beard: #3e302a; eyebrows: #3a2c26; lips: #b86a5c; eyes: #7a8aa0"),
    Face("washington", "George Washington", "skin: #f0c6a8; hair: #d8d2c8; eyebrows: #9a8a7c; lips: #c07868; eyes: #7f98b5"),
    Face("franklin", "Benjamin Franklin", "skin: #f0c4a4; hair: #a89c90; eyebrows: #8a7a6c; lips: #c07a6a; eyes: #8a8078"),
    Face("einstein", "Albert Einstein", "skin: #e6b996; hair: #e4e2de; moustache: #b9b2aa; eyebrows: #8f867e; lips: #b97766; eyes: #7a5a3c"),
    Face("darwin", "Charles Darwin", "skin: #e8b898; hair: #d9d5cf; beard: #e6e3de; moustache: #dcd8d2; eyebrows: #b3aaa0; lips: #b97766; eyes: #8294a6"),
    Face("leonardo", "Leonardo da Vinci", "skin: #e3b48f; hair: #a89a8c; beard: #b8ab9d; moustache: #aea193; eyebrows: #8f8072; lips: #b06c5a; eyes: #7d6a4e"),
    Face("shakespeare", "William Shakespeare", "skin: #ecc3a2; hair: #5a3d2a; beard: #5a3d2a; moustache: #533826; eyebrows: #5a3d2a; lips: #b86a5c; eyes: #6b5138"),
    Face("mozart", "Mozart", "skin: #f3cbb0; hair: #e6dccb; eyebrows: #a98d6a; lips: #c97b6c; eyes: #7fa0c0"),
    Face("beethoven", "Beethoven", "skin: #dca784; hair: #4d4640; eyebrows: #3b322c; lips: #ad6656; eyes: #6a4e38"),
    Face("napoleon", "Napoleon", "skin: #ecc2a0; hair: #4a3526; eyebrows: #4a3526; lips: #c07868; eyes: #8a9db0"),
    Face("socrates", "Socrates", "skin: #d9a57e; hair: #b4aca2; beard: #c4bdb3; moustache: #bab2a8; eyebrows: #8c8379; lips: #a86452; eyes: #6b5138"),
    Face("aurelius", "Marcus Aurelius", "skin: #dcaa84; hair: #5c4433; beard: #5a4434; moustache: #533e2f; eyebrows: #4a3729; lips: #ad6656; eyes: #6b5138"),
    Face("augustus", "Emperor Augustus", "skin: #e3b48e; hair: #b08a56; eyebrows: #8f6e44; lips: #b56e5c; eyes: #8fa6b8"),
)

fun faceCalled(id: String): Face? = FACES.find { it.id == id }
