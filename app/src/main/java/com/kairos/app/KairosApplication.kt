package com.kairos.app

import android.app.Application
import android.content.Context
import com.kairos.app.audio.KairosSoundEngine
import com.kairos.app.data.calendar.SystemCalendarRepository
import com.kairos.app.data.local.KairosDao
import com.kairos.app.data.local.KairosDatabase
import com.kairos.app.data.preferences.UserPreferencesRepository
import com.kairos.app.focus.FocusCoordinator
import com.kairos.app.notifications.KairosReminderScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

class AppContainer(
    private val application: Application,
    val database: KairosDatabase,
    val preferencesRepository: UserPreferencesRepository,
    val calendarRepository: SystemCalendarRepository,
    val soundEngine: KairosSoundEngine
) {
    val dao: KairosDao = database.dao()
    val focusCoordinator: FocusCoordinator = FocusCoordinator(application, dao, preferencesRepository)

    constructor(application: Application) : this(
        application = application,
        database = KairosDatabase.build(application),
        preferencesRepository = UserPreferencesRepository(application),
        calendarRepository = SystemCalendarRepository(application),
        soundEngine = KairosSoundEngine(application)
    )
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideAppContainer(@ApplicationContext context: Context): AppContainer {
        val application = context.applicationContext as Application
        return AppContainer(application)
    }
}

@HiltAndroidApp
class KairosApplication : Application() {
    @Inject
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        KairosReminderScheduler.ensureNotificationChannels(this)
        KairosReminderScheduler.scheduleDailyCheck(this)
    }
}
