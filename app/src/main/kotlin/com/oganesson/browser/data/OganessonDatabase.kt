package com.oganesson.browser.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.oganesson.browser.core.UrlUtils

class OganessonDatabase(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE bookmarks (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        url TEXT NOT NULL UNIQUE,
        folder TEXT NOT NULL DEFAULT 'Bookmarks',
        pinned INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE history (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        url TEXT NOT NULL UNIQUE,
        visited_at INTEGER NOT NULL,
        visit_count INTEGER NOT NULL DEFAULT 1
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_history_visited ON history(visited_at DESC)")
    db.execSQL(
      """
      CREATE TABLE downloads (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        file_name TEXT NOT NULL,
        url TEXT NOT NULL,
        mime_type TEXT NOT NULL,
        total_bytes INTEGER NOT NULL DEFAULT -1,
        downloaded_bytes INTEGER NOT NULL DEFAULT 0,
        status TEXT NOT NULL,
        local_uri TEXT,
        error_message TEXT,
        routed_via_tor INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE site_shields (
        host TEXT PRIMARY KEY,
        shields_enabled INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE saved_tabs (
        id TEXT PRIMARY KEY,
        url TEXT NOT NULL,
        title TEXT NOT NULL,
        position INTEGER NOT NULL,
        is_active INTEGER NOT NULL DEFAULT 0
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE shortcuts (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        url TEXT NOT NULL UNIQUE,
        badge TEXT NOT NULL,
        accent_argb INTEGER NOT NULL
      )
      """.trimIndent()
    )

    seedDefaultShortcuts(db)
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    // Future migrations go here
  }

  private fun seedDefaultShortcuts(db: SQLiteDatabase) {
    val defaults = listOf(
      SpeedDialShortcut(0, "DuckDuckGo", "https://duckduckgo.com", "DDG", 0xFFDE5833L),
      SpeedDialShortcut(0, "Wikipedia", "https://en.wikipedia.org", "W", 0xFF475569L),
      SpeedDialShortcut(0, "GitHub", "https://github.com", "GH", 0xFF1F2937L),
      SpeedDialShortcut(0, "Hacker News", "https://news.ycombinator.com", "HN", 0xFFFF6600L),
      SpeedDialShortcut(0, "MDN Docs", "https://developer.mozilla.org", "MDN", 0xFF2563EBL),
      SpeedDialShortcut(0, "Check Tor", UrlUtils.TOR_CHECK_URL, "TOR", 0xFF7E22CEL),
    )
    defaults.forEach { s ->
      db.insertWithOnConflict(
        "shortcuts",
        null,
        ContentValues().apply {
          put("title", s.title)
          put("url", s.url)
          put("badge", s.badge)
          put("accent_argb", s.accentArgb)
        },
        SQLiteDatabase.CONFLICT_IGNORE,
      )
    }
  }

  // --- Bookmarks ---

  fun getBookmarks(query: String = ""): List<Bookmark> {
    val sql = if (query.isBlank()) {
      "SELECT id, title, url, folder, pinned, created_at FROM bookmarks ORDER BY pinned DESC, created_at DESC"
    } else {
      "SELECT id, title, url, folder, pinned, created_at FROM bookmarks WHERE title LIKE ? OR url LIKE ? OR folder LIKE ? ORDER BY pinned DESC, created_at DESC"
    }
    val args = if (query.isBlank()) null else {
      val like = "%${query.trim()}%"
      arrayOf(like, like, like)
    }
    val list = mutableListOf<Bookmark>()
    readableDatabase.rawQuery(sql, args).use { c ->
      while (c.moveToNext()) {
        list.add(
          Bookmark(
            id = c.getLong(0),
            title = c.getString(1),
            url = c.getString(2),
            folder = c.getString(3),
            pinned = c.getInt(4) == 1,
            createdAt = c.getLong(5),
          )
        )
      }
    }
    return list
  }

  fun isBookmarked(url: String): Boolean {
    readableDatabase.rawQuery("SELECT 1 FROM bookmarks WHERE url = ? LIMIT 1", arrayOf(url))
      .use { return it.moveToFirst() }
  }

  fun upsertBookmark(bookmark: Bookmark): Long {
    val values = ContentValues().apply {
      put("title", bookmark.title.ifBlank { bookmark.url })
      put("url", bookmark.url)
      put("folder", bookmark.folder.ifBlank { "Bookmarks" })
      put("pinned", if (bookmark.pinned) 1 else 0)
      put("created_at", bookmark.createdAt)
    }
    return writableDatabase.insertWithOnConflict(
      "bookmarks",
      null,
      values,
      SQLiteDatabase.CONFLICT_REPLACE,
    )
  }

  fun deleteBookmarkByUrl(url: String) {
    writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
  }

  fun deleteBookmarkById(id: Long) {
    writableDatabase.delete("bookmarks", "id = ?", arrayOf(id.toString()))
  }

  // --- History ---

  fun recordVisit(url: String, title: String) {
    if (UrlUtils.isInternalPage(url) || url.isBlank()) return
    val now = System.currentTimeMillis()
    val cleanTitle = title.ifBlank { UrlUtils.displayHost(url).ifBlank { url } }
    val db = writableDatabase
    var existingCount = 0
    db.rawQuery("SELECT visit_count FROM history WHERE url = ? LIMIT 1", arrayOf(url)).use { c ->
      if (c.moveToFirst()) existingCount = c.getInt(0)
    }
    val values = ContentValues().apply {
      put("title", cleanTitle)
      put("url", url)
      put("visited_at", now)
      put("visit_count", existingCount + 1)
    }
    db.insertWithOnConflict("history", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getHistory(query: String = "", limit: Int = 200): List<HistoryEntry> {
    val sql = if (query.isBlank()) {
      "SELECT id, title, url, visited_at, visit_count FROM history ORDER BY visited_at DESC LIMIT ?"
    } else {
      "SELECT id, title, url, visited_at, visit_count FROM history WHERE title LIKE ? OR url LIKE ? ORDER BY visited_at DESC LIMIT ?"
    }
    val args = if (query.isBlank()) {
      arrayOf(limit.toString())
    } else {
      val like = "%${query.trim()}%"
      arrayOf(like, like, limit.toString())
    }
    val list = mutableListOf<HistoryEntry>()
    readableDatabase.rawQuery(sql, args).use { c ->
      while (c.moveToNext()) {
        list.add(
          HistoryEntry(
            id = c.getLong(0),
            title = c.getString(1),
            url = c.getString(2),
            visitedAt = c.getLong(3),
            visitCount = c.getInt(4),
          )
        )
      }
    }
    return list
  }

  fun deleteHistoryEntry(id: Long) {
    writableDatabase.delete("history", "id = ?", arrayOf(id.toString()))
  }

  fun clearHistorySince(sinceTimestampMs: Long) {
    if (sinceTimestampMs <= 0L) {
      writableDatabase.delete("history", null, null)
    } else {
      writableDatabase.delete("history", "visited_at >= ?", arrayOf(sinceTimestampMs.toString()))
    }
  }

  // --- Downloads ---

  fun insertDownload(record: DownloadRecord): Long {
    val values = ContentValues().apply {
      put("file_name", record.fileName)
      put("url", record.url)
      put("mime_type", record.mimeType)
      put("total_bytes", record.totalBytes)
      put("downloaded_bytes", record.downloadedBytes)
      put("status", record.status.name)
      put("local_uri", record.localUri)
      put("error_message", record.errorMessage)
      put("routed_via_tor", if (record.routedViaTor) 1 else 0)
      put("created_at", record.createdAt)
    }
    return writableDatabase.insert("downloads", null, values)
  }

  fun updateDownload(
    id: Long,
    downloadedBytes: Long,
    totalBytes: Long,
    status: DownloadStatus,
    localUri: String? = null,
    errorMessage: String? = null,
  ) {
    val values = ContentValues().apply {
      put("downloaded_bytes", downloadedBytes)
      put("total_bytes", totalBytes)
      put("status", status.name)
      if (localUri != null) put("local_uri", localUri)
      put("error_message", errorMessage)
    }
    writableDatabase.update("downloads", values, "id = ?", arrayOf(id.toString()))
  }

  fun getDownloads(): List<DownloadRecord> {
    val list = mutableListOf<DownloadRecord>()
    readableDatabase.rawQuery(
      "SELECT id, file_name, url, mime_type, total_bytes, downloaded_bytes, status, local_uri, error_message, routed_via_tor, created_at FROM downloads ORDER BY created_at DESC",
      null,
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          DownloadRecord(
            id = c.getLong(0),
            fileName = c.getString(1),
            url = c.getString(2),
            mimeType = c.getString(3),
            totalBytes = c.getLong(4),
            downloadedBytes = c.getLong(5),
            status = runCatching { DownloadStatus.valueOf(c.getString(6)) }
              .getOrDefault(DownloadStatus.FAILED),
            localUri = c.getString(7),
            errorMessage = c.getString(8),
            routedViaTor = c.getInt(9) == 1,
            createdAt = c.getLong(10),
          )
        )
      }
    }
    return list
  }

  fun deleteDownload(id: Long) {
    writableDatabase.delete("downloads", "id = ?", arrayOf(id.toString()))
  }

  fun clearDownloads() {
    writableDatabase.delete("downloads", null, null)
  }

  // --- Per-Site Shields ---

  fun getShieldDisabledHosts(): Set<String> {
    val set = mutableSetOf<String>()
    readableDatabase.rawQuery("SELECT host FROM site_shields WHERE shields_enabled = 0", null)
      .use { c ->
        while (c.moveToNext()) set.add(c.getString(0))
      }
    return set
  }

  fun setSiteShieldsEnabled(host: String, enabled: Boolean) {
    val normalized = host.trim().lowercase().removePrefix("www.")
    if (normalized.isEmpty()) return
    if (enabled) {
      writableDatabase.delete("site_shields", "host = ?", arrayOf(normalized))
    } else {
      writableDatabase.insertWithOnConflict(
        "site_shields",
        null,
        ContentValues().apply {
          put("host", normalized)
          put("shields_enabled", 0)
        },
        SQLiteDatabase.CONFLICT_REPLACE,
      )
    }
  }

  // --- Saved Tabs ---

  fun saveTabs(tabs: List<SavedTab>) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("saved_tabs", null, null)
      tabs.forEach { t ->
        db.insert(
          "saved_tabs",
          null,
          ContentValues().apply {
            put("id", t.id)
            put("url", t.url)
            put("title", t.title)
            put("position", t.position)
            put("is_active", if (t.isActive) 1 else 0)
          },
        )
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun getSavedTabs(): List<SavedTab> {
    val list = mutableListOf<SavedTab>()
    readableDatabase.rawQuery(
      "SELECT id, url, title, position, is_active FROM saved_tabs ORDER BY position ASC",
      null,
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          SavedTab(
            id = c.getString(0),
            url = c.getString(1),
            title = c.getString(2),
            position = c.getInt(3),
            isActive = c.getInt(4) == 1,
          )
        )
      }
    }
    return list
  }

  // --- Speed Dial Shortcuts ---

  fun getShortcuts(): List<SpeedDialShortcut> {
    val list = mutableListOf<SpeedDialShortcut>()
    readableDatabase.rawQuery(
      "SELECT id, title, url, badge, accent_argb FROM shortcuts ORDER BY id ASC",
      null,
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          SpeedDialShortcut(
            id = c.getLong(0),
            title = c.getString(1),
            url = c.getString(2),
            badge = c.getString(3),
            accentArgb = c.getLong(4),
          )
        )
      }
    }
    return list
  }

  fun addShortcut(title: String, url: String, accentArgb: Long = 0xFF5B3FD9L): Long {
    val badge = title.trim().take(3).uppercase().ifBlank { "WEB" }
    return writableDatabase.insertWithOnConflict(
      "shortcuts",
      null,
      ContentValues().apply {
        put("title", title.trim().ifBlank { UrlUtils.displayHost(url).ifBlank { url } })
        put("url", url.trim())
        put("badge", badge)
        put("accent_argb", accentArgb)
      },
      SQLiteDatabase.CONFLICT_REPLACE,
    )
  }

  fun deleteShortcut(id: Long) {
    writableDatabase.delete("shortcuts", "id = ?", arrayOf(id.toString()))
  }

  companion object {
    private const val DB_NAME = "oganesson_browser.db"
    private const val DB_VERSION = 1
  }
}
