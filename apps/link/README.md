# Kolay Link

Link shares text, files and selected Android notifications with one paired computer over mutual TLS. Android 8 or later. GPL-3.0. The Mac side is the Link module of [Kolay Mac](https://github.com/makolay322/kolay-mac). The [test peer](../../tools/link/peer.py) implements the [wire protocol](../../docs/link/PROTOCOL.md).

1. Open Add device on the computer. Choose it in Link or enter its address and optional port. Compare the six digits on both screens before confirming on both.
2. Send text with the app, share sheet or Quick Settings tile. To receive, queue text on the computer and fetch it within 120 seconds. Optional overlay access lets Link check and clear the same clipboard item after 30 seconds.
3. Share one file with Link, or queue one on the computer and tap **Get file** within 120 seconds. There is no size limit. Downloads are saved in Downloads. Android 8–9 require storage access for receiving.
4. In Settings, enable notification forwarding, grant Android notification access and select apps. Only titles and text from selected apps are sent. They may contain sensitive information. Silent and ongoing notifications are skipped. Replies are unsupported. Android may restrict notification access for sideloaded apps or hide sensitive text.
5. Unpair to clear the saved computer and notification choices. If offline, remove the phone on the computer too.

The launcher label is **Link**. Settings includes System and Takımyıldız themes, language, version and automatic update checks. Signed updates use GitHub Releases. Sharing requires direct connectivity and uses no relay.

## Local verification

Run `agir ./gradlew :apps:link:testDebugUnitTest :apps:link:lintDebug :apps:link:assembleRelease` from the repository root. Without release signing variables the build uses the debug certificate.

With Python, pyOpenSSL and OpenSSL installed, use a private scratch directory and run `python3 tools/link/peer.py serve --dir D --pair ok`. Keep the default loopback binding and use an emulator with a route to it. The test server auto-confirms one pairing. Restart it to pair again. Use only synthetic content.

- Try `--pair reject` and `--pair badcode` before pairing. Use `probe` with a separate directory to test an unknown client.
- Use `send TEXT`, `sendbig 262145`, `raw ffffffff` or `raw 000000017b` before fetching text.
- Use `file PATH` before fetching a file. Try `badfile path`, `size`, `type`, `short`, `extra` or `id` (each with the `badfile` prefix). Check that no partial download remains. Use `reject` before sharing a file. Compare successful uploads in `D/Downloads` to the source.
- Post test notifications before and after enabling an app. The peer prints title and body lengths only.
