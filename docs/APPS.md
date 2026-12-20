# Kolay Apps — Module Index

Technical reference for the seven Android apps in this monorepo. Each app has its own detailed guide under `apps/<id>/README.md`.

| App | Module | Application ID | Launcher Label | Min Android | Release Tag | Guide |
|---|---|---|---|---|---|---|
| **Kolay QR** | `:apps:qr` | `io.github.makolay322.qr` | `QR` | Android 8.0 (API 26) | `qr-latest` | [apps/qr/README.md](../apps/qr/README.md) |
| **Kolay Scan** | `:apps:scan` | `io.github.makolay322.scan` | `Scan` | Android 8.0 (API 26) | `scan-latest` | [apps/scan/README.md](../apps/scan/README.md) |
| **Kolay Prayer** | `:apps:prayer` | `io.github.makolay322.prayer` | `Prayer` | Android 8.0 (API 26) | `prayer-latest` | [apps/prayer/README.md](../apps/prayer/README.md) |
| **Kolay Portal** | `apps/portal` (aapt2/javac) | `app.kolay.panel` | `Portal` | Android 7.0 (API 24) | `portal-latest` | [apps/portal/README.md](../apps/portal/README.md) |
| **Kolay Files** | `:apps:dosyalar` | `io.github.makolay322.dosyalar` | `Files` (tr: `Dosyalar`) | Android 8.0 (API 26) | `files-latest` | [apps/dosyalar/README.md](../apps/dosyalar/README.md) |
| **Kolay News** | `:apps:haber` | `io.github.makolay322.haber` | `News` (tr: `Haber`) | Android 8.0 (API 26) | `haber-latest` | [apps/haber/README.md](../apps/haber/README.md) |
| **Kolay Toolbox** | `:apps:toolbox` | `io.github.makolay322.toolbox` | `Toolbox` | Android 8.0 (API 26) | `toolbox-latest` | [apps/toolbox/README.md](../apps/toolbox/README.md) |

## Shared Conventions

- **Themes:** Two themes across all seven apps — **System** (follows OS light/dark) and **Takımyıldız** (night purple).
- **Versioning:** `versionName` uses `YYYY.MM.NN` (monthly sequence); `versionCode` increases strictly monotonically.
- **Distribution:** Distributed exclusively via GitHub Releases (single `debug`/`release` build variant per Gradle module; no product flavors).
- **Updates:** Each app checks its own `<prefix>-latest/manifest.json` on launch (at most once every 6 hours, toggleable in Settings) and installs verified signed updates via `:core:update` (or `SelfUpdate` in Portal).
