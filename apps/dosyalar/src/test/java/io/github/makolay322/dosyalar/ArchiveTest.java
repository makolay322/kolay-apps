package io.github.makolay322.dosyalar;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class ArchiveTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final LocalSource local = LocalSource.INSTANCE;
    private static class Progress implements Ops.Progress {
        boolean stopped;
        public void update(String name, long done, long total) {}
        public boolean cancelled() { return stopped; }
    }

    private File archive(String... names) throws IOException {
        File zip = temp.newFile();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
            for (String name : names) {
                out.putNextEntry(new ZipEntry(name));
                out.write(new byte[256 * 1024]);
                out.closeEntry();
            }
        }
        return zip;
    }

    @Test public void roundTripAndPreviewIncludeEmptyDirectories() throws Exception {
        File src = temp.newFolder("folder");
        File item = new File(src, "örnek.txt");
        Files.write(item.toPath(), new byte[]{1, 2, 3});
        assertTrue(new File(src, "empty").mkdir());
        String zip = new File(temp.getRoot(), "test.zip").getPath();
        assertEquals(1, Ops.zip(local, Collections.singletonList(src.getPath()), zip, new Progress()).done);
        String preview = Ops.preview(local, zip, () -> false);
        assertTrue(preview.contains("folder/örnek.txt"));
        assertTrue(preview.contains("folder/empty/"));
        File dest = new File(temp.getRoot(), "output");
        assertEquals(1, Ops.unzip(local, zip, dest.getPath(), new Progress()).done);
        assertTrue(new File(dest, "folder/empty").isDirectory());
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(new File(dest, "folder/örnek.txt").toPath()));
    }

    @Test public void unsafePathsAbortWithoutPublishingOrLeavingPartialFiles() throws Exception {
        for (String bad : Arrays.asList("../escape", "a\\..\\escape", "/absolute", "C:\\file", "\\\\root\\file",
                "a/.. /other", "x:stream", "a/\0b", "../", "./", "x/".repeat(65) + "f"))
            assertNull(bad, Ops.safeEntry(bad));
        File zip = archive("safe/file", "../escape");
        assertThrows(IOException.class, () -> Ops.preview(local, zip.getPath(), () -> false));
        Ops.Result result = Ops.unzip(local, zip.getPath(), new File(temp.getRoot(), "dest").getPath(), new Progress());
        assertFalse(result.errors.isEmpty());
        assertEquals(0, result.done);
        assertEquals(1, temp.getRoot().list().length);
    }

    @Test public void enforcesActualInflatedBytesAndCancellation() throws Exception {
        File zip = archive("folder/file");
        File dest = new File(temp.getRoot(), "dest");
        FileSource limited = new ForwardingSource() {
            @Override public long available(String dir) { return Ops.RESERVE + 1024; }
        };
        assertFalse(Ops.unzip(limited, zip.getPath(), dest.getPath(), new Progress()).errors.isEmpty());
        assertEquals(1, temp.getRoot().list().length);
        Progress cancel = new Progress() {
            @Override public void update(String name, long done, long total) { stopped = true; }
        };
        assertTrue(Ops.unzip(local, zip.getPath(), dest.getPath(), cancel).cancelled);
        assertEquals(1, temp.getRoot().list().length);
        assertThrows(Ops.Cancelled.class, () -> Ops.preview(local, zip.getPath(), () -> true));
    }

    @Test public void cannotFollowLinksOrOverwriteExistingFiles() throws Exception {
        File zip = archive("item");
        File link = new File(temp.getRoot(), "link");
        Files.createSymbolicLink(link.toPath(), zip.toPath());
        assertThrows(IOException.class, () -> local.openWrite(link.getPath()));
        assertFalse(Ops.unzip(local, zip.getPath(), link.getPath(), new Progress()).errors.isEmpty());
        assertFalse(Ops.zip(local, Collections.singletonList(link.getPath()),
            new File(temp.getRoot(), "copy.zip").getPath(), new Progress()).errors.isEmpty());
        assertTrue(zip.length() > 0);
    }
}
