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

1. Install **Kolay QR** from [Kolay Hub](../hub/README.md).
2. Open **QR** and grant camera access when prompted to start scanning.
3. Optionally add the **QR** Quick Settings tile from Android's notification shade for one-tap scanning.

## Permissions

| Permission | Reason |
|---|---|
| `CAMERA` | Live QR code scanning via CameraX |

Kolay QR requests **no `INTERNET` permission** and no storage permissions in either `github` or `play` flavors.

## Privacy & data handling

- **100% offline:** Decoding, generation, link inspection, and history happen strictly on your device.
- **No network access:** The app cannot send scans, images, or usage data anywhere because it has no network permission.
- **Local history:** Scan history stays in app-private storage and can be cleared at any time.

## Installation & updates

Install and update Kolay QR through **[Kolay Hub](../hub/README.md)**. Kolay QR has no built-in updater; Hub verifies SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate before installing updates (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:qr:testGithubDebugUnitTest
./gradlew :apps:qr:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
