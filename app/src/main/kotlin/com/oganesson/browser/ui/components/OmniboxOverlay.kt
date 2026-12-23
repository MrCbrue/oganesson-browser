package com.oganesson.browser.ui.components

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oganesson.browser.R
import com.oganesson.browser.core.OmniboxSuggestion
import com.oganesson.browser.core.SearchEngine
import com.oganesson.browser.core.SuggestionKind
import com.oganesson.browser.core.UrlUtils

@Composable
fun OmniboxOverlay(
  input: String,
  currentUrl: String,
  searchEngine: SearchEngine,
  suggestions: List<OmniboxSuggestion>,
  onInputChange: (String) -> Unit,
  onSubmit: (String) -> Unit,
  onCopyUrl: (String) -> Unit,
  onShareUrl: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val focusRequester = remember { FocusRequester() }
  // Check MIME type metadata only — avoids triggering Android 12+ unsolicited clipboard access toasts
  val hasClipboardText = remember {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.hasPrimaryClip() == true &&
      (cm.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
        cm.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) == true)
  }

  LaunchedEffect(Unit) {
    runCatching { focusRequester.requestFocus() }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
  ) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onDismiss) {
          Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = "Cancel",
          )
        }
        TextField(
          value = input,
          onValueChange = onInputChange,
          singleLine = true,
          placeholder = { Text("Search ${searchEngine.name} or enter URL / .onion") },
          trailingIcon = {
            if (input.isNotEmpty()) {
              IconButton(onClick = { onInputChange("") }) {
                Icon(
                  painter = painterResource(R.drawable.ic_close),
                  contentDescription = "Clear",
                )
              }
            }
          },
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Go,
          ),
          keyboardActions = KeyboardActions(onGo = { onSubmit(input) }),
          shape = RoundedCornerShape(24.dp),
          colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
          ),
          modifier = Modifier
            .weight(1f)
            .focusRequester(focusRequester),
        )
      }
    }

    // Quick Action Chips (Copy Clean URL / Share current URL, explicit Paste & Go)
    val hasPageUrl = !UrlUtils.isInternalPage(currentUrl)
    if (hasPageUrl || hasClipboardText) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (hasClipboardText) {
          AssistChip(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
              if (!pasted.isNullOrBlank()) onSubmit(pasted)
            },
            label = { Text("Paste & Go", maxLines = 1) },
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_paste),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
          )
        }
        if (hasPageUrl) {
          AssistChip(
            onClick = {
              onCopyUrl(currentUrl)
              onDismiss()
            },
            label = { Text("Copy clean") },
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_copy),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
          )
          AssistChip(
            onClick = {
              onShareUrl(currentUrl)
              onDismiss()
            },
            label = { Text("Share") },
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_share),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
          )
        }
      }
      HorizontalDivider()
    }

    // Live Autocomplete Suggestions
    LazyColumn(modifier = Modifier.weight(1f)) {
      items(suggestions) { item ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSubmit(item.url) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val iconRes = when (item.kind) {
            SuggestionKind.BOOKMARK -> R.drawable.ic_bookmark_filled
            SuggestionKind.HISTORY -> R.drawable.ic_history
            SuggestionKind.URL -> R.drawable.ic_open_new
            SuggestionKind.SEARCH -> R.drawable.ic_search
          }
          Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.title,
              style = MaterialTheme.typography.bodyLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.kind != SuggestionKind.SEARCH) {
              Text(
                text = item.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
      }
    }
  }
}
