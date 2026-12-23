package com.oganesson.browser.ui.components

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.oganesson.browser.core.BrowserTab
import com.oganesson.browser.core.ContextMenuTarget
import com.oganesson.browser.core.FilePromptRequest
import com.oganesson.browser.core.GeckoEnginePool
import com.oganesson.browser.core.NavigationCommand
import com.oganesson.browser.core.UrlUtils
import com.oganesson.browser.core.WebDialogRequest
import com.oganesson.browser.data.BrowserSettings
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

@Composable
fun GeckoBrowserHost(
  tab: BrowserTab,
  settings: BrowserSettings,
  enginePool: GeckoEnginePool,
  shouldBlockNavigation: Boolean,
  pendingNavigation: NavigationCommand?,
  onPendingNavigationConsumed: () -> Unit,
  onPageStarted: (tabId: String, url: String) -> Unit,
  onPageFinished: (tabId: String, url: String, success: Boolean) -> Unit,
  onLocationChanged: (tabId: String, url: String) -> Unit,
  onProgressChanged: (tabId: String, progress: Int) -> Unit,
  onTitleReceived: (tabId: String, title: String) -> Unit,
  onNavigationStateChanged: (tabId: String, canGoBack: Boolean?, canGoForward: Boolean?) -> Unit,
  onSecurityChanged: (tabId: String, sslSummary: String?) -> Unit,
  onPageError: (tabId: String, description: String) -> Unit,
  onTrackerBlocked: (tabId: String) -> Unit,
  onDownloadRequested: (url: String, disposition: String?, mime: String?) -> Unit,
  onLongPressTarget: (ContextMenuTarget) -> Unit,
  onWebDialog: (WebDialogRequest) -> Unit,
  onFilePrompt: (FilePromptRequest) -> Unit,
  onFullScreenChanged: (Boolean) -> Unit,
  onNewWindowRequested: (url: String, incognito: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val latestSettings by rememberUpdatedState(settings)
  val latestBlockNav by rememberUpdatedState(shouldBlockNavigation)
  val latestTab by rememberUpdatedState(tab)
  var lastDispatchedToken by remember { mutableLongStateOf(-1L) }

  DisposableEffect(Unit) {
    onDispose {
      enginePool.releaseViewSession()
      enginePool.attachView(null)
    }
  }

  AndroidView(
    modifier = modifier.fillMaxSize(),
    factory = { context ->
      GeckoView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
        // TextureView backend ensures proper Compose z-ordering, overlays, and surface rendering
        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
        enginePool.attachView(this)
      }
    },
    update = { geckoView ->
      enginePool.attachView(geckoView)
      val activeTab = latestTab
      val session = enginePool.getOrCreateSession(
        tab = activeTab,
        settings = latestSettings,
      ) { s ->
        val tabId = activeTab.id
        val isIncognito = activeTab.isIncognito
        var sessionUrl = activeTab.url

        s.navigationDelegate = object : GeckoSession.NavigationDelegate {
          override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
          ) {
            if (!url.isNullOrBlank() && url != "about:blank") {
              sessionUrl = url
              onLocationChanged(tabId, url)
            }
          }

          override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            onNavigationStateChanged(tabId, canGoBack, null)
          }

          override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            onNavigationStateChanged(tabId, null, canGoForward)
          }

          override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
          ): GeckoResult<AllowOrDeny> {
            if (latestBlockNav) return GeckoResult.fromValue(AllowOrDeny.DENY)
            val uri = request.uri
            if (uri.startsWith("http://", ignoreCase = true) ||
              uri.startsWith("https://", ignoreCase = true) ||
              uri.equals("about:blank", ignoreCase = true) ||
              uri.equals("about:srcdoc", ignoreCase = true) ||
              uri.startsWith("blob:", ignoreCase = true) ||
              (uri.startsWith("data:", ignoreCase = true) && request.target != GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW)
            ) {
              return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            if (!latestSettings.torEnabled &&
              (uri.startsWith("mailto:", ignoreCase = true) || uri.startsWith("tel:", ignoreCase = true))
            ) {
              runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                geckoView.context.startActivity(intent)
              }
            }
            return GeckoResult.fromValue(AllowOrDeny.DENY)
          }

          override fun onNewSession(
            session: GeckoSession,
            uri: String,
          ): GeckoResult<GeckoSession> {
            if (uri.isNotBlank()) {
              onNewWindowRequested(uri, isIncognito)
            }
            return GeckoResult.fromValue(null)
          }

          override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError,
          ): GeckoResult<String>? {
            val readable = when (error.code) {
              WebRequestError.ERROR_UNKNOWN_HOST -> "Could not resolve host (${UrlUtils.extractHost(uri.orEmpty())})"
              WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused"
              WebRequestError.ERROR_NET_TIMEOUT -> "Connection timed out"
              WebRequestError.ERROR_OFFLINE -> "Device is offline"
              WebRequestError.ERROR_SECURITY_SSL,
              WebRequestError.ERROR_SECURITY_BAD_CERT,
              WebRequestError.ERROR_BAD_HSTS_CERT -> "SSL certificate verification failed"
              WebRequestError.ERROR_HTTPS_ONLY -> "Site does not support HTTPS (HTTPS-Only mode)"
              else -> "Failed to load page (code ${error.code})"
            }
            onPageError(tabId, readable)
            return null
          }
        }

        s.progressDelegate = object : GeckoSession.ProgressDelegate {
          override fun onPageStart(session: GeckoSession, url: String) {
            if (url != "about:blank") {
              sessionUrl = url
              onPageStarted(tabId, url)
            }
          }

          override fun onPageStop(session: GeckoSession, success: Boolean) {
            onPageFinished(tabId, sessionUrl, success)
          }

          override fun onProgressChange(session: GeckoSession, progress: Int) {
            onProgressChanged(tabId, progress)
          }

          override fun onSecurityChange(
            session: GeckoSession,
            securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
          ) {
            val cert = securityInfo.certificate
            val summary = cert?.let {
              val subject = it.subjectX500Principal?.name ?: securityInfo.host.orEmpty()
              val issuer = it.issuerX500Principal?.name ?: "Verified CA"
              "Subject: $subject\nIssuer: $issuer"
            }
            onSecurityChanged(tabId, summary)
          }
        }

        s.contentDelegate = object : GeckoSession.ContentDelegate {
          override fun onTitleChange(session: GeckoSession, title: String?) {
            if (!title.isNullOrBlank()) onTitleReceived(tabId, title)
          }

          override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            onFullScreenChanged(fullScreen)
          }

          override fun onContextMenu(
            session: GeckoSession,
            screenX: Int,
            screenY: Int,
            element: GeckoSession.ContentDelegate.ContextElement,
          ) {
            val targetUrl = element.linkUri ?: element.srcUri ?: return
            val isImage = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
            onLongPressTarget(ContextMenuTarget(url = targetUrl, isImage = isImage))
          }

          override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            val disp = response.headers["content-disposition"] ?: response.headers["Content-Disposition"]
            val mime = response.headers["content-type"] ?: response.headers["Content-Type"]
            runCatching { response.body?.close() }
            onDownloadRequested(response.uri, disp, mime)
          }

          override fun onCrash(session: GeckoSession) {
            onPageError(tabId, "Tab process crashed — tap Retry to reload.")
          }

          override fun onKill(session: GeckoSession) {
            onPageError(tabId, "Tab process was reclaimed by Android — tap Retry to reload.")
          }
        }

        s.contentBlockingDelegate = object : ContentBlocking.Delegate {
          override fun onContentBlocked(
            session: GeckoSession,
            event: ContentBlocking.BlockEvent,
          ) {
            onTrackerBlocked(tabId)
          }
        }

        s.permissionDelegate = object : GeckoSession.PermissionDelegate {
          override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission,
          ): GeckoResult<Int> {
            // Never expose physical GPS location while Tor mode is enabled
            if (latestSettings.torEnabled &&
              perm.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION
            ) {
              return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            }
            if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE) {
              return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }
            if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE) {
              return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            }
            val label = when (perm.permission) {
              GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Location"
              GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
              GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Persistent storage"
              GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "Protected media (DRM)"
              else -> "Site permission"
            }
            val res = GeckoResult<Int>()
            onWebDialog(
              WebDialogRequest.SitePermission(
                origin = perm.uri,
                label = label,
                onResult = { granted ->
                  res.complete(
                    if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                  )
                },
              )
            )
            return res
          }

          override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback,
          ) {
            val resources = buildList {
              if (!video.isNullOrEmpty()) add("Camera")
              if (!audio.isNullOrEmpty()) add("Microphone")
            }
            if (resources.isEmpty()) {
              callback.reject()
              return
            }
            onWebDialog(
              WebDialogRequest.MediaPermission(
                origin = uri,
                resources = resources,
                videoSource = video?.firstOrNull(),
                audioSource = audio?.firstOrNull(),
                callback = callback,
              )
            )
          }
        }

        s.promptDelegate = object : GeckoSession.PromptDelegate {
          override fun onAlertPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.AlertPrompt,
          ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            onWebDialog(
              WebDialogRequest.JsAlert(
                title = prompt.title ?: "Page says",
                message = prompt.message.orEmpty(),
                onConfirm = { result.complete(prompt.dismiss()) },
              )
            )
            return result
          }

          override fun onButtonPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.ButtonPrompt,
          ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            onWebDialog(
              WebDialogRequest.JsConfirm(
                title = prompt.title ?: "Confirm",
                message = prompt.message.orEmpty(),
                onResult = { confirmed ->
                  result.complete(
                    prompt.confirm(
                      if (confirmed) GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
                      else GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
                    )
                  )
                },
              )
            )
            return result
          }

          override fun onTextPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.TextPrompt,
          ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            onWebDialog(
              WebDialogRequest.JsPrompt(
                title = prompt.title ?: "Prompt",
                message = prompt.message.orEmpty(),
                defaultValue = prompt.defaultValue.orEmpty(),
                onResult = { value ->
                  result.complete(
                    if (value != null) prompt.confirm(value) else prompt.dismiss()
                  )
                },
              )
            )
            return result
          }

          override fun onFilePrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.FilePrompt,
          ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            onFilePrompt(FilePromptRequest(prompt, result))
            return result
          }
        }
      }

      enginePool.setActiveSessionOnView(activeTab.id, geckoView)

      if (pendingNavigation != null &&
        pendingNavigation.tabId == activeTab.id &&
        pendingNavigation.token != lastDispatchedToken &&
        !latestBlockNav
      ) {
        lastDispatchedToken = pendingNavigation.token
        val loader = GeckoSession.Loader().uri(pendingNavigation.url)
        if (latestSettings.doNotTrack) {
          loader.additionalHeaders(mapOf("DNT" to "1"))
        }
        session.load(loader)
        geckoView.post { onPendingNavigationConsumed() }
      }
    },
  )
}
