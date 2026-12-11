# Kolay Apps

Minimal, privacy-first Android apps built with Kotlin and Jetpack Compose. No ads, no tracking, no accounts — all user data stays on the device.

## Apps

### Kolay QR (`apps:qr`)
- **Application ID:** `io.github.makolay322.qr`
- **Launcher label:** `QR`
- **Features:** CameraX + ZXing QR scanner, torch, pinch & slider zoom, gallery image decoding via system photo picker, safe link inspection with app-link resolution, local-only scan history, QR creation (text/link, Wi-Fi, vCard), Quick Settings tile, 4 themes (Kolay, Wallpaper/Material You on API 31+, Takımyıldız, Kağıt atlas), and 12 languages with per-app language selection.
- **Flavors:**
  - `github`: Includes the signed GitHub Releases self-updater (`INTERNET` and `REQUEST_INSTALL_PACKAGES` permissions).
  - `play`: Google Play distribution without self-updater code and without `INTERNET` or `REQUEST_INSTALL_PACKAGES` permissions.

### Kolay Scan (`apps:scan`)
- **Application ID:** `io.github.makolay322.scan`
- **Launcher label:** `Scan`
- **Features:**
  - Camera document scanning with live edge overlay, steady auto-capture, manual shutter, torch, multi-page batch counter, and gallery import via system photo picker.
  - ID card mode: front + back composed onto a single A4 page.
  - Page editor: 4-corner perspective crop with magnifier loupe, 90° rotation, 5 filters (Original, Auto, Grayscale, B/W, Shadow removal) with "Apply to all", page reorder/add/delete.
  - Edge detection switch in Settings: on-device LiteRT segmentation model (FairScan GPL-3.0 model) with silent fallback to the classic pure-Java/Kotlin detector; defaults to OFF on low-RAM / ≤4 GB RAM devices.
  - On-device OCR (`tesseract4android-openmp`): no traineddata bundled in the APK; all 12 app languages downloaded on user request from pinned `tesseract-ocr/tessdata_fast` with SHA-256 verification; copy/share text and searchable PDF with Unicode `ToUnicode` CMap (Latin, Cyrillic, Arabic, Devanagari, CJK).
  - Export to PDF or JPEG (Small / Medium / High), share via `FileProvider` and save via MediaStore / SAF (no storage permissions).
  - Local document library with thumbnails, rename, delete, and search by title or OCR text.
  - Wi-Fi network scanner (eSCL / AirScan): mDNS discovery (`_uscan._tcp`, `_uscans._tcp`) + manual host, flatbed/ADF/duplex, HTTPS first with per-device TOFU certificate pinning, plain HTTP restricted strictly to private LAN addresses.
  - PDF tools (`pdfbox-android`): merge PDFs, split/extract selected pages, reorder, rotate, delete, and insert images, with password unlock and clear error handling for broken PDFs.
- **Flavors:**
  - `github`: `arm64-v8a` APK with signed GitHub Releases self-updater (`CAMERA`, `INTERNET`, `REQUEST_INSTALL_PACKAGES`).
  - `play`: Google Play distribution without self-updater (`CAMERA`, `INTERNET` for on-demand OCR language download and LAN eSCL scanner; no `REQUEST_INSTALL_PACKAGES` and no storage permissions).

### Kolay Hub (`apps:hub`)
- **Application ID:** `io.github.makolay322.hub`
- **Launcher label:** `Hub`
- **Features:** Reads the public app catalog (`catalog.json` in the profile repository), shows each Kolay app's installed version next to the latest release, and installs or updates it. Hub downloads the app's own `manifest.json` release, checks the allowed download URL, SHA-256, the pinned ECDSA P-256 signature, package name, versionCode and (for installed apps) the signing certificate, asks for confirmation in a themed sheet, then installs with `PackageInstaller`. Hub updates itself the same way.
- **Trust note:** the pinned update key of every app comes from the catalog, so the catalog repository (`makolay322/makolay322`) must stay protected: whoever can change `catalog.json` can change which key Hub trusts. Keep 2FA on and branch protection enabled there.

## Shared signing

QR, Scan, Prayer and Hub are signed with one shared release keystore and one shared ECDSA update key, so they can be installed side by side from Hub and share a signing certificate. CI secrets: `KOLAY_KEYSTORE_B64`, `KOLAY_KEYSTORE_PASSWORD`, `KOLAY_KEY_ALIAS`, `KOLAY_UPDATE_KEY_PEM`. Locally the keys live outside the repository (`tools/release.sh` reads them from `KEYDIR`). Each app's `update_pubkey.pem` holds the same public key.

A new app: see [YENI-UYGULAMA.md](YENI-UYGULAMA.md).

## Modules

- `:core:ui` — Shared flat design system, themes, Sora heading typography, vector icons, components, language helper, and settings scaffold.
- `:core:update` — ECDSA P-256 + SHA-256 verified GitHub Releases self-updater with themed bottom-sheet confirmation (included only in `github` flavor).
- `:apps:qr` — Kolay QR Android application.
- `:apps:scan` — Kolay Scan Android application.
- `:apps:hub` — Kolay Hub app installer/updater (uses `RemoteInstaller` from `:core:update`).

## Building

Requires JDK 17 and Android SDK (compileSdk 36, minSdk 26).

```bash
./gradlew :apps:qr:assembleGithubRelease :apps:qr:assemblePlayRelease \
          :apps:scan:assembleGithubRelease :apps:scan:assemblePlayRelease
./gradlew :core:update:testDebugUnitTest \
          :apps:qr:testGithubDebugUnitTest :apps:qr:testPlayDebugUnitTest \
          :apps:scan:testGithubDebugUnitTest :apps:scan:testPlayDebugUnitTest
./gradlew :apps:qr:lintGithubDebug :apps:qr:lintPlayDebug \
          :apps:scan:lintGithubDebug :apps:scan:lintPlayDebug
```

## License

The source code in this repository is licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for third-party model and library attributions.

App names (including "Kolay", "Kolay QR", and "Kolay Scan"), logos, and app icons are **not** covered by the GPL-3.0 license and may not be reused for redistributed forks or modified builds without permission.
