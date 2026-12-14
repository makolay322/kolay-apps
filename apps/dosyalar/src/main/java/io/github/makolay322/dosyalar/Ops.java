package io.github.makolay322.dosyalar;

import java.io.FilterInputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * File operations over any {@link FileSource} (pure Java; runs on a worker thread). Data-safety rules:
 * a file is written under a hidden temporary name, its size is checked against the source, and only then renamed into
 * place; a replaced file is kept aside until the new one is in place; a move deletes the source only after a verified copy
 * (a move inside one volume is a plain rename). Cancelling removes the partial file and keeps everything finished so far.
 */
public final class Ops {
    public enum Conflict { REPLACE, SKIP, KEEP_BOTH }

    /** Asked (on the worker thread) when the target name exists; may block for the user's answer. */
    public interface Resolver { Conflict resolve(FileItem existing, FileItem incoming); }

    public interface Progress {
        void update(String name, long done, long total);
        boolean cancelled();
        default void staging(String path) throws IOException {}
        default void replacing(String original, String backup) throws IOException {}
        default void completed(int count) throws IOException {}
    }

    public static final class Result {
        public int done, skipped;
        public boolean cancelled;
        public final List<String> errors = new ArrayList<>();
    }

    static final class Cancelled extends IOException { Cancelled() { super("cancelled"); } }

    private static final int MAX_DEPTH = 64;   // guards against link loops
    static final String PART = ".kolay-part", OLD = ".kolay-old";

    private final Progress pr;
    private final Result res = new Result();
    private long done, total;
    private int processed;

    private Ops(Progress pr) { this.pr = pr; }

    // ---------------------------------------------------------------- copy / move

    /** Copies (or moves) {@code paths} of {@code src} into {@code dstDir} of {@code dst}. */
    public static Result transfer(FileSource src, List<String> paths, FileSource dst, String dstDir, boolean move, Resolver r, Progress p) {
        Ops o = new Ops(p);
        try {
            for (String s : paths) if (!(move && inside(paths, s))) o.total += measure(src, s, p::cancelled)[0];
            for (String s : paths) {
                o.check();
                if (move && inside(paths, s)) { p.completed(++o.processed); continue; }   // moves with its selected folder
                FileItem it = src.stat(s);
                if (it == null) { o.res.errors.add(FileSource.name(s) + Label.NOT_FOUND.text()); break; }
                if (it.dir && containsTarget(src, it.path, dst, dstDir)) {
                    o.res.errors.add(it.name + Label.CANNOT_COPY_A_FOLDER_INTO_ITSELF.text());
                    break;
                }
                if (o.transferOne(src, it, dst, dstDir, move, r, 0)) o.res.done++;
                if (!o.res.errors.isEmpty()) break;
                p.completed(++o.processed);
            }
        } catch (Cancelled e) { o.res.cancelled = true; }
        catch (IOException e) { o.res.errors.add(String.valueOf(e.getMessage())); }
        return o.res;
    }

    private static boolean containsTarget(FileSource src, String path, FileSource dst, String dir) throws IOException {
        if (src == dst && FileSource.within(dir, path)) return true;
        for (String parent = dir; ; parent = FileSource.parent(parent)) {
            if (src.sameItem(path, dst, parent)) return true;
            if (parent.equals("/")) return false;
        }
    }

