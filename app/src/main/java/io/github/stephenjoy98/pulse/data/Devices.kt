package io.github.stephenjoy98.pulse.data

import android.content.Context
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import androidx.annotation.DrawableRes
import io.github.stephenjoy98.pulse.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** What sort of device it is. Computers come one day; this version only needs to know them when it sees one. */
enum class DeviceKind(@DrawableRes val icon: Int, val word: String) {
    PHONE(R.drawable.ic_smartphone, "phone"), TABLET(R.drawable.ic_tablet_android, "tablet"),
    FOLDABLE(R.drawable.ic_smartphone, "phone"), COMPUTER(R.drawable.ic_computer, "computer");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: PHONE
    }
}

/** A device with Pulse, this one or another in the same account. */
data class Device(
    /** Random, made by Pulse; says nothing about the device. */
    val id: String,
    val name: String,
    val kind: DeviceKind,
    /** The maker's model code, to find this phone's own backup after reinstalling. */
    val model: String,
    /** The screen held upright: width / height. */
    val screenRatio: Float,
    /** Until when its counts are known. */
    val upTo: Long,
    val touches: Int = 0,
    /** Since when it counts, or 0. */
    val since: Long = 0,
    /** Its size in the backup. */
    val bytes: Long = 0,
    /** Its owner doesn't want it shown on other devices. */
    val hidden: Boolean = false,
)

/** The person's devices and which one the pages show. The others are known from the backup. */
object Devices {
    /** [viewed] for all devices added up. */
    const val ALL = "all"

    private lateinit var self: Device
    private val _others = MutableStateFlow<List<Device>>(emptyList())
    /** Other devices in the account, without hidden ones, by name. */
    val others: StateFlow<List<Device>> = _others
    private val _viewed = MutableStateFlow<String?>(null)
    /** The id of the device being looked at, [ALL], or null for this one. */
    val viewed: StateFlow<String?> = _viewed
    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name
    private val _shared = MutableStateFlow(true)
    /** Whether the person's other devices show this one. */
    val shared: StateFlow<Boolean> = _shared

    /** After [Prefs.init]. */
    fun init(context: Context) {
        val prefs = Prefs.store
        val id = prefs.getString("device_id", null) ?: newId().also { prefs.edit().putString("device_id", it).apply() }
        _name.value = prefs.getString("device_name", null) ?: ownName(context)
        _shared.value = prefs.getBoolean("device_shared", true)
        self = Device(id, _name.value, kind(context), Build.MODEL, screenRatio(context), 0)
        _others.value = runCatching {
            val a = JSONArray(prefs.getString("other_devices", "[]"))
            List(a.length()) { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    /** This device, its counts complete until now. */
    fun self(): Device = self.copy(name = _name.value, upTo = System.currentTimeMillis(), hidden = !_shared.value)

    fun setName(v: String) { _name.value = v; Prefs.store.edit().putString("device_name", v).apply() }
    fun setShared(v: Boolean) { _shared.value = v; Prefs.store.edit().putBoolean("device_shared", v).apply() }
    fun view(id: String?) { _viewed.value = id }

    /** This phone goes on as [device], whose counts it has just taken over. */
    fun become(device: Device) {
        self = self.copy(id = device.id)
        // Written before going on: with the old id, the same counts could be added a second time.
        Prefs.store.edit().putString("device_id", device.id).commit()
        setName(device.name)
    }

    /** Keeps [list], and forgets the counts of devices no longer in it. */
    fun setOthers(context: Context, list: List<Device>) {
        for (gone in _others.value.map { it.id } - list.map { it.id }.toSet()) {
            Counts.forget(context, gone)
            Prefs.store.edit().remove(seenKey(gone)).apply()
            if (_viewed.value == gone) _viewed.value = null
        }
        if (list.isEmpty()) _viewed.value = null
        _others.value = list.sortedBy { it.name.lowercase() }
        Prefs.store.edit().putString("other_devices", JSONArray(_others.value.map(::toJson)).toString()).apply()
    }

    /** How far another device's counts were downloaded (cloud/Backup's own mark). */
    fun seen(device: String): String? = Prefs.store.getString(seenKey(device), null)
    fun setSeen(device: String, mark: String) = Prefs.store.edit().putString(seenKey(device), mark).apply()
    private fun seenKey(device: String) = "seen_$device"

    /** The counts [viewed] stands for. */
    fun sources(context: Context, viewed: String?): List<Today.Source> {
        val own = Today.Source(self(), Counts.get(context), Long.MAX_VALUE)
        val rest = _others.value.map { Today.Source(it, Counts.other(context, it.id), it.upTo) }
        return if (viewed == ALL) listOf(own) + rest else listOf(rest.firstOrNull { it.device.id == viewed } ?: own)
    }

    /** What another device calls an app that isn't installed here. */
    fun nameOf(context: Context, app: String): String? = _others.value.firstNotNullOfOrNull { Counts.other(context, it.id).nameOf(app) }

    fun newId(): String = UUID.randomUUID().toString()

    private fun ownName(context: Context): String =
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()?.ifBlank { null } ?: Build.MODEL

    private fun kind(context: Context): DeviceKind = when {
        Build.VERSION.SDK_INT >= 30 && context.packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle") -> DeviceKind.FOLDABLE
        context.resources.configuration.smallestScreenWidthDp.let { it != Configuration.SMALLEST_SCREEN_WIDTH_DP_UNDEFINED && it >= 600 } -> DeviceKind.TABLET
        else -> DeviceKind.PHONE
    }

    private fun screenRatio(context: Context): Float {
        val mode = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode
        return mode.physicalWidth / mode.physicalHeight.toFloat()
    }

    private fun toJson(d: Device) = JSONObject().put("id", d.id).put("name", d.name).put("kind", d.kind.name).put("model", d.model)
        .put("ratio", d.screenRatio.toDouble()).put("upTo", d.upTo).put("touches", d.touches).put("since", d.since).put("bytes", d.bytes)

    private fun fromJson(o: JSONObject) = Device(
        o.getString("id"), o.getString("name"), DeviceKind.of(o.getString("kind")), o.getString("model"), o.getDouble("ratio").toFloat(),
        o.getLong("upTo"), o.getInt("touches"), o.getLong("since"), o.getLong("bytes"),
    )
}
