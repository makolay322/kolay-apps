<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/haber-latest/Kolay-Haber.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/haber.png" width="72" alt="Kolay News">
</p>

# Kolay News

Standalone Turkish RSS and Atom reader. No account needed.

- **Application ID:** `io.github.makolay322.haber`
- **Launcher label:** `News` (`Haber` in Turkish)
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`haber-latest`](https://github.com/makolay322/kolay-apps/releases/tag/haber-latest)

## Features

- **Sources:** the app fetches enabled feeds from its [155-feed catalog](src/main/java/io/github/makolay322/haber/Sources.kt) across 11 topics directly over HTTPS when it enters the foreground. Fifteen core sources are enabled by default and all additional sources can be toggled on or off by topic in Settings (ordered approximately by publisher popularity using the Tranco Top 1M list).
- **Reading:** Swipe up or down to move between stories. Double-tap a story to open the original article. Choose a browser in Settings. Firefox is preselected when installed.
- **Read marks:** A story counts as read after it stays in view for 700 ms. Filled dots show read stories, outlined dots show unread ones and the larger dot marks the current story. The counts cover the current feed list.

## First use

Download and install `Kolay-Haber.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/haber-latest).

## Privacy & data handling

The last successful response from each source and reading history stay on the device. Cached headlines and summaries work offline. Images are loaded from publishers when available. Opening an article sends its URL to the selected browser.

## Installation & updates

Updates are installed from the `haber-latest` channel after verifying SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode` and APK signing certificate.

## Development

```bash
./gradlew :apps:haber:testDebugUnitTest
./gradlew :apps:haber:assembleRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
