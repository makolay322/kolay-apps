package io.github.makolay322.dosyalar;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** A second provider backed by the test folder. Tests inject single-operation failures. */
class ForwardingSource implements FileSource {
    private final LocalSource local = LocalSource.INSTANCE;
    @Override public List<FileItem> list(String dir) throws IOException { return local.list(dir); }
    @Override public FileItem stat(String path) throws IOException { return local.stat(path); }
    @Override public InputStream openRead(String path) throws IOException { return local.openRead(path); }
    @Override public OutputStream openWrite(String path) throws IOException { return local.openWrite(path); }
    @Override public void mkdir(String path) throws IOException { local.mkdir(path); }
    @Override public void delete(String path) throws IOException { local.delete(path); }
    @Override public void rename(String from, String to) throws IOException { local.rename(from, to); }
}
