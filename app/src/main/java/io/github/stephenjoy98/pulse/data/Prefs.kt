package io.github.stephenjoy98.pulse.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which releases the updater offers: every build, stable ones, or stable ones with new features only. */
enum class UpdateFrequency { BETA, STABLE, STABLE_FEATURES }

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** App settings as StateFlows, saved in SharedPreferences. Call [init] once from the Application. */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _counting = MutableStateFlow(false)
    /** Whether touches should be counted; the reader is started again whenever Shevery is back. */
    val counting: StateFlow<Boolean> = _counting
    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme
    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor
    private val _expressive = MutableStateFlow(true)
    val expressive: StateFlow<Boolean> = _expressive

    // Updates (see update/Updater). Before 1.0 there are only betas, so those are the default.
    private val _autoUpdate = MutableStateFlow(false)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    private val _updateWifiOnly = MutableStateFlow(true)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly
    private val _updateFrequency = MutableStateFlow(UpdateFrequency.BETA)
    val updateFrequency: StateFlow<UpdateFrequency> = _updateFrequency

    // Backup (see cloud/Backup).
    private val _autoBackup = MutableStateFlow(true)
    val autoBackup: StateFlow<Boolean> = _autoBackup
    private val _backupEveryHours = MutableStateFlow(24)
    /** How often to back up by itself, one of app-common's `BACKUP_FREQUENCIES`. */
    val backupEveryHours: StateFlow<Int> = _backupEveryHours
    private val _backupWifiOnly = MutableStateFlow(true)
    val backupWifiOnly: StateFlow<Boolean> = _backupWifiOnly
    private val _lastBackup = MutableStateFlow(0L)
    /** When this phone's counts were last backed up, 0 for never. */
    val lastBackup: StateFlow<Long> = _lastBackup

    private val _notCounted = MutableStateFlow(emptySet<String>())
    /** Apps that are left out of the counts. Change it with [Collector.leaveOut]. */
    val notCounted: StateFlow<Set<String>> = _notCounted

    private val _countLetters = MutableStateFlow(true)
    /** Whether to count which keys are pressed: letters, digits and a few more. Nothing is, until the person has seen how ([howShown]). */
    val countLetters: StateFlow<Boolean> = _countLetters
    private val _backupLetters = MutableStateFlow(false)
    val backupLetters: StateFlow<Boolean> = _backupLetters
    private val _backupTimes = MutableStateFlow(false)
    /** Whether the backup has when the screen, the charger and apps were on, and the battery. */
    val backupTimes: StateFlow<Boolean> = _backupTimes
    private val _detailedGraphs = MutableStateFlow(false)
    /** How Records draws the screen and the charger: in detail, or as an overview. */
    val detailedGraphs: StateFlow<Boolean> = _detailedGraphs
    private val _approximate = MutableStateFlow(false)
    /** Whether heatmaps include Basic mode's approximate places. */
    val approximate: StateFlow<Boolean> = _approximate
    private val _basicTried = MutableStateFlow(false)
    /** Whether Basic mode was ever turned on; until then its setting is marked as new. */
    val basicTried: StateFlow<Boolean> = _basicTried
    private val _howShown = MutableStateFlow(false)
    /** Another name whenever more is counted, so the page is shown again before that begins: "how_shown" was for letters alone. */
    private const val HOW_SHOWN = "how_shown_keys"

    /** Whether "How Pulse counts" was shown and closed. */
    val howShown: StateFlow<Boolean> = _howShown

    fun init(context: Context) {
        prefs = context.getSharedPreferences("pulse", Context.MODE_PRIVATE)
        _counting.value = prefs.getBoolean("counting", false)
        _theme.value = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
        _autoUpdate.value = prefs.getBoolean("auto_update", false)
        _updateWifiOnly.value = prefs.getBoolean("update_wifi_only", true)
        _updateFrequency.value = UpdateFrequency.entries.firstOrNull { it.name == prefs.getString("update_frequency", null) } ?: UpdateFrequency.BETA
        _autoBackup.value = prefs.getBoolean("auto_backup", true)
        _backupEveryHours.value = prefs.getInt("backup_every_hours", 24)
        _backupWifiOnly.value = prefs.getBoolean("backup_wifi_only", true)
        _lastBackup.value = prefs.getLong("last_backup", 0)
        _countLetters.value = prefs.getBoolean("count_letters", true)
        _backupLetters.value = prefs.getBoolean("backup_letters", false)
        _backupTimes.value = prefs.getBoolean("backup_times", false)
        _detailedGraphs.value = prefs.getBoolean("detailed_graphs", false)
        _approximate.value = prefs.getBoolean("approximate_places", false)
        _basicTried.value = prefs.getBoolean("basic_tried", false)
        _howShown.value = prefs.getBoolean(HOW_SHOWN, false)
        _notCounted.value = prefs.getStringSet("not_counted", null)?.toSet().orEmpty()
    }

    /** Whether Basic mode was offered; that's done once. */
    var basicOffered: Boolean
        get() = prefs.getBoolean("basic_offered", false)
        set(v) = prefs.edit().putBoolean("basic_offered", v).apply()

    /** The version that last ran, to show what's new after an update; null in a new install. */
    var lastSeenVersion: String?
        get() = prefs.getString("last_seen_version", null)
        set(v) = prefs.edit().putString("last_seen_version", v).apply()

    /** The update last told about in a notification, so each is told about once. */
    var lastUpdateNotified: String?
        get() = prefs.getString("last_update_notified", null)
        set(v) = prefs.edit().putString("last_update_notified", v).apply()

    /** The account this phone's counts were backed up to, as Firebase's id. */
    var backupAccount: String?
        get() = prefs.getString("backup_account", null)
        set(v) = prefs.edit().putString("backup_account", v).apply()

    /** Settings of other parts that keep their own (Devices). */
    val store: SharedPreferences get() = prefs

    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; prefs.edit().putBoolean("auto_update", v).apply() }
    fun setUpdateWifiOnly(v: Boolean) { _updateWifiOnly.value = v; prefs.edit().putBoolean("update_wifi_only", v).apply() }
    fun setUpdateFrequency(v: UpdateFrequency) { _updateFrequency.value = v; prefs.edit().putString("update_frequency", v.name).apply() }
    fun setAutoBackup(v: Boolean) { _autoBackup.value = v; prefs.edit().putBoolean("auto_backup", v).apply() }
    fun setBackupEveryHours(v: Int) { _backupEveryHours.value = v; prefs.edit().putInt("backup_every_hours", v).apply() }
    fun setBackupWifiOnly(v: Boolean) { _backupWifiOnly.value = v; prefs.edit().putBoolean("backup_wifi_only", v).apply() }
    fun setLastBackup(v: Long) { _lastBackup.value = v; prefs.edit().putLong("last_backup", v).apply() }

    /** Whether the connection sheet has opened by itself. Someone already counting doesn't need it. */
    val introShown: Boolean get() = _counting.value || prefs.getBoolean("intro_shown", false)
    fun setIntroShown() = prefs.edit().putBoolean("intro_shown", true).apply()

    fun setNotCounted(app: String, out: Boolean) {
        _notCounted.value = if (out) _notCounted.value + app else _notCounted.value - app
        prefs.edit().putStringSet("not_counted", _notCounted.value).apply()
    }

    fun setCountLetters(v: Boolean) { _countLetters.value = v; prefs.edit().putBoolean("count_letters", v).apply() }
    fun setBackupLetters(v: Boolean) { _backupLetters.value = v; prefs.edit().putBoolean("backup_letters", v).apply() }
    fun setBackupTimes(v: Boolean) { _backupTimes.value = v; prefs.edit().putBoolean("backup_times", v).apply() }
    fun setDetailedGraphs(v: Boolean) { _detailedGraphs.value = v; prefs.edit().putBoolean("detailed_graphs", v).apply() }
    fun setApproximate(v: Boolean) { _approximate.value = v; prefs.edit().putBoolean("approximate_places", v).apply() }
    fun setBasicTried() { _basicTried.value = true; prefs.edit().putBoolean("basic_tried", true).apply() }
    fun setHowShown() { _howShown.value = true; prefs.edit().putBoolean(HOW_SHOWN, true).apply() }
    fun setCounting(v: Boolean) { _counting.value = v; prefs.edit().putBoolean("counting", v).apply() }
    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
}
