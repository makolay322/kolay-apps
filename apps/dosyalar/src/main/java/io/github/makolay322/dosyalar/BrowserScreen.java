package io.github.makolay322.dosyalar;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Folder browser (or, with a loader, a flat list such as a media category). Folders open in place; back goes to the parent
 * until the location opened from home. Long-press starts multi-select. Listing, search and operations run off the UI thread.
 */
final class BrowserScreen extends Screen {
    private final String[] SORTS = {Label.NAME.text(), Label.DATE.text(), Label.SIZE.text(), Label.TYPE.text()};

    private final FileSource src;
    private final String rootLabel;                       // a Samba server's name (its "/" lists the shares); null for the phone
    private final String fixedTitle;                      // non-null in list mode
    private final Function<Context, List<FileItem>> loader;
    private final AtomicBoolean loaderStop;               // Label.LARGE_FILES.text(): stops the storage walk; the list is size-sorted and not reloaded on resume
    private String path;
    private String entryRoot;
    private boolean apkList;

    private List<Files.Volume> vols;
    private List<FileItem> items = new ArrayList<>();
    private final List<FileItem> shown = new ArrayList<>();
    private final LinkedHashSet<String> sel = new LinkedHashSet<>();
    private final Map<String, Integer> scroll = new HashMap<>();
    private volatile int gen, filterGeneration;
    private boolean readOnly;
    private boolean loading;   // a listing is running (the delayed Label.LOADING.text() state only shows while it is)
    private Integer jumpTo = 0;   // list position to show after the next load (new folder); null keeps the current scroll
    private String error;

    private int sort; private boolean asc, grid, hidden;

    // search
    private boolean searching, recursive;   // recursive: the sub-folder search results are showing
    private String query = "";
    private AtomicBoolean searchStop;
    private final List<FileItem> hits = new ArrayList<>();

    private LinearLayout page, crumbs, searchBar, subSearch, bottom;
    private FrameLayout headSlot, content;
    private Runnable jobsIdle;
    private HorizontalScrollView crumbScroll;
    private GridView list;
    private Adapter adapter;

    /** Browse a folder. */
    BrowserScreen(String path) { this(LocalSource.INSTANCE, path, null); }

    /** Browse {@code path} of {@code src}; {@code rootLabel} names a network source's root. */
    BrowserScreen(FileSource src, String path, String rootLabel) {
        if (path != null && path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
        this.src = src; this.entryRoot = this.path = path; this.rootLabel = rootLabel; this.fixedTitle = null; this.loader = null; this.loaderStop = null;
    }

    /** A flat list (e.g. "Görseller"), loaded off the UI thread. */
    BrowserScreen(String title, Function<Context, List<FileItem>> loader) { this(title, loader, null); }

    /** A flat list from a slow loader that checks {@code stop} (set when the screen goes away); shown biggest first. */
    BrowserScreen(String title, Function<Context, List<FileItem>> loader, AtomicBoolean stop) { this.src = LocalSource.INSTANCE; this.rootLabel = null; this.path = null; this.fixedTitle = title; this.loader = loader; this.loaderStop = stop; }

    private BrowserScreen(FileSource source, String label) {
        src = source;
        rootLabel = label;
        fixedTitle = Label.APKS.text();
        apkList = true;
        loaderStop = new AtomicBoolean();
        loader = ctx -> ApkIndex.scan(src, vols, hidden, loaderStop);
    }

    static BrowserScreen apks(FileSource source, String label) { return new BrowserScreen(source, label); }

    private boolean dirMode() { return loader == null; }

    private boolean local() { return src == LocalSource.INSTANCE; }

    /** A server's share list: shares cannot be selected, deleted or written into. */
    private boolean atServerRoot() { return src instanceof SmbSource && "/".equals(path); }

    @Override public View create() {
        readOnly = src instanceof SafSource && !((SafSource) src).writable();
        SharedPreferences pr = Files.prefs(c.a);
        sort = pr.getInt("sort", 0); asc = pr.getBoolean("asc", true); grid = pr.getBoolean("grid", false); hidden = pr.getBoolean("hidden", false);
        if (loaderStop != null && !apkList) { sort = 2; asc = false; }
        vols = local() ? Files.volumes(c.a) : Collections.singletonList(new Files.Volume(rootLabel, "/", 0, 0));

        page = new LinearLayout(c.a);
        page.setOrientation(LinearLayout.VERTICAL);
        headSlot = new FrameLayout(c.a);
        page.addView(headSlot, Ui.lp(-1, -2));

        crumbScroll = new HorizontalScrollView(c.a);
        crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbs = new LinearLayout(c.a);
        crumbs.setGravity(Gravity.CENTER_VERTICAL);
        crumbs.setPadding(c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), 0);
        crumbScroll.addView(crumbs);
        crumbScroll.setVisibility(dirMode() ? View.VISIBLE : View.GONE);
        page.addView(crumbScroll, Ui.lp(-1, c.dp(48), 0, 0, 0, c.dp(4)));

        searchBar = buildSearchBar();
        searchBar.setVisibility(View.GONE);
        page.addView(searchBar, Ui.lp(-1, -2));

        content = new FrameLayout(c.a);
        list = new GridView(c.a);
        list.setClipToPadding(false);
        list.setSelector(android.R.color.transparent);
        list.setFastScrollEnabled(true);
        list.setPadding(c.dp(Ui.GUTTER - 4), c.dp(4), c.dp(Ui.GUTTER - 4), c.dp(24));
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> tap(shown.get(i)));
        list.setOnItemLongClickListener((p, v, i, id) -> { Ui.haptic(v, HapticFeedbackConstants.LONG_PRESS); toggle(shown.get(i)); return true; });
        content.addView(list, new FrameLayout.LayoutParams(-1, -1));
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        page.addView(Jobs.chip(c));
        jobsIdle = Jobs.onIdle(() -> { if ((loaderStop == null || apkList) && !loading && (!searching || !recursive)) load(); });   // a background job ended: show its result
        Jobs.listen(jobsIdle);
        bottom = Ui.bottomBar(c);
        page.addView(bottom, Ui.lp(-1, -2));

