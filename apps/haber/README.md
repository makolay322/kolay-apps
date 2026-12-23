# Kolay News

Haber is a standalone Turkish RSS and Atom reader for Android 8+. It needs no account. The app fetches [15 feeds](src/main/java/io/github/makolay322/haber/Sources.kt) directly over HTTPS when it enters the foreground. Choose sources by topic in Settings.

Swipe up or down to move between stories. Double-tap a story to open the original article. Choose a browser in Settings. Firefox is preselected when installed.

A story counts as read after it stays in view for 700 ms. Filled dots show read stories, outlined dots show unread ones and the larger dot marks the current story. The counts cover the current feed list.

The last successful response from each source and reading history stay on the device. Cached headlines and summaries work offline. Images are loaded from publishers when available. Opening an article sends its URL to the selected browser.

Signed updates for `io.github.makolay322.haber` use the `haber-latest` channel through `:core:update`.
