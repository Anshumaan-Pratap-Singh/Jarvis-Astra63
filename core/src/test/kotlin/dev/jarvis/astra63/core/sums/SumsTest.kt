package dev.jarvis.astra63.core.sums

import org.junit.Assert.assertEquals
import org.junit.Test

class SumsTest {
    private fun check(vararg expected: Pair<String, String?>) {
        val wrong = expected.filter { (request, answer) -> exactAnswer(request) != answer }
        assertEquals(wrong.joinToString("\n") { (request, answer) -> "$request\n  wanted: $answer\n  got:    ${exactAnswer(request)}" }, 0, wrong.size)
    }

    @Test fun sums() = check(
        "What is 12 x 13?" to "12 × 13 = 156.",
        "what's 0.1 + 0.2" to "0.1 + 0.2 = 0.3.",
        "Hey Jarvis, what is seventeen times twenty-three" to "17 × 23 = 391.",
        "what's 1/3 + 1/4" to "1/3 + 1/4 = 7/12, which is about 0.5833333.",
        "calculate (3 + 4) * 2^10" to "(3 + 4) × 2¹⁰ = 7168.",
        "what is the square root of 144" to "√144 = 12.",
        "what is the square root of 2" to "√2 is about 1.414214.",
        "what's 123456789123456789 times 987654321987654321" to "123456789123456789 times 987654321987654321 = 121,932,631,356,500,531,347,203,169,112,635,269.",
        "7 divided by 0" to "You can’t divide by zero, so that has no answer.",
        "what's 2 to the power of 100" to "2¹⁰⁰ = 1,267,650,600,228,229,401,496,703,205,376.",
        "what is 1,250 plus 3,499" to "1250 + 3499 = 4749.",
        "what is the sine of 30 degrees" to "the sine of 30° = 0.5.",
        "what is sin 30" to "sin 30 = 0.5 in degrees. In radians it’s −0.9880316.",
        "what is the square root of minus 4" to "That has no answer among the real numbers.",
        "how much is half of 37" to "0.5 × 37 = 18.5.",
        "what's 2.5 million divided by 40" to "2500000/40 = 62,500.",
        "100 minus 37" to "100 − 37 = 63.",
    )

    @Test fun percentagesAndWholeNumbers() = check(
        "what's 15% of 80" to "15% of 80 is 12.",
        "what is fifteen percent of eighty" to "15% of 80 is 12.",
        "20% off 45" to "45 with 20% off is 36. You save 9.",
        "add 20% to 50" to "50 plus 20% is 60.",
        "what is 50 plus 20%" to "50 plus 20% is 60.",
        "12 is what percent of 80" to "12 is 15% of 80.",
        "what percentage of 80 is 12" to "12 is 15% of 80.",
        "what's the percentage change from 80 to 100" to "From 80 to 100 is an increase of 25%.",
        "what's 5 factorial" to "5! = 120.",
        "what is 10 choose 3" to "There are 120 ways to choose 3 from 10.",
        "what's the remainder when 17 is divided by 5" to "17 divided by 5 is 3, remainder 2.",
        "is 97 prime" to "Yes, 97 is prime.",
        "is 91 a prime number" to "No, 91 = 7 × 13.",
        "what are the prime factors of 360" to "360 = 2³ × 3² × 5.",
        "what's the greatest common divisor of 252 and 105" to "The greatest common divisor of 252 and 105 is 21.",
        "what's the lowest common multiple of 4 and 6" to "The least common multiple of 4 and 6 is 12.",
    )

    @Test fun units() = check(
        "convert 5 miles to km" to "5 miles is 8.04672 kilometres.",
        "how many kilometres are in five miles" to "5 miles is 8.04672 kilometres.",
        "what is 70 fahrenheit in celsius" to "70 °F is about 21.1 °C.",
        "what's minus 40 celsius in fahrenheit" to "−40 °C is −40 °F.",
        "what's 5 foot 11 in centimetres" to "5 feet 11 inches is 180.34 centimetres.",
        "5'11\" in cm" to "5 feet 11 inches is 180.34 centimetres.",
        "180 cm in feet" to "180 centimetres is about 5.90551 feet, or about 5 feet 11 inches.",
        "how many seconds in a day" to "1 day is 86,400 seconds.",
        "how many ounces in a pound" to "1 pound is 16 ounces.",
        "what is 11 stone 4 in kilos" to "11 stone 4 pounds is about 71.6676 kilograms.",
        "60 mph in km/h" to "60 miles per hour is 96.56064 kilometres per hour.",
        "how many litres in a gallon" to "1 gallon is 4.54609 litres. That’s the British gallon. An American one is about 3.785 litres.",
        "how many grams in a mile" to "Miles and grams measure different things, so I can’t turn one into the other.",
        "90 minutes in hours" to "90 minutes is 1.5 hours, or 1 hour 30 minutes.",
        "how many days in a year" to "1 year is 365 days. That’s a year of 365 days.",
    )

    @Test fun nothingElseIsTakenForASum() = check(
        *listOf(
            "what is 5", "what is 9/11", "what happened in 1939-1945", "what's 2020-2021", "plot x^2 + 3", "tell me about the big five", "set a timer for 5 minutes", "what is x squared",
            "remind me in 20 minutes to call Tom", "who won the 4 x 100 relay", "what is a third world country", "24/7", "how many days until Christmas", "one", "how much is a pint of milk",
            "what is the capital of France", "call 07700 900123", "is 2 enough", "how many miles is it to London", "what's half life 2", "give me 3 ideas", "add milk to my list", "how many pounds in a euro",
        ).map { it to null }.toTypedArray(),
    )
}