    /** @return true if the item (and everything inside it) arrived. */
    private boolean transferOne(FileSource src, FileItem it, FileSource dst, String dstDir, boolean move, Resolver r, int depth) throws Cancelled {
        try {
            if (depth > MAX_DEPTH) throw new IOException(Label.FOLDER_TOO_DEEP.text());
            check();
            if (badName(it.name) != null) throw new IOException(Label.INVALID_NAME.text());
            String target = FileSource.child(dstDir, it.name);
            if (dst.isLink(target)) throw new IOException(Label.DESTINATION_IS_A_LINK.text());
            FileItem ex = dst.stat(target);
            boolean merge = false, replace = false;
            if (ex != null) {
                if (src.sameItem(it.path, dst, target)) {          // onto itself: a move is a no-op, a copy gets a new name
                    if (move) { skip(src, it); return true; }
                    target = FileSource.child(dstDir, uniqueName(dst, dstDir, it.name));
                } else {
                    Conflict c = r.resolve(ex, it);
                    check();
                    if (c == Conflict.SKIP) { res.skipped++; skip(src, it); return false; }
                    if (c == Conflict.KEEP_BOTH) target = FileSource.child(dstDir, uniqueName(dst, dstDir, it.name));
                    else if (ex.dir != it.dir) throw new IOException(Label.DIFFERENT_ITEM_TYPE_WITH_SAME_NAME.text());
                    else if (it.dir) merge = true;
                    else replace = true;
                }
            }
            if (move && src == dst && !merge && !replace) {
                long bytes = it.dir ? measure(src, it.path, pr::cancelled)[0] : it.size;
                try { src.rename(it.path, target); done += bytes; pr.update(it.name, done, total); return true; }
                catch (IOException e) {
                    // A server may have applied the rename before the connection dropped.
                    if (src.stat(it.path) == null || dst.stat(target) != null) throw e;
                }
            }
            if (it.dir) {
                if (src.isLink(it.path)) throw new IOException(Label.CANNOT_MOVE_FOLDER_LINK_TO_ANOTHER.text());
                if (!merge) dst.mkdir(target);
                boolean ok = true;
                for (FileItem ch : src.list(it.path)) {
                    ok &= transferOne(src, ch, dst, target, move, r, depth + 1);
                    if (!res.errors.isEmpty()) return false;
                }
                if (move && ok) {
                    check();
                    FileItem folder = dst.stat(target);
                    if (folder == null || !folder.dir || !src.list(it.path).isEmpty())
                        throw new IOException(Label.FOLDER_CHANGED_AND_WAS_NOT_DELETED.text());
                    src.delete(it.path);
                }
                return ok;
            }
            if (move && it.size < 0) throw new IOException(Label.COPY_DOCUMENTS_OF_UNKNOWN_SIZE_FIRST.text());
            copyFile(src, it, dst, target, replace, move);
            if (move) {
                check();
                if (!unchanged(it, src.stat(it.path))) throw new IOException(Label.SOURCE_CHANGED_AND_WAS_NOT_DELETED.text());
                src.delete(it.path);
            }
            return true;
        } catch (Cancelled e) {
            throw e;
        } catch (IOException e) {
            res.errors.add(it.name + ": " + e.getMessage());
            return false;
        }
    }

