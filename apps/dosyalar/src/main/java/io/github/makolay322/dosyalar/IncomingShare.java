package io.github.makolay322.dosyalar;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Only read the sender's provider after the recipient has picked a destination. */
final class IncomingShare {
    private IncomingShare() {}

    static void receive(Ctx c, Intent intent) {
        if (intent == null || !(Intent.ACTION_SEND.equals(intent.getAction()) ||
                Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction()))) return;
        List<Ops.Incoming> items;
        try { items = parse(c.a.getApplicationContext().getContentResolver(), intent); }
        catch (RuntimeException invalid) { items = java.util.Collections.emptyList(); }
        if (items.isEmpty()) {
            Files.toast(c, Label.CANNOT_READ_SHARE_SHARE_THE_FILE.text());
            return;
        }
        List<Ops.Incoming> batch = items;
        c.nav.push(new FolderPicker(Label.SAVE_TO_DOSYALAR.text(), Label.SAVE.text(), LocalSource.INSTANCE, null,
            (dst, path) -> Jobs.run(c, JobStore.Task.incoming(batch, dst, path), () -> {}))
            .incoming().summary(batch.size() + Label.ITEMS.text()));
    }

    @SuppressWarnings("deprecation") // Validate every parcelable, including mixed lists on Android 8–12.
    static List<Ops.Incoming> parse(ContentResolver resolver, Intent intent) {
        LinkedHashSet<Uri> uris = new LinkedHashSet<>();
        if (Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            List<?> items = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (items != null) for (Object item : items) uris.add((Uri) item);
        } else {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) uris.add(stream);
        }
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        ClipData clip = intent.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
            ClipData.Item item = clip.getItemAt(i);
            if (item.getUri() != null) uris.add(item.getUri());
            if (text == null) text = item.getText();
        }
        List<Ops.Incoming> out = new ArrayList<>();
        for (Uri uri : uris) {
            if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null ||
                    ShareProvider.AUTHORITY.equals(uri.getAuthority()) || uri.getAuthority().contains("@"))
                throw new IllegalArgumentException();
            out.add(new Stream(resolver, uri, out.size() + 1));
        }
        // Many apps also send the image caption or a link as EXTRA_TEXT.
        if (out.isEmpty() && text != null && text.length() > 0) {
            byte[] data = text.toString().getBytes(StandardCharsets.UTF_8);
            String subject = Ops.cleanName(intent.getStringExtra(Intent.EXTRA_SUBJECT));
            String textName = subject == null ? Label.SHARED_TEXT_TXT.text()
                : subject.toLowerCase(java.util.Locale.ROOT).endsWith(".txt") ? subject : Ops.cleanName(subject + ".txt");
            if (textName == null) textName = Label.SHARED_TEXT_TXT.text();
            String fileName = textName;
            out.add(new Ops.Incoming() {
                public String name() { return fileName; }
                public long size() { return data.length; }
                public InputStream open() { return new ByteArrayInputStream(data); }
            });
        }
        return out;
    }

    private static final class Stream implements Ops.Incoming {
        private final ContentResolver resolver;
        private final Uri uri;
        private final int index;
        private String name;
        private long bytes = -1;

        Stream(ContentResolver resolver, Uri uri, int index) {
            this.resolver = resolver;
            this.uri = uri;
            this.index = index;
        }

        private void metadata() {
            if (name != null) return;
            String[] columns = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            try (Cursor row = resolver.query(uri, columns, null, null, null)) {
                if (row != null && row.moveToFirst()) {
                    int n = row.getColumnIndex(columns[0]), s = row.getColumnIndex(columns[1]);
                    if (n >= 0) name = Ops.cleanName(row.getString(n));
                    if (s >= 0 && !row.isNull(s)) bytes = row.getLong(s);
                }
            } catch (RuntimeException ignored) { /* metadata is optional */ }
            if (name == null) {
                String ext = null;
                try { ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri)); }
                catch (RuntimeException ignored) { }
                name = Label.SHARED_FILE.text() + index + (ext == null ? "" : "." + ext);
            }
        }

        public String name() { metadata(); return name; }
        public long size() { metadata(); return bytes; }
        public InputStream open() throws IOException {
            try {
                InputStream stream = resolver.openInputStream(uri);
                if (stream != null) return stream;
            } catch (RuntimeException | IOException ignored) { }
            throw new IOException(Label.READ_ACCESS_DENIED_SHARE_THE_FILE.text());
        }
    }
}
