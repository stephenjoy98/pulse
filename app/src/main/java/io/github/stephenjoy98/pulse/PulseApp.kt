package io.github.stephenjoy98.pulse

import android.app.Application
import io.github.stephenjoy98.common.haptics.Haptics

/** Sets up what the whole app shares. */
class PulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Haptics.init(this)
        Connection.init()
    }
}
