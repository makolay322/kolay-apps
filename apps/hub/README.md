<p align="left">
  <img src="../../docs/assets/hub.png" width="72" alt="Kolay Hub">
</p>

# Kolay Hub

Verified installer and daily update manager for all Kolay Android apps.

- **Application ID:** `io.github.makolay322.hub`
- **Launcher label:** `Hub`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`hub-latest`](https://github.com/makolay322/kolay-apps/releases/tag/hub-latest)

## Features

- **Unified app catalog:** Reads `catalog.json` from `makolay322/makolay322` and lists every Kolay app with its icon, short summary, installed version, and latest release version.
- **One-tap Install / Open / Update:** Install new Kolay apps or update installed ones from a single screen.
- **Daily background update checks:** Uses a unique 24-hour network-constrained `WorkManager` job (plus catch-up on launch if 24 hours have passed) to check **installed** Kolay packages only.
- **Single grouped notification:** Posts at most one "Updates available" notification per unique update set; tapping it opens Hub and starts a persistent sequential update queue that updates Hub itself last.
- **Full cryptographic verification:** Verifies allowed release URL, SHA-256 digest, ECDSA P-256 manifest signature against the pinned public key, expected package ID, strictly higher `versionCode`, and matching APK signing certificate.
- **Two themes & localization:** Supports **System** (light/dark) and **Takımyıldız** themes and 12 interface languages.

## First use

1. Download and install [`Kolay-Hub.apk`](https://github.com/makolay322/kolay-apps/releases/download/hub-latest/Kolay-Hub.apk).
2. Open **Hub** and grant notification permission (Android 13+) if you want daily update alerts.
3. Tap **Install** on any app; Android will prompt once to allow installs from **Hub** (`REQUEST_INSTALL_PACKAGES`).

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Fetch the public app catalog, signed `manifest.json` files, app icons, and release APKs from GitHub |
| `REQUEST_INSTALL_PACKAGES` | Hand verified APKs to Android's `PackageInstaller` for user-confirmed installation |
| `POST_NOTIFICATIONS` | Show a single notification when updates are available for installed Kolay apps |
| `<queries>` (`MAIN`/`LAUNCHER`) | Detect installed Kolay packages and versions without `QUERY_ALL_PACKAGES` |

## Privacy & data handling

- **No accounts or tracking:** Hub performs read-only HTTPS requests to GitHub (`raw.githubusercontent.com` and `github.com`) and stores only local catalog/icon cache and install-queue state on-device.
- **No telemetry:** Your list of installed Kolay apps is evaluated locally and never uploaded.
- **Trust boundary:** Pinned ECDSA P-256 public keys are read from `makolay322/makolay322/catalog.json`; releases that fail signature, hash, package, version, or signing-certificate checks are rejected before installation.

## Installation & updates

Hub is the single updater for the entire Kolay Android suite and updates itself using the exact same verification pipeline (`YYYY.MM.NN` versions, increasing `versionCode`, `PackageInstaller` confirmation).

## Development

```bash
./gradlew :apps:hub:testGithubDebugUnitTest
./gradlew :apps:hub:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
