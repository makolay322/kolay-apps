package io.github.makolay322.toolbox.updater;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Version strings: cleaning and comparing. Pure Java, no Android classes. */
public final class Ver {
    private Ver() {}

    private static final Pattern DOTTED = Pattern.compile("\\d+(?:\\.\\d+)+");
    private static final Pattern NUM = Pattern.compile("\\d+(?:\\.\\d+)+(?:[-_.]?[A-Za-z]*\\d*)?|\\d+");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern PRE = Pattern.compile(".*\\b(beta|alpha|canary|dev|nightly)\\b.*");

    /** "V 11.2.0 (Premium)" gives "11.2.0"; prefers a dotted number. */
    public static String clean(String s) {
        if (s == null) return "";
        Matcher m = DOTTED.matcher(s);
        if (m.find()) return m.group();
        m = NUM.matcher(s);
        return m.find() ? m.group() : "";
    }

    /** "Telegram 13.1.1" gives "13.1.1": the last dotted number in a release title. */
    public static String fromTitle(String t) {
        Matcher m = DOTTED.matcher(t == null ? "" : t);
        String last = "";
        while (m.find()) last = m.group();
        return last.isEmpty() ? clean(t) : last;
    }

    public static boolean isPre(String s) { return s != null && PRE.matcher(s.toLowerCase(Locale.ROOT)).matches(); }

    /** Numeric comparison part by part: "1.10" is newer than "1.9"; a missing part counts as 0. */
    public static int compare(String a, String b) {
        String[] x = clean(a).split("\\."), y = clean(b).split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    private static long num(String s) {
        Matcher m = DIGITS.matcher(s);
        try { return m.find() ? Long.parseLong(m.group().length() > 15 ? m.group().substring(0, 15) : m.group()) : 0; }
        catch (NumberFormatException e) { return 0; }
    }
}
