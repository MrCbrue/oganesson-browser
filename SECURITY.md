# Security & Privacy Policy

## Design & Threat Model

Oganesson is built to minimize external platform dependencies and protect everyday browsing privacy on Android:

1. **Zero Google / External Browser Runtime Dependencies**
   - Uses bundled Mozilla GeckoView (`libxul.so`) instead of Android System WebView.
   - Globally excludes `com.google.android.gms` and `com.google.firebase` across all Gradle configurations.
   - Disables Google Safe Browsing network lookups (`ContentBlocking.SafeBrowsing.NONE`).
   - Strips `androidx.profileinstaller` and `androidx.emoji2` background components from the merged manifest.

2. **Fail-Closed Embedded Tor Routing**
   - Tor (`tor-android` / `libtor.so`) is **OFF by default** and starts only on explicit user opt-in.
   - Whenever Tor is enabled and bootstrapping or recovering from an error, Gecko is configured fail-closed (`network.proxy.type = 1`, loopback dead port, `network.proxy.socks_remote_dns = true`, `network.trr.mode = 5`, `media.peerconnection.enabled = false`) and navigation overlays block page loads so traffic cannot fall back to a direct connection.
   - Once Tor reaches 100% bootstrap, Gecko routes traffic and DNS (including `.onion`) over `127.0.0.1:<socksPort>`, disables WebRTC and Geolocation, and routes in-app downloads through Tor's loopback proxy while blocking redirect SSRF into loopback/private LAN addresses.
   - `.onion` URLs are never persisted to SQLite browsing history or saved tabs; browsing history is paused by default while Tor is active.

3. **Defense-in-Depth Input, Intent & Storage Hardening**
   - External `ACTION_VIEW` intents are strictly limited to `http://` and `https://` URLs.
   - Omnibox input rejects direct execution of `javascript:`, `file:`, `content:`, `data:`, and `about:config` schemes; GeckoView `about:config` is disabled.
   - Bookmark JSON imports enforce size/count bounds and filter out non-`http(s)` URLs.
   - Download filenames sanitize control characters, hidden leading dots, and `..` traversal sequences; legacy API 26–28 downloads enforce canonical directory containment and share files via `FileProvider` `content://` URIs.
   - Incognito tabs enforce `WindowManager.LayoutParams.FLAG_SECURE` (preventing Android Recents screenshots & screen capture) and never save pixel thumbnails.
   - Omnibox does not read clipboard contents until the user explicitly taps **Paste & Go**.

## Known Limitations

- **Not a drop-in replacement for Tor Browser's full anti-fingerprinting research suite:** While Oganesson supports optional `privacy.resistFingerprinting`, Gecko Strict ETP, and Total Cookie Protection, users with high-stakes anonymity needs should evaluate the official [Tor Browser for Android](https://www.torproject.org/download/).
- **`android:usesCleartextTraffic="true"`** is set in `AndroidManifest.xml` solely to allow plain `http://` websites, `localhost` development servers, and `http://*.onion` services (where Tor provides end-to-end encryption at the onion layer). Enable **HTTPS-Only Mode** in Settings to automatically upgrade public `http://` sites to `https://`.
- **Local storage:** Bookmarks, normal browsing history, and preferences are stored in Android's app-private sandbox (`Context.MODE_PRIVATE`, `android:allowBackup="false"`), protected by Android's file-based encryption (FBE) on the device.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for unpatched security or privacy vulnerabilities (especially Tor leaks, intent/scheme bypasses, or WebExtension sandbox bugs).

Instead, use **GitHub Private Vulnerability Reporting** under this repository's **Security -> Advisories -> Report a vulnerability** tab, and include:
- Oganesson version and APK ABI
- Android OS version and device model
- Clear reproduction steps or proof of concept
- Expected vs. actual behavior
