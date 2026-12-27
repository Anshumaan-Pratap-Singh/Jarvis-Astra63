package dev.jarvis.astra63.core.mail

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.diary.Diary
import dev.jarvis.astra63.core.diary.DiaryAnswers
import dev.jarvis.astra63.core.diary.Event
import dev.jarvis.astra63.core.diary.OwnKnowledge
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailAnswersTest {
    private val zone = ZoneId.of("Europe/London")
    private var now = ZonedDateTime.of(2027, 1, 13, 10, 0, 0, 0, zone)
    private val sam = Letter("1", "Sam Patel <sam@example.com>", "Re: Lunch on Friday?", now.minusMinutes(46), true, "Yes, 1 pm works.\nShall we try Dishoom? https://example.com/map\n\nSam\n\nOn Tue, 12 Jan 2027 at 18:00, Zed <z@example.com> wrote:\n> Lunch?")
    private val tax = Letter("2", "\"HMRC\" <no-reply@example.gov>", "Your tax return is due", now.minusDays(1), true, "Dear customer,\n\n" + "Your return is due on 31 January. ".repeat(60))
    private val priya = Letter("3", "Rao, Priya <priya@example.com>", "", now.minusDays(3), false, "\u200b \n")
    private var all = listOf(sam, tax, priya)
    private var open = true
    private val searched = ArrayList<Search>()
    private val mailbox = object : Mailbox {
        override val open get() = this@MailAnswersTest.open
        override suspend fun find(search: Search, most: Int): Found {
            searched += search
            val fitting = all.filter { letter -> (!search.unread || letter.unread) && search.from?.lowercase()?.split(' ')?.all { it in letter.from.lowercase() } != false && search.words?.let { it.lowercase() in letter.subject.lowercase() } != false &&
                search.since?.isAfter(letter.at) != true }
            return Found(fitting.take(most).map { it.copy(text = "") }, fitting.size)
        }
        override suspend fun read(letter: Letter) = all.first { it.id == letter.id }
    }
    private val answers = MailAnswers(mailbox) { now }
    private suspend fun said(request: String) = answers.handle(request)?.text

    @Test fun listsWhatIsNew() = runBlocking<Unit> {
        val two = "You have 2 unread emails:\nSam Patel: Lunch on Friday?\nHMRC: Your tax return is due"
        for (request in listOf("Do I have any new emails?", "any emails", "Check my email", "check my inbox please", "Have I got any unread emails?", "Hey Saraswati, any new e-mails?", "How many unread emails do I have?", "show me my unread emails", "are there any emails for me", "any emails in my inbox"))
            assertEquals(request, two, said(request))
        assertEquals("You have 3 emails:\nSam Patel: Lunch on Friday?\nHMRC: Your tax return is due\nPriya Rao: no subject", said("Show me my latest emails"))
        assertEquals("You have one email today, today at 9:14 am. Sam Patel: Lunch on Friday?", said("What emails did I get today?"))
        all = listOf(priya)
        assertEquals("You have no unread emails. The newest is from Priya Rao, on Sunday 10 January: no subject.", said("any new emails?"))
        all = emptyList()
        assertEquals("You have no unread emails.", said("any new emails?"))
    }

    @Test fun findsWhoWroteAboutWhat() = runBlocking<Unit> {
        assertEquals("You have one email from Sam, today at 9:14 am. Sam Patel: Lunch on Friday?", said("Any emails from Sam?"))
        for (request in listOf("Did Sam email me?", "has Sam emailed me back", "Has Sam replied to my email?", "Has Sam replied?", "do I have an email from Sam")) assertTrue(request, said(request)!!.startsWith("You have one email from Sam"))
        assertEquals("You have one email about tax return, yesterday. HMRC: Your tax return is due.", said("Search my emails for tax return"))
        assertEquals("I can’t find any emails from Alex.", said("Did Alex email me?"))
        assertTrue(said("What did Sam say in his email about lunch?")!!.startsWith("Sam Patel wrote today"))
        assertNull(said("Has Alex replied?"))
        assertEquals("dentist appointment", run { said("find the email about my dentist appointment"); searched.last().words!!.removePrefix("my ") })
    }

    @Test fun readsOne() = runBlocking<Unit> {
        val lunch = "Sam Patel wrote today at 9:14 am: Lunch on Friday?\n\nYes, 1 pm works.\nShall we try Dishoom?\n\nSam"
        for (request in listOf("Read my latest email", "read me the last email", "Read the email from Sam", "What does the email from Sam say?", "what did Sam say in his email", "open the email from Sam")) assertEquals(request, lunch, said(request))
        said("any new emails?")
        val second = said("Read the second one")!!
        assertTrue(second, second.startsWith("HMRC wrote yesterday: Your tax return is due.\n\nDear customer,") && second.endsWith("31 January.\n\nThere’s more in it. I can summarise it if you ask.") && second.length < 1_000)
        assertEquals("There are only 2.", said("read the third one"))
        assertEquals(lunch, said("the one from Sam"))
        assertEquals(lunch, said("read it"))
        now = now.plusMinutes(11)
        assertNull(said("read it"))
        assertEquals("Priya Rao wrote on Sunday 10 January: no subject.\n\nIt has no words that I can read.", said("read the email from Priya"))
    }

    @Test fun givesTheModelWhatToSumUp() = runBlocking<Unit> {
        assertNull(said("Summarise my unread emails"))
        val given = answers.passages("Summarise my unread emails")
        assertEquals(2, given.size)
        assertTrue(given[0].text, given[0].text.startsWith("Sam Patel wrote today at 9:14 am, “Lunch on Friday?”: Yes, 1 pm works.") && given.all { it.text.length <= 600 })
        said("read the email from HMRC")
        assertTrue(answers.passages("summarise it").single().text.startsWith("HMRC wrote yesterday"))
        assertTrue(answers.passages("What's the capital of France?").isEmpty())
    }

    @Test fun ownThingsComeBeforeTheWorld() = runBlocking<Unit> {
        val diary = object : Diary {
            override val open = true
            override fun ask() = Unit
            override suspend fun events(from: ZonedDateTime, until: ZonedDateTime) = emptyList<Event>()
        }
        val world = object : Knowledge { override suspend fun lookUp(request: String) = listOf(Passage("world", Source("World", ""))) }
        val all = OwnKnowledge(answers, DiaryAnswers(diary) { now }, world)
        assertEquals("Your emails", all.lookUp("Summarise my unread emails").first().source.title)
        assertEquals("The owner’s calendar is empty for the next two weeks.", all.lookUp("Should I move my appointments?").single().text)
        assertEquals("world", all.lookUp("How far is the moon?").single().text)
    }

    @Test fun neverSendsOrDeletes() = runBlocking<Unit> {
        for (request in listOf("Delete the email from Sam", "Reply to Sam's email", "send an email to Sam", "Archive all my emails", "email Sam that I'm late", "send Sam an email saying hello", "forward the last email to Priya"))
            assertEquals(request, "I can read your emails, but I can’t send, change or delete any.", (answers.handle(request) as Outcome.Failed).text)
        assertTrue(searched.isEmpty())
    }

    @Test fun saysWhetherItCanRead() = runBlocking<Unit> {
        for (request in listOf("Do you have access to my emails?", "Can you see my inbox?", "Iris, are you able to access my Gmail account?")) assertTrue(request, said(request)!!.startsWith("Yes, I can read your Gmail, but"))
        open = false
        assertTrue(answers.handle("Do you have access to my emails?") is Outcome.NeedsClarification)
    }

    @Test fun leavesOtherQuestionsAlone() = runBlocking<Unit> {
        for (request in listOf("What is an email?", "what is email", "Write an email to my landlord about the boiler", "Explain how an email gets to someone with a diagram", "Who invented email?", "read it", "the second one", "read the second one", "Has it rained?",
            "Did you reply?", "Has he answered?", "what did Plato say", "Draft an email to Sam", "What's my email address?", "Read me a story", "open Gmail", "What did Sam say", "Did France win", "has the president replied to the criticism of his policy", "Summarise the French Revolution"))
            assertNull(request, said(request))
    }

    @Test fun asksToSignInOnlyWhenItIsNeeded() = runBlocking<Unit> {
        open = false
        assertTrue(answers.handle("any new emails?") is Outcome.NeedsClarification)
        assertTrue(answers.handle("summarise my emails") is Outcome.NeedsClarification)
        assertNull(said("Has Sam replied?"))
    }
}
