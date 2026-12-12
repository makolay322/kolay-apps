package app.kolay.panel;

import java.util.Map;

/** ntfy JSON akış satırı ayrıştırma (saf Java). */
final class NtfyMsg {
    String id, topic, title, message, click, tags;
    long time; int priority = 3;

    boolean urgent() { return "acil".equals(topic); }

    /** Yalnız event=message satırları; keepalive/open/hatalı satır -> null. */
    static NtfyMsg parse(String line) {
        try {
            Map<String, Object> o = Json.obj(Json.parse(line));
            if (o == null || !"message".equals(Json.str(o, "event"))) return null;
            NtfyMsg m = new NtfyMsg();
            m.id = Json.str(o, "id"); m.topic = Json.str(o, "topic");
            if (m.id == null || (!m.urgent() && !"bilgi".equals(m.topic))) return null;
            m.title = Json.str(o, "title"); m.message = Json.str(o, "message") == null ? "" : Json.str(o, "message");
            m.click = Json.str(o, "click"); m.time = Json.lng(o, "time", System.currentTimeMillis() / 1000);
            m.priority = (int) Json.lng(o, "priority", 3);
            if (m.priority < 1 || m.priority > 5) m.priority = 3;
            java.util.List<Object> t = Json.arr(o.get("tags"));
            if (t != null) { StringBuilder b = new StringBuilder(); for (Object x : t) { if (b.length() > 0) b.append(','); b.append(x); } m.tags = b.toString(); }
            return m;
        } catch (RuntimeException e) { return null; }
    }

    /** Tek gruplu gelen kutusu: tüm konular (acil, bilgi) "sunucu" grubunda; ayrım konu adı ve önceliktedir. */
    static String group(String topic) { return "sunucu"; }
}
