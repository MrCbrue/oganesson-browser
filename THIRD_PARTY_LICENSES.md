# Third-Party Licenses & Notices

Oganesson bundles the following open-source libraries and engines so the browser runs self-contained with zero reliance on Android System WebView or Google Play Services:

| Component | Project / Artifact | License | Source / Info |
| --- | --- | --- | --- |
| **Mozilla GeckoView** | `org.mozilla.geckoview:geckoview` (`libxul.so`) | Mozilla Public License 2.0 (MPL-2.0) | https://firefox-source-docs.mozilla.org/mobile/android/geckoview/ |
| **Tor & tor-android** | `info.guardianproject:tor-android` (`libtor.so`, `geoip`, `geoip6`) | 3-Clause BSD License | https://github.com/guardianproject/tor-android |
| **AndroidX & Jetpack Compose** | `androidx.core`, `androidx.activity`, `androidx.lifecycle`, `androidx.compose.*`, `androidx.localbroadcastmanager` | Apache License 2.0 | https://developer.android.com/jetpack |
| **Kotlin & Coroutines** | `org.jetbrains.kotlin`, `org.jetbrains.kotlinx` | Apache License 2.0 | https://kotlinlang.org |

Note: Under the terms of the **MPL-2.0**, Mozilla GeckoView is used unmodified as a binary dependency from Mozilla's official Maven repository (`https://maven.mozilla.org/maven2/`). Any future modifications to MPL-2.0 covered files must remain licensed under MPL-2.0.
