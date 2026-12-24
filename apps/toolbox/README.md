<p align="center">
  <a href="https://github.com/makolay322/kolay-apps/releases/download/toolbox-latest/Toolbox.apk"><img src="https://img.shields.io/badge/%E2%AC%87_Download_APK-2ea44f?style=for-the-badge" alt="⬇ Download APK"></a>
</p>

<p align="left">
  <img src="../../docs/assets/toolbox.png" width="72" alt="Toolbox">
</p>

# Kolay Toolbox

A growing set of phone tools. The first one is an **app updater** for apps installed outside Google Play.

- **Application ID:** `io.github.makolay322.toolbox`
- **Launcher label:** `Toolbox`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`toolbox-latest`](https://github.com/makolay322/kolay-apps/releases/tag/toolbox-latest)

## Tools

- **App updater**, in two tabs:
  - **Kolay** (default): lists the Kolay apps in the public [catalog](https://github.com/makolay322/makolay322/blob/main/catalog.json), installed or not, and installs or updates them from their signed GitHub Releases.
  - **Other**: lists apps that were not installed from Google Play and looks up the newest version on **Official** (APKMirror + APKPure, whichever is newer) or **Lite** (LiteAPKs). Plain APKs and split bundles (XAPK, APKM, APKS) are supported; the file is checked (package name, newer version, same signing certificate) and deleted after installation.
- Sources are read with a built-in browser (WebView) and small page scripts. When a site asks for a human check or the download does not start by itself, the page is shown so you can tap it.
- In the **Other** tab each app can be tracked or switched off, and its source can be changed per app.

## Settings

- Two themes (**System** light/dark and **Takımyıldız**), 12 languages, app version and a **Check for updates automatically** switch (on by default) for Toolbox's own signed updates.

## Permissions

- `INTERNET`: site lookups, downloads and Toolbox's own update check.
- `REQUEST_INSTALL_PACKAGES`: install downloaded updates (Android asks once to allow installs from Toolbox).
- A package-visibility query for launcher apps is used to list installed apps; no broad `QUERY_ALL_PACKAGES` permission.

## First use

1. Download and install `Toolbox.apk` from [GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/toolbox-latest).
2. Open **Toolbox**, choose **App updater** and tap **Check and update**.

## Development

```bash
./gradlew :apps:toolbox:testDebugUnitTest
./gradlew :apps:toolbox:assembleRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for third-party attributions.
