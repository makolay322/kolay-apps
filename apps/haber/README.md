<p align="left">
  <img src="../../docs/assets/haber.png" width="72" alt="Kolay Haber">
</p>

# Kolay Haber

Direct RSS, RDF, and Atom news reader with on-device deduplication, local caching, and optional Gemini headline summaries.

- **Application ID:** `io.github.makolay322.haber`
- **Launcher label:** `Haber`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`haber-latest`](https://github.com/makolay322/kolay-apps/releases/tag/haber-latest)

## Features

- **Direct publisher feeds:** Fetches 137 public RSS, RDF, and Atom feeds across 12 categories directly from publishers — no intermediary server. Eleven Turkish feeds are enabled on fresh install; app updates keep your selections and leave newly added feeds disabled.
- **Flexible source management:** Toggle entire categories or individual feeds, view enabled/total counts, search by outlet name, domain, or category, and bookmark articles in Saved.
- **On-device deduplication & ranking:** Deduplicates items by entry ID and tracking-stripped URL, merges near-identical headlines within a 48-hour window (normalized text and ≥68% Jaccard similarity), prioritizes unread stories, downranks clickbait/short titles, and diversifies consecutive outlets and categories.
- **Data-conscious caching:** Conditional HTTP requests (OkHttp), local Room cache, HTTPS-only thumbnails with a 40 MiB disk cache, Data Saver mode (cached thumbnails only), or thumbnails disabled altogether.
- **Optional Gemini summaries:** Disabled by default; if you add your own Gemini API key, tap summarize on demand to get a quick summary from public headlines only.
- **Background refresh & two themes:** Scheduled `WorkManager` refresh notifications and **System** (light/dark) + **Takımyıldız** themes.

## First use

1. Download and install `Kolay-Haber.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/haber-latest).
2. Open **Haber** to fetch the default feeds, or open the **Sources** tab to pick the categories and publishers you want.
3. Optionally enable notifications for background updates or configure Data Saver / Gemini API key in **Settings**.

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Fetch enabled public RSS/RDF/Atom feeds, HTTPS thumbnails, optional on-demand Gemini summaries, and signed update checks |
| `POST_NOTIFICATIONS` | Notify when scheduled background refreshes bring new stories |
| `REQUEST_INSTALL_PACKAGES` | Hand verified self-updates to Android's `PackageInstaller` |

## Privacy & data handling

- **Direct-to-publisher fetches:** Feeds are fetched directly from their publishers over HTTPS (`usesCleartextTraffic="false"`), with tracking parameters stripped from article URLs and local storage only (`allowBackup="false"`).
- **Strict Gemini scope:** Gemini is off by default. When enabled with your own API key and triggered manually, **only public headline text** is sent to Google — never article links, body text, reading history, or preferences.
- **No tracking:** No accounts, analytics, or remote reader sync.

## Installation & updates

Kolay Haber is distributed exclusively via GitHub Releases. Download `Kolay-Haber.apk` from [`haber-latest`](https://github.com/makolay322/kolay-apps/releases/tag/haber-latest). On launch (at most once every 6 hours, toggleable in **Settings**), the app checks GitHub Releases (`haber-latest/manifest.json`) and automatically downloads and installs signed updates after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:haber:testDebugUnitTest
./gradlew :apps:haber:assembleRelease
```

Key libraries: `jsoup` (MIT), AndroidX `Room` (Apache-2.0), `OkHttp` (Apache-2.0), `Coil` (Apache-2.0).

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
