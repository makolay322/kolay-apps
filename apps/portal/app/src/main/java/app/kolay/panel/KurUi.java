package app.kolay.panel;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Map;

/** Kurulum kodu kutusu (temalı Dialog; stok AlertDialog kullanılmaz). Kod → doğrula → özet → onay → Keystore'a kaydet. */
final class KurUi {
    private KurUi() {}

    static void show(final MainActivity a, String prefill) {
        if (a.isFinishing() || a.isDestroyed()) return;
        Th.load(a);
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(Ui.dp(20), 0, Ui.dp(20), 0);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(22), Ui.dp(20), Ui.dp(22), Ui.dp(20));
        card.setBackground(Th.box(Th.surface, Th.light ? 12 : 20, Th.line));

        card.addView(Ui.tv(a, "Kurulum kodu", 19, Th.ink, true));
        TextView hint = Ui.tv(a, "Sunucuda üretilen kodu yapıştırın ya da QR'ı telefon kamerasıyla okutun. Tüm adresler ve ntfy bilgileri tek adımda doldurulur.", 13, Th.ink2, false);
        hint.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(-1, -2); hLp.topMargin = Ui.dp(8);
        card.addView(hint, hLp);

        final EditText in = new EditText(a);
        in.setTextSize(13); in.setTextColor(Th.ink); in.setHintTextColor(Th.ink3);
        in.setHint(Kur.PREFIX + "…");
        in.setTypeface(Typeface.MONOSPACE);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        in.setMinLines(3); in.setMaxLines(5);
        in.setBackground(Th.box(Th.well, 10, Th.line));
        in.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        if (prefill != null) in.setText(prefill);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(-1, -2); iLp.topMargin = Ui.dp(12);
        card.addView(in, iLp);

        final TextView status = Ui.tv(a, "", 13, Th.ink2, false);
        status.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-1, -2); sLp.topMargin = Ui.dp(10);
        card.addView(status, sLp);

        TextView paste = Ui.button(a, "Panodan yapıştır", false);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, -2); pLp.topMargin = Ui.dp(12);
        card.addView(paste, pLp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2); rLp.topMargin = Ui.dp(10);
        TextView cancel = Ui.button(a, "Vazgeç", false);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, -2, 1f); cLp.rightMargin = Ui.dp(10);
        row.addView(cancel, cLp);
        final TextView ok = Ui.button(a, "Denetle", true);
        row.addView(ok, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row, rLp);

        final Map<String, String>[] parsed = newHolder();
        final Runnable check = () -> {
            try {
                parsed[0] = Kur.parse(in.getText().toString());
                status.setTextColor(Th.ink2);
                boolean adr = Kolay.addressOnly(parsed[0]);
                status.setText(adr ? "Sunucu adresi: " + parsed[0].get("panel_urls").replace(",", ", ") + "\nSonraki adımda parolanızı girersiniz."
                    : "Kaydedilecek:\n" + Kur.summary(parsed[0]));
                ok.setText(adr ? "Devam" : "Kaydet");
            } catch (IllegalArgumentException e) {
                parsed[0] = null;
                status.setTextColor(Th.danger);
                status.setText(e.getMessage());
                ok.setText("Denetle");
            }
        };
        in.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (parsed[0] != null) { parsed[0] = null; ok.setText("Denetle"); status.setText(""); }
            }
        });
        paste.setOnClickListener(v -> {
            String t = clip(a);
            if (t.isEmpty()) { status.setTextColor(Th.danger); status.setText("Panoda metin yok"); return; }
            in.setText(t);
            check.run();
        });
        cancel.setOnClickListener(v -> d.dismiss());
        ok.setOnClickListener(v -> {
            if (parsed[0] == null) { check.run(); return; }
            if (Kolay.addressOnly(parsed[0])) {  // sırsız adres kodu (portal-kodu --adres): parolayla kolay kurulum
                d.dismiss();
                a.showKolay(parsed[0].get("panel_urls"));
                return;
            }
            try {
                for (Map.Entry<String, String> e : parsed[0].entrySet()) Store.set(a, e.getKey(), e.getValue());
            } catch (RuntimeException ex) {
                status.setTextColor(Th.danger);
                status.setText("Kaydedilemedi: " + ex.getMessage());
                return;
            }
            d.dismiss();
            SettingsView.clearDraft();
            Toast.makeText(a, "Kurulum kodu uygulandı", Toast.LENGTH_SHORT).show();
            a.settings.reloadFromStore();
            a.afterSave();
        });
        if (prefill != null && !prefill.trim().isEmpty()) check.run();

        wrap.addView(card, new FrameLayout.LayoutParams(-1, -2));
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(Th.light ? 0.42f : 0.65f);
        }
        try { d.show(); } catch (RuntimeException ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String>[] newHolder() { return (Map<String, String>[]) new Map[1]; }

    private static String clip(MainActivity a) {
        try {
            ClipboardManager cm = a.getSystemService(ClipboardManager.class);
            ClipData c = cm == null ? null : cm.getPrimaryClip();
            if (c == null || c.getItemCount() == 0) return "";
            CharSequence t = c.getItemAt(0).coerceToText(a);
            return t == null ? "" : t.toString().trim();
        } catch (Exception e) { return ""; }
    }
}
