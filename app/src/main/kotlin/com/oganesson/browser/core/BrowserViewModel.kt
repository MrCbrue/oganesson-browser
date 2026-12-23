package com.oganesson.browser.core

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oganesson.browser.data.Bookmark
import com.oganesson.browser.data.BookmarkJsonCodec
import com.oganesson.browser.data.BrowserPreferences
import com.oganesson.browser.data.BrowserSettings
import com.oganesson.browser.data.DownloadRecord
import com.oganesson.browser.data.DownloadStatus
import com.oganesson.browser.data.HistoryEntry
import com.oganesson.browser.data.OganessonDatabase
import com.oganesson.browser.data.SavedTab
import com.oganesson.browser.data.ShieldStats
import com.oganesson.browser.data.SpeedDialShortcut
import com.oganesson.browser.downloads.OganessonDownloader
import com.oganesson.browser.shields.AdTrackerBlocker
import com.oganesson.browser.tor.EmbeddedTorManager
import com.oganesson.browser.tor.EmbeddedTorState
import com.oganesson.browser.ui.theme.ThemeMode
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession

data class NavigationCommand(
  val tabId: String,
  val url: String,
  val token: Long = System.nanoTime(),
)

data class BrowserUiState(
  val settings: BrowserSettings = BrowserSettings(),
  val shieldStats: ShieldStats = ShieldStats(),
  val torStatus: TorStatus = TorStatus.Off,
  val tabs: List<BrowserTab> = listOf(BrowserTab()),
  val activeTabId: String = "",
  val destination: AppDestination = AppDestination.BROWSER,
  val isOmniboxFocused: Boolean = false,
  val omniboxInput: String = "",
  val suggestions: List<OmniboxSuggestion> = emptyList(),
  val bookmarks: List<Bookmark> = emptyList(),
  val history: List<HistoryEntry> = emptyList(),
  val downloads: List<DownloadRecord> = emptyList(),
  val shortcuts: List<SpeedDialShortcut> = emptyList(),
  val shieldDisabledHosts: Set<String> = emptySet(),
  val findInPage: FindInPageState = FindInPageState(),
  val readerArticle: ReaderArticle? = null,
  val showPageInfoSheet: Boolean = false,
  val showTorSheet: Boolean = false,
  val showClearDataDialog: Boolean = false,
  val contextMenuTarget: ContextMenuTarget? = null,
  val activeWebDialog: WebDialogRequest? = null,
  val pendingNavigation: NavigationCommand? = null,
  val reloadToken: Int = 0,
  val stopToken: Int = 0,
  val goBackToken: Int = 0,
  val goForwardToken: Int = 0,
  val statusMessage: String? = null,
  val lastClosedTab: BrowserTab? = null,
  val thumbnailVersion: Int = 0,
) {
  val activeTab: BrowserTab
    get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

  val normalTabs: List<BrowserTab>
    get() = tabs.filter { !it.isIncognito }

  val incognitoTabs: List<BrowserTab>
    get() = tabs.filter { it.isIncognito }

  val isActivePageBookmarked: Boolean
    get() = !activeTab.isNewTabPage && bookmarks.any { it.url == activeTab.url }

  val currentSearchEngine: SearchEngine
    get() = SearchEngines.byId(settings.searchEngineId)

  val shouldBlockNavigation: Boolean
    get() = settings.torEnabled && torStatus !is TorStatus.Active && !activeTab.isNewTabPage
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
  val database = OganessonDatabase(application)
  val prefs = BrowserPreferences(application)
  val shields = AdTrackerBlocker()

  private val _uiState = MutableStateFlow(createInitialState())
  val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

  val enginePool = GeckoEnginePool(
    context = application,
    initialSettings = _uiState.value.settings,
    onShieldsBlockedFromExtension = { pageHost ->
      val normalized = pageHost.trim().lowercase().removePrefix("www.")
      val matchedTabId = if (normalized.isNotEmpty()) {
        _uiState.value.tabs.firstOrNull { UrlUtils.displayHost(it.url) == normalized }?.id
      } else {
        null
      }
      onTrackerBlocked(matchedTabId ?: _uiState.value.activeTab.id)
    },
    onReaderResultFromExtension = { article -> onReaderArticleExtracted(article) },
  )

  private val torManager = EmbeddedTorManager(application)
  private val downloader = OganessonDownloader(application, database) {
    refreshDownloads()
  }

  private var pendingStatDelta = 0L

  init {
    viewModelScope.launch(Dispatchers.IO) {
      shields.loadFromContext(application)
      val disabledHosts = database.getShieldDisabledHosts()
      shields.setAllowlistedHosts(disabledHosts)
      val bookmarks = database.getBookmarks()
      val history = database.getHistory()
      val downloads = database.getDownloads()
      val shortcuts = database.getShortcuts()
      val savedTabs = if (_uiState.value.settings.restoreTabsOnLaunch) {
        database.getSavedTabs()
      } else {
        emptyList()
      }

      withContext(Dispatchers.Main) {
        enginePool.updateShieldsConfig(
          enabled = _uiState.value.settings.shieldsEnabled,
          blockedDomains = shields.allBlockedDomains(),
          allowlistedHosts = disabledHosts,
        )
        _uiState.update { state ->
          val restoredTabs = if (savedTabs.isNotEmpty()) {
            savedTabs.map {
              BrowserTab(id = it.id, url = it.url, title = it.title, isIncognito = false)
            }
          } else {
            state.tabs
          }
          val activeId = savedTabs.firstOrNull { it.isActive }?.id
            ?: restoredTabs.first().id
          val activeTab = restoredTabs.firstOrNull { it.id == activeId } ?: restoredTabs.first()

          state.copy(
            tabs = restoredTabs,
            activeTabId = activeId,
            bookmarks = bookmarks,
            history = history,
            downloads = downloads,
            shortcuts = shortcuts,
            shieldDisabledHosts = disabledHosts,
            pendingNavigation = if (!activeTab.isNewTabPage && !state.settings.torEnabled) {
              NavigationCommand(activeTab.id, activeTab.url)
            } else {
              null
            },
          )
        }
      }
    }

    observeEmbeddedTorState()

    if (_uiState.value.settings.torEnabled) {
      torManager.start()
    }
  }

  private fun createInitialState(): BrowserUiState {
    val initialSettings = prefs.loadSettings()
    val initialStats = prefs.loadShieldStats()
    val firstTab = BrowserTab()
    return BrowserUiState(
      settings = initialSettings,
      shieldStats = initialStats,
      tabs = listOf(firstTab),
      activeTabId = firstTab.id,
    )
  }

  private fun observeEmbeddedTorState() {
    viewModelScope.launch {
      torManager.state.collect { embedded ->
        when (embedded) {
          is EmbeddedTorState.Off -> {
            enginePool.setTorProxy(enabled = false, socksPort = 0, httpPort = 0)
            _uiState.update { it.copy(torStatus = TorStatus.Off) }
          }
          is EmbeddedTorState.Starting -> {
            enginePool.setTorFailClosed()
            _uiState.update {
              it.copy(
                torStatus = TorStatus.Bootstrapping(
                  progress = embedded.progress,
                  summary = embedded.summary,
                  logLines = embedded.logLines,
                )
              )
            }
          }
          is EmbeddedTorState.Connected -> {
            enginePool.setTorProxy(
              enabled = true,
              socksPort = embedded.socksPort,
              httpPort = embedded.httpTunnelPort,
            )
            _uiState.update { state ->
              val wasActive = state.torStatus is TorStatus.Active
              val tab = state.activeTab
              state.copy(
                torStatus = TorStatus.Active(
                  proxyRule = embedded.proxyRule,
                  socksPort = embedded.socksPort,
                  httpTunnelPort = embedded.httpTunnelPort,
                  logLines = embedded.logLines,
                ),
                pendingNavigation = if (!wasActive && !tab.isNewTabPage) {
                  NavigationCommand(tab.id, tab.url)
                } else {
                  state.pendingNavigation
                },
                statusMessage = if (!wasActive) "Built-in Tor connected" else state.statusMessage,
              )
            }
          }
          is EmbeddedTorState.Error -> {
            if (_uiState.value.settings.torEnabled) {
              enginePool.setTorFailClosed()
            }
            _uiState.update {
              it.copy(
                torStatus = TorStatus.Error(embedded.message, embedded.logLines),
                pendingNavigation = null,
              )
            }
          }
        }
      }
    }
  }

  // --- Navigation & Omnibox ---

  fun setDestination(destination: AppDestination) {
    if (destination == AppDestination.TAB_SWITCHER) {
      captureActiveTabSnapshot()
    }
    _uiState.update {
      it.copy(
        destination = destination,
        isOmniboxFocused = false,
        showPageInfoSheet = false,
        showTorSheet = false,
      )
    }
    if (destination == AppDestination.HISTORY) refreshHistory()
    if (destination == AppDestination.BOOKMARKS) refreshBookmarks()
    if (destination == AppDestination.DOWNLOADS) refreshDownloads()
  }

  fun openOmnibox() {
    val current = _uiState.value
    val prefill = if (current.activeTab.isNewTabPage) "" else current.activeTab.url
    val suggestions = TabManagerLogic.buildOmniboxSuggestions(
      rawQuery = prefill,
      bookmarks = current.bookmarks,
      history = current.history,
      searchEngine = current.currentSearchEngine,
    )
    _uiState.update {
      it.copy(
        isOmniboxFocused = true,
        omniboxInput = prefill,
        suggestions = suggestions,
      )
    }
  }

  fun closeOmnibox() {
    _uiState.update { it.copy(isOmniboxFocused = false) }
  }

  fun onOmniboxInputChanged(input: String) {
    val current = _uiState.value
    val suggestions = TabManagerLogic.buildOmniboxSuggestions(
      rawQuery = input,
      bookmarks = current.bookmarks,
      history = current.history,
      searchEngine = current.currentSearchEngine,
    )
    _uiState.update {
      it.copy(
        omniboxInput = input,
        suggestions = suggestions,
      )
    }
  }

  fun navigateToInput(rawInput: String, targetTabId: String = _uiState.value.activeTab.id) {
    val state = _uiState.value
    val normalized = UrlUtils.normalizeInput(rawInput, state.currentSearchEngine)
    val upgraded = UrlUtils.maybeUpgradeToHttps(normalized, state.settings.httpsOnlyMode)
    if (upgraded != normalized) {
      incrementHttpsUpgrades()
    }

    updateTab(targetTabId) { tab ->
      tab.copy(
        url = upgraded,
        title = if (upgraded == UrlUtils.NEW_TAB_URL) {
          if (tab.isIncognito) "Incognito Tab" else "New Tab"
        } else {
          UrlUtils.displayHost(upgraded).ifBlank { upgraded }
        },
        lastError = null,
        trackersBlockedOnPage = 0,
      )
    }

    val isInternal = UrlUtils.isInternalPage(upgraded)
    val blockedByTor = state.settings.torEnabled && state.torStatus !is TorStatus.Active && !isInternal
    _uiState.update {
      it.copy(
        destination = AppDestination.BROWSER,
        isOmniboxFocused = false,
        readerArticle = null,
        findInPage = FindInPageState(),
        pendingNavigation = if (!isInternal && !blockedByTor) {
          NavigationCommand(targetTabId, upgraded)
        } else {
          null
        },
        statusMessage = if (blockedByTor) {
          "Waiting for built-in Tor to finish connecting…"
        } else {
          it.statusMessage
        },
      )
    }
    persistTabsAsync()
  }

  fun navigateHome() {
    navigateToInput(UrlUtils.NEW_TAB_URL)
  }

  fun onPendingNavigationConsumed() {
    _uiState.update { it.copy(pendingNavigation = null) }
  }

  fun requestReload() {
    val state = _uiState.value
    if (state.activeTab.isNewTabPage) return
    if (state.shouldBlockNavigation) {
      retryTorConnection()
    } else {
      updateTab(state.activeTab.id) { it.copy(lastError = null, trackersBlockedOnPage = 0) }
      _uiState.update { it.copy(reloadToken = it.reloadToken + 1) }
    }
  }

  fun requestStop() {
    updateTab(_uiState.value.activeTab.id) { it.copy(isLoading = false) }
    _uiState.update { it.copy(stopToken = it.stopToken + 1) }
  }

  fun requestGoBack() {
    val tab = _uiState.value.activeTab
    if (tab.canGoBack) {
      _uiState.update { it.copy(goBackToken = it.goBackToken + 1) }
    } else if (!tab.isNewTabPage) {
      navigateHome()
    }
  }

  fun requestGoForward() {
    _uiState.update { it.copy(goForwardToken = it.goForwardToken + 1) }
  }

  // --- Multi-Tab & Incognito Management ---

  fun openNewTab(url: String = UrlUtils.NEW_TAB_URL, incognito: Boolean = false, select: Boolean = true) {
    captureActiveTabSnapshot()
    val state = _uiState.value
    val normalized = if (url == UrlUtils.NEW_TAB_URL) {
      UrlUtils.NEW_TAB_URL
    } else {
      UrlUtils.maybeUpgradeToHttps(
        UrlUtils.normalizeInput(url, state.currentSearchEngine),
        state.settings.httpsOnlyMode,
      )
    }

    val newTab = BrowserTab(
      url = normalized,
      title = if (normalized == UrlUtils.NEW_TAB_URL) {
        if (incognito) "Incognito Tab" else "New Tab"
      } else {
        UrlUtils.displayHost(normalized).ifBlank { normalized }
      },
      isIncognito = incognito,
    )

    val blockedByTor =
      state.settings.torEnabled && state.torStatus !is TorStatus.Active && !newTab.isNewTabPage

    _uiState.update { s ->
      s.copy(
        tabs = s.tabs + newTab,
        activeTabId = if (select) newTab.id else s.activeTabId,
        destination = if (select) AppDestination.BROWSER else s.destination,
        isOmniboxFocused = false,
        readerArticle = if (select) null else s.readerArticle,
        findInPage = if (select) FindInPageState() else s.findInPage,
        pendingNavigation = if (select && !newTab.isNewTabPage && !blockedByTor) {
          NavigationCommand(newTab.id, newTab.url)
        } else {
          s.pendingNavigation
        },
        statusMessage = if (!select) "Opened in background tab" else s.statusMessage,
      )
    }
    persistTabsAsync()
  }

  fun selectTab(tabId: String) {
    val current = _uiState.value
    if (current.activeTabId != tabId) {
      captureActiveTabSnapshot()
    }
    val target = current.tabs.firstOrNull { it.id == tabId } ?: return
    val needsInitialLoad = !target.isNewTabPage && enginePool.getSession(target.id) == null
    val blockedByTor = current.settings.torEnabled && current.torStatus !is TorStatus.Active

    _uiState.update {
      it.copy(
        activeTabId = target.id,
        destination = AppDestination.BROWSER,
        isOmniboxFocused = false,
        readerArticle = null,
        findInPage = FindInPageState(),
        pendingNavigation = if (needsInitialLoad && !blockedByTor) {
          NavigationCommand(target.id, target.url)
        } else {
          null
        },
      )
    }
    persistTabsAsync()
  }

  fun closeTab(tabId: String) {
    val current = _uiState.value
    val result = TabManagerLogic.closeTab(current.tabs, current.activeTabId, tabId)
    enginePool.destroyTab(tabId)

    val newActive = result.tabs.firstOrNull { it.id == result.activeTabId } ?: result.tabs.first()
    val needsInitialLoad = !newActive.isNewTabPage && enginePool.getSession(newActive.id) == null
    val blockedByTor = current.settings.torEnabled && current.torStatus !is TorStatus.Active

    _uiState.update {
      it.copy(
        tabs = result.tabs,
        activeTabId = result.activeTabId,
        lastClosedTab = result.closedTab?.takeIf { c -> !c.isIncognito && !c.isNewTabPage },
        statusMessage = if (result.closedTab != null && !result.closedTab.isIncognito && !result.closedTab.isNewTabPage) {
          "Closed \"${result.closedTab.displayTitle}\""
        } else {
          it.statusMessage
        },
        pendingNavigation = if (needsInitialLoad && !blockedByTor) {
          NavigationCommand(newActive.id, newActive.url)
        } else {
          null
        },
      )
    }
    persistTabsAsync()
  }

  fun undoCloseTab() {
    val closed = _uiState.value.lastClosedTab ?: return
    _uiState.update { it.copy(lastClosedTab = null) }
    openNewTab(url = closed.url, incognito = false, select = true)
  }

  fun closeAllTabs(incognitoOnly: Boolean) {
    val current = _uiState.value
    val toClose = current.tabs.filter { it.isIncognito == incognitoOnly }
    toClose.forEach { enginePool.destroyTab(it.id) }
    val remaining = current.tabs.filterNot { it.isIncognito == incognitoOnly }
    val finalTabs = remaining.ifEmpty { listOf(BrowserTab(isIncognito = false)) }
    val nextActive = if (finalTabs.any { it.id == current.activeTabId }) {
      current.activeTabId
    } else {
      finalTabs.first().id
    }
    _uiState.update {
      it.copy(
        tabs = finalTabs,
        activeTabId = nextActive,
        statusMessage = if (incognitoOnly) {
          "Closed all Incognito tabs and cleared private session"
        } else {
          "Closed all normal tabs"
        },
      )
    }
    persistTabsAsync()
  }

  fun toggleDesktopMode() {
    val tab = _uiState.value.activeTab
    val nextDesktop = !tab.isDesktopMode
    updateTab(tab.id) { it.copy(isDesktopMode = nextDesktop) }
    val updatedTab = _uiState.value.activeTab
    enginePool.getSession(tab.id)?.let { session ->
      enginePool.applySessionSettings(session, updatedTab, _uiState.value.settings)
      if (!updatedTab.isNewTabPage) session.reload()
    }
    _uiState.update {
      it.copy(
        statusMessage = if (nextDesktop) "Desktop site enabled" else "Mobile site enabled"
      )
    }
  }

  fun duplicateTab(tabId: String) {
    val source = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
    openNewTab(url = source.url, incognito = source.isIncognito, select = true)
  }

  fun captureActiveTabSnapshot() {
    val tab = _uiState.value.activeTab
    // Never capture pixel snapshots of Incognito tabs to prevent visual data leaks
    if (!tab.isNewTabPage && !tab.isIncognito) {
      enginePool.captureThumbnail(tab.id) {
        _uiState.update { it.copy(thumbnailVersion = it.thumbnailVersion + 1) }
      }
    }
  }

  // --- GeckoSession Callbacks ---

  fun onLocationChanged(tabId: String, url: String) {
    updateTab(tabId) {
      it.copy(
        url = url,
        lastError = null,
      )
    }
  }

  fun onPageStarted(tabId: String, url: String) {
    updateTab(tabId) {
      it.copy(
        url = url,
        isLoading = true,
        progress = 12,
        lastError = null,
        trackersBlockedOnPage = 0,
      )
    }
  }

  fun onPageFinished(tabId: String, url: String, success: Boolean) {
    val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
    val finalUrl = if (url.isNotBlank() && !UrlUtils.isInternalPage(url)) url else tab.url
    val cleanTitle = tab.title.ifBlank { UrlUtils.displayHost(finalUrl).ifBlank { finalUrl } }
    updateTab(tabId) {
      it.copy(
        url = finalUrl,
        title = cleanTitle,
        isLoading = false,
        progress = 100,
      )
    }

    val settings = _uiState.value.settings
    val skipHistoryForTor =
      (settings.torEnabled && settings.pauseHistoryInTor) || UrlUtils.isOnionUrl(finalUrl)
    if (success && !tab.isIncognito && !skipHistoryForTor && !UrlUtils.isInternalPage(finalUrl)) {
      viewModelScope.launch(Dispatchers.IO) {
        database.recordVisit(finalUrl, cleanTitle)
        val updated = database.getHistory()
        withContext(Dispatchers.Main) {
          _uiState.update { it.copy(history = updated) }
        }
      }
      persistTabsAsync()
    }
    flushShieldStats()
  }

  fun onProgressChanged(tabId: String, progress: Int) {
    updateTab(tabId) {
      it.copy(
        progress = progress,
        isLoading = progress in 1..99,
      )
    }
  }

  fun onTitleReceived(tabId: String, title: String) {
    updateTab(tabId) { it.copy(title = title) }
  }

  fun onNavigationStateChanged(tabId: String, canGoBack: Boolean?, canGoForward: Boolean?) {
    updateTab(tabId) {
      it.copy(
        canGoBack = canGoBack ?: it.canGoBack,
        canGoForward = canGoForward ?: it.canGoForward,
      )
    }
  }

  fun onSecurityChanged(tabId: String, sslSummary: String?) {
    updateTab(tabId) { it.copy(sslSummary = sslSummary) }
  }

  fun onPageError(tabId: String, description: String) {
    updateTab(tabId) {
      it.copy(
        isLoading = false,
        lastError = description,
      )
    }
  }

  fun onTrackerBlocked(tabId: String) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      pendingStatDelta += 1L
      updateTab(tabId) { it.copy(trackersBlockedOnPage = it.trackersBlockedOnPage + 1) }
      _uiState.update {
        it.copy(
          shieldStats = it.shieldStats.copy(
            totalTrackersBlocked = it.shieldStats.totalTrackersBlocked + 1L
          )
        )
      }
    }
  }

  private fun incrementHttpsUpgrades() {
    _uiState.update {
      val next = it.shieldStats.copy(totalHttpsUpgrades = it.shieldStats.totalHttpsUpgrades + 1L)
      prefs.saveShieldStats(next)
      it.copy(shieldStats = next)
    }
  }

  private fun flushShieldStats() {
    if (pendingStatDelta > 0L) {
      pendingStatDelta = 0L
      prefs.saveShieldStats(_uiState.value.shieldStats)
    }
  }

  // --- Embedded Tor Controls ---

  fun setTorEnabled(enabled: Boolean) {
    updateSettings { it.copy(torEnabled = enabled) }
    if (enabled) {
      viewModelScope.launch { enginePool.setTorFailClosed() }
      torManager.start()
    } else {
      viewModelScope.launch {
        torManager.stop()
        enginePool.setTorProxy(enabled = false, socksPort = 0, httpPort = 0)
        if (_uiState.value.settings.clearCookiesOnTorOff) {
          enginePool.clearStorage(clearCookies = true, clearCache = false)
        }
        val tab = _uiState.value.activeTab
        _uiState.update {
          it.copy(
            torStatus = TorStatus.Off,
            statusMessage = "Built-in Tor disabled (direct connection)",
            pendingNavigation = if (!tab.isNewTabPage) NavigationCommand(tab.id, tab.url) else null,
          )
        }
      }
    }
  }

  fun retryTorConnection() {
    if (_uiState.value.settings.torEnabled) {
      torManager.stop()
      torManager.start()
    }
  }

  fun requestNewTorCircuit() {
    viewModelScope.launch {
      val result = torManager.requestNewCircuit()
      _uiState.update {
        it.copy(
          statusMessage = if (result.isSuccess) {
            "Switched to a new Tor circuit."
          } else {
            "Connect built-in Tor first to request a new circuit."
          }
        )
      }
    }
  }

  /**
   * Tor Browser-style New Identity: rotates the Tor circuit (NEWNYM), wipes cookies/caches,
   * closes all open tabs, and opens a clean Start Page.
   */
  fun requestNewTorIdentity() {
    viewModelScope.launch {
      val currentTabs = _uiState.value.tabs
      currentTabs.forEach { enginePool.destroyTab(it.id) }
      enginePool.clearStorage(clearCookies = true, clearCache = true)
      val circuitResult = torManager.requestNewCircuit()
      val freshTab = BrowserTab(isIncognito = false)
      _uiState.update {
        it.copy(
          tabs = listOf(freshTab),
          activeTabId = freshTab.id,
          destination = AppDestination.BROWSER,
          showTorSheet = false,
          readerArticle = null,
          findInPage = FindInPageState(),
          lastClosedTab = null,
          pendingNavigation = null,
          statusMessage = if (circuitResult.isSuccess) {
            "New Tor identity ready — tabs, cookies & cache cleared"
          } else {
            "Tabs, cookies & cache cleared"
          },
        )
      }
      persistTabsAsync()
    }
  }

  fun setShowTorSheet(show: Boolean) {
    _uiState.update { it.copy(showTorSheet = show) }
  }

  fun setShowPageInfoSheet(show: Boolean) {
    _uiState.update { it.copy(showPageInfoSheet = show) }
  }

  // --- Shields Per-Site & Global ---

  fun toggleSiteShields(host: String) {
    val currentlyEnabled = shields.isShieldsEnabledForSite(host, _uiState.value.settings.shieldsEnabled)
    val nextEnabled = !currentlyEnabled
    shields.setSiteShieldsEnabled(host, nextEnabled)
    viewModelScope.launch(Dispatchers.IO) {
      database.setSiteShieldsEnabled(host, nextEnabled)
      val disabled = database.getShieldDisabledHosts()
      withContext(Dispatchers.Main) {
        enginePool.updateShieldsConfig(
          enabled = _uiState.value.settings.shieldsEnabled,
          blockedDomains = shields.allBlockedDomains(),
          allowlistedHosts = disabled,
        )
        _uiState.update {
          it.copy(
            shieldDisabledHosts = disabled,
            statusMessage = if (nextEnabled) "Shields enabled for $host" else "Shields paused for $host",
          )
        }
        requestReload()
      }
    }
  }

  // --- Bookmarks, History, Shortcuts, Downloads, PDF ---

  fun toggleBookmarkForActiveTab() {
    val tab = _uiState.value.activeTab
    if (tab.isNewTabPage) return
    val already = _uiState.value.isActivePageBookmarked
    viewModelScope.launch(Dispatchers.IO) {
      if (already) {
        database.deleteBookmarkByUrl(tab.url)
      } else {
        database.upsertBookmark(Bookmark(title = tab.displayTitle, url = tab.url))
      }
      val all = database.getBookmarks()
      withContext(Dispatchers.Main) {
        _uiState.update {
          it.copy(
            bookmarks = all,
            statusMessage = if (already) "Bookmark removed" else "Bookmarked \"${tab.displayTitle}\"",
          )
        }
      }
    }
  }

  fun saveBookmark(bookmark: Bookmark) {
    viewModelScope.launch(Dispatchers.IO) {
      database.upsertBookmark(bookmark)
      val all = database.getBookmarks()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(bookmarks = all, statusMessage = "Bookmark saved") }
      }
    }
  }

  fun deleteBookmark(id: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      database.deleteBookmarkById(id)
      val all = database.getBookmarks()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(bookmarks = all, statusMessage = "Bookmark deleted") }
      }
    }
  }

  fun exportBookmarksJson(): String = BookmarkJsonCodec.encode(_uiState.value.bookmarks)

  fun importBookmarksJson(json: String) {
    val parsed = BookmarkJsonCodec.decode(json)
    if (parsed.isFailure) {
      _uiState.update { it.copy(statusMessage = "Invalid bookmarks JSON") }
      return
    }
    val imported = parsed.getOrDefault(emptyList())
    viewModelScope.launch(Dispatchers.IO) {
      imported.forEach { database.upsertBookmark(it) }
      val all = database.getBookmarks()
      withContext(Dispatchers.Main) {
        _uiState.update {
          it.copy(
            bookmarks = all,
            statusMessage = "Imported ${imported.size} bookmark(s)",
          )
        }
      }
    }
  }

  fun deleteHistoryEntry(id: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      database.deleteHistoryEntry(id)
      val all = database.getHistory()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(history = all) }
      }
    }
  }

  fun addSpeedDialShortcut(title: String, rawUrl: String) {
    val url = UrlUtils.normalizeInput(rawUrl, _uiState.value.currentSearchEngine)
    viewModelScope.launch(Dispatchers.IO) {
      database.addShortcut(title, url)
      val all = database.getShortcuts()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(shortcuts = all, statusMessage = "Added shortcut") }
      }
    }
  }

  fun deleteSpeedDialShortcut(id: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      database.deleteShortcut(id)
      val all = database.getShortcuts()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(shortcuts = all, statusMessage = "Removed shortcut") }
      }
    }
  }

  fun startDownload(
    url: String,
    userAgent: String? = null,
    contentDisposition: String? = null,
    mimeType: String? = null,
  ) {
    val state = _uiState.value
    if (state.settings.torEnabled && state.torStatus !is TorStatus.Active) {
      _uiState.update {
        it.copy(statusMessage = "Download paused — wait for built-in Tor to connect first.")
      }
      return
    }
    val torActive = state.torStatus as? TorStatus.Active
    val record = downloader.enqueue(
      url = url,
      userAgent = userAgent,
      contentDisposition = contentDisposition,
      mimeType = mimeType,
      cookieHeader = null,
      torHttpTunnelPort = torActive?.httpTunnelPort,
      torSocksPort = torActive?.socksPort,
      torActive = torActive != null,
    )
    _uiState.update {
      val via = if (record.routedViaTor) " via Tor" else ""
      it.copy(statusMessage = "Downloading ${record.fileName}$via…")
    }
  }

  fun saveActivePageAsPdf() {
    val tab = _uiState.value.activeTab
    if (tab.isNewTabPage) return
    val safeName = tab.displayTitle
      .replace(Regex("""[\\/:*?"<>|]"""), "_")
      .trim()
      .ifBlank { "Oganesson_Page" }
      .take(60) + ".pdf"

    _uiState.update { it.copy(statusMessage = "Saving PDF…") }
    enginePool.saveSessionAsPdf(tab.id) { inputStream ->
      if (inputStream == null) {
        _uiState.update { it.copy(statusMessage = "Could not generate PDF for this page") }
        return@saveSessionAsPdf
      }
      viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching {
          val app = getApplication<Application>()
          val bytes: Long
          val uriString: String?
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
              put(MediaStore.Downloads.DISPLAY_NAME, safeName)
              put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
              put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Oganesson")
              put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
              ?: error("Could not create PDF file")
            bytes = inputStream.use { inp ->
              app.contentResolver.openOutputStream(uri)!!.use { out -> inp.copyTo(out) }
            }
            app.contentResolver.update(
              uri,
              ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
              null,
              null,
            )
            uriString = uri.toString()
          } else {
            @Suppress("DEPRECATION")
            val dir = File(
              Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
              "Oganesson",
            ).apply { mkdirs() }
            val file = File(dir, safeName)
            bytes = inputStream.use { inp ->
              FileOutputStream(file).use { out -> inp.copyTo(out) }
            }
            uriString = FileProvider.getUriForFile(
              app,
              "${app.packageName}.fileprovider",
              file,
            ).toString()
          }
          database.insertDownload(
            DownloadRecord(
              fileName = safeName,
              url = tab.url,
              mimeType = "application/pdf",
              totalBytes = bytes,
              downloadedBytes = bytes,
              status = DownloadStatus.COMPLETED,
              localUri = uriString,
              routedViaTor = _uiState.value.torStatus is TorStatus.Active,
            )
          )
        }
        val list = database.getDownloads()
        withContext(Dispatchers.Main) {
          _uiState.update {
            it.copy(
              downloads = list,
              statusMessage = if (result.isSuccess) "Saved $safeName to Downloads/Oganesson"
              else "PDF export failed",
            )
          }
        }
      }
    }
  }

  fun cancelDownload(id: Long) = downloader.cancel(id)

  fun deleteDownload(id: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      database.deleteDownload(id)
      refreshDownloads()
    }
  }

  fun clearDownloadsList() {
    viewModelScope.launch(Dispatchers.IO) {
      database.clearDownloads()
      refreshDownloads()
    }
  }

  // --- Find in Page, Reader Mode, Dialogs ---

  fun openFindInPage() {
    _uiState.update {
      it.copy(findInPage = FindInPageState(isActive = true, query = ""))
    }
  }

  fun closeFindInPage() {
    enginePool.getSession(_uiState.value.activeTab.id)?.finder?.clear()
    _uiState.update { it.copy(findInPage = FindInPageState()) }
  }

  fun onFindQueryChanged(query: String) {
    _uiState.update { it.copy(findInPage = it.findInPage.copy(query = query)) }
    val finder = enginePool.getSession(_uiState.value.activeTab.id)?.finder ?: return
    if (query.isBlank()) {
      finder.clear()
      _uiState.update { it.copy(findInPage = it.findInPage.copy(activeMatch = 0, totalMatches = 0)) }
    } else {
      finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
      finder.find(query, GeckoSession.FINDER_FIND_FORWARD).accept { res ->
        if (res != null) {
          _uiState.update {
            it.copy(
              findInPage = it.findInPage.copy(
                activeMatch = if (res.found) res.current else 0,
                totalMatches = res.total,
              )
            )
          }
        }
      }
    }
  }

  fun findNext(forward: Boolean) {
    val query = _uiState.value.findInPage.query
    if (query.isBlank()) return
    val finder = enginePool.getSession(_uiState.value.activeTab.id)?.finder ?: return
    val flags = if (forward) GeckoSession.FINDER_FIND_FORWARD else GeckoSession.FINDER_FIND_BACKWARDS
    finder.find(query, flags).accept { res ->
      if (res != null) {
        _uiState.update {
          it.copy(
            findInPage = it.findInPage.copy(
              activeMatch = if (res.found) res.current else 0,
              totalMatches = res.total,
            )
          )
        }
      }
    }
  }

  fun requestReaderMode() {
    if (_uiState.value.activeTab.isNewTabPage) return
    enginePool.requestReaderExtraction()
  }

  fun onReaderArticleExtracted(article: ReaderArticle?) {
    if (article == null) {
      _uiState.update { it.copy(statusMessage = "No readable article found on this page") }
    } else {
      _uiState.update { it.copy(readerArticle = article) }
    }
  }

  fun closeReaderMode() {
    _uiState.update { it.copy(readerArticle = null) }
  }

  fun showContextMenu(target: ContextMenuTarget?) {
    _uiState.update { it.copy(contextMenuTarget = target) }
  }

  fun showWebDialog(dialog: WebDialogRequest?) {
    _uiState.update { it.copy(activeWebDialog = dialog) }
  }

  fun setShowClearDataDialog(show: Boolean) {
    _uiState.update { it.copy(showClearDataDialog = show) }
  }

  fun performClearBrowsingData(request: ClearDataRequest) {
    val sinceMs = if (request.timeRange == ClearTimeRange.ALL_TIME) {
      0L
    } else {
      System.currentTimeMillis() - request.timeRange.durationMs
    }

    if (request.clearCookies || request.clearCache) {
      enginePool.clearStorage(
        clearCookies = request.clearCookies,
        clearCache = request.clearCache,
      )
    }

    viewModelScope.launch(Dispatchers.IO) {
      if (request.clearHistory) database.clearHistorySince(sinceMs)
      if (request.clearDownloads) database.clearDownloads()
      val history = database.getHistory()
      val downloads = database.getDownloads()
      withContext(Dispatchers.Main) {
        _uiState.update {
          it.copy(
            history = history,
            downloads = downloads,
            showClearDataDialog = false,
            statusMessage = "Cleared selected browsing data",
          )
        }
      }
    }
  }

  // --- Settings Updates ---

  fun setSearchEngine(id: String) = updateSettings { it.copy(searchEngineId = id) }
  fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
  fun setDynamicColor(enabled: Boolean) = updateSettings { it.copy(dynamicColor = enabled) }
  fun setWebDarkMode(enabled: Boolean) = updateSettings { it.copy(webDarkMode = enabled) }
  fun setShieldsEnabled(enabled: Boolean) = updateSettings { it.copy(shieldsEnabled = enabled) }
  fun setHttpsOnlyMode(enabled: Boolean) = updateSettings { it.copy(httpsOnlyMode = enabled) }
  fun setJavaScriptEnabled(enabled: Boolean) = updateSettings { it.copy(javaScriptEnabled = enabled) }
  fun setBlockThirdPartyCookies(enabled: Boolean) =
    updateSettings { it.copy(blockThirdPartyCookies = enabled) }
  fun setDoNotTrack(enabled: Boolean) = updateSettings { it.copy(doNotTrack = enabled) }
  fun setClearCookiesOnTorOff(enabled: Boolean) =
    updateSettings { it.copy(clearCookiesOnTorOff = enabled) }
  fun setPauseHistoryInTor(enabled: Boolean) =
    updateSettings { it.copy(pauseHistoryInTor = enabled) }
  fun setResistFingerprinting(enabled: Boolean) =
    updateSettings { it.copy(resistFingerprinting = enabled) }
  fun setBlockScreenshots(enabled: Boolean) =
    updateSettings { it.copy(blockScreenshots = enabled) }
  fun setRestoreTabsOnLaunch(enabled: Boolean) =
    updateSettings { it.copy(restoreTabsOnLaunch = enabled) }
  fun setTextZoom(zoom: Int) = updateSettings { it.copy(textZoom = zoom.coerceIn(75, 200)) }

  fun postMessage(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun onStatusMessageShown() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  // --- Internal Helpers ---

  private fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
    val updated = transform(_uiState.value.settings)
    prefs.saveSettings(updated)
    _uiState.update { it.copy(settings = updated) }
    enginePool.applyRuntimeAndSessionSettings(
      tabs = _uiState.value.tabs,
      settings = updated,
      shields = shields,
      allowlistedHosts = _uiState.value.shieldDisabledHosts,
    )
  }

  private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
    _uiState.update { state ->
      state.copy(
        tabs = state.tabs.map { if (it.id == tabId) transform(it) else it }
      )
    }
  }

  private fun persistTabsAsync() {
    val state = _uiState.value
    if (!state.settings.restoreTabsOnLaunch) return
    // Never persist .onion URLs to plaintext SQLite saved_tabs
    val normal = state.normalTabs
      .filterNot { UrlUtils.isOnionUrl(it.url) }
      .mapIndexed { idx, tab ->
        SavedTab(
          id = tab.id,
          url = tab.url,
          title = tab.displayTitle,
          position = idx,
          isActive = tab.id == state.activeTabId,
        )
      }
    viewModelScope.launch(Dispatchers.IO) {
      database.saveTabs(normal)
    }
  }

  private fun refreshBookmarks() {
    viewModelScope.launch(Dispatchers.IO) {
      val list = database.getBookmarks()
      withContext(Dispatchers.Main) { _uiState.update { it.copy(bookmarks = list) } }
    }
  }

  private fun refreshHistory() {
    viewModelScope.launch(Dispatchers.IO) {
      val list = database.getHistory()
      withContext(Dispatchers.Main) { _uiState.update { it.copy(history = list) } }
    }
  }

  private fun refreshDownloads() {
    viewModelScope.launch(Dispatchers.IO) {
      val list = database.getDownloads()
      withContext(Dispatchers.Main) { _uiState.update { it.copy(downloads = list) } }
    }
  }

  override fun onCleared() {
    flushShieldStats()
    persistTabsAsync()
    downloader.release()
    enginePool.destroyAll()
    torManager.release()
    super.onCleared()
  }
}
