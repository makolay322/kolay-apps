package io.github.makolay322.dosyalar;

import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.List;

/** "Dosyalar" start page: the all-files permission state, storage volumes, categories, bookmarks, network (Samba) servers and recent files; a paste bar while the clipboard holds items. */
final class FilesScreen extends Screen {
    private static final long DAY = 24L * 3600 * 1000;
    private LinearLayout col;
    private LinearLayout recent, bottom;
    private int gen;
    private Runnable jobsIdle;

    @Override public View create() {
        LinearLayout page = new LinearLayout(c.a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(new Header(c, Label.FILES_TITLE.text(), Label.DEVICE_AND_NETWORK.text(), c.a::finish,
            Ui.iconButton(c, Icon.Kind.SETTINGS, c.a.getString(io.github.makolay322.core.ui.R.string.core_settings_title), () ->
                c.a.startActivity(new Intent(c.a, SettingsActivity.class)))).view);
        col = new LinearLayout(c.a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), c.dp(24));
        ScrollView sv = new ScrollView(c.a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        Jobs.restore(c);
        page.addView(Jobs.chip(c));
        jobsIdle = Jobs.onIdle(this::build);   // a background job ended: refresh recents
        Jobs.listen(jobsIdle);
        bottom = Ui.bottomBar(c);
        page.addView(bottom, Ui.lp(-1, -2));
        build();
        return page;
    }

    @Override public void onResume() { build(); }      // back from the system permission page
    @Override public void onDestroy() { Jobs.unlisten(jobsIdle); }
    @Override public void onReturn() { build(); }      // bookmarks may have changed

    @Override public void onPermission(int req, String[] perms, int[] results) { if (req == Files.REQ_STORAGE) build(); }

    private static final int TREE = 4103;

    private void pickTree() {
        Files.prefs(c.a).edit().putBoolean("requested", true).apply();
        try { c.a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), TREE); }
        catch (android.content.ActivityNotFoundException e) { Files.toast(c, Label.NO_FOLDER_PICKER_AVAILABLE.text()); build(); }
    }

    @Override public void onActivityResult(int request, int result, Intent data) {
        if (request != TREE || result != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
        try {
            int flags = data.getFlags();
            if ((flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) {
                Files.toast(c, Label.CANNOT_READ_SELECT_THE_FOLDER_AGAIN.text());
                return;
            }
            boolean writable = (flags & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0;
            c.a.getContentResolver().takePersistableUriPermission(data.getData(), writable
                ? Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                : Intent.FLAG_GRANT_READ_URI_PERMISSION);
            build();
        } catch (SecurityException e) { Files.toast(c, Label.CANNOT_SAVE_PERMISSION_SELECT_THE_FOLDER.text()); }
    }

    private void locations() {
        for (RecentFolders f : RecentFolders.read(c, RecentFolders.FAVORITES)) {
            if (!visible(f)) continue;
            LinearLayout row = Ui.navRow(c, Icon.Kind.STAR, FileSource.name(f.path),
                JobStore.Task.label(c, f.source) + " · " + f.path, 1, () -> openFolder(f));
            trailing(c, row, Icon.Kind.MORE, Label.FAVORITE_OPTIONS.text(), () ->
                Sheet.menu(c, f.path, new String[]{Label.OPEN.text(), Label.REMOVE_FROM_FAVORITES.text()},
                    new Icon.Kind[]{Icon.Kind.FOLDER, Icon.Kind.STAR}, i -> {
                        if (i == 0) openFolder(f);
                        else { RecentFolders.update(c, RecentFolders.FAVORITES, f.source, f.path, false); build(); }
                    }));
            col.addView(row, Ui.lp(-1, c.dp(56)));
        }
        List<RecentFolders> history = RecentFolders.read(c, RecentFolders.HISTORY);
        history.removeIf(f -> !visible(f));
        if (!history.isEmpty()) {
            TextView recentFolders = Ui.button(c, Label.RECENT_FOLDERS.text(), Ui.Style.GHOST, Icon.Kind.CLOCK);
            recentFolders.setOnClickListener(v -> {
                Sheet sheet = new Sheet(c, Label.RECENT_FOLDERS.text());
                for (RecentFolders f : history)
                    sheet.row(JobStore.Task.label(c, f.source) + " · " + f.path, Icon.Kind.FOLDER, false, () -> openFolder(f));
                sheet.row(Label.CLEAR_HISTORY.text(), Icon.Kind.TRASH, false, () -> {
                    Files.prefs(c.a).edit().remove(RecentFolders.HISTORY).apply();
                    build();
                });
                sheet.show();
            });
            col.addView(recentFolders, Ui.lp(-1, c.dp(48)));
        }
        SmbUi.section(c, col, this::build);
    }

    private boolean visible(RecentFolders f) {
        if (f.source.startsWith("smb:")) return true;
        if (Files.hasAccess(c.a)) return f.source.equals("local");
        if (!f.source.startsWith("tree:")) return false;
        for (android.content.UriPermission grant : c.a.getContentResolver().getPersistedUriPermissions())
            if (grant.isReadPermission() && f.source.equals("tree:" + grant.getUri())) return true;
        return false;
    }

    private void openFolder(RecentFolders f) {
        try {
            FileSource source = JobStore.resolve(c, f.source);
            c.nav.push(new BrowserScreen(source, f.path, JobStore.Task.label(c, f.source)));
        } catch (java.io.IOException e) { Files.toast(c, Label.LOCATION_UNAVAILABLE_SELECT_THE_FOLDER_AGAIN.text()); }
    }

    private void build() {
        // The two local access modes can expose the same file under unrelated paths.
        if (Files.clipSrc instanceof SafSource && Files.hasAccess(c.a)
                || Files.clipSrc instanceof LocalSource && !Files.hasAccess(c.a)) Files.clip.clear();
        col.removeAllViews();
        gen++;
        pasteBar();
        if (!Files.hasAccess(c.a)) {
            boolean requested = Files.prefs(c.a).getBoolean("requested", false);
            col.addView(Ui.state(c, Icon.Kind.FOLDER, requested ? Label.LIMITED_ACCESS.text() : Label.ACCESS_TO_YOUR_FILES.text(),
                Label.STORAGE_PERMISSION_IS_REQUIRED_TO_BROWSE.text()
                + Label.PRIVATE_AREAS_OF_OTHER_APPS_STAY.text()
                + Label.WITHOUT_PERMISSION_YOU_CAN_ONLY_WORK.text()
                + (Build.VERSION.SDK_INT >= 30
                    ? Label.ANDROID_MAY_PREVENT_SELECTION_OF_THE.text()
                    : ""),
                requested ? Label.CHOOSE_FOLDER.text() : (Build.VERSION.SDK_INT >= 30 ? Label.ALLOW_ACCESS_TO_ALL_FILES.text() : Label.ALLOW_STORAGE_ACCESS.text()),
                requested ? this::pickTree : () -> Files.requestAccess(c)), Ui.lp(-1, -2));
            TextView alt = Ui.button(c, requested ? Label.ENABLE_STORAGE_PERMISSION.text() : Label.ONLY_CHOOSE_A_FOLDER.text(), Ui.Style.TONAL, null);
            alt.setOnClickListener(v -> { if (requested) Files.requestAccess(c); else pickTree(); });
            col.addView(alt, Ui.lp(-1, c.dp(48)));
            if (requested) {
                for (android.content.UriPermission grant : c.a.getContentResolver().getPersistedUriPermissions()) {
                    if (!grant.isReadPermission() || !android.provider.DocumentsContract.isTreeUri(grant.getUri())) continue;
                    SafSource tree = SafSource.get(c.a, grant.getUri());
                    String title = android.provider.DocumentsContract.getTreeDocumentId(grant.getUri());
                    LinearLayout row = Ui.navRow(c, Icon.Kind.FOLDER, title, grant.isWritePermission() ? Label.READ_AND_WRITE.text() : Label.READ_ONLY_LABEL.text(), 0,
                        () -> c.nav.push(new BrowserScreen(tree, "/", title)));
                    trailing(c, row, Icon.Kind.MORE, Label.REVOKE_ACCESS.text(), () -> Sheet.confirm(c, Label.REVOKE_ACCESS.text(), title, Label.REMOVE.text(), false, () -> {
                        tree.forget(grant.isWritePermission());
                        build();
                    }));
                    col.addView(row, Ui.lp(-1, c.dp(56), 0, c.dp(12), 0, 0));
                    TextView packages = Ui.button(c, Label.APKS_IN_THIS_FOLDER.text(), Ui.Style.GHOST, Icon.Kind.APPS);
                    packages.setOnClickListener(v -> c.nav.push(BrowserScreen.apks(tree, title)));
                    col.addView(packages, Ui.lp(-1, c.dp(48)));
                }
            }
            locations();
            return;
        }

        col.addView(Ui.label(c, Label.STORAGE.text()), Ui.lp(-1, -2, c.dp(4), c.dp(4), 0, c.dp(8)));
        for (Files.Volume v : Files.volumes(c.a)) col.addView(volumeCard(v), Ui.lp(-1, -2, 0, 0, 0, c.dp(Ui.GAP)));

        col.addView(Ui.label(c, Label.CATEGORIES.text()), Ui.lp(-1, -2, c.dp(4), c.dp(12), 0, c.dp(8)));
        String img = MediaStore.Files.FileColumns.MEDIA_TYPE + "=" + MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE;
        String vid = MediaStore.Files.FileColumns.MEDIA_TYPE + "=" + MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
        String aud = MediaStore.Files.FileColumns.MEDIA_TYPE + "=" + MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO;
        StringBuilder docs = new StringBuilder(MediaStore.MediaColumns.MIME_TYPE + " IN (");
        for (int i = 0; i < Files.DOC_MIMES.length; i++) docs.append(i == 0 ? "?" : ",?");
        docs.append(")");
        View[] tiles = {
            tile(Label.IMAGES.text(), Icon.Kind.IMAGE, c.p.rose, () -> category(Label.IMAGES.text(), img, null)),
            tile(Label.VIDEOS.text(), Icon.Kind.PLAY, c.p.red, () -> category(Label.VIDEOS.text(), vid, null)),
            tile(Label.AUDIO.text(), Icon.Kind.MUSIC, c.p.amber, () -> category(Label.AUDIO.text(), aud, null)),
            tile(Label.DOCUMENTS.text(), Icon.Kind.DOC, c.p.sky, () -> category(Label.DOCUMENTS.text(), docs.toString(), Files.DOC_MIMES)),
            tile(Label.DOWNLOADS.text(), Icon.Kind.DOWNLOAD, c.p.green, () -> c.nav.push(new BrowserScreen(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).getPath()))),
            tile(Label.APKS.text(), Icon.Kind.APPS, c.p.teal, () -> c.nav.push(BrowserScreen.apks(LocalSource.INSTANCE, null))),
        };
        android.content.res.Configuration config = c.a.getResources().getConfiguration();
        float width = (config.screenWidthDp - 2 * Ui.GUTTER) / Math.max(1f, config.fontScale);
        int columns = width >= 1080 ? 6 : width >= 540 ? 3 : width >= 300 ? 2 : 1;
        for (int i = 0; i < tiles.length; i += columns) {
            LinearLayout row = new LinearLayout(c.a);
            for (int j = i; j < Math.min(i + columns, tiles.length); j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                if (j > i) lp.setMarginStart(c.dp(Ui.GAP));
                row.addView(tiles[j], lp);
            }
            col.addView(row, Ui.lp(-1, -2, 0, 0, 0, c.dp(Ui.GAP)));
        }

        List<String> marks = Files.bookmarks(c.a);
        if (!marks.isEmpty()) {
            col.addView(Ui.label(c, Label.FAVORITES.text()), Ui.lp(-1, -2, c.dp(4), c.dp(12), 0, c.dp(8)));
            for (String m : marks) {
                Runnable open = () -> { if (new File(m).isDirectory()) c.nav.push(new BrowserScreen(m)); else Files.toast(c, Label.FOLDER_NO_LONGER_EXISTS.text()); };
                LinearLayout r = Ui.navRow(c, Icon.Kind.STAR, FileSource.name(m), m, 1, open);
                trailing(c, r, Icon.Kind.MORE, Label.FAVORITE_OPTIONS.text(), () -> Sheet.menu(c, FileSource.name(m), new String[]{Label.OPEN.text(), Label.REMOVE.text()}, new Icon.Kind[]{Icon.Kind.FOLDER, Icon.Kind.STAR},
                    k -> { if (k == 0) open.run(); else { Files.setBookmark(c.a, m, false); build(); } }));
                col.addView(r, Ui.lp(-1, c.dp(56), 0, 0, 0, c.dp(Ui.GAP)));
            }
        }

        locations();

        col.addView(Ui.label(c, Label.RECENTLY_ADDED.text()), Ui.lp(-1, -2, c.dp(4), c.dp(12), 0, c.dp(8)));
        recent = Ui.card(c, c.p.surface, 6);
        col.addView(recent, Ui.lp(-1, -2));
        loadRecent();

        col.addView(Ui.label(c, Label.STORAGE_TOOLS.text()), Ui.lp(-1, -2, c.dp(4), c.dp(12), 0, c.dp(8)));
        col.addView(Ui.navRow(c, Icon.Kind.SETTINGS, Label.STORAGE_PERMISSION.text(), Label.MANAGE_ACCESS_IN_SYSTEM_SETTINGS.text(), 0, () -> {
            if (Build.VERSION.SDK_INT >= 30) Files.requestAccess(c);
            else c.a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:" + c.a.getPackageName())));
        }), Ui.lp(-1, c.dp(56), 0, 0, 0, c.dp(Ui.GAP)));
        String root = Environment.getExternalStorageDirectory().getPath();
        col.addView(Ui.navRow(c, Icon.Kind.LAYERS, Label.LARGE_FILES.text(), Label.FREE_UP_SPACE_WITH_FILES_OVER.text(), 0, () -> {
            java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
            c.nav.push(new BrowserScreen(Label.LARGE_FILES.text(), ctx -> Files.largest(root, 10L << 20, 100, stop), stop));
        }), Ui.lp(-1, c.dp(56)));
    }

    private View volumeCard(Files.Volume v) {
        LinearLayout card = Ui.card(c, c.p.surface, 16);
        card.setClickable(true);
        LinearLayout top = new LinearLayout(c.a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.toneTile(c, Icon.Kind.FOLDER, c.p.sky, 46, 28, Ui.R_TILE), new LinearLayout.LayoutParams(c.dp(46), c.dp(46)));
        LinearLayout txt = new LinearLayout(c.a);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(c, v.label, 16, c.p.ink, 700));
        long used = v.total - v.free;
        txt.addView(Ui.text(c, Files.size(used) + " / " + Files.size(v.total) + Label.USED.text() + Files.size(v.free) + Label.FREE.text(), 13, c.p.muted, 400), Ui.lp(-2, -2, 0, c.dp(3), 0, 0));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
        tl.setMarginStart(c.dp(12));
        top.addView(txt, tl);
        top.addView(Ui.icon(c, Icon.Kind.CHEVRON, c.p.muted, 18), new LinearLayout.LayoutParams(c.dp(18), c.dp(18)));
        card.addView(top);
        FrameLayout track = new FrameLayout(c.a);
        track.setBackground(Ui.rounded(c, c.p.surface2, 4));
        View fill = new View(c.a);
        float frac = v.total > 0 ? used / (float) v.total : 0;
        fill.setBackground(Ui.rounded(c, frac > 0.9f ? c.p.danger : c.p.primary, 4));
        fill.setPivotX(0); fill.setScaleX(frac);
        track.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        card.addView(track, Ui.lp(-1, c.dp(8), 0, c.dp(12), 0, 0));
        card.setContentDescription(v.label + ", " + Files.size(v.free) + Label.FREE.text());
        card.setOnClickListener(x -> { Ui.haptic(x, HapticFeedbackConstants.VIRTUAL_KEY); c.nav.push(new BrowserScreen(v.path)); });
        Ui.press(card);
        return card;
    }

    private View tile(String title, Icon.Kind icon, Palette.Tone tone, Runnable open) {
        LinearLayout t = new LinearLayout(c.a);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinimumHeight(c.dp(56));
        t.setPadding(c.dp(8), c.dp(4), c.dp(8), c.dp(4));
        Ui.surface(c, t, c.p.surface, 16);
        t.setClickable(true);
        t.addView(Ui.toneTile(c, icon, tone, 36, 24, 12), new LinearLayout.LayoutParams(c.dp(36), c.dp(36)));
        TextView name = Ui.text(c, title, 14, c.p.ink, 600);
        name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(name, Ui.lp(-2, -2, c.dp(8), 0, 0, 0));
        t.setContentDescription(title);
        t.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); open.run(); });
        Ui.press(t);
        return t;
    }

    private void category(String title, String sel, String[] args) {
        c.nav.push(new BrowserScreen(title, ctx -> Files.query(ctx, sel, args, MediaStore.MediaColumns.DATE_MODIFIED + " DESC", 20000)));
    }

    /** The newest files of the last 30 days from the media index (not opened-history: nothing about use is stored). */
    private void loadRecent() {
        int g = gen;
        LinearLayout box = recent;
        String sel = MediaStore.MediaColumns.DATE_ADDED + ">? AND " + MediaStore.Files.FileColumns.MEDIA_TYPE + "!=" + MediaStore.Files.FileColumns.MEDIA_TYPE_NONE;
        String[] args = {String.valueOf((System.currentTimeMillis() - 30 * DAY) / 1000)};
        c.io.execute(() -> {
            List<FileItem> got = Files.query(c.a, sel, args, MediaStore.MediaColumns.DATE_ADDED + " DESC", 12);
            c.ui.post(() -> {
                if (g != gen) return;
                if (got.isEmpty()) {
                    TextView t = Ui.text(c, Label.NO_FILES_ADDED_IN_THE_LAST.text(), 14, c.p.muted, 400);
                    t.setPadding(c.dp(12), c.dp(12), c.dp(12), c.dp(12));
                    box.addView(t);
                    return;
                }
                final int cap = 6;
                for (int i = 0; i < got.size(); i++) {
                    if (i > 0) box.addView(Ui.divider(c, 62));
                    View row = recentRow(got.get(i));
                    if (i >= cap) { row.setVisibility(View.GONE); if (i > 0) box.getChildAt(box.getChildCount() - 1).setVisibility(View.GONE); }
                    box.addView(row, Ui.lp(-1, c.dp(56)));
                }
                if (got.size() > cap) {
                    TextView more = Ui.button(c, Label.SHOW_ALL.text() + got.size() + ")", Ui.Style.GHOST, null);
                    more.setOnClickListener(v -> {
                        for (int i = 0; i < box.getChildCount(); i++) box.getChildAt(i).setVisibility(View.VISIBLE);
                        box.removeView(more);
                    });
                    box.addView(more, Ui.lp(-1, c.dp(Ui.H_GHOST)));
                }
            });
        });
    }

    private View recentRow(FileItem it) {
        LinearLayout r = new LinearLayout(c.a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(c.dp(10), 0, c.dp(10), 0);
        r.setBackground(Ui.ripple(c, 16));
        FrameLayout badge = new FrameLayout(c.a);
        Palette.Tone tn = Files.tone(c.p, it);
        badge.setBackground(Ui.rounded(c, tn != null ? tn.soft : c.p.surface2, 12));
        badge.setClipToOutline(true);
        android.widget.ImageView ic = Ui.icon(c, Files.icon(it), tn != null ? tn.onSoft : c.p.muted, 24);
        badge.addView(ic, new FrameLayout.LayoutParams(c.dp(24), c.dp(24), Gravity.CENTER));
        android.widget.ImageView th = new android.widget.ImageView(c.a);
        th.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        badge.addView(th, new FrameLayout.LayoutParams(-1, -1));
        if (Files.thumbable(it)) Thumbs.load(th, it, c.dp(40), () -> ic.setVisibility(View.INVISIBLE));
        r.addView(badge, new LinearLayout.LayoutParams(c.dp(40), c.dp(40)));
        LinearLayout txt = new LinearLayout(c.a);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.text(c, it.name, 14, c.p.ink, 500);
        n.setSingleLine(true); n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        txt.addView(n);
        txt.addView(Ui.text(c, Files.size(it.size) + " · " + Files.date(it.modified), 12, c.p.muted, 400), Ui.lp(-2, -2, 0, c.dp(3), 0, 0));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
        tl.setMarginStart(c.dp(12));
        r.addView(txt, tl);
        r.setClickable(true);
        r.setOnClickListener(v -> Files.open(c, LocalSource.INSTANCE, it));
        FrameLayout where = new FrameLayout(c.a);
        where.setBackground(Ui.ripple(c, 20));
        where.setClickable(true);
        where.setContentDescription(Label.OPEN_LOCATION.text());
        where.addView(Ui.icon(c, Icon.Kind.FOLDER, c.p.muted, 20), new FrameLayout.LayoutParams(c.dp(20), c.dp(20), Gravity.CENTER));
        where.setOnClickListener(v -> c.nav.push(new BrowserScreen(FileSource.parent(it.path))));
        r.addView(where, new LinearLayout.LayoutParams(c.dp(48), c.dp(48)));
        return r;
    }

    /** Replaces the chevron of a {@link Ui#navRow} with a tappable icon (e.g. the ⋮ menu). */
    static void trailing(Ctx c, LinearLayout row, Icon.Kind kind, String desc, Runnable r) {
        row.removeViewAt(row.getChildCount() - 1);
        FrameLayout f = new FrameLayout(c.a);
        f.setBackground(Ui.ripple(c, 24));
        f.setClickable(true);
        f.setContentDescription(desc);
        f.addView(Ui.icon(c, kind, c.p.muted, 22), new FrameLayout.LayoutParams(c.dp(22), c.dp(22), Gravity.CENTER));
        f.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); r.run(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(c.dp(48), c.dp(48));
        lp.setMarginEnd(c.dp(-10));
        row.addView(f, lp);
    }

    /** Restricted mode pastes inside granted trees and SMB shares via the browser. */
    private void pasteBar() {
        bottom.removeAllViews();
        if (Files.clip.isEmpty()) { bottom.setVisibility(View.GONE); return; }
        bottom.addView(Ui.text(c, Files.clip.size() + Label.ITEMS_PENDING.text() + (Files.clipCut ? Label.TO_MOVE.text() : Label.TO_COPY.text()), 13, c.p.muted, 500), Ui.lp(-1, -2, c.dp(4), 0, 0, c.dp(8)));
        TextView cancel = Ui.button(c, Label.CANCEL.text(), Ui.Style.GHOST, null);
        cancel.setOnClickListener(v -> { Files.clip.clear(); build(); });
        TextView pick = Ui.button(c, Label.CHOOSE_DESTINATION.text(), Ui.Style.PRIMARY, Icon.Kind.PASTE);
        pick.setOnClickListener(v -> c.nav.push(new FolderPicker(Label.DESTINATION_FOLDER.text(), Label.PASTE.text(), LocalSource.INSTANCE, null, (dst, dir) -> Paste.run(c, dst, dir, this::build))));
        bottom.addView(Ui.pair(c, cancel, pick, Ui.H_GHOST));
        bottom.setVisibility(View.VISIBLE);
    }
}
