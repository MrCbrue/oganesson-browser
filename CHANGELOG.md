# Changelog

All notable changes to **Oganesson Browser** are documented in this file.

## [2.1.0] - 2026-12-22

### Security & Privacy Hardening
- **Fail-closed Tor startup & bootstrap protection:** Gecko now locks to a fail-closed loopback proxy whenever Tor is enabled at startup, bootstrapping, or recovering from an error, and disables DNS-over-HTTPS (`network.trr.mode = 5`) while Tor is active so DNS cannot bypass Tor.
- **Gecko network privacy defaults:** Disabled DNS prefetching, link prefetching, speculative HTTP connections, network predictor, and hyperlink `ping` telemetry.
- **Scheme & intent hardening:** Restricted external `ACTION_VIEW` intents to `http://`/`https://`, blocked `javascript:`, `file:`, `content:`, `data:`, and `about:config` navigation via omnibox/bookmarks, and disabled `about:config` in `GeckoRuntimeSettings`.
- **Download engine hardening:** Enforced `http://`/`https://` scheme validation, manual redirect validation (max 5 hops, blocking loopback/private LAN redirects while Tor is active), hardened filename sanitization (`..`, leading dots, control chars), canonical path containment, and `FileProvider` `content://` URIs on Android 8–9.
- **Full RFC 1918 & link-local host detection:** Expanded `UrlUtils.isLocalHost` to cover `172.16.0.0/12`, `169.254.0.0/16`, `127.0.0.0/8`, `0.0.0.0`, and IPv6 loopback/link-local/ULA.
- **Incognito visual privacy:** Enforced `FLAG_SECURE` automatically on Incognito tabs (plus optional global toggle in Settings) and disabled pixel thumbnail capture for Incognito tabs.
- **Tor history privacy:** Never persists `.onion` URLs to SQLite history or saved tabs; added "Pause browsing history while Tor is ON" setting (enabled by default).
- **Clipboard privacy:** Eliminated unsolicited clipboard reads when opening the Omnibox (only reads clipboard when the user explicitly taps **Paste & Go**).
- **Audible autoplay blocked by default** while permitting muted video autoplay.

### Added
- **Clean Link Copying & Sharing:** Automatically strips common tracking query parameters (`utm_*`, `fbclid`, `gclid`, `msclkid`, `si`, `igshid`, etc.) across Omnibox, Page Info, Link Context Menu, and Share actions.
- **Tor New Identity:** One-tap button in the Tor Control Panel that rotates the Tor circuit (`NEWNYM`), wipes cookies & cache, closes all tabs, and opens a fresh Start Page.
- **Resist Fingerprinting toggle** (`privacy.resistFingerprinting`) in Settings.
- **Block Screenshots & Screen Recording** global toggle in Settings.
- **Shields Paused Sites manager & lifetime stats** in Settings.
- **Duplicate Tab** button in the Tab Switcher Grid.
- **GitHub release infrastructure:** `README.md`, `SECURITY.md`, `LICENSE`, `THIRD_PARTY_LICENSES.md`, `CONTRIBUTING.md`, `keystore.properties.example`, and GitHub Actions CI workflow.

### Fixed
- Fixed per-tab URL tracking in `GeckoBrowserHost.onPageStop` so background tab completions record their own URL instead of the active tab's URL.
- Matched extension-blocked tracker counts to the originating tab's host instead of always attributing to the foreground tab.
- Cleaned up remaining legacy WebView UI strings in Tor status dialogs and Tab Switcher.

## [2.0.0] - 2026-12-21

### Changed
- **100% Self-Contained Architecture:** Replaced Android System WebView (`android.webkit` / `androidx.webkit`) completely with bundled **Mozilla GeckoView 162 (`libxul.so`)**.
- Globally excluded Google Play Services (`com.google.android.gms`) and Firebase (`com.google.firebase`), disabled Google Safe Browsing, and stripped `ProfileInstallReceiver` and `EmojiCompatInitializer`.
- Added built-in bundled WebExtension (`oganesson_core`) for dynamic Tor SOCKS5 routing, Oganesson Shields blocking, and Reader Mode extraction.
- Enabled per-ABI APK splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`) with 16 KB page alignment and v1/v2/v3 release signing.
- Fixed GeckoView top-bar resize storm by overlaying the page progress indicator without animating top-bar height.
- Added resilient `LocalSocket` control fallback in `EmbeddedTorManager` to recover cleanly from `tor-android` `ControlSocket` startup races.
- Removed Google from built-in search engines (DuckDuckGo default, Brave Search, Startpage, Mojeek, Ecosia, Wikipedia).

## [1.0.0] - 2026-12-20

### Added
- Initial release of Oganesson Browser with embedded `tor-android` 0.4.9 (off by default), multi-tab browsing, Incognito mode, Oganesson Shields ad/tracker blocker, Bookmarks, History, Downloads, Reader Mode, Find in Page, Desktop Site, and Material 3 UI.
