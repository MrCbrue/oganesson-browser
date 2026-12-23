package com.oganesson.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oganesson.browser.R
import com.oganesson.browser.core.AppDestination
import com.oganesson.browser.core.BrowserViewModel
import com.oganesson.browser.core.FilePromptRequest
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.DownloadRecord
import com.oganesson.browser.ui.components.BrowserBottomBar
import com.oganesson.browser.ui.components.BrowserTopBar
import com.oganesson.browser.ui.components.ClearBrowsingDataDialog
import com.oganesson.browser.ui.components.GeckoBrowserHost
import com.oganesson.browser.ui.components.LinkContextMenuSheet
import com.oganesson.browser.ui.components.NewTabPage
import com.oganesson.browser.ui.components.OmniboxOverlay
import com.oganesson.browser.ui.components.PageInfoSheet
import com.oganesson.browser.ui.components.ReaderModeOverlay
import com.oganesson.browser.ui.components.TorBlockingOverlay
import com.oganesson.browser.ui.components.TorControlSheet
import com.oganesson.browser.ui.components.WebDialogHost
import com.oganesson.browser.ui.screens.BookmarksScreen
import com.oganesson.browser.ui.screens.DownloadsScreen
import com.oganesson.browser.ui.screens.HistoryScreen
import com.oganesson.browser.ui.screens.SettingsScreen
import com.oganesson.browser.ui.screens.TabSwitcherScreen
import com.oganesson.browser.ui.theme.OganessonTheme

