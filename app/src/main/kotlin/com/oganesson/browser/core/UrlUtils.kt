package com.oganesson.browser.core

import java.util.Locale

object UrlUtils {
  const val NEW_TAB_URL = "oganesson://newtab"
  const val TOR_CHECK_URL = "https://check.torproject.org"
  const val DUCKDUCKGO_ONION_URL =
    "https://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion"

  const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

  private val IPV4_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?(/.*)?$""")
  private val SCHEME_REGEX = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):.*""")
  private val RFC1918_172_REGEX = Regex("""^172\.(1[6-9]|2\d|3[0-1])\.""")
  private val TRACKING_PARAM_EXACT = setOf(
    "fbclid", "gclid", "dclid", "gbraid", "wbraid", "yclid", "msclkid",
    "mc_cid", "mc_eid", "igshid", "igsh", "si", "spm", "ref_src", "ref_url",
    "_hsenc", "_hsmi", "oly_anon_id", "oly_enc_id", "vero_id", "mkt_tok",
    "icid", "wickedid", "s_cid", "rb_clickid", "twclid",
  )

  fun isInternalPage(url: String): Boolean {
    return url.equals(NEW_TAB_URL, ignoreCase = true) ||
      url.equals("about:blank", ignoreCase = true)
  }

  fun isHttpOrHttps(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true)
  }

  fun isAllowedNavigationUrl(url: String): Boolean {
    val trimmed = url.trim()
    return isInternalPage(trimmed) || isHttpOrHttps(trimmed)
  }

  /**
   * Normalizes omnibox input into a navigable URL or search query URL using [searchEngine].
   * Only `http://`, `https://`, and safe internal pages are accepted as direct schemes;
   * dangerous schemes (`javascript:`, `file:`, `data:`, `about:config`, etc.) are treated as
   * search queries rather than executed.
   */
  fun normalizeInput(
    rawInput: String,
    searchEngine: SearchEngine = SearchEngines.DUCKDUCKGO,
  ): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return NEW_TAB_URL

    if (trimmed.equals(NEW_TAB_URL, ignoreCase = true) ||
      trimmed.equals("about:blank", ignoreCase = true)
    ) {
      return trimmed.lowercase(Locale.ROOT)
    }

    if (isHttpOrHttps(trimmed)) {
      return trimmed
    }

    // Never execute arbitrary schemes like javascript:, file:, content:, data:, about:config
    val schemeMatch = SCHEME_REGEX.matchEntire(trimmed)
    if (schemeMatch != null) {
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
      if (scheme != "http" && scheme != "https") {
        // Distinguish host:port (e.g. localhost:8080 or 127.0.0.1:8080) from dangerous schemes
        val afterColon = trimmed.substringAfter(':')
        val looksLikePort = afterColon.isNotEmpty() && afterColon.first().isDigit()
        if (!looksLikePort) {
          return searchEngine.buildSearchUrl(trimmed)
        }
      }
    }

    val hostPart = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostWithoutPort = hostPart.substringBefore(':')

    val looksLikeOnion = hostWithoutPort.endsWith(".onion", ignoreCase = true)
    val looksLikeLocalhost = hostWithoutPort.equals("localhost", ignoreCase = true)
    val looksLikeIp = IPV4_REGEX.matches(trimmed)
    val looksLikeDomain =
      !trimmed.contains(' ') &&
        hostWithoutPort.contains('.') &&
        hostWithoutPort.substringAfterLast('.').length >= 2

    return when {
      looksLikeOnion -> "http://$trimmed"
      looksLikeLocalhost -> "http://$trimmed"
      looksLikeIp -> "http://$trimmed"
      looksLikeDomain -> "https://$trimmed"
      else -> searchEngine.buildSearchUrl(trimmed)
    }
  }

  fun extractHost(url: String): String {
    val withoutScheme = url.substringAfter("://", missingDelimiterValue = "")
    if (withoutScheme.isEmpty()) return ""
    val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfter('@')
    return if (hostPort.startsWith("[")) {
      hostPort.substringBefore(']').removePrefix("[").lowercase(Locale.ROOT)
    } else {
      hostPort.substringBefore(':').lowercase(Locale.ROOT)
    }
  }

  fun displayHost(url: String): String {
    if (isInternalPage(url)) return ""
    val host = extractHost(url)
    return if (host.startsWith("www.")) host.removePrefix("www.") else host
  }

  fun isOnionUrl(url: String): Boolean {
    return extractHost(url).endsWith(".onion", ignoreCase = true)
  }

  fun isLocalHost(host: String): Boolean {
    if (host.isEmpty()) return false
    val h = host.lowercase(Locale.ROOT).trim('[', ']')
    return h == "localhost" ||
      h.endsWith(".localhost") ||
      h == "127.0.0.1" ||
      h.startsWith("127.") ||
      h == "0.0.0.0" ||
      h == "::1" ||
      h == "::" ||
      h.startsWith("fe80:") ||
      h.startsWith("fc") && h.contains(':') ||
      h.startsWith("fd") && h.contains(':') ||
      h.startsWith("10.") ||
      h.startsWith("192.168.") ||
      h.startsWith("169.254.") ||
      RFC1918_172_REGEX.containsMatchIn(h)
  }

  /**
   * Strips common marketing & cross-site tracking query parameters (`utm_*`, `fbclid`, `gclid`,
   * `si`, etc.) while preserving functional query parameters and fragments.
   */
  fun stripTrackingParams(url: String): String {
    if (!isHttpOrHttps(url)) return url
    val queryIdx = url.indexOf('?')
    if (queryIdx < 0) return url
    val hashIdx = url.indexOf('#', startIndex = queryIdx)
    val base = url.substring(0, queryIdx)
    val query = if (hashIdx >= 0) url.substring(queryIdx + 1, hashIdx) else url.substring(queryIdx + 1)
    val fragment = if (hashIdx >= 0) url.substring(hashIdx) else ""
    if (query.isEmpty()) return base + fragment

    val kept = query.split('&').filter { pair ->
      val key = pair.substringBefore('=').lowercase(Locale.ROOT)
      key.isNotEmpty() && !key.startsWith("utm_") && key !in TRACKING_PARAM_EXACT
    }
    return if (kept.isEmpty()) {
      base + fragment
    } else {
      "$base?${kept.joinToString("&")}$fragment"
    }
  }

  /**
   * Upgrades `http://` URLs to `https://` when HTTPS-Only mode is enabled,
   * while sparing `.onion`, `localhost`, and private LAN hosts.
   */
  fun maybeUpgradeToHttps(url: String, httpsOnlyEnabled: Boolean): String {
    if (!httpsOnlyEnabled) return url
    if (!url.startsWith("http://", ignoreCase = true)) return url
    val host = extractHost(url)
    if (host.isEmpty() || host.endsWith(".onion") || isLocalHost(host)) return url
    return "https://" + url.substring(7)
  }

  fun selectLoopbackProxyRule(httpTunnelPort: Int, socksPort: Int): String? {
    return when {
      httpTunnelPort in 1..65535 -> "http://127.0.0.1:$httpTunnelPort"
      socksPort in 1..65535 -> "socks5://127.0.0.1:$socksPort"
      else -> null
    }
  }

  fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown size"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
  }

  fun inferFileName(url: String, contentDisposition: String?, mimeType: String?): String {
    if (!contentDisposition.isNullOrBlank()) {
      val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
        .find(contentDisposition)
      if (utf8Match != null) {
        val decoded = runCatching {
          java.net.URLDecoder.decode(utf8Match.groupValues[1].trim('"', ' '), "UTF-8")
        }.getOrNull()
        if (!decoded.isNullOrBlank()) return sanitizeFileName(decoded)
      }
      val simpleMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
        .find(contentDisposition)
      if (simpleMatch != null) {
        val candidate = simpleMatch.groupValues[1].trim()
        if (candidate.isNotBlank()) return sanitizeFileName(candidate)
      }
    }

    val pathSegment = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    if (pathSegment.isNotBlank() && pathSegment.contains('.')) {
      return sanitizeFileName(pathSegment)
    }

    val ext = when {
      mimeType == null -> "bin"
      mimeType.contains("pdf") -> "pdf"
      mimeType.contains("png") -> "png"
      mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
      mimeType.contains("webp") -> "webp"
      mimeType.contains("gif") -> "gif"
      mimeType.contains("mp4") -> "mp4"
      mimeType.contains("mpeg") -> "mp3"
      mimeType.contains("zip") -> "zip"
      mimeType.contains("android.package-archive") -> "apk"
      mimeType.contains("text/plain") -> "txt"
      mimeType.contains("text/html") -> "html"
      else -> "bin"
    }
    return "download_${System.currentTimeMillis()}.$ext"
  }

  internal fun sanitizeFileName(raw: String): String {
    val cleaned = raw
      .replace(Regex("""[\u0000-\u001F\u007F]"""), "")
      .replace(Regex("""[\\/:*?"<>|]"""), "_")
      .trim()
      .trimStart('.')
      .replace("..", "_")
    if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
      return "download_${System.currentTimeMillis()}.bin"
    }
    return cleaned.take(120)
  }
}
