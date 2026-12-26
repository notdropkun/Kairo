package com.kairos.app.data.calendar

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

data class SystemCalendarAccount(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val color: Int,
    val isWritable: Boolean,
    val accountType: String = "",
    val providerName: String = ""
) {
    val priorityKey: String
        get() = listOf(accountType, accountName, providerName.ifBlank { id.toString() })
            .joinToString(separator = "") { "${it.length}:$it" }
}

data class SystemCalendarEvent(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
    val allDay: Boolean,
    val displayColor: Int,
    val calendarName: String
) {
    fun startDateIn(zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(startMs).atZone(if (allDay) ZoneOffset.UTC else zone).toLocalDate()

    fun endDateInclusiveIn(zone: ZoneId): LocalDate {
        val z = if (allDay) ZoneOffset.UTC else zone
        val adjustedEnd = if (allDay && endMs > startMs) (endMs - 1L) else endMs.coerceAtLeast(startMs)
        val startD = startDateIn(zone)
        val endD = Instant.ofEpochMilli(adjustedEnd).atZone(z).toLocalDate()
        return if (endD.isBefore(startD)) startD else endD
    }

    fun coversDate(date: LocalDate, zone: ZoneId): Boolean {
        val s = startDateIn(zone)
        val e = endDateInclusiveIn(zone)
        return !date.isBefore(s) && !date.isAfter(e)
    }
}

/**
 * Reads and writes directly via Android's CalendarContract so Google Calendar sync happens
 * automatically through the OS SyncAdapter—no manual Refresh button or OAuth quota headaches.
 */
class SystemCalendarRepository(private val context: Context) {

    fun hasCalendarPermission(): Boolean {
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return read && write
    }

    /**
     * Emits automatically whenever Android CalendarProvider changes (e.g., PC Google Calendar
     * edits synced down by the OS, or edits created inside Kairos).
     */
    fun observeEventsInRange(startMs: Long, endMs: Long): Flow<List<SystemCalendarEvent>> = callbackFlow {
        suspend fun emitCurrent() {
            trySend(queryEventsInRange(startMs, endMs))
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                launch(Dispatchers.IO) { emitCurrent() }
            }
        }

        if (hasCalendarPermission()) {
            context.contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                observer
            )
            emitCurrent()
        } else {
            trySend(emptyList())
        }

        awaitClose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    suspend fun getWritableCalendars(): List<SystemCalendarAccount> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission()) return@withContext emptyList()
        val accounts = mutableListOf<SystemCalendarAccount>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE
        )
        val selection = "${CalendarContract.Calendars.VISIBLE} = 1"
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val acctIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                while (cursor.moveToNext()) {
                    val access = cursor.getInt(accessIdx)
                    val writable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                    accounts += SystemCalendarAccount(
                        id = cursor.getLong(idIdx),
                        displayName = cursor.getString(nameIdx) ?: "Calendar",
                        accountName = cursor.getString(acctIdx) ?: "",
                        color = cursor.getInt(colorIdx),
                        isWritable = writable,
                        accountType = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)).orEmpty(),
                        providerName = cursor.getString(cursor.getColumnIndexOrThrow(CalendarContract.Calendars.NAME)).orEmpty()
                    )
                }
            }
        }
        accounts
    }

    suspend fun queryEventsInRange(startMs: Long, endMs: Long): List<SystemCalendarEvent> =
        withContext(Dispatchers.IO) { queryEventsBlocking(startMs, endMs) }

    private fun queryEventsBlocking(startMs: Long, endMs: Long): List<SystemCalendarEvent> {
        if (!hasCalendarPermission()) return emptyList()
        val events = mutableListOf<SystemCalendarEvent>()
        val builder: Uri.Builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMs)
        ContentUris.appendId(builder, endMs)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME
        )

        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
                val calNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    events += SystemCalendarEvent(
                        eventId = cursor.getLong(eventIdIdx),
                        calendarId = cursor.getLong(calIdIdx),
                        title = cursor.getString(titleIdx) ?: "(Untitled)",
                        description = cursor.getString(descIdx) ?: "",
                        startMs = cursor.getLong(beginIdx),
                        endMs = cursor.getLong(endIdx),
                        allDay = cursor.getInt(allDayIdx) == 1,
                        displayColor = cursor.getInt(colorIdx),
                        calendarName = cursor.getString(calNameIdx) ?: "Calendar"
                    )
                }
            }
        }
        return events
    }

    suspend fun insertEvent(
        calendarId: Long,
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        allDay: Boolean = false
    ): Long? = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission()) return@withContext null
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.DTSTART, startMs)
            put(CalendarContract.Events.DTEND, endMs.coerceAtLeast(startMs + 15 * 60_000L))
            put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, if (allDay) "UTC" else TimeZone.getDefault().id)
        }
        return@withContext try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (_: SecurityException) {
            null
        }
    }

    suspend fun deleteEvent(eventId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission()) return@withContext false
        return@withContext try {
            val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val rows = context.contentResolver.delete(deleteUri, null, null)
            // Also request immediate sync hint
            context.contentResolver.notifyChange(CalendarContract.Events.CONTENT_URI, null, ContentResolver.NOTIFY_SYNC_TO_NETWORK)
            rows > 0
        } catch (_: SecurityException) {
            false
        }
    }
}
