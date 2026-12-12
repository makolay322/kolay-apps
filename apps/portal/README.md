<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Portal" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/makolay322/Kolay-Portal?label=latest%20release&color=D97757"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Zero dependencies" src="https://img.shields.io/badge/dependencies-none-B6A4FF">
  <img alt="ECDSA signed updates" src="https://img.shields.io/badge/updates-ECDSA%20signed-4C6FD9">
</p>

<p align="center">
  <a href="#-architecture-and-features">Features</a> ·
  <a href="#-installation">Install</a> ·
  <a href="#%EF%B8%8F-how-it-works">How it works</a> ·
  <a href="#-security">Security</a> ·
  <a href="#-build-and-test">Build</a>
</p>

> **Portal** is a slim, fullscreen Android WebWrapper that opens your entire home server web interface (**"Ev"** (Home), **"Beyin"** (Brain), **"Medya"** (Media), **"Sistem"** (System)) in a single shell, receives instant push notifications via a background `NtfyService`, and switches to a fallback remote portal when away from home.
> Addresses and credentials are **not embedded in the app**; they are stored on-device in **Android Keystore (AES-256-GCM)**. Updates are delivered only by the separate **Kolay Hub** app from **ECDSA P-256 signed** GitHub Releases; the app has no built-in updater.

<p align="center"><a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><b>⬇ Download Portal.apk</b></a></p>

## ✨ Architecture and Features

| Component | Function |
|---|---|
| **0-Bar WebWrapper** | No duplicate native tab bars; `/ev` loads directly on launch and the Panel's single 5-item navigation bar (**"Ev"** (Home), **"Beyin"** (Brain), **"Medya"** (Media), **"Sistem"** (System)) is shown fullscreen. |
| **Settings Bridge** | The Settings icon in the Panel top bar (`PortalDl.openSettings()`) opens the native settings overlay and quick-switch chips for **Ev / Beyin / Aile Portalı / Desk**; in remote mode, a small settings button appears at the bottom right. |
| **Background Notifications (`NtfyService`)** | Persistent ntfy JSON stream subscription (`ForegroundService`) with deduplication history (`SQLite`); two topics: `acil` (urgent, high-priority channel) and `bilgi` (informational, normal channel); installs that still hold the retired `sunucu`/`haber`/`medya`/`ev` topics are migrated automatically on launch. Tapping a notification opens the Panel `/bildirimler` page directly. |
| **Auto Selection and Remote Fallback** | Tests LAN/Tailscale candidates in parallel on launch to pick the fastest Panel; if unreachable, falls back to the configured **Aile Portalı / Desk** address. |
| **WebView Helpers** | File picker, `blob:`/`DownloadManager` downloads, fullscreen video support, and 3 themes (`tema` cookie). |

### Three Themes
In Settings, you can choose between **Takımyıldız** (Constellation), **Sıcak gece** (Warm Night), and **Kağıt atlas** (Paper Atlas); the selected theme is also forwarded to configured WebView addresses via the `tema` cookie.

## 📲 Installation