    static String temporary(String dir, String suffix) {
        return FileSource.child(dir, ".kolay-" + UUID.randomUUID() + suffix);
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private void verifyContent(FileSource source, String path, byte[] expected) throws IOException {
        MessageDigest hash = sha256();
        try (InputStream in = source.openRead(path)) {
            byte[] buf = new byte[256 * 1024];
            for (int n; (n = in.read(buf)) != -1; ) {
                check();
                hash.update(buf, 0, n);
            }
        }
        if (!MessageDigest.isEqual(expected, hash.digest())) throw new IOException(Label.CANNOT_VERIFY_CONTENTS.text());
    }

    private void copyFile(FileSource src, FileItem it, FileSource dst, String target, boolean replace, boolean move) throws IOException {
        String dir = FileSource.parent(target);
        long free = dst.available(dir);
        if (free >= 0 && it.size > free) throw new IOException(Label.INSUFFICIENT_DESTINATION_SPACE.text());
        String tmp = temporary(dir, PART);
        boolean created = false;
        try {
            long n;
            MessageDigest hash = sha256();
            try (InputStream in = new DigestInputStream(src.openRead(it.path), hash); OutputStream out = dst.openWrite(tmp)) {
                created = true;
                pr.staging(tmp);
                n = pump(in, out, it.name);
            }
            check();
            FileItem written = dst.stat(tmp);
            if (written == null || written.size != n || (it.size >= 0 && it.size != n)
                    || !unchanged(it, src.stat(it.path))) throw new IOException(Label.CANNOT_VERIFY_COPY.text());
            byte[] digest = hash.digest();
            if (move || replace) pr.update(Label.VERIFYING.text() + it.name, done, total);
            check();
            commit(dst, tmp, target, replace, move || replace ? digest : null, n, src, it);
            created = false;
        } finally {
            if (created) quietDelete(dst, tmp);
        }
    }

    private static boolean unchanged(FileItem before, FileItem after) {
        return after != null && !after.dir && before.size == after.size && before.modified == after.modified;
    }

    /** Moves the verified temporary file into place; a replaced file is kept aside until the new one is there. */
    private void commit(FileSource dst, String tmp, String target, boolean replace, byte[] digest, long size,
                        FileSource src, FileItem input) throws IOException {
        String old = null;
        if (replace) {
            old = temporary(FileSource.parent(target), OLD);
            pr.replacing(target, old);
            dst.rename(target, old);
        }
        boolean published = false;
        try {
            // Different server names or providers can expose the same file. Moving the old
            // destination aside must not have moved the input with it.
            if (replace && src != null && !unchanged(input, src.stat(input.path)))
                throw new IOException(Label.SOURCE_CHANGED_OR_IDENTICAL_TO_DESTINATION.text());
            dst.rename(tmp, target);
            published = true;
            if (digest != null) {
                FileItem result = dst.stat(target);
                if (result == null || result.dir || result.size != size) throw new IOException(Label.CANNOT_VERIFY_DESTINATION.text());
                verifyContent(dst, target, digest);
                if (src != null) verifyContent(src, input.path, digest);
                check();
            }
        } catch (IOException e) {
            // A failed rename may actually have succeeded on the server. Never overwrite an ambiguous target.
            if (published) dst.rename(target, tmp);
            if (old != null) {
                dst.rename(old, target);
                pr.replacing(null, null);
            }
            throw e;
        }
        if (old != null) {
            dst.delete(old);
            pr.replacing(null, null);
        }
    }

    private long pump(InputStream in, OutputStream out, String name) throws IOException {
        byte[] buf = new byte[256 * 1024];
        long n = 0;
        for (int k; (k = in.read(buf)) > 0; ) {
            check();
            out.write(buf, 0, k);
            n += k; done += k;
            pr.update(name, done, total);
        }
        return n;
    }

    /** Counts a skipped item's bytes as processed so the bar still reaches the end. */
    private void skip(FileSource s, FileItem it) throws Cancelled {
        done += it.dir ? measure(s, it.path, pr::cancelled)[0] : it.size;
        pr.update(it.name, done, total);
    }

    // ---------------------------------------------------------------- import (share target)

    /** A file arriving from outside the file sources (e.g. a shared content:// stream). */
    public interface Incoming {
        /** The sender's suggested name (sanitized again here). */
        String name();
        /** Declared size, or -1 if unknown. */
        long size();
        InputStream open() throws IOException;
    }

    /** Writes {@code in} into {@code dstDir} of {@code dst} (same temp-name, verify, rename rules as a copy). Unknown sizes show an indeterminate bar. */
    public static Result importStreams(List<Incoming> in, FileSource dst, String dstDir, Resolver r, Progress p) {
        Ops o = new Ops(p);
        long sum = 0;
        boolean known = true;
        for (Incoming i : in) { if (i.size() < 0) known = false; else sum += i.size(); }
        o.total = known ? sum : 0;
        try {
            for (Incoming i : in) {
                o.check();
                if (o.importOne(i, dst, dstDir, r)) o.res.done++;
                if (!o.res.errors.isEmpty()) break;
                p.completed(++o.processed);
            }
        } catch (Cancelled e) { o.res.cancelled = true; }
        catch (IOException e) { o.res.errors.add(Label.CANNOT_UPDATE_ENTRY.text()); }
        return o.res;
    }

    private boolean importOne(Incoming in, FileSource dst, String dstDir, Resolver r) throws Cancelled {
        String name = cleanName(in.name());
        if (name == null) name = Label.SHARED_FILE_NAME.text();
        long declared = in.size();
        try {
            String target = FileSource.child(dstDir, name);
            if (dst.isLink(target)) throw new IOException(Label.DESTINATION_IS_A_LINK.text());
            FileItem ex = dst.stat(target);
            boolean replace = false;
            if (ex != null) {
                Conflict c = r.resolve(ex, new FileItem(target, false, Math.max(0, declared), System.currentTimeMillis()));
                check();
                if (c == Conflict.SKIP) { res.skipped++; done += Math.max(0, declared); pr.update(name, done, total); return false; }
                if (c == Conflict.KEEP_BOTH) { name = uniqueName(dst, dstDir, name); target = FileSource.child(dstDir, name); }
                else if (ex.dir) throw new IOException(Label.FOLDER_WITH_SAME_NAME_EXISTS.text());
                else replace = true;
            }
            long free = dst.available(dstDir);
            if (free >= 0 && declared > free) throw new IOException(Label.INSUFFICIENT_DESTINATION_SPACE.text());
            String tmp = temporary(dstDir, PART);
            boolean created = false;
            try {
                long n;
                MessageDigest hash = sha256();
                try (InputStream is = new DigestInputStream(in.open(), hash); OutputStream out = dst.openWrite(tmp)) {
                    created = true;
                    pr.staging(tmp);
                    n = pump(is, out, name);
                }
                check();
                FileItem w = dst.stat(tmp);
                if (w == null || w.dir || w.size != n || (declared >= 0 && declared != n))
                    throw new IOException(Label.CANNOT_VERIFY_COPY_DIFFERENT_SIZE.text());
                commit(dst, tmp, target, replace, replace ? hash.digest() : null, n, null, null);
                created = false;
                return true;
            } finally {
                if (created) quietDelete(dst, tmp);
            }
        } catch (Cancelled e) {
            throw e;
        } catch (IOException e) {
            res.errors.add(name + Label.SAVE_FAILED_CHECK_SHARING_PERMISSIONS_CONNECTION.text());
            return false;
        }
    }

    /** A sender-supplied name reduced to a safe single file name (no folders, no control characters, at most 255 bytes), or null if nothing usable is left. */
    public static String cleanName(String raw) {
        if (raw == null) return null;
        String s = raw.substring(Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1);
        if (s.length() > 1024) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int t = Character.getType(ch);
            if (t == Character.CONTROL || t == Character.FORMAT) continue;
            b.append(ch);
        }
        s = b.toString().trim();
        while (s.endsWith(".") || s.endsWith(" ")) s = s.substring(0, s.length() - 1);
        if (s.isEmpty() || s.equals(".") || s.equals("..")) return null;
        int dot = s.lastIndexOf('.');
        String ext = dot > 0 && s.length() - dot <= 16 ? s.substring(dot) : "";
        String base = s.substring(0, s.length() - ext.length());
        while (base.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + ext.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 200 && !base.isEmpty())
            base = base.substring(0, base.length() - 1);
        s = (base + ext).trim();
        return s.isEmpty() || badName(s) != null ? null : s;
    }

