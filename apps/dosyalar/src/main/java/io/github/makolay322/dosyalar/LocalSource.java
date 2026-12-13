package io.github.makolay322.dosyalar;

import java.io.File;
import java.io.FileInputStream;
import java.io.FilterOutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/** The device's own storage through java.io / java.nio (needs the all-files permission outside app folders). */
public final class LocalSource implements FileSource {
    public static final LocalSource INSTANCE = new LocalSource();

    @Override public List<FileItem> list(String dir) throws IOException { return list(dir, null, () -> false); }

    @Override public List<FileItem> list(String dir, java.util.function.Consumer<List<FileItem>> first,
            java.util.function.BooleanSupplier stop) throws IOException {
        // One stat per entry via nio (File.isDirectory/length/lastModified would be three); thousands of entries stay fast.
        List<FileItem> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(new File(dir).toPath())) {
            for (Path p : ds) {
                if (stop.getAsBoolean()) throw new Ops.Cancelled();
                if (first != null && out.size() == 96) {
                    first.accept(new ArrayList<>(out));
                }
                String path = FileSource.child(dir, p.getFileName().toString());
                try {
                    BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
                    out.add(new FileItem(path, a.isDirectory(), a.isDirectory() ? 0 : a.size(), a.lastModifiedTime().toMillis()));
                } catch (IOException e) {   // dangling link or unreadable entry: still show it
                    out.add(new FileItem(path, false, 0, 0));
                }
            }
        } catch (RuntimeException e) {
            throw new IOException(e.getMessage(), e);
        }
        return out;
    }

    @Override public FileItem stat(String path) {
        File f = new File(path);
        if (!f.exists()) return null;
        boolean d = f.isDirectory();
        return new FileItem(path, d, d ? 0 : f.length(), f.lastModified());
    }

    @Override public InputStream openRead(String path) throws IOException { return new FileInputStream(path); }

    @Override public OutputStream openWrite(String path) throws IOException {
        FileChannel channel = FileChannel.open(new File(path).toPath(), StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW);
        return new FilterOutputStream(Channels.newOutputStream(channel)) {
            @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
            private boolean closed;
            @Override public void close() throws IOException {
                if (closed) return;
                closed = true;
                try { channel.force(true); } finally { super.close(); }   // durable before a move deletes the source
            }
        };
    }

    @Override public long available(String dir) { return new File(dir).getUsableSpace(); }

    @Override public void mkdir(String path) throws IOException {
        if (!new File(path).mkdir()) throw new IOException(Label.CREATE_FOLDER_ERROR.text() + FileSource.name(path));
    }

    @Override public void delete(String path) throws IOException {
        File f = new File(path);
        if (!f.delete() && (f.exists() || isLink(path))) throw new IOException(Label.CANNOT_DELETE.text() + f.getName());   // exists() is false for a broken link
    }

    @Override public boolean sameItem(String path, FileSource other, String otherPath) throws IOException {
        return other instanceof LocalSource && Files.isSameFile(new File(path).toPath(), new File(otherPath).toPath());
    }

    @Override public boolean isLink(String path) {
        try { return Files.isSymbolicLink(new File(path).toPath()); } catch (RuntimeException e) { return false; }
    }

    @Override public void rename(String from, String to) throws IOException {
        File t = new File(to);
        if (t.exists() || isLink(to)) throw new IOException(Label.DESTINATION_ALREADY_EXISTS.text() + t.getName());   // renameTo would silently overwrite a file
        if (!new File(from).renameTo(t)) throw new IOException(Label.CANNOT_MOVE.text() + FileSource.name(from));
    }
}
