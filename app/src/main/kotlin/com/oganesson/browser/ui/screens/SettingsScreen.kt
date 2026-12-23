package com.oganesson.browser.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oganesson.browser.BuildConfig
import com.oganesson.browser.R
import com.oganesson.browser.core.SearchEngines
import com.oganesson.browser.data.BrowserSettings
import com.oganesson.browser.data.ShieldStats
import com.oganesson.browser.ui.theme.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  settings: BrowserSettings,
  shieldStats: ShieldStats,
  shieldsRuleCount: Int,
  shieldDisabledHosts: Set<String>,
  onSelectSearchEngine: (String) -> Unit,
  onSetThemeMode: (ThemeMode) -> Unit,
  onSetDynamicColor: (Boolean) -> Unit,
  onSetWebDarkMode: (Boolean) -> Unit,
  onSetShieldsEnabled: (Boolean) -> Unit,
  onReenableSiteShields: (String) -> Unit,
  onSetHttpsOnlyMode: (Boolean) -> Unit,
  onSetJavaScriptEnabled: (Boolean) -> Unit,
  onSetBlockThirdPartyCookies: (Boolean) -> Unit,
  onSetDoNotTrack: (Boolean) -> Unit,
  onSetResistFingerprinting: (Boolean) -> Unit,
  onSetBlockScreenshots: (Boolean) -> Unit,
  onSetTorEnabled: (Boolean) -> Unit,
  onSetClearCookiesOnTorOff: (Boolean) -> Unit,
  onSetPauseHistoryInTor: (Boolean) -> Unit,
  onSetRestoreTabsOnLaunch: (Boolean) -> Unit,
  onSetTextZoom: (Int) -> Unit,
  onOpenTorSheet: () -> Unit,
  onOpenClearData: () -> Unit,
  onBack: () -> Unit,
) {
  var showSearchEngineDialog by remember { mutableStateOf(false) }
  var showPausedSitesDialog by remember { mutableStateOf(false) }
  val activeEngine = SearchEngines.byId(settings.searchEngineId)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Settings") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(bottom = 32.dp),
    ) {
      // Search
      item { SectionHeader("Search") }
      item {
        ClickableSettingRow(
          title = "Search engine",
          subtitle = "${activeEngine.name} — ${activeEngine.tagline}",
          onClick = { showSearchEngineDialog = true },
        )
      }

      // Privacy & Oganesson Shields
      item { HorizontalDivider(); SectionHeader("Privacy & Oganesson Shields") }
      item {
        ToggleSettingRow(
          title = "Oganesson Shields (Ad & Tracker Blocker)",
          subtitle = "Blocks third-party ads & trackers ($shieldsRuleCount rules • ${shieldStats.totalTrackersBlocked} blocked, ${shieldStats.totalHttpsUpgrades} HTTPS upgrades)",
          checked = settings.shieldsEnabled,
          onCheckedChange = onSetShieldsEnabled,
        )
      }
      if (shieldDisabledHosts.isNotEmpty()) {
        item {
          ClickableSettingRow(
            title = "Shields paused sites (${shieldDisabledHosts.size})",
            subtitle = "Manage sites where Oganesson Shields are paused",
            onClick = { showPausedSitesDialog = true },
          )
        }
      }
      item {
        ToggleSettingRow(
          title = "HTTPS-Only Mode",
          subtitle = "Automatically upgrade http:// links to https:// (skips .onion & localhost)",
          checked = settings.httpsOnlyMode,
          onCheckedChange = onSetHttpsOnlyMode,
        )
      }
      item {
        ToggleSettingRow(
          title = "Block third-party cookies",
          subtitle = "Enables Gecko Total Cookie Protection (dFPI) across sites",
          checked = settings.blockThirdPartyCookies,
          onCheckedChange = onSetBlockThirdPartyCookies,
        )
      }
      item {
        ToggleSettingRow(
          title = "Send Do Not Track & Global Privacy Control",
          subtitle = "Sends GPC + DNT: 1 signals on page requests",
          checked = settings.doNotTrack,
          onCheckedChange = onSetDoNotTrack,
        )
      }
      item {
        ToggleSettingRow(
          title = "Resist Fingerprinting",
          subtitle = "Enables Gecko anti-fingerprinting (normalizes timezone, canvas, and screen metrics)",
          checked = settings.resistFingerprinting,
          onCheckedChange = onSetResistFingerprinting,
        )
      }
      item {
        ToggleSettingRow(
          title = "Block screenshots & screen recording",
          subtitle = "Enforces FLAG_SECURE across all tabs (always active in Incognito tabs)",
          checked = settings.blockScreenshots,
          onCheckedChange = onSetBlockScreenshots,
        )
      }
      item {
        ToggleSettingRow(
          title = "JavaScript",
          subtitle = "Required by most modern web apps; disable for strict hardening",
          checked = settings.javaScriptEnabled,
          onCheckedChange = onSetJavaScriptEnabled,
        )
      }
      item {
        ClickableSettingRow(
          title = "Clear browsing data",
          subtitle = "Delete history, cookies, cached files, or downloads list",
          onClick = onOpenClearData,
        )
      }

      // Built-in Tor Network
      item { HorizontalDivider(); SectionHeader("Built-in Tor Network") }
      item {
        ToggleSettingRow(
          title = "Built-in Tor routing",
          subtitle = "Off by default. Routes browsing & downloads via embedded Tor (libtor.so)",
          checked = settings.torEnabled,
          onCheckedChange = onSetTorEnabled,
        )
      }
      item {
        ToggleSettingRow(
          title = "Clear cookies when turning Tor off",
          subtitle = "Prevents session correlation between Tor and direct browsing",
          checked = settings.clearCookiesOnTorOff,
          onCheckedChange = onSetClearCookiesOnTorOff,
        )
      }
      item {
        ToggleSettingRow(
          title = "Pause browsing history while Tor is ON",
          subtitle = "Never saves pages visited over Tor (.onion sites are never recorded)",
          checked = settings.pauseHistoryInTor,
          onCheckedChange = onSetPauseHistoryInTor,
        )
      }
      item {
        ClickableSettingRow(
          title = "Tor Control Panel",
          subtitle = "View bootstrap log, ports, and request a new Tor circuit",
          onClick = onOpenTorSheet,
        )
      }

      // Appearance & Accessibility
      item { HorizontalDivider(); SectionHeader("Appearance & Accessibility") }
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("App theme", style = MaterialTheme.typography.bodyLarge)
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
              ThemeMode.SYSTEM to "System",
              ThemeMode.LIGHT to "Light",
              ThemeMode.DARK to "Dark",
            )
            modes.forEachIndexed { index, (mode, label) ->
              SegmentedButton(
                selected = settings.themeMode == mode,
                onClick = { onSetThemeMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
              ) { Text(label) }
            }
          }
        }
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        item {
          ToggleSettingRow(
            title = "Material You dynamic color",
            subtitle = "Match wallpaper palette instead of Oganesson Obsidian/Violet",
            checked = settings.dynamicColor,
            onCheckedChange = onSetDynamicColor,
          )
        }
      }
      item {
        ToggleSettingRow(
          title = "Dark web pages",
          subtitle = "Prefer dark color scheme inside bundled Gecko engine",
          checked = settings.webDarkMode,
          onCheckedChange = onSetWebDarkMode,
        )
      }
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Page text zoom", style = MaterialTheme.typography.bodyLarge)
            Text(
              "${settings.textZoom}%",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
            )
          }
          Slider(
            value = settings.textZoom.toFloat(),
            onValueChange = { onSetTextZoom((it / 5f).roundToInt() * 5) },
            valueRange = 75f..200f,
            steps = 24,
          )
        }
      }

      // Tabs & Startup
      item { HorizontalDivider(); SectionHeader("General") }
      item {
        ToggleSettingRow(
          title = "Restore tabs on startup",
          subtitle = "Reopen normal tabs when relaunching Oganesson (Incognito is never saved)",
          checked = settings.restoreTabsOnLaunch,
          onCheckedChange = onSetRestoreTabsOnLaunch,
        )
      }

      // About
      item { HorizontalDivider(); SectionHeader("About Oganesson") }
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("Oganesson Browser v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
          Text(
            "Bundled browser engine: Mozilla GeckoView 162 (in-app libxul.so)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            "Bundled Tor engine: tor-android 0.4.9.18.1 (in-app libtor.so)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            "External Google services / Android System WebView: None (100% self-contained)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (showSearchEngineDialog) {
    AlertDialog(
      onDismissRequest = { showSearchEngineDialog = false },
      title = { Text("Choose Search Engine") },
      text = {
        Column {
          SearchEngines.all.forEach { engine ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onSelectSearchEngine(engine.id)
                  showSearchEngineDialog = false
                }
                .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = engine.id == settings.searchEngineId,
                onClick = {
                  onSelectSearchEngine(engine.id)
                  showSearchEngineDialog = false
                },
              )
              Spacer(Modifier.width(8.dp))
              Column {
                Text(engine.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                  engine.tagline,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSearchEngineDialog = false }) { Text("Close") }
      },
    )
  }

  if (showPausedSitesDialog) {
    AlertDialog(
      onDismissRequest = { showPausedSitesDialog = false },
      title = { Text("Shields Paused Sites") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (shieldDisabledHosts.isEmpty()) {
            Text("Shields are active on all sites.")
          } else {
            shieldDisabledHosts.sorted().forEach { host ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(host, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onReenableSiteShields(host) }) {
                  Text("Re-enable")
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showPausedSitesDialog = false }) { Text("Done") }
      },
    )
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelMedium,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
  )
}

@Composable
private fun ToggleSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun ClickableSettingRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Text(
      subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
