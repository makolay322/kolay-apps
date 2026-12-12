package io.github.makolay322.dosyalar;

import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Space;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** "Ağ" on the Dosyalar start page: saved Samba servers, the add/edit form and the LAN search. */
final class SmbUi {
    private SmbUi() {}

    /** Adds the section (label, one row per server with a ⋮ menu, one "Sunucu ekle" row) to {@code col}; {@code refresh} rebuilds the page. */
    static void section(Ctx c, LinearLayout col, Runnable refresh) {
        col.addView(Ui.label(c, "AĞ"), Ui.lp(-1, -2, c.dp(4), c.dp(14), 0, c.dp(8)));
        List<View> tiles = new ArrayList<>();
        for (SmbSource.Server s : SmbServers.all(c)) tiles.add(serverTile(c, s, refresh));
        tiles.add(addTile(c, refresh));
        for (int i = 0; i < tiles.size(); i += 3) {
            LinearLayout row = new LinearLayout(c.a);
            for (int j = i; j < i + 3; j++) {
                View v = j < tiles.size() ? tiles.get(j) : new Space(c.a);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                if (j > i) lp.setMarginStart(c.dp(Ui.GAP));
                row.addView(v, lp);
            }
            col.addView(row, Ui.lp(-1, -2, 0, 0, 0, c.dp(Ui.GAP)));
        }
    }

