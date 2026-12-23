package com.oganesson.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oganesson.browser.R
import com.oganesson.browser.core.ReaderArticle

private enum class ReaderPalette(val label: String, val bg: Color, val fg: Color, val muted: Color) {
  LIGHT("Light", Color(0xFFFAFAFA), Color(0xFF1A1C1E), Color(0xFF5A5F66)),
  SEPIA("Sepia", Color(0xFFF6EFE0), Color(0xFF33291E), Color(0xFF6B5A45)),
  DARK("Dark", Color(0xFF12141A), Color(0xFFE4E6EE), Color(0xFF9AA0B0)),
}

@Composable
fun ReaderModeOverlay(
  article: ReaderArticle,
  onClose: () -> Unit,
) {
  var palette by remember { mutableStateOf(ReaderPalette.SEPIA) }
  var useSerif by remember { mutableStateOf(true) }
  var fontSizeSp by remember { mutableIntStateOf(18) }

  val fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(palette.bg)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    // Reader Controls Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(onClick = onClose) {
        Icon(
          painterResource(R.drawable.ic_close),
          contentDescription = "Exit Reader Mode",
          tint = palette.fg,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(13) }) {
          Text("A-", color = palette.fg, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(28) }) {
          Text("A+", color = palette.fg, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { useSerif = !useSerif }) {
          Text(if (useSerif) "Serif" else "Sans", color = palette.fg)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ReaderPalette.entries.forEach { p ->
          FilterChip(
            selected = palette == p,
            onClick = { palette = p },
            label = { Text(p.label.take(1), fontSize = 11.sp) },
          )
        }
      }
    }
    HorizontalDivider(color = palette.muted.copy(alpha = 0.25f))

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (article.siteName.isNotBlank()) {
            Text(
              text = "${article.siteName}  •  ${article.estimatedReadMinutes} min read",
              style = MaterialTheme.typography.labelMedium,
              color = palette.muted,
            )
          }
          Text(
            text = article.title,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (fontSizeSp + 8).sp,
            lineHeight = (fontSizeSp + 14).sp,
            color = palette.fg,
          )
          if (article.byline.isNotBlank()) {
            Text(
              text = article.byline,
              fontFamily = fontFamily,
              fontStyle = FontStyle.Italic,
              fontSize = 14.sp,
              color = palette.muted,
            )
          }
          Spacer(Modifier.height(6.dp))
          HorizontalDivider(color = palette.muted.copy(alpha = 0.25f))
        }
      }

      items(article.paragraphs) { paragraph ->
        when {
          paragraph.startsWith("## ") -> {
            Text(
              text = paragraph.removePrefix("## "),
              fontFamily = fontFamily,
              fontWeight = FontWeight.SemiBold,
              fontSize = (fontSizeSp + 3).sp,
              lineHeight = (fontSizeSp + 9).sp,
              color = palette.fg,
              modifier = Modifier.padding(top = 8.dp),
            )
          }
          paragraph.startsWith("> ") -> {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = palette.muted.copy(alpha = 0.12f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(modifier = Modifier.padding(12.dp)) {
                Spacer(Modifier.width(4.dp))
                Text(
                  text = paragraph.removePrefix("> "),
                  fontFamily = fontFamily,
                  fontStyle = FontStyle.Italic,
                  fontSize = fontSizeSp.sp,
                  lineHeight = (fontSizeSp + 9).sp,
                  color = palette.fg,
                )
              }
            }
          }
          else -> {
            Text(
              text = paragraph,
              fontFamily = fontFamily,
              fontSize = fontSizeSp.sp,
              lineHeight = (fontSizeSp + 10).sp,
              color = palette.fg,
            )
          }
        }
      }
    }
  }
}
