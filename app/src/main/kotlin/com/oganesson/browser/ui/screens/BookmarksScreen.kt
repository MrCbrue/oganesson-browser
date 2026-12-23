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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oganesson.browser.R
import com.oganesson.browser.data.Bookmark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
  bookmarks: List<Bookmark>,
  onOpenUrl: (String) -> Unit,
  onSaveBookmark: (Bookmark) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onExportJson: () -> Unit,
  onImportJson: (String) -> Unit,
  onBack: () -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
  var showAddDialog by remember { mutableStateOf(false) }
  var showImportDialog by remember { mutableStateOf(false) }

  val filtered = remember(bookmarks, searchQuery) {
    if (searchQuery.isBlank()) bookmarks else {
      bookmarks.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
          it.url.contains(searchQuery, ignoreCase = true) ||
          it.folder.contains(searchQuery, ignoreCase = true)
      }
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Bookmarks") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
          }
        },
        actions = {
          TextButton(onClick = onExportJson, enabled = bookmarks.isNotEmpty()) {
            Text("Export")
          }
          TextButton(onClick = { showImportDialog = true }) {
            Text("Import")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(onClick = { showAddDialog = true }) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = "Add bookmark")
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        singleLine = true,
        placeholder = { Text("Search bookmarks…") },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp)) },
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      )

      if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = if (bookmarks.isEmpty()) "No bookmarks saved yet" else "No matching bookmarks",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
          items(filtered, key = { it.id }) { item ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenUrl(item.url) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                painterResource(R.drawable.ic_bookmark_filled),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.bodyLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${item.folder}  •  ${item.url}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(onClick = { editingBookmark = item }) {
                Icon(painterResource(R.drawable.ic_edit), contentDescription = "Edit", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onDeleteBookmark(item.id) }) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete", modifier = Modifier.size(18.dp))
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
          }
        }
      }
    }
  }

  if (showAddDialog || editingBookmark != null) {
    val initial = editingBookmark
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var folder by remember(initial) { mutableStateOf(initial?.folder ?: "Bookmarks") }

    AlertDialog(
      onDismissRequest = {
        showAddDialog = false
        editingBookmark = null
      },
      title = { Text(if (initial == null) "Add Bookmark" else "Edit Bookmark") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
          OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
          OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(
          enabled = url.isNotBlank(),
          onClick = {
            onSaveBookmark(
              Bookmark(
                id = initial?.id ?: 0L,
                title = title.ifBlank { url },
                url = url.trim(),
                folder = folder.ifBlank { "Bookmarks" },
              )
            )
            showAddDialog = false
            editingBookmark = null
          },
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false; editingBookmark = null }) { Text("Cancel") }
      },
    )
  }

  if (showImportDialog) {
    var jsonText by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showImportDialog = false },
      title = { Text("Import Bookmarks (JSON)") },
      text = {
        OutlinedTextField(
          value = jsonText,
          onValueChange = { jsonText = it },
          label = { Text("Paste Oganesson JSON export") },
          minLines = 4,
          maxLines = 8,
        )
      },
      confirmButton = {
        TextButton(
          enabled = jsonText.isNotBlank(),
          onClick = {
            onImportJson(jsonText)
            showImportDialog = false
          },
        ) { Text("Import") }
      },
      dismissButton = {
        TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
      },
    )
  }
}
