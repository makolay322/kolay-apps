package io.github.makolay322.toolbox.updater;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure selection logic for the site results (kept free of Android classes so it can be unit tested). */
public final class Picks {
    private Picks() {}

    /** One row of an APKMirror release page. */
    public static final class Variant {
        public final String href, badge, arch, dpi;
        public Variant(String href, String badge, String arch, String dpi) {
            this.href = href == null ? "" : href;
            this.badge = badge == null ? "" : badge;
            this.arch = arch == null ? "" : arch;
            this.dpi = dpi == null ? "" : dpi;
        }
    }

    /** Prefers a plain APK over a bundle, this phone's architecture (or universal), and nodpi. Null when nothing fits. */
    public static String pickVariant(List<Variant> rows, String[] abis) {
        if (rows == null) return null;
        String best = null; int bestScore = Integer.MIN_VALUE;
        for (Variant o : rows) {
            if (o == null) continue;
            String arch = o.arch.toLowerCase(Locale.ROOT);
            String dpi = o.dpi.toLowerCase(Locale.ROOT);
            int s = 0;
            if (o.badge.toUpperCase(Locale.ROOT).contains("BUNDLE")) s -= 4;
            if (arch.contains("universal") || arch.contains("noarch")) s += 2;
            else if (abis.length > 0 && arch.contains(abis[0])) s += 3;
            else {
                boolean any = false;
                for (String abi : abis) if (arch.contains(abi)) any = true;
                if (!any && !arch.isEmpty()) continue;   // a build for another processor
            }
            if (dpi.contains("nodpi")) s += 1;
            if (s > bestScore) { bestScore = s; best = o.href; }
        }
        return best == null || best.isEmpty() ? null : best;
    }

    /**
     * Groups APKMirror search results by app (/apk/developer/app/) and keeps each app's newest release that is not a test
     * build (unless the installed version is itself a test build). Input and output items are {title, href}.
     */
    public static List<String[]> selectReleases(List<String[]> results, boolean wantsBeta) {
        Map<String, String[]> byApp = new LinkedHashMap<>();
        for (String[] r : results) {
            String t = r[0], h = r[1];
            String path;
            try { path = URI.create(h).getPath(); } catch (RuntimeException e) { continue; }
            String[] seg = path == null ? new String[0] : path.split("/");
            if (seg.length < 5) continue;
            String app = seg[2] + "/" + seg[3];
            if (byApp.containsKey(app) || (!wantsBeta && Ver.isPre(t))) continue;
            byApp.put(app, new String[]{t, h});
        }
        return new ArrayList<>(byApp.values());
    }
}
