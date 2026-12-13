# Kolay Apps

<p align="left">
  <a href="apps/hub"><img src="docs/assets/hub.png" width="56" alt="Kolay Hub"></a>
  <a href="apps/qr"><img src="docs/assets/qr.png" width="56" alt="Kolay QR"></a>
  <a href="apps/scan"><img src="docs/assets/scan.png" width="56" alt="Kolay Scan"></a>
  <a href="apps/prayer"><img src="docs/assets/prayer.png" width="56" alt="Kolay Prayer"></a>
  <a href="apps/fit"><img src="docs/assets/fit.png" width="56" alt="Kolay Fit"></a>
  <a href="apps/portal"><img src="docs/assets/portal.png" width="56" alt="Kolay Portal"></a>
  <a href="apps/dosyalar"><img src="docs/assets/dosyalar.png" width="56" alt="Kolay Dosyalar"></a>
  <a href="apps/haber"><img src="docs/assets/haber.png" width="56" alt="Kolay Haber"></a>
</p>

Eight small, ad-free, privacy-first Android apps sharing a common design language and a verified release pipeline. No ads, no analytics, no accounts — your data stays on your device.

## Apps

| App | Purpose | Android | Details |
|---|---|---|---|
| <img src="docs/assets/hub.png" width="28" alt=""> **[Kolay Hub](apps/hub/README.md)** | Installs and updates all Kolay Android apps from verified GitHub Releases with daily update checks | 8.0+ | [README](apps/hub/README.md) |
| <img src="docs/assets/qr.png" width="28" alt=""> **[Kolay QR](apps/qr/README.md)** | Offline QR code scanner and generator with safe link inspection and local history | 8.0+ | [README](apps/qr/README.md) |
| <img src="docs/assets/scan.png" width="28" alt=""> **[Kolay Scan](apps/scan/README.md)** | Document scanner with on-device OCR, PDF tools, and LAN eSCL/AirScan Wi-Fi scanner support | 8.0+ | [README](apps/scan/README.md) |
| <img src="docs/assets/prayer.png" width="28" alt=""> **[Kolay Prayer](apps/prayer/README.md)** | Offline prayer times, Qibla compass, daily hadith, Friday cards, and halal ingredient check | 8.0+ | [README](apps/prayer/README.md) |
| <img src="docs/assets/fit.png" width="28" alt=""> **[Kolay Fit](apps/fit/README.md)** | Offline-first adaptive workouts, progressive overload, calorie/protein, and weight tracking | 8.0+ | [README](apps/fit/README.md) |
| <img src="docs/assets/portal.png" width="28" alt=""> **[Kolay Portal](apps/portal/README.md)** | Fullscreen WebWrapper for a self-hosted home server dashboard with ntfy notifications | 7.0+ | [README](apps/portal/README.md) |
| <img src="docs/assets/dosyalar.png" width="28" alt=""> **[Kolay Dosyalar](apps/dosyalar/README.md)** | Local and SMB (Samba 2/3) file manager with archives and built-in media playback | 8.0+ | [README](apps/dosyalar/README.md) |
| <img src="docs/assets/haber.png" width="28" alt=""> **[Kolay Haber](apps/haber/README.md)** | Direct RSS, RDF, and Atom news reader with on-device deduplication and optional summaries | 8.0+ | [README](apps/haber/README.md) |

All apps share two selectable themes: **System** (light/dark following Android) and **Takımyıldız** (night purple).

## Installation

Install **Kolay Hub** once. Every other Kolay app is installed and kept up to date from inside Hub.

**[⬇ Download Kolay Hub (APK)](https://github.com/makolay322/kolay-apps/releases/download/hub-latest/Kolay-Hub.apk)**

1. Open the downloaded `Kolay-Hub.apk` on your Android device and allow installs from your browser or file manager when prompted.
2. Open **Hub**, pick any of the eight apps, and tap **Install**.
3. Hub checks for updates daily and notifies you when installed Kolay apps have newer signed releases.

Please avoid downloading the other apps' APKs manually from Releases unless you are testing; Kolay Hub verifies every package and manages updates in order (updating itself last).

## Signed Distribution & Verification

- **Single updater:** Only **Kolay Hub** checks for updates and installs packages. The other seven apps (and Play flavors) contain no in-app updater and do not request `REQUEST_INSTALL_PACKAGES`.
- **Cryptographic checks:** Each app publishes an APK and a signed `manifest.json` (`YYYY.MM.NN` version names with strictly increasing `versionCode`) under its `<prefix>-latest` release tag. Before installing, Hub verifies:
  1. Download URL origin (`github.com/makolay322/kolay-apps`),
  2. File **SHA-256** digest,
  3. **ECDSA P-256** signature against the pinned public key from the [app catalog](https://github.com/makolay322/makolay322),
  4. Expected **applicationId** and strictly higher **versionCode**,
  5. Matching **APK signing certificate** for updates to already-installed apps.
- **User confirmation:** Installation always goes through Android's `PackageInstaller` with system confirmation.

## Privacy

- **Zero tracking or ads:** No analytics SDKs, crash reporters, ad networks, or user accounts.
- **No embedded secrets:** No private IPs, server URLs, passwords, or API keys are committed to this repository or bundled in APKs.
- **Local storage:** User data stays on-device; optional credentials and API keys (for example in Portal, Dosyalar, Haber, and Prayer) are encrypted with **Android Keystore (`AES-256-GCM`)**.
- **Minimal network access:** Offline apps such as Kolay QR request no `INTERNET` permission at all.

## Development

- **App catalog & overview:** [docs/APPS.md](docs/APPS.md) and each module's `apps/<id>/README.md`
- **Adding a new app:** [YENI-UYGULAMA.md](YENI-UYGULAMA.md)
- **Modules:**
  - Shared libraries: `:core:ui`, `:core:update`
  - Gradle apps: `:apps:hub`, `:apps:qr`, `:apps:scan`, `:apps:prayer`, `:apps:fit`, `:apps:dosyalar`, `:apps:haber`
  - Plain aapt2/javac app (no Gradle): `apps/portal` (`apps/portal/build.sh`, tests `apps/portal/tests/run.sh`)
- **Build requirements:** JDK 17 and Android SDK (`compileSdk 36`, `minSdk 26`; Portal uses `minSdk 24`). Example:
  ```bash
  ./gradlew :apps:hub:assembleGithubRelease
  ```
- **Shared signing:** CI builds sign all apps with one shared release keystore and one ECDSA P-256 manifest key via GitHub Actions secrets (`KOLAY_KEYSTORE_B64`, `KOLAY_KEYSTORE_PASSWORD`, `KOLAY_KEY_ALIAS`, `KOLAY_UPDATE_KEY_PEM`).
- **Catalog trust note:** Hub fetches `catalog.json` (which carries each app's pinned update public key) from `makolay322/makolay322`. Protect that repository with 2FA and branch protection.

## License

The source code in this repository is licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for third-party model, font, and library attributions.

App names (including "Kolay" and the "Kolay …" product names), logos, and app icons are **not** covered by the GPL-3.0 license and may not be reused for redistributed forks or modified builds without permission.
