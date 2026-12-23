package com.oganesson.browser.core

import com.oganesson.browser.data.Bookmark
import com.oganesson.browser.data.HistoryEntry

/**
 * Pure functions for tab list transitions and omnibox suggestion ranking.
 * Isolated from Android framework classes for fast, deterministic JVM unit testing.
 */
object TabManagerLogic {
  data class CloseResult(
    val tabs: List<BrowserTab>,
    val activeTabId: String,
    val closedTab: BrowserTab?,
  )

  fun closeTab(
    tabs: List<BrowserTab>,
    activeTabId: String,
    tabIdToClose: String,
  ): CloseResult {
    val index = tabs.indexOfFirst { it.id == tabIdToClose }
    if (index == -1) return CloseResult(tabs, activeTabId, null)

    val closed = tabs[index]
    val remaining = tabs.toMutableList().apply { removeAt(index) }

    if (remaining.isEmpty()) {
      val replacement = BrowserTab(isIncognito = false)
      return CloseResult(listOf(replacement), replacement.id, closed)
    }

    val nextActive = if (activeTabId == tabIdToClose) {
      // Prefer a tab of the same mode (normal vs incognito) near the closed index
      val sameMode = remaining.filter { it.isIncognito == closed.isIncognito }
      if (sameMode.isNotEmpty()) {
        val clamped = index.coerceAtMost(sameMode.lastIndex)
        sameMode[clamped].id
      } else {
        remaining[index.coerceAtMost(remaining.lastIndex)].id
      }
    } else {
      activeTabId
    }

    return CloseResult(remaining, nextActive, closed)
  }

  fun buildOmniboxSuggestions(
    rawQuery: String,
    bookmarks: List<Bookmark>,
    history: List<HistoryEntry>,
    searchEngine: SearchEngine,
    maxResults: Int = 8,
  ): List<OmniboxSuggestion> {
    val q = rawQuery.trim()
    if (q.isEmpty()) {
      return bookmarks.take(5).map {
        OmniboxSuggestion(it.title, it.url, SuggestionKind.BOOKMARK)
      }
    }

    val results = mutableListOf<OmniboxSuggestion>()
    val seenUrls = HashSet<String>()

    // 1. Direct normalized target (URL or Search)
    val normalized = UrlUtils.normalizeInput(q, searchEngine)
    val isDirectUrl = !normalized.startsWith(searchEngine.queryUrlTemplate.substringBefore("%s"))
    results.add(
      OmniboxSuggestion(
        title = if (isDirectUrl) normalized else "Search ${searchEngine.name} for \"$q\"",
        url = normalized,
        kind = if (isDirectUrl) SuggestionKind.URL else SuggestionKind.SEARCH,
      )
    )
    seenUrls.add(normalized)

    // 2. Matching bookmarks
    bookmarks.asSequence()
      .filter {
        it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true)
      }
      .take(4)
      .forEach { b ->
        if (seenUrls.add(b.url)) {
          results.add(OmniboxSuggestion(b.title, b.url, SuggestionKind.BOOKMARK))
        }
      }

    // 3. Matching history ordered by recency & frequency
    history.asSequence()
      .filter {
        it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true)
      }
      .take(5)
      .forEach { h ->
        if (seenUrls.add(h.url)) {
          results.add(OmniboxSuggestion(h.title, h.url, SuggestionKind.HISTORY))
        }
      }

    return results.take(maxResults)
  }
}
