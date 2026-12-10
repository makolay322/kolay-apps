# Kolay Apps

Minimal, privacy-first Android apps built with Kotlin and Jetpack Compose. No ads, no tracking, no accounts — all user data stays on the device.

## Apps

### Kolay QR (`apps:qr`)
- **Application ID:** `io.github.makolay322.qr`
- **Features:** CameraX + ZXing QR scanner, torch, pinch & slider zoom, gallery image decoding via system photo picker, safe link inspection with app-link resolution, local-only scan history, QR creation (text/link, Wi-Fi, vCard), Quick Settings tile, 4 themes (Kolay, Wallpaper/Material You on API 31+, Takımyıldız, Kağıt atlas), and 12 languages with per-app language selection.
- **Flavors:**
  - `github`: Includes the signed GitHub Releases self-updater (`INTERNET` and `REQUEST_INSTALL_PACKAGES` permissions).
  - `play`: Google Play distribution without self-updater code and without `INTERNET` or `REQUEST_INSTALL_PACKAGES` permissions.

## Modules

- `:core:ui` — Shared flat design system, themes, Sora heading typography, vector icons, components, language helper, and settings scaffold.
- `:core:update` — ECDSA P-256 + SHA-256 verified GitHub Releases self-updater with themed bottom-sheet confirmation (included only in `github` flavor).
- `:apps:qr` — Kolay QR Android application.

## Building

Requires JDK 17 and Android SDK (compileSdk 36, minSdk 26).

```bash
./gradlew :apps:qr:assembleGithubRelease :apps:qr:assemblePlayRelease
./gradlew :core:update:testDebugUnitTest :apps:qr:testGithubDebugUnitTest :apps:qr:testPlayDebugUnitTest
./gradlew :apps:qr:lintGithubDebug :apps:qr:lintPlayDebug
```

## License

The source code in this repository is licensed under the [GNU General Public License v3.0](LICENSE).

App names (including "Kolay" and "Kolay QR"), logos, and app icons are **not** covered by the GPL-3.0 license and may not be reused for redistributed forks or modified builds without permission.
