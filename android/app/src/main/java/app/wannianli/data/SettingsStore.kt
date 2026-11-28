package app.wannianli.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 主题模式。 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

/**
 * 本地设置：主题、提醒总开关。
 *
 * 用 StateFlow 暴露，Compose 直接收集；写入即持久化到 SharedPreferences。
 */
object SettingsStore {

    private const val PREF = "wnl_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_REMIND = "remind_enabled"

    private lateinit var prefs: android.content.SharedPreferences

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _remindEnabled = MutableStateFlow(true)
    val remindEnabled: StateFlow<Boolean> = _remindEnabled.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _theme.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)!!)
        }.getOrDefault(ThemeMode.SYSTEM)
        _remindEnabled.value = prefs.getBoolean(KEY_REMIND, true)
    }

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun setRemindEnabled(enabled: Boolean) {
        _remindEnabled.value = enabled
        prefs.edit().putBoolean(KEY_REMIND, enabled).apply()
    }
}
