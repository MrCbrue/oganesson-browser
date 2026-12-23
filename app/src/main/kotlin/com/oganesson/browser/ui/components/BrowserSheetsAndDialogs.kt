package com.oganesson.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oganesson.browser.R
import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.ClearDataRequest
import com.oganesson.browser.core.ClearTimeRange
import com.oganesson.browser.core.ContextMenuTarget
import com.oganesson.browser.core.TorStatus
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.core.WebDialogRequest
import com.oganesson.browser.ui.theme.ShieldEmerald
import com.oganesson.browser.ui.theme.TorPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageInfoSheet(
  tab: BrowserTab,
  torStatus: TorStatus,
  globalShieldsEnabled: Boolean,
  siteShieldsEnabled: Boolean,
  javaScriptEnabled: Boolean,
  onToggleSiteShields: (String) -> Unit,
  onToggleDesktopMode: () -> Unit,
  onToggleJavaScript: () -> Unit,
  onCopyUrl: (String) -> Unit,
  onShareUrl: (String) -> Unit,
  onOpenTorSheet: () -> Unit,
  onDismiss: () -> Unit,
) {
  val host = UrlUtils.extractHost(tab.url)
  val isHttps = tab.url.startsWith("https://", ignoreCase = true)
  val isOnion = UrlUtils.isOnionUrl(tab.url)
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          painterResource(
            when {
              torStatus is TorStatus.Active -> R.drawable.ic_shield
              isHttps || isOnion -> R.drawable.ic_lock
              else -> R.drawable.ic_warning
            }
          ),
          contentDescription = null,
          tint = when {
            torStatus is TorStatus.Active -> TorPurple
            isHttps || isOnion -> ShieldEmerald
            else -> MaterialTheme.colorScheme.error
          },
          modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = when {
              tab.isNewTabPage -> "Oganesson Start Page"
              isOnion -> "Tor Onion Service (.onion)"
              isHttps -> "Connection is secure (HTTPS)"
              else -> "Connection is not secure (HTTP)"
            },
            style = MaterialTheme.typography.titleMedium,
          )
          if (!tab.isNewTabPage) {
            Text(
              text = tab.url,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (!tab.sslSummary.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = tab.sslSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (!tab.isNewTabPage && host.isNotEmpty()) {
        HorizontalDivider()
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Oganesson Shields for $host", style = MaterialTheme.typography.bodyLarge)
            Text(
              text = "${tab.trackersBlockedOnPage} ad/tracker request(s) blocked on this page",
              style = MaterialTheme.typography.bodySmall,
              color = ShieldEmerald,
            )
          }
          Switch(
            checked = siteShieldsEnabled,
            enabled = globalShieldsEnabled,
            onCheckedChange = { onToggleSiteShields(host) },
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Desktop site", style = MaterialTheme.typography.bodyLarge)
          Switch(checked = tab.isDesktopMode, onCheckedChange = { onToggleDesktopMode() })
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("JavaScript", style = MaterialTheme.typography.bodyLarge)
          Switch(checked = javaScriptEnabled, onCheckedChange = { onToggleJavaScript() })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { onCopyUrl(tab.url); onDismiss() },
            modifier = Modifier.weight(1f),
          ) { Text("Copy clean link") }
          OutlinedButton(
            onClick = { onShareUrl(tab.url); onDismiss() },
            modifier = Modifier.weight(1f),
          ) { Text("Share") }
        }
      }

      HorizontalDivider()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onDismiss(); onOpenTorSheet() }
          .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("Built-in Tor Network", style = MaterialTheme.typography.bodyLarge)
          Text(
            text = when (torStatus) {
              is TorStatus.Active -> "Connected (${torStatus.proxyRule})"
              is TorStatus.Bootstrapping -> "Connecting (${torStatus.progress}%)…"
              is TorStatus.Error -> "Error: ${torStatus.message}"
              is TorStatus.Unsupported -> "Embedded proxy unavailable"
              is TorStatus.Off -> "Off (direct connection)"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (torStatus is TorStatus.Active) TorPurple else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text("Manage", color = TorPurple, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorControlSheet(
  torEnabled: Boolean,
  torStatus: TorStatus,
  onSetTorEnabled: (Boolean) -> Unit,
  onNewCircuit: () -> Unit,
  onNewIdentity: () -> Unit,
  onOpenTorCheck: () -> Unit,
  onOpenDuckDuckGoOnion: () -> Unit,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
) {
  val logs = when (torStatus) {
    is TorStatus.Bootstrapping -> torStatus.logLines
    is TorStatus.Active -> torStatus.logLines
    is TorStatus.Error -> torStatus.logLines
    else -> emptyList()
  }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val torAccent = MaterialTheme.colorScheme.tertiary

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            painterResource(R.drawable.ic_shield),
            contentDescription = null,
            tint = torAccent,
            modifier = Modifier.size(28.dp),
          )
          Spacer(Modifier.width(10.dp))
          Column {
            Text("Built-in Tor Network", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Embedded Tor 0.4.9 inside Oganesson (off by default)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(checked = torEnabled, onCheckedChange = onSetTorEnabled)
      }

      if (torStatus is TorStatus.Bootstrapping) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          LinearProgressIndicator(
            progress = { torStatus.progress.coerceIn(0, 100) / 100f },
            color = torAccent,
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = "${torStatus.progress}% — ${torStatus.summary}",
            style = MaterialTheme.typography.bodySmall,
            color = torAccent,
          )
        }
      }

      if (torStatus is TorStatus.Active) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = torAccent.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Connected to the Tor network",
              style = MaterialTheme.typography.titleMedium,
              color = torAccent,
            )
            Text(
              text = "In-app tunnel: ${torStatus.proxyRule}  •  SOCKS5: ${torStatus.socksPort}",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              text = "Downloads, browsing, and DNS (.onion included) are routed through Tor inside Oganesson's bundled Gecko engine. WebRTC and geolocation are automatically blocked.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = { onNewCircuit() },
            modifier = Modifier.weight(1f),
          ) { Text("New Circuit") }
          OutlinedButton(
            onClick = { onDismiss(); onOpenTorCheck() },
            modifier = Modifier.weight(1f),
          ) { Text("Check Tor") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { onNewIdentity() },
            modifier = Modifier.weight(1f),
          ) { Text("New Identity") }
          OutlinedButton(
            onClick = { onDismiss(); onOpenDuckDuckGoOnion() },
            modifier = Modifier.weight(1f),
          ) { Text("DDG .onion") }
        }
      }

      if (torStatus is TorStatus.Error) {
        Text(
          text = torStatus.message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
          Text("Retry Connection")
        }
      }

      if (logs.isNotEmpty()) {
        Text("Bootstrap log (newest first)", style = MaterialTheme.typography.labelMedium)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 140.dp),
        ) {
          LazyColumn(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            items(logs.takeLast(12).reversed()) { line ->
              Text(
                text = line,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Text(
        text = "Self-contained: both the Gecko browser engine (libxul.so) and Tor daemon (libtor.so) are bundled inside Oganesson with zero Android System WebView or Google services.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun TorBlockingOverlay(
  torStatus: TorStatus,
  onRetry: () -> Unit,
  onTurnOffTor: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    when (torStatus) {
      is TorStatus.Bootstrapping -> {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              painterResource(R.drawable.ic_shield),
              contentDescription = null,
              tint = TorPurple,
              modifier = Modifier.size(40.dp),
            )
            Text(
              text = "Connecting Built-in Tor (${torStatus.progress}%)",
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center,
            )
            LinearProgressIndicator(
              progress = { torStatus.progress.coerceIn(0, 100) / 100f },
              color = TorPurple,
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text = torStatus.summary,
              style = MaterialTheme.typography.bodySmall,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "Navigation is paused until Tor finishes connecting so traffic never leaks over your direct connection.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            OutlinedButton(onClick = onTurnOffTor) {
              Text("Cancel & Turn Off Tor")
            }
          }
        }
      }
      is TorStatus.Error -> {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
          Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              painterResource(R.drawable.ic_warning),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(38.dp),
            )
            Text("Built-in Tor Error", style = MaterialTheme.typography.titleLarge)
            Text(torStatus.message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(onClick = onRetry) { Text("Retry") }
              TextButton(onClick = onTurnOffTor) { Text("Turn Off Tor") }
            }
          }
        }
      }
      is TorStatus.Unsupported -> {
        Card(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              painterResource(R.drawable.ic_warning),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(38.dp),
            )
            Text("Built-in Tor Proxy Unavailable", style = MaterialTheme.typography.titleMedium)
            Text(
              "Restart Oganesson to reinitialize the bundled Gecko proxy engine, or turn off Tor to browse directly.",
              style = MaterialTheme.typography.bodyMedium,
              textAlign = TextAlign.Center,
            )
            Button(onClick = onTurnOffTor) { Text("Turn Off Tor") }
          }
        }
      }
      else -> Unit
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkContextMenuSheet(
  target: ContextMenuTarget,
  onOpenNewTab: (String) -> Unit,
  onOpenIncognitoTab: (String) -> Unit,
  onCopy: (String) -> Unit,
  onShare: (String) -> Unit,
  onDownload: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = target.url,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
      )
      HorizontalDivider()
      ContextActionRow("Open in new tab", R.drawable.ic_open_new) {
        onOpenNewTab(target.url); onDismiss()
      }
      ContextActionRow("Open in Incognito tab", R.drawable.ic_incognito) {
        onOpenIncognitoTab(target.url); onDismiss()
      }
      ContextActionRow("Copy clean link", R.drawable.ic_copy) {
        onCopy(target.url); onDismiss()
      }
      ContextActionRow("Share link", R.drawable.ic_share) {
        onShare(target.url); onDismiss()
      }
      ContextActionRow(
        if (target.isImage) "Download image" else "Download link",
        R.drawable.ic_download,
      ) {
        onDownload(target.url); onDismiss()
      }
    }
  }
}

