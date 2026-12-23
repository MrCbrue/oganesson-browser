package com.oganesson.browser.tor

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.IBinder
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.oganesson.browser.core.UrlUtils
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.freehaven.tor.control.TorControlCommands
import net.freehaven.tor.control.TorControlConnection
import org.torproject.jni.TorService

sealed interface EmbeddedTorState {
  data object Off : EmbeddedTorState
  data class Starting(
    val progress: Int,
    val summary: String,
    val logLines: List<String> = emptyList(),
  ) : EmbeddedTorState

  data class Connected(
    val proxyRule: String,
    val socksPort: Int,
    val httpTunnelPort: Int,
    val logLines: List<String> = emptyList(),
  ) : EmbeddedTorState

  data class Error(
    val message: String,
    val logLines: List<String> = emptyList(),
  ) : EmbeddedTorState
}

/**
 * Manages the embedded `org.torproject.jni.TorService` running directly inside Oganesson
 * (libtor.so + bundled geoip/geoip6). Zero external apps, servers, or Android WebView dependencies.
 */
@Suppress("DEPRECATION")
class EmbeddedTorManager(context: Context) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _state = MutableStateFlow<EmbeddedTorState>(EmbeddedTorState.Off)
  val state: StateFlow<EmbeddedTorState> = _state.asStateFlow()

  private val bootstrapLog = mutableListOf<String>()
  private var torService: TorService? = null
  private var fallbackLocalSocket: LocalSocket? = null
  private var fallbackControlConnection: TorControlConnection? = null
  private var isBound = false
  private var isReceiverRegistered = false
  private var wantTorRunning = false
  private var bootstrapPollJob: Job? = null

  private val serviceConnection = object : ServiceConnection {
    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
      val service = (binder as? TorService.LocalBinder)?.service
      torService = service
      isBound = service != null
      if (wantTorRunning && service != null) {
        appendLog("Bound to in-app TorService")
        startBootstrapPolling(service)
      }
    }

    override fun onServiceDisconnected(name: ComponentName?) {
      torService = null
      isBound = false
      bootstrapPollJob?.cancel()
      if (wantTorRunning) {
        appendLog("Embedded Tor service disconnected")
        _state.value = EmbeddedTorState.Error(
          message = "Embedded Tor service disconnected unexpectedly.",
          logLines = bootstrapLog.toList(),
        )
      }
    }
  }

  private val statusReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent == null) return
      when (intent.action) {
        TorService.ACTION_STATUS -> handleTorServiceStatus(
          intent.getStringExtra(TorService.EXTRA_STATUS)
        )
        TorService.ACTION_ERROR -> {
          val errorMsg = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: "Embedded Tor failed to start."
          if (wantTorRunning) {
            // tor-android's FileObserver can race Tor's bind()/listen() on ControlSocket;
            // keep polling via our LocalSocket fallback rather than failing immediately.
            if (errorMsg.contains("ControlSocket", ignoreCase = true) ||
              errorMsg.contains("Connection refused", ignoreCase = true)
            ) {
              appendLog("ControlSocket warming up — attaching direct control channel…")
              torService?.let { startBootstrapPolling(it) }
            } else {
              bootstrapPollJob?.cancel()
              appendLog("Error: $errorMsg")
              _state.value = EmbeddedTorState.Error(errorMsg, bootstrapLog.toList())
            }
          }
        }
      }
    }
  }

  fun start() {
    wantTorRunning = true
    bootstrapLog.clear()
    appendLog("Starting built-in Tor daemon (tor-android 0.4.9)…")
    _state.value = EmbeddedTorState.Starting(
      progress = 0,
      summary = "Starting built-in Tor…",
      logLines = bootstrapLog.toList(),
    )
    registerReceiverIfNeeded()
    closeFallbackControl()

    // Remove any stale ControlSocket file from a previous run so FileObserver waits for the fresh socket
    runCatching {
      val staleSocket = controlSocketFile()
      if (staleSocket.exists()) staleSocket.delete()
    }

    val intent = Intent(appContext, TorService::class.java).apply {
      action = TorService.ACTION_START
    }
    try {
      if (!isBound) {
        appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
      } else {
        torService?.let { startBootstrapPolling(it) }
      }
    } catch (e: Exception) {
      val msg = e.localizedMessage ?: "Failed to bind TorService"
      appendLog("Bind failed: $msg")
      _state.value = EmbeddedTorState.Error(msg, bootstrapLog.toList())
    }
  }

  fun stop() {
    wantTorRunning = false
    bootstrapPollJob?.cancel()
    bootstrapPollJob = null
    shutdownFallbackTorIfNeeded()
    unbindServiceIfNeeded()
    unregisterReceiverIfNeeded()
    bootstrapLog.clear()
    _state.value = EmbeddedTorState.Off
  }

  suspend fun requestNewCircuit(): Result<Unit> = withContext(Dispatchers.IO) {
    val control = torService?.torControlConnection ?: fallbackControlConnection
      ?: return@withContext Result.failure(IllegalStateException("Tor control connection unavailable"))
    runCatching {
      control.signal(TorControlCommands.SIGNAL_NEWNYM)
    }
  }

  fun release() {
    bootstrapPollJob?.cancel()
    shutdownFallbackTorIfNeeded()
    unbindServiceIfNeeded()
    unregisterReceiverIfNeeded()
    scope.cancel()
  }

  private fun appendLog(entry: String) {
    if (bootstrapLog.lastOrNull() == entry) return
    bootstrapLog.add(entry)
    if (bootstrapLog.size > 30) {
      bootstrapLog.removeAt(0)
    }
  }

  private fun handleTorServiceStatus(status: String?) {
    if (!wantTorRunning) return
    when (status) {
      TorService.STATUS_STARTING -> {
        appendLog("Tor daemon initializing…")
        if (_state.value !is EmbeddedTorState.Starting) {
          _state.value = EmbeddedTorState.Starting(0, "Starting built-in Tor…", bootstrapLog.toList())
        }
        torService?.let { startBootstrapPolling(it) }
      }
      TorService.STATUS_ON, TorService.STATUS_CLIENT_CIRCUIT_ESTABLISHED -> {
        appendLog("Tor status: $status")
        torService?.let { startBootstrapPolling(it) }
      }
      TorService.STATUS_STOPPING -> {
        // Do not overwrite an Error state or interrupt active fallback recovery
        if (wantTorRunning && _state.value !is EmbeddedTorState.Error) {
          appendLog("TorService reported stopping — verifying daemon…")
        }
      }
      TorService.STATUS_OFF -> {
        if (wantTorRunning && _state.value is EmbeddedTorState.Connected) {
          appendLog("Tor stopped unexpectedly")
          _state.value = EmbeddedTorState.Error("Embedded Tor stopped.", bootstrapLog.toList())
        }
      }
    }
  }

  private fun startBootstrapPolling(service: TorService) {
    if (bootstrapPollJob?.isActive == true) return
    bootstrapPollJob = scope.launch {
      var ticksWithoutControl = 0
      while (isActive && wantTorRunning) {
        val pollSnapshot = withContext(Dispatchers.IO) {
          var control: TorControlConnection? = service.torControlConnection ?: fallbackControlConnection
          if (control == null && ticksWithoutControl >= 2) {
            control = tryAttachFallbackControlSocket()
          }
          if (control == null) {
            Triple(null as String?, service.socksPort, service.httpTunnelPort)
          } else {
            val bootstrap = runCatching { control.getInfo("status/bootstrap-phase") }.getOrNull()
            val socks = service.socksPort.takeIf { it in 1..65535 }
              ?: parseListenerPort(runCatching { control.getInfo("net/listeners/socks") }.getOrNull())
            val http = service.httpTunnelPort.takeIf { it in 1..65535 }
              ?: parseListenerPort(runCatching { control.getInfo("net/listeners/httptunnel") }.getOrNull())
            Triple(bootstrap, socks, http)
          }
        }
        val (rawBootstrap, socksPort, httpTunnelPort) = pollSnapshot
        if (rawBootstrap == null) {
          ticksWithoutControl += 1
        } else {
          ticksWithoutControl = 0
        }

        val parsed = TorBootstrapParser.parse(rawBootstrap)
        val proxyRule = UrlUtils.selectLoopbackProxyRule(httpTunnelPort, socksPort)

        if (parsed != null) {
          appendLog("${parsed.progress}% — ${parsed.summary}")
        }

        if (parsed != null && parsed.progress >= 100 && (socksPort in 1..65535 || httpTunnelPort in 1..65535)) {
          val effectiveRule = if (socksPort in 1..65535) {
            "socks5://127.0.0.1:$socksPort"
          } else {
            proxyRule ?: "http://127.0.0.1:$httpTunnelPort"
          }
          appendLog("Embedded Gecko SOCKS5 tunnel ready: $effectiveRule")
          _state.value = EmbeddedTorState.Connected(
            proxyRule = effectiveRule,
            socksPort = socksPort,
            httpTunnelPort = httpTunnelPort,
            logLines = bootstrapLog.toList(),
          )
          return@launch
        }

        if (ticksWithoutControl >= 60) {
          appendLog("Timed out waiting for embedded Tor control socket")
          _state.value = EmbeddedTorState.Error(
            message = "Embedded Tor took too long to initialize. Tap Retry to restart it.",
            logLines = bootstrapLog.toList(),
          )
          return@launch
        }

        val currentProgress = parsed?.progress ?: if (proxyRule != null) 15 else 5
        val currentSummary = parsed?.summary ?: "Initializing built-in Tor…"
        _state.value = EmbeddedTorState.Starting(
          progress = currentProgress,
          summary = currentSummary,
          logLines = bootstrapLog.toList(),
        )
        delay(500L)
      }
    }
  }

  private fun controlSocketFile(): File {
    val serviceDir = appContext.getDir("TorService", Context.MODE_PRIVATE)
    return File(File(serviceDir, "data"), "ControlSocket")
  }

  private fun tryAttachFallbackControlSocket(): TorControlConnection? {
    val socketFile = controlSocketFile()
    if (!socketFile.exists()) return null
    return runCatching {
      val local = LocalSocket()
      local.connect(LocalSocketAddress(socketFile.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM))
      val conn = TorControlConnection(local.inputStream, local.outputStream)
      conn.launchThread(true)
      conn.authenticate(ByteArray(0))
      fallbackLocalSocket = local
      fallbackControlConnection = conn
      conn
    }.getOrNull()
  }

  private fun parseListenerPort(raw: String?): Int {
    if (raw.isNullOrBlank()) return -1
    val match = LISTENER_PORT_REGEX.find(raw) ?: return -1
    return match.groupValues.getOrNull(1)?.toIntOrNull() ?: -1
  }

  private fun shutdownFallbackTorIfNeeded() {
    val conn = fallbackControlConnection
    if (conn != null) {
      runCatching { conn.shutdownTor("SHUTDOWN") }
    }
    closeFallbackControl()
  }

  private fun closeFallbackControl() {
    fallbackControlConnection = null
    runCatching { fallbackLocalSocket?.close() }
    fallbackLocalSocket = null
  }

  private fun registerReceiverIfNeeded() {
    if (isReceiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(TorService.ACTION_STATUS)
      addAction(TorService.ACTION_ERROR)
    }
    LocalBroadcastManager.getInstance(appContext).registerReceiver(statusReceiver, filter)
    isReceiverRegistered = true
  }

  private fun unregisterReceiverIfNeeded() {
    if (!isReceiverRegistered) return
    try {
      LocalBroadcastManager.getInstance(appContext).unregisterReceiver(statusReceiver)
    } catch (_: Exception) {
      // Ignore if already unregistered
    }
    isReceiverRegistered = false
  }

  private fun unbindServiceIfNeeded() {
    if (!isBound) return
    try {
      appContext.unbindService(serviceConnection)
    } catch (_: Exception) {
      // Ignore if already unbound
    }
    isBound = false
    torService = null
  }

  companion object {
    private val LISTENER_PORT_REGEX = Regex(":(\\d+)")
  }
}
