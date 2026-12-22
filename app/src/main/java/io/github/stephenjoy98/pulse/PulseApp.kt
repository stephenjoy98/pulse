package io.github.stephenjoy98.pulse

import android.app.Application
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Prefs

/** Sets up what the whole app shares. */
class PulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Haptics.init(this)
        Prefs.init(this)
        Connection.init(this)
        Collector.schedule(this)
    }
}