    private static View serverTile(Ctx c, SmbSource.Server s, Runnable refresh) {
        FrameLayout t = new FrameLayout(c.a);
        Ui.surface(c, t, c.p.surface, 20);
        t.setClickable(true);
        LinearLayout in = new LinearLayout(c.a);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER_HORIZONTAL);
        in.setPadding(c.dp(8), c.dp(14), c.dp(8), c.dp(12));
        in.addView(Ui.toneTile(c, Icon.Kind.SERVER, c.p.tone(2), 44, 22, Ui.R_TILE), new LinearLayout.LayoutParams(c.dp(44), c.dp(44)));
        TextView name = Ui.text(c, s.name, 13, c.p.ink, 600);
        name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.END);
        in.addView(name, Ui.lp(-2, -2, 0, c.dp(8), 0, 0));
        TextView host = Ui.text(c, s.host, 12, c.p.muted, 400);
        host.setSingleLine(true); host.setEllipsize(TextUtils.TruncateAt.END);
        in.addView(host, Ui.lp(-2, -2, 0, c.dp(2), 0, 0));
        t.addView(in, new FrameLayout.LayoutParams(-1, -2));
        Runnable menu = () -> Sheet.menu(c, s.name, new String[]{"Düzenle", "Sil"}, new Icon.Kind[]{Icon.Kind.SETTINGS, Icon.Kind.TRASH}, k -> {
            if (k == 0) form(c, s, null, null, refresh);
            else Sheet.confirm(c, "Sunucu silinsin mi?", "“" + s.name + "” ve kayıtlı parolası telefondan silinir. Sunucudaki dosyalara dokunulmaz.", "Sil", true,
                () -> { SmbServers.delete(c, s.id); refresh.run(); });
        });
        FrameLayout more = new FrameLayout(c.a);
        more.setBackground(Ui.ripple(c, 18));
        more.setClickable(true);
        more.setContentDescription("Sunucu seçenekleri");
        more.addView(Ui.icon(c, Icon.Kind.MORE, c.p.muted, 20), new FrameLayout.LayoutParams(c.dp(20), c.dp(20), Gravity.CENTER));
        more.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); menu.run(); });
        t.addView(more, new FrameLayout.LayoutParams(c.dp(48), c.dp(48), Gravity.TOP | Gravity.END));
        t.setContentDescription(s.name + ", " + s.host);
        t.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); c.nav.push(new BrowserScreen(SmbServers.source(s), "/", s.name)); });
        t.setOnLongClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.LONG_PRESS); menu.run(); return true; });
        Ui.press(t);
        return t;
    }

    private static View addTile(Ctx c, Runnable refresh) {
        LinearLayout t = new LinearLayout(c.a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(c.dp(8), c.dp(14), c.dp(8), c.dp(12));
        Ui.surface(c, t, c.p.surface, 20);
        t.setClickable(true);
        t.addView(Ui.softTile(c, Icon.Kind.PLUS, c.p.primarySoft, c.p.onPrimarySoft, 44, 22, Ui.R_TILE), new LinearLayout.LayoutParams(c.dp(44), c.dp(44)));
        TextView name = Ui.text(c, "Ekle", 13, c.p.ink, 600);
        name.setSingleLine(true);
        t.addView(name, Ui.lp(-2, -2, 0, c.dp(8), 0, 0));
        t.addView(Ui.text(c, "Yeni sunucu", 12, c.p.muted, 400), Ui.lp(-2, -2, 0, c.dp(2), 0, 0));
        t.setContentDescription("Sunucu ekle");
        t.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY);
            Sheet.menu(c, "Sunucu ekle", new String[]{"Elle ekle", "Ağda ara"}, new Icon.Kind[]{Icon.Kind.PLUS, Icon.Kind.SEARCH},
                k -> { if (k == 0) form(c, null, null, null, refresh); else discover(c, refresh); }); });
        Ui.press(t);
        return t;
    }

    // ------------------------------------------------------------ add / edit

    /** The server form: {@code s} to edit, or null with an optional {@code name}/{@code host} from the search. */
    private static void form(Ctx c, SmbSource.Server s, String name, String host, Runnable refresh) {
        Sheet sh = new Sheet(c, s == null ? "Samba sunucusu ekle" : "Sunucuyu düzenle");
        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        EditText eName = field(c, sh, "Görünen ad", text, s != null ? s.name : name);
        EditText eHost = field(c, sh, "Sunucu adresi", text | InputType.TYPE_TEXT_VARIATION_URI, s != null ? s.host : host);
        EditText ePort = field(c, sh, "Port (boş = 445)", InputType.TYPE_CLASS_NUMBER, s != null && s.port != 445 ? String.valueOf(s.port) : "");
        EditText eUser = field(c, sh, "Kullanıcı adı", text, s != null ? s.user : "");
        EditText ePass = field(c, sh, s != null && !s.guest ? "Parola (değiştirmek için yaz)" : "Parola", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "");
        ePass.setSaveEnabled(false);
        ePass.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        EditText eDom = field(c, sh, "Etki alanı (isteğe bağlı)", text, s != null ? s.domain : "");
        EditText eShares = field(c, sh, "Paylaşımlar (isteğe bağlı, virgülle; liste gelmezse)", text, s != null ? String.join(", ", s.shares) : "");
        boolean[] guest = {s != null && s.guest};
        View[] cred = {eUser, ePass, eDom};
        sh.toggle("Misafir olarak bağlan", guest[0], v -> { guest[0] = v; for (View x : cred) x.setVisibility(v ? View.GONE : View.VISIBLE); });
        for (View x : cred) x.setVisibility(guest[0] ? View.GONE : View.VISIBLE);
        TextView msg = Ui.text(c, "Parola telefonda şifreli saklanır. Yalnızca yerel ağdaki ya da Tailscale'deki sunuculara bağlanılır (Tailscale adresi elle girilir); SMB 2 ve 3 desteklenir (SMB1 güvensiz olduğu için yok).", 13, c.p.muted, 400);
        sh.body.addView(msg, Ui.lp(-1, -2, c.dp(4), c.dp(4), 0, c.dp(4)));
        boolean[] busy = {false};
        String[] forced = {null};   // host:port whose failed test the user may override; a changed address is tested again
        sh.actions("Vazgeç", "Kaydet", false, () -> {
            if (busy[0]) return;
            String h = eHost.getText().toString().trim(), extraShare = null;
            if (h.toLowerCase(Locale.ROOT).startsWith("smb://")) h = h.substring(6);
            h = h.replace('\\', '/');
            while (h.startsWith("/")) h = h.substring(1);
            int slash = h.indexOf('/');
            if (slash >= 0) { String rest = h.substring(slash + 1); extraShare = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest; h = h.substring(0, slash); }
            int port = 445;
            String ps = ePort.getText().toString().trim();
            if (h.matches("[^:\\[\\]]+:\\d+")) { ps = h.substring(h.indexOf(':') + 1); h = h.substring(0, h.indexOf(':')); }
            if (h.contains("@")) { error(c, msg, "Kullanıcı bilgilerini ayrı gir"); return; }
            if (h.isEmpty()) { error(c, msg, "Adres gerekli"); return; }
            if (!ps.isEmpty()) {
                try { port = Integer.parseInt(ps); } catch (NumberFormatException e) { port = -1; }
                if (port < 1 || port > 65535) { error(c, msg, "Port 1–65535 arasında olmalı"); return; }
            }
            List<String> shares = new ArrayList<>();
            for (String x : eShares.getText().toString().split(",")) { String t = x.trim().replace("/", ""); if (!t.isEmpty() && !shares.contains(t)) shares.add(t); }
            if (extraShare != null && !extraShare.isEmpty() && !shares.contains(extraShare)) shares.add(extraShare);
            String n = eName.getText().toString().trim();
            if (n.isEmpty()) n = h;
            String pass = ePass.getText().toString();
            String passToSave = s != null && !s.guest && pass.isEmpty() ? null : pass;       // empty while editing: keep the stored one
            if (!guest[0] && passToSave == null && (!h.equalsIgnoreCase(s.host) || port != s.port)) {
                error(c, msg, "Sunucu değişti. Parolayı yeniden gir."); return;
            }
            String passToTry = passToSave == null ? s.password : pass;
            SmbSource.Server trial = new SmbSource.Server("trial", n, h, port, eUser.getText().toString().trim(), guest[0] ? null : passToTry,
                eDom.getText().toString().trim(), guest[0], shares);
            Runnable save = () -> {
                try { SmbServers.save(c, s == null ? null : s.id, trial.name, trial.host, trial.port, trial.user, trial.guest ? null : passToSave, trial.domain, trial.guest, trial.shares); }
                catch (IllegalStateException e) { error(c, msg, "Sunucu güvenli biçimde kaydedilemedi."); return; }
                sh.dismiss();
                refresh.run();
            };
            String key = h.toLowerCase(Locale.ROOT) + ":" + port;
            if (key.equals(forced[0])) { save.run(); return; }
            forced[0] = null;
            busy[0] = true;
            error(c, msg, null);
            msg.setText("Bağlanılıyor…");
            c.io.execute(() -> {
                String res; boolean policy = false;
                try (SmbSource t = new SmbSource(trial, Lan::isLanOrTailscale)) { res = t.check(); }
                catch (SmbSource.Fatal e) { res = e.getMessage(); policy = true; }
                catch (IOException e) { res = null; String m = e.getMessage(); c.ui.post(() -> { forced[0] = key; error(c, msg, m + "\nYine de kaydetmek için Kaydet'e tekrar dokun."); }); }
                String fr = res; boolean fp = policy;
                c.ui.post(() -> {
                    busy[0] = false;
                    if (!sh.d.isShowing()) return;
                    if (fp) { forced[0] = null; error(c, msg, fr); return; }   // public address / unknown name: never saved
                    if (fr != null) { Files.toast(c, "Bağlandı: " + fr); save.run(); }
                });
            });
        });
        sh.show();
    }

    private static EditText field(Ctx c, Sheet sh, String hint, int type, String value) {
        EditText e = Ui.input(c, hint, type);
        if (value != null) e.setText(value);
        sh.body.addView(e, Ui.lp(-1, -2, 0, 0, 0, c.dp(8)));
        return e;
    }

    private static void error(Ctx c, TextView msg, String s) {
        if (s == null) { msg.setTextColor(c.p.muted); return; }
        msg.setTextColor(c.p.danger);
        msg.setText(s);
    }

    // ------------------------------------------------------------ LAN search

    private static void discover(Ctx c, Runnable refresh) {
        Sheet sh = new Sheet(c, "Ağdaki Samba sunucuları");
        TextView status = sh.text("Paylaşım ilanları aranıyor… (mDNS)");
        Set<String> seen = new HashSet<>();
        SmbDiscovery[] d = {null};
        d[0] = new SmbDiscovery(c, (name, ip) -> {
            if (!seen.add(ip)) return;
            sh.row(name.equals(ip) ? ip : name + " (" + ip + ")", Icon.Kind.NETSCAN, false, () -> form(c, null, name.equals(ip) ? null : name, ip, refresh));
        }, () -> status.setText(seen.isEmpty() ? "Sunucu bulunamadı. Adresi elle ekleyebilirsin." : "Arama bitti. Eklemek için birine dokun."));
        sh.d.setOnDismissListener(x -> d[0].stop());
        sh.show();
        d[0].start();
    }
}
