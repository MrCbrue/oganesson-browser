package com.oganesson.browser.core

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class SearchEngine(
  val id: String,
  val name: String,
  val queryUrlTemplate: String,
  val homeUrl: String,
  val tagline: String,
) {
  fun buildSearchUrl(query: String): String {
    val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())
    return queryUrlTemplate.replace("%s", encoded)
  }
}

object SearchEngines {
  val DUCKDUCKGO = SearchEngine(
    id = "duckduckgo",
    name = "DuckDuckGo",
    queryUrlTemplate = "https://duckduckgo.com/?q=%s",
    homeUrl = "https://duckduckgo.com",
    tagline = "Privacy-first search (default)",
  )
  val BRAVE = SearchEngine(
    id = "brave",
    name = "Brave Search",
    queryUrlTemplate = "https://search.brave.com/search?q=%s",
    homeUrl = "https://search.brave.com",
    tagline = "Independent index, private search",
  )
  val STARTPAGE = SearchEngine(
    id = "startpage",
    name = "Startpage",
    queryUrlTemplate = "https://www.startpage.com/sp/search?query=%s",
    homeUrl = "https://www.startpage.com",
    tagline = "Anonymized search proxy",
  )
  val MOJEEK = SearchEngine(
    id = "mojeek",
    name = "Mojeek",
    queryUrlTemplate = "https://www.mojeek.com/search?q=%s",
    homeUrl = "https://www.mojeek.com",
    tagline = "Independent no-tracking crawler",
  )
  val ECOSIA = SearchEngine(
    id = "ecosia",
    name = "Ecosia",
    queryUrlTemplate = "https://www.ecosia.org/search?q=%s",
    homeUrl = "https://www.ecosia.org",
    tagline = "Climate-friendly search",
  )
  val WIKIPEDIA = SearchEngine(
    id = "wikipedia",
    name = "Wikipedia",
    queryUrlTemplate = "https://en.wikipedia.org/w/index.php?search=%s",
    homeUrl = "https://en.wikipedia.org",
    tagline = "Encyclopedia search",
  )

  val all: List<SearchEngine> = listOf(
    DUCKDUCKGO,
    BRAVE,
    STARTPAGE,
    MOJEEK,
    ECOSIA,
    WIKIPEDIA,
  )

  fun byId(id: String): SearchEngine =
    all.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DUCKDUCKGO
}
