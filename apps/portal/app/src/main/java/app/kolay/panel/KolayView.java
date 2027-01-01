package app.kolay.panel;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/**
 * İlk açılış "kolay kurulum" ekranı (tek ekran): Sunucu adresi + Parola + Bağlan. Sunucu rolü belirler; başarılı girişte
 * adresler, ntfy ve panel oturumu kendiliğinden dolar. Parola saklanmaz. Ayarlar > "Bağlantıyı sıfırla" buraya döner.
 */
final class KolayView extends FrameLayout {
    private final MainActivity a;
    private final EditText addr, pass;
    private final TextView status, go, showBtn;
    private volatile boolean busy;
    private boolean passShown;

    KolayView(MainActivity a) {
        super(a); this.a = a;
        setBackgroundColor(Th.bg);
        setClickable(true);

        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.dp(16), Ui.dp(20), Ui.dp(16), Ui.dp(16));

        ImageView logo = new ImageView(a);
        logo.setImageResource(R.drawable.ic_launcher);
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(20)); }
        });
        logo.setClipToOutline(true);
        col.addView(logo, new LinearLayout.LayoutParams(Ui.dp(84), Ui.dp(84)));

        TextView title = Ui.tv(a, Language.text("Connect to Panel", "Panele bağlan"), 24, Th.ink, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = Ui.dp(8);
        col.addView(title, tl);
        TextView sub = Ui.tv(a, Language.text("Enter the server address and password once. The server handles setup.", "Sunucu adresini ve parolanı bir kez gir. Gerisini sunucu ayarlar."), 14, Th.ink2, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = Ui.dp(6); sl.bottomMargin = Ui.dp(16);
        col.addView(sub, sl);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(18));
        card.setBackground(Th.box(Th.surface, Th.light ? 12 : 20, Th.line));

        card.addView(Ui.tv(a, Language.text("Server address", "Sunucu adresi"), 13, Th.ink2, true));
        addr = input(a, false);
        addr.setHint(Language.text("Server address", "Sunucu adresi"));
        addr.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        card.addView(addr, lp(6, 14));

        card.addView(Ui.tv(a, Language.text("Password", "Parola"), 13, Th.ink2, true));
        pass = input(a, true);
        pass.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pass.setOnEditorActionListener((v, id, ev) -> { if (id == EditorInfo.IME_ACTION_DONE) { connect(); return true; } return false; });
        LinearLayout pr = new LinearLayout(a);
        pr.setGravity(Gravity.CENTER_VERTICAL);
        pr.addView(pass, new LinearLayout.LayoutParams(0, -2, 1f));
        showBtn = Ui.button(a, Language.text("Show", "Göster"), false);
        showBtn.setTextSize(14);
        showBtn.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        showBtn.setOnClickListener(v -> togglePass());
        LinearLayout.LayoutParams sb = new LinearLayout.LayoutParams(-2, -2); sb.leftMargin = Ui.dp(8);
        pr.addView(showBtn, sb);
        card.addView(pr, lp(6, 4));

        status = Ui.tv(a, "", 14, Th.danger, false);
        status.setVisibility(GONE);
        status.setLineSpacing(0, 1.2f);
        card.addView(status, lp(4, 4));

        go = Ui.button(a, Language.text("Connect", "Bağlan"), true);
        go.setOnClickListener(v -> connect());
        card.addView(go, lp(10, 0));
        col.addView(card, new LinearLayout.LayoutParams(-1, -2));

        TextView kod = Ui.button(a, Language.text("Setup code / QR", "Kurulum kodu / QR"), false);
        kod.setOnClickListener(v -> KurUi.show(a, null));
        col.addView(kod, lp(16, 0));
        TextView qh = Ui.tv(a, Language.text("Scan the QR code with your phone camera to connect automatically.", "QR'ı telefonun kamerasıyla okutun; uygulama kendiliğinden bağlanır."), 13, Th.ink3, false);
        qh.setGravity(Gravity.CENTER);
        col.addView(qh, lp(8, 0));

        sv.addView(col);
        addView(sv, new LayoutParams(-1, -1));
    }

    private static LinearLayout.LayoutParams lp(int top, int bottom) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(top); l.bottomMargin = Ui.dp(bottom);
        return l;
    }

    private static EditText input(MainActivity a, boolean pw) {
        EditText e = new EditText(a);
        e.setMinHeight(Ui.dp(48));
        e.setTextSize(16); e.setTextColor(Th.ink); e.setHintTextColor(Th.ink3);
        e.setSingleLine(true);
        e.setBackground(Th.box(Th.well, 10, Th.line));
        e.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(12));
        e.setInputType(pw ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
            : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setTypeface(Typeface.DEFAULT);
        return e;
    }

    private void togglePass() {
        passShown = !passShown;
        pass.setInputType(InputType.TYPE_CLASS_TEXT | (passShown ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
        pass.setTypeface(Typeface.DEFAULT);
        pass.setSelection(pass.getText().length());
        showBtn.setText(passShown ? Language.text("Hide", "Gizle") : Language.text("Show", "Göster"));
    }

    /** prefillAddress: QR / adres-kodu ya da son girilen adres (boş = dokunma). */
    void open(String prefillAddress) {
        if (prefillAddress != null && !prefillAddress.trim().isEmpty()) addr.setText(prefillAddress.trim());
        else if (addr.getText().length() == 0) addr.setText(Store.lastAddress(a));
        pass.setText("");
        status.setVisibility(GONE);
        setVisibility(VISIBLE);
        (addr.getText().length() == 0 ? addr : pass).requestFocus();
    }

    private boolean online() {
        try {
            ConnectivityManager cm = a.getSystemService(ConnectivityManager.class);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= 23) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
                return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            return true;
        } catch (Exception e) { return true; }
    }

    private void connect() {
        if (busy) return;
        final String ad = addr.getText().toString().trim(), pw = pass.getText().toString();
        if (Kolay.candidates(ad).isEmpty()) { err(Language.text("Enter a server address.", "Sunucu adresini girin.")); return; }
        if (pw.isEmpty()) { err(Language.text("Enter your password.", "Parolayı girin.")); return; }
        if (!online()) { err(Language.text("No network. Connect to Wi-Fi or mobile data.", "Ağ bağlantısı yok. Wi-Fi'ye ya da mobil veriye bağlanın.")); return; }
        busy = true;
        go.setText(Language.text("Connecting…", "Bağlanıyor…"));
        go.setAlpha(0.6f);
        status.setVisibility(GONE);
        final String device = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        new Thread(() -> {
            final Kolay.Result r = Kolay.login(ad, pw, device, Kolay.DNS, 6000);
            boolean saved = false;
            String fail = r.error;
            if (r.ok()) {
                try {
                    String old = Store.get(a, Store.NTFY_TOKEN);
                    List<String> oldNtfy = Store.urls(a, Store.NTFY_URLS);
                    Store.applyKolay(a, r, ad);
                    setPanelCookie(r);
                    if (!old.isEmpty() && !old.equals(r.ntfyToken)) revokeAsync(oldNtfy, old);
                    saved = true;
                } catch (RuntimeException ex) {
                    fail = Language.text("Could not save: ", "Kaydedilemedi: ") + ex.getMessage();
                }
            }
            final boolean ok = saved;
            final String msg = fail;
            a.runOnUiThread(() -> {
                busy = false;
                go.setText(Language.text("Connect", "Bağlan"));
                go.setAlpha(1f);
                if (!ok) { err(msg == null ? Language.text("Connection failed.", "Bağlantı kurulamadı.") : msg); return; }
                pass.setText("");
                setVisibility(GONE);
                SettingsView.clearDraft();
                Toast.makeText(a, "ev".equals(r.role) ? Language.text("Connected (home screen)", "Bağlandı (ev ekranı)") : Language.text("Connected", "Bağlandı"), Toast.LENGTH_SHORT).show();
                if (r.warning != null && !r.warning.isEmpty()) Toast.makeText(a, r.warning, Toast.LENGTH_LONG).show();
                a.settings.reloadFromStore();
                a.afterSave();
            });
        }).start();
    }

    private void err(String m) { status.setVisibility(VISIBLE); status.setTextColor(Th.danger); status.setText(m); }

    private void setPanelCookie(Kolay.Result r) {
        try {
            CookieManager cm = CookieManager.getInstance();
            long now = System.currentTimeMillis() / 1000;
            for (String u : Store.urls(a, Store.PANEL_URLS)) cm.setCookie(u, Kolay.cookie(r.cookie, r.cookieExp, now));
            cm.flush();
        } catch (Exception ignored) {}
    }

    /** Eski cihaz token'ını sunucuda sil (en iyi çaba; ntfy kendi token'ını Bearer ile silebilir). */
    static void revokeAsync(final List<String> ntfyBases, final String token) {
        if (token == null || token.isEmpty()) return;
        new Thread(() -> {
            for (String b : ntfyBases) {
                if (!Kolay.safeUrl(b, Kolay.DNS)) continue;
                try {
                    java.util.Map<String, String> h = new java.util.HashMap<>();
                    h.put("Authorization", "Bearer " + token);
                    h.put("X-Token", token);
                    Net.Resp r = Net.req("DELETE", b + "/v1/account/token", h, null, 4000);
                    if (r.code < 500) return;
                } catch (Exception ignored) {}
            }
        }).start();
    }

    /** Ayarlar > "Bağlantıyı sıfırla / adresi değiştir": temalı onay → her şeyi sil → bu ekran. */
    static void confirmReset(final MainActivity a) {
        sheet(a, Language.text("Reset connection?", "Bağlantı sıfırlansın mı?"),
            Language.text("This removes the server address, notification credentials and session from this phone. Reconnect with the address and password.", "Sunucu adresi, bildirim anahtarı ve oturum bu telefondan silinir. Sonra adres ve parolayla yeniden bağlanırsınız."),
            Language.text("Reset", "Sıfırla"), () -> {
                List<String> nt = Store.urls(a, Store.NTFY_URLS);
                revokeAsync(nt, Store.get(a, Store.NTFY_TOKEN));
                String last = Store.lastAddress(a);
                NtfySync.stop();
                Store.resetAll(a);
                try { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); } catch (Exception ignored) {}
                NtfyJob.schedule(a, false);
                a.afterReset(last);
            });
    }

    /** Temalı onay kutusu (stok AlertDialog yerine). */
    static void sheet(final MainActivity a, String title, String msg, String okText, final Runnable onOk) {
        if (a.isFinishing() || a.isDestroyed()) return;
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(Ui.dp(20), 0, Ui.dp(20), 0);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(22), Ui.dp(20), Ui.dp(22), Ui.dp(20));
        card.setBackground(Th.box(Th.surface, Th.light ? 12 : 20, Th.line));
        card.addView(Ui.tv(a, title, 19, Th.ink, true));
        TextView m = Ui.tv(a, msg, 14, Th.ink2, false);
        m.setLineSpacing(0, 1.2f);
        card.addView(m, lp(8, 0));
        LinearLayout row = new LinearLayout(a);
        TextView no = Ui.button(a, Language.text("Cancel", "Vazgeç"), false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f); nl.rightMargin = Ui.dp(10);
        row.addView(no, nl);
        TextView yes = Ui.button(a, okText, true);
        row.addView(yes, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row, lp(18, 0));
        no.setOnClickListener(v -> d.dismiss());
        yes.setOnClickListener(v -> { d.dismiss(); onOk.run(); });
        wrap.addView(card, new LayoutParams(-1, -2));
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
}
