<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/portal-latest/Kolay-Portal.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/portal.png" width="72" alt="Kolay Portal">
</p>

# Kolay Portal

Lightweight, zero-dependency fullscreen Android WebWrapper for a self-hosted home server dashboard, with an integrated `ntfy` notification client.

- **Application ID:** `app.kolay.panel`
- **Launcher label:** `Portal`
- **Minimum Android:** Android 7.0 (API 24)
- **Release channel:** [`portal-latest`](https://github.com/makolay322/kolay-apps/releases/tag/portal-latest)

## Features

- **Fullscreen 0-bar WebWrapper:** Loads your self-hosted dashboard directly without redundant native chrome, with a JavaScript bridge (`PortalDl.openSettings()`) to native settings and quick-switch chips.
- **Automatic LAN/Tailscale selection & fallback:** Probes configured candidate addresses in parallel to pick the fastest reachable panel and falls back to your remote portal URL when away from home.
- **Easy setup & setup codes:** One-step role-based setup (`POST /api/portal/kur` returning a per-device expiring read-only `ntfy` token without storing the password) or `kolayportal1:` setup code / QR / deep link (`kolayportal://kur#<code>`).
- **Foreground stream + scheduled background notifications:** Streams live `ntfy` notifications while the app is open and syncs queued messages in the background via network-constrained `JobScheduler` (`NtfyJob`) — no persistent foreground service or permanent status notification. Supports `acil` (urgent) and `bilgi` (informational) topics with SQLite deduplication (`NtfyDb`).
- **WebView helpers & two themes:** File picker, `blob:`/`DownloadManager` downloads, fullscreen video, and **System** (light/dark) + **Takımyıldız** themes forwarded to the web panel via the `tema` cookie.

## First use

1. Download and install `Kolay-Portal.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/portal-latest).
2. On the first screen, enter your self-hosted panel address (for example `panel.example.invalid`) and password for Easy Setup, or scan/paste a `kolayportal1:` setup code.
3. Grant notification permission (Android 13+) to receive `acil` and `bilgi` alerts from your `ntfy` server.

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Connect to your user-configured self-hosted dashboard, `ntfy` server, and GitHub Releases for signed update checks |
| `REQUEST_INSTALL_PACKAGES` | Hand verified self-updates to Android's `PackageInstaller` |
| `ACCESS_NETWORK_STATE` | Detect network changes to re-select LAN/Tailscale routes and trigger notification sync |
| `POST_NOTIFICATIONS` | Display `acil` and `bilgi` notifications |
| `RECEIVE_BOOT_COMPLETED` | Reschedule `NtfyJob` after device reboot or app update |
| `WRITE_EXTERNAL_STORAGE` (API ≤28) | Save WebView downloads on Android 9 and older |

## Privacy & data handling

- **Zero embedded configuration:** No server URLs, IPs, topics, or credentials exist in source code or APKs; everything is entered by the user.
- **Hardware-backed encryption:** Addresses, tokens, and credentials are encrypted locally with **Android Keystore (`AES/GCM/NoPadding`, 256-bit)**; `allowBackup="false"`.
- **Safe transport guard:** Passwords and bearer tokens are sent only over HTTPS or to private-network hosts (RFC 1918, Tailscale CGNAT, IPv6 ULA, loopback) enforced in code (`Kolay.safeUrl`).
- **No tracking:** Connects only to the addresses you configure.

## Installation & updates

Kolay Portal is distributed exclusively via GitHub Releases. Download `Kolay-Portal.apk` from [`portal-latest`](https://github.com/makolay322/kolay-apps/releases/tag/portal-latest). On launch (at most once every 6 hours, toggleable in **Settings**), the app checks GitHub Releases (`portal-latest/manifest.json`) and automatically downloads and installs signed updates after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate (`YYYY.MM.NN`).

## Development

`apps/portal` is built with plain `aapt2` and `javac` (no Gradle or third-party dependencies):

```bash
apps/portal/tests/run.sh
apps/portal/build.sh
```

Requires JDK 17 and Android SDK (`platforms/android-34` and `build-tools/34.0.0`).

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for details.
