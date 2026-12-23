package com.oganesson.browser.tor

data class BootstrapInfo(
  val progress: Int,
  val summary: String,
)

object TorBootstrapParser {
  private val PROGRESS_REGEX = Regex("""PROGRESS=(\d+)""")
  private val SUMMARY_REGEX = Regex("""SUMMARY="([^"]*)"""")

  fun parse(rawStatus: String?): BootstrapInfo? {
    if (rawStatus.isNullOrBlank()) return null
    val progress = PROGRESS_REGEX.find(rawStatus)
      ?.groupValues
      ?.getOrNull(1)
      ?.toIntOrNull()
      ?.coerceIn(0, 100)
      ?: return null
    val summary = SUMMARY_REGEX.find(rawStatus)
      ?.groupValues
      ?.getOrNull(1)
      ?.takeIf { it.isNotBlank() }
      ?: if (progress >= 100) "Connected" else "Connecting…"
    return BootstrapInfo(progress = progress, summary = summary)
  }
}
