# Oganesson Browser

**Oganesson** (`com.oganesson.browser`) is a fast, privacy-first, **100% self-contained** Material 3 Android web browser powered by **bundled Mozilla GeckoView** and a **built-in embedded Tor daemon** (off by default) — with **zero dependency on Android System WebView, Chrome, Google Play Services, Google Safe Browsing, or Firebase**.

---

## Highlights

- **Self-Contained Engine & Network Stack**
  - Bundles **Mozilla GeckoView (`libxul.so`)** directly inside the APK — no Android System WebView or Chrome runtime required.
  - Bundles **Tor 0.4.9 (`tor-android` / `libtor.so` + `geoip`/`geoip6`)** inside the app — no external Orbot app or remote proxy server required.
  - Zero `com.google.android.gms`, `com.google.firebase`, `androidx.webkit`, `ProfileInstallReceiver`, or `EmojiCompatInitializer` components.
- **Built-in Tor Network (OFF by Default)**
  - One-tap Tor toggle pill in the bottom bar + dedicated **Tor Control Panel** with live bootstrap logs.
  - Fail-closed SOCKS5 routing (`network.proxy.socks_remote_dns = true`, `network.dns.blockDotOnion = false`, `network.trr.mode = 5`, WebRTC & Geolocation disabled while Tor is active).
  - Full `.onion` site support, **New Circuit** (`SIGNAL NEWNYM`), and Tor Browser-style **New Identity** (wipes tabs, cookies, and cache + rotates circuit).
  - History recording is paused automatically while Tor is active (configurable), and `.onion` URLs are never saved to history or restored tabs.
- **Oganesson Shields & Privacy Hardening**
  - Built-in WebExtension (`oganesson_core`) + Gecko Strict Enhanced Tracking Protection & Total Cookie Protection (dFPI).
  - Global + per-site Shields toggle, Shields paused-sites manager, and lifetime tracker/HTTPS-upgrade counters.
  - **Clean Link Sharing & Copying** automatically strips tracking query parameters (`utm_*`, `fbclid`, `gclid`, `si`, etc.).
  - **HTTPS-Only Mode** (upgrades `http://` to `https://` while sparing `.onion`, `localhost`, and private LAN hosts).
  - **Resist Fingerprinting** toggle (`privacy.resistFingerprinting`), **Global Privacy Control (GPC) / DNT**, and disabled DNS/link prefetching & speculative connections.
  - **Incognito Mode** uses native Gecko Private Browsing, automatically enables `FLAG_SECURE` (blocking screenshots & Recents previews), and never captures tab thumbnails.
- **Modern Chrome-Class Experience**
  - Material 3 UI with Obsidian/Violet default theme, Light/Dark/System modes, and optional Material You dynamic color.
  - Multi-tab **Tab Switcher Grid** with live thumbnails (normal tabs only), tab duplication, Incognito tab lane, and Undo Close Tab.
  - **New Tab Page** with editable Speed Dial shortcuts, Shields stats, and Recent Sites.
  - **Omnibox** with instant bookmark/history/URL autocomplete, explicit privacy-safe **Paste & Go** (no unsolicited Android 12+ clipboard reads), and privacy search engines (**DuckDuckGo** default, Brave Search, Startpage, Mojeek, Ecosia, Wikipedia).
  - **Reader Mode** with Light/Sepia/Dark palettes, font sizing, and Serif/Sans toggle.
  - **Find in Page**, **Desktop Site**, **PDF Export**, **Tor-Safe In-App Downloads**, **Bookmarks** with validated JSON backup/import, **History**, and **Clear Browsing Data**.

---

## Installing a Release APK

Because Oganesson bundles both Mozilla GeckoView (`libxul.so`) and Tor (`libtor.so`), release builds are split per CPU architecture so you only download the binary for your device:

| APK File | Target Devices |
| --- | --- |
| `app-arm64-v8a-release.apk` | **Most modern Android phones & tablets (64-bit ARM — recommended)** |
| `app-armeabi-v7a-release.apk` | Older 32-bit ARM Android devices |
| `app-x86_64-release.apk` | x86_64 Android emulators & Chromebooks |

**Requirements:** Android 8.0+ (API 26 / `minSdk 26`).

1. Download the APK matching your device's ABI from the [GitHub Releases](../../releases) page.
2. Verify its SHA-256 checksum against `SHA256SUMS.txt`.
3. Enable **"Install unknown apps"** for your file manager/browser if prompted, then tap the APK to install.
4. *(Upgrading from a debug build)* Uninstall any previous debug-signed build before installing a release-signed APK.

---

## Building from Source

### Prerequisites
- **JDK 17+** (tested with Eclipse Temurin JDK 21)
- **Android SDK** (`compileSdk 37.2`, `build-tools 37.0.0`)

### Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APKs (split by ABI)
./gradlew assembleDebug

# Build signed release APKs (requires keystore.properties — see keystore.properties.example)
./gradlew assembleRelease
```

Signed release APKs are output to `app/build/outputs/apk/release/`.

### Release Signing Setup
Copy `keystore.properties.example` to `keystore.properties` and point it at your local `.jks` keystore (both `keystore/` and `keystore.properties` are gitignored and must never be committed):

```properties
storeFile=keystore/oganesson-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=oganesson
keyPassword=YOUR_KEY_PASSWORD
```

---

## Security & Privacy

See [SECURITY.md](SECURITY.md) for Oganesson's threat model, hardening details, known limitations, and how to report vulnerabilities.

## Licensing & Third-Party Notices

Oganesson's original source code is licensed under the **MIT License** — see [LICENSE](LICENSE).  
Bundled open-source engines (Mozilla GeckoView MPL-2.0, Tor / `tor-android` BSD-3-Clause, AndroidX/Compose Apache-2.0) are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
