package com.kairos.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.data.local.FocusMode
import com.kairos.app.focus.FocusPhase
import com.kairos.app.focus.StudyMethod
import com.kairos.app.notifications.StudyReminderScheduler
import com.kairos.app.notifications.nextStudyReminderAt
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class StudyMethodsTest {
    @get:Rule val hiltRule = HiltAndroidRule(this)
    @Inject lateinit var container: AppContainer

    @Before fun setUp() = hiltRule.inject()
    @After fun tearDown() = container.focusCoordinator.resetForRestore()

    @Test
    fun `five minute start waits at five minutes and keeps the same session when continued`() {
        val coordinator = container.focusCoordinator
        coordinator.startSession(FocusMode.NORMAL, false, "algebra", "Algebra", null, null,
            studyMethod = StudyMethod.FIVE_MINUTE_START)
        val initial = coordinator.state.value
        assertEquals(Duration.ofMinutes(5).toMillis(), initial.targetBlockMs)
        assertFalse(initial.canAddTimePacket)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(7))
        coordinator.pauseFocus()
        assertEquals(FocusPhase.STARTER_COMPLETE, coordinator.state.value.phase)
        assertEquals(Duration.ofMinutes(5).toMillis(), coordinator.state.value.activeStudyMs)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        coordinator.resumeFocus()
        val continued = coordinator.state.value
        assertEquals(initial.sessionId, continued.sessionId)
        assertEquals(initial.subjectPaperId, continued.subjectPaperId)
        assertTrue(continued.useStopwatch)
        assertEquals(FocusPhase.FOCUSING, continued.phase)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        coordinator.pauseFocus()
        assertEquals(Duration.ofMinutes(6).toMillis(), coordinator.state.value.activeStudyMs)
    }

    @Test
    fun `long focus repeats the preset after a seventeen minute break`() {
        val coordinator = container.focusCoordinator
        coordinator.startSession(FocusMode.NORMAL, false, null, "General Study", null, null,
            studyMethod = StudyMethod.FOCUS_53_17)
        assertEquals(Duration.ofMinutes(53).toMillis(), coordinator.state.value.targetBlockMs)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(53))
        coordinator.pauseFocus()
        assertEquals(FocusPhase.RESTING, coordinator.state.value.phase)
        assertEquals(Duration.ofMinutes(17).toMillis(), coordinator.state.value.restRemainingMs)

        ShadowSystemClock.advanceBy(Duration.ofMinutes(17))
        coordinator.skipRestAndContinue()
        assertEquals(FocusPhase.FOCUSING, coordinator.state.value.phase)
        assertEquals(Duration.ofMinutes(53).toMillis(), coordinator.state.value.blockRemainingMs)
        assertEquals(Duration.ofMinutes(17).toMillis(), coordinator.state.value.totalRestMs)
    }

    @Test
    fun `finishing the starter saves five minutes and returns to idle`() = runBlocking {
        val coordinator = container.focusCoordinator
        coordinator.startSession(FocusMode.NORMAL, false, null, "General Study", null, null,
            studyMethod = StudyMethod.FIVE_MINUTE_START)
        val sessionId = checkNotNull(coordinator.state.value.sessionId)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
        coordinator.pauseFocus()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        coordinator.finishFiveMinuteStart()

        withTimeout(5_000L) {
            while (coordinator.state.value.phase != FocusPhase.IDLE) {
                ShadowLooper.idleMainLooper()
                delay(10L)
            }
        }
        assertEquals(Duration.ofMinutes(5).toMillis(), container.dao.getSessionById(sessionId)?.activeStudyMs)
    }

    @Test
    fun `reminder posts the start link once and turning it off cancels the next alarm`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val preferences = container.preferencesRepository
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val zone = ZoneId.systemDefault()
        val now = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone)
        val time = now.plusMinutes(2).toLocalTime().truncatedTo(ChronoUnit.MINUTES)
        preferences.setStudyReminderTime(time)
        StudyReminderScheduler.reschedule(context, preferences)
        val alarm = alarms.scheduledAlarms.single()
        assertEquals(nextStudyReminderAt(now, time).toInstant().toEpochMilli(), alarm.triggerAtMs)

        val delivered = Intent(shadowOf(alarm.operation).savedIntent)
        val firedAt = Instant.ofEpochMilli(alarm.triggerAtMs).atZone(zone)
        StudyReminderScheduler.onAlarm(context, delivered, container, now = firedAt)
        val notification = notifications.allNotifications.single()
        assertNotNull(notification.contentIntent)
        assertEquals(StudyReminderScheduler.ACTION_OPEN_STUDY_METHODS, shadowOf(notification.contentIntent).savedIntent.action)
        assertEquals(FocusPhase.IDLE, container.focusCoordinator.state.value.phase)
        assertEquals(nextStudyReminderAt(firedAt, time).toInstant().toEpochMilli(),
            alarms.scheduledAlarms.single().triggerAtMs)

        context.getSystemService(NotificationManager::class.java).cancelAll()
        StudyReminderScheduler.onAlarm(context, delivered, container, now = firedAt)
        assertTrue(notifications.allNotifications.isEmpty())

        preferences.setStudyReminderTime(null)
        StudyReminderScheduler.reschedule(context, preferences)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `delivery for an old reminder time leaves the new alarm pending`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val preferences = container.preferencesRepository
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val zone = ZoneId.systemDefault()
        val now = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone).truncatedTo(ChronoUnit.MINUTES)
        val oldTime = now.plusMinutes(5)
        val newTime = now.plusMinutes(10)
        preferences.setStudyReminderTime(oldTime.toLocalTime())
        StudyReminderScheduler.reschedule(context, preferences)
        val staleDelivery = Intent(shadowOf(alarms.scheduledAlarms.single().operation).savedIntent)

        preferences.setStudyReminderTime(newTime.toLocalTime())
        StudyReminderScheduler.reschedule(context, preferences)
        val expectedAlarmMs = newTime.toInstant().toEpochMilli()
        assertEquals(expectedAlarmMs, alarms.scheduledAlarms.single().triggerAtMs)

        StudyReminderScheduler.onAlarm(context, staleDelivery, container, now = newTime.plusMinutes(1))

        assertEquals(expectedAlarmMs, alarms.scheduledAlarms.single().triggerAtMs)
    }
}
