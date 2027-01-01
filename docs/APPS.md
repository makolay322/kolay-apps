# Kolay Apps — Module Index

Technical reference for the eight Android apps in this monorepo. Guides are linked below.

| App | Module | Application ID | Launcher Label | Min Android | Release Tag | Guide |
|---|---|---|---|---|---|---|
| **Kolay QR** | `:apps:qr` | `io.github.makolay322.qr` | `QR` | Android 8.0 (API 26) | `qr-latest` | [apps/qr.md](apps/qr.md) |
| **Kolay Scan** | `:apps:scan` | `io.github.makolay322.scan` | `Scan` | Android 8.0 (API 26) | `scan-latest` | [apps/scan.md](apps/scan.md) |
| **Kolay Prayer** | `:apps:prayer` | `io.github.makolay322.prayer` | `Prayer` | Android 8.0 (API 26) | `prayer-latest` | [apps/prayer.md](apps/prayer.md) |
| **Kolay Portal** | `apps/portal` (aapt2/javac) | `app.kolay.panel` | `Portal` | Android 7.0 (API 24) | `portal-latest` | [apps/portal.md](apps/portal.md) |
| **Kolay Files** | `:apps:dosyalar` | `io.github.makolay322.dosyalar` | `Files` (tr: `Dosyalar`) | Android 8.0 (API 26) | `files-latest` | [apps/dosyalar.md](apps/dosyalar.md) |
| **Kolay News** | `:apps:haber` | `io.github.makolay322.haber` | `News` (tr: `Haber`) | Android 8.0 (API 26) | `haber-latest` | [apps/haber.md](apps/haber.md) |
| **Kolay Toolbox** | `:apps:toolbox` | `io.github.makolay322.toolbox` | `Toolbox` | Android 8.0 (API 26) | `toolbox-latest` | [apps/toolbox.md](apps/toolbox.md) |
| **Kolay Link** | `:apps:link` | `io.github.makolay322.link` | `Link` | Android 8.0 (API 26) | `link-latest` | [Link guide](../apps/link/README.md) |

## Shared Conventions

- **Themes:** Two themes across all eight apps — **System** (follows OS light/dark) and **Takımyıldız** (night purple).
- **Versioning:** `versionName` uses `YYYY.MM.NN` (monthly sequence); `versionCode` increases strictly monotonically.
- **Distribution:** Distributed exclusively via GitHub Releases (single `debug`/`release` build variant per Gradle module; no product flavors).
- **Updates:** Each app checks its own `<prefix>-latest/manifest.json` on launch (at most once every 6 hours, toggleable in Settings) and installs verified signed updates via `:core:update` (or `SelfUpdate` in Portal).

## Development

- Adding a new app: [YENI-UYGULAMA.md](../YENI-UYGULAMA.md)
- Shared libraries: `:core:ui`, `:core:update`. `apps/portal` is a plain aapt2/javac build (`apps/portal/build.sh`, tests `apps/portal/tests/run.sh`).
- Requirements: JDK 17 and Android SDK (`compileSdk 36`). Example: `./gradlew :apps:qr:assembleRelease`
- CI signs all apps with one release keystore and one ECDSA P-256 manifest key from GitHub Actions secrets.

## Update verification and privacy

- Before installing an update the app checks the download origin, SHA-256, ECDSA P-256 signature, applicationId, a higher versionCode and the APK signing certificate. Installation always asks for confirmation.
- No analytics, ads or embedded secrets. Stored credentials and API keys are encrypted with Android Keystore. Network access is limited to documented features and update checks.
