package com.oganesson.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oganesson.browser.R
import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.FindInPageState
import com.oganesson.browser.core.TorStatus
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.ui.theme.ShieldEmerald
import com.oganesson.browser.ui.theme.TorPurple

@Composable
fun BrowserTopBar(
  tab: BrowserTab,
  torStatus: TorStatus,
  shieldsActiveOnPage: Boolean,
  findInPage: FindInPageState,
  onOmniboxClick: () -> Unit,
  onPageInfoClick: () -> Unit,
  onReloadOrStop: () -> Unit,
  onFindQueryChange: (String) -> Unit,
  onFindPrev: () -> Unit,
  onFindNext: () -> Unit,
  onCloseFind: () -> Unit,
) {
  Surface(
    tonalElevation = 2.dp,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      if (findInPage.isActive) {
        FindInPageTopBar(
          state = findInPage,
          onQueryChange = onFindQueryChange,
          onPrev = onFindPrev,
          onNext = onFindNext,
          onClose = onCloseFind,
        )
      } else {
        AddressBarRow(
          tab = tab,
          torStatus = torStatus,
          shieldsActiveOnPage = shieldsActiveOnPage,
          onOmniboxClick = onOmniboxClick,
          onPageInfoClick = onPageInfoClick,
          onReloadOrStop = onReloadOrStop,
        )
      }

      // Overlay progress bar at bottom edge so top bar height NEVER animates/resizes GeckoView
      if (tab.isLoading && !tab.isNewTabPage) {
        LinearProgressIndicator(
          progress = { tab.progress.coerceIn(0, 100) / 100f },
          color = if (torStatus is TorStatus.Active) TorPurple else MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(2.5.dp),
        )
      }
    }
  }
}

