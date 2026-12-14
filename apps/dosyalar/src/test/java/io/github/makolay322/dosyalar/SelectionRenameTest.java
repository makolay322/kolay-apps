package io.github.makolay322.dosyalar;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class SelectionRenameTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final LocalSource local = LocalSource.INSTANCE;
    private final Ops.Progress quiet = new Ops.Progress() {
        public void update(String name, long done, long total) {}
        public boolean cancelled() { return false; }
    };

    /** A folder and a file inside it, both selected (possible in recursive search results). */
    private File[] nested() throws IOException {
        File folder = temp.newFolder("folder");
        File child = new File(folder, "child.txt");
        Files.write(child.toPath(), new byte[]{1});
        File other = temp.newFile("other.txt");
        return new File[]{folder, child, other};
    }

    @Test public void deletingNestedSelectionFinishes() throws Exception {
        File[] f = nested();
        Ops.Result r = Ops.delete(local, Arrays.asList(f[0].getPath(), f[1].getPath(), f[2].getPath()), quiet);
        assertTrue(r.errors.isEmpty());
        assertFalse(f[0].exists());
        assertFalse(f[2].exists());
    }

    @Test public void movingNestedSelectionKeepsChildInItsFolder() throws Exception {
        File[] f = nested();
        File out = temp.newFolder("out");
        Ops.Result r = Ops.transfer(local, Arrays.asList(f[0].getPath(), f[1].getPath(), f[2].getPath()), local,
            out.getPath(), true, (existing, incoming) -> Ops.Conflict.SKIP, quiet);
        assertTrue(r.errors.isEmpty());
        assertTrue(new File(out, "folder/child.txt").isFile());
        assertTrue(new File(out, "other.txt").isFile());
        assertFalse(f[0].exists());
    }

    @Test public void caseOnlyRenameWorksOnCaseInsensitiveVolume() throws Exception {
        File file = temp.newFile("photo.jpg");
        String to = new File(file.getParentFile(), "Photo.jpg").getPath();
        FileSource insensitive = new ForwardingSource() {
            @Override public FileItem stat(String path) throws IOException {
                File[] all = new File(path).getParentFile().listFiles();
                if (all != null) for (File f : all)
                    if (f.getName().equalsIgnoreCase(new File(path).getName())) return super.stat(f.getPath());
                return null;
            }
            @Override public boolean sameItem(String path, FileSource other, String otherPath) { return path.equalsIgnoreCase(otherPath); }
        };
        assertTrue(Ops.rename(insensitive, file.getPath(), to));
        assertArrayEquals(new String[]{"Photo.jpg"}, temp.getRoot().list());
    }

    @Test public void renameNeverReplacesAnotherFile() throws Exception {
        File a = temp.newFile("a.txt"), b = temp.newFile("b.txt");
        assertFalse(Ops.rename(local, a.getPath(), b.getPath()));
        assertTrue(a.exists());
        assertTrue(b.exists());
    }
}
