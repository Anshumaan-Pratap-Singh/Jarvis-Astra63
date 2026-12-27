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
        "Hey Saraswati, what is seventeen times twenty-three" to "17 × 23 = 391.",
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
        "how much is half of 37" to "Half of 37 is 18.5.",
        "what's 2.5 million divided by 40" to "2500000 ÷ 40 = 62,500.",
        "100 minus 37" to "100 − 37 = 63.",
    )

    @Test fun everyWayOfAskingAloud() = check(
        *listOf(
            "Do 5 plus 4.", "Do five plus four", "Can you do 5 plus 4?", "Could you do 5 plus 4 for me?", "Please do 5 plus 4", "Quick, 5 plus 4", "And 5 plus 4?", "What about 5 plus 4?", "How about 5 plus 4",
            "What is 5 plus 4 equal to?", "What does 5 plus 4 equal?", "What does 5 plus 4 make?", "5 plus 4 equals what?", "5 plus 4 equals", "5 plus 4 is what?", "So 5 plus 4 is?", "What would 5 plus 4 be?",
            "Can you tell me what 5 plus 4 is?", "Tell me what 5 plus 4 is", "I asked you to do 5 plus 4", "Can you calculate 5 plus 4 for me please", "What do you get if you add 5 and 4?", "Add 5 and 4", "Add 4 to 5", "5 add 4",
            "What's 5 and 4?", "What's the sum of 5 and 4?", "sum 5 and 4", "Add 5 and 4 together",
        ).map { it to "5 + 4 = 9." }.toTypedArray(),
        *listOf("Take 5 from 9", "Subtract 5 from 9", "What's 9 take away 5", "9 subtract 5", "Take away 5 from 9").map { it to "9 − 5 = 4." }.toTypedArray(),
        *listOf("Multiply 6 by 7", "What do I get when I multiply 6 by 7?", "What's the product of 6 and 7?", "What's 6 by 7?", "times 6 by 7").map { it to "6 × 7 = 42." }.toTypedArray(),
        "Divide 100 by 8" to "100 ÷ 8 = 12.5.",
        "What is 100 divided by 7?" to "100 ÷ 7 is about 14.28571.",
        "Double 48" to "2 × 48 = 96.",
        "What's twice 48" to "2 × 48 = 96.",
        "Add 5, 6 and 7" to "5 + 6 + 7 = 18.",
        "What's the difference between 4 and 9?" to "The difference between 4 and 9 is 5.",
        "What's half of 90?" to "Half of 90 is 45.",
        "What's a third of 90" to "A third of 90 is 30.",
        "What's three quarters of 80?" to "Three quarters of 80 is 60.",
        "What is two thirds of 100" to "Two thirds of 100 is about 66.66667.",
        "What's the average of 4, 8 and 12?" to "The average of 4, 8 and 12 is 8.",
        "Cube root of 27" to "∛27 = 3.",
        "What's a million divided by 12" to "1000000 ÷ 12 is about 83,333.33.",
        "How many times does 7 go into 100?" to "7 goes into 100 14 times, with 2 left over.",
        "What's 7 into 91" to "91 ÷ 7 = 13.",
        "What are six sevens?" to "6 × 7 = 42.",
        "What's six and a half times two?" to "6.5 × 2 = 13.",
        "What's 2 and 3 quarters times 4" to "2.75 × 4 = 11.",
        "What's the average of four, eight and twelve?" to "The average of 4, 8 and 12 is 8.",
        "What's 5 more than 9" to "9 + 5 = 14.",
        "What's 5 less than 9" to "9 − 5 = 4.",
        "What's a half plus a quarter?" to "1/2 + 1/4 = 0.75.",
    )

    @Test fun moneyAndOtherThings() = check(
        "What is 20% off 80 pounds?" to "80 pounds with 20% off is 64 pounds. You save 16 pounds.",
        "What's 20% off £45.50" to "£45.50 with 20% off is £36.40. You save £9.10.",
        "What's 17% of £340" to "17% of £340 is £57.80.",
        "What's a 15% tip on 60 pounds?" to "A 15% tip on 60 pounds is 9 pounds, which makes 69 pounds.",
        "15% tip on £60" to "A 15% tip on £60 is £9, which makes £69.",
        "Split 87 pounds between 4 people" to "87 pounds split 4 ways is 21.75 pounds each.",
        "Split £10 three ways" to "£10 split 3 ways is about £3.33 each.",
        "£1,250 split between 5 people" to "£1250 split 5 ways is £250 each.",
        "What's £5.20 plus £4" to "£5.20 + £4 = £9.20.",
        "What is 5 pounds plus 4 pounds" to "5 + 4 = 9 pounds.",
        "What's 3 times £4.50" to "3 × £4.50 = £13.50.",
        "£4.50 times 3" to "£4.50 × 3 = £13.50.",
        "What's £10 divided by 4" to "£10 ÷ 4 = £2.50.",
        "How much is 3 pounds 50 times 4" to "3.5 × 4 = 14 pounds.",
        "Add 20% VAT to £200" to "£200 plus 20% is £240.",
        "What is 45 minutes plus 50 minutes" to "45 + 50 = 95 minutes.",
        "What's half of 3 hours" to "Half of 3 hours is 1.5 hours.",
        "What's 5 pounds plus 4 dollars" to null,
        "What's £5 times £4" to null,
        "How much is 80 kilos plus 5 pounds" to null,
    )

    @Test fun goesOnWithTheLastResult() {
        fun after(before: String, request: String) = exactAnswer(request, before)
        assertEquals("9 × 2 = 18.", after("5 + 4 = 9.", "Now times that by 2"))
        assertEquals("9 + 10 = 19.", after("5 + 4 = 9.", "plus 10"))
        assertEquals("9 + 10 = 19.", after("5 + 4 = 9.", "And add 10"))
        assertEquals("−4 × 3 = −12.", after("5 − 9 = −4.", "multiply it by 3"))
        assertEquals("1250 ÷ 2 = 625.", after("What you asked for is 1,250.", "divide that by two"))
        assertEquals("9² = 81.", after("5 + 4 = 9.", "What's that squared?"))
        assertEquals("Half of £69 is £34.50.", after("A 15% tip on £60 is £9, which makes £69.", "What's half of that?"))
        assertEquals("10% of 57.8 is 5.78.", after("17% of 340 is 57.8.", "What's 10 percent of that"))
        assertEquals("√9 = 3.", after("5 + 4 = 9.", "And the square root of it?"))
        assertEquals("14.2857 − 14 = 0.28571.", after("100 ÷ 7 is about 14.28571.", "take away 14"))
        for (request in listOf("is that right", "why is that", "what's that in French", "add it to my list", "what is it", "who told you that", "plus I need milk", "take that away"))
            assertEquals(request, null, after("5 + 4 = 9.", request))
        assertEquals("another kind of reply", null, after("Paris has 2 airports and 6 stations.", "times that by 2"))
        assertEquals("nothing before", null, exactAnswer("times that by 2"))
    }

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
            "add 5 to my shopping list", "take 5", "split the bill", "what's 5 and 10 year rates", "do 5 press-ups", "how about 2", "and 3?", "what about 2 for tea", "is 5 a lot", "set the volume to 5", "add 2 eggs and 3 tomatoes",
            "do 3 2 1", "give me 5 and 10", "a table for 2 by 7", "what is 1 and 2 Samuel", "what's 7 11", "what is a half marathon", "half 7", "what's half 7", "2 tens please waiter and a coffee", "is 5 more than 9", "3 pounds 50", "what about 9 to 5", "what do you get if you cross 2 sheep", "take 2 from the top",
        ).map { it to null }.toTypedArray(),
    )
}
