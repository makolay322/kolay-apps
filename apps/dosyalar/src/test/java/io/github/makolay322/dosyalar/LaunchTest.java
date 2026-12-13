package io.github.makolay322.dosyalar;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Arrays;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import org.robolectric.shadows.ShadowEnvironment;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "tr-rTR-w360dp-h780dp-xhdpi")
public class LaunchTest {
    private static View find(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View result = find(group.getChildAt(i), text);
                if (result != null) return result;
            }
        }
        return null;
    }

    // Robolectric has no mounted primary volume. Model a user who leaves access disabled.
    @Implements(android.os.Environment.class)
    public static class DeniedStorage extends ShadowEnvironment {
        @Implementation public static boolean isExternalStorageManager() { return false; }
    }

    @Config(shadows = DeniedStorage.class)
    @Test public void explainsAccessBeforePromptAndAllowsTreeAfterDenial() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            View root = activity.getWindow().getDecorView();
            assertNull(shadowOf(activity).getNextStartedActivity());
            assertNotNull(find(root, "Dosyalarına erişim"));
            find(root, "Tüm dosyalara erişim ver").performClick();
            assertEquals(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                shadowOf(activity).getNextStartedActivity().getAction());
            controller.pause().resume();
            find(root, "Klasör seç").performClick();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(activity).getNextStartedActivity().getAction());
        }
    }

    @Config(qualifiers = "de-rDE", shadows = DeniedStorage.class)
    @Test public void germanResourcesAndBrowserAgree() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            View root = activity.getWindow().getDecorView();
            assertNotNull(find(root, "Zugriff auf deine Dateien"));
            assertNotNull(find(root, "Nur Ordner auswählen"));
            assertNull(find(root, "Yalnızca klasör seç"));
        }
    }

    @Test public void mediaTypesOpenInsideBrowser() {
        var mime = shadowOf(android.webkit.MimeTypeMap.getSingleton());
        mime.addExtensionMimeTypeMapping("mp4", "video/mp4");
        mime.addExtensionMimeTypeMapping("mp3", "audio/mpeg");
        mime.addExtensionMimeTypeMapping("jpg", "image/jpeg");
        mime.addExtensionMimeTypeMapping("svg", "image/svg+xml");
        assertTrue(PlayerScreen.canPlay("sample.mp4"));
        assertTrue(PlayerScreen.canPlay("sample.mp3"));
        assertTrue(ImageScreen.canShow("sample.jpg"));
        assertFalse(ImageScreen.canShow("sample.svg"));
    }

    @Test public void remoteMediaUsesOpaqueReadOnlyLinksWithoutCredentials() throws Exception {
        String secret = java.util.UUID.randomUUID().toString();
        var saved = new SmbSource.Server("id", "Media", "media.invalid", 445, "user", secret, "", false, null);
        try (SmbSource smb = new SmbSource(saved, address -> false)) {
            FileItem movie = new FileItem("/share/album/sample.mp4", false, 4096L, 0);
            android.net.Uri uri = Files.uri(smb, movie);
            assertEquals("content", uri.getScheme());
            assertEquals(ShareProvider.AUTHORITY, uri.getAuthority());
            assertEquals(movie.name, uri.getLastPathSegment());
            assertFalse(uri.toString().contains(secret));
            assertFalse(uri.toString().contains(saved.host));
            assertFalse(uri.toString().contains("album"));
            assertNotEquals(uri, Files.uri(smb, movie));
            var provider = new ShareProvider();
            assertThrows(java.io.FileNotFoundException.class, () -> provider.openFile(uri, "w"));
            try (var row = provider.query(uri, null, null, null, null)) {
                assertTrue(row.moveToFirst());
                assertEquals(movie.name, row.getString(0));
                assertEquals(movie.size, row.getLong(1));
            }
        }
    }

    @Test @Config(shadows = DeniedStorage.class)
    public void shareOpensDestinationPickerWithoutRequestingAllFiles() {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "örnek");
        try (var controller = Robolectric.buildActivity(MainActivity.class, send).setup()) {
            MainActivity activity = controller.get();
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
            View root = activity.getWindow().getDecorView();
            assertNotNull(find(root, "Dosyalar’a kaydet"));
            assertNotNull(find(root, "Klasör seç"));
            assertNotNull(find(root, "Kaydet"));
            assertNull(shadowOf(activity).getNextStartedActivity());
        }
    }

    @Test public void shortcutStopsAtEntryRootAfterReturningFromChild() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            var a = controller.get();
            Ctx c = new Ctx(a, new Palette(ViewColors.dark(a)));
            Nav nav = new Nav(c, new android.widget.FrameLayout(a));
            BrowserScreen browser = new BrowserScreen(new ForwardingSource(), "/device/Download", "Depolama");
            nav.push(browser);
            assertFalse(browser.onBack());
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(browser, "navigate",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(String.class, "/device/Download/sub"));
            assertTrue(browser.onBack());
            assertFalse(browser.onBack());
            nav.destroyAll();
        }
    }

    @Test public void packagesNeverLaunchAViewerEvenWithExplicitOpenWith() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            var a = controller.get();
            Ctx c = new Ctx(a, new Palette(ViewColors.dark(a)));
            FileItem apk = new FileItem("/sample.APK", false, 32, 0);
            Files.openWith(c, LocalSource.INSTANCE, apk);
            assertNull(shadowOf(a).getNextStartedActivity());
            var dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());
            assertNotNull(find(dialog.getWindow().getDecorView(), "Paylaş"));
            dialog.dismiss();
        }
    }

    @Test public void multipleOutgoingFilesCarryReadGrantsForEveryLink() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            var a = controller.get();
            Ctx c = new Ctx(a, null);
            Files.share(c, LocalSource.INSTANCE, Arrays.asList(new FileItem("/a.txt", false, 1, 0),
                new FileItem("/b.jpg", false, 2, 0)));
            Intent chooser = shadowOf(a).getNextStartedActivity();
            Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
            assertEquals(Intent.ACTION_SEND_MULTIPLE, send.getAction());
            assertEquals(2, send.getClipData().getItemCount());
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.getFlags() &
                (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
            for (int i = 0; i < 2; i++)
                assertEquals(ShareProvider.AUTHORITY, send.getClipData().getItemAt(i).getUri().getAuthority());
        }
    }

    @Test public void textAndStreamSharesHandleClipDataAndRejectFilePaths() throws Exception {
        var resolver = org.robolectric.RuntimeEnvironment.getApplication().getContentResolver();
        String text = "İçerik";
        var batch = IncomingShare.parse(resolver, new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text));
        assertEquals(1, batch.size());
        assertTrue(batch.get(0).name().endsWith(".txt"));
        assertArrayEquals(text.getBytes(java.nio.charset.StandardCharsets.UTF_8), batch.get(0).open().readAllBytes());
        Uri first = Uri.parse("content://test.sender/image/1");
        Uri second = Uri.parse("content://test.sender/image/2");
        Intent multiple = new Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(Arrays.asList(first, second)));
        multiple.setClipData(ClipData.newRawUri("image", first));
        assertEquals(2, IncomingShare.parse(resolver, multiple).size());
        Intent clip = new Intent(Intent.ACTION_SEND);
        clip.setClipData(ClipData.newRawUri("image", first));
        assertEquals(1, IncomingShare.parse(resolver, clip).size());
        Intent invalid = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///sample"));
        assertThrows(IllegalArgumentException.class, () -> IncomingShare.parse(resolver, invalid));
        invalid.putExtra(Intent.EXTRA_STREAM, ShareProvider.uri("/private"));
        assertThrows(IllegalArgumentException.class, () -> IncomingShare.parse(resolver, invalid));
    }

    @Test public void recentTargetsAreBoundedAndRememberOnlyServerId() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            Ctx c = new Ctx(controller.get(), null);
            for (int i = 0; i < 8; i++) RecentFolders.remember(c, LocalSource.INSTANCE, "/folder" + i);
            RecentFolders.remember(c, LocalSource.INSTANCE, "/folder6");
            assertEquals(6, RecentFolders.read(c).size());
            assertEquals("/folder6", RecentFolders.read(c).get(0).path);
            assertEquals("/folder7", RecentFolders.read(c).get(1).path);
            var server = new SmbSource.Server("id", "test", "example.invalid", 445, "", null, "", true, null);
            try (var smb = new SmbSource(server, address -> false)) { RecentFolders.remember(c, smb, "/share"); }
            assertEquals("smb:id", RecentFolders.read(c).get(0).source);
            assertFalse(Files.prefs(c.a).getString("recentFolders", "").contains(server.host));
        }
    }

    @Test public void incomingProviderNameIsSanitizedAndBytesAreSavedOnlyAfterSelection() throws Exception {
        var resolver = org.robolectric.RuntimeEnvironment.getApplication().getContentResolver();
        Uri file = Uri.parse("content://test.sender/image/1");
        var provider = new android.content.ContentProvider() {
            int queries;
            @Override public boolean onCreate() { return true; }
            @Override public android.database.Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
                queries++;
                android.database.MatrixCursor cursor = new android.database.MatrixCursor(columns);
                cursor.addRow(new Object[]{"../Album.png", 3L});
                return cursor;
            }
            @Override public String getType(Uri uri) { return "image/png"; }
            @Override public Uri insert(Uri uri, android.content.ContentValues values) { throw new UnsupportedOperationException(); }
            @Override public int update(Uri uri, android.content.ContentValues v, String w, String[] a) { throw new UnsupportedOperationException(); }
            @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
        };
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("test.sender", provider);
        byte[] content = {7, 8, 9};
        shadowOf(resolver).registerInputStream(file, new java.io.ByteArrayInputStream(content));
        var batch = IncomingShare.parse(resolver, new Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, file));
        assertEquals(0, provider.queries);
        java.io.File target = org.robolectric.RuntimeEnvironment.getApplication().getCacheDir();
        Ops.Result result = Ops.importStreams(batch, LocalSource.INSTANCE, target.getPath(), (a, b) -> Ops.Conflict.REPLACE,
            new Ops.Progress() {
                public boolean cancelled() { return false; }
                public void update(String name, long done, long total) {}
            });
        assertTrue(result.errors.toString(), result.errors.isEmpty());
        assertEquals(1, result.done);
        assertEquals(1, provider.queries);
        assertArrayEquals(content, java.nio.file.Files.readAllBytes(target.toPath().resolve("Album.png")));
    }

    @Test public void shortcutBackStackHandlesNestedFoldersTrailingSlashAndBreadcrumbJump() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            var a = controller.get();
            Ctx c = new Ctx(a, new Palette(ViewColors.dark(a)));
            Nav nav = new Nav(c, new android.widget.FrameLayout(a));
            BrowserScreen browser = new BrowserScreen(new ForwardingSource(), "/device/Download/", "Depolama");
            nav.push(browser);
            assertFalse(browser.onBack());
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(browser, "navigate",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(String.class, "/device/Download/sub"));
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(browser, "navigate",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(String.class, "/device/Download/sub/deep"));
            assertTrue(browser.onBack());
            assertTrue(browser.onBack());
            assertFalse(browser.onBack());
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(browser, "navigate",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(String.class, "/device"));
            assertFalse(browser.onBack());
            nav.destroyAll();
        }
    }

    @Test public void sharedTextUsesSanitizedSubjectAsFilename() throws Exception {
        var resolver = org.robolectric.RuntimeEnvironment.getApplication().getContentResolver();
        Intent intent = new Intent(Intent.ACTION_SEND)
            .putExtra(Intent.EXTRA_SUBJECT, "../Notlar")
            .putExtra(Intent.EXTRA_TEXT, "Merhaba");
        var batch = IncomingShare.parse(resolver, intent);
        assertEquals(1, batch.size());
        assertEquals("Notlar.txt", batch.get(0).name());
        assertArrayEquals("Merhaba".getBytes(java.nio.charset.StandardCharsets.UTF_8), batch.get(0).open().readAllBytes());
    }

    @Test public void apkTapOpensSafeSheetAndCancellingDeleteLeavesSelectionEmpty() {
        try (var controller = Robolectric.buildActivity(android.app.Activity.class).setup()) {
            var a = controller.get();
            Ctx c = new Ctx(a, new Palette(ViewColors.dark(a)));
            Nav nav = new Nav(c, new android.widget.FrameLayout(a));
            BrowserScreen browser = new BrowserScreen(new ForwardingSource(), "/device/Download", "Depolama");
            nav.push(browser);
            FileItem apk = new FileItem("/device/Download/app.apk", false, 128, 0);
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(browser, "tap",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(FileItem.class, apk));
            assertNull(shadowOf(a).getNextStartedActivity());
            var infoDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(infoDialog.isShowing());
            View root = infoDialog.getWindow().getDecorView();
            assertNotNull(find(root, "Paylaş"));
            assertNotNull(find(root, "Özellikler"));
            View deleteRow = find(root, "Sil");
            assertNotNull(deleteRow);
            deleteRow.performClick();
            shadowOf(android.os.Looper.getMainLooper()).idle();
            var confirmDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(confirmDialog.isShowing());
            View cancel = find(confirmDialog.getWindow().getDecorView(), "Vazgeç");
            assertNotNull(cancel);
            cancel.performClick();
            java.util.Set<?> sel = org.robolectric.util.ReflectionHelpers.getField(browser, "sel");
            assertTrue(sel.isEmpty());
            nav.destroyAll();
        }
    }
}