        applyLayoutMode();
        header();
        load();
        return page;
    }

    // ------------------------------------------------------------ chrome

    private void header() {
        View trailing;
        LinearLayout t = new LinearLayout(c.a);
        if (!sel.isEmpty()) {
            t.addView(Ui.iconButton(c, Icon.Kind.CHECK, Label.SELECT_ALL.text(), this::selectAll));
        } else {
            if (searchStop != null && !searchStop.get()) {
                TextView stop = Ui.button(c, Label.STOP.text(), Ui.Style.GHOST, null);
                stop.setTextSize(14);
                stop.setOnClickListener(v -> stopSearch());
                t.addView(stop, new LinearLayout.LayoutParams(-2, c.dp(48)));
            }
            t.addView(gap(Ui.iconButton(c, Icon.Kind.SEARCH, Label.SEARCH.text(), this::openSearch)));
            t.addView(gap(Ui.iconButton(c, Icon.Kind.MORE, Label.OPTIONS.text(), this::folderMenu)));
        }
        trailing = t;
        t.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        String title = !sel.isEmpty() ? sel.size() + Label.SELECTED.text() : fixedTitle != null ? fixedTitle : folderTitle();
        Header h = new Header(c, title, subtitle(), () -> { if (!onBack()) c.nav.pop(); }, trailing);
        headSlot.removeAllViews();
        headSlot.addView(h.view);
        bottomBar();
        if (dirMode()) crumbs();
    }

    private View gap(View v) { ((LinearLayout.LayoutParams) v.getLayoutParams()).setMarginStart(c.dp(8)); return v; }

    private String folderTitle() {
        Files.Volume v = Files.volumeOf(vols, path);
        return v != null && v.path.equals(path) ? v.label : FileSource.name(path);
    }

    private String subtitle() {
        if (!sel.isEmpty()) { long b = 0; for (FileItem it : shown) if (sel.contains(it.path) && !it.dir) b += it.size; return b > 0 ? Files.size(b) : Label.FOLDERS_SELECTED.text(); }
        if (searching && recursive) return (searchStop != null && !searchStop.get() ? Label.SEARCHING.text() : "") + hits.size() + Label.RESULTS.text();
        if (error != null) return Label.COULD_NOT_READ.text();
        return shown.size() + Label.ITEMS.text() + (readOnly ? Label.READ_ONLY.text() : "") + (loading ? Label.LOADING_SUFFIX.text() : "") + (searching && !query.isEmpty() ? Label.FILTERED.text() : "");
    }

    private void crumbs() {
        crumbs.removeAllViews();
        Files.Volume v = Files.volumeOf(vols, path);
        String root = v != null ? v.path : "/";
        List<String[]> parts = new ArrayList<>();
        parts.add(new String[]{v != null ? v.label : "/", root});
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
            t.setMinHeight(c.dp(48));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setSingleLine(true);
            if (last) t.setBackground(Ui.rounded(c, c.p.primarySoft, 14));
            else { Ui.surface(c, t, c.p.surface2, 14); t.setOnClickListener(x -> navigate(target)); }
            crumbs.addView(t);
            if (!last) crumbs.addView(Ui.icon(c, Icon.Kind.CHEVRON, c.p.muted, 14), Ui.lp(c.dp(14), c.dp(14), c.dp(2), 0, c.dp(2), 0));
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(crumbScroll.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
            ? View.FOCUS_LEFT : View.FOCUS_RIGHT));
    }

    private void bottomBar() {
        bottom.removeAllViews();
        if (!sel.isEmpty()) {
            LinearLayout row = new LinearLayout(c.a);
            boolean packages = apkList;
            if (!packages) row.addView(action(Icon.Kind.COPY, Label.COPY.text(), () -> toClip(false)), new LinearLayout.LayoutParams(0, -2, 1));
            if (!packages && !readOnly) row.addView(action(Icon.Kind.CUT, Label.MOVE.text(), () -> toClip(true)), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(action(Icon.Kind.SHARE, Label.SHARE.text(), () -> Files.share(c, src, selected())), new LinearLayout.LayoutParams(0, -2, 1));
            if (!readOnly) row.addView(action(Icon.Kind.TRASH, Label.DELETE.text(), this::askDelete), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(action(Icon.Kind.MORE, packages ? Label.DETAILS.text() : Label.MORE.text(), this::selectionMenu), new LinearLayout.LayoutParams(0, -2, 1));
            row.setPadding(c.dp(6), c.dp(4), c.dp(6), c.dp(4));
            Ui.surface(c, row, c.p.surface, 22);   // floating action bar over the list
            row.setClickable(false);
            bottom.addView(row);
            bottom.setVisibility(View.VISIBLE);
        } else if (!Files.clip.isEmpty() && !atServerRoot()) {
            String what = Files.clip.size() + Label.ITEMS_PENDING.text() + (Files.clipCut ? Label.TO_MOVE.text() : Label.TO_COPY.text());
            TextView info = Ui.text(c, dirMode() ? what : Label.OPEN_A_FOLDER_TO_PASTE.text(), 13, c.p.muted, 500);
            bottom.addView(info, Ui.lp(-1, -2, c.dp(4), 0, 0, c.dp(8)));
            TextView cancel = Ui.button(c, Label.CANCEL.text(), Ui.Style.GHOST, null);
            cancel.setOnClickListener(v -> { Files.clip.clear(); bottomBar(); });
            if (dirMode() && !readOnly) {
                TextView paste = Ui.button(c, Label.PASTE_HERE.text(), Ui.Style.PRIMARY, Icon.Kind.PASTE);
                paste.setOnClickListener(v -> paste());
                bottom.addView(Ui.pair(c, cancel, paste, Ui.H_GHOST));
            } else bottom.addView(cancel, Ui.lp(-1, c.dp(Ui.H_GHOST)));
            bottom.setVisibility(View.VISIBLE);
        } else bottom.setVisibility(View.GONE);
    }

    private View action(Icon.Kind k, String label, Runnable r) {
        LinearLayout b = new LinearLayout(c.a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, c.dp(8), 0, c.dp(6));
        b.setBackground(Ui.ripple(c, 14));
        b.addView(Ui.icon(c, k, c.p.primary, 22));
        b.addView(Ui.text(c, label, 12, c.p.ink, 500), Ui.lp(-2, -2, 0, c.dp(4), 0, 0));
        b.setClickable(true);
        b.setContentDescription(label);
        b.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); r.run(); });
        return b;
    }

    private void applyLayoutMode() {
        if (grid) { list.setNumColumns(GridView.AUTO_FIT); list.setColumnWidth(c.dp(92)); list.setVerticalSpacing(c.dp(6)); list.setHorizontalSpacing(c.dp(6)); }
        else { list.setNumColumns(1); list.setVerticalSpacing(0); list.setHorizontalSpacing(0); }
        list.setAdapter(adapter);
    }

    // ------------------------------------------------------------ listing

    private void navigate(String to) {
        // Only an explicit breadcrumb jump can take us above the shortcut.
        if (entryRoot != null && !FileSource.within(to, entryRoot)) entryRoot = to;
        if (dirMode() && path != null) scroll.put(path, list.getFirstVisiblePosition());
        closeSearch(false);
        sel.clear();
        items = new ArrayList<>();
        shown.clear();
        adapter.notifyDataSetChanged();
        showState(null);
        path = to;
        Integer back = scroll.remove(to);
        jumpTo = back != null ? back : 0;
        header();
        load();
    }

    private void load() {
        int g = ++gen;
        filterGeneration++;
        String p = path;
        loading = true;
        c.ui.postDelayed(() -> { if (g == gen && loading && items.isEmpty()) showState(Ui.busy(c, loaderStop != null ? Label.SCANNING_STORAGE.text() : Label.LOADING.text(), null)); }, 250);
        c.io.execute(() -> {
            List<FileItem> got; String err = null;
            try {
                got = dirMode() ? src.list(p, first -> c.ui.post(() -> {
                    if (g == gen && loading && items.isEmpty() && (jumpTo == null || jumpTo == 0)) {
                        items = first;
                        error = null;
                        apply();
                    }
                }), () -> g != gen) : loader.apply(c.a);
            }
            catch (IOException | RuntimeException e) { got = new ArrayList<>(); err = e.getMessage() == null ? "" : e.getMessage(); }
            List<FileItem> fg = got; String fe = err;
            c.ui.post(() -> {
                if (g != gen) return;
                loading = false;
                items = fg; error = fe;
                if (fe == null && dirMode() && !"/".equals(p) && c.nav.top() == this)
                    RecentFolders.update(c, RecentFolders.HISTORY, JobStore.key(src), p, true);
                apply();
            });
        });
    }

    /** Filter + sort into {@link #shown} and refresh. */
    private void apply() {
        updateSubSearch();
        int request = ++filterGeneration;
        String q = searching && !recursive ? query : "";
        List<FileItem> base = searching && recursive ? new ArrayList<>(hits) : items;
        boolean showHidden = hidden, ascending = asc;
        int order = sort;
        c.io.execute(() -> {
            if (request != filterGeneration) return;
            List<FileItem> result = filtered(base, q, showHidden, order, ascending);
            c.ui.post(() -> {
                if (request != filterGeneration) return;
                render(result);
            });
        });
    }

    static List<FileItem> filtered(List<FileItem> base, String query, boolean hidden, int sort, boolean asc) {
        List<FileItem> result = new ArrayList<>();
        for (FileItem it : base) {
            if (!hidden && it.hidden()) continue;
            if (query.isEmpty() || Ops.matches(it.name, query)) result.add(it);
        }
        Collator col = Collator.getInstance(Label.locale());
        col.setStrength(Collator.SECONDARY);
        Comparator<FileItem> byName = (a, b) -> col.compare(a.name, b.name);
        Comparator<FileItem> key;
        switch (sort) {
            case 1: key = Comparator.<FileItem>comparingLong(i -> i.modified).thenComparing(byName); break;
            case 2: key = Comparator.<FileItem>comparingLong(i -> i.size).thenComparing(byName); break;
            case 3: key = Comparator.<FileItem, String>comparing(i -> Files.ext(i.name)).thenComparing(byName); break;
            default: key = byName;
        }
        if (!asc) key = key.reversed();
        Comparator<FileItem> dirsFirst = (a, b) -> Boolean.compare(b.dir, a.dir);
        result.sort(dirsFirst.thenComparing(key).thenComparing(i -> i.path));
        return result;
    }

    private void render(List<FileItem> result) {
        shown.clear();
        shown.addAll(result);
        if (!sel.isEmpty()) sel.retainAll(new java.util.HashSet<>(pathsOf(shown)));
        adapter.notifyDataSetChanged();
        if (error != null && shown.isEmpty() && src instanceof SafSource) {
            showState(Ui.state(c, Icon.Kind.FOLDER, Label.CANNOT_READ_FOLDER.text(),
                Label.THE_FOLDER_MAY_HAVE_MOVED_OR.text(),
                Label.BACK_TO_HOME.text(), c.nav::pop));
        } else if (error != null && shown.isEmpty()) showState(!(src instanceof SmbSource) ? Ui.state(c, Icon.Kind.FOLDER, Label.CANNOT_READ_FOLDER.text(), Label.THIS_FOLDER_IS_UNAVAILABLE_OR_NO.text(), null, null)
            : Ui.state(c, Icon.Kind.NETSCAN, Label.SERVER_UNREACHABLE.text(), error.isEmpty() ? Label.CONNECTION_FAILED.text() : error, Label.RETRY.text(), this::load));
        else if (shown.isEmpty() && !(searching && recursive && searchStop != null && !searchStop.get())) {
            boolean filtering = searching && !query.isEmpty();   // an empty folder stays "empty" while nothing is typed
            showState(Ui.state(c, filtering ? Icon.Kind.SEARCH : Icon.Kind.FOLDER, filtering ? Label.NO_RESULTS.text() : apkList ? Label.NO_APKS_FOUND.text() : Label.EMPTY_FOLDER.text(),
                filtering ? Label.NO_MATCHING_FILES.text() : apkList ? Label.NO_APK_FILES_IN_ACCESSIBLE_FOLDERS.text() : hidden || items.isEmpty() ? null : Label.HIDDEN_FILES_AVAILABLE_GO_TO_OPTIONS.text(), null, null));
        } else showState(null);
        if (!loading && jumpTo != null) { list.setSelection(jumpTo); jumpTo = null; }
        updateSubSearch();
        header();
    }

    private void showState(View v) {
        while (content.getChildCount() > 1) content.removeViewAt(1);
        list.setVisibility(v == null ? View.VISIBLE : View.INVISIBLE);
        if (v != null) content.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    private static List<String> pathsOf(List<FileItem> l) { List<String> o = new ArrayList<>(); for (FileItem i : l) o.add(i.path); return o; }

    // ------------------------------------------------------------ taps and selection

    private void tap(FileItem it) {
        if (!sel.isEmpty()) { toggle(it); return; }
        if (it.dir) {
            if (dirMode()) navigate(it.path); else c.nav.push(new BrowserScreen(src, it.path, rootLabel));
            return;
        }
        Files.open(c, src, it, shown);
    }

    private void toggle(FileItem it) {
        if (atServerRoot()) { Files.toast(c, Label.OPEN_A_SHARE_TO_SELECT_ITS.text()); return; }
        if (!sel.remove(it.path)) sel.add(it.path);
        adapter.notifyDataSetChanged();
        header();
    }

    private void selectAll() {
        boolean all = sel.size() == shown.size();
        sel.clear();
        if (!all) for (FileItem it : shown) sel.add(it.path);   // a second tap clears the selection
        adapter.notifyDataSetChanged();
        header();
    }

    private List<FileItem> selected() { List<FileItem> o = new ArrayList<>(); for (FileItem it : shown) if (sel.contains(it.path)) o.add(it); return o; }

    @Override public boolean onBack() {
        if (!sel.isEmpty()) { sel.clear(); adapter.notifyDataSetChanged(); header(); return true; }
        if (searching) { closeSearch(true); return true; }
        if (!dirMode() || path.equals(entryRoot)) return false;
        Files.Volume v = Files.volumeOf(vols, path);
        if (v == null || v.path.equals(path) || path.equals("/")) return false;
        navigate(FileSource.parent(path));
        return true;
    }

    @Override public void onReturn() { if (loaderStop == null && (!searching || !recursive)) load(); }

    @Override public void onResume() {
        if (src instanceof SafSource) {
            readOnly = !((SafSource) src).writable();
            header();
        }
        if (loaderStop == null && (!searching || !recursive)) load();
    }

    @Override public void onDestroy() {
        Jobs.unlisten(jobsIdle);
        gen++;
        filterGeneration++;
        if (searchStop != null) searchStop.set(true);
        searchStop = null;
        if (loaderStop != null) loaderStop.set(true);
    }

    // ------------------------------------------------------------ menus

    private void folderMenu() {
        List<String> labels = new ArrayList<>(); List<Icon.Kind> icons = new ArrayList<>(); List<Runnable> acts = new ArrayList<>();
        if (apkList || src instanceof SmbSource) {
            labels.add(Label.REFRESH.text()); icons.add(Icon.Kind.REFRESH); acts.add(this::load);
        }
        if (dirMode() && !atServerRoot() && !readOnly) { labels.add(Label.NEW.text()); icons.add(Icon.Kind.PLUS); acts.add(this::newMenu); }
        labels.add(Label.SORT_AND_VIEW.text()); icons.add(Icon.Kind.SETTINGS); acts.add(this::viewMenu);
        if (dirMode() && !atServerRoot() && !"/".equals(path)) favoriteAction(path, labels, icons, acts);
        Sheet.menu(c, null, labels.toArray(new String[0]), icons.toArray(new Icon.Kind[0]), k -> acts.get(k).run());
    }

    private void favoriteAction(String folder, List<String> labels, List<Icon.Kind> icons, List<Runnable> acts) {
        boolean marked = RecentFolders.favorite(c, src, folder);
        labels.add(marked ? Label.REMOVE_FROM_FAVORITES.text() : Label.ADD_TO_FAVORITES.text());
        icons.add(Icon.Kind.STAR);
        acts.add(() -> {
            if (local()) Files.setBookmark(c.a, folder, !marked);
            else RecentFolders.update(c, RecentFolders.FAVORITES, JobStore.key(src), folder, !marked);
            Files.toast(c, marked ? Label.REMOVED_FROM_FAVORITES.text() : Label.ADDED_TO_FAVORITES.text());
        });
    }

    private void newMenu() {
        Sheet.menu(c, Label.NEW_TITLE.text(), new String[]{Label.FOLDER.text(), Label.EMPTY_TEXT_FILE.text()}, new Icon.Kind[]{Icon.Kind.FOLDER, Icon.Kind.DOC}, k -> { if (k == 0) newFolder(); else newTextFile(); });
    }

    /** Sort key, direction, list/grid and hidden files in one sheet. */
    private void viewMenu() {
        Sheet s = new Sheet(c, Label.SORT_AND_VIEW.text());
        for (int i = 0; i < SORTS.length; i++) {
            final int k = i;
            s.row(SORTS[i], i == sort ? Icon.Kind.CHECK : null, false, () -> { sort = k; saveSort(); apply(); });
        }
        s.toggle(Label.DESCENDING.text(), !asc, v -> { asc = !v; saveSort(); apply(); });
        s.body.addView(Ui.segmented(c, new String[]{Label.LIST.text(), Label.GRID.text()}, new Icon.Kind[]{Icon.Kind.LIST, Icon.Kind.GRID}, grid ? 1 : 0, k -> {
            grid = k == 1;
            Files.prefs(c.a).edit().putBoolean("grid", grid).apply();
            applyLayoutMode();
            s.dismiss();
        }), Ui.lp(-1, c.dp(48), 0, c.dp(8), 0, c.dp(4)));
        s.toggle(Label.SHOW_HIDDEN_FILES.text(), hidden, v -> { hidden = v; Files.prefs(c.a).edit().putBoolean("hidden", hidden).apply(); if (apkList) load(); else apply(); });
        s.show();
    }

    private void saveSort() { if (loaderStop != null) return; Files.prefs(c.a).edit().putInt("sort", sort).putBoolean("asc", asc).apply(); }

    private void selectionMenu() {
        List<FileItem> s = selected();
        if (s.isEmpty()) return;
        if (apkList) {
            if (s.size() != 1) { properties(s); return; }
            Sheet menu = new Sheet(c, s.get(0).name);
            menu.row(Label.OPEN_WITH.text(), Icon.Kind.LINK, false, () -> Files.openWith(c, src, s.get(0)));
            menu.row(Label.PROPERTIES.text(), Icon.Kind.SETTINGS, false, () -> properties(s));
            menu.show();
            return;
        }
        boolean one = s.size() == 1;
        FileItem f = s.get(0);
        List<String> labels = new ArrayList<>(); List<Icon.Kind> icons = new ArrayList<>(); List<Runnable> acts = new ArrayList<>();
        labels.add(Label.COPY_TO_FOLDER.text()); icons.add(Icon.Kind.COPY); acts.add(() -> transferTo(s, false));
        if (!readOnly) {
            labels.add(Label.MOVE_TO_FOLDER.text()); icons.add(Icon.Kind.CUT); acts.add(() -> transferTo(s, true));
        }
        if (!readOnly) {
            labels.add(Label.RENAME.text());
            icons.add(Icon.Kind.DOC);
            acts.add(() -> { if (one) rename(f); else renameMany(s); });
        }
        if (one && !f.dir && (Files.ext(f.name).equals("docx") || Files.ext(f.name).equals("xlsx"))) {
            labels.add(Label.TEXT_PREVIEW.text()); icons.add(Icon.Kind.DOC);
            acts.add(() -> c.nav.push(new PreviewScreen(src, f, false)));
        }
        if (one && !f.dir) { labels.add(Label.OPEN_WITH.text()); icons.add(Icon.Kind.LINK); acts.add(() -> Files.openWith(c, src, f)); }
        if (!readOnly) { labels.add(Label.COMPRESS_ZIP.text()); icons.add(Icon.Kind.LAYERS); acts.add(() -> zip(s)); }
        if (one && !f.dir && !readOnly && Files.isZip(f.name)) {
            labels.add(Label.EXTRACT_HERE.text()); icons.add(Icon.Kind.DOWNLOAD); acts.add(() -> extract(f, FileSource.parent(f.path)));
            if (local()) {
                labels.add(Label.EXTRACT_TO_ANOTHER_FOLDER.text()); icons.add(Icon.Kind.FOLDER);
                acts.add(() -> c.nav.push(new FolderPicker(Label.EXTRACT_TO.text(), Label.EXTRACT_HERE.text(), FileSource.parent(f.path), d -> extract(f, d))));
            }
        }
        if (one && f.dir) favoriteAction(f.path, labels, icons, acts);
        if (!dirMode() || (searching && recursive)) { labels.add(Label.OPEN_CONTAINING_FOLDER.text()); icons.add(Icon.Kind.FOLDER); acts.add(() -> openParent(f)); }
        labels.add(Label.PROPERTIES.text()); icons.add(Icon.Kind.SETTINGS); acts.add(() -> properties(s));
        Sheet.menu(c, one ? f.name : s.size() + Label.ITEMS.text(), labels.toArray(new String[0]), icons.toArray(new Icon.Kind[0]), k -> acts.get(k).run());
    }

    private void openParent(FileItem f) {
        String dir = FileSource.parent(f.path);
        sel.clear();
        if (dirMode()) navigate(dir); else { header(); c.nav.push(new BrowserScreen(src, dir, rootLabel)); }
    }

    // ------------------------------------------------------------ operations

    private String workDir() { return dirMode() ? path : FileSource.parent(selected().get(0).path); }

    private void done() { sel.clear(); closeSearch(false); header(); load(); }

    private void transferTo(List<FileItem> items, boolean move) {
        List<String> paths = pathsOf(items);
        c.nav.push(new FolderPicker(Label.DESTINATION_FOLDER.text(), move ? Label.MOVE.text() : Label.COPY.text(), LocalSource.INSTANCE, null,
            (dst, dir) -> Jobs.run(c, new JobStore.Task(move ? JobStore.Kind.MOVE : JobStore.Kind.COPY,
                src, paths, dst, dir), this::done)).summary(paths.size() + Label.ITEMS.text()));
    }

    private void toClip(boolean cut) {
        Files.clip.clear();
        Files.clip.addAll(pathsOf(selected()));
        Files.clipCut = cut;
        Files.clipSrc = src;
        sel.clear();
        adapter.notifyDataSetChanged();
        header();
        Files.toast(c, Label.TAP_PASTE_IN_THE_DESTINATION_FOLDER.text());
    }

    private void paste() {
        Paste.run(c, src, path, this::done);
        bottomBar();
    }

    private List<android.net.Uri> trashed = Collections.emptyList();

    private void askDelete() { askDelete(selected(), true); }

    private void askDelete(List<FileItem> choice, boolean fromSelection) {
        List<String> what = pathsOf(choice);
        if (what.isEmpty()) return;
        LinkedHashSet<String> folders = new LinkedHashSet<>();
        for (String file : what) folders.add(where(FileSource.parent(file)));
        String location = what.size() + Label.ITEMS_SEPARATOR.text() + (what.size() == 1 ? FileSource.name(what.get(0)) + "\n" : "")
            + Label.LOCATION.text() + String.join("\n", folders);
        Runnable permanent = () -> Sheet.confirm(c, Label.DELETE_PERMANENTLY.text(), location + Label.THIS_CANNOT_BE_UNDONE.text(), Label.DELETE.text(), true,
            () -> Jobs.run(c, new JobStore.Task(JobStore.Kind.DELETE, src, what, src, null), this::done));
        if (android.os.Build.VERSION.SDK_INT < 30 || !local() || choice.stream().anyMatch(f -> f.dir)) {
            permanent.run();
            return;
        }
        c.io.execute(() -> {
            List<android.net.Uri> media = MediaTrash.lookup(c.a.getContentResolver(), what);
            c.ui.post(() -> {
                if (c.nav.top() != this || (fromSelection && !sel.equals(new LinkedHashSet<>(what)))) return;
                if (media.isEmpty()) { permanent.run(); return; }
                Sheet sheet = new Sheet(c, Label.REMOVE_FILES.text());
                sheet.text(location);
                sheet.row(Label.MOVE_TO_TRASH.text(), Icon.Kind.TRASH, false, () -> {
                    trashed = media;
                    MediaTrash.request(c, media, true);
                });
                sheet.row(Label.DELETE_PERMANENTLY_ACTION.text(), Icon.Kind.TRASH, true, permanent);
                sheet.show();
            });
        });
    }

    @Override public void onActivityResult(int request, int result, android.content.Intent data) {
        if (android.os.Build.VERSION.SDK_INT < 30 || result != android.app.Activity.RESULT_OK) return;
        if (request != MediaTrash.TRASH && request != MediaTrash.RESTORE) return;
        done();
        if (request == MediaTrash.TRASH && !trashed.isEmpty()) {
            List<android.net.Uri> items = trashed;
            Sheet undo = new Sheet(c, Label.MOVED_TO_TRASH.text());
            undo.row(Label.UNDO.text(), Icon.Kind.REFRESH, false, () -> MediaTrash.request(c, items, false));
            undo.show();
        }
        trashed = Collections.emptyList();
    }

    private interface NetCall { String run() throws IOException; }

    /**
     * Runs a small file-system step that answers with an error text (null = done). On the phone it runs right here, so the
     * sheet can show the error; on a network source it runs off the UI thread and a failure is shown as a toast.
     * @return the error for the sheet, or null (also when the step was handed to the background)
     */
    private String step(NetCall call, String fail, Runnable ok) {
        if (local()) {
            String err;
            try { err = call.run(); } catch (IOException e) { err = fail; }
            if (err == null) ok.run();
            return err;
        }
        c.io.execute(() -> {
            String err;
            try { err = call.run(); } catch (IOException e) { err = fail + ": " + e.getMessage(); }
            String fe = err;
            c.ui.post(() -> { if (fe != null) Files.toast(c, fe); else ok.run(); });
        });
        return null;
    }

    private void renameMany(List<FileItem> batch) {
        Sheet.input(c, Label.NUMBERED_NAMES.text(), "", Label.RENAME.text(), base -> {
            String error = Ops.badName(base);
            if (error != null) return error;
            List<String> targets = BatchRename.targets(batch, base);
            String preview = FileSource.name(targets.get(0)) + " … " + FileSource.name(targets.get(targets.size() - 1));
            Sheet.confirm(c, batch.size() + Label.ITEMS.text(), preview, Label.RENAME.text(), false, () -> {
                c.io.execute(() -> {
                    List<String> changed = new ArrayList<>();
                    boolean success = BatchRename.run(src, batch, targets, changed);
                    Files.rescan(c.a, Paste.localOnly(src, changed));
                    c.ui.post(() -> {
                        if (c.nav.top() != this) return;
                        done();
                        if (!success) Files.toast(c, Label.RENAME_FAILED.text() + " (" + changed.size() / 2 + "/" + batch.size() + ")");
                    });
                });
            });
            return null;
        });
    }

    private void rename(FileItem f) {
        Sheet.input(c, Label.RENAME.text(), f.name, Label.SAVE.text(), name -> {
            String bad = Ops.badName(name);
            if (bad != null) return bad;
            if (name.equals(f.name)) return null;
            String to = FileSource.child(FileSource.parent(f.path), name);
            return step(() -> Ops.rename(src, f.path, to) ? null : Label.AN_ITEM_WITH_THIS_NAME_ALREADY.text(), Label.RENAME_FAILED.text(), () -> {
                List<String> changed = new ArrayList<>(); changed.add(f.path); changed.add(to);
                Files.rescan(c.a, Paste.localOnly(src, changed));
                done();
            });
        });
    }

    private void newFolder() {
        Sheet.input(c, Label.NEW_FOLDER.text(), Label.NEW_FOLDER.text(), Label.CREATE.text(), name -> {
            String bad = Ops.badName(name);
            if (bad != null) return bad;
            String to = FileSource.child(path, name);
            return step(() -> {
                if (src.stat(to) != null) return Label.AN_ITEM_WITH_THIS_NAME_ALREADY.text();
                src.mkdir(to);
                return null;
            }, Label.CANNOT_CREATE_FOLDER.text(), this::load);
        });
    }

    private void newTextFile() {
        unique(path, Label.NEW_TEXT_TXT.text(), name -> {
            String to = FileSource.child(path, name);
            step(() -> { src.openWrite(to).close(); return null; }, Label.CANNOT_CREATE_FILE.text(), () -> { Files.rescan(c.a, Paste.localOnly(src, Collections.singletonList(to))); load(); });
        });
    }

    private void zip(List<FileItem> s) {
        String dir = workDir();
        String base = s.size() == 1 ? s.get(0).name.replaceFirst("\\.[^.]+$", "") : (dirMode() ? folderTitle() : Label.ARCHIVE.text());
        List<String> what = pathsOf(s);
        unique(dir, base + ".zip", suggestion -> Sheet.input(c, Label.COMPRESS_AS_ZIP.text(), suggestion, Label.COMPRESS.text(), name -> {
            String n = name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip";
            String bad = Ops.badName(n);
            if (bad != null) return bad;
            String to = FileSource.child(dir, n);
            if (local()) { try { if (src.stat(to) != null) return Label.A_FILE_WITH_THIS_NAME_ALREADY.text(); } catch (IOException e) { return Label.CANNOT_READ_FOLDER.text(); } }
            // network: the final rename refuses an existing name, so nothing is overwritten
            Jobs.run(c, new JobStore.Task(JobStore.Kind.ZIP, src, what, src, to), this::done);
            return null;
        }));
    }

    /** {@link Ops#uniqueName} off the UI thread for network sources; {@code then} gets the name (or {@code name} on errors) on the UI thread. */
    private void unique(String dir, String name, java.util.function.Consumer<String> then) {
        c.io.execute(() -> {
            String u;
            try { u = Ops.uniqueName(src, dir, name); } catch (IOException e) { u = name; }
            String fu = u;
            c.ui.post(() -> { if (c.nav.top() == this) then.accept(fu); });
        });
    }

    /** Unzips {@code f} into a new folder inside {@code dir}. */
    private void extract(FileItem f, String dir) {
        unique(dir, f.name.replaceFirst("(?i)\\.zip$", ""), name -> {
            String target = FileSource.child(dir, name);
            Jobs.run(c, new JobStore.Task(JobStore.Kind.UNZIP, src, Collections.singletonList(f.path), src, target), () -> {
                sel.clear();
                if (dirMode() && path.equals(dir)) navigate(target); else { header(); load(); }
            });
        });
    }

    private void properties(List<FileItem> s) {
        Sheet sh = new Sheet(c, s.size() == 1 ? s.get(0).name : s.size() + Label.ITEMS.text());
        FileItem f = s.get(0);
        boolean anyDir = false; long bytes = 0;
        for (FileItem it : s) { anyDir |= it.dir; bytes += it.size; }
        StringBuilder b = new StringBuilder();
        if (s.size() == 1) {
            b.append(Label.TYPE_PREFIX.text()).append(f.dir ? Label.FOLDER.text() : Files.mime(f.name)).append('\n');
            b.append(Label.LOCATION.text()).append(where(FileSource.parent(f.path))).append('\n');
            b.append(Label.MODIFIED.text()).append(Files.date(f.modified)).append('\n');
        } else b.append(Label.LOCATION.text()).append(where(FileSource.parent(f.path))).append('\n');
        String head = b.toString();
        TextView t = sh.text(head + Label.SIZE_PREFIX.text() + (anyDir ? Label.CALCULATING.text() : Files.size(bytes) + " (" + bytes + Label.BYTES.text()));
        t.setTextIsSelectable(true);
        AtomicBoolean stop = new AtomicBoolean();
        sh.d.setOnDismissListener(d -> stop.set(true));
        if (anyDir) {
            List<String> what = pathsOf(s);
            c.io.execute(() -> {
                long[] tot = new long[3];
                try {
                    for (String p : what) { long[] m = Ops.measure(src, p, stop::get); for (int i = 0; i < 3; i++) tot[i] += m[i]; }
                } catch (IOException e) { return; }
                String txt = head + Label.SIZE_PREFIX.text() + Files.size(tot[0]) + " (" + tot[0] + Label.BYTES_CONTENTS.text() + tot[1] + Label.FILES.text() + Math.max(0, tot[2] - countDirs(s)) + Label.FOLDERS.text();
                c.ui.post(() -> { if (!stop.get()) t.setText(txt); });
            });
        }
        String full = where(s.size() == 1 ? f.path : FileSource.parent(f.path));
        sh.row(Label.COPY_PATH.text(), Icon.Kind.COPY, false, () -> {
            ((ClipboardManager) c.a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("yol", full));
            Files.toast(c, Label.PATH_COPIED.text());
        });
        sh.show();
    }

    private String where(String p) {
        return src instanceof SmbSource ? "smb://" + ((SmbSource) src).server.host + (p.equals("/") ? "" : p)
            : src instanceof SafSource ? rootLabel + p : p;
    }

    private static int countDirs(List<FileItem> s) { int n = 0; for (FileItem it : s) if (it.dir) n++; return n; }

    // ------------------------------------------------------------ search

    private LinearLayout buildSearchBar() {
        LinearLayout bar = new LinearLayout(c.a);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(c.dp(Ui.GUTTER), 0, c.dp(Ui.GUTTER), c.dp(6));
        EditText e = Ui.input(c, Label.SEARCH_THIS_FOLDER.text(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        bar.addView(e, Ui.lp(-1, -2));
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                if (recursive) { recursive = false; stopSearch(); hits.clear(); }   // typing goes back to the live filter
                apply();
            }
        });
        e.setOnEditorActionListener((v, id, ev) -> { hideKeyboard(v); return true; });
        subSearch = new LinearLayout(c.a);
        subSearch.setGravity(Gravity.CENTER_VERTICAL);
        subSearch.setPadding(c.dp(12), 0, c.dp(12), 0);
        subSearch.setBackground(Ui.ripple(c, 14));
        subSearch.setClickable(true);
        subSearch.addView(Ui.icon(c, Icon.Kind.SEARCH, c.p.primary, 20), new LinearLayout.LayoutParams(c.dp(20), c.dp(20)));
        TextView lab = Ui.text(c, "", 15, c.p.ink, 600);
        lab.setSingleLine(true); lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subSearch.addView(lab, Ui.lp(0, -2, c.dp(12), 0, 0, 0));
        ((LinearLayout.LayoutParams) lab.getLayoutParams()).weight = 1;
        subSearch.setOnClickListener(v -> { hideKeyboard(v); recursive = true; runSearch(); });
        subSearch.setVisibility(View.GONE);
        bar.addView(subSearch, Ui.lp(-1, c.dp(48), 0, c.dp(4), 0, 0));
        bar.setTag(e);
        return bar;
    }

    /** The row under the search field that starts the sub-folder search for the typed text. */
    private void updateSubSearch() {
        if (subSearch == null) return;
        boolean on = searching && dirMode() && !recursive && !query.isEmpty();
        subSearch.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) ((TextView) subSearch.getChildAt(1)).setText(Label.SEARCH_SUBFOLDERS.text() + query + "”");
    }

    private void openSearch() {
        if (searching) return;
        searching = true;
        searchBar.setVisibility(View.VISIBLE);
        EditText e = (EditText) searchBar.getTag();
        e.setHint(dirMode() ? Label.SEARCH_THIS_FOLDER.text() : Label.SEARCH_LIST.text());
        e.requestFocus();
        android.view.inputmethod.InputMethodManager im = c.a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (im != null) im.showSoftInput(e, 0);
        apply();
    }

    private void closeSearch(boolean refresh) {
        if (!searching) return;
        stopSearch();
        searching = false; recursive = false; query = ""; hits.clear();
        EditText e = (EditText) searchBar.getTag();
        e.setText("");
        hideKeyboard(e);
        searchBar.setVisibility(View.GONE);
        if (refresh) apply();
    }

    private void hideKeyboard(View v) {
        android.view.inputmethod.InputMethodManager im = c.a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void runSearch() {
        stopSearch();
        hits.clear();
        if (query.isEmpty()) { apply(); return; }
        AtomicBoolean stop = new AtomicBoolean();
        searchStop = stop;
        String q = query, dir = path;
        boolean hid = hidden;
        List<FileItem> buf = new ArrayList<>();
        long[] lastPost = {0};
        int[] count = {0};
        Runnable flush = () -> {
            if (stop.get() && searchStop != stop) return;
            synchronized (buf) { hits.addAll(buf); buf.clear(); }
            apply();
        };
        apply();
        c.io.execute(() -> {
            Ops.search(src, dir, q, true, hid, it -> {
                count[0]++;
                synchronized (buf) { buf.add(it); }
                long now = System.currentTimeMillis();
                if (now - lastPost[0] > 300) { lastPost[0] = now; c.ui.post(flush); }
            }, () -> stop.get() || count[0] >= 5000);
            c.ui.post(() -> {
                if (searchStop != stop) return;
                stop.set(true);
                flush.run();
            });
        });
    }

    private void stopSearch() {
        if (searchStop != null) searchStop.set(true);
        searchStop = null;
        header();
    }

    // ------------------------------------------------------------ rows / cells

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public boolean hasStableIds() { return true; }
        @Override public long getItemId(int i) {
            String key = shown.get(i).path;
            long id = 1;
            for (int j = 0; j < key.length(); j++) id = 1000003 * id + key.charAt(j);
            return id;
        }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return grid ? 1 : 0; }
        @Override public View getView(int i, View v, ViewGroup parent) {
            Item h = v instanceof Item && ((Item) v).grid == grid ? (Item) v : new Item(grid);
            h.bind(shown.get(i));
            return h;
        }
    }

    /** One entry: a row (list) or a tile (grid). */
    private final class Item extends LinearLayout {
        final boolean grid;
        final FrameLayout badge;
        final ImageView icon, thumb;
        final TextView name, sub;

        Item(boolean grid) {
            super(c.a);
            this.grid = grid;
            setOrientation(grid ? VERTICAL : HORIZONTAL);
            setGravity(grid ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
            setPadding(c.dp(grid ? 6 : 10), c.dp(grid ? 4 : 8), c.dp(grid ? 6 : 10), c.dp(grid ? 4 : 8));
            badge = new FrameLayout(c.a);
            icon = new ImageView(c.a);
            thumb = new ImageView(c.a);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setClipToOutline(true);
            int s = grid ? 72 : 40;
            badge.addView(icon, new FrameLayout.LayoutParams(c.dp(grid ? 34 : 22), c.dp(grid ? 34 : 22), Gravity.CENTER));
            badge.addView(thumb, new FrameLayout.LayoutParams(-1, -1));
            badge.setClipToOutline(true);
            addView(badge, new LayoutParams(c.dp(s), c.dp(s)));
            LinearLayout txt = new LinearLayout(c.a);
            txt.setOrientation(VERTICAL);
            name = Ui.text(c, "", grid ? 13 : 15, c.p.ink, 600);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            if (grid) { name.setMaxLines(2); name.setGravity(Gravity.CENTER); } else name.setSingleLine(true);
            txt.addView(name, new LayoutParams(-1, -2));
            sub = Ui.text(c, "", 12, c.p.muted, 400);
            sub.setSingleLine(true); sub.setEllipsize(android.text.TextUtils.TruncateAt.START);
            if (grid) sub.setVisibility(GONE);
            txt.addView(sub, Ui.lp(-1, -2, 0, c.dp(3), 0, 0));
            LayoutParams tl = grid ? new LayoutParams(-1, -2) : new LayoutParams(0, -2, 1);
            if (grid) tl.topMargin = c.dp(6); else tl.setMarginStart(c.dp(14));
            addView(txt, tl);
        }

        void bind(FileItem it) {
            boolean on = sel.contains(it.path);
            setSelected(on);
            setBackground(on ? Ui.rounded(c, c.p.primarySoft, 16) : Ui.ripple(c, 16));
            Palette.Tone t = Files.tone(c.p, it);
            badge.setBackground(on ? Ui.rounded(c, c.p.primary, grid ? 18 : 14) : Ui.rounded(c, t != null ? t.soft : c.p.surface2, grid ? 18 : 14));
            icon.setImageDrawable(new Icon(on ? Icon.Kind.CHECK : Files.icon(it), on ? c.p.onPrimary : t != null ? t.onSoft : c.p.muted));
            icon.setVisibility(VISIBLE);
            name.setText(it.name);
            name.setAlpha(it.hidden() ? 0.6f : 1f);
            String where = !dirMode() || (searching && recursive) ? shortPath(FileSource.parent(it.path)) : null;
            String meta = it.dir ? Files.date(it.modified) : Files.size(it.size) + " · " + Files.date(it.modified);
            sub.setText(where == null ? meta : loaderStop != null ? where + " · " + Files.size(it.size) : where);   // big files: path, then size (start is ellipsized)
            thumb.setImageDrawable(null);
            thumb.setTag(null);
            if (!on && Files.thumbable(it)) {
                int px = c.dp(grid ? 72 : 40);
                if (local()) Thumbs.load(thumb, it, px, () -> icon.setVisibility(INVISIBLE));
                else Thumbs.remote(thumb, src, it, px,
                    () -> icon.setVisibility(INVISIBLE));
            }
        }
    }

    private String shortPath(String p) {
        Files.Volume v = Files.volumeOf(vols, p);
        return v == null ? p : v.label + p.substring(v.path.length());
    }
}
