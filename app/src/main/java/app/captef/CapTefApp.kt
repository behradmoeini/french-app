package app.captef

import android.app.Application
import app.captef.notify.ReminderWorker

class CapTefApp : Application() {
    val container: AppContainer by lazy { AppContainer.create(AndroidPlatform(this)) }

    override fun onCreate() {
        super.onCreate()
        try {
            ReminderWorker.schedule(this, container.store.value.settings.reminders)
        } catch (_: Exception) {
            // WorkManager not initialised (e.g. in tests)
        }
    }
}
