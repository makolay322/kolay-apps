package io.github.makolay322.dosyalar;

import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.rarfile.FileHeader;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class ArchivePreview {
    private static final long MAX = 128L << 20;
    private static final int COUNT = 10000;
    private final File file;
    private final boolean rar;
    final List<String> names = new ArrayList<>();

    ArchivePreview(File file, boolean rar) throws Exception {
        this.file = file;
        this.rar = rar;
        if (file.length() > 512L << 20) throw new IOException();
        if (rar) {
            try (Archive a = archive()) {
                for (FileHeader h : a.getFileHeaders()) if (!h.isDirectory()) add(h.getFileName());
            }
        } else {
            try (ZipFile z = new ZipFile(file)) {
                if (z.size() > COUNT) throw new IOException();
                Enumeration<? extends ZipEntry> entries = z.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    if (!e.isDirectory()) add(e.getName());
                }
            }
        }
        if (names.isEmpty()) throw new IOException();
    }

    private Archive archive() throws Exception {
        return new Archive(file, ArchiveOptions.builder().maxDictionarySize(32L << 20).build());
    }

    private void add(String name) throws IOException {
        if (names.size() >= COUNT || Ops.safeEntry(name) == null) throw new IOException();
        names.add(name);
    }

    /** Only the leaf is used, always in a new private directory. Never restore links or paths. */
    File extract(int index, File dir) throws Exception {
        String name = names.get(index);
        File dest = new File(dir, FileSource.name(Ops.safeEntry(name)));
        if (!dest.createNewFile()) throw new IOException();
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(dest))) {
            if (rar) {
                try (Archive a = archive()) {
                    int i = 0;
                    long total = 0;
                    for (FileHeader h : a.getFileHeaders()) {
                        if (h.isDirectory()) continue;
                        long size = h.getFullUnpackSize();
                        if (h.isSplitBefore() || h.isSplitAfter() || size < 0 || size > MAX - total) throw new IOException();
                        boolean selected = i++ == index;
                        if (!selected && !a.getMainHeader().isSolid()) continue;
                        total += size;
                        if (selected && !name.equals(h.getFileName())) throw new IOException();
                        Limited sink = new Limited(selected ? out : null, size);
                        a.extractFile(h, sink);
                        if (sink.left != 0) throw new EOFException();
                        if (selected) return dest;
                    }
                    throw new IOException();
                }
            }
            try (ZipFile z = new ZipFile(file)) {
                ZipEntry entry = z.getEntry(name);
                if (entry == null || entry.getSize() < 0 || entry.getSize() > MAX) throw new IOException();
                Limited sink = new Limited(out, entry.getSize());
                CRC32 crc = new CRC32();
                try (InputStream in = z.getInputStream(entry)) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) != -1;) {
                        sink.write(buf, 0, n);
                        crc.update(buf, 0, n);
                    }
                }
                if (sink.left != 0 || crc.getValue() != entry.getCrc()) throw new IOException();
            }
            return dest;
        } catch (Exception e) {
            dest.delete();
            throw e;
        }
    }

    private static final class Limited extends OutputStream {
        final OutputStream dest;
        long left;
        Limited(OutputStream dest, long size) { this.dest = dest; left = size; }
        @Override public void write(int b) throws IOException {
            if (--left < 0) throw new IOException();
            if (dest != null) dest.write(b);
        }
        @Override public void write(byte[] b, int off, int len) throws IOException {
            if ((left -= len) < 0) throw new IOException();
            if (dest != null) dest.write(b, off, len);
        }
    }
}
