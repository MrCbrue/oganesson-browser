package com.oganesson.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oganesson.browser.R
import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.GeckoEnginePool
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.ui.theme.TorPurple

@Composable
fun TabSwitcherScreen(
  normalTabs: List<BrowserTab>,
  incognitoTabs: List<BrowserTab>,
  activeTabId: String,
  initialShowIncognito: Boolean,
  enginePool: GeckoEnginePool,
  thumbnailVersion: Int,
  onSelectTab: (String) -> Unit,
  onDuplicateTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewTab: (incognito: Boolean) -> Unit,
  onCloseAll: (incognito: Boolean) -> Unit,
  onBack: () -> Unit,
) {
  var showingIncognito by remember { mutableStateOf(initialShowIncognito) }
  val displayedTabs = if (showingIncognito) incognitoTabs else normalTabs

  Scaffold(
    topBar = {
      Surface(
        tonalElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
          }

          SingleChoiceSegmentedButtonRow {
            SegmentedButton(
              selected = !showingIncognito,
              onClick = { showingIncognito = false },
              shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
              Text("Tabs (${normalTabs.size})")
            }
            SegmentedButton(
              selected = showingIncognito,
              onClick = { showingIncognito = true },
              shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
              Text("Incognito (${incognitoTabs.size})")
            }
          }

          TextButton(
            enabled = displayedTabs.isNotEmpty(),
            onClick = { onCloseAll(showingIncognito) },
          ) {
            Text("Close all")
          }
        }
      }
    },
    bottomBar = {
      Surface(
        tonalElevation = 3.dp,
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = { onNewTab(showingIncognito) },
            modifier = Modifier.weight(1f),
          ) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (showingIncognito) "New Incognito Tab" else "New Tab")
          }
          FilledTonalButton(
            onClick = { onNewTab(!showingIncognito) },
          ) {
            Icon(
              painterResource(if (showingIncognito) R.drawable.ic_add else R.drawable.ic_incognito),
              null,
              Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (showingIncognito) "Normal" else "Incognito")
          }
        }
      }
    },
  ) { innerPadding ->
    if (displayedTabs.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            painterResource(if (showingIncognito) R.drawable.ic_incognito else R.drawable.ic_oganesson_mark),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
          )
          Text(
            text = if (showingIncognito) "No Incognito tabs open" else "No open tabs",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = if (showingIncognito) {
              "Incognito tabs use an isolated Gecko Private Browsing session with screenshot protection and leave no history behind."
            } else {
              "Tap New Tab below to start browsing."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(displayedTabs, key = { it.id }) { tab ->
          val isActive = tab.id == activeTabId
          val snapshot = remember(tab.id, thumbnailVersion) {
            enginePool.getThumbnail(tab.id)?.asImageBitmap()
          }

          Card(
            shape = RoundedCornerShape(16.dp),
            border = if (isActive) {
              BorderStroke(2.dp, if (tab.isIncognito) TorPurple else MaterialTheme.colorScheme.primary)
            } else {
              BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            },
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelectTab(tab.id) },
          ) {
            Column {
              // Card header
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  painterResource(
                    if (tab.isIncognito) R.drawable.ic_incognito else R.drawable.ic_oganesson_mark
                  ),
                  contentDescription = null,
                  tint = if (tab.isIncognito) TorPurple else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = tab.displayTitle,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (!tab.isNewTabPage) {
                  IconButton(
                    onClick = { onDuplicateTab(tab.id) },
                    modifier = Modifier.size(30.dp),
                  ) {
                    Icon(
                      painterResource(R.drawable.ic_copy),
                      contentDescription = "Duplicate tab",
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
                IconButton(
                  onClick = { onCloseTab(tab.id) },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Close tab",
                    modifier = Modifier.size(16.dp),
                  )
                }
              }

              // Thumbnail preview
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(0.85f)
                  .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
              ) {
                if (snapshot != null && !tab.isNewTabPage && !tab.isIncognito) {
                  Image(
                    bitmap = snapshot,
                    contentDescription = tab.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp),
                  ) {
                    Icon(
                      painterResource(
                        if (tab.isIncognito) R.drawable.ic_incognito else R.drawable.ic_oganesson_mark
                      ),
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                      modifier = Modifier.size(36.dp),
                    )
                    Text(
                      text = if (tab.isNewTabPage) {
                        if (tab.isIncognito) "Incognito Start" else "Start Page"
                      } else {
                        UrlUtils.displayHost(tab.url).ifBlank { tab.url }
                      },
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
  }
}
