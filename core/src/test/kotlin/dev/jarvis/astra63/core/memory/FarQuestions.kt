package dev.jarvis.astra63.core.memory

// The fifth exam, written before search learned other wordings and before anything was tuned on it. Its questions are about
// what a memory leads to, not only what it says. Everyone here is invented.

internal val farNeedles = listOf(
    // Health and food
    Needle("I'm lactose intolerant", "Is a milkshake a bad plan for me?"),
    Needle("I broke my collarbone falling off a skateboard", "What injuries have I had?"),
    Needle("I wear a hearing aid in my left ear", "Which side should people talk to me on?"),
    Needle("I've got hay fever from May to July", "Why do my eyes itch in summer?"),
    Needle("I drink four espressos a day", "Do I have too much caffeine?"),
    Needle("I had my wisdom teeth out in October", "What dental work have I had done?"),
    Needle("The physio told me to stretch my calves twice a day", "Which exercises was I prescribed?"),
    Needle("I'm fasting on Mondays", "Which day should nobody bring me lunch?"),
    Needle("Bananas give me a stomach ache", "What fruit disagrees with me?"),
    Needle("I only sleep five hours on weeknights", "Am I getting enough rest?"),
    // Work, study and money
    Needle("I'm a junior architect at Hollis and Crane", "What do I do for a living?"),
    Needle("My boss Ingrid is leaving in March", "What's changing at the office next spring?"),
    Needle("I failed my first driving theory test by two marks", "What exam did I nearly get through?"),
    Needle("My dissertation is about flood defences in Bangladesh", "What's the topic of my big university project?"),
    Needle("I've applied for a residency in Rotterdam", "What am I waiting to hear back about?"),
    Needle("I get paid on the twenty-eighth", "When does my money come in?"),
    Needle("I put two hundred pounds a month into an index fund", "How do I invest?"),
    Needle("My student loan is with Plan 5", "Which repayment scheme do I fall under?"),
    Needle("I'm behind on my council tax", "Which bill have I let slip?"),
    Needle("I spend too much on trainers", "Where does my spare cash disappear to?"),
    // People and animals
    Needle("My nephew Rafi is obsessed with diggers", "What would the little one like as a present?"),
    Needle("Grandma Edie turns ninety on 6 March 2027", "Which big birthday is coming up?"),
    Needle("My ex moved in with my old flatmate", "What's the awkward thing about my former partner?"),
    Needle("Our tortoise hibernates in the fridge", "Where does my pet spend the winter?"),
    Needle("My stepdad used to be a professional snooker player", "Who in my family was good at a sport?"),
    Needle("Yusuf is deaf and signs", "How do I chat with my friend who can't hear?"),
    Needle("My daughter starts nursery in September", "What's new for my child after the summer?"),
    Needle("Bea and I met on a delayed train to Crewe", "What's the story of how my partner and I got together?"),
    Needle("My landlady is called Mrs Pereira", "Who do I complain to about the damp?"),
    Needle("My twin brother lives in Osaka", "Do I have siblings abroad?"),
    // Home and things
    Needle("The spare fuses are in the biscuit tin", "The lights went out, where do I look?"),
    Needle("Our bins are collected on Thursday mornings", "Which night do I take the rubbish outside?"),
    Needle("The stopcock is behind the washing machine", "How do I turn off the water in my flat?"),
    Needle("I lent my tent to Marcus", "What camping gear do I need to get back?"),
    Needle("My bike lock combination is written in the red notebook", "How do I free my bicycle if I forget the numbers?"),
    Needle("The dishwasher leaks if you use the eco setting", "Why is there a puddle in my kitchen?"),
    Needle("I've got a Canon with a cracked screen", "What condition is my camera in?"),
    Needle("My flat is on the fourth floor with no lift", "Will it be hard to get a sofa into my place?"),
    Needle("The warranty on my television ends in August 2027", "Until when can I get my telly repaired for free?"),
    Needle("I keep my grandfather's watch in a sock", "Where's the family heirloom?"),
    // Likes, habits and beliefs
    Needle("I can't sit through musicals", "Would I enjoy a night at Les Misérables?"),
    Needle("I've read every Terry Pratchett book", "Which author am I a big fan of?"),
    Needle("I talk to my plants", "What odd habit do I have around the greenery?"),
    Needle("I'd never go on a cruise", "What kind of holiday is out of the question for me?"),
    Needle("I'm scared of dentists", "Which appointments do I keep putting off?"),
    Needle("I play five-a-side on Tuesdays", "When am I busy with football?"),
    Needle("I'm Buddhist", "What faith do I follow?"),
    Needle("I always sit in the aisle seat", "Where should I be put on the plane?"),
    Needle("Green looks awful on me", "Which colour should I not wear?"),
    Needle("I learned to juggle in lockdown", "What party trick can I do?"),
    // Plans, trips and ideas
    Needle("We're going to Iceland to see the northern lights in February", "Which trip needs thermal clothes?"),
    Needle("I'm giving a talk at the library on 14 January 2027", "When do I have to speak in public?"),
    Needle("I want to open a bakery one day", "What's my dream business?"),
    Needle("I've promised to help Lena move on Saturday", "What have I agreed to do at the weekend?"),
    Needle("I'm giving up my gym membership at the end of the month", "What subscription am I cancelling?"),
    Needle("Tides are strongest at a new moon and a full moon", "What did I write down about the sea and the sky?"),
    Needle("A game about a lighthouse keeper who can't sleep", "What was my idea for something to play?"),
    Needle("Inflation hurts savers and helps borrowers", "Who did I note does well when prices rise?"),
    Needle("Sleep fixes what you learned during the day", "What did I learn about rest and memory?"),
    Needle("Roman concrete heals its own cracks", "What did I note about ancient building?"),
)

/** The first half was never told. The second half is about the world, and only sounds as if it were about the owner. */
internal val farNoMemory = listOf(
    "What's my bra size?", "Which school did my mother go to?", "What did I weigh last year?", "Who was my first boss?", "What's my car's registration?",
    "How many cousins do I have?", "Which hospital was I born in?", "What's the name of my dentist?", "How long have I had this phone?", "What did I get for my eighteenth?",
    "Who's my insurance with?", "What's my neighbour's surname?", "Which tattoo did I get first?", "What's my favourite cheese?", "How many books did I read this year?",
    "Who taught me to ride a bike?", "Which seat did I have at the concert?", "What's my best score at bowling?", "How much was my haircut?", "What did I dream last night?",
    "How do I get candle wax out of a tablecloth?", "Why does my back hurt after sitting?", "What should I wear to a job interview?", "How do I ask for a pay rise?", "Can I use baking soda instead of yeast?",
    "How long should I boil an egg?", "How do I stop my glasses steaming up?", "What should I say in a thank you letter?", "How do I fold a fitted sheet?", "Do I need planning permission for a shed?",
    "Why do I sneeze in bright light?", "How do I clean my keyboard?", "What happens if I swallow chewing gum?", "How much water should I drink?", "How do I get better at chess?",
    "Should I learn Python or Java first?", "How do I calm a crying baby?", "What can I do with stale bread?", "How do I remove a splinter?", "Why do my ears pop on a plane?",
)
