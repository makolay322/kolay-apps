package io.github.makolay322.dosyalar;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class BatchRenameTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private final FileSource source = LocalSource.INSTANCE;

    @Test public void preservesSuffixAndDoesNotSplitFolderNames() throws Exception {
        File a = tmp.newFile("draft.PDF"), b = tmp.newFolder("folder.v2");
        List<FileItem> items = Arrays.asList(source.stat(a.getPath()), source.stat(b.getPath()));
        List<String> changed = new ArrayList<>();
        assertTrue(BatchRename.run(source, items, BatchRename.targets(items, "Work"), changed));
        assertTrue(new File(tmp.getRoot(), "Work 1.PDF").isFile());
        assertTrue(new File(tmp.getRoot(), "Work 2").isDirectory());
        assertEquals(4, changed.size());
    }

    @Test public void lastCollisionLeavesFirstNameUntouched() throws Exception {
        File a = tmp.newFile("a.txt"), b = tmp.newFile("b.txt"), existing = tmp.newFile("Set 2.txt");
        List<FileItem> items = Arrays.asList(source.stat(a.getPath()), source.stat(b.getPath()));
        assertFalse(BatchRename.run(source, items, BatchRename.targets(items, "Set"), new ArrayList<>()));
        assertTrue(a.exists() && b.exists() && existing.exists());
    }
}
