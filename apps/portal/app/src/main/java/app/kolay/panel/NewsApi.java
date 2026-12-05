package app.kolay.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Haber API istemcisi + ayrıştırma (saf Java). Sözleşme: /api/items, /api/refresh, /api/status; Authorization: Bearer. */
final class NewsApi {
    static final class Src { String name, url; }
    static final class Item {
        long id; String title, summary, url, image, source, category; int importance; long ts; List<Src> sources = new ArrayList<>();
    }
    static final class Page { List<Item> items = new ArrayList<>(); long nextBeforeId = -1; }
    static final class Status { boolean running; long lastRun; int newItems, pending; String error; }

    final String base, token;
    NewsApi(String base, String token) { this.base = base; this.token = token; }

    private String auth() { return "Bearer " + token; }

    Page items(long beforeId, int limit) throws Exception {
        String u = base + "/api/items?limit=" + limit + (beforeId > 0 ? "&before_id=" + beforeId : "");
        Net.Resp r = Net.req("GET", u, auth(), null, 6000);
        if (r.code == 401 || r.code == 403) throw new Exception("Token reddedildi (" + r.code + ")");
        if (r.code != 200) throw new Exception("Sunucu hatası " + r.code);
        return parsePage(r.body);
    }
    /** @return "started" | "running" */
    String refresh() throws Exception {
        Net.Resp r = Net.req("POST", base + "/api/refresh", auth(), "", 6000);
        if (r.code == 401 || r.code == 403) throw new Exception("Token reddedildi (" + r.code + ")");
        if (r.code >= 300) throw new Exception("Sunucu hatası " + r.code);
        String s = Json.str(Json.obj(Json.parse(r.body)), "status");
        return s == null ? "started" : s;
    }
    Status status() throws Exception {
        Net.Resp r = Net.req("GET", base + "/api/status", auth(), null, 6000);
        if (r.code != 200) throw new Exception("Sunucu hatası " + r.code);
        return parseStatus(r.body);
    }

    static Page parsePage(String body) {
        Map<String, Object> o = Json.obj(Json.parse(body));
        if (o == null) throw new IllegalArgumentException("nesne bekleniyordu");
        Page p = new Page();
        List<Object> a = Json.arr(o.get("items"));
        if (a != null) for (Object x : a) {
            Map<String, Object> m = Json.obj(x); if (m == null) continue;
            Item it = new Item();
            it.id = Json.lng(m, "id", 0); it.title = nz(Json.str(m, "title")); it.summary = nz(Json.str(m, "summary"));
            it.url = Json.str(m, "url"); it.image = Json.str(m, "image"); it.source = nz(Json.str(m, "source"));
            it.category = nz(Json.str(m, "category")); it.importance = (int) Json.lng(m, "importance", 0); it.ts = Json.lng(m, "ts", 0);
            if (it.image != null && it.image.trim().isEmpty()) it.image = null;
            List<Object> ss = Json.arr(m.get("sources"));
            if (ss != null) for (Object y : ss) {
                Map<String, Object> sm = Json.obj(y); if (sm == null) continue;
                Src s = new Src(); s.name = nz(Json.str(sm, "name")); s.url = Json.str(sm, "url"); it.sources.add(s);
            }
            if (it.id != 0) p.items.add(it);
        }
        p.nextBeforeId = Json.lng(o, "next_before_id", -1);
        return p;
    }

    static Status parseStatus(String body) {
        Map<String, Object> o = Json.obj(Json.parse(body));
        Status s = new Status();
        s.running = Json.bool(o, "running"); s.lastRun = Json.lng(o, "last_run", 0);
        s.newItems = (int) Json.lng(o, "new_items", 0); s.pending = (int) Json.lng(o, "pending", 0); s.error = Json.str(o, "error");
        return s;
    }
    private static String nz(String s) { return s == null ? "" : s; }
}
