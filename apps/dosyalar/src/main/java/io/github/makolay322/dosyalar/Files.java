package io.github.makolay322.dosyalar;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Android side of the file manager: permission, volumes, types, preferences, the shared clipboard, open/share. */
final class Files {
    private Files() {}

    static final int REQ_STORAGE = 4101;

    // ------------------------------------------------------------ permission

    static boolean hasAccess(Context c) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Android 11+: the system page "Tüm dosyalara erişim" for this app; Android 10: the classic storage prompt. */
    static void requestAccess(Ctx c) {
        prefs(c.a).edit().putBoolean("requested", true).apply();
        if (Build.VERSION.SDK_INT < 30) {
            c.a.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        try {
            c.a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + c.a.getPackageName())));
        } catch (ActivityNotFoundException e) {
            try { c.a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
            catch (ActivityNotFoundException e2) { toast(c, Label.CANNOT_OPEN_SETTINGS.text()); }
        }
    }

    // ------------------------------------------------------------ volumes

    static final class Volume {
        final String label, path;
        final long total, free;
        Volume(String label, String path, long total, long free) { this.label = label; this.path = path; this.total = total; this.free = free; }
    }

    static List<Volume> volumes(Context c) {
        List<Volume> out = new ArrayList<>();
        StorageManager sm = c.getSystemService(StorageManager.class);
        List<StorageVolume> vols = sm == null ? new ArrayList<>() : sm.getStorageVolumes();
        File[] appDirs = c.getExternalFilesDirs(null);   // one per mounted volume (Android 10 has no StorageVolume.getDirectory)
        for (StorageVolume v : vols) {
            if (!Environment.MEDIA_MOUNTED.equals(v.getState()) && !Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState())) continue;
            String path = null;
            if (Build.VERSION.SDK_INT >= 30) { File d = v.getDirectory(); if (d != null) path = d.getPath(); }
            else if (v.isPrimary()) path = Environment.getExternalStorageDirectory().getPath();
            else for (File d : appDirs) {
                if (d == null) continue;
                StorageVolume of = sm.getStorageVolume(d);
                String p = d.getPath();
                int i = p.indexOf("/Android/");
                if (of != null && of.equals(v) && i > 0) path = p.substring(0, i);
            }
            if (path == null) continue;
            try {
                StatFs st = new StatFs(path);
                out.add(new Volume(v.isPrimary() ? Label.INTERNAL_STORAGE.text() : v.getDescription(c), path, st.getTotalBytes(), st.getAvailableBytes()));
            } catch (IllegalArgumentException ignored) { }
        }
        if (out.isEmpty()) {
            String p = Environment.getExternalStorageDirectory().getPath();
            StatFs st = new StatFs(p);
            out.add(new Volume(Label.INTERNAL_STORAGE.text(), p, st.getTotalBytes(), st.getAvailableBytes()));
        }
        return out;
    }

    /** The volume root that contains {@code path} (for the breadcrumb's first chip), or null. */
    static Volume volumeOf(List<Volume> vols, String path) {
        Volume best = null;
        for (Volume v : vols) if (FileSource.within(path, v.path) && (best == null || v.path.length() > best.path.length())) best = v;
        return best;
    }

    // ------------------------------------------------------------ types and text

    static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 && i < name.length() - 1 ? name.substring(i + 1).toLowerCase(Locale.ROOT) : "";
    }

    static String mime(String name) {
        if (name == null) return "application/octet-stream";
        if (ApkIndex.matches(name)) return "application/vnd.android.package-archive";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(name));
        return m != null ? m : "application/octet-stream";
    }

    static boolean isZip(String name) { return ext(name).equals("zip"); }

    static Icon.Kind icon(FileItem it) {
        if (it.dir) return Icon.Kind.FOLDER;
        String m = mime(it.name), e = ext(it.name);
        if (m.startsWith("image/")) return Icon.Kind.IMAGE;
        if (m.startsWith("video/")) return Icon.Kind.PLAY;
        if (m.startsWith("audio/")) return Icon.Kind.MUSIC;
        if (e.equals("apk")) return Icon.Kind.APPS;
        if (Arrays.asList("zip", "rar", "7z", "tar", "gz").contains(e)) return Icon.Kind.LAYERS;
        return Icon.Kind.DOC;
    }

    /** Color family of a file type (tile behind its icon), or null for "other" (neutral tile). */
    static Palette.Tone tone(Palette p, FileItem it) {
        if (it.dir) return p.blue;
        String m = mime(it.name), e = ext(it.name);
        if (m.startsWith("image/")) return p.rose;
        if (m.startsWith("video/")) return p.red;
        if (m.startsWith("audio/")) return p.amber;
        if (e.equals("apk")) return p.teal;
        if (Arrays.asList("zip", "rar", "7z", "tar", "gz").contains(e)) return p.violet;
        if (e.equals("pdf")) return p.red;
        if (Arrays.asList("xls", "xlsx", "ods", "csv").contains(e)) return p.green;          // office colors: sheets green,
        if (Arrays.asList("ppt", "pptx", "odp").contains(e)) return p.amber;                // slides orange,
        if (Arrays.asList("doc", "docx", "odt", "rtf", "txt", "md").contains(e)) return p.sky;  // text blue
        return null;
    }

    static boolean thumbable(FileItem it) {
        if (it.dir) return false;
        String m = mime(it.name);
        return m.startsWith("image/") || m.startsWith("video/") || ext(it.name).equals("pdf");
    }

    static String size(long b) {
        if (b < 0) return Label.UNKNOWN_SIZE.text();
        if (b < 1024) return b + " B";
        String[] u = {"KB", "MB", "GB", "TB"};
        double v = b;
        int i = -1;
        do { v /= 1024; i++; } while (v >= 1024 && i < u.length - 1);
        return String.format(Label.locale(), v < 10 ? "%.1f %s" : "%.0f %s", v, u[i]);
    }

    static String date(long ms) { return ms <= 0 ? "" : java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, Label.locale()).format(new Date(ms)); }

    // ------------------------------------------------------------ preferences

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("files", Context.MODE_PRIVATE); }

    static List<String> bookmarks(Context c) {
        String s = prefs(c).getString("bookmarks", "");
        List<String> out = new ArrayList<>();
        for (String p : s.split("\n")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    static void setBookmark(Context c, String path, boolean on) {
        List<String> b = bookmarks(c);
        b.remove(path);
        if (on) b.add(path);
        prefs(c).edit().putString("bookmarks", String.join("\n", b)).apply();
    }

    // ------------------------------------------------------------ clipboard (shared by every browser page)

    static final List<String> clip = new ArrayList<>();
    static boolean clipCut;
    static FileSource clipSrc = LocalSource.INSTANCE;   // where the clipboard's paths live (a Samba server or the phone)

    // ------------------------------------------------------------ open / share

    static void open(Ctx c, FileSource src, FileItem it) { open(c, src, it, null, false); }

    /** Like {@link #open(Ctx, FileSource, FileItem)}; {@code siblings} (the folder as shown) lets the picture viewer swipe to the neighbours. */
    static void open(Ctx c, FileSource src, FileItem it, List<FileItem> siblings) { open(c, src, it, siblings, false); }

    /** "Birlikte aç": always the system chooser. */
    static void openWith(Ctx c, FileSource src, FileItem it) { open(c, src, it, null, true); }

    private static void open(Ctx c, FileSource src, FileItem it, List<FileItem> siblings, boolean chooser) {
        if (!chooser && app.kolay.app.viewer.Viewer.canOpen(it.name)) {
            Uri document = uri(c, src, it);
            if (document == null) toast(c, Label.REOPEN_FOLDER.text());
            else app.kolay.app.viewer.Viewer.open(c, document, mime(it.name));
        } else if (ApkIndex.matches(it.name) || (!chooser && PreviewScreen.supports(it.name))) {
            c.nav.push(new PreviewScreen(src, it, chooser));
        } else if (chooser) {
            openExternal(c, src, it);
        } else if (PlayerScreen.canPlay(it.name)) {
            c.nav.push(new PlayerScreen(src, it, siblings));
        } else if (ImageScreen.canShow(it.name)) {
            c.nav.push(new ImageScreen(src, it, siblings));
        } else if (mime(it.name).startsWith("text/") || CODE.contains(ext(it.name))) {
            c.nav.push(new TextScreen(src, it));
        } else {
            openExternal(c, src, it);
        }
    }

    private static final List<String> CODE = Arrays.asList(
        "kt", "kts", "java", "py", "js", "ts", "css", "cpp", "h", "c", "rs", "go", "sh", "json",
        "xml", "yaml", "yml", "toml", "sql", "md", "log", "txt", "csv", "ini", "gradle", "properties", "svg");

    static Uri uri(FileSource src, FileItem it) {
        if (src instanceof SmbSource) return ShareProvider.stream((SmbSource) src, it.path, it.name, it.size);
        if (src instanceof SafSource) return ((SafSource) src).uri(it.path);
        return ShareProvider.uri(it.path);
    }

    static boolean cached(Ctx c, FileSource src, FileItem it) {
        return src == LocalSource.INSTANCE && it.path.startsWith(new File(c.a.getCacheDir(), "preview") + "/");
    }

    static Uri uri(Ctx c, FileSource src, FileItem it) {
        if (cached(c, src, it))
            return androidx.core.content.FileProvider.getUriForFile(c.a, c.a.getPackageName() + ".preview", new File(it.path));
        return uri(src, it);
    }

    static void openExternal(Ctx c, FileSource src, FileItem it) {
        Uri u = uri(c, src, it);
        if (u == null) { toast(c, Label.REOPEN_FOLDER.text()); return; }
        String type = mime(it.name);
        Intent i = new Intent(Intent.ACTION_VIEW)
            .setDataAndType(u, "application/octet-stream".equals(type) ? "*/*" : type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { c.a.startActivity(Intent.createChooser(i, Label.OPEN_WITH.text())); }
        catch (ActivityNotFoundException | SecurityException e) { toast(c, Label.NO_APP_CAN_OPEN_THIS_FILE.text()); }
    }

    static void share(Ctx c, FileSource source, List<FileItem> items) {
        if (source instanceof SmbSource && items.size() > ShareProvider.MAX_TOKENS) {
            toast(c, Label.SHARE_UP_TO.text() + ShareProvider.MAX_TOKENS + Label.NETWORK_FILES_AT_ONCE.text());
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        String type = null;
        for (FileItem it : items) {
            if (it.dir) continue;
            Uri link = uri(c, source, it);
            if (link == null) { toast(c, Label.REOPEN_FOLDER.text()); return; }
            uris.add(link);
            String m = mime(it.name);
            type = type == null ? m : type.equals(m) ? type : type.split("/")[0].equals(m.split("/")[0]) ? m.split("/")[0] + "/*" : "*/*";
        }
        if (uris.isEmpty()) { toast(c, Label.COMPRESS_FOLDERS_BEFORE_SHARING.text()); return; }
        Intent i = uris.size() == 1
            ? new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uris.get(0))
            : new Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        android.content.ClipData grants = android.content.ClipData.newRawUri(Label.FILES_TITLE.text(), uris.get(0));
        for (int k = 1; k < uris.size(); k++) grants.addItem(new android.content.ClipData.Item(uris.get(k)));
        i.setClipData(grants);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { c.a.startActivity(Intent.createChooser(i, Label.SHARE.text())); }
        catch (ActivityNotFoundException | SecurityException e) { toast(c, Label.NO_APPS_AVAILABLE_FOR_SHARING.text()); }
    }

    // ------------------------------------------------------------ media index (categories, recent files)

    static final String[] DOC_MIMES = {"application/pdf", "text/plain", "application/rtf", "text/csv", "application/msword", "application/vnd.ms-excel",
        "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.oasis.opendocument.text", "application/vnd.oasis.opendocument.spreadsheet", "application/epub+zip"};

    /** Files from the system media index (newest first); entries already gone from the disk and hidden paths are left out. */
    @SuppressWarnings("deprecation")   // DATA: real paths are what this file manager works with (all-files access)
    static List<FileItem> query(Context c, String sel, String[] args, String order, int limit) {
        List<FileItem> out = new ArrayList<>();
        android.os.Bundle q = new android.os.Bundle();
        q.putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, sel);
        q.putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args);
        q.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, order);
        String[] proj = {android.provider.MediaStore.MediaColumns.DATA, android.provider.MediaStore.MediaColumns.SIZE, android.provider.MediaStore.MediaColumns.DATE_MODIFIED};
        try (android.database.Cursor cur = c.getContentResolver().query(android.provider.MediaStore.Files.getContentUri("external"), proj, q, null)) {
            while (cur != null && cur.moveToNext() && out.size() < limit) {
                String p = cur.getString(0);
                if (p == null || p.contains("/.")) continue;
                File f = new File(p);
                if (!f.isFile()) continue;
                out.add(new FileItem(p, false, cur.getLong(1), cur.getLong(2) * 1000));
            }
        } catch (RuntimeException ignored) { }
        return out;
    }

    /**
     * "Büyük dosyalar": the {@code max} biggest files of at least {@code min} bytes under {@code root}, biggest first.
     * Hidden folders and Android/data, Android/obb are skipped; returns early (what it has so far) once {@code stop} is set.
     */
    static List<FileItem> largest(String root, long min, int max, java.util.concurrent.atomic.AtomicBoolean stop) {
        java.util.PriorityQueue<FileItem> top = new java.util.PriorityQueue<>(max + 1, (a, b) -> Long.compare(a.size, b.size));
        java.util.ArrayDeque<File> dirs = new java.util.ArrayDeque<>();
        dirs.push(new File(root));
        String skipData = new File(root, "Android/data").getPath(), skipObb = new File(root, "Android/obb").getPath();
        while (!dirs.isEmpty() && !stop.get()) {
            File[] kids = dirs.pop().listFiles();
            if (kids == null) continue;
            for (File f : kids) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) {
                    String p = f.getPath();
                    if (!p.equals(skipData) && !p.equals(skipObb)) dirs.push(f);
                    continue;
                }
                long len = f.length();
                if (len < min || (top.size() >= max && len <= top.peek().size)) continue;
                top.add(new FileItem(f.getPath(), false, len, f.lastModified()));
                if (top.size() > max) top.poll();
            }
        }
        List<FileItem> out = new ArrayList<>(top);
        out.sort((a, b) -> Long.compare(b.size, a.size));
        return out;
    }

    /** Tells the media index about changed paths (a missing path drops its stale entry). */
    static void rescan(Context c, List<String> paths) {
        if (!paths.isEmpty()) android.media.MediaScannerConnection.scanFile(c.getApplicationContext(), paths.toArray(new String[0]), null, null);
    }

    static void toast(Ctx c, String s) { Ui.toast(c, s); }
}
