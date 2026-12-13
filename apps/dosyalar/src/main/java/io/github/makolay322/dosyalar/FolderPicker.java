package io.github.makolay322.dosyalar;

import android.content.Intent;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Picks a folder (folders only; volumes and bookmarks as chips, breadcrumb, "Yeni klasör"). Used by "Kaydet" and the
 * paste/extract flows. With network mode an "Ağ" chip lists the saved Samba servers and browses their shares through
 * {@link SmbSource}; the result is then a (source, folder) pair. All network calls run off the UI thread.
 */
final class FolderPicker extends Screen {
    private final String title, okLabel;
    private final BiConsumer<FileSource, String> onPick;
    private final boolean network;
    private String path;
    private FileSource source = LocalSource.INSTANCE;
    private static final int TREE = 4110;
    private TextView mk, ok;
    private boolean picked;
    private String summary;

    private boolean netRoot;         // the Label.NETWORK.text() chip: the saved servers are listed
    private List<SmbSource.Server> servers = new ArrayList<>();

    private List<Files.Volume> vols;
    private final List<FileItem> shown = new ArrayList<>();
    private LinearLayout page, chips, crumbs;
    private LinearLayout headSlot;
    private HorizontalScrollView crumbScroll;
    private TextView empty;
    private BaseAdapter adapter;
    private int gen;
    private boolean destroyed;

    FolderPicker summary(String text) { summary = text; return this; }
    private boolean sharePicker;
    FolderPicker incoming() { sharePicker = true; return this; }
    boolean isSharePicker() { return sharePicker && !picked; }

    /** Local folders only. */
    FolderPicker(String title, String okLabel, String startDir, Consumer<String> onPick) {
        this.title = title; this.okLabel = okLabel; this.path = startDir; this.network = false;
        this.onPick = (src, d) -> onPick.accept(d);
    }

    /** With the "Ağ" chip; {@code startSrc} is {@link LocalSource#INSTANCE} or a {@link SmbSource}, {@code startDir} a folder of it. */
    FolderPicker(String title, String okLabel, FileSource startSrc, String startDir, BiConsumer<FileSource, String> onPick) {
        this.title = title; this.okLabel = okLabel; this.path = startDir; this.network = true; this.onPick = onPick;
        source = startSrc;
    }

