package dev.jarvis.astra63.diary

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.diary.Diary
import dev.jarvis.astra63.core.diary.Event
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

/**
 * The calendars that Android keeps on this phone, such as Google's. Jarvis has no permission to write to them, so it
 * couldn't change anything even by mistake.
 */
internal class PhoneDiary(private val context: Context) : Diary {
    private val wished = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The owner has asked something that needs the permission. Only a screen can ask Android for it. */
    val wishes = wished.asSharedFlow()

    override val open get() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun ask() {
        wished.tryEmit(Unit)
    }

    override suspend fun events(from: ZonedDateTime, until: ZonedDateTime): List<Event> = withContext(Dispatchers.IO) {
        // What lasts all day is kept in the time of Greenwich, so a day more on each side makes sure that it is found.
        val range = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.minusDays(1).toInstant().toEpochMilli())
            ContentUris.appendId(it, until.plusDays(1).toInstant().toEpochMilli())
        }.build()
        val zone = ZoneId.systemDefault()
        try {
            val rows = context.contentResolver.query(range, COLUMNS, "${Instances.VISIBLE} = 1", null, "${Instances.BEGIN} ASC") ?: throw PartFailure(PROBLEM)
            rows.use {
                buildList {
                    while (it.moveToNext()) {
                        if (!it.isNull(5) && it.getInt(5) == Attendees.ATTENDEE_STATUS_DECLINED || !it.isNull(6) && it.getInt(6) == Events.STATUS_CANCELED) continue
                        val whole = it.getInt(3) == 1
                        fun time(column: Int): ZonedDateTime {
                            val moment = Instant.ofEpochMilli(it.getLong(column))
                            return if (whole) moment.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone) else moment.atZone(zone)
                        }
                        val begin = time(1)
                        val end = maxOf(time(2), if (whole) begin.plusDays(1) else begin)
                        add(Event(it.getString(0).orEmpty(), begin, end, whole, it.getString(4)?.takeIf { place -> place.isNotBlank() }))
                    }
                }
            }
        } catch (_: SecurityException) {
            throw PartFailure("Android doesn’t let me read your calendar. You can allow it in the phone’s settings, under Apps, Saraswati, Permissions.")
        } catch (failure: RuntimeException) {
            throw PartFailure(PROBLEM, failure)
        }
    }

    private companion object {
        const val PROBLEM = "I couldn’t read your calendar."
        val COLUMNS = arrayOf(
            Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.SELF_ATTENDEE_STATUS, Instances.STATUS,
        )
    }
}
