package com.oganesson.browser.data

import com.oganesson.browser.core.SearchEngines
import com.oganesson.browser.ui.theme.ThemeMode

data class BrowserSettings(
  val torEnabled: Boolean = DEFAULT_TOR_ENABLED,
  val shieldsEnabled: Boolean = true,
  val httpsOnlyMode: Boolean = false,
  val javaScriptEnabled: Boolean = true,
  val blockThirdPartyCookies: Boolean = true,
  val doNotTrack: Boolean = true,
  val clearCookiesOnTorOff: Boolean = false,
  val pauseHistoryInTor: Boolean = true,
  val resistFingerprinting: Boolean = false,
  val blockScreenshots: Boolean = false,
  val restoreTabsOnLaunch: Boolean = true,
  val searchEngineId: String = SearchEngines.DUCKDUCKGO.id,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val dynamicColor: Boolean = false,
  val webDarkMode: Boolean = false,
  val textZoom: Int = 100,
) {
  companion object {
    /** Built-in Tor is explicitly OFF by default. */
    const val DEFAULT_TOR_ENABLED = false
  }
}

data class ShieldStats(
  val totalTrackersBlocked: Long = 0L,
  val totalHttpsUpgrades: Long = 0L,
)

data class Bookmark(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val folder: String = "Bookmarks",
  val pinned: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

data class HistoryEntry(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val visitedAt: Long = System.currentTimeMillis(),
  val visitCount: Int = 1,
)

enum class DownloadStatus {
  IN_PROGRESS,
  COMPLETED,
  FAILED,
  CANCELLED,
}

data class DownloadRecord(
  val id: Long = 0L,
  val fileName: String,
  val url: String,
  val mimeType: String,
  val totalBytes: Long = -1L,
  val downloadedBytes: Long = 0L,
  val status: DownloadStatus = DownloadStatus.IN_PROGRESS,
  val localUri: String? = null,
  val errorMessage: String? = null,
  val routedViaTor: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

data class SavedTab(
  val id: String,
  val url: String,
  val title: String,
  val position: Int,
  val isActive: Boolean,
)

data class SpeedDialShortcut(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val badge: String,
  val accentArgb: Long,
)