    @Override public View create() {
        vols = Files.hasAccess(c.a) ? Files.volumes(c.a) : new ArrayList<>();
        if (source != LocalSource.INSTANCE) {
            if (path == null) path = "/";
        } else if (vols.isEmpty()) {
            netRoot = network;
            path = "/";
        } else if (path == null || Files.volumeOf(vols, path) == null || !new File(path).isDirectory()) {
            path = vols.get(0).path;
        }

        page = new LinearLayout(c.a);
        page.setOrientation(LinearLayout.VERTICAL);
        headSlot = new LinearLayout(c.a);
        page.addView(headSlot, Ui.lp(-1, -2));

        HorizontalScrollView chipScroll = new HorizontalScrollView(c.a);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(c.a);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), 0);
        chipScroll.addView(chips);
        page.addView(chipScroll, Ui.lp(-1, c.dp(48), 0, 0, 0, c.dp(4)));

        crumbScroll = new HorizontalScrollView(c.a);
        crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbs = new LinearLayout(c.a);
        crumbs.setGravity(Gravity.CENTER_VERTICAL);
        crumbs.setPadding(c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), 0);
        crumbScroll.addView(crumbs);
        page.addView(crumbScroll, Ui.lp(-1, c.dp(48), 0, 0, 0, c.dp(4)));

        android.widget.FrameLayout content = new android.widget.FrameLayout(c.a);
        ListView list = new ListView(c.a);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(c.dp(Ui.GUTTER - 4), c.dp(4), c.dp(Ui.GUTTER - 4), c.dp(24));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return netRoot ? servers.size() : shown.size(); }
            @Override public Object getItem(int i) { return netRoot ? servers.get(i) : shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup parent) {
                return netRoot ? row(servers.get(i).name, Icon.Kind.NETSCAN) : row(shown.get(i).name, Icon.Kind.FOLDER);
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> { if (netRoot) goServer(servers.get(i)); else go(shown.get(i).path); });
        content.addView(list, new android.widget.FrameLayout.LayoutParams(-1, -1));
        empty = Ui.text(c, Label.NO_SUBFOLDERS.text(), 14, c.p.muted, 400);
        empty.setGravity(Gravity.CENTER);
        empty.setVisibility(View.GONE);
        content.addView(empty, new android.widget.FrameLayout.LayoutParams(-1, -1));
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = Ui.bottomBar(c);
        mk = Ui.button(c, Label.NEW_FOLDER.text(), Ui.Style.TONAL, Icon.Kind.PLUS);
        mk.setOnClickListener(v -> newFolder());
        ok = Ui.button(c, okLabel, Ui.Style.PRIMARY, Icon.Kind.CHECK);
        ok.setOnClickListener(v -> pick());
        bar.addView(Ui.pair(c, mk, ok, Ui.H_BTN));
        page.addView(bar, Ui.lp(-1, -2));

        refresh();
        return page;
    }

    @Override public void onDestroy() { destroyed = true; }

    /** Up one folder until the volume root; then the screen closes. */
    @Override public boolean onBack() {
        if (netRoot) return false;
        if (source != LocalSource.INSTANCE) {
            if (path.equals("/")) { if (source instanceof SafSource) return false; goNet(); }
            else go(FileSource.parent(path));
            return true;
        }
        Files.Volume v = Files.volumeOf(vols, path);
        if (v == null || v.path.equals(path)) return false;
        go(FileSource.parent(path));
        return true;
    }

    private void go(String dir) { path = dir; netRoot = false; refresh(); }

    private void goLocal(String dir) { source = LocalSource.INSTANCE; go(dir); }

    private void goNet() { source = LocalSource.INSTANCE; netRoot = true; path = "/"; refresh(); }

    private void goServer(SmbSource.Server sv) { source = SmbServers.source(sv); go("/"); }

    private String sourceName() {
        if (netRoot) return Label.NETWORK.text();
        if (source instanceof SmbSource) return ((SmbSource) source).server.name;
        if (source instanceof SafSource) return DocumentsContract.getTreeDocumentId(((SafSource) source).tree());
        Files.Volume volume = Files.volumeOf(vols, path);
        return volume == null ? "/" : volume.label;
    }

    private String subtitle() { return path.equals("/") ? sourceName() : FileSource.name(path); }

    private void enableActions(boolean enabled) {
        mk.setEnabled(enabled);
        ok.setEnabled(enabled);
        mk.setAlpha(enabled ? 1f : 0.5f);
        ok.setAlpha(enabled ? 1f : 0.5f);
    }

    private void refresh() {
        Header h = new Header(c, title, summary == null ? subtitle() : summary + " · " + subtitle(), () -> { if (!onBack()) c.nav.pop(); });
        headSlot.removeAllViews();
        headSlot.addView(h.view, new LinearLayout.LayoutParams(-1, -2));
        chips();
        crumbs();
        boolean hidden = Files.prefs(c.a).getBoolean("hidden", false);
        String dir = path;
        int g = ++gen;
        enableActions(false);
        shown.clear(); servers = new ArrayList<>();
        if (!network && vols.isEmpty()) {
            empty.setText(Label.STORAGE_PERMISSION_REQUIRED.text());
            empty.setVisibility(View.VISIBLE);
            return;
        }
        if (netRoot) {
            servers = SmbServers.all(c);
            adapter.notifyDataSetChanged();
            empty.setText(Label.NO_SAVED_SERVERS_CHOOSE_A_FOLDER.text());
            empty.setVisibility(servers.isEmpty() ? View.VISIBLE : View.GONE);
            return;
        }
        FileSource from = source;
        adapter.notifyDataSetChanged();
        empty.setText(Label.LOADING.text());
        empty.setVisibility(View.VISIBLE);
        c.io.execute(() -> {
            List<FileItem> out = new ArrayList<>();
            String err = null;
            try {
                for (FileItem it : from.list(dir)) {
                    if (!it.dir || (!hidden && it.hidden()) || (from == LocalSource.INSTANCE && protectedDir(it.path))) continue;
                    out.add(it);
                }
            } catch (IOException | RuntimeException e) {
                err = from instanceof SmbSource ? Label.CANNOT_READ_SERVER_CHECK_CONNECTION.text() : Label.FOLDER_READ_ERROR.text();
            }
            out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            String fe = err;
            c.ui.post(() -> {
                if (destroyed || g != gen) return;
                enableActions(fe == null && !(from instanceof SmbSource && dir.equals("/")));
                shown.clear(); shown.addAll(out);
                adapter.notifyDataSetChanged();
                empty.setText(fe != null ? fe : Label.NO_SUBFOLDERS.text());
                empty.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    /** App-private data folders of other apps: unreadable on Android 11+ and never a sensible target. */
    private static boolean protectedDir(String p) { return p.endsWith("/Android/data") || p.endsWith("/Android/obb"); }

    private View row(String label, Icon.Kind icon) {
        LinearLayout r = new LinearLayout(c.a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(c.dp(12), 0, c.dp(12), 0);
        r.setBackground(Ui.ripple(c, 14));
        r.addView(Ui.icon(c, icon, c.p.primary, 22), new LinearLayout.LayoutParams(c.dp(22), c.dp(22)));
        TextView t = Ui.text(c, label, 16, c.p.ink, 500);
        t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        r.addView(t, Ui.lp(0, -2, c.dp(16), 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        r.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, c.dp(56)));
        return r;
    }

    private void chips() {
        chips.removeAllViews();
        boolean local = source == LocalSource.INSTANCE && !netRoot;
        if (network) {
            if (!RecentFolders.read(c).isEmpty()) chip(Label.RECENT.text(), false, this::recents);
            chip(Label.NETWORK.text(), netRoot, this::goNet);
            if (vols.isEmpty()) {
                chip(Label.CHOOSE_FOLDER.text(), false, this::pickTree);
                for (android.content.UriPermission grant : c.a.getContentResolver().getPersistedUriPermissions()) {
                    if (!grant.isReadPermission() || !grant.isWritePermission() || !DocumentsContract.isTreeUri(grant.getUri())) continue;
                    SafSource tree = SafSource.get(c.a, grant.getUri());
                    chip(DocumentsContract.getTreeDocumentId(grant.getUri()), source == tree && path.equals("/"),
                        () -> { source = tree; go("/"); });
                }
            }
            if (netRoot) chip(Label.ADD_SERVER.text(), false, () -> SmbUi.add(c, this::refresh));
        }
        for (Files.Volume v : vols) chip(v.label, local && v.path.equals(path), () -> goLocal(v.path));
        List<String> marks = Files.bookmarks(c.a);
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (downloads != null && downloads.isDirectory() && Files.volumeOf(vols, downloads.getPath()) != null
                && !marks.contains(downloads.getPath())) {
            String dl = downloads.getPath();
            chip(Label.DOWNLOADS.text(), local && dl.equals(path), () -> goLocal(dl));
        }
        for (String b : marks) if (Files.volumeOf(vols, b) != null && new File(b).isDirectory())
            chip(FileSource.name(b), local && b.equals(path), () -> goLocal(b));
    }

    private void recents() {
        Sheet sheet = new Sheet(c, Label.RECENT.text());
        for (RecentFolders folder : RecentFolders.read(c)) {
            TextView row = sheet.row(JobStore.Task.label(c, folder.source) + " · " + folder.path, Icon.Kind.FOLDER, false, () -> {
                try {
                    FileSource next = JobStore.resolve(c, folder.source);
                    if (next instanceof SafSource && (!vols.isEmpty() || !((SafSource) next).writable())
                        || next == LocalSource.INSTANCE && (Files.volumeOf(vols, folder.path) == null || !new File(folder.path).isDirectory()))
                        throw new IOException();
                    source = next;
                    go(folder.path);
                } catch (IOException e) { Ui.toast(c, Label.LOCATION_UNAVAILABLE_SELECT_THE_FOLDER_AGAIN.text()); }
            });
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        }
        sheet.show();
    }

    private void pickTree() {
        try { c.a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), TREE); }
        catch (android.content.ActivityNotFoundException e) { Ui.toast(c, Label.NO_FOLDER_PICKER_AVAILABLE.text()); }
    }

    @Override public void onActivityResult(int request, int result, Intent data) {
        if (request != TREE || result != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try {
            if ((data.getFlags() & flags) != flags || !DocumentsContract.isTreeUri(data.getData())) throw new SecurityException();
            c.a.getContentResolver().takePersistableUriPermission(data.getData(), flags);
            Files.prefs(c.a).edit().putBoolean("requested", true).apply();
            source = SafSource.get(c.a, data.getData());
            go("/");
        } catch (SecurityException e) { Ui.toast(c, Label.SELECT_A_FOLDER_WITH_READ_AND.text()); }
    }

    private void chip(String label, boolean on, Runnable go) {
        TextView t = Ui.text(c, label, 14, on ? c.p.onPrimarySoft : c.p.muted, on ? 600 : 500);
        t.setPadding(c.dp(12), c.dp(7), c.dp(12), c.dp(7));
        t.setSingleLine(true);
        t.setMinHeight(c.dp(48)); t.setGravity(Gravity.CENTER);
        if (on) t.setBackground(Ui.rounded(c, c.p.primarySoft, Ui.R_CHIP));
        else { Ui.surface(c, t, c.p.surface2, Ui.R_CHIP); t.setOnClickListener(x -> go.run()); }
        chips.addView(t, Ui.lp(-2, -2, 0, 0, c.dp(8), 0));
    }

    private void crumbs() {
        crumbs.removeAllViews();
        Files.Volume v = source != LocalSource.INSTANCE || netRoot ? null : Files.volumeOf(vols, path);
        String root = v != null ? v.path : "/";
        List<String[]> parts = new ArrayList<>();
        parts.add(new String[]{sourceName(), root});
        if (netRoot) path = "/";
        if (path.length() > root.length()) {
            String cur = root;
            for (String seg : path.substring(root.length()).split("/")) {
                if (seg.isEmpty()) continue;
                cur = FileSource.child(cur, seg);
                parts.add(new String[]{seg, cur});
            }
        }
        for (int i = 0; i < parts.size(); i++) {
            boolean last = i == parts.size() - 1;
            String target = parts.get(i)[1];
            TextView t = Ui.text(c, parts.get(i)[0], 14, last ? c.p.onPrimarySoft : c.p.muted, last ? 600 : 500);
            t.setPadding(c.dp(12), c.dp(7), c.dp(12), c.dp(7));
            t.setSingleLine(true);
            t.setMinHeight(c.dp(48)); t.setGravity(Gravity.CENTER);
            if (last) t.setBackground(Ui.rounded(c, c.p.primarySoft, 14));
            else { Ui.surface(c, t, c.p.surface2, 14); t.setOnClickListener(x -> go(target)); }
            crumbs.addView(t);
            if (!last) crumbs.addView(Ui.icon(c, Icon.Kind.CHEVRON, c.p.muted, 14), Ui.lp(c.dp(14), c.dp(14), c.dp(2), 0, c.dp(2), 0));
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(crumbScroll.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
            ? View.FOCUS_LEFT : View.FOCUS_RIGHT));
    }

    private void newFolder() {
        Sheet.input(c, Label.NEW_FOLDER.text(), Label.NEW_FOLDER.text(), Label.CREATE.text(), name -> {
            String bad = Ops.badName(name);
            if (bad != null) return bad;
            String to = FileSource.child(path, name);
            FileSource dest = source;
            int request = gen;
            c.io.execute(() -> {
                String error = null;
                try {
                    if (dest.stat(to) != null) error = Label.AN_ITEM_WITH_THIS_NAME_ALREADY.text();
                    else dest.mkdir(to);
                } catch (IOException | RuntimeException e) { error = Label.CANNOT_CREATE_FOLDER.text(); }
                String message = error;
                c.ui.post(() -> {
                    if (destroyed || gen != request) return;
                    if (message != null) Ui.toast(c, message); else go(to);
                });
            });
            return null;
        });
    }

    private void pick() {
        if (picked || netRoot || !ok.isEnabled()) return;
        if (source == LocalSource.INSTANCE && !new File(path).canWrite()) {
            Ui.toast(c, Label.CANNOT_WRITE_TO_THIS_FOLDER.text());
            return;
        }
        picked = true;
        if (network) RecentFolders.remember(c, source, path);
        c.nav.pop();
        onPick.accept(source, path);
    }
}
