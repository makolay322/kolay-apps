package app.kolay.panel;

import java.util.Locale;

/** Android applies the per-app locale to the process before launching an activity. */
final class Language {
    private Language() {}

    static boolean turkish() {
        return "tr".equals(Locale.getDefault().getLanguage());
    }

    static Locale locale() {
        return turkish() ? Locale.getDefault() : Locale.ENGLISH;
    }

    static String text(String english, String turkish) {
        return turkish() ? turkish : english;
    }
}