@Composable
private fun ContextActionRow(label: String, iconRes: Int, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 20.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(14.dp))
    Text(label, style = MaterialTheme.typography.bodyLarge)
  }
}

@Composable
fun WebDialogHost(
  dialog: WebDialogRequest,
  onDismiss: () -> Unit,
) {
  when (dialog) {
    is WebDialogRequest.JsAlert -> {
      AlertDialog(
        onDismissRequest = { dialog.onConfirm(); onDismiss() },
        title = { Text(dialog.title) },
        text = { Text(dialog.message) },
        confirmButton = {
          TextButton(onClick = { dialog.onConfirm(); onDismiss() }) { Text("OK") }
        },
      )
    }
    is WebDialogRequest.JsConfirm -> {
      AlertDialog(
        onDismissRequest = { dialog.onResult(false); onDismiss() },
        title = { Text(dialog.title) },
        text = { Text(dialog.message) },
        confirmButton = {
          TextButton(onClick = { dialog.onResult(true); onDismiss() }) { Text("OK") }
        },
        dismissButton = {
          TextButton(onClick = { dialog.onResult(false); onDismiss() }) { Text("Cancel") }
        },
      )
    }
    is WebDialogRequest.JsPrompt -> {
      var text by remember(dialog) { mutableStateOf(dialog.defaultValue) }
      AlertDialog(
        onDismissRequest = { dialog.onResult(null); onDismiss() },
        title = { Text(dialog.title) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(dialog.message)
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
          }
        },
        confirmButton = {
          TextButton(onClick = { dialog.onResult(text); onDismiss() }) { Text("OK") }
        },
        dismissButton = {
          TextButton(onClick = { dialog.onResult(null); onDismiss() }) { Text("Cancel") }
        },
      )
    }
    is WebDialogRequest.SitePermission -> {
      AlertDialog(
        onDismissRequest = { dialog.onResult(false); onDismiss() },
        title = { Text("Site Permission Request") },
        text = { Text("${dialog.origin} wants access to: ${dialog.label}.") },
        confirmButton = {
          TextButton(onClick = { dialog.onResult(true); onDismiss() }) { Text("Allow") }
        },
        dismissButton = {
          TextButton(onClick = { dialog.onResult(false); onDismiss() }) { Text("Block") }
        },
      )
    }
    is WebDialogRequest.MediaPermission -> {
      AlertDialog(
        onDismissRequest = { dialog.callback.reject(); onDismiss() },
        title = { Text("Media Permission Request") },
        text = {
          Text("${dialog.origin} wants access to: ${dialog.resources.joinToString(", ")}.")
        },
        confirmButton = {
          TextButton(onClick = {
            dialog.callback.grant(dialog.videoSource, dialog.audioSource)
            onDismiss()
          }) { Text("Allow") }
        },
        dismissButton = {
          TextButton(onClick = { dialog.callback.reject(); onDismiss() }) { Text("Deny") }
        },
      )
    }
  }
}

