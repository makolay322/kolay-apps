package io.github.makolay322.dosyalar;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Pending work only. Never serialize a connection, activity, password or exception. */
final class JobStore extends SQLiteOpenHelper {
    enum Kind {
        IMPORT(Label.SAVING, Label.SAVED), COPY(Label.COPYING, Label.COPIED), MOVE(Label.MOVING, Label.MOVED),
        DELETE(Label.DELETING, Label.DELETED), ZIP(Label.COMPRESSING, Label.COMPRESSED),
        UNZIP(Label.EXTRACTING, Label.EXTRACTED);

        final Label title, verb;
        Kind(Label title, Label verb) { this.title = title; this.verb = verb; }
    }

    static final class Task {
        long id;
        final Kind kind;
        final String from, to, target;
        final List<String> paths;
        // Android grants are temporary. Keep the payload and all sender URIs out of SQLite.
        private List<Ops.Incoming> incoming;
        int offset;

        static Task incoming(List<Ops.Incoming> batch, FileSource to, String target) {
            List<String> entries = new ArrayList<>();
            for (int i = 1; i <= batch.size(); i++) entries.add(Label.ITEM.text() + i);
            Task task = new Task(Kind.IMPORT, "share", entries, key(to), target);
            task.incoming = new ArrayList<>(batch);
            return task;
        }

        boolean expired() { return kind == Kind.IMPORT && incoming == null; }
        String original, backup, stage;

        Task(Kind kind, FileSource from, List<String> paths, FileSource to, String target) {
            this(kind, key(from), new ArrayList<>(paths), key(to), target);
        }

        private Task(Kind kind, String from, List<String> paths, String to, String target) {
            this.kind = kind;
            this.from = from;
            this.paths = paths;
            this.to = to;
            this.target = target;
        }

        String description(Ctx c) {
            String first = paths.get(Math.min(offset, paths.size() - 1));
            String detail = (paths.size() - offset) + Label.ITEMS_SEPARATOR.text() + first;
            if (kind == Kind.DELETE) {
                for (int i = offset + 1; i < Math.min(paths.size(), offset + 10); i++)
                    detail += "\n" + paths.get(i);
                if (paths.size() - offset > 10) detail += "\n…";
            }
            if (target != null) detail += Label.DESTINATION.text() + label(c, to) + " · " + target;
            if (backup != null) detail += Label.PREVIOUS_FILE_BACKUP.text() + backup;
            if (stage != null) detail += Label.TEMPORARY_LOCATION.text() + stage;
            return label(c, from) + " · " + detail;
        }

        static String label(Ctx c, String key) {
            if (key.equals("share")) return Label.ANDROID_SHARE.text();
            if (key.equals("local")) return Label.DEVICE.text();
            if (key.startsWith("tree:")) return android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(key.substring(5)));
            return SmbServers.label(c, key.substring(4));
        }

        Ops.Result execute(Ctx c, Ops.Progress progress, Ops.Resolver resolver) throws IOException {
            FileSource dst = resolve(c, to);
            recover(dst, progress);
            if (expired()) {
                Ops.Result expired = new Ops.Result();
                expired.cancelled = true;
                return expired;
            }
            if (kind == Kind.IMPORT)
                return Ops.importStreams(incoming.subList(offset, incoming.size()), dst, target, resolver, progress);
            FileSource src = to.equals(from) ? dst : resolve(c, from);
            List<String> remaining = paths.subList(offset, paths.size());
            switch (kind) {
                case COPY: case MOVE:
                    return Ops.transfer(src, remaining, dst, target, kind == Kind.MOVE, resolver, progress);
                case DELETE: return Ops.delete(src, remaining, progress);
                case ZIP: return Ops.zip(src, remaining, target, progress);
                case UNZIP: return Ops.unzip(src, remaining.get(0), target, progress);
                default: throw new AssertionError(kind);
            }
        }

