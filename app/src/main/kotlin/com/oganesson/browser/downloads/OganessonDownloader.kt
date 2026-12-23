package com.oganesson.browser.downloads

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.DownloadRecord
import com.oganesson.browser.data.DownloadStatus
import com.oganesson.browser.data.OganessonDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * In-app streaming download engine that saves to `Downloads/Oganesson` via MediaStore (API 29+)
 * or external Downloads dir (API 24-28), and routes downloads through the embedded Tor loopback
 * proxy whenever Tor mode is active so downloads never leak outside Tor.
 */
class OganessonDownloader(
  context: Context,
  private val database: OganessonDatabase,
  private val onDownloadsChanged: () -> Unit,
) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<Long, Job>()

  fun enqueue(
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?,
    cookieHeader: String?,
    torHttpTunnelPort: Int?,
    torSocksPort: Int?,
    torActive: Boolean,
  ): DownloadRecord {
    val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
    val fileName = UrlUtils.inferFileName(url, contentDisposition, resolvedMime)
    val initial = DownloadRecord(
      fileName = fileName,
      url = url,
      mimeType = resolvedMime,
      status = DownloadStatus.IN_PROGRESS,
      routedViaTor = torActive,
    )
    val id = database.insertDownload(initial)
    val persisted = initial.copy(id = id)
    onDownloadsChanged()

    val job = scope.launch {
      executeDownload(
        id = id,
        url = url,
        fileName = fileName,
        mimeType = resolvedMime,
        userAgent = userAgent,
        cookieHeader = cookieHeader,
        torHttpTunnelPort = torHttpTunnelPort,
        torSocksPort = torSocksPort,
        torActive = torActive,
      )
    }
    activeJobs[id] = job
    job.invokeOnCompletion { activeJobs.remove(id) }
    return persisted
  }

  fun cancel(downloadId: Long) {
    activeJobs.remove(downloadId)?.cancel()
    database.updateDownload(
      id = downloadId,
      downloadedBytes = 0L,
      totalBytes = -1L,
      status = DownloadStatus.CANCELLED,
    )
    onDownloadsChanged()
  }

  fun release() {
    activeJobs.values.forEach { it.cancel() }
    activeJobs.clear()
    scope.cancel()
  }

  private fun executeDownload(
    id: Long,
    url: String,
    fileName: String,
    mimeType: String,
    userAgent: String?,
    cookieHeader: String?,
    torHttpTunnelPort: Int?,
    torSocksPort: Int?,
    torActive: Boolean,
  ) {
    var connection: HttpURLConnection? = null
    var targetUri: Uri? = null
    try {
      require(UrlUtils.isHttpOrHttps(url)) { "Only HTTP and HTTPS downloads are permitted" }
      val proxy = if (torActive) {
        when {
          torHttpTunnelPort != null && torHttpTunnelPort in 1..65535 ->
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", torHttpTunnelPort))
          torSocksPort != null && torSocksPort in 1..65535 ->
            Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", torSocksPort))
          else -> throw IllegalStateException("Tor is enabled but no loopback proxy port is ready")
        }
      } else {
        Proxy.NO_PROXY
      }

      // Manually follow up to 5 redirects so we validate scheme & block SSRF into loopback/LAN during Tor
      var currentUrl = url
      var hops = 0
      while (true) {
        if (torActive && UrlUtils.isLocalHost(UrlUtils.extractHost(currentUrl))) {
          throw SecurityException("Blocked download to local/private host while Tor is active")
        }
        val conn = (URL(currentUrl).openConnection(proxy) as HttpURLConnection).apply {
          connectTimeout = 20_000
          readTimeout = 30_000
          instanceFollowRedirects = false
          if (!userAgent.isNullOrBlank()) setRequestProperty("User-Agent", userAgent)
          if (!cookieHeader.isNullOrBlank() && hops == 0) setRequestProperty("Cookie", cookieHeader)
        }
        connection = conn
        val code = conn.responseCode
        if (code in listOf(301, 302, 303, 307, 308)) {
          val location = conn.getHeaderField("Location")
          conn.disconnect()
          connection = null
          if (location.isNullOrBlank() || hops >= MAX_REDIRECTS) {
            throw IllegalStateException("Too many or invalid redirects")
          }
          val resolved = URL(URL(currentUrl), location).toString()
          if (!UrlUtils.isHttpOrHttps(resolved)) {
            throw SecurityException("Blocked redirect to unsupported scheme")
          }
          currentUrl = resolved
          hops += 1
          continue
        }
        if (code !in 200..299) {
          throw IllegalStateException("HTTP $code ${conn.responseMessage ?: ""}".trim())
        }
        break
      }

      val activeConn = connection ?: throw IllegalStateException("Connection unavailable")
      val totalBytes = activeConn.contentLengthLong
      val output = openDestinationStream(fileName, mimeType)
      targetUri = output.first

      var downloaded = 0L
      var lastNotifyMs = 0L
      val buffer = ByteArray(16 * 1024)

      activeConn.inputStream.use { input ->
        output.second.use { out ->
          while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            out.write(buffer, 0, read)
            downloaded += read
            val now = System.currentTimeMillis()
            if (now - lastNotifyMs >= 400L) {
              lastNotifyMs = now
              database.updateDownload(
                id = id,
                downloadedBytes = downloaded,
                totalBytes = totalBytes,
                status = DownloadStatus.IN_PROGRESS,
                localUri = targetUri?.toString(),
              )
              onDownloadsChanged()
            }
          }
          out.flush()
        }
      }

      markMediaStoreComplete(targetUri)
      database.updateDownload(
        id = id,
        downloadedBytes = downloaded,
        totalBytes = if (totalBytes > 0) totalBytes else downloaded,
        status = DownloadStatus.COMPLETED,
        localUri = targetUri?.toString(),
      )
      onDownloadsChanged()
    } catch (_: CancellationException) {
      cleanupFailedTarget(targetUri)
      database.updateDownload(
        id = id,
        downloadedBytes = 0L,
        totalBytes = -1L,
        status = DownloadStatus.CANCELLED,
      )
      onDownloadsChanged()
    } catch (e: Exception) {
      cleanupFailedTarget(targetUri)
      database.updateDownload(
        id = id,
        downloadedBytes = 0L,
        totalBytes = -1L,
        status = DownloadStatus.FAILED,
        errorMessage = e.localizedMessage ?: "Download failed",
      )
      onDownloadsChanged()
    } finally {
      connection?.disconnect()
    }
  }

  private fun openDestinationStream(fileName: String, mimeType: String): Pair<Uri?, OutputStream> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Oganesson")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
      val uri = appContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Could not create MediaStore entry")
      val stream = appContext.contentResolver.openOutputStream(uri)
        ?: throw IllegalStateException("Could not open output stream")
      return uri to stream
    } else {
      @Suppress("DEPRECATION")
      val dir = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "Oganesson",
      ).apply { mkdirs() }
      val safeName = UrlUtils.sanitizeFileName(fileName)
      var candidate = File(dir, safeName)
      if (candidate.exists()) {
        val base = safeName.substringBeforeLast('.', safeName)
        val ext = safeName.substringAfterLast('.', "")
        val suffix = if (ext.isNotEmpty() && ext != safeName) ".$ext" else ""
        candidate = File(dir, "${base}_${System.currentTimeMillis()}$suffix")
      }
      require(candidate.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
        "Blocked path traversal in download destination"
      }
      val uri = FileProvider.getUriForFile(
        appContext,
        "${appContext.packageName}.fileprovider",
        candidate,
      )
      return uri to FileOutputStream(candidate)
    }
  }

  private fun markMediaStoreComplete(uri: Uri?) {
    if (uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
      val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      runCatching { appContext.contentResolver.update(uri, values, null, null) }
    }
  }

  private fun cleanupFailedTarget(uri: Uri?) {
    if (uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
      runCatching { appContext.contentResolver.delete(uri, null, null) }
    }
  }

  companion object {
    private const val MAX_REDIRECTS = 5
  }
}
