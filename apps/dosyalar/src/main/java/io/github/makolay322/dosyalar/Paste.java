package io.github.makolay322.dosyalar;

import java.util.ArrayList;
import java.util.List;

/** Runs the shared clipboard ({@link Files#clip}) into a folder: reads and clears it, then copies or moves as a job. */
final class Paste {
    private Paste() {}

    /** @param after UI thread, after a successful operation */
    static void run(Ctx c, FileSource dst, String dir, Runnable after) {
        if (Files.clip.isEmpty()) return;
        List<String> what = new ArrayList<>(Files.clip);
        boolean cut = Files.clipCut;
        FileSource from = Files.clipSrc;
        RecentFolders.remember(c, dst, dir);
        Files.clip.clear();
        Jobs.run(c, new JobStore.Task(cut ? JobStore.Kind.MOVE : JobStore.Kind.COPY, from, what, dst, dir), after);
    }

    /** Local paths among {@code paths} (for the media index; network paths are not indexed). */
    static List<String> localOnly(FileSource s, List<String> paths) { return s == LocalSource.INSTANCE ? paths : new ArrayList<>(); }
}