@Composable
fun OganessonApp(
  viewModel: BrowserViewModel,
  onSetImmersiveFullscreen: (Boolean) -> Unit,
  onSetSecureWindow: (Boolean) -> Unit,
  onFilePrompt: (FilePromptRequest) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  var showOverflowMenu by remember { mutableStateOf(false) }
  var isFullScreenVideo by remember { mutableStateOf(false) }

  val activeTab = uiState.activeTab
  val activeHost = UrlUtils.extractHost(activeTab.url)
  val siteShieldsEnabled = viewModel.shields.isShieldsEnabledForSite(
    activeHost,
    uiState.settings.shieldsEnabled,
  )

  // Automatically protect Incognito tabs (and optional global privacy mode) with FLAG_SECURE
  val requireSecureWindow = activeTab.isIncognito || uiState.settings.blockScreenshots
  LaunchedEffect(requireSecureWindow) {
    onSetSecureWindow(requireSecureWindow)
  }

  // Snackbar notifications (with Undo action when a tab was just closed)
  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    val hasUndo = uiState.lastClosedTab != null && msg.startsWith("Closed ")
    val result = snackbarHostState.showSnackbar(
      message = msg,
      actionLabel = if (hasUndo) "Undo" else null,
      duration = SnackbarDuration.Short,
    )
    if (result == SnackbarResult.ActionPerformed && hasUndo) {
      viewModel.undoCloseTab()
    }
    viewModel.onStatusMessageShown()
  }

  // Trigger GeckoSession reload / stop / back / forward
  LaunchedEffect(uiState.reloadToken) {
    if (uiState.reloadToken > 0) viewModel.enginePool.getSession(activeTab.id)?.reload()
  }
  LaunchedEffect(uiState.stopToken) {
    if (uiState.stopToken > 0) viewModel.enginePool.getSession(activeTab.id)?.stop()
  }
  LaunchedEffect(uiState.goBackToken) {
    if (uiState.goBackToken > 0) viewModel.enginePool.getSession(activeTab.id)?.goBack()
  }
  LaunchedEffect(uiState.goForwardToken) {
    if (uiState.goForwardToken > 0) viewModel.enginePool.getSession(activeTab.id)?.goForward()
  }

  // Unified system Back handling
  BackHandler(
    enabled = isFullScreenVideo ||
      uiState.readerArticle != null ||
      uiState.findInPage.isActive ||
      uiState.isOmniboxFocused ||
      uiState.destination != AppDestination.BROWSER ||
      activeTab.canGoBack ||
      !activeTab.isNewTabPage
  ) {
    when {
      isFullScreenVideo -> {
        viewModel.enginePool.getSession(activeTab.id)?.exitFullScreen()
        isFullScreenVideo = false
        onSetImmersiveFullscreen(false)
      }
      uiState.readerArticle != null -> viewModel.closeReaderMode()
      uiState.findInPage.isActive -> viewModel.closeFindInPage()
      uiState.isOmniboxFocused -> viewModel.closeOmnibox()
      uiState.destination != AppDestination.BROWSER -> viewModel.setDestination(AppDestination.BROWSER)
      else -> viewModel.requestGoBack()
    }
  }

  fun copyToClipboard(text: String, label: String = "Link copied") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("Oganesson", text))
    viewModel.postMessage(label)
  }

  fun copyCleanUrl(url: String) {
    val cleaned = UrlUtils.stripTrackingParams(url)
    val label = if (cleaned != url) "Clean link copied (trackers stripped)" else "Link copied"
    copyToClipboard(cleaned, label)
  }

  fun shareText(text: String, subject: String? = null) {
    val cleaned = if (UrlUtils.isHttpOrHttps(text)) UrlUtils.stripTrackingParams(text) else text
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, cleaned)
      if (!subject.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    runCatching {
      context.startActivity(Intent.createChooser(intent, "Share via"))
    }
  }

  fun openDownload(record: DownloadRecord) {
    val uriStr = record.localUri ?: return
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(Uri.parse(uriStr), record.mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
      context.startActivity(intent)
    }.onFailure {
      viewModel.postMessage("No app found to open ${record.fileName}")
    }
  }

  OganessonTheme(
    themeMode = uiState.settings.themeMode,
    dynamicColor = uiState.settings.dynamicColor,
    isIncognito = activeTab.isIncognito && uiState.destination == AppDestination.BROWSER,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      when (uiState.destination) {
        AppDestination.TAB_SWITCHER -> {
          TabSwitcherScreen(
            normalTabs = uiState.normalTabs,
            incognitoTabs = uiState.incognitoTabs,
            activeTabId = uiState.activeTabId,
            initialShowIncognito = activeTab.isIncognito,
            enginePool = viewModel.enginePool,
            thumbnailVersion = uiState.thumbnailVersion,
            onSelectTab = viewModel::selectTab,
            onDuplicateTab = viewModel::duplicateTab,
            onCloseTab = viewModel::closeTab,
            onNewTab = { incognito -> viewModel.openNewTab(incognito = incognito) },
            onCloseAll = viewModel::closeAllTabs,
            onBack = { viewModel.setDestination(AppDestination.BROWSER) },
          )
        }

        AppDestination.BOOKMARKS -> {
          BookmarksScreen(
            bookmarks = uiState.bookmarks,
            onOpenUrl = { viewModel.navigateToInput(it) },
            onSaveBookmark = viewModel::saveBookmark,
            onDeleteBookmark = viewModel::deleteBookmark,
            onExportJson = {
              val json = viewModel.exportBookmarksJson()
              copyToClipboard(json, "Bookmarks JSON copied to clipboard")
              shareText(json, "Oganesson Bookmarks Backup")
            },
            onImportJson = viewModel::importBookmarksJson,
            onBack = { viewModel.setDestination(AppDestination.BROWSER) },
          )
        }

        AppDestination.HISTORY -> {
          HistoryScreen(
            history = uiState.history,
            onOpenUrl = { viewModel.navigateToInput(it) },
            onDeleteEntry = viewModel::deleteHistoryEntry,
            onClearHistory = { viewModel.setShowClearDataDialog(true) },
            onBack = { viewModel.setDestination(AppDestination.BROWSER) },
          )
        }

        AppDestination.DOWNLOADS -> {
          DownloadsScreen(
            downloads = uiState.downloads,
            onOpenDownload = ::openDownload,
            onCancelDownload = viewModel::cancelDownload,
            onDeleteDownload = viewModel::deleteDownload,
            onClearAll = viewModel::clearDownloadsList,
            onBack = { viewModel.setDestination(AppDestination.BROWSER) },
          )
        }

        AppDestination.SETTINGS -> {
          SettingsScreen(
            settings = uiState.settings,
            shieldStats = uiState.shieldStats,
            shieldsRuleCount = viewModel.shields.ruleCount(),
            shieldDisabledHosts = uiState.shieldDisabledHosts,
            onSelectSearchEngine = viewModel::setSearchEngine,
            onSetThemeMode = viewModel::setThemeMode,
            onSetDynamicColor = viewModel::setDynamicColor,
            onSetWebDarkMode = viewModel::setWebDarkMode,
            onSetShieldsEnabled = viewModel::setShieldsEnabled,
            onReenableSiteShields = viewModel::toggleSiteShields,
            onSetHttpsOnlyMode = viewModel::setHttpsOnlyMode,
            onSetJavaScriptEnabled = viewModel::setJavaScriptEnabled,
            onSetBlockThirdPartyCookies = viewModel::setBlockThirdPartyCookies,
            onSetDoNotTrack = viewModel::setDoNotTrack,
            onSetResistFingerprinting = viewModel::setResistFingerprinting,
            onSetBlockScreenshots = viewModel::setBlockScreenshots,
            onSetTorEnabled = viewModel::setTorEnabled,
            onSetClearCookiesOnTorOff = viewModel::setClearCookiesOnTorOff,
            onSetPauseHistoryInTor = viewModel::setPauseHistoryInTor,
            onSetRestoreTabsOnLaunch = viewModel::setRestoreTabsOnLaunch,
            onSetTextZoom = viewModel::setTextZoom,
            onOpenTorSheet = { viewModel.setShowTorSheet(true) },
            onOpenClearData = { viewModel.setShowClearDataDialog(true) },
            onBack = { viewModel.setDestination(AppDestination.BROWSER) },
          )
        }

        AppDestination.BROWSER -> {
          Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
              if (!isFullScreenVideo) {
                BrowserTopBar(
                  tab = activeTab,
                  torStatus = uiState.torStatus,
                  shieldsActiveOnPage = siteShieldsEnabled,
                  findInPage = uiState.findInPage,
                  onOmniboxClick = viewModel::openOmnibox,
                  onPageInfoClick = { viewModel.setShowPageInfoSheet(true) },
                  onReloadOrStop = {
                    if (activeTab.isLoading) viewModel.requestStop() else viewModel.requestReload()
                  },
                  onFindQueryChange = viewModel::onFindQueryChanged,
                  onFindPrev = { viewModel.findNext(false) },
                  onFindNext = { viewModel.findNext(true) },
                  onCloseFind = viewModel::closeFindInPage,
                )
              }
            },
            bottomBar = {
              if (!isFullScreenVideo) {
                BrowserBottomBar(
                  canGoBack = activeTab.canGoBack,
                  canGoForward = activeTab.canGoForward,
                  tabCount = if (activeTab.isIncognito) uiState.incognitoTabs.size else uiState.normalTabs.size,
                  isIncognito = activeTab.isIncognito,
                  torEnabled = uiState.settings.torEnabled,
                  torStatus = uiState.torStatus,
                  showMenu = showOverflowMenu,
                  isBookmarked = uiState.isActivePageBookmarked,
                  isDesktopMode = activeTab.isDesktopMode,
                  isNewTabPage = activeTab.isNewTabPage,
                  onBack = viewModel::requestGoBack,
                  onForward = viewModel::requestGoForward,
                  onHome = viewModel::navigateHome,
                  onToggleTor = { viewModel.setTorEnabled(!uiState.settings.torEnabled) },
                  onOpenTabs = { viewModel.setDestination(AppDestination.TAB_SWITCHER) },
                  onOpenMenu = { showOverflowMenu = true },
                  onDismissMenu = { showOverflowMenu = false },
                  onNewTab = { viewModel.openNewTab(incognito = false) },
                  onNewIncognitoTab = { viewModel.openNewTab(incognito = true) },
                  onToggleBookmark = viewModel::toggleBookmarkForActiveTab,
                  onShare = { shareText(activeTab.url, activeTab.displayTitle) },
                  onOpenTorSheet = { viewModel.setShowTorSheet(true) },
                  onOpenBookmarks = { viewModel.setDestination(AppDestination.BOOKMARKS) },
                  onOpenHistory = { viewModel.setDestination(AppDestination.HISTORY) },
                  onOpenDownloads = { viewModel.setDestination(AppDestination.DOWNLOADS) },
                  onOpenFindInPage = viewModel::openFindInPage,
                  onOpenReaderMode = viewModel::requestReaderMode,
                  onToggleDesktopMode = viewModel::toggleDesktopMode,
                  onPrintPage = viewModel::saveActivePageAsPdf,
                  onOpenClearData = { viewModel.setShowClearDataDialog(true) },
                  onOpenSettings = { viewModel.setDestination(AppDestination.SETTINGS) },
                )
              }
            },
          ) { innerPadding ->
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
            ) {
              if (activeTab.isNewTabPage) {
                NewTabPage(
                  isIncognito = activeTab.isIncognito,
                  searchEngine = uiState.currentSearchEngine,
                  shieldsEnabled = uiState.settings.shieldsEnabled,
                  shieldStats = uiState.shieldStats,
                  torEnabled = uiState.settings.torEnabled,
                  torStatus = uiState.torStatus,
                  shortcuts = uiState.shortcuts,
                  recentHistory = uiState.history,
                  onSearchClick = viewModel::openOmnibox,
                  onNavigate = { viewModel.navigateToInput(it) },
                  onToggleTor = { viewModel.setTorEnabled(!uiState.settings.torEnabled) },
                  onOpenTorSheet = { viewModel.setShowTorSheet(true) },
                  onAddShortcut = viewModel::addSpeedDialShortcut,
                  onDeleteShortcut = viewModel::deleteSpeedDialShortcut,
                )
              } else {
                GeckoBrowserHost(
                  tab = activeTab,
                  settings = uiState.settings,
                  enginePool = viewModel.enginePool,
                  shouldBlockNavigation = uiState.shouldBlockNavigation,
                  pendingNavigation = uiState.pendingNavigation,
                  onPendingNavigationConsumed = viewModel::onPendingNavigationConsumed,
                  onPageStarted = viewModel::onPageStarted,
                  onPageFinished = viewModel::onPageFinished,
                  onLocationChanged = viewModel::onLocationChanged,
                  onProgressChanged = viewModel::onProgressChanged,
                  onTitleReceived = viewModel::onTitleReceived,
                  onNavigationStateChanged = viewModel::onNavigationStateChanged,
                  onSecurityChanged = viewModel::onSecurityChanged,
                  onPageError = viewModel::onPageError,
                  onTrackerBlocked = viewModel::onTrackerBlocked,
                  onDownloadRequested = { url, disp, mime ->
                    viewModel.startDownload(url, null, disp, mime)
                  },
                  onLongPressTarget = { viewModel.showContextMenu(it) },
                  onWebDialog = { viewModel.showWebDialog(it) },
                  onFilePrompt = onFilePrompt,
                  onFullScreenChanged = { full ->
                    isFullScreenVideo = full
                    onSetImmersiveFullscreen(full)
                  },
                  onNewWindowRequested = { url, incognito ->
                    viewModel.openNewTab(url = url, incognito = incognito, select = true)
                  },
                )
              }

              // Fail-closed overlay while built-in Tor bootstraps or errors on a web page
              if (uiState.shouldBlockNavigation) {
                TorBlockingOverlay(
                  torStatus = uiState.torStatus,
                  onRetry = viewModel::retryTorConnection,
                  onTurnOffTor = { viewModel.setTorEnabled(false) },
                )
              } else if (activeTab.lastError != null && !activeTab.isNewTabPage) {
                PageErrorBanner(
                  message = activeTab.lastError,
                  isOnion = UrlUtils.isOnionUrl(activeTab.url),
                  torEnabled = uiState.settings.torEnabled,
                  onEnableTor = { viewModel.setTorEnabled(true) },
                  onRetry = viewModel::requestReload,
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
                )
              }
            }
          }
        }
      }

      // Full-focus Omnibox Overlay
      if (uiState.isOmniboxFocused) {
        OmniboxOverlay(
          input = uiState.omniboxInput,
          currentUrl = activeTab.url,
          searchEngine = uiState.currentSearchEngine,
          suggestions = uiState.suggestions,
          onInputChange = viewModel::onOmniboxInputChanged,
          onSubmit = { viewModel.navigateToInput(it) },
          onCopyUrl = { copyCleanUrl(it) },
          onShareUrl = { shareText(it, activeTab.displayTitle) },
          onDismiss = viewModel::closeOmnibox,
        )
      }

      // Distraction-free Reader Mode Overlay
      uiState.readerArticle?.let { article ->
        ReaderModeOverlay(
          article = article,
          onClose = viewModel::closeReaderMode,
        )
      }

      // Modal Sheets & Dialogs
      if (uiState.showPageInfoSheet) {
        PageInfoSheet(
          tab = activeTab,
          torStatus = uiState.torStatus,
          globalShieldsEnabled = uiState.settings.shieldsEnabled,
          siteShieldsEnabled = siteShieldsEnabled,
          javaScriptEnabled = uiState.settings.javaScriptEnabled,
          onToggleSiteShields = viewModel::toggleSiteShields,
          onToggleDesktopMode = viewModel::toggleDesktopMode,
          onToggleJavaScript = { viewModel.setJavaScriptEnabled(!uiState.settings.javaScriptEnabled) },
          onCopyUrl = { copyCleanUrl(it) },
          onShareUrl = { shareText(it, activeTab.displayTitle) },
          onOpenTorSheet = { viewModel.setShowTorSheet(true) },
          onDismiss = { viewModel.setShowPageInfoSheet(false) },
        )
      }

      if (uiState.showTorSheet) {
        TorControlSheet(
          torEnabled = uiState.settings.torEnabled,
          torStatus = uiState.torStatus,
          onSetTorEnabled = viewModel::setTorEnabled,
          onNewCircuit = viewModel::requestNewTorCircuit,
          onNewIdentity = viewModel::requestNewTorIdentity,
          onOpenTorCheck = { viewModel.navigateToInput(UrlUtils.TOR_CHECK_URL) },
          onOpenDuckDuckGoOnion = { viewModel.navigateToInput(UrlUtils.DUCKDUCKGO_ONION_URL) },
          onRetry = viewModel::retryTorConnection,
          onDismiss = { viewModel.setShowTorSheet(false) },
        )
      }

      uiState.contextMenuTarget?.let { target ->
        LinkContextMenuSheet(
          target = target,
          onOpenNewTab = { viewModel.openNewTab(url = it, incognito = false, select = false) },
          onOpenIncognitoTab = { viewModel.openNewTab(url = it, incognito = true, select = true) },
          onCopy = { copyCleanUrl(it) },
          onShare = { shareText(it) },
          onDownload = { viewModel.startDownload(it) },
          onDismiss = { viewModel.showContextMenu(null) },
        )
      }

      uiState.activeWebDialog?.let { dialog ->
        WebDialogHost(
          dialog = dialog,
          onDismiss = { viewModel.showWebDialog(null) },
        )
      }

      if (uiState.showClearDataDialog) {
        ClearBrowsingDataDialog(
          onDismiss = { viewModel.setShowClearDataDialog(false) },
          onConfirm = viewModel::performClearBrowsingData,
        )
      }
    }
  }
}

@Composable
private fun PageErrorBanner(
  message: String,
  isOnion: Boolean,
  torEnabled: Boolean,
  onEnableTor: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painterResource(R.drawable.ic_warning),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (isOnion && !torEnabled) {
            ".onion sites require Built-in Tor enabled"
          } else {
            message
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }
      if (isOnion && !torEnabled) {
        TextButton(onClick = onEnableTor) {
          Text("Enable Tor", color = MaterialTheme.colorScheme.onErrorContainer)
        }
      } else {
        TextButton(onClick = onRetry) {
          Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
        }
      }
    }
  }
}
