<p align="left">
  <img src="../../docs/assets/dosyalar.png" width="72" alt="Kolay Dosyalar">
</p>

# Kolay Dosyalar

Local and Samba (SMB 2/3) file manager with archives, background transfers, and built-in media playback.

- **Application ID:** `io.github.makolay322.dosyalar`
- **Launcher label:** `Dosyalar`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`files-latest`](https://github.com/makolay322/kolay-apps/releases/tag/files-latest)

## Features

- **Local, SAF & SMB 2/3 browsing:** Manage device folders, Storage Access Framework locations, and Samba shares over LAN or Tailscale with network discovery and saved server bookmarks.
- **File operations & background transfers:** Copy, verified moves, numbered batch renaming, trash, favorites, recent folders, and reliable background transfers via `TransferService` with progress notifications.
- **Archives & share target:** Browse ZIP and RAR files, open or extract individual entries, create and extract ZIP archives and receive files via Android's **"Save to Dosyalar"** share target.
- **Built-in viewers & players:** Images, text and code, EPUB text, DOCX, XLSX, PPTX, CSV/TSV, ODT and ODS previews, and seekable local and SMB video/audio playback. Use Open with for other formats.
- **Toolkit reader** (ported from Toolkit commit `b6e7dba`) opens documents from the browser and Android content URIs. PDF controls include continuous or paged reading, landscape spreads, pinch zoom, page thumbnails, outline navigation, text search with matching page links, fast scrolling, page jumps and per-document reading positions. Use the view menu for brightness, colors, rotation and volume keys.
- **Two themes:** **System** (light/dark) and **Takımyıldız** themes aligned with the shared Kolay UI kit.

## First use

1. Install **Kolay Dosyalar** from [Kolay Hub](../hub/README.md).
2. Grant storage access when prompted to browse local folders (or pick individual folders via Android's folder picker).
3. Optionally add a local/Tailscale SMB server under network shares to browse and stream remote files.

## Permissions

| Permission | Reason |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` (Android 11+) / `READ_EXTERNAL_STORAGE` & `WRITE_EXTERNAL_STORAGE` (Android 10 and below) | Full local file management (browse, copy, move, rename, archive, delete) |
| `INTERNET` | Connect to SMB servers and download the optional legacy Office reader from GitHub |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK` | Keep long file copy/move transfers running reliably in the background |
| `POST_NOTIFICATIONS` | Show transfer progress and completion notifications |
| `REQUEST_INSTALL_PACKAGES` | Open a user-selected APK in the Android installer after source approval |

## Privacy & data handling

- **Encrypted SMB credentials:** Saved Samba server credentials are encrypted on-device with **Android Keystore (`SecretStore`)**; `allowBackup="false"`, `usesCleartextTraffic="false"`.
- **Private network focus:** The optional DOC/XLS/PPT plugin downloads from GitHub on request. The app verifies the pinned size and SHA-256 before loading it. Documents are processed on the device. No cloud sync, telemetry or analytics.
- **Temporary previews:** APKs, extracted entries and remote documents use private cache files. The reader removes temporary copies on close. Archive and APK previews are cleaned after one day on subsequent use. Archive browsing is limited to 512 MiB and 10,000 files, with up to 128 MiB extracted per selection.

## Installation & updates

Install and update Kolay Dosyalar through **[Kolay Hub](../hub/README.md)**. Kolay Dosyalar has no built-in updater; Hub verifies SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate before installing updates (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:dosyalar:testGithubDebugUnitTest
./gradlew :apps:dosyalar:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party library attributions.
