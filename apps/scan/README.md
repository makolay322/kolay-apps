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

1. Install **Kolay Scan** from [Kolay Hub](../hub/README.md).
2. Grant camera permission to scan documents, or pick images/PDFs via Android's system picker.
3. To use OCR, open **Settings** and download only the language packs you need.

## Permissions

| Permission | Reason |
|---|---|
| `CAMERA` | Capture document pages with live edge detection |
| `INTERNET` | Download optional SHA-256-verified OCR language packs and connect to local LAN eSCL/AirScan Wi-Fi scanners |

No storage permissions are requested; exports use MediaStore, SAF, and `FileProvider`.

## Privacy & data handling

- **On-device processing:** Scanning, cropping, OCR, PDF editing, and library indexing all run locally on your phone; documents are never uploaded to external servers.
- **Local-only scanner traffic:** Plain HTTP eSCL connections are restricted to private LAN addresses; HTTPS scanners use per-device TOFU certificate pinning.
- **Verified language packs:** Optional Tesseract traineddata files are fetched only when requested and verified by SHA-256.

## Installation & updates

Install and update Kolay Scan through **[Kolay Hub](../hub/README.md)**. Kolay Scan has no built-in updater; Hub verifies SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate before installing updates (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:scan:testGithubDebugUnitTest
./gradlew :apps:scan:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party model and library attributions.
