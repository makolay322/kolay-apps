<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/prayer-latest/Kolay-Prayer.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/prayer.png" width="72" alt="Kolay Prayer">
</p>

# Kolay Prayer

Offline prayer times, Qibla compass, daily hadith, Friday cards, and halal ingredient check.

- **Application ID:** `io.github.makolay322.prayer`
- **Launcher label:** `Prayer`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`prayer-latest`](https://github.com/makolay322/kolay-apps/releases/tag/prayer-latest)

## Features

- **Offline prayer times:** Location-based prayer time calculation with an offline city database, live countdown, prayer reminders, religious days calendar, and a resizable home screen widget.
- **Qibla compass:** Compass-based Qibla direction using your saved location with magnetic declination adjustment.
- **Daily hadith & Friday cards:** On-device hadith browsing and shareable Friday message card renderer.
- **Halal ingredient check:** Scan a product barcode or photograph an ingredient label to look up ingredients (Open Food Facts) and evaluate them with an optional user-supplied Gemini API key.
- **Two themes & localization:** **System** (light/dark) and **Takımyıldız** themes.

## First use

1. Download and install `Kolay-Prayer.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/prayer-latest).
2. Choose your city from the offline list or allow coarse location access once to set coordinates automatically.
3. Optionally enable prayer reminders, add the home screen widget, or add your own Gemini API key in **Settings** if you want AI-assisted halal label checks.

## Permissions

| Permission | Reason |
|---|---|
| `ACCESS_COARSE_LOCATION` | Optional automatic city/coordinate detection for prayer times and Qibla |
| `CAMERA` | Optional barcode scanning and ingredient label capture in Halal Check |
| `INTERNET` | Optional Open Food Facts barcode lookup, optional user-configured Gemini API requests, and signed update checks |
| `POST_NOTIFICATIONS` | Deliver prayer time reminder notifications |
| `SCHEDULE_EXACT_ALARM` | Schedule accurate prayer time reminders |
| `RECEIVE_BOOT_COMPLETED` | Restore scheduled prayer reminders and widget updates after device reboot |
| `REQUEST_INSTALL_PACKAGES` | Hand verified self-updates to Android's `PackageInstaller` |

## Privacy & data handling

- **Offline core:** Prayer times, Qibla direction, religious days, hadiths, and Friday cards work completely offline with zero network calls.
- **Encrypted optional key:** If you enter a Gemini API key for Halal Check, it is stored locally using Android Keystore (`SecretStore`) and sent only when you explicitly request an evaluation.
- **No tracking:** No accounts, analytics, or background location tracking (`usesCleartextTraffic="false"`).

## Installation & updates

Kolay Prayer is distributed exclusively via GitHub Releases. Download `Kolay-Prayer.apk` from [`prayer-latest`](https://github.com/makolay322/kolay-apps/releases/tag/prayer-latest). On launch (at most once every 6 hours, toggleable in **Settings**), the app checks GitHub Releases (`prayer-latest/manifest.json`) and automatically downloads and installs signed updates after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:prayer:testDebugUnitTest
./gradlew :apps:prayer:assembleRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party library and hadith attributions.