    // ---------------------------------------------------------------- delete

    public static Result delete(FileSource s, List<String> paths, Progress p) {
        Ops o = new Ops(p);
        try {
            for (String path : paths) {
                if (inside(paths, path)) continue;
                long[] m = measure(s, path, p::cancelled); o.total += m[1] + m[2];
            }
            int processed = 0;
            for (String path : paths) {
                if (inside(paths, path)) { p.completed(++processed); continue; }   // goes with its selected folder
                FileItem it = s.stat(path);
                if (it == null && s.isLink(path)) { it = new FileItem(path, false, 0, 0); o.total++; }   // broken link: stat() follows it and finds nothing
                if (it == null) { o.res.errors.add(Label.ITEM_NOT_FOUND.text()); break; }
                if (!o.deleteTree(s, it, 0)) break;
                o.res.done++;
                p.completed(++processed);
            }
        } catch (Cancelled e) { o.res.cancelled = true; }
        catch (IOException e) { o.res.errors.add(String.valueOf(e.getMessage())); }
        return o.res;
    }

    /** True if another selected path is a folder containing {@code path} (a recursive search can select both). */
    private static boolean inside(List<String> paths, String path) {
        for (String other : paths) if (!other.equals(path) && FileSource.within(path, other)) return true;
        return false;
    }

    private boolean deleteTree(FileSource s, FileItem it, int depth) throws Cancelled {
        check();
        try {
            if (depth > MAX_DEPTH) throw new IOException(Label.FOLDER_TOO_DEEP.text());
            if (it.dir && !s.isLink(it.path)) for (FileItem ch : s.list(it.path)) if (!deleteTree(s, ch, depth + 1)) return false;   // a link to a folder: only the link goes
            check();
            s.delete(it.path);
            pr.update(it.name, ++done, total);
            return true;
        } catch (Cancelled e) { throw e; }
        catch (IOException e) {
            res.errors.add(it.name + ": " + e.getMessage());
            return false;
        }
    }

