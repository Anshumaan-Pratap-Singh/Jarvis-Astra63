package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiguresTest {
    private fun read(text: String) = figuresRead(text).replace(GLUE, ' ')

    private fun check(vararg pairs: Pair<String, String>) {
        for ((written, said) in pairs) {
            assertEquals(said, read(written))
            // The lips and the words on the screen count the words between spaces.
            assertEquals(written, written.split(' ').size, figuresRead(written).split(' ').size)
        }
    }

    @Test fun `units are said in full`() = check(
        "It’s 5 km away." to "It’s five kilometres away.",
        "It’s 1 km away, or 1.5 km." to "It’s one kilometre away, or one point five kilometres.",
        "It’s 6°C now, and -5 °C tonight." to "It’s six degrees Celsius now, and minus five degrees Celsius tonight.",
        "A 67 W charger gives 67 W." to "A sixty-seven watt charger gives sixty-seven watts.",
        "Pour 600 ml into it." to "Pour six hundred millilitres into it.",
        "They go 110 km/h, or 9.8 m/s²." to "They go one hundred and ten kilometres per hour, or nine point eight metres per second squared.",
        "It has 65 m² and 5 GB/month." to "It has sixty-five square metres and five gigabytes per month.",
        "Take 5 mg/day." to "Take five milligrams per day.",
        "I’m 6'2\" tall." to "I’m six foot two tall.",
        "Speed in km/h, 20p per kWh" to "Speed in kilometres per hour, twenty pence per kilowatt-hour",
        "Watch it in 1080p." to "Watch it in ten eighty P.",
    )

    @Test fun `units are read the same after the signs became words`() {
        assertEquals("It has sixty-five square metres.", read(speakable("It has 65 m².")))
        assertEquals("Gravity is nine point eight metres per second squared.", read(speakable("Gravity is 9.8 m/s².")))
        assertEquals("Water has one thousand kilograms per cubic metre.", read(speakable("Water has 1,000 kg/m³.")))
        assertEquals("ee equals M C squared.", read(speakable("E = mc².")))
    }

    @Test fun `money is said the way people say it`() = check(
        "It costs £4.50, not £1." to "It costs four pounds fifty, not one pound.",
        "It costs £0.99 or 20p." to "It costs ninety-nine pence or twenty pence.",
        "They got $1,200 and £3m." to "They got one thousand two hundred dollars and three million pounds.",
        "It made $7.8 billion." to "It made seven point eight billion dollars.",
        "It costs $20-30." to "It costs twenty to thirty dollars.",
        "It costs £5/month." to "It costs five pounds per month.",
    )

    @Test fun `times and dates`() = check(
        "At 9:05, 14:30, 3:00 or 7:30pm." to "At nine oh five, fourteen thirty, three o'clock or seven thirty p.m.",
        "At 10 a.m. on Monday." to "At ten a.m. on Monday.",
        "We met at 10 a.m. Then we left at 11 a.m." to "We met at ten a.m. Then we left at eleven a.m.",
        "On 24 December 2026" to "On the twenty-fourth of December twenty twenty-six",
        "On December 24, 2026" to "On December the twenty-fourth, twenty twenty-six",
        "On 3/4/1998 and 2026-12-24" to "On the third of April nineteen ninety-eight and the twenty-fourth of December twenty twenty-six",
        "In 1789, 1905, 2008, the 1990s and the '80s" to "In seventeen eighty-nine, nineteen oh five, two thousand and eight, the nineteen nineties and the eighties",
        "Rest for 30s, then wait 45s." to "Rest for thirty seconds, then wait forty-five seconds.",
        "A man in his 30s, in the 30s" to "A man in his thirties, in the thirties",
        "In 1066 there were 1066 men." to "In ten sixty-six there were one thousand and sixty-six men.",
        "Open 9:00-17:30, or 4-6pm" to "Open nine o'clock to seventeen thirty, or four to six p.m.",
        "In December 2026" to "In December twenty twenty-six",
    )

    @Test fun `ranges, scores and fractions`() = check(
        "It takes 5–10 days, or 10-15." to "It takes five to ten days, or ten to fifteen.",
        "The war of 1939–45 ended 3-1." to "The war of nineteen thirty-nine to forty-five ended three one.",
        "From 20-25°C" to "From twenty to twenty-five degrees Celsius",
        "The ratio is 16:9." to "The ratio is sixteen to nine.",
        "Add 1/2 a cup" to "Add half a cup",
        "Use 1/2 or ¾ or 1 1/2 or 2½ cups." to "Use a half or three quarters or one and a half or two and a half cups.",
        "It got 4.5/5, and 3/5 of them went 24/7." to "It got four point five out of five, and three fifths of them went twenty-four seven.",
    )

    @Test fun `sums keep their signs`() = check(
        "If x = 3 then y ≥ 2." to "If x equals three then why is at least two.",
        "Values > 5 and 30 ± 2" to "Values more than five and thirty plus or minus two",
        "So 5 - 3 = 2." to "So five minus three equals two.",
        "Then y = 2x + 3." to "Then why equals two x plus three.",
        "So a + b > a, and a² = 4." to "So ay plus b is more than ay, and ay squared equals four.",
        "Write f(x), sin(x) and dy/dx." to "Write F of X, sine of x and dee why by dee ex.",
        "The area is πr²." to "The area is pi R squared.",
        "So 3⁴ = 81, 2¹⁰ = 1,024 and 10⁻³ is 0.001." to "So three to the power of four equals eighty-one, two to the power of ten equals one thousand and twenty-four and ten to the power of minus three is zero point zero zero one.",
        "So 2^10 = 1024, x^2 = 4 and x^n is more." to "So two to the power of ten equals one thousand and twenty-four, x squared equals four and x to the power of N is more.",
        "Ortega y Gasset, x and y, 5 + a cake" to "Ortega y Gasset, x and why, five plus a cake",
        "It is 2x faster." to "It is two times faster.",
        "It was -5." to "It was minus five.",
    )

    @Test fun `kings, wars and short forms`() = check(
        "Louis XVI and Henry VIII’s wives" to "Louis the sixteenth and Henry the eighth’s wives",
        "World War II, and Elizabeth I was queen." to "World War two, and Elizabeth the first was queen.",
        "Mary I think Malcolm X was right. After the War I went home." to "Mary I think Malcolm X was right. After the War I went home.",
        "World War I began, and a Type I error too." to "World War one began, and a Type one error too.",
        "Dr. Patel lives in St. John’s Wood." to "Doctor Patel lives in Saint John’s Wood.",
        "In St. Ives I went from Baker St. to High St. It was far." to "In Saint Ives I went from Baker Street to High Street. It was far.",
        "Cats vs. dogs, birds, etc. are fine." to "Cats versus dogs, birds, et cetera are fine.",
        "I like cats, dogs, etc." to "I like cats, dogs, et cetera.",
        "Write to sam@example.com about M&S." to "Write to sam at example.com about M and S.",
        "See No. 5 or #6 & others." to "See number five or number six and others.",
    )

    @Test fun `plain numbers, versions and telephones`() = check(
        "About 12,345 of 1,000,000 are 3.75." to "About twelve thousand three hundred and forty-five of one million are three point seven five.",
        "The 22nd of 3 in room 101" to "The twenty-second of three in room one oh one",
        "Version 0.4.6 is out." to "Version zero point four point six is out.",
        "Call 0113 496 0123 now." to "Call oh one one three four nine six oh one two three now.",
        "Water is H2O, C++ isn’t, and A+ is a grade." to "Water is H two O, C plus plus isn’t, and ay plus is a grade.",
        "A 3-year plan for COVID-19" to "A three-year plan for COVID-nineteen",
    )

    @Test fun `everything else stays`() {
        for (text in listOf("", "I am here. You are there.", "CO2, MP3, 4K and 5G", "A USB-C stick with the BBC’s DNA", "I like it a lot, I’m sure.", "ब्रह्मा और शिव", "Part of me")) assertEquals(text, figuresRead(text))
        assertTrue(figuresRead("99999999999999999999999 km").startsWith("Nine${GLUE}nine"))
    }
}
