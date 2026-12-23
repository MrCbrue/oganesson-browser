package com.oganesson.browser

import com.oganesson.browser.core.SearchEngines
import com.oganesson.browser.core.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {
  @Test
  fun normalizeInput_handlesSchemesAndInternalPages() {
    assertEquals(UrlUtils.NEW_TAB_URL, UrlUtils.normalizeInput(""))
    assertEquals(UrlUtils.NEW_TAB_URL, UrlUtils.normalizeInput("oganesson://newtab"))
    assertEquals("https://example.com", UrlUtils.normalizeInput("https://example.com"))
    assertEquals("http://example.org/a", UrlUtils.normalizeInput("  http://example.org/a  "))
    assertEquals("about:blank", UrlUtils.normalizeInput("about:blank"))
  }

  @Test
  fun normalizeInput_defaultsDomainsOnionLocalhostAndSearch() {
    assertEquals("https://example.com", UrlUtils.normalizeInput("example.com"))
    assertEquals("http://test123.onion", UrlUtils.normalizeInput("test123.onion"))
    assertEquals("http://localhost:3000", UrlUtils.normalizeInput("localhost:3000"))
    assertEquals("http://192.168.1.1/admin", UrlUtils.normalizeInput("192.168.1.1/admin"))
    assertEquals(
      "https://duckduckgo.com/?q=oganesson+element+118",
      UrlUtils.normalizeInput("oganesson element 118", SearchEngines.DUCKDUCKGO),
    )
    assertEquals(
      "https://www.mojeek.com/search?q=android+compose",
      UrlUtils.normalizeInput("android compose", SearchEngines.MOJEEK),
    )
    assertEquals(
      "https://search.brave.com/search?q=tor+network",
      UrlUtils.normalizeInput("tor network", SearchEngines.BRAVE),
    )
  }

  @Test
  fun maybeUpgradeToHttps_upgradesPublicHttpAndSparesOnionAndLocal() {
    assertEquals("http://example.com", UrlUtils.maybeUpgradeToHttps("http://example.com", false))
    assertEquals("https://example.com/path", UrlUtils.maybeUpgradeToHttps("http://example.com/path", true))
    assertEquals("http://abc.onion/page", UrlUtils.maybeUpgradeToHttps("http://abc.onion/page", true))
    assertEquals("http://localhost:8080", UrlUtils.maybeUpgradeToHttps("http://localhost:8080", true))
    assertEquals("http://127.0.0.1:9000", UrlUtils.maybeUpgradeToHttps("http://127.0.0.1:9000", true))
    assertEquals("http://192.168.0.5", UrlUtils.maybeUpgradeToHttps("http://192.168.0.5", true))
  }

  @Test
  fun displayHostAndOnionDetection_workProperly() {
    assertEquals("wikipedia.org", UrlUtils.displayHost("https://www.wikipedia.org/wiki/Oganesson"))
    assertEquals("", UrlUtils.displayHost(UrlUtils.NEW_TAB_URL))
    assertTrue(UrlUtils.isOnionUrl("http://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion"))
    assertFalse(UrlUtils.isOnionUrl("https://example.com/fake.onion"))
  }

  @Test
  fun selectLoopbackProxyRule_prefersHttpTunnelThenSocks5() {
    assertEquals("http://127.0.0.1:8118", UrlUtils.selectLoopbackProxyRule(8118, 9050))
    assertEquals("socks5://127.0.0.1:9050", UrlUtils.selectLoopbackProxyRule(-1, 9050))
    assertNull(UrlUtils.selectLoopbackProxyRule(-1, -1))
  }

  @Test
  fun inferFileNameAndFormatBytes_workProperly() {
    assertEquals(
      "report.pdf",
      UrlUtils.inferFileName("https://a.com/dl?id=1", "attachment; filename=\"report.pdf\"", "application/pdf"),
    )
    assertEquals(
      "archive.zip",
      UrlUtils.inferFileName("https://cdn.example.com/files/archive.zip?token=xyz", null, "application/zip"),
    )
    assertEquals("512 B", UrlUtils.formatBytes(512))
    assertEquals("1.5 KB", UrlUtils.formatBytes(1536))
    assertEquals("2.00 MB", UrlUtils.formatBytes(2L * 1024L * 1024L))
  }

  @Test
  fun normalizeInput_blocksDangerousSchemesAndTreatsAsSearch() {
    assertTrue(UrlUtils.normalizeInput("javascript:alert(1)").startsWith("https://duckduckgo.com/?q="))
    assertTrue(UrlUtils.normalizeInput("file:///etc/passwd").startsWith("https://duckduckgo.com/?q="))
    assertTrue(UrlUtils.normalizeInput("about:config").startsWith("https://duckduckgo.com/?q="))
    assertTrue(UrlUtils.normalizeInput("content://com.example/secret").startsWith("https://duckduckgo.com/?q="))
    assertTrue(UrlUtils.normalizeInput("data:text/html,<script>1</script>").startsWith("https://duckduckgo.com/?q="))
    assertFalse(UrlUtils.isHttpOrHttps("javascript:alert(1)"))
    assertTrue(UrlUtils.isHttpOrHttps("https://example.org"))
  }

  @Test
  fun isLocalHost_coversFullRfc1918AndLinkLocal() {
    assertTrue(UrlUtils.isLocalHost("localhost"))
    assertTrue(UrlUtils.isLocalHost("127.0.0.1"))
    assertTrue(UrlUtils.isLocalHost("127.42.0.1"))
    assertTrue(UrlUtils.isLocalHost("172.16.0.1"))
    assertTrue(UrlUtils.isLocalHost("172.31.255.254"))
    assertFalse(UrlUtils.isLocalHost("172.32.0.1"))
    assertTrue(UrlUtils.isLocalHost("169.254.169.254"))
    assertTrue(UrlUtils.isLocalHost("0.0.0.0"))
    assertTrue(UrlUtils.isLocalHost("::1"))
    assertFalse(UrlUtils.isLocalHost("example.com"))
  }

  @Test
  fun sanitizeFileName_blocksTraversalHiddenFilesAndControlChars() {
    val dotDot = UrlUtils.sanitizeFileName("../../etc/passwd")
    assertFalse(dotDot.contains(".."))
    assertFalse(dotDot.contains("/"))
    assertFalse(UrlUtils.sanitizeFileName(".htaccess").startsWith("."))
    assertFalse(UrlUtils.sanitizeFileName("bad\u0000name\r\n.txt").contains("\u0000"))
    assertTrue(UrlUtils.sanitizeFileName("..").startsWith("download_"))
  }

  @Test
  fun stripTrackingParams_removesTrackersAndKeepsFunctionalParams() {
    assertEquals(
      "https://example.com/article?id=42#top",
      UrlUtils.stripTrackingParams("https://example.com/article?id=42&utm_source=x&utm_medium=social&fbclid=abc#top"),
    )
    assertEquals(
      "https://youtu.be/abc123",
      UrlUtils.stripTrackingParams("https://youtu.be/abc123?si=deadbeef&gclid=999"),
    )
    assertEquals(
      "https://example.com/search?q=oganesson&page=2",
      UrlUtils.stripTrackingParams("https://example.com/search?q=oganesson&page=2"),
    )
  }
}
