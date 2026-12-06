package app.kolay.panel;

import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Ayarlar (ekran üstü katman). Tüm değerler Android Keystore AES-256-GCM ile şifrelenir; sır alanları boş bırakılırsa korunur. */
final class SettingsView extends LinearLayout {
    static final class Draft {
        final Map<String, String> values = new HashMap<>();
        final Map<String, Boolean> cleared = new HashMap<>();
        final Map<String, Boolean> revealed = new HashMap<>();
        int scrollY;
    }
    private static Draft pendingDraft;

    static boolean hasPendingDraft() { return pendingDraft != null; }
    static Draft takePendingDraft() { Draft d = pendingDraft; pendingDraft = null; return d; }
    static void clearDraft() { pendingDraft = null; }

    private final MainActivity a;
    private final ScrollView sv;
    private final Map<String, EditText> f = new LinkedHashMap<>();
    private final Map<String, Boolean> cleared = new HashMap<>();
    private final Map<String, Boolean> revealed = new HashMap<>();
    private final Map<String, TextView> toggleBtns = new HashMap<>();
    private final TextView act, verTv, updBtn;

    SettingsView(MainActivity a) {
        super(a); this.a = a;
        setOrientation(VERTICAL);
        setBackgroundColor(Th.bg);
        setClickable(true);

        // Sabit üst çubuk: başlık + Kapat + Kaydet
        LinearLayout hd = Ui.header(a, "Ayarlar");
        hd.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        TextView close = Ui.button(a, "Kapat", false);
        close.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        close.setSingleLine(true);
        close.setOnClickListener(v -> a.closeSettings());
        hd.addView(close);

        TextView saveTop = Ui.button(a, "Kaydet", true);
        saveTop.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        saveTop.setSingleLine(true);
        LayoutParams stp = new LayoutParams(-2, -2); stp.leftMargin = Ui.dp(8);
        saveTop.setOnClickListener(v -> save());
        hd.addView(saveTop, stp);
        addView(hd);

        sv = new ScrollView(a);
        sv.setFillViewport(true);
        LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL);
        b.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(32));

        sec(b, "Bağlantı (etkin)");
        act = Ui.tv(a, "", 13, Th.ink2, false); act.setLineSpacing(0, 1.2f);
        act.setBackground(Th.box(Th.surface, 12, Th.line));
        act.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        b.addView(act);
        TextView repick = Ui.button(a, "Bağlantıyı yeniden seç", false);
        repick.setOnClickListener(v -> {
            a.reselect();
            Toast.makeText(a, "Seçiliyor…", Toast.LENGTH_SHORT).show();
            v.postDelayed(this::refreshActive, 2200);
        });
        LayoutParams rp = new LayoutParams(-1, -2); rp.topMargin = Ui.dp(8);
        b.addView(repick, rp);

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
        field(b, Store.BEYIN_URLS, "Notlar / Beyin adres(ler)i — virgülle (Beyin sekmesi)", false, false);
        field(b, Store.PORTAL_URL, "Portal — uzak erişim adresi (HTTPS)", false, false);
        field(b, Store.DESK_URL, "Desk — Panel sekmesinde Desk kısayolu (isteğe bağlı)", false, false);

        sec(b, "Tema");
        LinearLayout th = new LinearLayout(a);
        String[][] temalar = {{Tm.SICAK, "Sıcak gece"}, {Tm.ATLAS, "Kağıt atlas"}, {Tm.TAKIM, "Takımyıldız"}};
        for (int i = 0; i < temalar.length; i++) {
            final String id = temalar[i][0];
            boolean sel = id.equals(Th.name);
            TextView t = Ui.chip(a, temalar[i][1], sel);
            t.setTextSize(12);
            t.setPadding(Ui.dp(6), Ui.dp(10), Ui.dp(6), Ui.dp(10));
            t.setMinHeight(Ui.dp(44));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setSelected(sel);
            t.setOnClickListener(v -> {
                if (id.equals(Th.name)) return;
                stashDraft();
                Store.setTheme(a, id);
                a.recreate();
            });
            LayoutParams tp = new LayoutParams(0, Ui.dp(44), 1);
            if (i > 0) tp.leftMargin = Ui.dp(6);
            th.addView(t, tp);
        }
        b.addView(th);

        updBtn = Ui.button(a, "Güncellemeyi denetle", false);
        updBtn.setOnClickListener(v -> checkUpdateUi());
        LayoutParams ul = new LayoutParams(-1, -2); ul.topMargin = Ui.dp(20);
        b.addView(updBtn, ul);
        verTv = Ui.tv(a, "", 12, Th.ink3, false);
        verTv.setGravity(Gravity.CENTER);
        verTv.setPadding(0, Ui.dp(14), 0, 0);
        b.addView(verTv);

        sv.addView(b);
        addView(sv, new LayoutParams(-1, 0, 1));
        reloadFromStore();
        refreshActive();
    }

    private void checkUpdateUi() {
        updBtn.setEnabled(false);
        updBtn.setAlpha(0.6f);
        updBtn.setText("Denetleniyor…");
        String ver = versionLine();
        verTv.setText(ver.isEmpty() ? "Güncelleme denetleniyor…" : ver + "\nGüncelleme denetleniyor…");
        a.checkUpdate(() -> {
            updBtn.setEnabled(true);
            updBtn.setAlpha(1f);
            updBtn.setText("Güncellemeyi denetle");
            refreshVersion();
        });
    }

    @SuppressWarnings("deprecation")
    private String versionLine() {
        try {
            PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            long vc = android.os.Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
            return "Portal " + p.versionName + " (" + vc + ")";
        } catch (Exception ignored) {
            return "";
        }
    }

    private void refreshVersion() {
        String ver = versionLine();
        String st = Upd.status(a);
        verTv.setText(st.isEmpty() ? ver : (ver.isEmpty() ? st : ver + "\n" + st));
    }

    private void sec(LinearLayout b, String t) {
        TextView h = Ui.tv(a, t, 13, Th.accentInk, true); h.setPadding(0, Ui.dp(20), 0, Ui.dp(6)); b.addView(h);
    }

    private void field(LinearLayout b, final String key, String label, final boolean pass, boolean secret) {
        b.addView(Ui.tv(a, label, 12, Th.ink3, false));
        final EditText e = new EditText(a);
        e.setTextSize(16); e.setTextColor(Th.ink); e.setHintTextColor(Th.ink3);
        e.setSingleLine(!key.endsWith("urls"));
        e.setBackground(Th.box(Th.well, 10, Th.line));
        e.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        e.setInputType(pass ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
            : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | (key.endsWith("urls") ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0)));
        e.setTypeface(Typeface.DEFAULT);
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.bottomMargin = pass ? Ui.dp(6) : Ui.dp(10);
        b.addView(e, lp);
        f.put(key, e);

        if (pass) {
            e.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) {
                    if (s != null && s.length() > 0) cleared.put(key, false);
                }
            });
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(HORIZONTAL);
            row.setGravity(Gravity.END);
            TextView tg = Ui.button(a, "Göster", false);
            tg.setTextSize(12);
            tg.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            tg.setOnClickListener(v -> togglePass(key));
            toggleBtns.put(key, tg);
            row.addView(tg);

            TextView cl = Ui.button(a, "Temizle", false);
            cl.setTextSize(12);
            cl.setTextColor(Th.danger);
            cl.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            LayoutParams clp = new LayoutParams(-2, -2); clp.leftMargin = Ui.dp(8);
            cl.setOnClickListener(v -> clearPass(key));
            row.addView(cl, clp);

            LayoutParams rlp = new LayoutParams(-1, -2); rlp.bottomMargin = Ui.dp(10);
            b.addView(row, rlp);
        }
    }

    private void applyPassVisual(String key, boolean show) {
        EditText e = f.get(key);
        TextView tg = toggleBtns.get(key);
        if (e == null || tg == null) return;
        revealed.put(key, show);
        e.setInputType(InputType.TYPE_CLASS_TEXT | (show ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
        e.setTypeface(Typeface.DEFAULT);
        e.setSelection(e.getText().length());
        tg.setText(show ? "Gizle" : "Göster");
    }

    private void togglePass(String key) {
        EditText e = f.get(key);
        if (e == null) return;
        boolean show = !Boolean.TRUE.equals(revealed.get(key));
        if (show && e.getText().toString().isEmpty() && !Boolean.TRUE.equals(cleared.get(key)) && Store.isSet(a, key)) {
            e.setText(Store.get(a, key));
        }
        applyPassVisual(key, show);
    }

    private void clearPass(String key) {
        EditText e = f.get(key);
        if (e == null) return;
        cleared.put(key, true);
        e.setText("");
        e.setHint(Store.isSet(a, key) ? "Kayıtlı değer silinecek (Kaydet'e basın)" : "Temizlendi");
        applyPassVisual(key, false);
    }

    void reloadFromStore() {
        for (Map.Entry<String, EditText> en : f.entrySet()) {
            String key = en.getKey();
            EditText e = en.getValue();
            boolean isPass = Store.NTFY_PASS.equals(key) || Store.NEWS_TOKEN.equals(key);
            if (isPass) {
                cleared.put(key, false);
                e.setText("");
                e.setHint(Store.isSet(a, key) ? "•••••••• (kayıtlı; boş = değiştirme)" : "");
                applyPassVisual(key, false);
            } else {
                e.setHint("");
                e.setText(Store.get(a, key));
            }
        }
    }

    void open() {
        reloadFromStore();
        refreshActive();
        setVisibility(VISIBLE);
        sv.post(() -> sv.scrollTo(0, 0));
    }

    void stashDraft() {
        Draft d = new Draft();
        for (Map.Entry<String, EditText> en : f.entrySet()) {
            d.values.put(en.getKey(), en.getValue().getText().toString());
        }
        d.cleared.putAll(cleared);
        d.revealed.putAll(revealed);
        d.scrollY = sv.getScrollY();
        pendingDraft = d;
    }

    void restoreDraft(Draft d) {
        reloadFromStore();
        if (d != null) {
            for (Map.Entry<String, EditText> en : f.entrySet()) {
                String key = en.getKey();
                EditText e = en.getValue();
                if (d.values.containsKey(key)) e.setText(d.values.get(key));
                boolean isPass = Store.NTFY_PASS.equals(key) || Store.NEWS_TOKEN.equals(key);
                if (isPass) {
                    boolean cl = Boolean.TRUE.equals(d.cleared.get(key));
                    cleared.put(key, cl);
                    if (cl && e.getText().toString().isEmpty()) {
                        e.setHint(Store.isSet(a, key) ? "Kayıtlı değer silinecek (Kaydet'e basın)" : "Temizlendi");
                    }
                    applyPassVisual(key, Boolean.TRUE.equals(d.revealed.get(key)));
                }
            }
        }
        refreshActive();
        setVisibility(VISIBLE);
        final int sy = d != null ? d.scrollY : 0;
        sv.post(() -> sv.scrollTo(0, sy));
    }

    void refreshActive() {
        String beyinInfo = Store.urls(a, Store.BEYIN_URLS).isEmpty() ? "ayarlı değil" : show("beyin");
        act.setText("ntfy: " + show("ntfy")
            + "\nHaber: " + show("news")
            + "\nSunucu paneli: " + show("panel")
            + "\nBeyin: " + beyinInfo
            + (a.lanDown ? "\n⚠ Yerel sunuculara ulaşılamıyor: Panel → Portal kullanılıyor" : ""));
        refreshVersion();
    }

    private String show(String n) {
        String b = Store.active(a, n);
        return b.isEmpty() ? "bağlı değil / henüz seçilmedi" : Net.label(b) + "  (" + b + ")";
    }

    private void save() {
        try {
            for (Map.Entry<String, EditText> e : f.entrySet()) {
                String key = e.getKey();
                String v = e.getValue().getText().toString().trim();
                boolean pass = Store.NTFY_PASS.equals(key) || Store.NEWS_TOKEN.equals(key);
                if (pass && v.isEmpty()) {
                    if (Boolean.TRUE.equals(cleared.get(key))) Store.set(a, key, "");
                    continue;
                }
                Store.set(a, key, v);
            }
            clearDraft();
            Toast.makeText(a, "Kaydedildi", Toast.LENGTH_SHORT).show();
            a.afterSave();
        } catch (Exception ex) {
            Toast.makeText(a, ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
