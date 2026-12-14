package com.anyweb.gecko.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anyweb.gecko.data.db.UserAgentMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class DashboardSort {
    CUSTOM,
    RECENT,
    NAME,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val defaultUserAgent: UserAgentMode = UserAgentMode.DESKTOP,
    val defaultAllowExternalLinks: Boolean = true,
    val defaultPageZoomPercent: Int = 100,
    val dashboardSort: DashboardSort = DashboardSort.CUSTOM,
)

private val Context.settingsDataStore by preferencesDataStore(name = "anyweb_settings")

class AppPreferences(private val context: Context) {

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
            defaultUserAgent = prefs[KEY_DEFAULT_UA]
                ?.let { runCatching { UserAgentMode.valueOf(it) }.getOrNull() }
                ?.takeIf { it != UserAgentMode.CUSTOM }
                ?: UserAgentMode.DESKTOP,
            defaultAllowExternalLinks = prefs[KEY_DEFAULT_EXTERNAL_LINKS] ?: true,
            defaultPageZoomPercent = (prefs[KEY_DEFAULT_ZOOM] ?: 100).coerceIn(MIN_ZOOM, MAX_ZOOM),
            dashboardSort = prefs[KEY_DASHBOARD_SORT]
                ?.let { runCatching { DashboardSort.valueOf(it) }.getOrNull() }
                ?: DashboardSort.CUSTOM,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDefaultUserAgent(mode: UserAgentMode) {
        val safe = if (mode == UserAgentMode.CUSTOM) UserAgentMode.DESKTOP else mode
        context.settingsDataStore.edit { it[KEY_DEFAULT_UA] = safe.name }
    }

    suspend fun setDefaultAllowExternalLinks(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DEFAULT_EXTERNAL_LINKS] = enabled }
    }

    suspend fun setDefaultPageZoomPercent(percent: Int) {
        context.settingsDataStore.edit { it[KEY_DEFAULT_ZOOM] = percent.coerceIn(MIN_ZOOM, MAX_ZOOM) }
    }

    suspend fun setDashboardSort(sort: DashboardSort) {
        context.settingsDataStore.edit { it[KEY_DASHBOARD_SORT] = sort.name }
    }

    companion object {
        const val MIN_ZOOM = 50
        const val MAX_ZOOM = 200
        const val ZOOM_STEP = 5

        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_DEFAULT_UA = stringPreferencesKey("default_user_agent")
        private val KEY_DEFAULT_EXTERNAL_LINKS = booleanPreferencesKey("default_allow_external_links")
        private val KEY_DEFAULT_ZOOM = intPreferencesKey("default_page_zoom")
        private val KEY_DASHBOARD_SORT = stringPreferencesKey("dashboard_sort")
    }
}
