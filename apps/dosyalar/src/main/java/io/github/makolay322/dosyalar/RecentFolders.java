package io.github.makolay322.dosyalar;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Keep only the last six destinations. Server keys are opaque IDs, as in the operation queue. */
final class RecentFolders {
    private static final String KEY = "recentFolders";
    static final String FAVORITES = "favoriteFolders", HISTORY = "visitedFolders";
    final String source, path;

    private RecentFolders(String source, String path) {
        this.source = source;
        this.path = path;
    }

    static List<RecentFolders> read(Ctx c) { return read(c, KEY); }

    static List<RecentFolders> read(Ctx c, String list) {
        List<RecentFolders> out = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(Files.prefs(c.a).getString(list, "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONArray pair = entries.getJSONArray(i);
                out.add(new RecentFolders(pair.getString(0), pair.getString(1)));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    static void remember(Ctx c, FileSource source, String path) {
        update(c, KEY, JobStore.key(source), path, true);
    }

    static boolean favorite(Ctx c, FileSource source, String path) {
        if (source == LocalSource.INSTANCE) return Files.bookmarks(c.a).contains(path);
        String key = JobStore.key(source);
        for (RecentFolders entry : read(c, FAVORITES))
            if (entry.source.equals(key) && entry.path.equals(path)) return true;
        return false;
    }

    static void update(Ctx c, String list, String key, String path, boolean add) {
        JSONArray entries = new JSONArray();
        if (add) entries.put(new JSONArray().put(key).put(path));
        for (RecentFolders old : read(c, list)) {
            if (key.equals(old.source) && path.equals(old.path)) continue;
            entries.put(new JSONArray().put(old.source).put(old.path));
            if (!list.equals(FAVORITES) && entries.length() >= 6) break;
        }
        Files.prefs(c.a).edit().putString(list, entries.toString()).apply();
    }
}
