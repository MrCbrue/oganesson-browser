package com.oganesson.browser.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oganesson.browser.R
import com.oganesson.browser.core.SearchEngine
import com.oganesson.browser.core.TorStatus
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.data.HistoryEntry
import com.oganesson.browser.data.ShieldStats
import com.oganesson.browser.data.SpeedDialShortcut
import com.oganesson.browser.ui.theme.ShieldEmerald
import com.oganesson.browser.ui.theme.TorPurple

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewTabPage(
  isIncognito: Boolean,
  searchEngine: SearchEngine,
  shieldsEnabled: Boolean,
  shieldStats: ShieldStats,
  torEnabled: Boolean,
  torStatus: TorStatus,
  shortcuts: List<SpeedDialShortcut>,
  recentHistory: List<HistoryEntry>,
  onSearchClick: () -> Unit,
  onNavigate: (String) -> Unit,
  onToggleTor: () -> Unit,
  onOpenTorSheet: () -> Unit,
  onAddShortcut: (title: String, url: String) -> Unit,
  onDeleteShortcut: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showAddShortcutDialog by remember { mutableStateOf(false) }
  var shortcutToDelete by remember { mutableStateOf<SpeedDialShortcut?>(null) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Brand Header
    item {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isIncognito) {
          Box(
            modifier = Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_incognito),
              contentDescription = "Incognito",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(34.dp),
            )
          }
          Text(
            text = "Oganesson Incognito",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        } else {
          Image(
            painter = painterResource(R.drawable.ic_oganesson_mark),
            contentDescription = "Oganesson",
            modifier = Modifier.size(64.dp),
          )
          Text(
            text = "Oganesson",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }

        // Subtle status pill
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusBadge(
            text = if (shieldsEnabled) "Shields ON" else "Shields OFF",
            accent = if (shieldsEnabled) ShieldEmerald else MaterialTheme.colorScheme.outline,
          )
          StatusBadge(
            text = when (torStatus) {
              is TorStatus.Active -> "Built-in Tor: ON"
              is TorStatus.Bootstrapping -> "Tor: ${torStatus.progress}%"
              is TorStatus.Error -> "Tor: Error"
              is TorStatus.Unsupported -> "Tor: N/A"
              is TorStatus.Off -> "Built-in Tor: OFF"
            },
            accent = if (torEnabled) TorPurple else MaterialTheme.colorScheme.outline,
            onClick = onOpenTorSheet,
          )
        }
      }
    }

    // Center Search Pill
    item {
      Surface(
        onClick = onSearchClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(28.dp),
          ),
      ) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "Search ${searchEngine.name} or type URL / .onion",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // Incognito explanation OR Privacy Stats Card
    item {
      if (isIncognito) {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "You're browsing privately",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Oganesson runs native Gecko Private Browsing inside the app. Browsing history is never saved, and in-memory private cookies & storage are cleared when Incognito tabs close.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "For network-level anonymity, enable Built-in Tor from the bottom bar.",
              style = MaterialTheme.typography.bodySmall,
              color = TorPurple,
            )
          }
        }
      } else {
        PrivacyDashboardCard(
          shieldStats = shieldStats,
          torEnabled = torEnabled,
          torStatus = torStatus,
          onToggleTor = onToggleTor,
          onOpenTorSheet = onOpenTorSheet,
        )
      }
    }

    // Speed Dial Shortcuts Grid
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Shortcuts",
            style = MaterialTheme.typography.titleMedium,
          )
          TextButton(onClick = { showAddShortcutDialog = true }) {
            Icon(
              painter = painterResource(R.drawable.ic_add),
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add")
          }
        }

        val rows = shortcuts.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          rows.forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              rowItems.forEach { shortcut ->
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  modifier = Modifier
                    .weight(1f)
                    .combinedClickable(
                      onClick = { onNavigate(shortcut.url) },
                      onLongClick = { shortcutToDelete = shortcut },
                    ),
                ) {
                  Column(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(shortcut.accentArgb)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = shortcut.badge.take(3),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                    Text(
                      text = shortcut.title,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      textAlign = TextAlign.Center,
                    )
                  }
                }
              }
              repeat(3 - rowItems.size) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    // Recently Visited strip (normal mode only)
    if (!isIncognito && recentHistory.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Recently Visited",
            style = MaterialTheme.typography.titleMedium,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(recentHistory.take(8), key = { it.id }) { entry ->
              Surface(
                onClick = { onNavigate(entry.url) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(168.dp),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = UrlUtils.displayHost(entry.url).ifBlank { entry.url },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddShortcutDialog) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddShortcutDialog = false },
      title = { Text("Add Shortcut") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Name") },
            singleLine = true,
          )
          OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("URL") },
            placeholder = { Text("example.com") },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        TextButton(
          enabled = url.isNotBlank(),
          onClick = {
            onAddShortcut(title, url)
            showAddShortcutDialog = false
          },
        ) { Text("Add") }
      },
      dismissButton = {
        TextButton(onClick = { showAddShortcutDialog = false }) { Text("Cancel") }
      },
    )
  }

  shortcutToDelete?.let { target ->
    AlertDialog(
      onDismissRequest = { shortcutToDelete = null },
      title = { Text("Remove Shortcut") },
      text = { Text("Remove \"${target.title}\" from your New Tab Page?") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteShortcut(target.id)
            shortcutToDelete = null
          }
        ) { Text("Remove") }
      },
      dismissButton = {
        TextButton(onClick = { shortcutToDelete = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun PrivacyDashboardCard(
  shieldStats: ShieldStats,
  torEnabled: Boolean,
  torStatus: TorStatus,
  onToggleTor: () -> Unit,
  onOpenTorSheet: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
        Text(
          text = shieldStats.totalTrackersBlocked.toString(),
          style = MaterialTheme.typography.titleLarge,
          color = ShieldEmerald,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Trackers Blocked",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
        Text(
          text = shieldStats.totalHttpsUpgrades.toString(),
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "HTTPS Upgrades",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(12.dp))
          .clickable { if (torEnabled) onOpenTorSheet() else onToggleTor() }
          .padding(vertical = 4.dp),
      ) {
        Text(
          text = when (torStatus) {
            is TorStatus.Active -> "ON"
            is TorStatus.Bootstrapping -> "${torStatus.progress}%"
            else -> "OFF"
          },
          style = MaterialTheme.typography.titleLarge,
          color = if (torEnabled) TorPurple else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Built-in Tor",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun StatusBadge(
  text: String,
  accent: Color,
  onClick: (() -> Unit)? = null,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = accent.copy(alpha = 0.14f),
    modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = accent,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}