@Composable
fun ClearBrowsingDataDialog(
  onDismiss: () -> Unit,
  onConfirm: (ClearDataRequest) -> Unit,
) {
  var clearHistory by remember { mutableStateOf(true) }
  var clearCookies by remember { mutableStateOf(true) }
  var clearCache by remember { mutableStateOf(true) }
  var clearDownloads by remember { mutableStateOf(false) }
  var range by remember { mutableStateOf(ClearTimeRange.ALL_TIME) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Clear browsing data") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Time range", style = MaterialTheme.typography.labelMedium)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(ClearTimeRange.LAST_HOUR, ClearTimeRange.LAST_24_HOURS, ClearTimeRange.ALL_TIME)
            .forEach { option ->
              FilterChip(
                selected = range == option,
                onClick = { range = option },
                label = {
                  Text(
                    when (option) {
                      ClearTimeRange.LAST_HOUR -> "1h"
                      ClearTimeRange.LAST_24_HOURS -> "24h"
                      else -> "All"
                    }
                  )
                },
              )
            }
        }
        Spacer(Modifier.height(4.dp))
        ClearCheckRow("Browsing history", clearHistory) { clearHistory = it }
        ClearCheckRow("Cookies & site data", clearCookies) { clearCookies = it }
        ClearCheckRow("Cached images & files", clearCache) { clearCache = it }
        ClearCheckRow("Downloads list", clearDownloads) { clearDownloads = it }
      }
    },
    confirmButton = {
      TextButton(
        enabled = clearHistory || clearCookies || clearCache || clearDownloads,
        onClick = {
          onConfirm(
            ClearDataRequest(
              clearHistory = clearHistory,
              clearCookies = clearCookies,
              clearCache = clearCache,
              clearDownloads = clearDownloads,
              timeRange = range,
            )
          )
        },
      ) { Text("Clear data", color = MaterialTheme.colorScheme.error) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun ClearCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onChange(!checked) },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(checked = checked, onCheckedChange = onChange)
    Spacer(Modifier.width(6.dp))
    Text(label, style = MaterialTheme.typography.bodyMedium)
  }
}
