package io.github.stephenjoy98.pulse.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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

    fun init(context: Context) {
        prefs = context.getSharedPreferences("pulse", Context.MODE_PRIVATE)
        _counting.value = prefs.getBoolean("counting", false)
        _theme.value = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
    }

    /** Whether the connection sheet has opened by itself. Someone already counting doesn't need it. */
    val introShown: Boolean get() = _counting.value || prefs.getBoolean("intro_shown", false)
    fun setIntroShown() = prefs.edit().putBoolean("intro_shown", true).apply()

    fun setCounting(v: Boolean) { _counting.value = v; prefs.edit().putBoolean("counting", v).apply() }
    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
}
