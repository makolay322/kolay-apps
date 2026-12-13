# Kolay Apps — Module Index

Technical reference for the eight Android apps in this monorepo. Each app has its own detailed guide under `apps/<id>/README.md`.

| App | Module | Application ID | Launcher Label | Min Android | Release Tag | Guide |
|---|---|---|---|---|---|---|
| **Kolay Hub** | `:apps:hub` | `io.github.makolay322.hub` | `Hub` | Android 8.0 (API 26) | `hub-latest` | [apps/hub/README.md](../apps/hub/README.md) |
| **Kolay QR** | `:apps:qr` | `io.github.makolay322.qr` | `QR` | Android 8.0 (API 26) | `qr-latest` | [apps/qr/README.md](../apps/qr/README.md) |
| **Kolay Scan** | `:apps:scan` | `io.github.makolay322.scan` | `Scan` | Android 8.0 (API 26) | `scan-latest` | [apps/scan/README.md](../apps/scan/README.md) |
| **Kolay Prayer** | `:apps:prayer` | `io.github.makolay322.prayer` | `Prayer` | Android 8.0 (API 26) | `prayer-latest` | [apps/prayer/README.md](../apps/prayer/README.md) |
| **Kolay Fit** | `:apps:fit` | `app.kolay.fit` | `Fit` | Android 8.0 (API 26) | `fit-latest` | [apps/fit/README.md](../apps/fit/README.md) |
| **Kolay Portal** | `apps/portal` (aapt2/javac) | `app.kolay.panel` | `Portal` | Android 7.0 (API 24) | `portal-latest` | [apps/portal/README.md](../apps/portal/README.md) |
| **Kolay Dosyalar** | `:apps:dosyalar` | `io.github.makolay322.dosyalar` | `Dosyalar` | Android 8.0 (API 26) | `files-latest` | [apps/dosyalar/README.md](../apps/dosyalar/README.md) |
| **Kolay Haber** | `:apps:haber` | `io.github.makolay322.haber` | `Haber` | Android 8.0 (API 26) | `haber-latest` | [apps/haber/README.md](../apps/haber/README.md) |

## Shared Conventions

- **Themes:** Two themes across all eight apps — **System** (follows OS light/dark) and **Takımyıldız** (night purple).
- **Versioning:** `versionName` uses `YYYY.MM.NN` (monthly sequence); `versionCode` increases strictly monotonically.
- **Updates:** Delivered exclusively by **Kolay Hub** via `catalog.json` (`makolay322/makolay322`) and per-app signed `manifest.json` releases. No other module includes an in-app updater.
- **Distribution flavors:** Gradle modules that also target Google Play define `github` and `play` flavors; neither flavor embeds an in-app updater outside Hub.
