package io.github.makolay322.dosyalar;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.IOException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SafSourceTest {
    private static final String AUTHORITY = "test.documents";

    private static final class Tree extends ContentProvider {
        boolean revoked;
        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
            if (revoked) throw new SecurityException();
            MatrixCursor c = new MatrixCursor(columns);
            String parent = DocumentsContract.getDocumentId(uri);
            if ("root".equals(parent)) {
                c.addRow(new Object[]{"dir:7", "Albums", Document.MIME_TYPE_DIR, null, null});
            } else if ("dir:7".equals(parent)) {
                c.addRow(new Object[]{"id:25", "Song.mp3", "audio/mpeg", 1024L, 10L});
                c.addRow(new Object[]{"id:27", "Package.Apk", "application/octet-stream", 4096L, 12L});
            } else fail("Unexpected document ID");
            return c;
        }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    }

    @Test public void browsesByDocumentIdAndReportsLostGrant() throws Exception {
        Tree provider = new Tree();
        ShadowContentResolver.registerProviderInternal(AUTHORITY, provider);
        Uri tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root");
        SafSource source = new SafSource(RuntimeEnvironment.getApplication().getContentResolver(), tree);
        FileItem dir = source.list("/").get(0);
        assertTrue(dir.dir);
        assertEquals("/Albums", dir.path);
        FileItem song = source.list(dir.path).get(0);
        assertEquals(1024, song.size);
        assertEquals("id:25", DocumentsContract.getDocumentId(Files.uri(source, song)));
        assertNull(source.stat("/Albums/Missing.mp3"));
        var packages = ApkIndex.scan(source, java.util.Collections.emptyList(), false, new java.util.concurrent.atomic.AtomicBoolean());
        assertEquals(1, packages.size());
        assertEquals("/Albums/Package.Apk", packages.get(0).path);
        assertEquals("id:27", DocumentsContract.getDocumentId(Files.uri(source, packages.get(0))));
        assertThrows(IOException.class, () -> source.delete("/"));
        provider.revoked = true;
        assertThrows(IOException.class, () -> source.list(dir.path));
    }
}
