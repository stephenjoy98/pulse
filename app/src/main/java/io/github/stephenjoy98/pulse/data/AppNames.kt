package io.github.stephenjoy98.pulse.data

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.stephenjoy98.pulse.touch.TouchReader

/** The name and icon people know an app by. Call from a background thread. */
object AppNames {
    class Info(val name: String, val icon: ImageBitmap?)

    private val cache = LruCache<String, Info>(200)

    fun of(context: Context, app: String): Info = cache.get(app) ?: load(context, app).also {
        // A name can still arrive with another device's counts.
        if (it.name != app) cache.put(app, it)
    }

    private fun load(context: Context, app: String): Info {
        if (app == TouchReader.UNKNOWN_APP) return Info("Unknown app", null)
        val pm = context.packageManager
        return try {
            val info = pm.getApplicationInfo(app, 0)
            Info(info.loadLabel(pm).toString(), runCatching { info.loadIcon(pm).toBitmap(144, 144).asImageBitmap() }.getOrNull())
        } catch (e: Exception) {
            // Uninstalled since, or only on another device, which sent its name along.
            Info(Devices.nameOf(context, app) ?: app, null)
        }
    }
}
