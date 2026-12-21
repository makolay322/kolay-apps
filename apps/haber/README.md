# Kolay News

Kolay News (Haber) is an Android 8+ client for FreshRSS using the Google Reader API. Its package is `io.github.makolay322.haber`. Signed updates use the existing `haber-latest` channel through `:core:update`.

## Connect

Enter the panel address and administrator password while on a trusted LAN or Tailscale network. The panel must support the Haber enrollment request at `POST /api/portal/kur` and the proof endpoint at `POST /api/portal/kanit`, which is used before FreshRSS credentials are sent over plain HTTP. Only the administrator can enroll. No server addresses are bundled.

The panel password is used once. Android Keystore protects the FreshRSS configuration with AES-256-GCM. Backup and device transfer are disabled for the database and preferences. Updating from the standalone reader removes its old cache, credentials and scheduled work.

The client tries LAN, Tailscale and public HTTPS in order. Private HTTP requires a nonce-based HMAC from the panel on the same IP. The initial proof uses the panel password derivation parameters. Later proofs use the enrollment key. HTTP traffic remains unencrypted. Use a trusted network. Proxies and redirects are disabled.

## Read and organize

- Browse unread, all or starred articles by feed or folder. Read articles offline and queue changes to read status and stars. Refresh or reconnect to send pending changes.
- Add, rename, move and remove feeds. Manage categories and choose a local order. Deleting a category moves its feeds to the default category. FreshRSS protects its default category.
- Choose list, card or magazine layouts, type, spacing, images, accent and theme. The reader shows the text supplied by FreshRSS or a shortened excerpt. Open the original article in the browser.
- Mute or highlight phrases. Feed overrides include layout, text length, highlighting and notification exclusions. Muting takes priority.
- Background refresh defaults to three hours. Notifications are opt-in. Disconnecting removes the local account and cached articles, including unsent changes.

Internet and network state permissions support synchronization, optional HTTPS images from publishers and signed update checks. Android requests notification and install permissions when applicable.
