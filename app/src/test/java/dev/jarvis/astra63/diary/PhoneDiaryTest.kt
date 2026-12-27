package dev.jarvis.astra63.diary

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.core.diary.DiaryAnswers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Answers from a calendar made of rows such as Android gives. */
class Rows : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor {
        asked = uri
        return MatrixCursor(columns).also { cursor -> rows.forEach { row -> cursor.addRow(columns!!.map { row[it] }) } }
    }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?) = error("Saraswati only reads")
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = error("Saraswati only reads")
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = error("Saraswati only reads")

    companion object {
        var rows = emptyList<Map<String, Any?>>()
        var asked: Uri? = null
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhoneDiaryTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val diary = PhoneDiary(app)
    private val usual = TimeZone.getDefault()

    @Before fun open() {
        Robolectric.buildContentProvider(Rows::class.java).create(CalendarContract.AUTHORITY)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
    }

    @After fun close() = TimeZone.setDefault(usual)

    private fun row(title: String?, begin: Instant, end: Instant, whole: Boolean = false, place: String? = null, answer: Int? = null, status: Int? = null) = mapOf(
        "title" to title, "begin" to begin.toEpochMilli(), "end" to end.toEpochMilli(), "allDay" to if (whole) 1 else 0, "eventLocation" to place,
        "selfAttendeeStatus" to answer, "eventStatus" to status,
    )

    /** What lasts all day is kept from midnight to midnight in Greenwich, wherever the phone is. */
    @Test fun readsTheRightDayEverywhere() = runBlocking {
        for (place in listOf("Europe/London", "Asia/Kolkata", "America/Los_Angeles", "Pacific/Auckland")) {
            val zone = ZoneId.of(place)
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            val now = ZonedDateTime.of(2027, 7, 13, 10, 0, 0, 0, zone)
            val dentist = now.plusDays(1).withHour(15).toInstant()
            Rows.rows = listOf(
                row("Dentist", dentist, dentist.plusSeconds(3600), place = " "),
                row("Holi", LocalDate.of(2027, 7, 14).atStartOfDay(ZoneId.of("UTC")).toInstant(), LocalDate.of(2027, 7, 15).atStartOfDay(ZoneId.of("UTC")).toInstant(), whole = true),
                row("Declined", dentist, dentist.plusSeconds(60), answer = 2),
                row("Cancelled", dentist, dentist.plusSeconds(60), status = 2),
            )
            val answers = DiaryAnswers(diary) { now }
            assertEquals(place, "You have 2 things tomorrow:\nAll day: Holi\n3 pm: Dentist", answers.handle("What's on my calendar tomorrow?")!!.text)
            assertTrue(answers.handle("what's on my calendar today")!!.text.startsWith("There’s nothing in your calendar today."))
            assertEquals("Holi is tomorrow, all day.", answers.handle("When is Holi?")!!.text)
        }
        assertTrue(Rows.asked.toString().startsWith("content://com.android.calendar/instances/when/"))
    }

    @Test fun waitsForThePermission() {
        assertTrue(diary.open)
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        assertFalse(diary.open)
    }
}
