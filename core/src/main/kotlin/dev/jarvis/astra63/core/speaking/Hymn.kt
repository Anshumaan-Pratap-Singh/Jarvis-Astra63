package dev.jarvis.astra63.core.speaking

/** Letters that only appear when a mantra or a verse is written out. */
private val sanskrit = Regex("[āīūṛṝḷṃṁḥṅñṭḍṇśṣ]", RegexOption.IGNORE_CASE)
private val sung = Regex("""\b(?:chant|mantra|recite the vedas?|sing (?:me )?(?:a |the )?hymn)\b""", RegexOption.IGNORE_CASE)

/** Whether Brahma recites something holy, so that his eyes close and his halo burns brighter. */
fun isHymn(request: String, reply: String) = sung.containsMatchIn(request) || sanskrit.containsMatchIn(reply)
