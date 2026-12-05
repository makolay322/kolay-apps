package app.kolay.panel;

import android.content.pm.PackageInfo;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.Map;

/** Ayarlar (ekran üstü katman). Tüm değerler Android Keystore AES-256-GCM ile şifrelenir; sır alanları boş bırakılırsa korunur. */
final class SettingsView extends ScrollView {
    private final MainActivity a;
    private final Map<String, EditText> f = new LinkedHashMap<>();
    private final TextView act;
    private final TextView verTv;

    SettingsView(MainActivity a) {
        super(a); this.a = a; setBackgroundColor(Th.bg); setClickable(true);
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(32));
        LinearLayout hd = Ui.header(a, "Ayarlar"); hd.setPadding(0, 0, 0, 0);
        TextView close = Ui.button(a, "Kapat", false); close.setOnClickListener(v -> a.closeSettings()); hd.addView(close);
        b.addView(hd);

        sec(b, "Bağlantı (etkin)");
        act = Ui.tv(a, "", 13, Th.ink2, false); act.setLineSpacing(0, 1.2f); act.setBackground(Th.box(Th.surface, 12, Th.line)); act.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        b.addView(act);
        TextView repick = Ui.button(a, "Bağlantıyı yeniden seç", false);
        repick.setOnClickListener(v -> { a.reselect(); Toast.makeText(a, "Seçiliyor…", Toast.LENGTH_SHORT).show(); v.postDelayed(this::refreshActive, 2200); });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.topMargin = Ui.dp(8); b.addView(repick, rp);

        sec(b, "Bildirimler (ntfy)");
        field(b, Store.NTFY_URLS, "ntfy adres(ler)i — LAN / Tailscale / HTTPS (yedek), virgülle", false, false);
        field(b, Store.NTFY_TOPICS, "Konular — virgülle (örn. alerts,media,home)", false, false);
        field(b, Store.NTFY_USER, "Kullanıcı (isteğe bağlı)", false, true);
        field(b, Store.NTFY_PASS, "Parola (isteğe bağlı)", true, true);

        sec(b, "Haber API");
        field(b, Store.NEWS_URLS, "Haber API adres(ler)i — virgülle", false, false);
        field(b, Store.NEWS_TOKEN, "Token", true, true);

        sec(b, "Adresler");
        field(b, Store.PANEL_URLS, "Sunucu paneli adres(ler)i — virgülle", false, false);
        field(b, Store.BEYIN_URLS, "Notlar / Beyin adres(ler)i (isteğe bağlı açılış katmanı)", false, false);
        field(b, Store.PORTAL_URL, "Portal — uzak erişim adresi (HTTPS)", false, false);
        field(b, Store.DESK_URL, "Desk — ikinci Portal kısayolu (isteğe bağlı)", false, false);

        sec(b, "Tema");
        LinearLayout th = new LinearLayout(a);
        String[][] temalar = {{Tm.SICAK, "Sıcak gece"}, {Tm.ATLAS, "Kağıt atlas"}, {Tm.TAKIM, "Takımyıldız"}};
        for (int i = 0; i < temalar.length; i++) {
            final String id = temalar[i][0];
            boolean sel = id.equals(Th.name);
            TextView t = Ui.chip(a, temalar[i][1], sel);
            t.setPadding(Ui.dp(4), Ui.dp(10), Ui.dp(4), Ui.dp(10)); t.setMinHeight(Ui.dp(44)); t.setSelected(sel);
            t.setOnClickListener(v -> { if (id.equals(Th.name)) return; Store.setTheme(a, id); a.recreate(); });
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -1, 1); if (i > 0) tp.leftMargin = Ui.dp(6);
            th.addView(t, tp);
        }
        b.addView(th);

        TextView save = Ui.button(a, "Kaydet", true);
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = Ui.dp(20); b.addView(save, sl);
        TextView upd = Ui.button(a, "Güncellemeyi denetle", false);
        upd.setOnClickListener(v -> a.checkUpdate());
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-1, -2); ul.topMargin = Ui.dp(8); b.addView(upd, ul);
        verTv = Ui.tv(a, "", 12, Th.ink3, false); verTv.setGravity(Gravity.CENTER); verTv.setPadding(0, Ui.dp(16), 0, 0); b.addView(verTv);
        refreshVersion();
        addView(b);
    }

    private void refreshVersion() {
        String ver = "";
        try { PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0); ver = "Portal " + p.versionName + " (" + p.versionCode + ")"; } catch (Exception ignored) {}
        String st = Upd.status(a);
        verTv.setText(st.isEmpty() ? ver : ver + "\n" + st);
    }

    private void sec(LinearLayout b, String t) {
        TextView h = Ui.tv(a, t, 13, Th.accentInk, true); h.setPadding(0, Ui.dp(20), 0, Ui.dp(6)); b.addView(h);
    }

    private void field(LinearLayout b, String key, String label, boolean pass, boolean secret) {
        b.addView(Ui.tv(a, label, 12, Th.ink3, false));
        EditText e = new EditText(a); e.setTextSize(16); e.setTextColor(Th.ink); e.setHintTextColor(Th.ink3); e.setSingleLine(!key.endsWith("urls"));
        e.setBackground(Th.box(Th.well, 10, Th.line)); e.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        e.setInputType(pass ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | (key.endsWith("urls") ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (secret && Store.isSet(a, key)) { e.setHint(pass ? "•••••••• (kayıtlı; boş = değiştirme)" : ""); if (!pass) e.setText(Store.get(a, key)); }
        else if (!secret) e.setText(Store.get(a, key));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = Ui.dp(10);
        b.addView(e, lp); f.put(key, e);
    }

    void refreshActive() {
        act.setText("ntfy: " + show("ntfy") + "\nHaber: " + show("news") + "\nSunucu paneli: " + show("panel") + (a.lanDown ? "\n⚠ Yerel sunuculara ulaşılamıyor: Portal sekmesi kullanılıyor" : ""));
        refreshVersion();
    }
    private String show(String n) {
        String b = Store.active(a, n);
        return b.isEmpty() ? "bağlı değil / henüz seçilmedi" : Net.label(b) + "  (" + b + ")";
    }

    private void save() {
        try {
            for (Map.Entry<String, EditText> e : f.entrySet()) {
                String v = e.getValue().getText().toString().trim();
                boolean pass = e.getKey().equals(Store.NTFY_PASS) || e.getKey().equals(Store.NEWS_TOKEN);
                if (pass && v.isEmpty()) continue;
                Store.set(a, e.getKey(), v);
            }
            Toast.makeText(a, "Kaydedildi", Toast.LENGTH_SHORT).show();
            a.afterSave();
        } catch (Exception ex) { Toast.makeText(a, ex.getMessage(), Toast.LENGTH_LONG).show(); }
    }
}