1. Download and install **`Portal.apk`** from [Releases](https://github.com/makolay322/Kolay-Portal/releases/latest). The app works with your self-hosted panel (`/ev`, `/bildirimler`) and/or `ntfy` server.
2. On first launch a single **"Portal'a bağlan"** screen opens: enter your **server address** (e.g. `192.168.1.10`) and your **password**, then tap **"Bağlan"** (see *Easy setup* below). Alternatively use a setup code / QR, or fill everything by hand in **Settings**:
   - Multiple candidate addresses (e.g., local IP, Tailscale IP, HTTPS) can be comma-separated; the app automatically selects the fastest reachable one at launch and on network changes, and switches to the other one when a page load times out.
3. Updates come only through **Kolay Hub** (it verifies SHA-256, ECDSA signature, package, versionCode and signing certificate). Version names are `YYYY.MM.NN` (NN = release number within the month, resets monthly).

> [!TIP]
> All addresses, usernames, passwords, and tokens are stored encrypted solely on your phone using Android Keystore AES-256-GCM. This repository contains **no server addresses, IPs, or secrets**.

## 🚪 Easy setup (Kolay kurulum)

- The app sends the password once to `POST <address>/api/portal/kur` (header `X-Kolay-Portal: 1`, body `{"v":1,"password":"…","device":"…"}`) on the companion panel. The **server decides the role** from the password and returns only what that role may have:
  - *owner/admin*: LAN + Tailscale panel addresses, remote Portal URLs, ntfy addresses and topics, a **per-device, expiring, labelled ntfy token** (read-only, only the Portal topics) and a panel session cookie;
  - *guest* (`ev` role): only the Tailscale panel address and a session cookie — the panel then shows nothing but the home-control screen. No ntfy or admin data is ever returned.
- The password is **never stored** on the phone; the token is kept in Keystore-encrypted storage and renewed in the background (`POST /api/portal/yenile`, `Authorization: Bearer <token>`) when less than 7 days are left. Settings → **"Bağlantıyı sıfırla / adresi değiştir"** wipes addresses, token and session (and revokes the token) and returns to the first screen.
- The password and the token are only sent over HTTPS or to private-network hosts (RFC 1918, Tailscale `100.64.0.0/10`, IPv6 ULA, loopback); Android's `network_security_config` cannot express IP ranges, so this rule is enforced in code (`Kolay.safeUrl`).
- Server side (not in this repo): the endpoint answers only LAN/Tailscale clients, rate-limits every attempt (progressive lock per IP plus a global ceiling), compares in constant time and never logs passwords or tokens.
- A setup code that carries **only** `panel_urls` (no secrets) opens this screen with the address pre-filled, so a QR code can carry the address and the user types just the password.

## 🔑 Setup code (Kurulum kodu)

Instead of typing every address and the ntfy credentials by hand, the app accepts a one-step **setup code**:

- **Format:** `kolayportal1:` + base64url (no padding) of a JSON object, e.g.
  `{"v":1,"panel_urls":"http://panel.example.invalid","portal_url":"https://portal.example.invalid","ntfy_urls":"https://ntfy.example.invalid","ntfy_topics":"acil,bilgi","ntfy_user":"reader","ntfy_pass":"…"}`.
  Supported keys: `panel_urls`, `beyin_urls`, `portal_url`, `desk_url`, `ntfy_urls`, `ntfy_topics`, `ntfy_user`, `ntfy_pass` (lists may be comma-separated strings or JSON arrays). Unknown keys (including the retired `news_urls` / `news_token`) are ignored; `v` must be `1`. Keys missing from the code leave the saved value unchanged.
- **Ways to enter it:** Settings → **"Kurulum kodu gir"** (paste, or "Panodan yapıştır"); share the text to Portal via Android's *Share* menu; or open the deep link `kolayportal://kur#<code>` — e.g. by scanning a QR code with the phone camera.
- The code is validated (prefix, version, URL syntax) and a summary is shown first (secrets are never displayed); nothing is stored until you tap **"Kaydet"**. Values are saved to the same Keystore-encrypted storage and the app reconnects.
- The panel login password is **not** part of the code: sign in once inside the WebView (the session cookie is kept).
- Generate the code on your own server; treat it like a password (it contains the ntfy credentials).

## ⚙️ How it works

```
 push to main (code) ──► GitHub Actions (release.yml) ──► Release vX: Portal.apk + manifest.json
                 tests · build · sign ·                       │  (SHA-256 + ECDSA P-256)
                 ECDSA manifest signature                     ▼
 Phone: Kolay Hub ──► reads manifest.json ──► downloads & verifies ──► installs Portal.apk
```

## 🔒 Security

- **Zero embedded configuration:** Server URLs, ntfy topics, cookie domains, and internal WebView host allowlists are derived dynamically from the addresses entered in Settings.
- **Hardware-backed storage:** Sensitive fields are encrypted with `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit); `allowBackup="false"` is enabled.
- **Verified updates:** Portal does not update itself; Kolay Hub downloads releases over HTTPS and installs nothing without verifying SHA-256, ECDSA P-256 signature, package name, versionCode, and APK signing certificate.
- **Permissions and local network HTTP:** The app uses `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED` (and `WRITE_EXTERNAL_STORAGE` on Android 9 and below); `usesCleartextTraffic="true"` is enabled solely to reach local LAN/Tailscale HTTP addresses; passwords and tokens are never sent over plain HTTP to a public host.

## 🛠 Build and test

To run pure-Java unit tests (no Android SDK required):

```bash
./tests/run.sh
```

To build the APK, `ANDROID_HOME` (Android SDK `platforms/android-34` and `build-tools/34.0.0`) and JDK 17 are required:

```bash
./build.sh
```

For signed output, `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE`, and `KEY_ALIAS` can be set.

## 📄 License

[MIT](LICENSE)

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Portal" width="84"><br><sub>Portal · MIT License · <a href="LICENSE">LICENSE</a></sub></p>
