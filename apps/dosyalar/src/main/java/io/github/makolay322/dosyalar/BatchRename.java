package io.github.makolay322.dosyalar;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class BatchRename {
    private BatchRename() {}

    static List<String> targets(List<FileItem> items, String base) {
        List<String> paths = new ArrayList<>();
        for (FileItem item : items) {
            int dot = item.name.lastIndexOf('.');
            String suffix = item.dir || dot <= 0 ? "" : item.name.substring(dot);
            paths.add(FileSource.child(FileSource.parent(item.path), base + " " + (paths.size() + 1) + suffix));
        }
        return paths;
    }

    /** Reject collisions and nested selections before changing any names. Never overwrite on failure. */
    static boolean run(FileSource source, List<FileItem> items, List<String> targets, List<String> changed) {
        Set<String> selected = new HashSet<>();
        for (FileItem item : items) selected.add(item.path);
        try {
            for (int i = 0; i < items.size(); i++) {
                String from = items.get(i).path, to = targets.get(i);
                for (String p = FileSource.parent(from); !p.equals("/"); p = FileSource.parent(p))
                    if (selected.contains(p)) return false;
                if (Ops.badName(FileSource.name(to)) != null || source.stat(from) == null ||
                        (!from.equals(to) && source.stat(to) != null)) return false;
            }
            for (int i = 0; i < items.size(); i++) {
                String from = items.get(i).path, to = targets.get(i);
                if (from.equals(to)) continue;
                source.rename(from, to);
                changed.add(from);
                changed.add(to);
            }
            return true;
        } catch (IOException | RuntimeException unavailable) { return false; }
    }
}
