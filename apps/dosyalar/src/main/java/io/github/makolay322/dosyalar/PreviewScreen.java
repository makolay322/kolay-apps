package io.github.makolay322.dosyalar;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Random-access previews and installer handoff. Network copies stay in private cache. */
final class PreviewScreen extends Screen {
    private static final int SETTINGS = 4130;
    private final FileSource src;
    private final FileItem item;
    private final String type;
    private final boolean chooser;
    private volatile boolean closed;
    private boolean busy;
    private LinearLayout page;
    private TextView status;
    private File file;

    static boolean supports(String name) {
        return Arrays.asList("pdf","epub","zip","rar","docx","xlsx","odt","ods").contains(Files.ext(name));
    }

    PreviewScreen(FileSource src, FileItem item, boolean chooser) {
        this.src = src;
        this.item = item;
        this.type = Files.ext(item.name);
        this.chooser = chooser;
    }

    @Override public View create() {
        page = new LinearLayout(c.a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(new Header(c, item.name, Files.size(item.size), c.nav::pop,
            Ui.iconButton(c, Icon.Kind.LINK, Label.OPEN_WITH.text(), this::external)).view);
        status = Ui.text(c, Label.LOADING.text(), 15, c.p.muted, 500);
        status.setGravity(Gravity.CENTER);
        page.addView(status);
        return page;
    }

    @Override public void onShown() {
        run(this::prepare, ready -> {
            file = ready;
            if (chooser) external();
            else switch (type) {
                case "apk": install(); break;
                case "pdf": render(0); break;
                case "zip": case "rar": run(() -> new ArchivePreview(file, type.equals("rar")), this::archive); break;
                default: run(() -> Documents.read(file, type), this::document);
            }
        });
    }

    private <T> void run(Callable<T> work, Consumer<T> show) {
        if (busy) return;
        busy = true;
        status.setText(Label.LOADING.text());
        c.io.execute(() -> {
            try {
                T result = work.call();
                c.ui.post(() -> {
                    busy = false;
                    if (closed || c.nav.top() != this) return;
                    status.setText("");
                    show.accept(result);
                });
            } catch (Exception e) {
                c.ui.post(() -> {
                    busy = false;
                    if (!closed) status.setText(Label.CANNOT_READ_FILE_CHECK_PERMISSIONS_OR.text());
                });
            }
        });
    }

    private File directory() throws IOException {
        File root = new File(c.a.getCacheDir(), "preview");
        File[] old = root.listFiles();
        if (old != null) for (File dir : old) {
            if (System.currentTimeMillis() - dir.lastModified() < 86400000L) continue;
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
        File dir = new File(root, UUID.randomUUID().toString());
        if (!dir.mkdirs()) throw new IOException();
        return dir;
    }

    private File prepare() throws IOException {
        if (src == LocalSource.INSTANCE && (!type.equals("apk") || Files.cached(c, src, item)))
            return new File(item.path);
        long limit = type.equals("apk") ? 2L << 30 : 512L << 20;
        if (item.size > limit) throw new IOException();
        File dest = new File(directory(), item.name.equals(Ops.safeEntry(item.name)) ? item.name : "preview." + type);
        try (InputStream in = src.openRead(item.path); OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[128 * 1024];
            long done = 0, last = 0;
            for (int n; (n = in.read(buf)) != -1;) {
                done += n;
                if (closed || done > limit) throw new IOException();
                out.write(buf, 0, n);
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - last > 150) {
                    String progress = item.size > 0 ? (done * 100 / item.size) + "%" : Files.size(done);
                    c.ui.post(() -> status.setText(progress));
                    last = now;
                }
            }
            if (item.size > 0 && done != item.size) throw new EOFException();
            return dest;
        } catch (IOException | RuntimeException e) {
            dest.delete();
            throw e;
        }
    }

    private void external() {
        if (type.equals("apk") && file != null) {
            Files.openExternal(c, LocalSource.INSTANCE, new FileItem(file.getPath(), false, file.length(), 0));
            c.nav.pop();
        } else if (!type.equals("apk") || !busy) Files.openExternal(c, src, item);
    }

    private void install() {
        try {
            if (!c.a.getPackageManager().canRequestPackageInstalls()) {
                status.setText(Label.INSTALL_PERMISSION.text());
                c.a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + c.a.getPackageName())), SETTINGS);
                return;
            }
            Uri uri = androidx.core.content.FileProvider.getUriForFile(c.a, c.a.getPackageName() + ".preview", file);
            c.a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, Files.mime(item.name))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            c.nav.pop();
        } catch (RuntimeException e) { status.setText(Label.NO_APP_CAN_OPEN_THIS_FILE.text()); }
    }

    @Override public void onActivityResult(int request, int result, Intent data) {
        if (request != SETTINGS) return;
        if (c.a.getPackageManager().canRequestPackageInstalls()) install();
        else c.nav.pop();
    }

    private void document(String content) {
        ScrollView scroll = new ScrollView(c.a);
        TextView text = Ui.text(c, content, 16, c.p.ink, 400);
        text.setPadding(c.dp(16), 0, c.dp(16), c.dp(24));
        text.setTextIsSelectable(true);
        scroll.addView(text);
        page.addView(scroll);
    }

    private void render(int index) {
        run(() -> {
            try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer pdf = new PdfRenderer(fd);
                 PdfRenderer.Page p = pdf.openPage(index)) {
                float scale = 2048f / Math.max(p.getWidth(), p.getHeight());
                Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(p.getWidth() * scale)),
                    Math.max(1, Math.round(p.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                int count = pdf.getPageCount();
                return (Runnable) () -> showPage(bitmap, index, count);
            }
        }, Runnable::run);
    }

    private void showPage(Bitmap bitmap, int index, int count) {
        page.removeViews(2, page.getChildCount() - 2);
        ImageView image = new ImageView(c.a);
        image.setImageBitmap(bitmap);
        page.addView(image, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(c.a);
        bar.setGravity(Gravity.CENTER);
        if (index > 0) bar.addView(Ui.iconButton(c, Icon.Kind.BACK, Label.PREVIOUS.text(), () -> render(index - 1)));
        bar.addView(Ui.text(c, (index + 1) + " / " + count, 16, c.p.ink, 500));
        if (index + 1 < count) bar.addView(Ui.iconButton(c, Icon.Kind.CHEVRON, Label.NEXT.text(), () -> render(index + 1)));
        page.addView(bar);
    }

    private void archive(ArchivePreview archive) {
        ListView list = new ListView(c.a);
        list.setAdapter(new ArrayAdapter<String>(c.a, 0, archive.names) {
            @Override public View getView(int i, View old, ViewGroup parent) {
                TextView row = old == null ? Ui.text(c, "", 15, c.p.ink, 500) : (TextView) old;
                row.setPadding(c.dp(16), c.dp(15), c.dp(16), c.dp(15));
                row.setText(getItem(i));
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, index, id) -> {
            if (busy) return;
            Sheet sheet = new Sheet(c, archive.names.get(index));
            sheet.row(Label.OPEN.text(), Icon.Kind.DOC, false, () -> unpack(archive, index, false));
            sheet.row(Label.OPEN_WITH.text(), Icon.Kind.LINK, false, () -> unpack(archive, index, true));
            sheet.row(Label.EXTRACT_TO_ANOTHER_FOLDER.text(), Icon.Kind.DOWNLOAD, false, () ->
                c.nav.push(new FolderPicker(Label.EXTRACT_TO.text(), Label.EXTRACT_HERE.text(), src,
                    FileSource.parent(item.path), (dst, dir) -> run(() -> archive.extract(index, directory()), f ->
                        Jobs.run(c, new JobStore.Task(JobStore.Kind.COPY, LocalSource.INSTANCE,
                            Collections.singletonList(f.getPath()), dst, dir), () -> {})))));
            sheet.show();
        });
        page.addView(list);
    }

    private void unpack(ArchivePreview archive, int index, boolean external) {
        run(() -> archive.extract(index, directory()), f -> {
            FileItem entry = new FileItem(f.getPath(), false, f.length(), 0);
            if (external) Files.openExternal(c, LocalSource.INSTANCE, entry);
            else Files.open(c, LocalSource.INSTANCE, entry);
        });
    }

    @Override public void onDestroy() { closed = true; }
}
