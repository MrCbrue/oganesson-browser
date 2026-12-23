package com.oganesson.browser

import com.oganesson.browser.shields.AdTrackerBlocker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdTrackerBlockerTest {
  private val blocker = AdTrackerBlocker(
    setOf("doubleclick.net", "google-analytics.com", "coinhive.com")
  )

  @Test
  fun blocksExactAndSubdomainTrackers() {
    assertTrue(
      blocker.shouldBlockRequest(
        requestUrl = "https://doubleclick.net/pixel.gif",
        pageHost = "news.example.com",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )
    assertTrue(
      blocker.shouldBlockRequest(
        requestUrl = "https://adclick.g.doubleclick.net/pcs/click",
        pageHost = "news.example.com",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )
    assertTrue(
      blocker.shouldBlockRequest(
        requestUrl = "https://www.google-analytics.com/analytics.js",
        pageHost = "blog.example.org",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )
  }

  @Test
  fun neverBlocksMainFrameOrRegularFirstPartyResources() {
    assertFalse(
      blocker.shouldBlockRequest(
        requestUrl = "https://doubleclick.net/",
        pageHost = "doubleclick.net",
        isMainFrame = true,
        globalShieldsEnabled = true,
      )
    )
    assertFalse(
      blocker.shouldBlockRequest(
        requestUrl = "https://example.com/static/app.js",
        pageHost = "example.com",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )
  }

  @Test
  fun respectsGlobalToggleAndPerSiteAllowlist() {
    assertFalse(
      blocker.shouldBlockRequest(
        requestUrl = "https://doubleclick.net/ad.js",
        pageHost = "example.com",
        isMainFrame = false,
        globalShieldsEnabled = false,
      )
    )

    blocker.setSiteShieldsEnabled("www.example.com", false)
    assertFalse(blocker.isShieldsEnabledForSite("example.com", true))
    assertFalse(
      blocker.shouldBlockRequest(
        requestUrl = "https://doubleclick.net/ad.js",
        pageHost = "example.com",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )

    blocker.setSiteShieldsEnabled("example.com", true)
    assertTrue(blocker.isShieldsEnabledForSite("example.com", true))
    assertTrue(
      blocker.shouldBlockRequest(
        requestUrl = "https://doubleclick.net/ad.js",
        pageHost = "example.com",
        isMainFrame = false,
        globalShieldsEnabled = true,
      )
    )
  }
}
