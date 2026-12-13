package io.github.makolay322.dosyalar;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** One persisted document tree per source. Document IDs are opaque and never derived from a path. */
final class SafSource implements FileSource {
    private static final Map<Uri, SafSource> TREES = new HashMap<>();
    private static final String[] COLUMNS = { Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED };
    private final ContentResolver resolver;
    private final Uri tree;
    private final Map<String, Uri> documents = new ConcurrentHashMap<>();

    static synchronized SafSource get(Context context, Uri tree) {
        return TREES.computeIfAbsent(tree, key -> new SafSource(context.getApplicationContext().getContentResolver(), key));
    }

    SafSource(ContentResolver resolver, Uri tree) {
        this.resolver = resolver;
        this.tree = tree;
        documents.put("/", DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)));
    }

    Uri tree() { return tree; }

    boolean writable() {
        for (android.content.UriPermission grant : resolver.getPersistedUriPermissions())
            if (tree.equals(grant.getUri())) return grant.isWritePermission();
        return false;
    }

    void forget(boolean write) {
        try {
            resolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION
                | (write ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0));
        } catch (SecurityException ignored) { /* already revoked */ }
        synchronized (SafSource.class) { TREES.remove(tree); }
        if (Files.clipSrc == this) {
            Files.clip.clear();
            Files.clipSrc = LocalSource.INSTANCE;
        }
    }

    // Only for already listed items, including the URI passed to the player.
    Uri uri(String path) { return documents.get(path); }

    private Uri require(String path) throws IOException {
        if (!documents.containsKey(path)) stat(path);
        Uri result = uri(path);
        if (result == null) throw new IOException(Label.ITEM_NOT_FOUND.text());
        return result;
    }

    @Override public List<FileItem> list(String dir) throws IOException { return list(dir, null, () -> false); }

    @Override public List<FileItem> list(String dir, java.util.function.Consumer<List<FileItem>> first,
            java.util.function.BooleanSupplier stop) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(require(dir)));
        List<FileItem> items = new ArrayList<>();
        Map<String, Uri> found = new HashMap<>();
        try (Cursor rows = resolver.query(children, COLUMNS, null, null, null)) {
            if (rows == null) throw new IOException(Label.CANNOT_READ_FOLDER.text());
            while (rows.moveToNext()) {
                if (stop.getAsBoolean()) throw new Ops.Cancelled();
                if (first != null && items.size() == 96) {
                    documents.putAll(found);
                    first.accept(new ArrayList<>(items));
                }
                String name = rows.getString(1);
                if (Ops.badName(name) != null) throw new IOException(Label.INVALID_FILE_NAME.text());
                String path = FileSource.child(dir, name);
                Uri u = DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0));
                if (found.put(path, u) != null) throw new IOException(Label.MULTIPLE_DOCUMENTS_WITH_SAME_NAME.text());
                boolean folder = Document.MIME_TYPE_DIR.equals(rows.getString(2));
                items.add(new FileItem(path, folder, folder ? 0 : rows.isNull(3) ? -1 : rows.getLong(3), rows.getLong(4)));
            }
        } catch (RuntimeException e) { throw new IOException(Label.RENEW_FOLDER_PERMISSION.text(), e); }
        documents.putAll(found);
        return items;
    }

    @Override public FileItem stat(String path) throws IOException {
        if (path.equals("/")) return new FileItem("/", true, 0, 0);
        for (FileItem item : list(FileSource.parent(path))) if (item.path.equals(path)) return item;
        documents.remove(path);
        return null;
    }

    @Override public boolean sameItem(String path, FileSource other, String otherPath) throws IOException {
        if (!(other instanceof SafSource)) return false;
        SafSource dest = (SafSource) other;
        return tree.getAuthority().equals(dest.tree.getAuthority())
            && DocumentsContract.getDocumentId(require(path)).equals(DocumentsContract.getDocumentId(dest.require(otherPath)));
    }

    @Override public InputStream openRead(String path) throws IOException {
        try {
            InputStream in = resolver.openInputStream(require(path));
            if (in == null) throw new IOException(Label.CANNOT_READ_DOCUMENT.text());
            return in;
        } catch (RuntimeException e) { throw new IOException(Label.NO_READ_PERMISSION.text(), e); }
    }

    private void verify(String path, Uri result) throws IOException {
        if (result == null || stat(path) == null || !result.equals(uri(path)))
            throw new IOException(Label.PROVIDER_COULD_NOT_CONFIRM_REQUESTED_NAME.text());
    }

    private Uri create(String path, String mime) throws IOException {
        if (Ops.badName(FileSource.name(path)) != null || stat(path) != null) throw new IOException(Label.DOCUMENT_NAME_UNAVAILABLE.text());
        try {
            Uri created = DocumentsContract.createDocument(resolver, require(FileSource.parent(path)), mime, FileSource.name(path));
            verify(path, created);
            return created;
        } catch (RuntimeException e) { throw new IOException(Label.CANNOT_CREATE_DOCUMENT.text(), e); }
    }

    @Override public OutputStream openWrite(String path) throws IOException {
        try {
            Uri target = create(path, Files.mime(path));
            OutputStream out = resolver.openOutputStream(target, "wt");
            if (out == null) throw new IOException(Label.CANNOT_WRITE_DOCUMENT.text());
            return out;
        } catch (RuntimeException e) { throw new IOException(Label.NO_WRITE_PERMISSION.text(), e); }
    }

    @Override public void mkdir(String path) throws IOException { create(path, Document.MIME_TYPE_DIR); }

    @Override public void delete(String path) throws IOException {
        FileItem item = stat(path);
        if (path.equals("/") || item == null || (item.dir && !list(path).isEmpty())) throw new IOException(Label.DELETE_ERROR.text());
        try {
            if (!DocumentsContract.deleteDocument(resolver, require(path))) throw new IOException(Label.DELETE_ERROR.text());
            documents.remove(path);
        } catch (RuntimeException e) { throw new IOException(Label.NO_DELETE_PERMISSION.text(), e); }
    }

    @Override public void rename(String from, String to) throws IOException {
        // Cross-directory moves fall back to Ops' verified copy before removing the source.
        if (from.equals("/") || !FileSource.parent(from).equals(FileSource.parent(to)) ||
                Ops.badName(FileSource.name(to)) != null || stat(to) != null) throw new IOException(Label.CANNOT_RENAME.text());
        try {
            Uri result = DocumentsContract.renameDocument(resolver, require(from), FileSource.name(to));
            documents.keySet().removeIf(path -> FileSource.within(path, from));
            verify(to, result);
        } catch (RuntimeException e) { throw new IOException(Label.RENAMING_UNSUPPORTED.text(), e); }
    }
}
