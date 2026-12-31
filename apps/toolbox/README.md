# Kolay Toolbox

A small set of phone tools, including an updater for apps installed outside Google Play.

- Finds updates for installed apps
- Checks APKMirror, APKPure and LiteAPKs
- Installs through Android's system confirmation

**[Download the latest APK](https://github.com/makolay322/kolay-apps/releases/download/toolbox-latest/Toolbox.apk)** (Android 8.0+)

Part of [Kolay](https://github.com/makolay322)

## Photo compression

Choose photos with the system picker and select JPEG quality (90 by default).
Copies go to Pictures/Kolay. Originals stay untouched. Available EXIF metadata,
including location when available, is retained. Android 8–9 require storage
write permission to save copies.

## YouTube summary

Enter a Gemini API key in Toolbox settings, then paste a YouTube link or
share it to **YouTube summary**. Toolbox requests captions from YouTube and
sends the transcript text to Google Gemini for a summary in the app language.
Videos without accessible captions cannot be summarized. The API key is
encrypted with Android Keystore and excluded from backup and device transfer.
