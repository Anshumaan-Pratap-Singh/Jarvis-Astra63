package dev.jarvis.astra63.core.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One line per phrase: what was heard, then what Jarvis must understand. */
class CommandParserTest {
    private val london = ZoneId.of("Europe/London")

    /** A Tuesday afternoon. */
    private val afternoon = at("2026-12-22T14:00")

    private fun at(time: String) = LocalDateTime.parse(time).atZone(london)

    private fun check(now: ZonedDateTime, table: String) {
        val rows = table.trimIndent().lines().filter { it.isNotBlank() }.map { it.split("=>").map(String::trim) }
        val wrong = rows.mapNotNull { (phrase, expected) ->
            val actual = understand(phrase, now).brief()
            if (actual == expected) null else "\"$phrase\"\n    expected $expected\n    but was  $actual"
        }
        assertTrue("${wrong.size} of ${rows.size} wrong:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun timers() = check(afternoon, """
        Set a timer for ten minutes. => timer 10m
        set a timer for 10 minutes => timer 10m
        SET A TIMER FOR TEN MINUTES => timer 10m
        Hey Saraswati, could you set a timer for 5 minutes please? => timer 5m
        set a 10-minute timer => timer 10m
        start a ninety second timer => timer 1m30s
        timer for twenty five minutes => timer 25m
        10 minute timer => timer 10m
        ten minute timer please => timer 10m
        set a timer for a quarter of an hour => timer 15m
        set a timer for quarter of an hour => timer 15m
        set a timer for three quarters of an hour => timer 45m
        set a timer for half an hour => timer 30m
        set a half hour timer => timer 30m
        set a timer for an hour and a half => timer 1h30m
        set a timer for one and a half hours => timer 1h30m
        set a timer for 1.5 hours => timer 1h30m
        set a timer for an hour and twenty minutes => timer 1h20m
        set a timer for an hour and twenty => timer 1h20m
        set a timer for 1 hour 30 => timer 1h30m
        set a timer for two and a half minutes => timer 2m30s
        set a timer for 2 minutes 30 seconds => timer 2m30s
        set a timer for 2 minutes and 30 seconds => timer 2m30s
        set a timer for an hour and a quarter => timer 1h15m
        set a timer for a couple of minutes => timer 2m
        set a timer for a minute => timer 1m
        set a timer for a minute and a half => timer 1m30s
        set a timer for one hundred and twenty seconds => timer 2m
        put a timer on for 8 minutes => timer 8m
        can I have a timer for 20 minutes => timer 20m
        I need a timer for 45 seconds => timer 45s
        give me a 3 minute timer => timer 3m
        time ten minutes => timer 10m
        start a 5 minute countdown => timer 5m
        set another timer for 7 minutes => timer 7m
        set a pasta timer for 10 minutes => timer 10m [pasta]
        set a 10 minute pasta timer => timer 10m [pasta]
        set a timer for 12 minutes for the pasta => timer 12m [pasta]
        set a timer for the eggs for 6 minutes => timer 6m [eggs]
        set a timer called Revision for 25 minutes => timer 25m [Revision]
        set a timer for 25 minutes called Revision => timer 25m [Revision]
        i want to set a timer for 10 minutes => timer 10m
        set a timer for about ten minutes => timer 10m
        set a timer for 10 minutes to check the oven => timer 10m [check the oven]
        set a timer for 1 hour 5 minutes and 10 seconds => timer 1h5m10s
        time me for a minute => timer 1m
        set a timer for 7 pm => alarm 2026-12-22T19:00
    """)

    @Test fun timersHeardWrongly() = check(afternoon, """
        set a time for ten minutes => timer 10m
        set the time for 10 minutes => timer 10m
        said a timer for ten minutes => timer 10m
        sat a timer for ten minutes => timer 10m
        set a timer four ten minutes => timer 10m
        set a timer for for minutes => timer 4m
        set a timer for to minutes => timer 2m
        set a timer for too minutes => timer 2m
        set a timer for ate minutes => timer 8m
        set a timer for free minutes => timer 3m
        set a tire for 10 minutes => timer 10m
        set a timber for five minutes => timer 5m
        set a tima for 5 minutes => timer 5m
        set a timer for ten minuets => timer 10m
        travis set a timer for 10 minutes => timer 10m
    """)

    @Test fun alarms() = check(afternoon, """
        set an alarm for 7 am => alarm 2026-12-23T07:00
        set an alarm for 7am tomorrow => alarm 2026-12-23T07:00
        set an alarm for 7:30 a.m. => alarm 2026-12-23T07:30
        SET AN ALARM FOR SEVEN THIRTY A M => alarm 2026-12-23T07:30
        set an alarm for half seven tomorrow morning => alarm 2026-12-23T07:30
        set an alarm for half past seven in the morning => alarm 2026-12-23T07:30
        set an alarm for twenty to six this evening => alarm 2026-12-22T17:40
        set an alarm for quarter to eight tomorrow morning => alarm 2026-12-23T07:45
        set an alarm for a quarter past eight tonight => alarm 2026-12-22T20:15
        set an alarm for twenty five to nine tomorrow morning => alarm 2026-12-23T08:35
        set an alarm for ten past six in the morning => alarm 2026-12-23T06:10
        set an alarm for 19:00 => alarm 2026-12-22T19:00
        set an alarm for 07:30 => alarm 2026-12-23T07:30
        set an alarm for 0730 => alarm 2026-12-23T07:30
        set an alarm for 7.30 pm => alarm 2026-12-22T19:30
        set an alarm for nineteen thirty => alarm 2026-12-22T19:30
        set an alarm for seven oh five a.m. => alarm 2026-12-23T07:05
        set an alarm for seven o'clock tomorrow => alarm 2026-12-23T07:00
        set an alarm for midnight => alarm 2026-12-23T00:00
        set an alarm for midday tomorrow => alarm 2026-12-23T12:00
        set an alarm for noon on Friday => alarm 2026-12-25T12:00
        set an alarm for 6 am on Thursday => alarm 2026-12-24T06:00
        set an alarm for 8 on the 28th of December => alarm 2026-12-28T08:00
        set my alarm to 6:45 am => alarm 2026-12-23T06:45
        set a 7 am alarm => alarm 2026-12-23T07:00
        alarm for 7 am tomorrow please => alarm 2026-12-23T07:00
        alarm 6 30 am => alarm 2026-12-23T06:30
        set an alarm for Christmas Day at 8 => alarm 2026-12-25T08:00
        set an alarm for quarter past midnight => alarm 2026-12-23T00:15
        set an alarm for eight hours from now => alarm +8h
        set an alarm for next Monday at 7 => alarm 2026-12-28T07:00
        wake me at six hundred hours => alarm 2026-12-23T06:00
        wake me up on Saturday at nine => alarm 2026-12-26T09:00
        wake me at seven forty five => alarm 2026-12-23T07:45
        set an alarm for three => alarm 2026-12-22T15:00
        set an alarm in 20 minutes => alarm +20m
        set an alarm for 20 minutes from now => alarm +20m
        set an alarm called gym for 6 am => alarm 2026-12-23T06:00 [gym]
        set an alarm for 6 am called Gym => alarm 2026-12-23T06:00 [Gym]
        set an alarm to wake me up at 7 => alarm 2026-12-23T07:00
        wake me up at 7 => alarm 2026-12-23T07:00
        wake me at half six => alarm 2026-12-23T06:30
        wake me up tomorrow at quarter past seven => alarm 2026-12-23T07:15
        wake me up in half an hour => alarm +30m
        wake me in an hour and a half => alarm +1h30m
        get me up at 6 am => alarm 2026-12-23T06:00
        wake me up at four => alarm 2026-12-22T16:00
    """)

    @Test fun alarmsHeardWrongly() = check(afternoon, """
        set an alarm four seven am => alarm 2026-12-23T07:00
        set a lamb for 7 am => alarm 2026-12-23T07:00
        set an arm for 7 a m => alarm 2026-12-23T07:00
        set along for seven thirty a.m. => alarm 2026-12-23T07:30
        wake me up at ate => alarm 2026-12-23T08:00
        wake me up at half passed six => alarm 2026-12-23T06:30
        wait me up at seven a.m. => alarm 2026-12-23T07:00
        make me up at 7 am => alarm 2026-12-23T07:00
        set an alarm for quarter two eight tomorrow morning => alarm 2026-12-23T07:45
        set an alarm for 7 am to morrow => alarm 2026-12-23T07:00
    """)

    @Test fun reminders() = check(afternoon, """
        remind me to call Mum at 5 => reminder 2026-12-22T17:00 [call Mum]
        remind me at 5 to call Mum => reminder 2026-12-22T17:00 [call Mum]
        REMIND ME TO CALL MUM AT FIVE => reminder 2026-12-22T17:00 [call mum]
        remind me in 20 minutes to check the oven => reminder +20m [check the oven]
        remind me to check the oven in twenty minutes => reminder +20m [check the oven]
        remind me tomorrow at 9 am to post the letter => reminder 2026-12-23T09:00 [post the letter]
        remind me tomorrow to call Dave at 5 pm => reminder 2026-12-23T17:00 [call Dave]
        remind me at 5 to call Dave tomorrow => reminder 2026-12-23T17:00 [call Dave]
        remind me to take the bins out tonight => reminder 2026-12-22T20:00 [take the bins out]
        remind me tomorrow morning to buy milk => reminder 2026-12-23T09:00 [buy milk]
        remind me to buy two tickets at half seven => reminder 2026-12-22T19:30 [buy two tickets]
        remind me at 6 to book a table for 7 => reminder 2026-12-22T18:00 [book a table for 7]
        remind me at 5 to meet Sam at 7 => reminder 2026-12-22T17:00 [meet Sam at 7]
        remind me on Friday at 10 to renew my railcard => reminder 2026-12-25T10:00 [renew my railcard]
        remind me on the 5th of January at 9 am to pay the rent => reminder 2027-01-05T09:00 [pay the rent]
        remind me in two days to water the plants => reminder 2026-12-24T14:00 [water the plants]
        remind me in an hour => reminder +1h
        remind me about the meeting at 4 => reminder 2026-12-22T16:00 [the meeting]
        remind me that the train leaves at 6 => reminder 2026-12-22T18:00 [the train leaves at 6]
        remind me to call mum at 5 about the party => reminder 2026-12-22T17:00 [call mum about the party]
        set a reminder for 6 pm to feed the cat => reminder 2026-12-22T18:00 [feed the cat]
        set a reminder to feed the cat at 6 pm => reminder 2026-12-22T18:00 [feed the cat]
        reminder tomorrow at noon to ring the dentist => reminder 2026-12-23T12:00 [ring the dentist]
        set a reminder called Rent for 9 am tomorrow => reminder 2026-12-23T09:00 [Rent]
        remind me again in ten minutes => reminder +10m
        remind me to read chapter 4 tomorrow night => reminder 2026-12-23T20:00 [read chapter 4]
        remind me to phone Gran on Boxing Day at 11 => reminder 2026-12-26T11:00 [phone Gran]
        remind me in 2 weeks at 9 am to call the bank => reminder 2027-01-05T09:00 [call the bank]
        remind me to do my Analysis 1 problem sheet on Sunday at 2pm => reminder 2026-12-27T14:00 [do my Analysis 1 problem sheet]
        remind me to set the alarm at 9 pm => reminder 2026-12-22T21:00 [set the alarm]
        remained me to call mum at five => reminder 2026-12-22T17:00 [call mum]
        rewind me to call mum at five => reminder 2026-12-22T17:00 [call mum]
        remind me two call mum at five => reminder 2026-12-22T17:00 [call mum]
    """)

    @Test fun cancelling() = check(afternoon, """
        cancel the timer => cancel Timer
        cancel my alarm => cancel Alarm
        stop the timer => cancel Timer quiet
        turn off my alarm => cancel Alarm quiet
        turn the alarm off => cancel Alarm quiet
        cancel all timers => cancel Timer all
        cancel all my alarms => cancel Alarm all
        delete all of my reminders => cancel Reminder all
        cancel the pasta timer => cancel Timer [pasta]
        cancel the timer for the pasta => cancel Timer [pasta]
        cancel the ten minute timer => cancel Timer 10m
        cancel my 7 am alarm => cancel Alarm 07:00
        cancel the alarm for 7 am => cancel Alarm 07:00
        cancel the half seven alarm => cancel Alarm 7:30?
        cancel my reminder to call mum => cancel Reminder [call mum]
        delete the dentist reminder => cancel Reminder [dentist]
        cancel the next alarm => cancel Alarm first
        cancel tomorrow's alarm => cancel Alarm +1 day
        council the timer => cancel Timer
        cancel my timers and alarms => cancel everything all
    """)

    @Test fun askingAboutAlerts() = check(afternoon, """
        what alarms do I have => show Alarm
        what alarms do I have set for tomorrow => show Alarm
        list my timers => show Timer
        show me my reminders => show Reminder
        what are my reminders => show Reminder
        do I have any alarms set => show Alarm
        have I got any reminders for today => show Reminder
        is my alarm set => show Alarm
        when is my next alarm => show Alarm next
        what time is my alarm set for => show Alarm next
        when does my alarm go off => show Alarm next
        what timers and alarms do I have => show everything
        how many timers are running => show Timer
        how long left on the timer => left Timer
        how long is left on my timer => left Timer
        how much time is left on the pasta timer => left Timer [pasta]
        how long until my alarm => left Alarm
        how long left => left? any
        how much time is left => left? any
        how long has the timer got left => left Timer
        check the timer => left Timer
    """)

    @Test fun whileRinging() = check(afternoon, """
        stop => stop?
        snooze => snooze
        snooze for five minutes => snooze 5m
        snooze the alarm => snooze
        five more minutes => snooze? 5m
        sneeze => snooze?
    """)

    @Test fun phoneControls() = check(afternoon, """
        turn on the torch => torch on
        turn the torch on => torch on
        torch on => torch on
        torch off please => torch off
        switch off the flashlight => torch off
        turn of the torch => torch off
        turn the torch of => torch off
        turn on the touch => torch on
        turn the porch on => torch on
        turn it up => volume +15
        turn the volume up => volume +15
        turn up the volume a bit => volume +7
        turn the music down a lot => volume -30
        volume down => volume -15
        much louder => volume +30
        turn it all the way down => volume 0
        louder => volume +15
        make it quieter => volume -15
        turn the volume down by 20 percent => volume -20
        set the volume to 50% => volume 50
        set the volume to fifty percent => volume 50
        volume 5 => volume 50
        set the volume two 30 => volume 30
        volume to max => volume 100
        turn the volume all the way up => volume 100
        half volume => volume 50
        mute => mute on
        mute the music => mute on
        unmute => mute off
        turn the sound off => mute on
        set the volume to 10 => ask Do you mean 10 per cent, or full volume?
        pause => media Pause
        pause the music => media Pause
        paws the music => media Pause
        stop the music => media Pause
        play => media Play
        play some music => media Play
        resume the podcast => media Play
        next song => media Next
        skip this track => media Next
        necks song => media Next
        previous track => media Previous
        play the previous song => media Previous
        skip => media? Next
        turn on wifi => panel WiFi
        turn off the Wi-Fi => panel WiFi
        turn on why fi => panel WiFi
        switch the wife i off => panel WiFi
        open wifi settings => panel WiFi
        turn on bluetooth => panel Bluetooth
        turn blue tooth off => panel Bluetooth
        turn off mobile data => panel MobileData
        turn my data on => panel MobileData
        open settings => panel Settings
        open Spotify => open spotify
        Open the WhatsApp app. => open whatsapp
        launch Google Maps => open google maps
        could you open what's app please => open whatsapp
        open you tube => open you tube
        start Duolingo => open? duolingo
        go to Gmail => open? gmail
    """)

    @Test fun timeAndDate() = check(afternoon, """
        what time is it => time
        what's the time => time
        what's the time please => time
        tell me the time => time
        what's the thyme => time
        do you know what time it is => time
        what's the date => date
        what's today's date => date
        what day is it today => date
        what day is it => date
        what's the date tomorrow => date +1
    """)

    @Test fun politeRefusals() = check(afternoon, """
        call mum => refuse I can’t make or manage phone calls. You can ask me to open your phone app.
        ring Dad => refuse I can’t make or manage phone calls. You can ask me to open your phone app.
        call an ambulance => refuse I can’t make phone calls. In an emergency, dial 999 yourself now.
        text Dave that I'm running late => refuse I can’t read or send messages. You can ask me to open the app you use.
        send a message to Priya => refuse I can’t read or send messages. You can ask me to open the app you use.
        send twenty pounds to Dave => refuse I can’t make payments or place orders.
        order a pizza => refuse I can’t make payments or place orders.
        delete all my photos => refuse I can’t delete files or remove apps.
        uninstall TikTok => refuse I can’t delete files or remove apps.
        wake me up at 7 every weekday => refuse I can’t repeat alarms. Ask me for one at a time.
        remind me every Monday to put the bins out => refuse I can’t repeat reminders. Ask me for one at a time.
        change my alarm to 8 => refuse I can’t change an alarm that’s already set. Cancel it and ask me for a new one.
        pause the timer => refuse I can’t change a timer that’s already set. Cancel it and ask me for a new one.
        play Radiohead on Spotify => refuse I can’t choose music. I can open a music app, then press play, pause, next or previous.
        turn on aeroplane mode => refuse I can’t change that myself. Say “open settings” and I’ll take you there.
        turn off the bedroom lights => refuse I can’t control anything outside this phone. I can turn its torch on or off.
        add 5 minutes to the timer => refuse I can’t change a timer that’s already set. Cancel it and ask me for a new one.
        set a timer for 10 minutes and remind me to call mum at 5 => refuse I can only do one thing at a time. Tell me the first one.
        set a timer for 5 minutes and another one for 10 => refuse I can only do one thing at a time. Tell me the first one.
        turn on the torch and set a timer for 5 minutes => refuse I can only do one thing at a time. Tell me the first one.
        set a timer for 500 days => refuse That’s too far ahead. I can plan up to a year.
    """)

    @Test fun missingDetails() = check(afternoon, """
        set a timer => ask How long should the timer be?
        set a timer for the pasta => ask How long should the pasta timer be?
        set a timer for a few minutes => ask How long should the timer be?
        set a timer for 7 => ask Is that 7 minutes?
        set an alarm => ask What time should I set the alarm for?
        set an alarm for tomorrow => ask What time tomorrow?
        wake me up => ask What time should I wake you?
        remind me to call mum => ask When should I remind you?
        remind me to call mum when I get home => ask I can only remind you at a time, not when something happens. What time should I use?
        remind me later to call mum => ask When should I remind you?
        remind me next week to call the bank => ask When exactly should I remind you?
        remind me to email Bob about tomorrow => ask When should I remind you?
        remind me => ask What should I remind you about, and when?
        remind me on Friday to call the bank => ask What time on Friday?
        set an alarm for 7 am today => ask That time has already passed. What time should I use?
        set an alarm for 8 am on the 31st of February => ask I can’t find that date in the next year. Which day do you mean?
    """)

    /** The language model must get every one of these. */
    @Test fun notCommands() {
        val phrases = """
            how do alarms work?
            tell me about the torch relay
            how do I set an alarm on my phone
            can you set alarms
            can you set timers
            who invented the alarm clock
            what is a timer in programming
            why did my alarm not go off
            don't set an alarm for 7
            do not wake me at seven
            I set an alarm for 7 yesterday and missed it
            my timer is ten minutes slow
            the alarm went off at 7
            he told me to set a timer for 10 minutes
            should I set an alarm for 6 am
            the fire alarm at 7 was scary
            wake me up when September ends
            wake me up before you go go
            who sang wake me up
            remind me what we talked about yesterday
            remind me who wrote Dracula
            remind me how to tie a tie
            remind me why the sky is blue
            remind me of the plot of Frankenstein
            what's a good reminder app
            how long is a marathon
            how long does pasta take to cook
            what time does the sun set in Coventry
            what time is it in Tokyo
            what's the time complexity of quicksort
            what's the date of the battle of Hastings
            what day is Christmas this year
            what happened today in history
            time flies like an arrow
            time is money
            who carried the Olympic torch
            write a poem about a torch
            how loud is a jet engine
            what's the volume of a sphere
            volume of a cone with radius 3
            is wifi bad for you
            how does bluetooth work
            why is mobile data so expensive
            open the door
            open a can of worms
            open up about your feelings
            what does open source mean
            play a game with me
            play devil's advocate
            how do I play chess
            next question
            what should I do next
            go to sleep
            start a conversation with me
            call me Ishmael
            call it a day
            what is a phone call
            text me the answer
            the message of the poem
            pay attention
            how do I delete a file in Linux
            I'm at half seven's house
            let's talk about time
            what is ten minutes times six
            tell me a joke
            good morning
            thank you
            what about tomorrow
            seven
            ten minutes
            at 5
            set theory explained
            create an alarm app in Kotlin
            the pause was awkward
            mute swans are large birds
            stop motion animation
            turn over a new leaf
            show me how gravity works
            run me through the plan
            I need to call Mum
            I want a story about a timer
            can I call you Saraswati
            remind me of Christmas Day
            give it time for 5 minutes
            put an arm around her at 7
            write an email to my boss
            ring the bell
            buy a house or rent
            open source
            wake up at seven was hard
            make me up a story at seven
            cancel culture explained
            reminder of what we said
            my alarm didn't go off
            alarm fatigue
            how long until summer
            how long left in the match
            resume writing tips
            volume 2 of the encyclopedia
            stop the war in Ukraine
            turn on the charm
            turn left at 7
            what's the time difference between London and Paris
        """.trimIndent().lines()
        assertTrue(phrases.size >= 40)
        val wrong = phrases.mapNotNull { phrase ->
            // A phrase marked "?" is only a command if the phone has a matching app or alert.
            understand(phrase, afternoon).brief().takeUnless { it == "null" || it.startsWith("open?") }?.let { "\"$phrase\" became $it" }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun ambiguousTimes() {
        check(at("2026-12-22T22:30"), """
            wake me at seven => alarm 2026-12-23T07:00
            set an alarm for seven => alarm 2026-12-23T07:00
            set an alarm for eight => alarm 2026-12-23T08:00
            wake me at four => alarm 2026-12-23T04:00
            remind me at three to call the bank => reminder 2026-12-23T15:00 [call the bank]
            set an alarm for half ten => alarm 2026-12-23T10:30
        """)
        check(at("2026-12-22T13:00"), """
            set an alarm for seven => ask Do you mean 7 pm today or 7 am tomorrow?
            set an alarm for two => alarm 2026-12-22T14:00
            remind me at seven to call mum => reminder 2026-12-22T19:00 [call mum]
            remind me to go to bed at eleven => ask Do you mean 11 pm today or 11 am tomorrow?
            remind me tomorrow at seven to call mum => ask Do you mean 7 am tomorrow or 7 pm tomorrow?
            remind me tomorrow at three to call mum => reminder 2026-12-23T15:00 [call mum]
            remind me next Friday at 10 am to call mum => ask Do you mean 10 am on Friday or 10 am on Friday 1 January?
        """)
        check(at("2026-12-22T17:30"), """
            wake me at seven => ask Do you mean 7 pm today or 7 am tomorrow?
        """)
        check(at("2026-12-23T00:30"), """
            wake me at seven => alarm 2026-12-23T07:00
            wake me at 7 tomorrow => ask Do you mean 7 am today or 7 am tomorrow?
            set an alarm for 1 am tonight => alarm 2026-12-23T01:00
            set an alarm for tonight at one => alarm 2026-12-23T01:00
        """)
        check(at("2026-12-22T20:00"), """
            remind me at midnight tonight to say happy new year => reminder 2026-12-23T00:00 [say happy new year]
            set an alarm for one tonight => alarm 2026-12-23T01:00
            set an alarm for 12 tonight => alarm 2026-12-23T00:00
            set an alarm for two => alarm 2026-12-23T02:00
        """)
        check(at("2026-12-25T10:00"), """
            remind me on Friday at 9 am to call mum => reminder 2027-01-01T09:00 [call mum]
        """)
    }

    @Test fun clockChanges() {
        // The clocks go forward at 1 am on 28 March 2027 and back at 2 am on 31 October 2027.
        check(at("2027-03-27T20:00"), """
            set an alarm for 1:30 am => alarm 2027-03-28T02:30 (The clocks go forward then, so the time you asked for doesn’t exist.)
            set an alarm for 7 am => alarm 2027-03-28T07:00
        """)
        check(at("2027-10-30T20:00"), """
            set an alarm for 1:30 am => alarm 2027-10-31T01:30 (The clocks go back then, so I’ll use the first 1:30 am.)
        """)
        val spring = understand("set an alarm for 7 am", at("2027-03-27T20:00")) as Command.Set
        val moment = (spring.due as Due.At).time
        assertEquals(Duration.ofHours(10), Duration.between(at("2027-03-27T20:00"), moment))
    }

    @Test fun hugeNumbersAreHandled() {
        val digits = "9".repeat(30)
        for (text in listOf(
            "set a timer for $digits minutes", "set an alarm for $digits", "volume $digits", "turn it up by $digits", "snooze for $digits",
            "$digits more minutes", "remind me in $digits days to call mum", "remind me on the ${digits}th to call mum",
        )) assertTrue(text, understand(text, afternoon) !is Command.Set)
        val length = understand("set a timer", afternoon) as Question
        assertTrue(length.reply(Spoken.of("9".repeat(18)), afternoon) is Refusal)
    }

    /** Whatever words arrive, in any order, nothing breaks and nothing is set in the past or beyond a year or so. */
    @Test fun nonsenseNeverBreaksTheParser() {
        val words = ("set wake me up remind timer alarm reminder a an the for at to in on by of and half quarter past seven 7 30 7:30 19:45 0730 " +
            "ten minutes hour hours seconds days week tomorrow today tonight friday next this morning evening night am pm oclock midnight 25th december " +
            "february call mum pasta called cancel all my stop turn volume up down torch open percent not what is how long left 0 1 2 100 600").split(" ")
        val random = java.util.Random(63)
        for (now in listOf(afternoon, at("2027-03-28T00:30"), at("2027-10-31T00:59"), at("2028-02-29T23:59"))) repeat(3_000) {
            val text = List(1 + random.nextInt(11)) { words[random.nextInt(words.size)] }.joinToString(" ")
            val due = (understand(text, now) as? Command.Set)?.due
            if (due is Due.At) assertTrue("$text at $now became ${due.time}", due.time.isAfter(now) && due.time.isBefore(now.plusDays(380)))
            if (due is Due.After) assertTrue("$text became ${due.length}", due.length > Duration.ZERO && due.length <= Duration.ofDays(366))
        }
    }

    @Test fun answersToQuestions() {
        fun answer(first: String, reply: String, now: ZonedDateTime = at("2026-12-22T13:00")): String {
            val question = understand(first, now) as Question
            return question.reply(Spoken.of(reply).plain(), now).brief()
        }
        assertEquals("alarm 2026-12-23T07:00", answer("set an alarm for seven", "the morning"))
        assertEquals("alarm 2026-12-23T07:00", answer("set an alarm for seven", "tomorrow"))
        assertEquals("alarm 2026-12-23T07:00", answer("set an alarm for seven", "am"))
        assertEquals("alarm 2026-12-22T19:00", answer("set an alarm for seven", "7 p.m. please"))
        assertEquals("alarm 2026-12-22T19:00", answer("set an alarm for seven", "this evening"))
        assertEquals("alarm 2026-12-22T19:00", answer("set an alarm for seven", "the first one"))
        assertEquals("alarm 2026-12-23T07:00", answer("set an alarm for seven", "the second one"))
        assertEquals("alarm 2026-12-23T08:30", answer("set an alarm for seven", "half eight in the morning"))
        assertEquals("null", answer("set an alarm for seven", "who was Ada Lovelace?"))
        assertEquals("alarm 2026-12-23T06:00", answer("set an alarm", "six am"))
        assertEquals("alarm 2026-12-23T08:00", answer("set an alarm for tomorrow", "eight"))
        assertEquals("timer 10m", answer("set a timer", "ten minutes"))
        assertEquals("timer 10m", answer("set a timer", "ten"))
        assertEquals("timer 10m [pasta]", answer("set a timer for the pasta", "for ten minutes"))
        assertEquals("timer 7m", answer("set a timer for 7", "yes"))
        assertEquals("reminder 2026-12-22T17:00 [call Mum]", answer("remind me to call Mum", "at 5"))
        assertEquals("reminder 2026-12-22T17:00 [call Mum]", answer("remind me", "to call Mum at 5"))
        assertEquals("reminder 2026-12-22T18:00 [call mum]", answer("remind me to call mum when I get home", "six o'clock"))
        assertEquals("volume 10", answer("set the volume to 10", "10 percent"))
        assertEquals("alarm 2026-12-23T07:00", answer("wake me at 7 tomorrow", "today", at("2026-12-23T00:30")))
        assertEquals("alarm 2026-12-24T07:00", answer("wake me at 7 tomorrow", "tomorrow", at("2026-12-23T00:30")))
        assertEquals("reminder 2027-01-01T10:00 [call mum]", answer("remind me next Friday at 10 am to call mum", "the second one"))
    }

    private fun Meaning?.brief(): String = when (this) {
        null -> "null"
        is Question -> "ask $text"
        is Refusal -> "refuse $text"
        is Command.Set -> kind.name.lowercase() + " " + when (val due = due) {
            is Due.After -> (if (kind == AlertKind.Timer) "" else "+") + due.length.brief()
            is Due.At -> due.time.toLocalDateTime().toString() + due.note?.let { " ($it)" }.orEmpty()
        } + label?.let { " [$it]" }.orEmpty()
        is Command.Cancel -> "cancel ${kind ?: "everything"}" + (if (quiet) " quiet" else "") + (if (which.all) " all" else "") +
            (if (which.first) " first" else "") + (if (which.last) " last" else "") + which.label?.let { " [$it]" }.orEmpty() +
            which.time?.let { time ->
                " " + (time.after?.length?.brief() ?: time.clock?.let { "%s:%02d".format(if (it.definite) "%02d".format(it.hour) else it.hour, it.minute) + if (it.definite) "" else "?" }
                    ?: (time.day as? SpokenDay.Offset)?.let { "+${it.days} day" })
            }.orEmpty()
        is Command.CancelThese -> "cancel $ids"
        is Command.Show -> "show ${kind ?: "everything"}" + if (next) " next" else ""
        is Command.TimeLeft -> "left${if (sure) "" else "?"} ${kind ?: "any"}" + label?.let { " [$it]" }.orEmpty()
        Command.StopRinging -> "stop?"
        is Command.Snooze -> "snooze${if (sure) "" else "?"}" + length?.let { " " + it.brief() }.orEmpty()
        is Command.OpenApp -> "open${if (sure) "" else "?"} $name"
        is Command.Launch -> "launch ${app.id}"
        is Command.OpenPanel -> "panel $panel"
        is Command.Torch -> "torch ${if (on) "on" else "off"}"
        is Command.SetVolume -> "volume $percent"
        is Command.ChangeVolume -> "volume ${if (by > 0) "+" else ""}$by"
        is Command.Mute -> "mute ${if (on) "on" else "off"}"
        is Command.Media -> "media${if (sure) "" else "?"} $key"
        Command.TellTime -> "time"
        is Command.TellDate -> "date" + if (daysAhead == 0L) "" else " %+d".format(daysAhead)
    }

    private fun Duration.brief() = toString().removePrefix("PT").lowercase()
}