    // ---------------------------------------------------------------- zip

    /** Packs {@code paths} (names relative to their folder) into the new file {@code zipPath}. */
    public static Result zip(FileSource s, List<String> paths, String zipPath, Progress p) {
        Ops o = new Ops(p);
        String dir = FileSource.parent(zipPath);
        String tmp = null;
        try {
            for (String path : paths) {
                if (FileSource.within(zipPath, path)) throw new IOException(Label.ARCHIVE_CANNOT_BE_INSIDE_SOURCE_FOLDER.text());
                o.total += measure(s, path, p::cancelled)[0];
            }
            tmp = temporary(dir, PART);
            o.check();
            try (ZipOutputStream z = new ZipOutputStream(s.openWrite(tmp))) {
                p.staging(tmp);
                for (String path : paths) {
                    FileItem it = s.stat(path);
                    if (it == null) throw new IOException(Label.SOURCE_NOT_FOUND.text());
                    o.zipOne(s, it, "", z, 0);
                    o.res.done++;
                }
            }
            o.check();
            s.rename(tmp, zipPath);
            tmp = null;
        } catch (Cancelled e) { o.res.cancelled = true; }
        catch (IOException e) { o.res.errors.add(String.valueOf(e.getMessage())); }
        finally { if (tmp != null) { quietDelete(s, tmp); o.res.done = 0; } }
        return o.res;
    }

    private void zipOne(FileSource s, FileItem it, String prefix, ZipOutputStream z, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException(Label.FOLDER_TOO_DEEP.text());
        check();
        String name = prefix + it.name;
        if (s.isLink(it.path) || !name.equals(safeEntry(name))) throw new IOException(Label.CANNOT_ADD_PATH_TO_ARCHIVE.text());
        if (it.dir) {
            ZipEntry e = new ZipEntry(name + "/");
            e.setTime(it.modified);
            z.putNextEntry(e); z.closeEntry();
            for (FileItem ch : s.list(it.path)) zipOne(s, ch, name + "/", z, depth + 1);
            return;
        }
        ZipEntry e = new ZipEntry(name);
        e.setTime(it.modified);
        z.putNextEntry(e);
        try (InputStream in = s.openRead(it.path)) {
            long length = pump(in, z, it.name);
            if ((it.size >= 0 && length != it.size) || !unchanged(it, s.stat(it.path)))
                throw new IOException(Label.SOURCE_CHANGED_DURING_COMPRESSION.text());
        }
        z.closeEntry();
    }

    static final int MAX_ENTRIES = 10_000;
    static final long MAX_EXPANDED = 4L << 30, RESERVE = 16L << 20;

