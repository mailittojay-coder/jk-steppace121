package com.steppace

import android.app.Application
import com.steppace.data.AppDatabase
import com.steppace.data.SettingsRepository
import com.steppace.service.Notifications
import com.steppace.tracking.StepTracker

/** Application object doubling as a tiny service locator for the process-wide singletons. */
class StepPaceApp : Application() {
    lateinit var settingsRepo: SettingsRepository
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var tracker: StepTracker
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepo = SettingsRepository(this)
        db = AppDatabase.get(this)
        tracker = StepTracker(this, db.stepDao(), settingsRepo)
        Notifications.ensureChannels(this)
    }
}
