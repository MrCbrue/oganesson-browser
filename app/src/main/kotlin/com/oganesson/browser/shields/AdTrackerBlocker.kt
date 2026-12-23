package com.oganesson.browser.shields

import android.content.Context
import com.oganesson.browser.R
import com.oganesson.browser.core.UrlUtils
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Fast domain-and-path ad/tracker blocker ("Oganesson Shields").
 * Runs inside WebViewClient.shouldInterceptRequest on WebView's IO thread, so all lookups
 * are lock-free and O(number of DNS labels in hostname).
 */
class AdTrackerBlocker(
  initialBlockedDomains: Set<String> = emptySet(),
) {
  private val blockedDomains: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().apply {
    addAll(initialBlockedDomains.map { it.lowercase(Locale.ROOT) })
  }

  private val allowlistedSiteHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()

  fun loadFromContext(context: Context) {
    runCatching {
      context.resources.openRawResource(R.raw.blocklist).use { stream ->
        BufferedReader(InputStreamReader(stream)).useLines { lines ->
          lines.forEach { raw ->
            val line = raw.trim().lowercase(Locale.ROOT)
            if (line.isNotEmpty() && !line.startsWith("#")) {
              blockedDomains.add(line)
            }
          }
        }
      }
    }
  }

  fun setAllowlistedHosts(hosts: Collection<String>) {
    allowlistedSiteHosts.clear()
    hosts.forEach { host ->
      val normalized = normalizeHost(host)
      if (normalized.isNotEmpty()) allowlistedSiteHosts.add(normalized)
    }
  }

  fun setSiteShieldsEnabled(pageHost: String, enabled: Boolean) {
    val normalized = normalizeHost(pageHost)
    if (normalized.isEmpty()) return
    if (enabled) {
      allowlistedSiteHosts.remove(normalized)
    } else {
      allowlistedSiteHosts.add(normalized)
    }
  }

  fun isShieldsEnabledForSite(pageHost: String, globalEnabled: Boolean): Boolean {
    if (!globalEnabled) return false
    val normalized = normalizeHost(pageHost)
    if (normalized.isEmpty()) return true
    return !allowlistedSiteHosts.contains(normalized)
  }

  /**
   * Decides whether a subresource request [requestUrl] made while viewing [pageHost] should be
   * blocked. Never blocks main-frame documents or first-party requests matching [pageHost].
   */
  fun shouldBlockRequest(
    requestUrl: String,
    pageHost: String,
    isMainFrame: Boolean,
    globalShieldsEnabled: Boolean,
  ): Boolean {
    if (isMainFrame) return false
    if (!isShieldsEnabledForSite(pageHost, globalShieldsEnabled)) return false

    val requestHost = normalizeHost(UrlUtils.extractHost(requestUrl))
    if (requestHost.isEmpty()) return false

    val normalizedPageHost = normalizeHost(pageHost)
    // Never block same-origin / first-party requests unless matching an explicit ad path
    if (normalizedPageHost.isNotEmpty() && isSameSite(requestHost, normalizedPageHost)) {
      return isObviousFirstPartyAdPath(requestUrl)
    }

    if (matchesBlockedDomain(requestHost)) {
      return true
    }

    return isObviousThirdPartyTrackerUrl(requestUrl)
  }

  fun ruleCount(): Int = blockedDomains.size

  fun allBlockedDomains(): Set<String> = blockedDomains.toSet()

  internal fun matchesBlockedDomain(host: String): Boolean {
    var candidate = host
    while (true) {
      if (blockedDomains.contains(candidate)) return true
      val dot = candidate.indexOf('.')
      if (dot < 0 || dot == candidate.lastIndex) return false
      candidate = candidate.substring(dot + 1)
    }
  }

  private fun isSameSite(hostA: String, hostB: String): Boolean {
    if (hostA == hostB) return true
    val rootA = hostA.removePrefix("www.")
    val rootB = hostB.removePrefix("www.")
    return rootA == rootB
  }

  private fun isObviousFirstPartyAdPath(url: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    return lower.contains("/pagead/") || lower.contains("/adserver/")
  }

  private fun isObviousThirdPartyTrackerUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    return lower.contains("/pagead/js/adsbygoogle") ||
      lower.contains("/gtag/js") ||
      lower.contains("/gtm.js") ||
      lower.contains("/fbevents.js") ||
      lower.contains("/prebid.js")
  }

  private fun normalizeHost(host: String): String {
    return host.trim().lowercase(Locale.ROOT).removePrefix("www.")
  }

  companion object {
    /**
     * Lightweight cosmetic cleanup injected after page finish when Shields is active.
     */
    const val COSMETIC_CLEANUP_JS: String = """
      (function() {
        if (document.getElementById('__oganesson_shields_css')) return;
        var style = document.createElement('style');
        style.id = '__oganesson_shields_css';
        style.textContent = [
          'ins.adsbygoogle',
          'iframe[id^="google_ads_iframe"]',
          'iframe[src*="doubleclick.net"]',
          'div[id^="div-gpt-ad"]',
          '[data-ad-slot]',
          '.taboola-widget',
          '.OUTBRAIN'
        ].join(',') + '{ display: none !important; visibility: hidden !important; }';
        (document.head || document.documentElement).appendChild(style);
      })();
    """
  }
}