    /** Stream a bounded preview, without creating files or trusting the header sizes. */
    static String preview(FileSource s, String path, BooleanSupplier stop) throws IOException {
        StringBuilder text = new StringBuilder();
        byte[] buf = new byte[64 * 1024];
        long read = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new java.io.BufferedInputStream(s.openRead(path)))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (stop.getAsBoolean()) throw new Cancelled();
                if (safeEntry(e.getName()) == null) throw new IOException(Label.INVALID_ARCHIVE_PATH.text());
                text.append(e.getName()).append('\n');
                if (++count == 200) return text + Label.PREVIEW_LIMIT_REACHED.text();
                for (int n; (n = zip.read(buf)) != -1; ) {
                    if (stop.getAsBoolean()) throw new Cancelled();
                    read += n;
                    if (read > (32L << 20)) return text + Label.PREVIEW_LIMIT_REACHED.text();
                }
            }
        }
        if (count == 0) throw new IOException(Label.EMPTY_OR_CORRUPT_ARCHIVE.text());
        return text.toString();
    }

    /** Publish only after every entry, including its CRC, has been read successfully. */
    public static Result unzip(FileSource s, String zipPath, String destDir, Progress p) {
        Ops o = new Ops(p);
        String parent = FileSource.parent(destDir);
        String stage = temporary(parent, PART);
        List<String> created = new ArrayList<>();
        try {
            o.check();
            FileItem zf = s.stat(zipPath);
            if (zf == null) throw new IOException(Label.ARCHIVE_NOT_FOUND.text());
            if (badName(FileSource.name(destDir)) != null || s.stat(destDir) != null || s.isLink(destDir))
                throw new IOException(Label.DESTINATION_NAME_UNAVAILABLE.text());
            o.total = zf.size;
            long free = s.available(parent);
            long limit = free < 0 ? MAX_EXPANDED : Math.min(MAX_EXPANDED, Math.max(0, free - RESERVE));
            long expanded = 0;
            int entries = 0;
            s.mkdir(stage);
            created.add(stage);
            p.staging(stage);
            byte[] buf = new byte[128 * 1024];
            long[] read = {0};
            try (ZipInputStream z = new ZipInputStream(new java.io.BufferedInputStream(new FilterInputStream(s.openRead(zipPath)) {
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    int n = super.read(b, off, len);
                    if (n > 0) read[0] += n;
                    return n;
                }
            }))) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    o.check();
                    if (++entries > MAX_ENTRIES) throw new IOException(Label.TOO_MANY_ARCHIVE_ENTRIES.text());
                    String rel = safeEntry(e.getName());
                    if (rel == null || s.isLink(stage)) throw new IOException(Label.INVALID_ARCHIVE_PATH.text());
                    String target = FileSource.child(stage, rel);
                    if (e.isDirectory()) {
                        mkdirs(s, stage, rel, created);
                        if (z.read() != -1) throw new IOException(Label.INVALID_FOLDER_ENTRY.text());
                        continue;
                    }
                    int slash = rel.lastIndexOf('/');
                    if (slash >= 0) mkdirs(s, stage, rel.substring(0, slash), created);
                    if (s.isLink(target) || s.stat(target) != null) throw new IOException(Label.DUPLICATE_ARCHIVE_PATH.text());
                    long start = expanded;
                    try (OutputStream out = s.openWrite(target)) {
                        created.add(target);
                        for (int k; (k = z.read(buf)) != -1; ) {
                            o.check();
                            expanded += k;
                            if (expanded > limit) throw new IOException(Label.INSUFFICIENT_SPACE_OR_4_GB_EXTRACTION.text());
                            out.write(buf, 0, k);
                            p.update(FileSource.name(target), read[0], o.total);
                        }
                    }
                    FileItem w = s.stat(target);
                    if (w == null || w.size != expanded - start) throw new IOException(Label.CANNOT_VERIFY_FILE.text());
                    o.res.done++;
                }
            }
            if (entries == 0) throw new IOException(Label.EMPTY_OR_CORRUPT_ARCHIVE.text());
            o.check();
            s.rename(stage, destDir);
            created.clear();
        } catch (Cancelled e) { o.res.cancelled = true; }
        catch (IOException e) { o.res.errors.add(String.valueOf(e.getMessage())); }
        catch (RuntimeException e) { o.res.errors.add(Label.CANNOT_READ_ARCHIVE.text()); }
        finally {
            if (!created.isEmpty()) o.res.done = 0;
            for (int i = created.size() - 1; i >= 0; i--) quietDelete(s, created.get(i));
        }
        return o.res;
    }

    public static String safeEntry(String name) {
        if (name == null || name.length() > 1024 || name.startsWith("/") || name.startsWith("\\")) return null;
        StringBuilder b = new StringBuilder();
        int depth = 0;
        for (String seg : name.replace('\\', '/').split("/")) {
            if (seg.isEmpty() || seg.equals(".")) continue;
            if (++depth > MAX_DEPTH || badName(seg) != null || seg.contains(":")
                    || seg.endsWith(".") || seg.endsWith(" ")) return null;
            if (b.length() > 0) b.append('/');
            b.append(seg);
        }
        return b.length() == 0 ? null : b.toString();
    }

    private static void mkdirs(FileSource s, String base, String rel, List<String> created) throws IOException {
        String cur = base;
        for (String seg : rel.split("/")) {
            cur = FileSource.child(cur, seg);
            if (s.isLink(cur)) throw new IOException(Label.LINK_AT_DESTINATION.text());
            FileItem it = s.stat(cur);
            if (it == null) {
                if (created.size() >= MAX_ENTRIES) throw new IOException(Label.TOO_MANY_ARCHIVE_ENTRIES.text());
                s.mkdir(cur);
                created.add(cur);
            } else if (!it.dir) throw new IOException(Label.FILE_WITH_SAME_NAME_EXISTS.text());
        }
    }

    // ---------------------------------------------------------------- helpers

    /** {bytes, files, folders} under {@code path} (the path itself included). */
    public static long[] measure(FileSource s, String path, BooleanSupplier cancelled) throws Cancelled {
        if (cancelled.getAsBoolean()) throw new Cancelled();
        long[] m = new long[3];
        try {
            FileItem it = s.stat(path);
            if (it != null) measure(s, it, cancelled, m, 0);
        } catch (Cancelled e) { throw e; } catch (IOException ignored) { }
        return m;
    }

    private static void measure(FileSource s, FileItem it, BooleanSupplier cancelled, long[] m, int depth) throws Cancelled {
        if (cancelled.getAsBoolean()) throw new Cancelled();
        if (!it.dir) { m[0] += Math.max(0, it.size); m[1]++; return; }
        m[2]++;
        if (depth > MAX_DEPTH || s.isLink(it.path)) return;
        try { for (FileItem ch : s.list(it.path, null, cancelled)) measure(s, ch, cancelled, m, depth + 1); }
        catch (Cancelled e) { throw e; } catch (IOException ignored) { }
    }

    /** Names in {@code dir} (subfolders too if {@code recursive}) containing {@code query}, case-insensitive; reports each hit. */
    public static void search(FileSource s, String dir, String query, boolean recursive, boolean hidden, Consumer<FileItem> hit, BooleanSupplier cancelled) {
        search(s, dir, query, recursive, hidden, hit, cancelled, 0);
    }

    static boolean matches(String name, String query) {
        for (int i = 0; i <= name.length() - query.length(); i++)
            if (name.regionMatches(true, i, query, 0, query.length())) return true;
        return false;
    }

    private static void search(FileSource s, String dir, String q, boolean rec, boolean hidden, Consumer<FileItem> hit, BooleanSupplier cancelled, int depth) {
        List<FileItem> kids;
        if (cancelled.getAsBoolean()) return;
        try { kids = s.list(dir, null, cancelled); } catch (IOException e) { return; }
        for (FileItem it : kids) {
            if (cancelled.getAsBoolean()) return;
            if (!hidden && it.hidden()) continue;
            if (matches(it.name, q)) hit.accept(it);
            if (rec && it.dir && depth < MAX_DEPTH && !s.isLink(it.path)) search(s, it.path, q, true, hidden, hit, cancelled, depth + 1);
        }
    }

    /** {@code name}, or "name (1).ext", "name (2).ext"… — the first that does not exist in {@code dir}. */
    public static String uniqueName(FileSource s, String dir, String name) throws IOException {
        if (s.stat(FileSource.child(dir, name)) == null) return name;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; ; i++) {
            String n = base + " (" + i + ")" + ext;
            if (s.stat(FileSource.child(dir, n)) == null) return n;
        }
    }

    /**
     * Renames {@code from} to {@code to} in the same folder; false if another item already has that name. On a
     * case-insensitive volume or share a case-only change finds itself, so it goes through a temporary name.
     */
    public static boolean rename(FileSource s, String from, String to) throws IOException {
        if (s.stat(to) == null) { s.rename(from, to); return true; }
        if (from.equals(to) || !from.equalsIgnoreCase(to) || !s.sameItem(from, s, to)) return false;
        String dir = FileSource.parent(from);
        String aside = FileSource.child(dir, uniqueName(s, dir, FileSource.name(from) + ".rename"));
        s.rename(from, aside);
        try { s.rename(aside, to); }
        catch (IOException e) { s.rename(aside, from); throw e; }
        return true;
    }

    /** Null if {@code name} is usable as a file name, else the reason. */
    public static String badName(String name) {
        if (name == null || name.trim().isEmpty()) return Label.NAME_REQUIRED.text();
        if (name.equals(".") || name.equals("..")) return Label.NAME_UNAVAILABLE.text();
        if (name.indexOf('/') >= 0 || name.indexOf('\0') >= 0) return Label.NAME_CANNOT_CONTAIN.text();
        if (name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 255) return Label.NAME_TOO_LONG.text();
        return null;
    }

    private void check() throws Cancelled { if (pr.cancelled()) throw new Cancelled(); }

    private static void quietDelete(FileSource s, String path) { try { s.delete(path); } catch (IOException ignored) { } }
}
