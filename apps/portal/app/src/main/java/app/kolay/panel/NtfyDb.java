package app.kolay.panel;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Yerel bildirim geçmişi (SQLite). */
final class NtfyDb extends SQLiteOpenHelper {
    private static NtfyDb inst;
    static synchronized NtfyDb get(Context c) { if (inst == null) inst = new NtfyDb(c.getApplicationContext()); return inst; }
    private NtfyDb(Context c) { super(c, "ntfy.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE msg(id TEXT PRIMARY KEY, topic TEXT NOT NULL, grp TEXT NOT NULL, title TEXT, body TEXT, prio INTEGER, time INTEGER, click TEXT, read INTEGER DEFAULT 0)");
        d.execSQL("CREATE INDEX msg_time ON msg(time DESC)");
    }
    @Override public void onUpgrade(SQLiteDatabase d, int o, int n) {}

    static final class Row { String id, topic, grp, title, body, click; int prio; long time; boolean read; }

    /** @return true = yeni kayıt */
    boolean insert(NtfyMsg m, boolean read) {
        ContentValues v = new ContentValues();
        v.put("id", m.id); v.put("topic", m.topic); v.put("grp", NtfyMsg.group(m.topic)); v.put("title", m.title); v.put("body", m.message);
        v.put("prio", m.priority); v.put("time", m.time); v.put("click", m.click); v.put("read", read ? 1 : 0);
        boolean ok = getWritableDatabase().insertWithOnConflict("msg", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
        if (ok) getWritableDatabase().execSQL("DELETE FROM msg WHERE id IN (SELECT id FROM msg ORDER BY time DESC LIMIT -1 OFFSET 1500)");
        return ok;
    }
    List<Row> list(String grp, int limit) {
        List<Row> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,topic,grp,title,body,prio,time,click,read FROM msg WHERE grp=? ORDER BY time DESC LIMIT " + limit, new String[]{grp})) {
            while (c.moveToNext()) {
                Row r = new Row(); r.id = c.getString(0); r.topic = c.getString(1); r.grp = c.getString(2); r.title = c.getString(3); r.body = c.getString(4);
                r.prio = c.getInt(5); r.time = c.getLong(6); r.click = c.getString(7); r.read = c.getInt(8) == 1; out.add(r);
            }
        }
        return out;
    }
    int unread() { return unread(null); }
    int unread(String grp) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM msg WHERE read=0 AND grp=?", new String[]{grp == null ? "sunucu" : grp})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }
    void markRead(String id) { getWritableDatabase().execSQL("UPDATE msg SET read=1 WHERE id=?", new Object[]{id}); }
    void markAllRead(String grp) {
        if (grp == null) getWritableDatabase().execSQL("UPDATE msg SET read=1 WHERE read=0");
        else getWritableDatabase().execSQL("UPDATE msg SET read=1 WHERE read=0 AND grp=?", new Object[]{grp});
    }
}
