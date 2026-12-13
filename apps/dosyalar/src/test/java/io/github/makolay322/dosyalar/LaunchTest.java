package io.github.makolay322.dosyalar;

import android.content.Intent;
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
}
