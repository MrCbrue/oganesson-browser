package com.oganesson.browser.core

import org.json.JSONObject

data class ReaderArticle(
  val title: String,
  val byline: String,
  val siteName: String,
  val paragraphs: List<String>,
  val estimatedReadMinutes: Int,
)

object ReaderModeExtractor {
  fun parseJsonObject(obj: JSONObject?): ReaderArticle? {
    if (obj == null) return null
    val arr = obj.optJSONArray("paragraphs") ?: return null
    val paragraphs = buildList {
      for (i in 0 until arr.length()) {
        val line = arr.optString(i).trim()
        if (line.isNotEmpty()) add(line)
      }
    }
    if (paragraphs.isEmpty()) return null
    val wordCount = paragraphs.sumOf { it.split(Regex("\\s+")).size }
    val readMinutes = (wordCount / 200).coerceAtLeast(1)
    return ReaderArticle(
      title = obj.optString("title").ifBlank { "Reader View" },
      byline = obj.optString("byline").trim(),
      siteName = obj.optString("siteName").trim(),
      paragraphs = paragraphs,
      estimatedReadMinutes = readMinutes,
    )
  }

  /**
   * Parses either raw JSON or an escaped JSON string literal.
   */
  fun parseEvaluateResult(rawJsResult: String?): ReaderArticle? {
    if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return null
    val unwrapped = runCatching {
      if (rawJsResult.startsWith("\"") && rawJsResult.endsWith("\"")) {
        JSONObject("{\"v\":$rawJsResult}").getString("v")
      } else {
        rawJsResult
      }
    }.getOrNull() ?: return null

    return runCatching { parseJsonObject(JSONObject(unwrapped)) }.getOrNull()
  }
}