        /** Retry is explicit. Only clean up a private staging name recorded after exclusive creation. */
        void recover(FileSource dst, Ops.Progress progress) throws IOException {
            if (backup != null) {
                // A process death between the two renames must not lose the old destination.
                if (dst.stat(backup) != null) {
                    if (dst.stat(original) == null) dst.rename(backup, original);
                    else throw new IOException(Label.DESTINATION_AND_BACKUP_EXIST_SHOW_HIDDEN.text() + backup);
                }
                progress.replacing(null, null);
            }
            if (stage != null) {
                if (!FileSource.name(stage).matches("[.]kolay-[a-f0-9-]{36}[.]kolay-part") || dst.isLink(stage))
                    throw new IOException(Label.CANNOT_VERIFY_TEMPORARY_LOCATION.text());
                FileItem partial = dst.stat(stage);
                if (partial != null) {
                    if (partial.dir != (kind == Kind.UNZIP)) throw new IOException(Label.TEMPORARY_LOCATION_CHANGED.text());
                    Ops.Result clean = Ops.delete(dst, java.util.Collections.singletonList(stage), new Ops.Progress() {
                        @Override public boolean cancelled() { return progress.cancelled(); }
                        @Override public void update(String name, long done, long total) {
                            progress.update(Label.CLEANING_UP_TEMPORARY_COPY.text(), 0, 0);
                        }
                    });
                    if (clean.cancelled || !clean.errors.isEmpty()) throw new IOException(Label.CANNOT_CLEAN_UP_TEMPORARY_COPY.text());
                }
                progress.staging(null);
            }
        }

        void rescan(Context context) {
            List<String> changed = new ArrayList<>();
            if (from.equals("local") && (kind == Kind.DELETE || kind == Kind.MOVE)) changed.addAll(paths);
            if (to.equals("local") && target != null) changed.add(target);
            Files.rescan(context, changed);
        }
    }

    static String key(FileSource source) {
        if (source instanceof LocalSource) return "local";
        if (source instanceof SafSource) return "tree:" + ((SafSource) source).tree();
        return "smb:" + ((SmbSource) source).server.id;
    }

    static FileSource resolve(Ctx c, String key) throws IOException {
        if (key.equals("local") && Files.hasAccess(c.a)) return LocalSource.INSTANCE;
        if (key.startsWith("tree:")) {
            Uri tree = Uri.parse(key.substring(5));
            for (android.content.UriPermission grant : c.a.getContentResolver().getPersistedUriPermissions())
                if (grant.isReadPermission() && tree.equals(grant.getUri())) return SafSource.get(c.a, tree);
        }
        if (key.startsWith("smb:")) {
            for (SmbSource.Server server : SmbServers.all(c))
                if (key.equals("smb:" + server.id)) return SmbServers.source(server);
            throw new IOException(Label.SAVED_SERVER_NOT_FOUND.text());
        }
        throw new IOException(Label.RENEW_STORAGE_ACCESS_OR_SELECT_THE.text());
    }

    JobStore(Context c) { super(c.getApplicationContext(), "operations.db", null, 2); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pending (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, src TEXT, " +
            "paths TEXT, dst TEXT, target TEXT, completed INTEGER DEFAULT 0, original TEXT, backup TEXT, stage TEXT)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE pending ADD COLUMN stage TEXT");
    }

    void add(Task task) {
        ContentValues v = new ContentValues();
        v.put("kind", task.kind.name());
        v.put("src", task.from);
        v.put("paths", new JSONArray(task.paths).toString());
        v.put("dst", task.to);
        v.put("target", task.target);
        task.id = getWritableDatabase().insertOrThrow("pending", null, v);
    }

    void staging(Task task, String path) throws IOException {
        ContentValues v = new ContentValues();
        v.put("stage", path);
        update(task, v);
        task.stage = path;
    }

    private void update(Task task, ContentValues v) throws IOException {
        if (getWritableDatabase().update("pending", v, "id=?", new String[]{Long.toString(task.id)}) != 1)
            throw new IOException(Label.TASK_NOT_FOUND.text());
    }

    void checkpoint(Task task, int completed, String original, String backup) throws IOException {
        ContentValues v = new ContentValues();
        v.put("completed", completed);
        v.put("original", original);
        v.put("backup", backup);
        if (completed > task.offset) v.putNull("stage");
        update(task, v);
        if (completed > task.offset) task.stage = null;
        task.offset = completed;
        task.original = original;
        task.backup = backup;
    }

    void remove(Task task) {
        getWritableDatabase().delete("pending", "id=?", new String[]{Long.toString(task.id)});
    }

    List<Task> pending() throws JSONException {
        List<Task> tasks = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT id,kind,src,paths,dst,target,completed,original,backup,stage FROM pending ORDER BY id", null)) {
            while (rows.moveToNext()) {
                List<String> paths = new ArrayList<>();
                JSONArray names = new JSONArray(rows.getString(3));
                for (int i = 0; i < names.length(); i++) paths.add(names.getString(i));
                Task t = new Task(Kind.valueOf(rows.getString(1)), rows.getString(2), paths, rows.getString(4), rows.getString(5));
                t.id = rows.getLong(0);
                t.offset = rows.getInt(6);
                t.original = rows.getString(7);
                t.backup = rows.getString(8);
                t.stage = rows.getString(9);
                if (t.offset < paths.size()) tasks.add(t);
            }
        }
        return tasks;
    }
}
