package io.github.makolay322.dosyalar;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Keep only the last six destinations. Server keys are opaque IDs, as in the operation queue. */
final class RecentFolders {
    private static final String KEY = "recentFolders";
    final String source, path;

    private RecentFolders(String source, String path) {
        this.source = source;
        this.path = path;
    }

    static List<RecentFolders> read(Ctx c) {
        List<RecentFolders> out = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(Files.prefs(c.a).getString(KEY, "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONArray pair = entries.getJSONArray(i);
                out.add(new RecentFolders(pair.getString(0), pair.getString(1)));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    static void remember(Ctx c, FileSource source, String path) {
        String key = JobStore.key(source);
        JSONArray entries = new JSONArray().put(new JSONArray().put(key).put(path));
        for (RecentFolders old : read(c)) {
            if (key.equals(old.source) && path.equals(old.path)) continue;
            entries.put(new JSONArray().put(old.source).put(old.path));
            if (entries.length() >= 6) break;
        }
        Files.prefs(c.a).edit().putString(KEY, entries.toString()).apply();
    }
}
