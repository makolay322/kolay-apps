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
}