@Composable
private fun AddressBarRow(
  tab: BrowserTab,
  torStatus: TorStatus,
  shieldsActiveOnPage: Boolean,
  onOmniboxClick: () -> Unit,
  onPageInfoClick: () -> Unit,
  onReloadOrStop: () -> Unit,
) {
  val isHttps = tab.url.startsWith("https://", ignoreCase = true)
  val isOnion = UrlUtils.isOnionUrl(tab.url)
  val torActive = torStatus is TorStatus.Active
  val torWarning = torStatus is TorStatus.Error || torStatus is TorStatus.Unsupported

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier
        .weight(1f)
        .height(44.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Security / Shields / Tor indicator button
        IconButton(
          onClick = onPageInfoClick,
          modifier = Modifier.size(42.dp),
        ) {
          val (iconRes, tint, desc) = when {
            torActive -> Triple(R.drawable.ic_shield, TorPurple, "Built-in Tor active")
            torWarning -> Triple(R.drawable.ic_warning, MaterialTheme.colorScheme.error, "Tor error")
            tab.isIncognito -> Triple(R.drawable.ic_incognito, MaterialTheme.colorScheme.onSurface, "Incognito")
            tab.isNewTabPage -> Triple(R.drawable.ic_search, MaterialTheme.colorScheme.onSurfaceVariant, "Search")
            (isHttps || isOnion) && shieldsActiveOnPage -> Triple(R.drawable.ic_shield, ShieldEmerald, "Shields & HTTPS")
            isHttps || isOnion -> Triple(R.drawable.ic_lock, MaterialTheme.colorScheme.primary, "Secure connection")
            else -> Triple(R.drawable.ic_warning, MaterialTheme.colorScheme.error, "Not secure")
          }
          Icon(
            painter = painterResource(iconRes),
            contentDescription = desc,
            tint = tint,
            modifier = Modifier.size(19.dp),
          )
        }

        // Address display pill
        Row(
          modifier = Modifier
            .weight(1f)
            .clickable(onClick = onOmniboxClick)
            .padding(vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val label = if (tab.isNewTabPage) {
            "Search or type URL"
          } else {
            UrlUtils.displayHost(tab.url).ifBlank { tab.url }
          }
          Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (tab.isNewTabPage) {
              MaterialTheme.colorScheme.onSurfaceVariant
            } else {
              MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )

          if (tab.trackersBlockedOnPage > 0 && !tab.isNewTabPage) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = ShieldEmerald.copy(alpha = 0.16f),
              modifier = Modifier.padding(end = 4.dp),
            ) {
              Text(
                text = "${tab.trackersBlockedOnPage}",
                style = MaterialTheme.typography.labelMedium,
                color = ShieldEmerald,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
              )
            }
          }
        }

        // Reload / Stop button (hidden on New Tab Page)
        if (!tab.isNewTabPage) {
          IconButton(
            onClick = onReloadOrStop,
            modifier = Modifier.size(40.dp),
          ) {
            Icon(
              painter = painterResource(
                if (tab.isLoading) R.drawable.ic_close else R.drawable.ic_refresh
              ),
              contentDescription = if (tab.isLoading) "Stop" else "Reload",
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FindInPageTopBar(
  state: FindInPageState,
  onQueryChange: (String) -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onClose: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    TextField(
      value = state.query,
      onValueChange = onQueryChange,
      singleLine = true,
      placeholder = { Text("Find in page") },
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { onNext() }),
      colors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
      ),
      modifier = Modifier.weight(1f),
    )
    if (state.query.isNotEmpty()) {
      Text(
        text = "${state.activeMatch}/${state.totalMatches}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
    }
    IconButton(onClick = onPrev, enabled = state.totalMatches > 0) {
      Icon(painter = painterResource(R.drawable.ic_arrow_up), contentDescription = "Previous")
    }
    IconButton(onClick = onNext, enabled = state.totalMatches > 0) {
      Icon(painter = painterResource(R.drawable.ic_arrow_down), contentDescription = "Next")
    }
    IconButton(onClick = onClose) {
      Icon(painter = painterResource(R.drawable.ic_close), contentDescription = "Close find")
    }
  }
}

@Composable
fun BrowserBottomBar(
  canGoBack: Boolean,
  canGoForward: Boolean,
  tabCount: Int,
  isIncognito: Boolean,
  torEnabled: Boolean,
  torStatus: TorStatus,
  showMenu: Boolean,
  isBookmarked: Boolean,
  isDesktopMode: Boolean,
  isNewTabPage: Boolean,
  onBack: () -> Unit,
  onForward: () -> Unit,
  onHome: () -> Unit,
  onToggleTor: () -> Unit,
  onOpenTabs: () -> Unit,
  onOpenMenu: () -> Unit,
  onDismissMenu: () -> Unit,
  onNewTab: () -> Unit,
  onNewIncognitoTab: () -> Unit,
  onToggleBookmark: () -> Unit,
  onShare: () -> Unit,
  onOpenTorSheet: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenFindInPage: () -> Unit,
  onOpenReaderMode: () -> Unit,
  onToggleDesktopMode: () -> Unit,
  onPrintPage: () -> Unit,
  onOpenClearData: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val chipLabel = when (torStatus) {
    is TorStatus.Off -> "Tor: OFF"
    is TorStatus.Bootstrapping -> "Tor: ${torStatus.progress}%"
    is TorStatus.Active -> "Tor: ON"
    is TorStatus.Error -> "Tor: Err"
    is TorStatus.Unsupported -> "Tor: N/A"
  }

  Surface(
    tonalElevation = 3.dp,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(onClick = onBack, enabled = canGoBack || !isNewTabPage) {
        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
      }
      IconButton(onClick = onForward, enabled = canGoForward) {
        Icon(painter = painterResource(R.drawable.ic_arrow_forward), contentDescription = "Forward")
      }
      IconButton(onClick = onHome) {
        Icon(painter = painterResource(R.drawable.ic_home), contentDescription = "Home")
      }

      FilterChip(
        selected = torEnabled,
        onClick = onToggleTor,
        label = {
          Text(
            text = chipLabel,
            maxLines = 1,
            fontSize = 12.sp,
            fontWeight = if (torEnabled) FontWeight.SemiBold else FontWeight.Normal,
          )
        },
        leadingIcon = {
          Icon(
            painter = painterResource(
              when (torStatus) {
                is TorStatus.Error, is TorStatus.Unsupported -> R.drawable.ic_warning
                else -> R.drawable.ic_shield
              }
            ),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
          )
        },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = when (torStatus) {
            is TorStatus.Active -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f)
            is TorStatus.Error, is TorStatus.Unsupported -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
          },
          selectedLabelColor = when (torStatus) {
            is TorStatus.Active -> MaterialTheme.colorScheme.tertiary
            is TorStatus.Error, is TorStatus.Unsupported -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
          },
          selectedLeadingIconColor = when (torStatus) {
            is TorStatus.Active -> MaterialTheme.colorScheme.tertiary
            is TorStatus.Error, is TorStatus.Unsupported -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
          },
        ),
      )

      // Chrome-style Tab Switcher Counter Square Button
      IconButton(onClick = onOpenTabs) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          border = BorderStroke(
            width = 1.8.dp,
            color = if (isIncognito) TorPurple else MaterialTheme.colorScheme.onSurface,
          ),
          color = Color.Transparent,
          modifier = Modifier.size(23.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = if (tabCount > 99) ":D" else tabCount.toString(),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (isIncognito) TorPurple else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      // Rich Chrome-style Overflow Menu
      Box {
        IconButton(onClick = onOpenMenu) {
          Icon(painter = painterResource(R.drawable.ic_more_vert), contentDescription = "Menu")
        }
        DropdownMenu(
          expanded = showMenu,
          onDismissRequest = onDismissMenu,
          modifier = Modifier.width(248.dp),
        ) {
          // Top quick icon action bar (like Chrome!)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            IconButton(
              enabled = !isNewTabPage,
              onClick = {
                onDismissMenu()
                onToggleBookmark()
              },
            ) {
              Icon(
                painter = painterResource(
                  if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_border
                ),
                contentDescription = "Bookmark",
                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
            }
            IconButton(
              enabled = !isNewTabPage,
              onClick = {
                onDismissMenu()
                onShare()
              },
            ) {
              Icon(painter = painterResource(R.drawable.ic_share), contentDescription = "Share")
            }
            IconButton(
              enabled = !isNewTabPage,
              onClick = {
                onDismissMenu()
                onPrintPage()
              },
            ) {
              Icon(painter = painterResource(R.drawable.ic_print), contentDescription = "Print / PDF")
            }
            IconButton(
              onClick = {
                onDismissMenu()
                onOpenTorSheet()
              },
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = "Tor Panel",
                tint = if (torEnabled) TorPurple else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          HorizontalDivider()

          DropdownMenuItem(
            text = { Text("New tab") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onNewTab() },
          )
          DropdownMenuItem(
            text = { Text("New Incognito tab") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_incognito), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onNewIncognitoTab() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Bookmarks") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_bookmark_border), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenBookmarks() },
          )
          DropdownMenuItem(
            text = { Text("History") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_history), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenHistory() },
          )
          DropdownMenuItem(
            text = { Text("Downloads") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_download), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenDownloads() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Find in page") },
            enabled = !isNewTabPage,
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenFindInPage() },
          )
          DropdownMenuItem(
            text = { Text("Reader mode") },
            enabled = !isNewTabPage,
            leadingIcon = { Icon(painterResource(R.drawable.ic_reader), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenReaderMode() },
          )
          DropdownMenuItem(
            text = { Text(if (isDesktopMode) "Desktop site (ON)" else "Desktop site") },
            enabled = !isNewTabPage,
            leadingIcon = {
              Icon(
                painterResource(R.drawable.ic_desktop),
                null,
                Modifier.size(20.dp),
                tint = if (isDesktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
            },
            onClick = { onDismissMenu(); onToggleDesktopMode() },
          )
          DropdownMenuItem(
            text = { Text("Built-in Tor panel") },
            leadingIcon = {
              Icon(
                painterResource(R.drawable.ic_shield),
                null,
                Modifier.size(20.dp),
                tint = if (torEnabled) TorPurple else MaterialTheme.colorScheme.onSurface,
              )
            },
            onClick = { onDismissMenu(); onOpenTorSheet() },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("Clear browsing data") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenClearData() },
          )
          DropdownMenuItem(
            text = { Text("Settings") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_settings), null, Modifier.size(20.dp)) },
            onClick = { onDismissMenu(); onOpenSettings() },
          )
        }
      }
    }
  }
}
