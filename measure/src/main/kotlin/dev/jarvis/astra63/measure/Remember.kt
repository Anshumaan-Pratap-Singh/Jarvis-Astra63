package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.memory.mayBePersonal
import dev.jarvis.astra63.core.memory.personalThingsIn

/**
 * Something the owner might say, and what Jarvis should remember from it.
 *
 * @property expected A word of each thing worth remembering. Nothing is worth remembering when it is empty.
 */
private class Said(val text: String, val expected: List<String>)

private fun said(lines: String) = lines.trim().lines().map { line ->
    val (text, expected) = line.split(" => ")
    Said(text, expected.split(", ").filter { it != "nothing" })
}

/** For trying out the question to the model. All of this is made up. */
private val tried = said("""
Honestly I get really nervous before exams => nervous
I've got a twin brother and he lives in Canada => twin
my back's been hurting for months and the doctor thinks it's my posture => back
I just started a new job at a bakery and I'm loving it => bakery
We're getting a puppy in the spring, any tips? => puppy
I can't stand coriander => coriander
My dream is to open my own restaurant one day => restaurant
I'm coeliac, so what can I cook tonight? => coeliac
my nan passed away last month and I really miss her => nan
I failed my driving test again => driving
I always work better at night => night
me and my flatmate keep arguing about the washing up => flatmate
I'm learning the guitar but my fingers hurt => guitar
I believe in God but I don't go to church => God
My laptop is really slow, how do I fix it? => laptop
I want to know how volcanoes work => nothing
I'm bored => nothing
can you show me my heart rate on a graph => nothing
I think that answer was wrong => nothing
We were talking about Rome earlier, tell me more => nothing
I need you to draw a cat for me => nothing
My phone is at 5 percent => nothing
I'm so scared of flying that I took a train to Italy => flying
my little sister starts university this autumn => sister
I've been trying to quit smoking since January => smoking
To be fair I never eat breakfast => breakfast
Our landlord wants to sell the flat, so we have to move out => landlord
I play five a side on Thursdays with people from work => Thursdays
My best friend is getting married in June and I'm the best man => married
I'm really proud because I finally finished my dissertation => dissertation
I have trouble sleeping, what helps? => sleeping
My dad had a heart attack two years ago => heart
I hate being late => late
I'd love to live by the sea one day => sea
my cat only eats tuna => cat
I grew up in a tiny village in Wales => Wales
I get migraines when I look at screens for too long => migraines
I'm hungry => nothing
I don't understand, explain it again => nothing
I was asking about the second one => nothing
Can you help me with my homework? => nothing
I want a picture of a lighthouse => nothing
I'm going to the shop in a minute => nothing
My question is about black holes => nothing
I burnt my hand on the oven yesterday and now I can't write properly => hand
my grandad fought in the Falklands => Falklands
I've always wanted to see the northern lights => northern
We adopted a rescue greyhound called Biscuit => greyhound
I'm rubbish at remembering people's names => names
Between you and me I don't trust my manager => manager
My wife's expecting our first baby in August! => baby
I'm vegan, what's a good breakfast? => vegan
I had to drop out of college when my mum got ill => college
I run a small shop that sells second hand books => shop
Loud noises really stress me out => noises
I'm saving for a trip to Japan, is it expensive? => Japan
my neighbours play music all night and it's driving me mad => neighbours
I support Everton, sadly => Everton
I wear hearing aids so speak clearly please => hearing
I take the 7.15 train to work every morning => train
I've never learned to swim => swim
I can't believe how expensive petrol is => nothing
I meant the other one => nothing
I like how you explained that => nothing
I've got five minutes, tell me something interesting => nothing
I'm trying to open the settings => nothing
Can I ask you something? => nothing
I need a poem about autumn => nothing
I got engaged last night => engaged
My dog died this morning => dog
I passed my driving test today! => driving
I had toast this morning => nothing
I went to the supermarket yesterday => nothing
Hide from my screen => nothing
I changed those dots into purple ones => nothing
Turn my background blue => nothing
""")

/** Never tune the question, its examples or the checks to these. They say how well Jarvis really remembers. Move them up once they have been used for that. */
private val kept = said("""
My boyfriend proposed last night and I said yes! => proposed
Shellfish makes me swell up like a balloon => shellfish
I never know what to say at parties => parties
my car got nicked on Saturday => car
I'm the oldest of five kids => oldest
Me and my dad go fishing every Sunday => fishing
Nobody at work ever listens to me => work
I've been sober for two years now => sober
My daughter's allergic to penicillin, what else should she avoid? => penicillin
I want to be a paramedic but I'm scared of blood => paramedic
When I'm anxious I bite my nails => nails
My landlady is lovely, she bakes us cakes => landlady
I can only see out of one eye => eye
Our wedding anniversary is the ninth of May => anniversary
I moved here from Poland when I was twelve => Poland
i did judo as a kid and loved it => judo
I'd rather have a phone call than a text => call
I had a sandwich for lunch today => nothing
I'm just testing you => nothing
I heard it's going to rain => nothing
My screen is too bright => nothing
Wait, let me think => nothing
I don't like that voice, change it => nothing
I'm looking for a word that means happy => nothing
""")

/** Asks the model what it would remember from each message, exactly as the app does, and says how often it was right. */
internal suspend fun remembering(brain: ComputerBrain, name: String): String = buildString {
    appendLine("# What $name remembers")
    for ((title, messages) in listOf("Tried out" to tried, "Never tuned to" to kept)) {
        val rows = messages.map { message ->
            brain.turns.clear()
            val asked = mayBePersonal(message.text)
            val things = if (asked) brain.personalThingsIn(message.text) else emptyList()
            val missed = message.expected.filter { word -> things.none { word.lowercase() in it.lowercase() } }
            val result = when {
                message.expected.isEmpty() -> if (things.isEmpty()) "right" else "remembered too much"
                missed.isEmpty() -> "right"
                else -> "missed ${missed.joinToString()}"
            }
            val turn = brain.turns.lastOrNull()
            println("$result: ${message.text} | wrote: ${turn?.reply?.trim()?.lines()?.joinToString(" / ") ?: "(not asked)"} | kept: ${things.joinToString(" / ")} | ${turn?.ms ?: 0} ms")
            message to result
        }
        val worth = rows.filter { it.first.expected.isNotEmpty() }
        val not = rows.filter { it.first.expected.isEmpty() }
        appendLine("- $title: remembered ${worth.count { it.second == "right" }} of ${worth.size} things, and left out ${not.count { it.second == "right" }} of ${not.size} that don't matter")
        for ((message, result) in rows) if (result != "right") appendLine("  - $result: ${message.text}")
    }
}
