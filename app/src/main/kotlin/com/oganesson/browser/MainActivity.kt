package com.oganesson.browser

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.oganesson.browser.core.BrowserViewModel
import com.oganesson.browser.core.FilePromptRequest
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.ui.OganessonApp
import org.mozilla.geckoview.GeckoSession

class MainActivity : ComponentActivity() {
  private val browserViewModel: BrowserViewModel by viewModels()
  private var pendingFilePrompt: FilePromptRequest? = null

  private val fileChooserLauncher =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val pending = pendingFilePrompt
      pendingFilePrompt = null
      if (pending == null) return@registerForActivityResult
      if (result.resultCode != Activity.RESULT_OK || result.data == null) {
        pending.result.complete(pending.prompt.dismiss())
        return@registerForActivityResult
      }
      val data = result.data
      val clipData = data?.clipData
      if (clipData != null && clipData.itemCount > 0) {
        val uris = Array<Uri>(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
        pending.result.complete(pending.prompt.confirm(this, uris))
      } else {
        val uri = data?.data
        if (uri != null) {
          pending.result.complete(pending.prompt.confirm(this, uri))
        } else {
          pending.result.complete(pending.prompt.dismiss())
        }
      }
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    handleIncomingIntent(intent)

    enableEdgeToEdge()
    setContent {
      OganessonApp(
        viewModel = browserViewModel,
        onSetImmersiveFullscreen = ::setImmersiveFullscreen,
        onSetSecureWindow = ::setSecureWindow,
        onFilePrompt = ::launchFileChooser,
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    when (intent?.action) {
      Intent.ACTION_VIEW -> {
        val dataString = intent.dataString?.trim()
        // Only accept http:// or https:// from external intents to prevent file:// or javascript: injection
        if (!dataString.isNullOrBlank() && UrlUtils.isHttpOrHttps(dataString)) {
          browserViewModel.navigateToInput(dataString)
        }
      }
      Intent.ACTION_WEB_SEARCH -> {
        val query = intent.getStringExtra(SearchManager.QUERY)?.trim()
        if (!query.isNullOrBlank()) {
          browserViewModel.navigateToInput(query)
        }
      }
    }
  }

  private fun launchFileChooser(request: FilePromptRequest) {
    pendingFilePrompt?.let { it.result.complete(it.prompt.dismiss()) }
    pendingFilePrompt = request
    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      val mimes = request.prompt.mimeTypes?.filter { !it.isNullOrBlank() }.orEmpty()
      type = if (mimes.size == 1) mimes.first() else "*/*"
      if (mimes.size > 1) {
        putExtra(Intent.EXTRA_MIME_TYPES, mimes.toTypedArray())
      }
      if (request.prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE) {
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
      }
    }
    try {
      fileChooserLauncher.launch(Intent.createChooser(intent, request.prompt.title ?: "Select file"))
    } catch (_: Exception) {
      pendingFilePrompt = null
      request.result.complete(request.prompt.dismiss())
    }
  }

  private fun setSecureWindow(secure: Boolean) {
    if (secure) {
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }

  private fun setImmersiveFullscreen(enabled: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (enabled) {
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }
}
