package io.github.makolay322.dosyalar;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class TransferTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final LocalSource local = LocalSource.INSTANCE;

    private static class Progress implements Ops.Progress {
        int completed;
        long bytes;
        boolean stopped;
        String stage;
        public void update(String name, long done, long total) { bytes = done; }
        public void staging(String path) { stage = path; }
        public void completed(int count) { completed = count; }
        public boolean cancelled() { return stopped; }
    }

    private static Ops.Incoming incoming(String name, long size) {
        return new Ops.Incoming() {
            public String name() { return name; }
            public long size() { return size; }
            public InputStream open() { return new ByteArrayInputStream(new byte[]{1, 2, 3}); }
        };
    }

    @Test public void importsHandleNameCollisionsAndStopAtTruncatedStream() throws Exception {
        File dir = temp.newFolder();
        Progress p = new Progress();
        Ops.Result result = Ops.importStreams(Arrays.asList(incoming("../a.txt", 3), incoming("a.txt", -1),
                incoming("short", 4), incoming("later", 3)), local, dir.getPath(), (a, b) -> Ops.Conflict.KEEP_BOTH, p);
        assertEquals(2, result.done);
        assertEquals(2, p.completed);
        assertEquals(1, result.errors.size());
        assertTrue(p.stage.endsWith(Ops.PART));
        assertEquals(2, dir.list().length);
        assertTrue(new File(dir, "a.txt").isFile());
        assertTrue(new File(dir, "a (1).txt").isFile());
        assertEquals(9, p.bytes);
    }

    @Test public void cancelledImportNeverReplacesOriginal() throws Exception {
        File dir = temp.newFolder();
        Path old = java.nio.file.Files.write(dir.toPath().resolve("a"), new byte[]{9});
        Progress p = new Progress() {
            @Override public void update(String name, long done, long total) { stopped = true; }
        };
        Ops.Result result = Ops.importStreams(Collections.singletonList(incoming("a", 3)), local,
            dir.getPath(), (a, b) -> Ops.Conflict.REPLACE, p);
        assertTrue(result.cancelled);
        assertEquals(0, p.completed);
        assertArrayEquals(new byte[]{9}, java.nio.file.Files.readAllBytes(old));
        assertEquals(1, dir.list().length);
    }

    @Test public void recursiveMoveRetriesOnlyUnfinishedTopLevelItemsAfterConnectionDrops() throws Exception {
        File first = temp.newFile("first");
        File folder = temp.newFolder("folder");
        File child = new File(folder, "child");
        java.nio.file.Files.write(child.toPath(), new byte[]{7, 8});
        File dest = temp.newFolder();
        List<String> paths = Arrays.asList(first.getPath(), folder.getPath());
        AtomicBoolean interrupted = new AtomicBoolean();
        FileSource source = new ForwardingSource() {
            @Override public InputStream openRead(String path) throws IOException {
                if (path.equals(child.getPath()) && !interrupted.getAndSet(true)) throw new java.net.SocketTimeoutException();
                return super.openRead(path);
            }
        };
        Progress p = new Progress();
        Ops.Result failure = Ops.transfer(source, paths, local, dest.getPath(), true, (a, b) -> Ops.Conflict.REPLACE, p);
        assertFalse(failure.errors.isEmpty());
        assertEquals(1, p.completed);
        assertFalse(first.exists());
        assertTrue(child.exists());
        Ops.Result retry = Ops.transfer(source, paths.subList(p.completed, paths.size()), local, dest.getPath(), true,
            (a, b) -> Ops.Conflict.REPLACE, new Progress());
        assertTrue(retry.errors.toString(), retry.errors.isEmpty());
        assertFalse(folder.exists());
        assertEquals(2, dest.list().length);
        assertArrayEquals(new byte[]{7, 8}, java.nio.file.Files.readAllBytes(dest.toPath().resolve("folder/child")));
    }

    @Test public void findsUnindexedPackagesOnEveryVolumeWithoutFollowingLinks() throws Exception {
        File primary = temp.newFolder("primary"), secondary = temp.newFolder("secondary");
        temp.newFolder("primary", "Download");
        temp.newFile("primary/Download/one.APK");
        temp.newFile("secondary/two.apk");
        temp.newFile("secondary/incomplete.apk.part");
        temp.newFolder("primary", "folder.apk");
        temp.newFolder("primary", "Android", "data");
        temp.newFile("primary/Android/data/private.apk");
        temp.newFolder("secondary", ".hidden");
        temp.newFile("secondary/.hidden/app.apk");
        java.nio.file.Files.createSymbolicLink(secondary.toPath().resolve("link"), primary.toPath());
        List<Files.Volume> volumes = Arrays.asList(new Files.Volume("A", primary.getPath(), 0, 0),
            new Files.Volume("B", secondary.getPath(), 0, 0));
        List<String> names = new ArrayList<>();
        for (FileItem item : ApkIndex.scan(local, volumes, false, new AtomicBoolean())) names.add(item.name);
        assertEquals(Arrays.asList("one.APK", "two.apk"), names);
        assertEquals(3, ApkIndex.scan(local, volumes, true, new AtomicBoolean()).size());
        assertTrue(ApkIndex.scan(local, volumes, true, new AtomicBoolean(true)).isEmpty());
    }

    @Test public void recursiveFolderCopyResumesCleanlyWithMergeAndSkipAfterDrop() throws Exception {
        File folder = temp.newFolder("album");
        File a = new File(folder, "a.bin");
        File b = new File(folder, "b.bin");
        java.nio.file.Files.write(a.toPath(), new byte[]{1, 2});
        java.nio.file.Files.write(b.toPath(), new byte[]{3, 4, 5});
        File dest = temp.newFolder();
        AtomicBoolean dropped = new AtomicBoolean();
        FileSource remote = new ForwardingSource() {
            @Override public InputStream openRead(String path) throws IOException {
                if (path.equals(b.getPath()) && !dropped.getAndSet(true)) throw new java.net.SocketTimeoutException();
                return super.openRead(path);
            }
        };
        Ops.Result first = Ops.transfer(remote, Collections.singletonList(folder.getPath()), local, dest.getPath(),
            false, (ex, in) -> Ops.Conflict.REPLACE, new Progress());
        assertFalse(first.errors.isEmpty());
        Ops.Result retry = Ops.transfer(remote, Collections.singletonList(folder.getPath()), local, dest.getPath(),
            false, (ex, in) -> ex.dir ? Ops.Conflict.REPLACE : Ops.Conflict.SKIP, new Progress());
        assertTrue(retry.errors.toString(), retry.errors.isEmpty());
        assertArrayEquals(new byte[]{1, 2}, java.nio.file.Files.readAllBytes(dest.toPath().resolve("album/a.bin")));
        assertArrayEquals(new byte[]{3, 4, 5}, java.nio.file.Files.readAllBytes(dest.toPath().resolve("album/b.bin")));
    }
}
