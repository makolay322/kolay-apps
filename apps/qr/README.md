<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/qr-latest/Kolay-QR.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/qr.png" width="72" alt="Kolay QR">
</p>

# Kolay QR

Offline QR code scanner and creator with safe link inspection and local-only scan history.

- **Application ID:** `io.github.makolay322.qr`
- **Launcher label:** `QR`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`qr-latest`](https://github.com/makolay322/kolay-apps/releases/tag/qr-latest)

## Features

- **Fast camera scanner:** CameraX + ZXing QR decoding with torch toggle, pinch-to-zoom, and zoom slider.
- **Gallery import:** Decode QR codes from existing images through Android's system photo picker (no storage permission required).
- **Safe link inspection:** Inspects URLs before opening and resolves app-link targets so you can see where a code leads.
- **QR code creation:** Generate shareable QR codes for text/URLs, Wi-Fi networks, and vCard contacts.
- **Local history & Quick Settings tile:** Keep a private on-device scan log and launch the scanner directly from Android Quick Settings.
- **Two themes & 12 languages:** **System** (light/dark) and **Takımyıldız** themes with per-app language selection.

## First use

1. Download and install `Kolay-QR.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/qr-latest).
2. Open **QR** and grant camera access when prompted to start scanning.
3. Optionally add the **QR** Quick Settings tile from Android's notification shade for one-tap scanning.

## Permissions

| Permission | Reason |
|---|---|
| `CAMERA` | Live QR code scanning via CameraX |
| `INTERNET` | Check GitHub Releases for signed updates |
| `REQUEST_INSTALL_PACKAGES` | Hand verified self-updates to Android's `PackageInstaller` |

No storage permissions are requested.

## Privacy & data handling

- **Offline core:** Decoding, generation, link inspection, and history happen strictly on your device.
- **No tracking or telemetry:** Network access is used strictly for signed self-update checks on GitHub Releases (can be disabled in **Settings**).
- **Local history:** Scan history stays in app-private storage and can be cleared at any time.

## Installation & updates

Kolay QR is distributed exclusively via GitHub Releases. Download `Kolay-QR.apk` from [`qr-latest`](https://github.com/makolay322/kolay-apps/releases/tag/qr-latest). On launch (at most once every 6 hours, toggleable in **Settings**), the app checks GitHub Releases (`qr-latest/manifest.json`) and automatically downloads and installs signed updates after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:qr:testDebugUnitTest
./gradlew :apps:qr:assembleRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
