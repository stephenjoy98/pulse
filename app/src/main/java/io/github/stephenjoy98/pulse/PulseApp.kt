package io.github.stephenjoy98.pulse

import io.github.stephenjoy98.common.localization.Localization
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.SyncWorker
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.update.UpdateWorker
import io.github.stephenjoy98.pulse.update.Updater

/** Sets up what the whole app shares. */
class PulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Haptics.init(this)
        Prefs.init(this)
        Localization.init(Prefs.store)
        Devices.init(this)
        Account.init(this)
        Connection.init(this)
        Collector.schedule(this)
        SyncWorker.schedule(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Updater.CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "New versions of Pulse" },
        )
        UpdateWorker.schedule(this)
    }
}
