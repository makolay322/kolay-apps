package io.github.makolay322.dosyalar;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.Collections;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class OpsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final LocalSource local = LocalSource.INSTANCE;
    private static class Progress implements Ops.Progress {
        boolean stopped;
        public void update(String name, long done, long total) {}
        public boolean cancelled() { return stopped; }
    }

    private Ops.Result transfer(File from, File to, boolean move, Ops.Conflict choice, Progress progress) {
        // Separate source instances force the cross-provider path, even on one test volume.
        return Ops.transfer(local, Collections.singletonList(from.getPath()), new LocalSource(),
            to.getPath(), move, (existing, incoming) -> choice, progress);
    }

    @Test public void copyAndMoveHandleConflicts() throws Exception {
        File input = temp.newFile("a.txt");
        Files.write(input.toPath(), new byte[]{1, 2, 3});
        File output = temp.newFolder();
        File target = new File(output, input.getName());
        Files.write(target.toPath(), new byte[]{4});
        assertEquals(1, transfer(input, output, true, Ops.Conflict.SKIP, new Progress()).skipped);
        assertTrue(input.exists());
        assertEquals(1, transfer(input, output, false, Ops.Conflict.KEEP_BOTH, new Progress()).done);
        assertEquals(2, output.list().length);
        assertArrayEquals(new byte[]{4}, Files.readAllBytes(target.toPath()));
        assertEquals(1, transfer(input, output, true, Ops.Conflict.REPLACE, new Progress()).done);
        assertFalse(input.exists());
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(target.toPath()));
        assertEquals(2, output.list().length);
    }

    @Test public void cancelledMoveLeavesSourceAndNoPartialCopy() throws Exception {
        File input = temp.newFile();
        Files.write(input.toPath(), new byte[512 * 1024]);
        File output = temp.newFolder();
        Progress cancel = new Progress() {
            @Override public void update(String name, long done, long total) { stopped = true; }
        };
        assertTrue(transfer(input, output, true, Ops.Conflict.REPLACE, cancel).cancelled);
        assertEquals(512 * 1024, input.length());
        assertEquals(0, output.list().length);
    }

    @Test public void changedSourceIsNotDeletedOnMove() throws Exception {
        File input = temp.newFile();
        Files.write(input.toPath(), new byte[]{1});
        File output = temp.newFolder();
        Progress truncate = new Progress() {
            @Override public void update(String name, long done, long total) {
                try { new FileOutputStream(input).close(); }
                catch (java.io.IOException e) { throw new AssertionError(e); }
            }
        };
        assertFalse(transfer(input, output, true, Ops.Conflict.REPLACE, truncate).errors.isEmpty());
        assertTrue(input.exists());
        assertEquals(0, output.list().length);
    }

    @Test public void cancellingAtEndOfStreamPreservesBothFiles() throws Exception {
        File input = temp.newFile("sample.txt");
        Files.write(input.toPath(), new byte[]{1, 2});
        File output = temp.newFolder();
        File target = new File(output, input.getName());
        Files.write(target.toPath(), new byte[]{3});
        Progress cancel = new Progress() {
            @Override public void update(String name, long done, long total) { stopped = true; }
        };
        assertTrue(transfer(input, output, true, Ops.Conflict.REPLACE, cancel).cancelled);
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(input.toPath()));
        assertArrayEquals(new byte[]{3}, Files.readAllBytes(target.toPath()));
        assertEquals(1, output.list().length);
    }

    @Test public void smbUsesOnlyPathsInsideShares() throws Exception {
        assertArrayEquals(new String[]{"share", "dir\\movie.mp4"}, SmbSource.split("/share/dir/movie.mp4"));
        assertThrows(java.io.IOException.class, () -> SmbSource.split("/share/../other"));
        assertThrows(java.io.IOException.class, () -> SmbSource.split("/share/dir\\other"));
        SmbSource.Server guest = new SmbSource.Server("test", "", "", 445, "", null, "", true, null);
        try (SmbSource source = new SmbSource(guest, address -> false)) {
            assertThrows(java.io.IOException.class, () -> source.mkdir("/share"));
            assertThrows(java.io.IOException.class, () -> source.openWrite("/"));
        }
    }

    @Test public void overlappingSourcesCannotReplaceTheirOwnInput() throws Exception {
        File dir = temp.newFolder();
        File file = new File(dir, "item.txt");
        Files.write(file.toPath(), new byte[]{1, 2});
        Ops.Result result = transfer(file, dir, true, Ops.Conflict.REPLACE, new Progress());
        assertTrue(result.errors.isEmpty());
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(file.toPath()));
        assertFalse(transfer(dir, dir, false, Ops.Conflict.REPLACE, new Progress()).errors.isEmpty());
    }

    @Test public void rejectsRecursiveCopyAndParentTraversal() throws Exception {
        File dir = temp.newFolder();
        File child = new File(dir, "sub");
        assertTrue(child.mkdir());
        Ops.Result result = Ops.transfer(local, Collections.singletonList(dir.getPath()), local, child.getPath(),
            false, (a, b) -> Ops.Conflict.SKIP, new Progress());
        assertFalse(result.errors.isEmpty());
        assertNull(Ops.safeEntry("../out"));
        assertNull(Ops.safeEntry("folder\\..\\out"));
    }

    @Test public void unknownProviderAliasCannotDeleteItsOwnTarget() throws Exception {
        File input = temp.newFile("sample");
        Files.write(input.toPath(), new byte[]{1, 2});
        Ops.Result result = Ops.transfer(local, Collections.singletonList(input.getPath()), new ForwardingSource(),
            temp.getRoot().getPath(), true, (a, b) -> Ops.Conflict.REPLACE, new Progress());
        assertFalse(result.errors.isEmpty());
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(input.toPath()));
        assertEquals(1, temp.getRoot().list().length);
    }

    @Test public void sameSizeCorruptionDoesNotRemoveSourceOrOldTarget() throws Exception {
        File input = temp.newFile("item");
        Files.write(input.toPath(), new byte[]{1, 2, 3});
        File output = temp.newFolder();
        File target = new File(output, input.getName());
        Files.write(target.toPath(), new byte[]{4});
        FileSource corrupt = new ForwardingSource() {
            @Override public java.io.InputStream openRead(String path) {
                return new java.io.ByteArrayInputStream(new byte[]{3, 2, 1});
            }
        };
        Ops.Result result = Ops.transfer(local, Collections.singletonList(input.getPath()), corrupt,
            output.getPath(), true, (a, b) -> Ops.Conflict.REPLACE, new Progress());
        assertFalse(result.errors.isEmpty());
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(input.toPath()));
        assertArrayEquals(new byte[]{4}, Files.readAllBytes(target.toPath()));
        assertEquals(1, output.list().length);
    }

    @Test public void timeoutDuringReplaceRollsBackAndStopsTheBatch() throws Exception {
        File input = temp.newFile("first");
        File second = temp.newFile("second");
        File output = temp.newFolder();
        File target = new File(output, input.getName());
        Files.write(target.toPath(), new byte[]{9});
        FileSource unstable = new ForwardingSource() {
            @Override public void rename(String from, String to) throws java.io.IOException {
                if (from.endsWith(Ops.PART)) throw new java.net.SocketTimeoutException();
                super.rename(from, to);
            }
        };
        Ops.Result result = Ops.transfer(local, java.util.Arrays.asList(input.getPath(), second.getPath()), unstable,
            output.getPath(), true, (a, b) -> Ops.Conflict.REPLACE, new Progress());
        assertFalse(result.errors.isEmpty());
        assertTrue(input.exists() && second.exists());
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(target.toPath()));
        assertEquals(1, output.list().length);
        assertTrue(SmbSource.wrap(new java.net.SocketTimeoutException()).getMessage().equals(Label.SERVER_NOT_RESPONDING_TIMEOUT.text()));
    }

    @Test public void searchCanStopAndDoesNotFollowLinks() throws Exception {
        File root = temp.newFolder();
        File folder = new File(root, "sub");
        assertTrue(folder.mkdir());
        assertTrue(new File(root, ".İmage").createNewFile());
        assertTrue(new File(folder, "İmage").createNewFile());
        Files.createSymbolicLink(new File(folder, "cycle").toPath(), root.toPath());
        java.util.List<FileItem> hits = new java.util.ArrayList<>();
        Ops.search(local, root.getPath(), "image", true, false, hits::add, () -> false);
        assertEquals(1, hits.size());
        hits.clear();
        Ops.search(local, root.getPath(), "image", true, true, hits::add, () -> !hits.isEmpty());
        assertEquals(1, hits.size());
    }

    @Test public void corruptionDuringFinalRenameRollsBackBeforeDeletingSource() throws Exception {
        File input = temp.newFile("sample");
        Files.write(input.toPath(), new byte[]{1, 2});
        File output = temp.newFolder();
        File target = new File(output, input.getName());
        Files.write(target.toPath(), new byte[]{8});
        FileSource unstable = new ForwardingSource() {
            @Override public void rename(String from, String to) throws java.io.IOException {
                super.rename(from, to);
                if (from.endsWith(Ops.PART)) Files.write(target.toPath(), new byte[]{2, 1});
            }
        };
        Ops.Result result = Ops.transfer(local, Collections.singletonList(input.getPath()), unstable,
            output.getPath(), true, (a, b) -> Ops.Conflict.REPLACE, new Progress());
        assertFalse(result.errors.isEmpty());
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(input.toPath()));
        assertArrayEquals(new byte[]{8}, Files.readAllBytes(target.toPath()));
        assertEquals(1, output.list().length);
    }

    @Test public void fullDestinationAndDroppedStreamKeepSourceAndStopBatch() throws Exception {
        File input = temp.newFile("source");
        Files.write(input.toPath(), new byte[600000]);
        File output = temp.newFolder();
        FileSource full = new ForwardingSource() {
            @Override public long available(String dir) { return 100; }
        };
        FileSource dropped = new ForwardingSource() {
            @Override public java.io.OutputStream openWrite(String path) throws java.io.IOException {
                return new java.io.FilterOutputStream(super.openWrite(path)) {
                    @Override public void write(byte[] b, int off, int len) throws java.io.IOException {
                        out.write(b, off, len / 2);
                        throw new java.net.SocketTimeoutException();
                    }
                };
            }
        };
        for (FileSource provider : java.util.Arrays.asList(full, dropped)) {
            Ops.Result result = Ops.transfer(local, Collections.singletonList(input.getPath()), provider,
                output.getPath(), true, (a, b) -> Ops.Conflict.REPLACE, new Progress());
            assertFalse(result.errors.isEmpty());
            assertEquals(600000L, input.length());
            assertEquals(0, output.list().length);
        }
    }

    @Test public void listingReportsFirstPageAndHonorsCancellation() throws Exception {
        File root = temp.newFolder();
        for (int i = 0; i < 110; i++) assertTrue(new File(root, "item" + i).createNewFile());
        java.util.List<FileItem> page = new java.util.ArrayList<>();
        assertEquals(110, local.list(root.getPath(), page::addAll, () -> false).size());
        assertEquals(96, page.size());
        assertThrows(Ops.Cancelled.class, () -> local.list(root.getPath(), null, () -> true));
    }
}
