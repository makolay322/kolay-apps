<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/qr-latest/Kolay-QR.apk"><img src="https://img.shields.io/badge/%E2%AC%87_QR-2ea44f?style=for-the-badge" alt="⬇ QR"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/scan-latest/Kolay-Scan.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Scan-2ea44f?style=for-the-badge" alt="⬇ Scan"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/prayer-latest/Kolay-Prayer.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Prayer-2ea44f?style=for-the-badge" alt="⬇ Prayer"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/portal-latest/Kolay-Portal.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Portal-2ea44f?style=for-the-badge" alt="⬇ Portal"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/files-latest/Kolay-Dosyalar.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Files-2ea44f?style=for-the-badge" alt="⬇ Files"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/haber-latest/Kolay-Haber.apk"><img src="https://img.shields.io/badge/%E2%AC%87_News-2ea44f?style=for-the-badge" alt="⬇ News"></a>
  <a href="https://github.com/makolay322/kolay-apps/releases/download/toolbox-latest/Toolbox.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Toolbox-2ea44f?style=for-the-badge" alt="⬇ Toolbox"></a>
</p>

# Kolay Apps

<p align="left">
  <a href="apps/qr"><img src="docs/assets/qr.png" width="56" alt="Kolay QR"></a>
  <a href="apps/scan"><img src="docs/assets/scan.png" width="56" alt="Kolay Scan"></a>
  <a href="apps/prayer"><img src="docs/assets/prayer.png" width="56" alt="Kolay Prayer"></a>
  <a href="apps/portal"><img src="docs/assets/portal.png" width="56" alt="Kolay Portal"></a>
  <a href="apps/dosyalar"><img src="docs/assets/dosyalar.png" width="56" alt="Kolay Files"></a>
  <a href="apps/haber"><img src="docs/assets/haber.png" width="56" alt="Kolay News"></a>
  <a href="apps/toolbox"><img src="docs/assets/toolbox.png" width="56" alt="Toolbox"></a>
</p>

Seven small, ad-free, privacy-first Android apps sharing a common design language and a verified release pipeline. No ads or analytics. Server-backed features use your own services.

## Apps

| App | Purpose | Android | Download |
|---|---|---|---|
| <img src="docs/assets/qr.png" width="28" alt=""> **[Kolay QR](apps/qr/README.md)** | Offline QR code scanner and generator with safe link inspection and local history | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/qr-latest/Kolay-QR.apk) · [README](apps/qr/README.md) |
| <img src="docs/assets/scan.png" width="28" alt=""> **[Kolay Scan](apps/scan/README.md)** | Document scanner with on-device OCR, PDF tools, and LAN eSCL/AirScan Wi-Fi scanner support | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/scan-latest/Kolay-Scan.apk) · [README](apps/scan/README.md) |
| <img src="docs/assets/prayer.png" width="28" alt=""> **[Kolay Prayer](apps/prayer/README.md)** | Offline prayer times, Qibla compass, daily hadith, Friday cards, and halal ingredient check | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/prayer-latest/Kolay-Prayer.apk) · [README](apps/prayer/README.md) |
| <img src="docs/assets/portal.png" width="28" alt=""> **[Kolay Portal](apps/portal/README.md)** | Fullscreen WebWrapper for a self-hosted home server dashboard with ntfy notifications | 7.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/portal-latest/Kolay-Portal.apk) · [README](apps/portal/README.md) |
| <img src="docs/assets/dosyalar.png" width="28" alt=""> **[Kolay Files](apps/dosyalar/README.md)** | Local and SMB (Samba 2/3) file manager with archives and built-in media playback | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/files-latest/Kolay-Dosyalar.apk) · [README](apps/dosyalar/README.md) |
| <img src="docs/assets/haber.png" width="28" alt=""> **[Kolay News](apps/haber/README.md)** | Standalone Turkish RSS and Atom reader with offline summaries and local reading history | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/haber-latest/Kolay-Haber.apk) · [README](apps/haber/README.md) |
| <img src="docs/assets/toolbox.png" width="28" alt=""> **[Kolay Toolbox](apps/toolbox/README.md)** | A growing set of phone tools; starts with an app updater for apps installed outside Google Play (APKMirror, APKPure, LiteAPKs) | 8.0+ | [APK](https://github.com/makolay322/kolay-apps/releases/download/toolbox-latest/Toolbox.apk) · [README](apps/toolbox/README.md) |


All apps share two selectable themes: **System** (light/dark following Android) and **Takımyıldız** (night purple).

## Installation & Signed Self-Updates

All Kolay apps are distributed exclusively via [GitHub Releases](https://github.com/makolay322/kolay-apps/releases) (APK downloads from the table above).

- **Automatic updates:** Each app checks its own GitHub Releases channel (`<prefix>-latest/manifest.json`) on launch (at most once every 6 hours, configurable in **Settings**) and automatically downloads and installs signed updates.
- **Cryptographic checks:** Each app publishes an APK and a signed `manifest.json` (`YYYY.MM.NN` version names with strictly increasing `versionCode`). Before installing, the app verifies:
  1. Download URL origin (`github.com/makolay322/kolay-apps`),
  2. File **SHA-256** digest,
  3. **ECDSA P-256** signature against the pinned public key bundled in the app,
  4. Expected **applicationId** and strictly higher **versionCode**,
  5. Matching **APK signing certificate**.
- **User confirmation:** Installation always goes through Android's `PackageInstaller` with system confirmation (and Android's install-from-source permission prompt on first use).

## Privacy

- **Zero tracking or ads:** No analytics SDKs, crash reporters, or ad networks.
- **No embedded secrets:** No private IPs, server URLs, passwords, or API keys are committed to this repository or bundled in APKs.
- **Local storage:** Local caches stay on-device. Kolay News fetches feeds and images directly from publishers. Credentials and API keys (for example in Portal, Files, and Prayer) are encrypted with **Android Keystore (`AES-256-GCM`)**.
- **Minimal network access:** Offline apps such as Kolay QR use network access strictly for signed self-update checks on GitHub Releases (toggleable in **Settings**); other apps use network access only for their documented features and update checks.

## Development

- **App index & overview:** [docs/APPS.md](docs/APPS.md) and each module's `apps/<id>/README.md`
- **Adding a new app:** [YENI-UYGULAMA.md](YENI-UYGULAMA.md)
- **Modules:**
  - Shared libraries: `:core:ui`, `:core:update`
  - Gradle apps: `:apps:qr`, `:apps:scan`, `:apps:prayer`, `:apps:dosyalar`, `:apps:haber`, `:apps:toolbox`
  - Plain aapt2/javac app (no Gradle): `apps/portal` (`apps/portal/build.sh`, tests `apps/portal/tests/run.sh`)
- **Build requirements:** JDK 17 and Android SDK (`compileSdk 36`, `minSdk 26`; Portal uses `minSdk 24`). Example:
  ```bash
  ./gradlew :apps:qr:assembleRelease
  ```
- **Shared signing:** CI builds sign all apps with one shared release keystore and one ECDSA P-256 manifest key via GitHub Actions secrets (`KOLAY_KEYSTORE_B64`, `KOLAY_KEYSTORE_PASSWORD`, `KOLAY_KEY_ALIAS`, `KOLAY_UPDATE_KEY_PEM`).

## License

The source code in this repository is licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for third-party model, font, and library attributions.

App names (including "Kolay" and the "Kolay …" product names), logos, and app icons are **not** covered by the GPL-3.0 license and may not be reused for redistributed forks or modified builds without permission.
