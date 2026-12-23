package com.oganesson.browser.data

import android.content.Context
import com.oganesson.browser.core.SearchEngines
import com.oganesson.browser.ui.theme.ThemeMode

class BrowserPreferences(context: Context) {
  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadSettings(): BrowserSettings {
    val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
    val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM)
    val searchId = prefs.getString(KEY_SEARCH_ENGINE, SearchEngines.DUCKDUCKGO.id)
      ?: SearchEngines.DUCKDUCKGO.id
    val zoom = prefs.getInt(KEY_TEXT_ZOOM, 100).coerceIn(75, 200)

    return BrowserSettings(
      torEnabled = prefs.getBoolean(KEY_TOR_ENABLED, BrowserSettings.DEFAULT_TOR_ENABLED),
      shieldsEnabled = prefs.getBoolean(KEY_SHIELDS_ENABLED, true),
      httpsOnlyMode = prefs.getBoolean(KEY_HTTPS_ONLY, false),
      javaScriptEnabled = prefs.getBoolean(KEY_JS_ENABLED, true),
      blockThirdPartyCookies = prefs.getBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, true),
      doNotTrack = prefs.getBoolean(KEY_DO_NOT_TRACK, true),
      clearCookiesOnTorOff = prefs.getBoolean(KEY_CLEAR_COOKIES_TOR_OFF, false),
      pauseHistoryInTor = prefs.getBoolean(KEY_PAUSE_HISTORY_IN_TOR, true),
      resistFingerprinting = prefs.getBoolean(KEY_RESIST_FINGERPRINTING, false),
      blockScreenshots = prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, false),
      restoreTabsOnLaunch = prefs.getBoolean(KEY_RESTORE_TABS, true),
      searchEngineId = searchId,
      themeMode = themeMode,
      dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
      webDarkMode = prefs.getBoolean(KEY_WEB_DARK_MODE, false),
      textZoom = zoom,
    )
  }

  fun saveSettings(settings: BrowserSettings) {
    prefs.edit()
      .putBoolean(KEY_TOR_ENABLED, settings.torEnabled)
      .putBoolean(KEY_SHIELDS_ENABLED, settings.shieldsEnabled)
      .putBoolean(KEY_HTTPS_ONLY, settings.httpsOnlyMode)
      .putBoolean(KEY_JS_ENABLED, settings.javaScriptEnabled)
      .putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, settings.blockThirdPartyCookies)
      .putBoolean(KEY_DO_NOT_TRACK, settings.doNotTrack)
      .putBoolean(KEY_CLEAR_COOKIES_TOR_OFF, settings.clearCookiesOnTorOff)
      .putBoolean(KEY_PAUSE_HISTORY_IN_TOR, settings.pauseHistoryInTor)
      .putBoolean(KEY_RESIST_FINGERPRINTING, settings.resistFingerprinting)
      .putBoolean(KEY_BLOCK_SCREENSHOTS, settings.blockScreenshots)
      .putBoolean(KEY_RESTORE_TABS, settings.restoreTabsOnLaunch)
      .putString(KEY_SEARCH_ENGINE, settings.searchEngineId)
      .putString(KEY_THEME_MODE, settings.themeMode.name)
      .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
      .putBoolean(KEY_WEB_DARK_MODE, settings.webDarkMode)
      .putInt(KEY_TEXT_ZOOM, settings.textZoom)
      .apply()
  }

  fun loadShieldStats(): ShieldStats {
    return ShieldStats(
      totalTrackersBlocked = prefs.getLong(KEY_TOTAL_BLOCKED, 0L),
      totalHttpsUpgrades = prefs.getLong(KEY_TOTAL_HTTPS_UPGRADES, 0L),
    )
  }

  fun saveShieldStats(stats: ShieldStats) {
    prefs.edit()
      .putLong(KEY_TOTAL_BLOCKED, stats.totalTrackersBlocked)
      .putLong(KEY_TOTAL_HTTPS_UPGRADES, stats.totalHttpsUpgrades)
      .apply()
  }

  companion object {
    private const val PREFS_NAME = "oganesson_prefs"
    private const val KEY_TOR_ENABLED = "tor_enabled"
    private const val KEY_SHIELDS_ENABLED = "shields_enabled"
    private const val KEY_HTTPS_ONLY = "https_only"
    private const val KEY_JS_ENABLED = "javascript_enabled"
    private const val KEY_BLOCK_THIRD_PARTY_COOKIES = "block_third_party_cookies"
    private const val KEY_DO_NOT_TRACK = "do_not_track"
    private const val KEY_CLEAR_COOKIES_TOR_OFF = "clear_cookies_on_tor_off"
    private const val KEY_PAUSE_HISTORY_IN_TOR = "pause_history_in_tor"
    private const val KEY_RESIST_FINGERPRINTING = "resist_fingerprinting"
    private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
    private const val KEY_RESTORE_TABS = "restore_tabs"
    private const val KEY_SEARCH_ENGINE = "search_engine_id"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    private const val KEY_WEB_DARK_MODE = "web_dark_mode"
    private const val KEY_TEXT_ZOOM = "text_zoom"
    private const val KEY_TOTAL_BLOCKED = "total_trackers_blocked"
    private const val KEY_TOTAL_HTTPS_UPGRADES = "total_https_upgrades"
  }
}
