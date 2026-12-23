package com.oganesson.browser.core

import android.content.Context
import android.graphics.Bitmap
import com.oganesson.browser.data.BrowserSettings
import com.oganesson.browser.shields.AdTrackerBlocker
import com.oganesson.browser.ui.theme.ThemeMode
import java.io.InputStream
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import kotlin.coroutines.resume

/**
 * Self-contained Mozilla GeckoView runtime and per-tab [GeckoSession] manager.
 *
 * Replaces Android System WebView completely:
 * - Zero dependency on Chrome / Android System WebView / Google Safe Browsing / Google Play Services.
 * - True native Gecko Private Browsing (`usePrivateMode(true)`).
 * - Built-in Tor SOCKS5 + remote DNS routing (`network.proxy.socks_remote_dns = true`, `network.dns.blockDotOnion = false`,
 *   WebRTC disabled during Tor) reinforced by the bundled `oganesson_core` WebExtension.
 */
class GeckoEnginePool(
  context: Context,
  initialSettings: BrowserSettings,
  private val onShieldsBlockedFromExtension: (pageHost: String) -> Unit,
  private val onReaderResultFromExtension: (ReaderArticle?) -> Unit,
) {
  private val appContext = context.applicationContext
  val runtime: GeckoRuntime = createRuntime(appContext, initialSettings)

  private val sessions = LinkedHashMap<String, GeckoSession>()
  private val thumbnails = LinkedHashMap<String, Bitmap>()
  private var currentView: GeckoView? = null
  private var extensionPort: WebExtension.Port? = null

  private var latestTorEnabled = false
  private var latestSocksPort = 0
  private var latestHttpPort = 0
  private var latestShieldsEnabled = initialSettings.shieldsEnabled
  private var latestBlockedDomains: List<String> = emptyList()
  private var latestAllowlistedHosts: List<String> = emptyList()
  private var readerRequestCounter = 0

  init {
    installCoreWebExtension()
    applyPrivacyHardeningPrefs(initialSettings)
    // Fail closed immediately if Tor is enabled on startup so no background traffic leaks direct
    if (initialSettings.torEnabled) {
      latestTorEnabled = true
      applyGeckoTorPrefs(enabled = true, socksPort = 1)
    } else {
      applyGeckoTorPrefs(enabled = false, socksPort = 0)
    }
  }

  private fun createRuntime(context: Context, settings: BrowserSettings): GeckoRuntime {
    val contentBlocking = ContentBlocking.Settings.Builder()
      // Disable Google Safe Browsing network lookups completely
      .safeBrowsing(ContentBlocking.SafeBrowsing.NONE)
      .antiTracking(
        if (settings.shieldsEnabled) ContentBlocking.AntiTracking.STRICT
        else ContentBlocking.AntiTracking.NONE
      )
      .enhancedTrackingProtectionLevel(
        if (settings.shieldsEnabled) ContentBlocking.EtpLevel.STRICT
        else ContentBlocking.EtpLevel.NONE
      )
      .cookieBehavior(
        if (settings.blockThirdPartyCookies) {
          ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
        } else {
          ContentBlocking.CookieBehavior.ACCEPT_ALL
        }
      )
      .cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
      .strictSocialTrackingProtection(settings.shieldsEnabled)
      .cookiePurging(true)
      .queryParameterStrippingEnabled(settings.shieldsEnabled)
      .queryParameterStrippingPrivateBrowsingEnabled(true)
      .build()

    val runtimeSettings = GeckoRuntimeSettings.Builder()
      .contentBlocking(contentBlocking)
      .javaScriptEnabled(settings.javaScriptEnabled)
      .globalPrivacyControlEnabled(settings.doNotTrack)
      .preferredColorScheme(mapColorScheme(settings))
      .allowInsecureConnections(
        if (settings.httpsOnlyMode) GeckoRuntimeSettings.HTTPS_ONLY
        else GeckoRuntimeSettings.ALLOW_ALL
      )
      .fontSizeFactor(settings.textZoom / 100f)
      .aboutConfigEnabled(false)
      .build()

    return GeckoRuntime.create(context, runtimeSettings)
  }

  private fun installCoreWebExtension() {
    val messageDelegate = object : WebExtension.MessageDelegate {
      override fun onConnect(port: WebExtension.Port) {
        extensionPort = port
        port.setDelegate(object : WebExtension.PortDelegate {
          override fun onPortMessage(message: Any, port: WebExtension.Port) {
            val json = message as? JSONObject ?: return
            when (json.optString("type")) {
              "ready" -> pushExtensionState()
              "blocked" -> onShieldsBlockedFromExtension(json.optString("pageHost"))
              "reader_result" -> {
                val articleObj = json.optJSONObject("article")
                onReaderResultFromExtension(ReaderModeExtractor.parseJsonObject(articleObj))
              }
            }
          }

          override fun onDisconnect(port: WebExtension.Port) {
            if (extensionPort === port) extensionPort = null
          }
        })
        pushExtensionState()
      }
    }

    runtime.webExtensionController
      .ensureBuiltIn(CORE_EXTENSION_URI, CORE_EXTENSION_ID)
      .accept { ext ->
        if (ext != null) {
          ext.setMessageDelegate(messageDelegate, CORE_NATIVE_APP)
          runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
        }
      }
  }

  fun attachView(view: GeckoView?) {
    currentView = view
  }

  fun getSession(tabId: String): GeckoSession? = sessions[tabId]

  fun getThumbnail(tabId: String): Bitmap? = thumbnails[tabId]

  fun getOrCreateSession(
    tab: BrowserTab,
    settings: BrowserSettings,
    configureDelegates: (GeckoSession) -> Unit,
  ): GeckoSession {
    sessions[tab.id]?.let { existing ->
      if (!existing.isOpen) existing.open(runtime)
      applySessionSettings(existing, tab, settings)
      return existing
    }

    val sessionSettings = GeckoSessionSettings.Builder()
      .usePrivateMode(tab.isIncognito)
      .useTrackingProtection(settings.shieldsEnabled)
      .allowJavascript(settings.javaScriptEnabled)
      .userAgentMode(
        if (tab.isDesktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
      )
      .viewportMode(
        if (tab.isDesktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
      )
      .build()

    val session = GeckoSession(sessionSettings)
    configureDelegates(session)
    session.open(runtime)
    sessions[tab.id] = session
    return session
  }

  fun setActiveSessionOnView(tabId: String, view: GeckoView) {
    val session = sessions[tabId] ?: return
    if (view.session !== session) {
      view.session?.let { previous ->
        previous.setActive(false)
        runtime.webExtensionController.setTabActive(previous, false)
        view.releaseSession()
      }
      view.setSession(session)
      session.setActive(true)
      runtime.webExtensionController.setTabActive(session, true)
    }
  }

  fun releaseViewSession() {
    currentView?.let { view ->
      view.session?.let { active ->
        active.setActive(false)
        runtime.webExtensionController.setTabActive(active, false)
        view.releaseSession()
      }
    }
  }

  fun applyRuntimeAndSessionSettings(
    tabs: List<BrowserTab>,
    settings: BrowserSettings,
    shields: AdTrackerBlocker,
    allowlistedHosts: Set<String>,
  ) {
    val rtSettings = runtime.settings
    rtSettings.javaScriptEnabled = settings.javaScriptEnabled
    rtSettings.setGlobalPrivacyControl(settings.doNotTrack)
    rtSettings.preferredColorScheme = mapColorScheme(settings)
    rtSettings.allowInsecureConnections =
      if (settings.httpsOnlyMode) GeckoRuntimeSettings.HTTPS_ONLY
      else GeckoRuntimeSettings.ALLOW_ALL
    rtSettings.fontSizeFactor = settings.textZoom / 100f

    rtSettings.contentBlocking.apply {
      setSafeBrowsing(ContentBlocking.SafeBrowsing.NONE)
      setAntiTracking(
        if (settings.shieldsEnabled) ContentBlocking.AntiTracking.STRICT
        else ContentBlocking.AntiTracking.NONE
      )
      setEnhancedTrackingProtectionLevel(
        if (settings.shieldsEnabled) ContentBlocking.EtpLevel.STRICT
        else ContentBlocking.EtpLevel.NONE
      )
      setCookieBehavior(
        if (settings.blockThirdPartyCookies) {
          ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
        } else {
          ContentBlocking.CookieBehavior.ACCEPT_ALL
        }
      )
      setStrictSocialTrackingProtection(settings.shieldsEnabled)
      setQueryParameterStrippingEnabled(settings.shieldsEnabled)
    }

    tabs.forEach { tab ->
      sessions[tab.id]?.let { session -> applySessionSettings(session, tab, settings) }
    }

    applyPrivacyHardeningPrefs(settings)

    updateShieldsConfig(
      enabled = settings.shieldsEnabled,
      blockedDomains = shields.allBlockedDomains(),
      allowlistedHosts = allowlistedHosts,
    )
  }

  fun applySessionSettings(session: GeckoSession, tab: BrowserTab, settings: BrowserSettings) {
    val desiredUa = if (tab.isDesktopMode) {
      GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
    } else {
      GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    }
    val desiredViewport = if (tab.isDesktopMode) {
      GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
    } else {
      GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    }
    session.settings.apply {
      if (allowJavascript != settings.javaScriptEnabled) {
        allowJavascript = settings.javaScriptEnabled
      }
      if (useTrackingProtection != settings.shieldsEnabled) {
        useTrackingProtection = settings.shieldsEnabled
      }
      if (userAgentMode != desiredUa) {
        userAgentMode = desiredUa
      }
      if (viewportMode != desiredViewport) {
        viewportMode = desiredViewport
      }
    }
  }

  fun updateShieldsConfig(
    enabled: Boolean,
    blockedDomains: Collection<String>,
    allowlistedHosts: Collection<String>,
  ) {
    latestShieldsEnabled = enabled
    latestBlockedDomains = blockedDomains.toList()
    latestAllowlistedHosts = allowlistedHosts.toList()
    pushExtensionState()
  }

  /**
   * Configures Gecko's core C++ networking stack AND the bundled WebExtension proxy router
   * to route all traffic + DNS (including `.onion`) through the in-app Tor SOCKS5 proxy,
   * while disabling WebRTC to prevent IP leaks.
   */
  suspend fun setTorProxy(enabled: Boolean, socksPort: Int, httpPort: Int) {
    latestTorEnabled = enabled
    latestSocksPort = socksPort
    latestHttpPort = httpPort
    pushExtensionState()
    applyGeckoTorPrefsSuspend(enabled, socksPort)
  }

  /**
   * Fails closed while Tor is enabled and still bootstrapping or recovering from an error,
   * ensuring Gecko never falls back to direct network connections.
   */
  suspend fun setTorFailClosed() {
    latestTorEnabled = true
    latestSocksPort = 0
    latestHttpPort = 0
    pushExtensionState()
    applyGeckoTorPrefsSuspend(enabled = true, socksPort = 1)
  }

  fun requestReaderExtraction() {
    val port = extensionPort
    if (port == null) {
      onReaderResultFromExtension(null)
      return
    }
    readerRequestCounter += 1
    runCatching {
      port.postMessage(
        JSONObject().apply {
          put("type", "extract_reader")
          put("requestId", readerRequestCounter)
        }
      )
    }.onFailure {
      onReaderResultFromExtension(null)
    }
  }

  fun saveSessionAsPdf(tabId: String, onResult: (InputStream?) -> Unit) {
    val session = sessions[tabId]
    if (session == null) {
      onResult(null)
      return
    }
    session.saveAsPdf().accept(
      { stream -> onResult(stream) },
      { _ -> onResult(null) },
    )
  }

  fun captureThumbnail(tabId: String, onCaptured: () -> Unit) {
    val view = currentView ?: return
    val activeSession = sessions[tabId] ?: return
    if (view.session !== activeSession) return
    view.capturePixels().accept(
      { bitmap ->
        if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
          runCatching {
            val targetWidth = 360
            val scale = targetWidth.toFloat() / bitmap.width.toFloat()
            val targetHeight = (bitmap.height * scale).toInt().coerceIn(220, 640)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaled !== bitmap) bitmap.recycle()
            thumbnails[tabId]?.recycle()
            thumbnails[tabId] = scaled
            onCaptured()
          }
        }
      },
      { _ -> /* Ignore capture failure */ },
    )
  }

  fun clearStorage(clearCookies: Boolean, clearCache: Boolean) {
    var flags = 0L
    if (clearCookies) {
      flags = flags or
        StorageController.ClearFlags.COOKIES or
        StorageController.ClearFlags.DOM_STORAGES or
        StorageController.ClearFlags.SITE_DATA or
        StorageController.ClearFlags.AUTH_SESSIONS
    }
    if (clearCache) {
      flags = flags or StorageController.ClearFlags.ALL_CACHES
    }
    if (flags != 0L) {
      runtime.storageController.clearData(flags)
    }
  }

  fun destroyTab(tabId: String) {
    thumbnails.remove(tabId)?.recycle()
    sessions.remove(tabId)?.let { session ->
      if (currentView?.session === session) {
        currentView?.releaseSession()
      }
      runtime.webExtensionController.setTabActive(session, false)
      if (session.isOpen) session.close()
    }
  }

  fun destroyAll() {
    val ids = sessions.keys.toList()
    ids.forEach { destroyTab(it) }
    extensionPort?.disconnect()
    extensionPort = null
    currentView = null
  }

  private fun pushExtensionState() {
    val port = extensionPort ?: return
    runCatching {
      port.postMessage(
        JSONObject().apply {
          put("type", "proxy")
          put("enabled", latestTorEnabled)
          put("socksPort", latestSocksPort)
          put("httpPort", latestHttpPort)
        }
      )
      port.postMessage(
        JSONObject().apply {
          put("type", "shields")
          put("enabled", latestShieldsEnabled)
          put("blockedDomains", JSONArray(latestBlockedDomains))
          put("allowlistedHosts", JSONArray(latestAllowlistedHosts))
        }
      )
    }
  }

  private fun applyPrivacyHardeningPrefs(settings: BrowserSettings) {
    val branch = GeckoPreferenceController.PREF_BRANCH_USER
    GeckoPreferenceController.setGeckoPref("network.dns.disablePrefetch", true, branch)
    GeckoPreferenceController.setGeckoPref("network.prefetch-next", false, branch)
    GeckoPreferenceController.setGeckoPref("network.http.speculative-parallel-limit", 0, branch)
    GeckoPreferenceController.setGeckoPref("network.predictor.enabled", false, branch)
    GeckoPreferenceController.setGeckoPref("browser.send_pings", false, branch)
    GeckoPreferenceController.setGeckoPref("privacy.resistFingerprinting", settings.resistFingerprinting, branch)
    GeckoPreferenceController.setGeckoPref("dom.security.https_only_mode", settings.httpsOnlyMode, branch)
  }

  private fun applyGeckoTorPrefs(enabled: Boolean, socksPort: Int) {
    val branch = GeckoPreferenceController.PREF_BRANCH_USER
    if (enabled && socksPort in 1..65535) {
      GeckoPreferenceController.setGeckoPref("network.proxy.type", 1, branch)
      GeckoPreferenceController.setGeckoPref("network.proxy.socks", "127.0.0.1", branch)
      GeckoPreferenceController.setGeckoPref("network.proxy.socks_port", socksPort, branch)
      GeckoPreferenceController.setGeckoPref("network.proxy.socks_version", 5, branch)
      GeckoPreferenceController.setGeckoPref("network.proxy.socks_remote_dns", true, branch)
      GeckoPreferenceController.setGeckoPref("network.dns.blockDotOnion", false, branch)
      GeckoPreferenceController.setGeckoPref("network.trr.mode", 5, branch)
      GeckoPreferenceController.setGeckoPref("media.peerconnection.enabled", false, branch)
    } else {
      GeckoPreferenceController.setGeckoPref("network.proxy.type", 0, branch)
      GeckoPreferenceController.setGeckoPref("network.proxy.socks_remote_dns", false, branch)
      GeckoPreferenceController.setGeckoPref("network.trr.mode", 0, branch)
      GeckoPreferenceController.setGeckoPref("media.peerconnection.enabled", true, branch)
    }
  }

  private suspend fun applyGeckoTorPrefsSuspend(enabled: Boolean, socksPort: Int) {
    val branch = GeckoPreferenceController.PREF_BRANCH_USER
    if (enabled && socksPort in 1..65535) {
      setPrefAwait("network.proxy.socks", "127.0.0.1", branch)
      setPrefAwait("network.proxy.socks_port", socksPort, branch)
      setPrefAwait("network.proxy.socks_version", 5, branch)
      setPrefAwait("network.proxy.socks_remote_dns", true, branch)
      setPrefAwait("network.dns.blockDotOnion", false, branch)
      setPrefAwait("network.trr.mode", 5, branch)
      setPrefAwait("media.peerconnection.enabled", false, branch)
      setPrefAwait("network.proxy.type", 1, branch)
    } else {
      setPrefAwait("network.proxy.type", 0, branch)
      setPrefAwait("network.proxy.socks_remote_dns", false, branch)
      setPrefAwait("network.trr.mode", 0, branch)
      setPrefAwait("media.peerconnection.enabled", true, branch)
    }
  }

  private suspend fun setPrefAwait(name: String, value: Any, branch: Int) {
    suspendCancellableCoroutine { cont ->
      val result = when (value) {
        is String -> GeckoPreferenceController.setGeckoPref(name, value, branch)
        is Int -> GeckoPreferenceController.setGeckoPref(name, value, branch)
        is Boolean -> GeckoPreferenceController.setGeckoPref(name, value, branch)
        else -> null
      }
      if (result == null) {
        if (cont.isActive) cont.resume(Unit)
        return@suspendCancellableCoroutine
      }
      result.accept(
        { if (cont.isActive) cont.resume(Unit) },
        { if (cont.isActive) cont.resume(Unit) },
      )
    }
  }

  private fun mapColorScheme(settings: BrowserSettings): Int {
    if (settings.webDarkMode) return GeckoRuntimeSettings.COLOR_SCHEME_DARK
    return when (settings.themeMode) {
      ThemeMode.DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
      ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
      ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
    }
  }

  companion object {
    private const val CORE_EXTENSION_ID = "oganesson-core@oganesson.browser"
    private const val CORE_EXTENSION_URI = "resource://android/assets/extensions/oganesson_core/"
    private const val CORE_NATIVE_APP = "oganesson_core"
  }
}
