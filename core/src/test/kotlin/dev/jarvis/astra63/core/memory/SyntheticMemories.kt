package dev.jarvis.astra63.core.memory

import kotlin.random.Random

/**
 * Invented background memories for the search tests. They reuse the people, places and subjects from the
 * questions without answering them, so the right memory has to win on what it says.
 */
internal class SyntheticMemories(seed: Int) {
    private val random = Random(seed)
    private fun <T> List<T>.any() = this[random.nextInt(size)]

    private val firstNames = """
        Aaron Abigail Adam Adele Agnes Aidan Alan Albert Alexa Alfie Alice Alison Amara Amelia Amir Amy Andrew Angela Anna
        Anthony Arjun Arthur Ayesha Barbara Ben Beth Bilal Brian Bronwen Carl Carol Charlotte Chloe Chris Claire Colin
        Craig Daisy Daniel Darren David Dawn Deborah Declan Diana Dominic Donna Duncan Edith Edward Eileen Eleanor Ellie
        Emily Emma Eric Erin Esther Ethan Eva Evie Faisal Fiona Florence Frances Frank Freya Gemma Geoff George Georgia
        Gita Glen Grace Greg Gwen Hamza Hannah Harry Hazel Heather Helen Henry Holly Hugh Ian Imogen Irene Isaac Ivy Jack
        Jacob James Jamie Janet Jasmine Jason Jean Jenny Jess Jim Joanna Joe John Joseph Joyce Judith Julia Kabir Karen
        Kate Keith Ken Kieran Kim Kirsty Lara Laura Lauren Lee Leo Lewis Liam Linda Lisa Lola Louise Lucas Lucy Luke Lydia
        Maisie Malcolm Marcus Margaret Maria Mark Martha Martin Mary Matthew Maya Megan Michael Miriam Mohammed Molly
        Nadia Naomi Natalie Neil Nicola Nigel Nina Noah Nora Olivia Omar Oliver Owen Pamela Patrick Paul Peggy Penny Peter
        Phil Phoebe Rachel Rahul Rebecca Rhys Richard Rita Robert Robin Roger Rosie Ross Ruth Ryan Sabrina Sally Sam Sana
        Sandra Sarah Scott Sean Shane Sharon Sheila Simon Sofia Sophie Stella Stephen Steve Stuart Sunil Susan Tara Teresa
        Theo Tim Tina Toby Tom Tony Tracy Umar Vera Victor Victoria Vikram Violet Wendy Will William Yasmin Zach Zara Zoe
    """.trim().split(Regex("\\s+"))
    private val surnames = """
        Abbott Ahmed Allen Bailey Baker Barker Barnes Begum Bell Bennett Booth Bradley Brooks Burton Butler Carter Chapman
        Clarke Collins Cooper Cox Davies Dixon Edwards Ellis Evans Fisher Foster Fox Gibson Gill Graham Grant Gray Green
        Griffiths Hall Harris Harrison Harvey Hill Holmes Howard Hughes Hunt Hussain Jackson James Jenkins Johnson Jones
        Kaur Kelly Khan King Knight Lewis Lloyd Marshall Martin Mason Matthews Mills Mitchell Moore Morgan Morris Murphy
        Murray Owen Palmer Parker Patel Pearson Phillips Powell Price Reid Reynolds Richards Roberts Robinson Rogers Rose
        Russell Scott Shah Shaw Simpson Singh Smith Stevens Stewart Sutton Taylor Thomas Thompson Turner Walker Walsh Ward
        Watson Webb White Wilkinson Williams Wilson Wood Wright Young
    """.trim().split(Regex("\\s+"))
    private val questionPeople = """
        Priya Callum Tobias Rory Elena Marguerite Jonah Beatrix Rosalind Isla Desmond Naledi Kelvin Ingrid Saoirse Matilda
        Siobhan Xanthe Llewellyn Caspian Yusuf Mum Dad Gran Harriet Leon Farah Oscar Magnus Tilly Gareth Pauline Niamh
        Krystof Catherine
    """.trim().split(Regex("\\s+"))
    private val towns = """
        Bath Bristol Leeds York Whitby Porto Galway Neath Dundee Durham Valencia Whitstable Norwich Exeter Chester Derby
        Lincoln Oxford Cardiff Swansea Truro Hull Preston Bolton Stirling Perth Inverness Belfast Derry Ripon Wells Ely
        Winchester Salisbury Gloucester Worcester Hereford Shrewsbury Stafford Leicester Nottingham Sheffield Bradford
        Sunderland Newcastle Carlisle Lancaster Blackpool Southport Scarborough Margate Brighton Hastings Poole Plymouth
    """.trim().split(Regex("\\s+"))
    private val venues = """
        Nando's Costa Greggs Wagamama the_Red_Lion the_White_Hart the_garden_centre the_library the_leisure_centre
        the_climbing_wall the_farm_shop the_museum the_bowling_alley the_park the_beach the_town_hall the_market
        the_art_gallery the_ice_rink the_theatre the_cinema the_golf_club the_community_centre
    """.trim().split(Regex("\\s+")).map { it.replace('_', ' ') }
    private val jobs = """
        teacher nurse electrician accountant solicitor chef architect librarian gardener journalist pharmacist surveyor
        plasterer translator optician carpenter midwife firefighter farmer tailor plumber lecturer photographer hairdresser
    """.trim().split(Regex("\\s+"))
    private val pastimes = """
        gardening knitting chess baking climbing photography fishing hiking pottery astronomy judo tennis badminton rowing
        sewing karate surfing birdwatching yoga archery calligraphy woodwork golf sailing fencing origami cycling
    """.trim().split(Regex("\\s+"))
    private val foods = """
        lasagne ramen paella mushrooms aubergine beetroot liquorice haggis kimchi marmite custard rhubarb gnocchi falafel
        halloumi risotto tiramisu porridge pickles sauerkraut trifle houmous couscous plantain chorizo mackerel lentils
    """.trim().split(Regex("\\s+"))
    private val items = """
        ladder toolbox sleeping_bag tennis_racket sewing_kit slow_cooker pressure_washer wheelbarrow telescope projector
        sledge picnic_blanket suitcase hedge_trimmer extension_lead karaoke_machine cool_box fishing_rod steamer easel
        paddling_pool cake_tin board_games fan_heater jump_leads spirit_level wetsuit rucksack tape_measure paint_rollers
    """.trim().split(Regex("\\s+")).map { it.replace('_', ' ') }
    private val spots = """
        in_the_garage in_the_shed under_the_bed in_the_attic behind_the_sofa in_the_hall_cupboard on_top_of_the_wardrobe
        in_the_boot in_the_spare_room under_the_sink in_the_conservatory at_the_allotment in_the_porch by_the_bookcase
    """.trim().split(Regex("\\s+")).map { it.replace('_', ' ') }
    private val months = "January February March April May June July August September October November December".split(' ')
    private val weekdays = "Monday Tuesday Wednesday Thursday Friday Saturday Sunday".split(' ')
    private val chores = """
        cleaned_the_oven mowed_the_lawn defrosted_the_freezer bled_the_radiators descaled_the_kettle washed_the_curtains
        cleared_the_gutters oiled_the_hinges changed_the_bedding sorted_the_recycling swept_the_patio pruned_the_roses
    """.trim().split(Regex("\\s+")).map { it.replace('_', ' ') }
    private val topics = """
        the_new_office_layout holiday_rota the_budget_forecast staff_training the_client_survey parking_permits
        the_website_launch the_fire_drill the_summer_party stock_levels the_audit the_newsletter the_charity_raffle
    """.trim().split(Regex("\\s+")).map { it.replace('_', ' ') }

