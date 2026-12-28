package com.kairos.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.data.local.ExamGroupEntity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

/**
 * Verifies that the Hilt test graph replaces the production AppModule with the isolated
 * in-memory [TestAppModule] container (in-memory Room database, temporary DataStore).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class AppContainerHiltTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var container: AppContainer

    private lateinit var context: Context

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
        check(context is HiltTestApplication)
    }

    @Test
    fun `injected container uses an in-memory database without creating on-disk files`() = runBlocking {
        assertFalse(context.getDatabasePath("kairos_db").exists())

        val group = ExamGroupEntity(id = "hilt-exam", title = "Hilt Exam")
        container.dao.upsertExamGroup(group)
        assertEquals(listOf("hilt-exam"), container.dao.observeExamGroups().first().map { it.id })
        assertFalse(context.getDatabasePath("kairos_db").exists())
    }

    @Test
    fun `injected preferences repository round trips through a temporary datastore`() = runBlocking {
        val prefsFile = java.io.File(context.filesDir, "datastore/kairos_prefs.preferences_pb")
        container.preferencesRepository.setStudentName("  Hilt Student ")
        container.preferencesRepository.setCutoffTime(21, 30)

        val prefs = container.preferencesRepository.preferencesFlow.first()
        assertEquals("Hilt Student", prefs.studentName)
        assertEquals(21, prefs.studyDayCutoffHour)
        assertEquals(30, prefs.studyDayCutoffMinute)
        assertFalse(prefsFile.exists())
    }

    @Test
    fun `injected container dependencies are wired`() = runBlocking {
        container.dao.getAllExamGroupsRaw()
        assertTrue(container.database.isOpen)
        assertNotNull(container.dao)
        assertNotNull(container.preferencesRepository)
        assertNotNull(container.calendarRepository)
        assertNotNull(container.soundEngine)
        assertNotNull(container.focusCoordinator)
    }
}
