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
- **File operations & background transfers:** Copy, move, rename, trash, batch operations, and reliable background transfers via `TransferService` with progress notifications.
- **Archives & share target:** Browse ZIP and RAR files, open or extract individual entries, create and extract ZIP archives and receive files via Android's **"Save to Dosyalar"** share target.
- **Built-in viewers & players:** Images, text and code, PDF pages, EPUB text, DOCX, XLSX, ODT and ODS previews, and seekable local and SMB video/audio playback. Use Open with for other formats.
- **Two themes:** **System** (light/dark) and **Takımyıldız** themes aligned with the shared Kolay UI kit.

## First use

1. Install **Kolay Dosyalar** from [Kolay Hub](../hub/README.md).
2. Grant storage access when prompted to browse local folders (or pick individual folders via Android's folder picker).
3. Optionally add a local/Tailscale SMB server under network shares to browse and stream remote files.

## Permissions

| Permission | Reason |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` (Android 11+) / `READ_EXTERNAL_STORAGE` & `WRITE_EXTERNAL_STORAGE` (Android 10 and below) | Full local file management (browse, copy, move, rename, archive, delete) |
| `INTERNET` | Connect to user-configured LAN / Tailscale SMB (Samba) servers |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK` | Keep long file copy/move transfers running reliably in the background |
| `POST_NOTIFICATIONS` | Show transfer progress and completion notifications |
| `REQUEST_INSTALL_PACKAGES` | Open a user-selected APK in the Android installer after source approval |

## Privacy & data handling

- **Encrypted SMB credentials:** Saved Samba server credentials are encrypted on-device with **Android Keystore (`SecretStore`)**; `allowBackup="false"`, `usesCleartextTraffic="false"`.
- **Private network focus:** Connects only to SMB hosts you configure; no cloud sync, telemetry, or analytics.
- **Temporary previews:** APKs, extracted entries and remote documents use private cache files. Older copies are cleaned on subsequent use after one day. Archive browsing is limited to 512 MiB and 10,000 files, with up to 128 MiB extracted per selection.

## Installation & updates

Install and update Kolay Dosyalar through **[Kolay Hub](../hub/README.md)**. Kolay Dosyalar has no built-in updater; Hub verifies SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate before installing updates (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:dosyalar:testGithubDebugUnitTest
./gradlew :apps:dosyalar:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party library attributions.