    private fun date() = "${1 + random.nextInt(28)} ${months.any()} ${2019 + random.nextInt(8)}"
    private fun person() =
        if (random.nextInt(4) == 0) questionPeople.any() else "${firstNames.any()} ${surnames.any()}"

    private fun one(): String = when (random.nextInt(20)) {
        0 -> "${firstNames.any()} ${surnames.any()} lives in ${towns.any()}"
        1 -> "${firstNames.any()} ${surnames.any()} works as a ${jobs.any()}"
        2 -> "${firstNames.any()} ${surnames.any()} is really into ${pastimes.any()}"
        3 -> "${firstNames.any()} ${surnames.any()}'s birthday is on ${1 + random.nextInt(28)} ${months.any()}"
        4 -> "${firstNames.any()} ${surnames.any()} doesn't eat ${foods.any()}"
        5 -> "I had lunch with ${person()} at ${venues.any()} on ${date()}"
        6 -> "I went to ${towns.any()} with ${person()} on ${date()}"
        7 -> "I bumped into ${person()} at ${venues.any()} on ${date()}"
        8 -> "${person()} cooked ${foods.any()} for us on ${date()}"
        9 -> "I put the ${items.any()} ${spots.any()} on ${date()}"
        10 -> "${person()} borrowed our ${items.any()} on ${date()}"
        11 -> "We ${chores.any()} on ${date()}"
        12 -> "I had a meeting about ${topics.any()} with ${firstNames.any()} ${surnames.any()} on ${date()}"
        13 -> "${firstNames.any()} ${surnames.any()} used to be a ${jobs.any()} in ${towns.any()}"
        14 -> "I tried ${foods.any()} at ${venues.any()} on ${date()}"
        15 -> "${person()} and I went to ${venues.any()} one ${weekdays.any()} in ${months.any()} ${2019 + random.nextInt(8)}"
        16 -> "${firstNames.any()} ${surnames.any()} has a ${jobs.any()} friend called ${firstNames.any()}"
        17 -> "I spent ${5 + random.nextInt(195)} pounds on ${pastimes.any()} gear on ${date()}"
        18 -> "${person()} sent me a postcard from ${towns.any()} on ${date()}"
        else -> "I watched ${person()} play ${listOf("tennis", "darts", "hockey", "snooker", "chess").any()} on ${date()}"
    }

    /** [count] different memories. */
    fun make(count: Int): List<String> {
        val made = LinkedHashSet<String>()
        while (made.size < count) made += one()
        return made.toList()
    }
}
