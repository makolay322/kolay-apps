package io.github.makolay322.dosyalar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Saved Samba servers. Name, address, user, domain and hand-added shares live in the app's private preferences; the password
 * only in the encrypted secret store ({@code SecretStore}, Android Keystore), under "smb_" + id. One {@link SmbSource} per server
 * is kept for the whole app run, so every screen shares its connection.
 */
final class SmbServers {
    private SmbServers() {}

    private static final Map<String, SmbSource> OPEN = new HashMap<>();

    static List<SmbSource.Server> all(Ctx c) {
        List<SmbSource.Server> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Files.prefs(c.a).getString("smb", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                List<String> shares = new ArrayList<>();
                JSONArray sh = o.optJSONArray("shares");
                if (sh != null) for (int k = 0; k < sh.length(); k++) shares.add(sh.getString(k));
                String id = o.getString("id");
                boolean guest = o.optBoolean("guest");
                out.add(new SmbSource.Server(id, o.optString("name"), o.getString("host"), o.optInt("port", 445), o.optString("user"),
                    guest ? null : password(c, id), o.optString("domain"), guest, shares));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    /** A queued transfer must never be redirected by editing a server's endpoint or account. */
    static SmbSource.Server save(Ctx c, String id, String name, String host, int port, String user, String password, String domain, boolean guest, List<String> shares) {
        List<SmbSource.Server> all = all(c);
        String oldId = id;
        for (SmbSource.Server prior : all) {
            if (!prior.id.equals(id)) continue;
            boolean newHost = !prior.host.equalsIgnoreCase(host) || prior.port != port;
            if (newHost || prior.guest != guest || !prior.user.equals(user) || !prior.domain.equals(domain)) {
                if (!guest && password == null) {
                    if (newHost) throw new IllegalStateException(Label.PASSWORD_REQUIRED_FOR_NEW_SERVER.text());
                    password = prior.password;
                }
                id = null;
            }
            break;
        }
        if (id == null) id = UUID.randomUUID().toString();
        if (guest) new SecretStore(c.a).set("smb_" + id, "");
        else if (password != null) new SecretStore(c.a).set("smb_" + id, password);
        JSONArray a = new JSONArray();
        boolean replaced = false;
        try {
            for (SmbSource.Server s : all) {
                if (s.id.equals(oldId)) { a.put(json(id, name, host, port, user, domain, guest, shares)); replaced = true; }
                else a.put(json(s.id, s.name, s.host, s.port, s.user, s.domain, s.guest, s.shares));
            }
            if (!replaced) a.put(json(id, name, host, port, user, domain, guest, shares));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        Files.prefs(c.a).edit().putString("smb", a.toString()).apply();
        if (oldId != null) {
            drop(oldId);
            if (!id.equals(oldId)) new SecretStore(c.a).set("smb_" + oldId, "");
        }
        for (SmbSource.Server s : all(c)) if (s.id.equals(id)) return s;
        throw new IllegalStateException("not saved");
    }

    static String label(Ctx c, String id) {
        try {
            JSONArray entries = new JSONArray(Files.prefs(c.a).getString("smb", "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONObject server = entries.getJSONObject(i);
                if (id.equals(server.getString("id"))) return "SMB · " + server.getString("name");
            }
        } catch (JSONException ignored) { }
        return Label.SMB_SERVER_NOT_FOUND.text();
    }

    static void delete(Ctx c, String id) {
        JSONArray a = new JSONArray();
        try {
            for (SmbSource.Server s : all(c)) if (!s.id.equals(id)) a.put(json(s.id, s.name, s.host, s.port, s.user, s.domain, s.guest, s.shares));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        Files.prefs(c.a).edit().putString("smb", a.toString()).apply();
        new SecretStore(c.a).set("smb_" + id, "");
        drop(id);
    }

    /** The shared source for {@code s} (created on first use). */
    static synchronized SmbSource source(SmbSource.Server s) {
        SmbSource src = OPEN.get(s.id);
        if (src == null) { src = new SmbSource(s, Lan::isLanOrTailscale); OPEN.put(s.id, src); }
        return src;
    }

    private static synchronized void drop(String id) {
        SmbSource old = OPEN.remove(id);
        if (old == null) return;
        if (Files.clipSrc == old) {
            Files.clip.clear();
            Files.clipSrc = LocalSource.INSTANCE;
        }
        new Thread(old::close).start();
    }

    private static String password(Ctx c, String id) {
        return new SecretStore(c.a).get("smb_" + id);
    }

    private static JSONObject json(String id, String name, String host, int port, String user, String domain, boolean guest, List<String> shares) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("name", name).put("host", host).put("port", port).put("user", user).put("domain", domain).put("guest", guest);
        JSONArray sh = new JSONArray();
        for (String s : shares) if (!s.trim().isEmpty()) sh.put(s.trim());
        o.put("shares", sh);
        return o;
    }
}
