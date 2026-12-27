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
import android.widget.HorizontalScrollView;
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
    private final TextView act, verTv, autoUpdBtn;
    private final TextView jumpSec, jEv, jStats, jPortal, jRequests, jDesk;
    private final HorizontalScrollView jumpRow;
    private final LinearLayout adv;   // misafir (ev rolü) görmez: kurulum kodu, adresler, ntfy

    SettingsView(MainActivity a) {
        super(a); this.a = a;
        setOrientation(VERTICAL);
        setBackgroundColor(Th.bg);
        setClickable(true);

        LinearLayout hd = Ui.header(a, Language.text("Settings", "Ayarlar"));
        hd.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        TextView close = Ui.button(a, Language.text("Close", "Kapat"), false);
        close.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        close.setSingleLine(true);
        close.setOnClickListener(v -> a.closeSettings());
        hd.addView(close);

        TextView saveTop = Ui.button(a, Language.text("Save", "Kaydet"), true);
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

        jumpSec = Ui.tv(a, Language.text("Quick links", "Hızlı geçiş"), 13, Th.accentInk, true);
        jumpSec.setPadding(0, Ui.dp(16), 0, Ui.dp(6));
        b.addView(jumpSec);

        jumpRow = new HorizontalScrollView(a);
        jumpRow.setHorizontalScrollBarEnabled(false);
        jumpRow.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout jChips = new LinearLayout(a);
        jChips.setOrientation(HORIZONTAL);
        jEv = jumpChip(jChips, Language.text("Home", "Ev"), () -> { a.closeSettings(); a.openPanelPath("/ev"); }, false);
        jStats = jumpChip(jChips, Language.text("Stats", "İstatistik"), () -> { a.closeSettings(); a.openPanelPath("/istatistik"); }, true);
        jPortal = jumpChip(jChips, Language.text("Family Portal", "Aile Portalı"), () -> { a.closeSettings(); a.openRemoteUrl(false); }, true);
        jRequests = jumpChip(jChips, Language.text("Requests", "İstekler"), () -> { a.closeSettings(); a.openRequests(); }, true);
        jDesk = jumpChip(jChips, "Desk", () -> { a.closeSettings(); a.openRemoteUrl(true); }, true);
        jumpRow.addView(jChips);
        b.addView(jumpRow);

        sec(b, Language.text("Active connection", "Bağlantı (etkin)"));
        act = Ui.tv(a, "", 13, Th.ink2, false); act.setLineSpacing(0, 1.2f);
        act.setBackground(Th.box(Th.surface, 12, Th.line));
        act.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        b.addView(act);
        TextView repick = Ui.button(a, Language.text("Select connection again", "Bağlantıyı yeniden seç"), false);
        repick.setOnClickListener(v -> {
            a.reselect();
            Toast.makeText(a, Language.text("Selecting…", "Seçiliyor…"), Toast.LENGTH_SHORT).show();
            v.postDelayed(this::refreshActive, 2200);
        });
        LayoutParams rp = new LayoutParams(-1, -2); rp.topMargin = Ui.dp(8);
        b.addView(repick, rp);
        TextView reset = Ui.button(a, Language.text("Reset connection / change address", "Bağlantıyı sıfırla / adresi değiştir"), false);
        reset.setTextColor(Th.danger);
        reset.setOnClickListener(v -> KolayView.confirmReset(a));
        LayoutParams rsp = new LayoutParams(-1, -2); rsp.topMargin = Ui.dp(8);
        b.addView(reset, rsp);

        adv = new LinearLayout(a); adv.setOrientation(VERTICAL);
        b.addView(adv, new LayoutParams(-1, -2));
        b = adv;
        sec(b, Language.text("Setup code", "Kurulum kodu"));
        TextView kur = Ui.button(a, Language.text("Enter setup code (paste / QR)", "Kurulum kodu gir (yapıştır / QR)"), false);
        kur.setOnClickListener(v -> KurUi.show(a, null));
        b.addView(kur, new LayoutParams(-1, -2));

        sec(b, Language.text("Addresses", "Adresler"));
        field(b, Store.PANEL_URLS, Language.text("Panel addresses — LAN / Tailscale, comma-separated", "Sunucu paneli adres(ler)i — LAN / Tailscale, virgülle"), false);
        field(b, Store.PORTAL_URL, Language.text("Family Portal — remote address (HTTPS)", "Aile Portalı — ev dışı uzak erişim adresi (HTTPS)"), false);
        field(b, Store.DESK_URL, Language.text("Desk — second remote shortcut (optional)", "Desk — ikinci uzak kısayol (isteğe bağlı)"), false);

        sec(b, Language.text("Background notifications (ntfy)", "Arka plan bildirimleri (ntfy)"));
        field(b, Store.NTFY_URLS, Language.text("ntfy addresses — LAN / Tailscale / HTTPS (backup), comma-separated", "ntfy adres(ler)i — LAN / Tailscale / HTTPS (yedek), virgülle"), false);
        b.addView(Ui.tv(a, Language.text("Urgent messages have high priority. Information messages have normal priority.", "Acil bildirimler yüksek, bilgi bildirimleri normal önceliklidir."), 13, Th.ink3, false));
        field(b, Store.NTFY_USER, Language.text("Username (optional)", "Kullanıcı (isteğe bağlı)"), false);
        field(b, Store.NTFY_PASS, Language.text("Password (optional)", "Parola (isteğe bağlı)"), true);
        b = (LinearLayout) adv.getParent();

        sec(b, Language.text("Theme", "Tema"));
        LinearLayout row = null;
        for (int i = 0; i < Palet.IDS.length; i++) {
            final String id = Palet.IDS[i], label = Palet.name(id);
            boolean sel = id.equals(Th.name);
            if (i % 3 == 0) {
                row = new LinearLayout(a);
                LayoutParams temaSatiri = new LayoutParams(-1, -2);
                if (i > 0) temaSatiri.topMargin = Ui.dp(8);
                b.addView(row, temaSatiri);
            }
            TextView t = Ui.chip(a, label, sel);
            t.setTextSize(13);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
            t.setMinHeight(Ui.dp(52));
            t.setSingleLine(false);
            t.setMaxLines(2);
            t.setSelected(sel);
            t.setContentDescription(Language.text("Theme: ", "Tema: ") + label + (sel ? Language.text(", selected", ", seçili") : ""));
            t.setOnClickListener(v -> {
                if (id.equals(Th.name)) return;
                stashDraft();
                Store.setTheme(a, id);
                Store.setThemePending(a, id);
                a.recreate();
            });
            LayoutParams tp = new LayoutParams(0, Ui.dp(52), 1);
            if (i % 3 > 0) tp.leftMargin = Ui.dp(8);
            row.addView(t, tp);
        }

        sec(b, Language.text("Updates", "Güncellemeler"));
        LinearLayout updRow = new LinearLayout(a);
        updRow.setOrientation(HORIZONTAL);
        updRow.setGravity(Gravity.CENTER_VERTICAL);
        updRow.setBackground(Th.box(Th.surface, 12, Th.line));
        updRow.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        TextView updLabel = Ui.tv(a, Language.text("Check for updates automatically", "Güncellemeleri otomatik kontrol et"), 14, Th.ink, false);
        updRow.addView(updLabel, new LayoutParams(0, -2, 1));
        autoUpdBtn = Ui.chip(a, "", false);
        autoUpdBtn.setMinHeight(Ui.dp(40));
        autoUpdBtn.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), Ui.dp(6));
        LayoutParams abp = new LayoutParams(-2, -2); abp.leftMargin = Ui.dp(10);
        updRow.addView(autoUpdBtn, abp);
        View.OnClickListener toggleUpd = v -> {
            boolean next = !SelfUpdate.isAutoUpdateEnabled(a);
            SelfUpdate.setAutoUpdateEnabled(a, next);
            refreshAutoUpdate();
        };
        updRow.setOnClickListener(toggleUpd);
        autoUpdBtn.setOnClickListener(toggleUpd);
        b.addView(updRow);

        verTv = Ui.tv(a, "", 12, Th.ink3, false);
        verTv.setGravity(Gravity.CENTER);
        verTv.setPadding(0, Ui.dp(14), 0, 0);
        b.addView(verTv);

        sv.addView(b);
        addView(sv, new LayoutParams(-1, 0, 1));
        reloadFromStore();
        refreshActive();
    }

    private TextView jumpChip(LinearLayout row, String label, Runnable onTap, boolean gap) {
        TextView c = Ui.chip(a, label, false);
        LayoutParams lp = new LayoutParams(-2, -2);
        if (gap) lp.leftMargin = Ui.dp(8);
        c.setOnClickListener(v -> onTap.run());
        row.addView(c, lp);
        return c;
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
        verTv.setText(versionLine());
    }

    private void refreshAutoUpdate() {
        boolean on = SelfUpdate.isAutoUpdateEnabled(a);
        autoUpdBtn.setText(on ? Language.text("On", "Açık") : Language.text("Off", "Kapalı"));
        Ui.styleChip(autoUpdBtn, on);
    }

    private void sec(LinearLayout b, String t) {
        TextView h = Ui.tv(a, t, 13, Th.accentInk, true); h.setPadding(0, Ui.dp(20), 0, Ui.dp(6)); b.addView(h);
    }

    private void field(LinearLayout b, final String key, String label, final boolean pass) {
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
            TextView tg = Ui.button(a, Language.text("Show", "Göster"), false);
            tg.setTextSize(12);
            tg.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            tg.setOnClickListener(v -> togglePass(key));
            toggleBtns.put(key, tg);
            row.addView(tg);

            TextView cl = Ui.button(a, Language.text("Clear", "Temizle"), false);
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
        tg.setText(show ? Language.text("Hide", "Gizle") : Language.text("Show", "Göster"));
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
        e.setHint(Store.isSet(a, key) ? Language.text("Press Save to delete the stored value", "Kayıtlı değer silinecek (Kaydet'e basın)") : Language.text("Cleared", "Temizlendi"));
        applyPassVisual(key, false);
    }

    void reloadFromStore() {
        for (Map.Entry<String, EditText> en : f.entrySet()) {
            String key = en.getKey();
            EditText e = en.getValue();
            if (Store.NTFY_PASS.equals(key)) {
                cleared.put(key, false);
                e.setText("");
                e.setHint(Store.isSet(a, key) ? Language.text("•••••••• (saved, leave blank to keep)", "•••••••• (kayıtlı; boş = değiştirme)") : "");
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
                if (Store.NTFY_PASS.equals(key)) {
                    boolean cl = Boolean.TRUE.equals(d.cleared.get(key));
                    cleared.put(key, cl);
                    if (cl && e.getText().toString().isEmpty()) {
                        e.setHint(Store.isSet(a, key) ? Language.text("Press Save to delete the stored value", "Kayıtlı değer silinecek (Kaydet'e basın)") : Language.text("Cleared", "Temizlendi"));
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
        boolean hasPanel = !Store.urls(a, Store.PANEL_URLS).isEmpty();
        boolean hasPortal = !Net.norm(Store.get(a, Store.PORTAL_URL)).isEmpty();
        boolean hasDesk = !Net.norm(Store.get(a, Store.DESK_URL)).isEmpty();
        boolean anyJump = hasPanel || hasPortal || hasDesk;
        jumpSec.setVisibility(anyJump ? VISIBLE : GONE);
        jumpRow.setVisibility(anyJump ? VISIBLE : GONE);
        boolean guest = Store.guest(a);
        adv.setVisibility(guest ? GONE : VISIBLE);
        jEv.setVisibility(hasPanel ? VISIBLE : GONE);
        jStats.setVisibility(hasPanel && !guest ? VISIBLE : GONE);
        jPortal.setVisibility(hasPortal && !guest ? VISIBLE : GONE);
        jRequests.setVisibility(hasPortal && !guest ? VISIBLE : GONE);
        jDesk.setVisibility(hasDesk && !guest ? VISIBLE : GONE);

        String tok = "";
        long exp = Store.ntfyExp(a);
        if (Store.isSet(a, Store.NTFY_TOKEN) && exp > 0) {
            long days = (exp - System.currentTimeMillis() / 1000) / 86400;
            tok = Language.text("\nNotification credentials: ", "\nBildirim anahtarı: ") + (days >= 0 ? days + Language.text(" days remaining (auto-renewal)", " gün geçerli (kendiliğinden yenilenir)") : Language.text("expired — reset connection", "süresi doldu — bağlantıyı sıfırlayın"));
        }
        act.setText((guest ? Language.text("Guest access: home screen only\n", "Misafir girişi: yalnız ev ekranı\n") : "")
            + "Panel: " + show("panel")
            + (guest ? "" : "\nntfy: " + show("ntfy") + tok)
            + (a.lanDown ? Language.text("\n⚠ Local server unreachable", "\n⚠ Yerel sunucuya ulaşılamıyor") : ""));
        refreshVersion();
        refreshAutoUpdate();
    }

    private String show(String n) {
        String b = Store.active(a, n);
        return b.isEmpty() ? Language.text("disconnected / not selected yet", "bağlı değil / henüz seçilmedi") : Net.label(b) + "  (" + b + ")";
    }

    private void save() {
        try {
            for (Map.Entry<String, EditText> e : f.entrySet()) {
                String key = e.getKey();
                String v = e.getValue().getText().toString().trim();
                if (Store.NTFY_PASS.equals(key) && v.isEmpty()) {
                    if (Boolean.TRUE.equals(cleared.get(key))) Store.set(a, key, "");
                    continue;
                }
                Store.set(a, key, v);
            }
            Store.migrate(a);
            clearDraft();
            Toast.makeText(a, Language.text("Saved", "Kaydedildi"), Toast.LENGTH_SHORT).show();
            a.afterSave();
        } catch (Exception ex) {
            Toast.makeText(a, ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
