<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/scan-latest/Kolay-Scan.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/scan.png" width="72" alt="Kolay Scan">
</p>

# Kolay Scan

Document scanner with on-device OCR, PDF tools, and local Wi-Fi scanner (eSCL / AirScan) support.

- **Application ID:** `io.github.makolay322.scan`
- **Launcher label:** `Scan`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`scan-latest`](https://github.com/makolay322/kolay-apps/releases/tag/scan-latest)

## Features

- **Camera & gallery scanning:** Live edge overlay, steady auto-capture, manual shutter, torch, multi-page batch counter, ID card mode (front + back on one A4 page), and system photo picker import.
- **Page editor:** Four-corner perspective crop with magnifier loupe, 90° rotation, 5 image filters (Original, Auto, Grayscale, B/W, Shadow removal) with "Apply to all", and page reorder/add/delete.
- **Optional on-device edge model:** LiteRT document segmentation model with automatic fallback to the classic pure-Java/Kotlin detector (defaults to OFF on ≤4 GB RAM devices).
- **On-device OCR:** `tesseract4android-openmp` with on-demand download of pinned `tesseract-ocr/tessdata_fast` language packs (SHA-256 verified), text copy/share, and searchable Unicode PDF export.
- **PDF tools & local library:** Merge, split/extract pages, reorder, rotate, delete, insert images, unlock password-protected PDFs, export PDF/JPEG (Small/Medium/High), and search your local document library by title or OCR text.
- **Wi-Fi network scanner (eSCL / AirScan):** mDNS discovery (`_uscan._tcp`, `_uscans._tcp`) and manual host entry, flatbed/ADF/duplex support, HTTPS first with per-device TOFU certificate pinning, and plain HTTP restricted to private LAN addresses.
- **Two themes & 12 languages:** **System** (light/dark) and **Takımyıldız** themes with per-app language selection.

## First use

1. Download and install `Kolay-Scan.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/scan-latest).
2. Grant camera permission to scan documents, or pick images/PDFs via Android's system picker.
3. To use OCR, open **Settings** and download only the language packs you need.
4. Optionally select **Sign in to Desk** in Settings and enter your HTTPS server and password. If you omit the scheme, Scan adds HTTPS. Open a new scan or a saved document and choose **Send to Desk**. Scan runs German OCR on all pages and offers to download the German pack if needed. Review and edit the title and text, then confirm. Shorten or manually split text longer than 100,000 characters. Titles can contain up to 300 characters.

## Permissions

| Permission | Reason |
|---|---|
| `CAMERA` | Capture document pages with live edge detection |
| `INTERNET` | Download optional SHA-256-verified OCR language packs, connect to local eSCL/AirScan Wi-Fi scanners, use Desk over HTTPS, and check GitHub Releases for signed updates |
| `REQUEST_INSTALL_PACKAGES` | Hand verified self-updates to Android's `PackageInstaller` |

No storage permissions are requested; exports use MediaStore, SAF, and `FileProvider`.

## Privacy & data handling

- **On-device processing:** Scanning, cropping, OCR, PDF editing, and library indexing all run locally on your phone.
- **Optional Desk access:** Scan sends your password to the server you enter at sign-in. It stores only the server address and session cookie, encrypted with Android Keystore and excluded from cloud backup and device transfer. Signing out clears the local session.
- **Sending a note:** After confirmation, Scan sends the edited text, title and app name to Desk. Page images and PDFs stay on the device. If a network error leaves the result uncertain, check Desk before resending. The draft stays in the open dialog.
- **Local-only scanner traffic:** Plain HTTP eSCL connections are restricted to private LAN addresses; HTTPS scanners use per-device TOFU certificate pinning.
- **Verified language packs:** Optional Tesseract traineddata files are fetched only when requested and verified by SHA-256.

## Installation & updates

Kolay Scan is distributed exclusively via GitHub Releases. Download `Kolay-Scan.apk` from [`scan-latest`](https://github.com/makolay322/kolay-apps/releases/tag/scan-latest). On launch (at most once every 6 hours, toggleable in **Settings**), the app checks GitHub Releases (`scan-latest/manifest.json`) and automatically downloads and installs signed updates after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:scan:testDebugUnitTest
./gradlew :apps:scan:assembleRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party model and library attributions.
