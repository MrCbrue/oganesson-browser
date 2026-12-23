package com.oganesson.browser.data

import com.oganesson.browser.core.UrlUtils
import org.json.JSONArray
import org.json.JSONObject

/**
 * Dependency-free JSON serializer for bookmark backup/export & import.
 * Validates imported URLs strictly to `http://` / `https://` to prevent scheme injection.
 */
object BookmarkJsonCodec {
  private const val MAX_JSON_LENGTH = 2 * 1024 * 1024 // 2 MB
  private const val MAX_BOOKMARKS = 5_000

  fun encode(bookmarks: List<Bookmark>): String {
    val root = JSONObject()
    root.put("app", "Oganesson")
    root.put("version", 1)
    val array = JSONArray()
    bookmarks.forEach { b ->
      array.put(
        JSONObject().apply {
          put("title", b.title)
          put("url", b.url)
          put("folder", b.folder)
          put("pinned", b.pinned)
          put("createdAt", b.createdAt)
        }
      )
    }
    root.put("bookmarks", array)
    return root.toString(2)
  }

  fun decode(json: String): Result<List<Bookmark>> = runCatching {
    require(json.length <= MAX_JSON_LENGTH) { "Bookmark backup exceeds maximum allowed size" }
    val root = JSONObject(json)
    val array = root.getJSONArray("bookmarks")
    val count = minOf(array.length(), MAX_BOOKMARKS)
    buildList(count) {
      for (i in 0 until count) {
        val obj = array.getJSONObject(i)
        val url = obj.optString("url").trim()
        if (url.isNotEmpty() && UrlUtils.isHttpOrHttps(url)) {
          add(
            Bookmark(
              title = obj.optString("title").trim().ifBlank { url }.take(240),
              url = url.take(2048),
              folder = obj.optString("folder").trim().ifBlank { "Bookmarks" }.take(80),
              pinned = obj.optBoolean("pinned", false),
              createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            )
          )
        }
      }
    }
  }
}
