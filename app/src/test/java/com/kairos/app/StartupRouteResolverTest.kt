package com.kairos.app

import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.ui.StartupRoute
import com.kairos.app.ui.StartupRouteResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StartupRouteResolverTest {

    @Test
    fun `resolve returns LOADING when preferences are not yet loaded`() {
        assertEquals(StartupRoute.LOADING, StartupRouteResolver.resolve(null))
        assertEquals(StartupRoute.INTRO, StartupRouteResolver.resolve(UserPreferences(hasSeenIntro = false)))
        assertEquals(StartupRoute.MAIN, StartupRouteResolver.resolve(UserPreferences(hasSeenIntro = true)))
    }

    @Test
    fun `returning user startup flow goes directly from LOADING to MAIN without INTRO flash`() = runTest {
        val delayedPrefs = flow {
            delay(50)
            emit(UserPreferences(hasSeenIntro = true, hasCompletedTour = true))
        }

        val emitted = StartupRouteResolver.startupFlow(delayedPrefs).take(2).toList()

        assertEquals(listOf(StartupRoute.LOADING, StartupRoute.MAIN), emitted)
        assertFalse(emitted.contains(StartupRoute.INTRO))
    }

    @Test
    fun `first launch goes LOADING to INTRO then MAIN after completion and supports restore reset`() = runTest {
        val prefsStream = MutableSharedFlow<UserPreferences>(replay = 0)
        val emitted = mutableListOf<StartupRoute>()

        val job = launch {
            StartupRouteResolver.startupFlow(prefsStream).collect { emitted.add(it) }
        }
        testScheduler.runCurrent()

        prefsStream.emit(UserPreferences(hasSeenIntro = false))
        testScheduler.runCurrent()

        prefsStream.emit(UserPreferences(hasSeenIntro = true))
        testScheduler.runCurrent()

        // Same route update should be deduplicated
        prefsStream.emit(UserPreferences(hasSeenIntro = true, studentName = "Aarav"))
        testScheduler.runCurrent()

        // Restoring an un-onboarded state routes back to INTRO
        prefsStream.emit(UserPreferences(hasSeenIntro = false))
        testScheduler.runCurrent()

        job.cancel()

        assertEquals(
            listOf(
                StartupRoute.LOADING,
                StartupRoute.INTRO,
                StartupRoute.MAIN,
                StartupRoute.INTRO
            ),
            emitted
        )
    }
}
