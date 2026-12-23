package com.oganesson.browser

import com.oganesson.browser.core.ReaderModeExtractor
import com.oganesson.browser.data.Bookmark
import com.oganesson.browser.data.BookmarkJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderAndBookmarksTest {
  @Test
  fun bookmarkJsonCodec_roundTripsCleanly() {
    val input = listOf(
      Bookmark(id = 1, title = "Oganesson Wiki", url = "https://en.wikipedia.org/wiki/Oganesson", folder = "Science", pinned = true, createdAt = 1000L),
      Bookmark(id = 2, title = "Tor Project", url = "https://www.torproject.org", folder = "Privacy", pinned = false, createdAt = 2000L),
    )
    val encoded = BookmarkJsonCodec.encode(input)
    val decoded = BookmarkJsonCodec.decode(encoded)
    assertTrue(decoded.isSuccess)
    val list = decoded.getOrThrow()
    assertEquals(2, list.size)
    assertEquals("Oganesson Wiki", list[0].title)
    assertEquals("Science", list[0].folder)
    assertTrue(list[0].pinned)
    assertEquals("https://www.torproject.org", list[1].url)
  }

  @Test
  fun readerModeExtractor_parsesEscapedWebViewJsonResult() {
    val escapedJsString =
      "\"{\\\"title\\\":\\\"Element 118\\\",\\\"byline\\\":\\\"By Science Desk\\\",\\\"siteName\\\":\\\"example.org\\\",\\\"paragraphs\\\":[\\\"## Overview\\\",\\\"Oganesson is a synthetic chemical element with the symbol Og and atomic number 118.\\\"]}\""
    val article = ReaderModeExtractor.parseEvaluateResult(escapedJsString)
    assertNotNull(article)
    assertEquals("Element 118", article!!.title)
    assertEquals("By Science Desk", article.byline)
    assertEquals("example.org", article.siteName)
    assertEquals(2, article.paragraphs.size)
    assertEquals(1, article.estimatedReadMinutes)
  }

  @Test
  fun bookmarkJsonCodec_filtersDangerousSchemesOnImport() {
    val maliciousJson = """
      {
        "app": "Oganesson",
        "version": 1,
        "bookmarks": [
          {"title": "Valid", "url": "https://example.org"},
          {"title": "XSS", "url": "javascript:alert(1)"},
          {"title": "Local", "url": "file:///data/data/com.oganesson.browser/databases/oganesson_browser.db"},
          {"title": "About", "url": "about:config"}
        ]
      }
    """.trimIndent()
    val decoded = BookmarkJsonCodec.decode(maliciousJson)
    assertTrue(decoded.isSuccess)
    val list = decoded.getOrThrow()
    assertEquals(1, list.size)
    assertEquals("https://example.org", list[0].url)
  }

  @Test
  fun readerModeExtractor_returnsNullForEmptyOrNull() {
    assertNull(ReaderModeExtractor.parseEvaluateResult(null))
    assertNull(ReaderModeExtractor.parseEvaluateResult("null"))
    assertNull(ReaderModeExtractor.parseEvaluateResult("{\"title\":\"Empty\",\"paragraphs\":[]}"))
  }
}
