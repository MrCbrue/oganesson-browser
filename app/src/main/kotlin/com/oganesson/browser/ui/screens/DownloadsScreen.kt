package com.oganesson.browser.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oganesson.browser.R
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.DownloadRecord
import com.oganesson.browser.data.DownloadStatus
import com.oganesson.browser.ui.theme.ShieldEmerald
import com.oganesson.browser.ui.theme.TorPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
  downloads: List<DownloadRecord>,
  onOpenDownload: (DownloadRecord) -> Unit,
  onCancelDownload: (Long) -> Unit,
  onDeleteDownload: (Long) -> Unit,
  onClearAll: () -> Unit,
  onBack: () -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Downloads") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
          }
        },
        actions = {
          TextButton(onClick = onClearAll, enabled = downloads.isNotEmpty()) {
            Text("Clear list")
          }
        },
      )
    },
  ) { innerPadding ->
    if (downloads.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            painterResource(R.drawable.ic_download),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp),
          )
          Text("No downloads yet", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Files are saved to Downloads/Oganesson and automatically routed through Tor when Tor mode is ON.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        items(downloads, key = { it.id }) { item ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = item.status == DownloadStatus.COMPLETED) {
                onOpenDownload(item)
              }
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                painterResource(R.drawable.ic_download),
                contentDescription = null,
                tint = when (item.status) {
                  DownloadStatus.COMPLETED -> ShieldEmerald
                  DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                  else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  if (item.routedViaTor) {
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = TorPurple.copy(alpha = 0.16f),
                    ) {
                      Text(
                        text = "Tor",
                        style = MaterialTheme.typography.labelMedium,
                        color = TorPurple,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                      )
                    }
                  }
                }
                val detail = when (item.status) {
                  DownloadStatus.IN_PROGRESS ->
                    "${UrlUtils.formatBytes(item.downloadedBytes)} / ${UrlUtils.formatBytes(item.totalBytes)}"
                  DownloadStatus.COMPLETED ->
                    "Completed • ${UrlUtils.formatBytes(item.downloadedBytes)}"
                  DownloadStatus.FAILED ->
                    "Failed • ${item.errorMessage ?: "Network error"}"
                  DownloadStatus.CANCELLED -> "Cancelled"
                }
                Text(
                  text = detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (item.status == DownloadStatus.IN_PROGRESS) {
                IconButton(onClick = { onCancelDownload(item.id) }) {
                  Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancel")
                }
              } else {
                IconButton(onClick = { onDeleteDownload(item.id) }) {
                  Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete", modifier = Modifier.size(18.dp))
                }
              }
            }

            if (item.status == DownloadStatus.IN_PROGRESS) {
              if (item.totalBytes > 0L) {
                LinearProgressIndicator(
                  progress = { (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth(),
                )
              } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              }
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        }
      }
    }
  }
}
