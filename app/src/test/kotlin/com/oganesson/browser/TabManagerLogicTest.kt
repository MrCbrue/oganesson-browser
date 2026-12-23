package com.oganesson.browser

import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.SearchEngines
import com.oganesson.browser.core.SuggestionKind
import com.oganesson.browser.core.TabManagerLogic
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.Bookmark
import com.oganesson.browser.data.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabManagerLogicTest {
  @Test
  fun closeLastTab_createsReplacementNewTab() {
    val onlyTab = BrowserTab(id = "t1", url = "https://example.com", isIncognito = true)
    val result = TabManagerLogic.closeTab(listOf(onlyTab), "t1", "t1")

    assertEquals(1, result.tabs.size)
    assertEquals(UrlUtils.NEW_TAB_URL, result.tabs.first().url)
    assertFalse(result.tabs.first().isIncognito)
    assertEquals(result.tabs.first().id, result.activeTabId)
    assertEquals("t1", result.closedTab?.id)
  }

  @Test
  fun closeActiveTab_prefersNeighborOfSameMode() {
    val n1 = BrowserTab(id = "n1", url = "https://a.com", isIncognito = false)
    val i1 = BrowserTab(id = "i1", url = "https://b.com", isIncognito = true)
    val i2 = BrowserTab(id = "i2", url = "https://c.com", isIncognito = true)

    val result = TabManagerLogic.closeTab(listOf(n1, i1, i2), "i2", "i2")
    assertEquals(2, result.tabs.size)
    assertEquals("i1", result.activeTabId)
  }

  @Test
  fun omniboxSuggestions_combinesDirectBookmarksAndHistoryWithoutDuplicates() {
    val bookmarks = listOf(
      Bookmark(id = 1, title = "Wikipedia", url = "https://en.wikipedia.org"),
      Bookmark(id = 2, title = "GitHub", url = "https://github.com"),
    )
    val history = listOf(
      HistoryEntry(id = 1, title = "Wikipedia - Oganesson", url = "https://en.wikipedia.org/wiki/Oganesson"),
      HistoryEntry(id = 2, title = "Wikipedia Home", url = "https://en.wikipedia.org"),
    )

    val suggestions = TabManagerLogic.buildOmniboxSuggestions(
      rawQuery = "wiki",
      bookmarks = bookmarks,
      history = history,
      searchEngine = SearchEngines.DUCKDUCKGO,
    )

    assertEquals(SuggestionKind.SEARCH, suggestions.first().kind)
    assertTrue(suggestions.any { it.kind == SuggestionKind.BOOKMARK && it.url == "https://en.wikipedia.org" })
    assertTrue(suggestions.any { it.kind == SuggestionKind.HISTORY && it.url.endsWith("Oganesson") })
    // Deduplicated URLs
    assertEquals(suggestions.map { it.url }.distinct().size, suggestions.size)
  }
}
