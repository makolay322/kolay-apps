package app.kolay.panel;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.URLSpan;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** ntfy mesajlarındaki basit markdown (**kalın**, [metin](url)) için. */
final class Md {
    private Md() {}
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)");
    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    static String plain(String s) {
        if (s == null) return "";
        return BOLD.matcher(LINK.matcher(s).replaceAll("$1")).replaceAll("$1");
    }

    static CharSequence render(String s, int linkColor) {
        if (s == null) s = "";
        SpannableStringBuilder b = new SpannableStringBuilder();
        // 1) kalın
        Matcher m = BOLD.matcher(s); int last = 0;
        while (m.find()) { b.append(s, last, m.start()); int a = b.length(); b.append(m.group(1)); b.setSpan(new StyleSpan(Typeface.BOLD), a, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); last = m.end(); }
        b.append(s, last, s.length());
        // 2) bağlantılar
        String t = b.toString(); m = LINK.matcher(t);
        SpannableStringBuilder o = new SpannableStringBuilder(); last = 0;
        while (m.find()) {
            o.append(b.subSequence(last, m.start()));
            int a = o.length(); o.append(b.subSequence(m.start(1), m.end(1)));
            o.setSpan(new URLSpan(m.group(2)), a, o.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            o.setSpan(new ForegroundColorSpan(linkColor), a, o.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            last = m.end();
        }
        o.append(b.subSequence(last, b.length()));
        return o;
    }
}
