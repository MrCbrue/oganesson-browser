package com.oganesson.browser

import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.BrowserUiState
import com.oganesson.browser.core.TorStatus
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.BrowserSettings
import com.oganesson.browser.tor.BootstrapInfo
import com.oganesson.browser.tor.TorBootstrapParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorAndDefaultsTest {
  @Test
  fun defaultsHaveTorOffAndShieldsOn() {
    val settings = BrowserSettings()
    assertFalse(settings.torEnabled)
    assertTrue(settings.shieldsEnabled)
    assertTrue(settings.blockThirdPartyCookies)
    assertTrue(settings.doNotTrack)
    assertEquals(100, settings.textZoom)
  }

  @Test
  fun shouldBlockNavigation_failsClosedOnWebPagesUntilTorActive() {
    val webTab = BrowserTab(id = "t1", url = "https://example.com")
    val ntpTab = BrowserTab(id = "t2", url = UrlUtils.NEW_TAB_URL)

    val bootstrappingWeb = BrowserUiState(
      settings = BrowserSettings(torEnabled = true),
      torStatus = TorStatus.Bootstrapping(40, "Loading relay descriptors"),
      tabs = listOf(webTab),
      activeTabId = "t1",
    )
    assertTrue(bootstrappingWeb.shouldBlockNavigation)

    val bootstrappingNtp = BrowserUiState(
      settings = BrowserSettings(torEnabled = true),
      torStatus = TorStatus.Bootstrapping(40, "Loading relay descriptors"),
      tabs = listOf(ntpTab),
      activeTabId = "t2",
    )
    assertFalse(bootstrappingNtp.shouldBlockNavigation)

    val connectedWeb = BrowserUiState(
      settings = BrowserSettings(torEnabled = true),
      torStatus = TorStatus.Active("http://127.0.0.1:8118", 9050, 8118),
      tabs = listOf(webTab),
      activeTabId = "t1",
    )
    assertFalse(connectedWeb.shouldBlockNavigation)
  }

  @Test
  fun torBootstrapParser_parsesAndClampsCorrectly() {
    assertEquals(
      BootstrapInfo(75, "Enough dirinfo"),
      TorBootstrapParser.parse("""NOTICE BOOTSTRAP PROGRESS=75 TAG=enough_dirinfo SUMMARY="Enough dirinfo""""),
    )
    assertEquals(
      BootstrapInfo(100, "Done"),
      TorBootstrapParser.parse("""NOTICE BOOTSTRAP PROGRESS=120 TAG=done SUMMARY="Done""""),
    )
    assertNull(TorBootstrapParser.parse(null))
    assertNull(TorBootstrapParser.parse("invalid"))
  }
}
