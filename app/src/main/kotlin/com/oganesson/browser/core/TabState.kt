package com.oganesson.browser.core

import java.util.UUID
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession

sealed interface TorStatus {
  data object Off : TorStatus
  data class Bootstrapping(
    val progress: Int,
    val summary: String,
    val logLines: List<String> = emptyList(),
  ) : TorStatus

  data class Active(
    val proxyRule: String,
    val socksPort: Int,
    val httpTunnelPort: Int,
    val logLines: List<String> = emptyList(),
  ) : TorStatus

  data class Error(
    val message: String,
    val logLines: List<String> = emptyList(),
  ) : TorStatus

  data object Unsupported : TorStatus
}

data class BrowserTab(
  val id: String = UUID.randomUUID().toString(),
  val url: String = UrlUtils.NEW_TAB_URL,
  val title: String = "New Tab",
  val isIncognito: Boolean = false,
  val isDesktopMode: Boolean = false,
  val isLoading: Boolean = false,
  val progress: Int = 0,
  val canGoBack: Boolean = false,
  val canGoForward: Boolean = false,
  val trackersBlockedOnPage: Int = 0,
  val lastError: String? = null,
  val sslSummary: String? = null,
) {
  val isNewTabPage: Boolean
    get() = url.equals(UrlUtils.NEW_TAB_URL, ignoreCase = true)

  val displayTitle: String
    get() = when {
      isNewTabPage -> if (isIncognito) "Incognito Tab" else "New Tab"
      title.isNotBlank() -> title
      else -> UrlUtils.displayHost(url).ifBlank { url }
    }
}

enum class AppDestination {
  BROWSER,
  TAB_SWITCHER,
  BOOKMARKS,
  HISTORY,
  DOWNLOADS,
  SETTINGS,
}

enum class SuggestionKind {
  BOOKMARK,
  HISTORY,
  URL,
  SEARCH,
}

data class OmniboxSuggestion(
  val title: String,
  val url: String,
  val kind: SuggestionKind,
)

data class FindInPageState(
  val isActive: Boolean = false,
  val query: String = "",
  val activeMatch: Int = 0,
  val totalMatches: Int = 0,
)

enum class ClearTimeRange(val label: String, val durationMs: Long) {
  LAST_HOUR("Last hour", 60L * 60L * 1000L),
  LAST_24_HOURS("Last 24 hours", 24L * 60L * 60L * 1000L),
  LAST_7_DAYS("Last 7 days", 7L * 24L * 60L * 60L * 1000L),
  ALL_TIME("All time", 0L),
}

data class ClearDataRequest(
  val clearHistory: Boolean = true,
  val clearCookies: Boolean = true,
  val clearCache: Boolean = true,
  val clearDownloads: Boolean = false,
  val timeRange: ClearTimeRange = ClearTimeRange.ALL_TIME,
)

data class ContextMenuTarget(
  val url: String,
  val isImage: Boolean,
)

sealed interface WebDialogRequest {
  data class JsAlert(
    val title: String,
    val message: String,
    val onConfirm: () -> Unit,
  ) : WebDialogRequest

  data class JsConfirm(
    val title: String,
    val message: String,
    val onResult: (confirmed: Boolean) -> Unit,
  ) : WebDialogRequest

  data class JsPrompt(
    val title: String,
    val message: String,
    val defaultValue: String,
    val onResult: (value: String?) -> Unit,
  ) : WebDialogRequest

  data class SitePermission(
    val origin: String,
    val label: String,
    val onResult: (granted: Boolean) -> Unit,
  ) : WebDialogRequest

  data class MediaPermission(
    val origin: String,
    val resources: List<String>,
    val videoSource: GeckoSession.PermissionDelegate.MediaSource?,
    val audioSource: GeckoSession.PermissionDelegate.MediaSource?,
    val callback: GeckoSession.PermissionDelegate.MediaCallback,
  ) : WebDialogRequest
}

data class FilePromptRequest(
  val prompt: GeckoSession.PromptDelegate.FilePrompt,
  val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
)
