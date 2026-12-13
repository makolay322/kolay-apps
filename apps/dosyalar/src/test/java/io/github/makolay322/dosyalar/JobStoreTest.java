package io.github.makolay322.dosyalar;

import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class JobStoreTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void orderedQueueSurvivesReopenWithSourceIdsAndCheckpoint() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        Uri tree = DocumentsContract.buildTreeDocumentUri("test.documents", "root");
        String secret = UUID.randomUUID().toString();
        SmbSource.Server server = new SmbSource.Server("id", "", "", 445, "", secret, "", false, null);
        try (JobStore store = new JobStore(app); SmbSource smb = new SmbSource(server, address -> false)) {
            var task = new JobStore.Task(JobStore.Kind.MOVE, SafSource.get(app, tree),
                Arrays.asList("/a", "/b"), smb, "/share");
            store.add(task);
            store.add(new JobStore.Task(JobStore.Kind.DELETE, LocalSource.INSTANCE,
                Collections.singletonList("/c"), LocalSource.INSTANCE, null));
            store.checkpoint(task, 1, "/share/b", "/share/backup");
        }
        try (JobStore store = new JobStore(app)) {
            List<JobStore.Task> tasks = store.pending();
            assertEquals(2, tasks.size());
            var move = tasks.get(0);
            assertEquals(JobStore.Kind.MOVE, move.kind);
            assertEquals("tree:" + tree, move.from);
            assertEquals("smb:id", move.to);
            try (var controller = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup()) {
                assertFalse(move.description(new Ctx(controller.get(), null)).contains(secret));
            }
            assertEquals("/b", move.paths.get(move.offset));
            assertEquals("/share/b", move.original);
            assertEquals("/share/backup", move.backup);
            assertEquals(JobStore.Kind.DELETE, tasks.get(1).kind);
            store.remove(tasks.get(1));
            store.checkpoint(move, 2, null, null);
            assertTrue(store.pending().isEmpty());
        }
    }

    @Test public void revokedTreeNeverFallsBackToLocal() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        Uri tree = DocumentsContract.buildTreeDocumentUri("test.documents", "missing");
        File item = temp.newFile();
        Files.write(item.toPath(), new byte[]{1, 2, 3});
        var task = new JobStore.Task(JobStore.Kind.DELETE, SafSource.get(app, tree),
            Collections.singletonList(item.getPath()), SafSource.get(app, tree), null);
        try (var controller = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup()) {
            Ctx c = new Ctx(controller.get(), null);
            assertThrows(java.io.IOException.class, () -> task.execute(c, null, null));
            assertEquals(3L, item.length());
        }
    }

    @Test public void retryAfterProcessDeathRestoresBackupAndCleansOnlyItsStage() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        LocalSource local = LocalSource.INSTANCE;
        String dir = temp.getRoot().getPath();
        File original = temp.newFile("target");
        Files.write(original.toPath(), new byte[]{9});
        String backup = Ops.temporary(dir, Ops.OLD);
        String stage = Ops.temporary(dir, Ops.PART);
        String other = Ops.temporary(dir, Ops.PART);
        try (JobStore store = new JobStore(app)) {
            var task = new JobStore.Task(JobStore.Kind.MOVE, local,
                Collections.singletonList("/source"), local, dir);
            store.add(task);
            local.openWrite(stage).close();
            local.openWrite(other).close();
            store.staging(task, stage);
            store.checkpoint(task, 0, original.getPath(), backup);
            local.rename(original.getPath(), backup);
        }
        try (JobStore store = new JobStore(app)) {
            var task = store.pending().get(0);
            assertEquals(stage, task.stage);
            Ops.Progress progress = new Ops.Progress() {
                public void update(String name, long done, long total) {}
                public boolean cancelled() { return false; }
                public void staging(String path) throws java.io.IOException { store.staging(task, path); }
                public void replacing(String path, String old) throws java.io.IOException {
                    store.checkpoint(task, task.offset, path, old);
                }
            };
            task.recover(local, progress);
            assertArrayEquals(new byte[]{9}, Files.readAllBytes(original.toPath()));
            assertNull(local.stat(stage));
            assertNotNull(local.stat(other));
            assertNull(store.pending().get(0).backup);
            assertNull(store.pending().get(0).stage);

            local.openWrite(backup).close();
            store.checkpoint(task, 0, original.getPath(), backup);
            assertThrows(java.io.IOException.class, () -> task.recover(local, progress));
            assertNotNull(local.stat(backup));
            assertArrayEquals(new byte[]{9}, Files.readAllBytes(original.toPath()));
        }
    }

    @Test public void sortingAndFilteringAreStableWithFoldersFirst() {
        var folder = new FileItem("/folder", true, 0, 0);
        var a = new FileItem("/a.txt", false, 500, 10);
        var b = new FileItem("/b.jpg", false, 100, 30);
        var data = Arrays.asList(b, folder, new FileItem("/.hidden", false, 0, 0), a);
        assertEquals(Arrays.asList(folder, a, b), BrowserScreen.filtered(data, "", false, 0, true));
        assertEquals(Arrays.asList(folder, b, a), BrowserScreen.filtered(data, "", false, 1, false));
        assertEquals(Arrays.asList(folder, a, b), BrowserScreen.filtered(data, "", false, 2, false));
        assertEquals(Arrays.asList(folder, b, a), BrowserScreen.filtered(data, "", false, 3, true));
        assertEquals(Collections.singletonList(a), BrowserScreen.filtered(data, "TXT", true, 0, false));
    }

    @Test public void queuedDeleteCannotFollowAnEditedServer() throws Exception {
        try (var controller = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup()) {
            Ctx c = new Ctx(controller.get(), null);
            SmbSource.Server guest = SmbServers.save(c, null, "A", "first.invalid", 445,
                "", null, "", true, Collections.emptyList());
            try (SmbSource source = new SmbSource(guest, address -> false)) {
                var task = new JobStore.Task(JobStore.Kind.DELETE, source,
                    Collections.singletonList("/share/sample"), source, null);
                assertTrue(task.description(c).contains("SMB · A"));
                SmbSource.Server changed = SmbServers.save(c, guest.id, "B", "second.invalid", 445,
                    "", null, "", true, Collections.emptyList());
                assertNotEquals(guest.id, changed.id);
                assertThrows(java.io.IOException.class, () -> task.execute(c, null, null));
                SmbServers.delete(c, changed.id);
            }
        }
    }

    @Test public void sharedTextStaysOutOfTheJournalAndExpiresAfterProcessDeath() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        String content = UUID.randomUUID().toString();
        var items = IncomingShare.parse(app.getContentResolver(),
            new android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_TEXT, content));
        try (JobStore store = new JobStore(app)) {
            var task = JobStore.Task.incoming(items, LocalSource.INSTANCE, "/target");
            assertFalse(task.expired());
            store.add(task);
            try (var row = store.getReadableDatabase().rawQuery("SELECT * FROM pending", null)) {
                assertTrue(row.moveToFirst());
                for (int i = 0; i < row.getColumnCount(); i++)
                    if (!row.isNull(i)) assertFalse(row.getString(i).contains(content));
            }
        }
        try (JobStore store = new JobStore(app)) {
            assertTrue(store.pending().get(0).expired());
        }
    }
}
