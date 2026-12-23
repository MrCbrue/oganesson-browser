# Contributing to Oganesson

Thank you for your interest in contributing to **Oganesson Browser**!

## Core Principles
1. **Self-contained & Google-free:** Never add dependencies on `com.google.android.gms`, `com.google.firebase`, `android.webkit`, or `androidx.webkit`.
2. **Tor is OFF by default & embedded:** Tor must run in-app (`libtor.so`) and remain opt-in at startup.
3. **Fail closed on privacy:** Any Tor or security failure must block navigation rather than silently falling back to a direct connection.

## Development Setup
1. Install **JDK 17+** and the **Android SDK** (`compileSdk 37.2`, `build-tools 37.0.0`).
2. Clone the repository and run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Build debug APKs:
   ```bash
   ./gradlew assembleDebug
   ```

## Signing Release Builds Locally
Never commit `keystore.properties` or any `.jks` / `.keystore` files. Copy `keystore.properties.example` to `keystore.properties` and configure your local keystore path and credentials.

## Pull Request Checklist
- [ ] `./gradlew testDebugUnitTest` passes with zero failures.
- [ ] No new external Google/Play Services/WebView dependencies introduced.
- [ ] Unit tests added for security, URL, or state-management changes.
- [ ] Privacy impact considered for both direct and Tor/Incognito modes.
