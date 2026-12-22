package com.kairos.app

import android.app.Application
import com.kairos.app.audio.KairosSoundEngine
import com.kairos.app.data.calendar.SystemCalendarRepository
import com.kairos.app.data.local.KairosDatabase
import com.kairos.app.data.preferences.UserPreferencesRepository
import com.kairos.app.focus.FocusCoordinator
import com.kairos.app.notifications.KairosReminderScheduler

class AppContainer(application: Application) {
    val database: KairosDatabase = KairosDatabase.build(application)
    val dao = database.dao()
    val preferencesRepository = UserPreferencesRepository(application)
    val calendarRepository = SystemCalendarRepository(application)
    val focusCoordinator = FocusCoordinator(application, dao, preferencesRepository)
    val soundEngine = KairosSoundEngine(application)
}

class KairosApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        KairosReminderScheduler.ensureNotificationChannels(this)
        KairosReminderScheduler.scheduleDailyCheck(this)
    }
}
