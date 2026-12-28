package com.kairos.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.kairos.app.audio.KairosSoundEngine
import com.kairos.app.data.calendar.SystemCalendarRepository
import com.kairos.app.data.local.KairosDatabase
import com.kairos.app.data.preferences.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.UUID
import javax.inject.Singleton

/**
 * Replaces the production AppModule in Hilt instrumented tests with an in-memory database
 * and an isolated DataStore so tests never touch the user's real app data.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AppModule::class])
object InstrumentedTestAppModule {
    @Provides
    @Singleton
    fun provideAppContainer(@ApplicationContext context: Context): AppContainer {
        val application = context.applicationContext as Application
        val database = Room.inMemoryDatabaseBuilder(context, KairosDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            File(context.cacheDir, "instrumented_test_prefs_${UUID.randomUUID()}.preferences_pb")
        }
        return AppContainer(
            application = application,
            database = database,
            preferencesRepository = UserPreferencesRepository(context, store),
            calendarRepository = SystemCalendarRepository(context),
            soundEngine = KairosSoundEngine(context)
        )
    }
}
