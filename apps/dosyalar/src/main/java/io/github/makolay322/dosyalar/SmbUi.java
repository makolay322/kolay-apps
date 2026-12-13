package io.github.makolay322.dosyalar;

import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.View;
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

    static void add(Ctx c, Runnable refresh) { form(c, null, null, null, refresh); }

    /** Adds the section (label, one row per server with a ⋮ menu, one "Sunucu ekle" row) to {@code col}; {@code refresh} rebuilds the page. */
    static void section(Ctx c, LinearLayout col, Runnable refresh) {
        col.addView(Ui.label(c, "Ağ"), Ui.lp(-1, -2, c.dp(4), c.dp(12), 0, c.dp(8)));
        for (SmbSource.Server server : SmbServers.all(c)) {
            LinearLayout row = Ui.navRow(c, Icon.Kind.SERVER, server.name, server.host, 2,
                () -> c.nav.push(new BrowserScreen(SmbServers.source(server), "/", server.name)));
            Runnable menu = () -> {
                Sheet options = new Sheet(c, server.name);
                options.row("Bağlantıyı test et", Icon.Kind.REFRESH, false, () -> test(c, server));
                options.row("Düzenle", Icon.Kind.SETTINGS, false, () -> form(c, server, null, null, refresh));
                options.row("Sil", Icon.Kind.TRASH, true, () -> Sheet.confirm(c, "Sunucu silinsin mi?",
                    "“" + server.name + "” ve kayıtlı parolası telefondan silinir. Sunucudaki dosyalara dokunulmaz.",
                    "Sil", true, () -> { SmbServers.delete(c, server.id); refresh.run(); }));
                options.show();
            };
            FilesScreen.trailing(c, row, Icon.Kind.MORE, "Sunucu seçenekleri", menu);
            row.setOnLongClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.LONG_PRESS); menu.run(); return true; });
            col.addView(row, Ui.lp(-1, c.dp(56), 0, 0, 0, c.dp(Ui.GAP)));
        }
        TextView add = Ui.button(c, "Sunucu ekle", Ui.Style.TONAL, Icon.Kind.PLUS);
        add.setOnClickListener(v -> add(c, refresh));
        TextView search = Ui.button(c, "Ağda ara", Ui.Style.TONAL, Icon.Kind.SEARCH);
        search.setOnClickListener(v -> discover(c, refresh));
        col.addView(Ui.pair(c, add, search, 48));
    }

    private static void test(Ctx c, SmbSource.Server server) {
        Sheet sheet = new Sheet(c, server.name);
        TextView status = sheet.text("Bağlantı deneniyor…");
        sheet.show();
        c.io.execute(() -> {
            String result;
            try (SmbSource probe = new SmbSource(server, Lan::isLanOrTailscale)) {
                result = "Bağlandı · " + probe.check();
            } catch (IOException e) { result = e.getMessage(); }
            catch (RuntimeException e) { result = "Bağlanılamadı. Sunucu ayarlarını kontrol et."; }
            String message = result;
            c.ui.post(() -> { if (sheet.d.isShowing()) status.setText(message); });
        });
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
