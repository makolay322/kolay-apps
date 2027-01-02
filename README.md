# Kolay Apps

Small, ad-free Android apps with no tracking, updated securely from GitHub Releases.

| App and download | What it does |
|---|---|
| <img src="docs/assets/qr.png" width="28" alt=""> [Kolay QR](apps/qr/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/qr-latest/Kolay-QR.apk) | Offline QR code scanner and creator with safe link inspection. |
| <img src="docs/assets/scan.png" width="28" alt=""> [Kolay Scan](apps/scan/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/scan-latest/Kolay-Scan.apk) | Document scanner with on-device text recognition and PDF tools. |
| <img src="docs/assets/prayer.png" width="28" alt=""> [Kolay Prayer](apps/prayer/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/prayer-latest/Kolay-Prayer.apk) | Offline prayer times, Qibla compass and a daily hadith. |
| <img src="docs/assets/portal.png" width="28" alt=""> [Kolay Portal](apps/portal/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/portal-latest/Kolay-Portal.apk) | Fullscreen app for your self-hosted home server dashboard. |
| <img src="docs/assets/dosyalar.png" width="28" alt=""> [Kolay Files](apps/dosyalar/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/files-latest/Kolay-Dosyalar.apk) | File manager for the phone and network (SMB) shares. |
| <img src="docs/assets/haber.png" width="28" alt=""> [Kolay News](apps/haber/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/haber-latest/Kolay-Haber.apk) | Turkish RSS and Atom news reader that needs no server. |
| <img src="docs/assets/toolbox.png" width="28" alt=""> [Kolay Toolbox](apps/toolbox/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/toolbox-latest/Toolbox.apk) | A small set of phone tools, starting with an updater for apps installed outside Google Play. |
| <img src="docs/assets/link.png" width="28" alt=""> [Kolay Link](apps/link/README.md)<br>[**⬇ Download APK**](https://github.com/makolay322/kolay-apps/releases/download/link-latest/Kolay-Link.apk) | Share clipboard text, files and selected phone notifications with a paired computer. |

## Install & updates

Install any APK directly (Android 8+; Portal supports Android 7+). Each app checks its signed GitHub Release manifest on launch and verifies the SHA-256 hash, ECDSA P-256 signature and signing certificate before installing an update.

## Build from source

Requires JDK 17 and the Android SDK (`compileSdk 36`).

```sh
./gradlew :apps:qr:assembleRelease   # Gradle modules
apps/portal/build.sh                 # Portal (aapt2/javac)
```

Module index and conventions: [docs/APPS.md](docs/APPS.md). Security and update verification: [SECURITY.md](SECURITY.md).

## License

[GPL-3.0](LICENSE) (see also [NOTICE](NOTICE)).

---

Part of [Kolay](https://github.com/makolay322)
