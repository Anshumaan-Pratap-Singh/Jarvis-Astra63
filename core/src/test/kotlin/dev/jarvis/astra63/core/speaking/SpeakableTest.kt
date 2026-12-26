package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeakableTest {
    private fun says(expected: String, text: String) = assertEquals(expected, speakable(text))

    @Test fun sumsAreReadOut() {
        assertEquals("12 times 13 equals 156.", speakable("12 × 13 = 156."))
        assertEquals("the square root of 2 is about 1.414214.", speakable("√2 is about 1.414214."))
        assertEquals("minus 40 °C is minus 40 °F.", speakable("−40 °C is −40 °F."))
        assertEquals("100 minus 37 equals 63.", speakable("100 − 37 = 63."))
    }

    @Test fun plainTextIsUnchanged() {
        for (text in listOf(
            "Dr. Patel said it's 3.5 km away.",
            "It costs £4.50, or 20% less.",
            "“Really?” she asked.",
            "Meet at 10 a.m. or 14:30.",
            "It's 20°C in C# street, 5 - 3 = 2 & a < b.",
        )) says(text, text)
    }

    @Test fun emphasisHeadingsAndCodeMarksAreRemoved() {
        says("This is very important.", "This is **very** *important*.")
        says("Weather. Dry.", "## Weather\nDry.")
        says("Run the backup now.", "Run the `backup` __now__.")
        says("Open my file name.", "Open `my_file_name`.")
        says("Old price.", "~~Old~~ price.")
        says("Quoted words.", "> Quoted words.")
    }

    @Test fun listsBecomeShortSentences() {
        says("You need: Milk. Eggs, two. Bread", "You need:\n- Milk\n* Eggs, two\n• **Bread**")
        says("1, Boil the water. 2, Add the tea.", "1. Boil the water.\n2) Add the tea.")
        says("Buy milk. Post letter", "- [ ] Buy milk\n- [x] Post letter")
    }

    @Test fun wrappedLinesStayInOneSentence() {
        says("The train leaves at nine from platform two.", "The train leaves at nine\nfrom platform two.")
    }

    @Test fun linksKeepOnlyTheirWords() {
        says("See the guide for more.", "See [the guide](https://example.com/a_(b)?q=1 \"Guide\") for more.")
        says("A cat", "![A cat](cat.png)")
        says("Visit example.com. Then rest.", "Visit https://www.example.com/a/b.html?x=1. Then rest.")
        says("Try bbc.co.uk now", "Try <https://bbc.co.uk> now")
        says("It opened in 1894.", "It opened in 1894.[1][^2]")
    }

    @Test fun emojiAndArrowsAreRemoved() {
        says("Done!", "Done! ✅🎉")
        says("Hello there.", "👋🏽 Hello there 👨‍👩‍👧.")
        says("Home, Settings, Sound", "Home → Settings → Sound")
        says("", "👍")
        says("1 Start", "1️⃣ Start")
    }

    @Test fun codeBlocksAreMentionedNotRead() {
        says("Try this: The code is on your screen. Then run it.", "Try this:\n```kotlin\nval x = 1\n```\nThen run it.")
        says("The code is on your screen.", "```\nunfinished")
    }

    @Test fun tablesAreReadRowByRow() {
        says("Day, High. Monday, 12", "| Day | High |\n|---|:--:|\n| Monday | 12 |")
    }

    @Test fun symbolsThatReadBadlyAreSpelledOut() {
        says("For fruit, for example apples, that is pomes.", "For fruit, e.g. apples, i.e. pomes.")
        says("It is about 5 miles.", "It is ~5 miles.")
        says("3 times 4 is 12.", "3 * 4 is 12.")
        says("5 + 4 = 9", "$5 + 4 = 9$")
        says("So 5 + 4 = 9.", "So $$5 + 4 = 9$$.")
        says("It costs $5 + $4 = $9 in all.", "It costs $5 + $4 = $9 in all.")
        says("From $5 to $9", "From $5 to $9")
    }

    @Test fun cleaningTwiceChangesNothingMore() {
        val reply = "## Plan\n1. **Boil** water, e.g. [now](https://a.b)\n- 3 * 4 → `my_file` 😀\n```\nx\n```\n| a | b |\n|--|--|\nBye"
        says(speakable(reply), speakable(reply))
    }

    @Test fun nothingToSayIsBlank() {
        for (text in listOf("", "  \n ", "---", "***", "...", "| --- |")) says("", text)
    }
}
