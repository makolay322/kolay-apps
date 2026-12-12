# Kolay Apps

<a href="apps/hub"><img src="docs/assets/hub.png" width="56" alt="Hub"></a> <a href="apps/qr"><img src="docs/assets/qr.png" width="56" alt="QR"></a> <a href="apps/scan"><img src="docs/assets/scan.png" width="56" alt="Scan"></a> <a href="apps/prayer"><img src="docs/assets/prayer.png" width="56" alt="Prayer"></a> <a href="apps/fit"><img src="docs/assets/fit.png" width="56" alt="Fit"></a> <a href="apps/portal"><img src="docs/assets/portal.png" width="56" alt="Portal"></a> <a href="apps/dosyalar"><img src="docs/assets/dosyalar.png" width="56" alt="Dosyalar"></a> <a href="apps/haber"><img src="docs/assets/haber.png" width="56" alt="Haber"></a>

Small, privacy-first Android apps. No ads, no tracking, no accounts — your data stays on your device.

## Install

Install **Hub** once. Every other Kolay app is installed and updated from inside it.

**[⬇ Download Kolay Hub (APK)](https://github.com/makolay322/kolay-apps/releases/download/hub-latest/Kolay-Hub.apk)**

1. Open the APK on your phone and allow installs from your browser/file manager when asked.
2. Open **Hub**, pick an app, tap Install.
3. Updates appear in Hub. Each download is verified (SHA-256, signature, package and signing certificate) before it is installed.

Hub currently offers: **QR**, **Scan**, **Prayer**, **Fit**, **Portal** and **Hub**. Please do not download the other apps' APKs by hand from the Releases page; Hub keeps them up to date for you.

Requires Android 8.0 (API 26) or newer.

## For developers

- Feature details: [docs/APPS.md](docs/APPS.md)
- Adding an app: [YENI-UYGULAMA.md](YENI-UYGULAMA.md)
- Shared signing: all apps use one release keystore and one ECDSA update key (CI secrets `KOLAY_KEYSTORE_B64`, `KOLAY_KEYSTORE_PASSWORD`, `KOLAY_KEY_ALIAS`, `KOLAY_UPDATE_KEY_PEM`; keys never live in the repo).
- Trust note: Hub reads the app catalog (`catalog.json`) from the profile repository `makolay322/makolay322`, which also carries the pinned update keys. Keep 2FA and branch protection on it.
- Modules: `:core:ui`, `:core:update`, `:apps:qr`, `:apps:scan`, `:apps:prayer`, `:apps:hub`, `:apps:fit`, `:apps:dosyalar`, `:apps:haber`. `apps/portal` is a plain aapt2/javac app (no Gradle): `apps/portal/build.sh`, tests `apps/portal/tests/run.sh`.
- Build: JDK 17, Android SDK (compileSdk 36, minSdk 26), e.g. `./gradlew :apps:hub:assembleGithubRelease`.

## License

The source code in this repository is licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for third-party model and library attributions.

App names (including "Kolay", "Kolay QR", and "Kolay Scan"), logos, and app icons are **not** covered by the GPL-3.0 license and may not be reused for redistributed forks or modified builds without permission.
