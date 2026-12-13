package io.github.makolay322.dosyalar;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** The media index can omit downloads or report them as generic binary data. */
final class ApkIndex {
    private ApkIndex() {}

    static boolean matches(String name) {
        return name.length() > 4 && name.regionMatches(true, name.length() - 4, ".apk", 0, 4);
    }

    static List<FileItem> scan(FileSource source, List<Files.Volume> volumes, boolean hidden, AtomicBoolean stop) {
        List<FileItem> result = new ArrayList<>();
        if (source instanceof SafSource) {
            Ops.search(source, "/", ".apk", true, hidden, item -> {
                if (!item.dir && matches(item.name)) result.add(item);
            }, stop::get);
            return result;
        }
        Set<Path> seen = new HashSet<>();
        for (Files.Volume volume : volumes) {
            if (stop.get()) break;
            Path root = new java.io.File(volume.path).toPath();
            Path data = root.resolve("Android/data"), obb = root.resolve("Android/obb");
            try {
                // Default walk does not follow links. Skip individual unreadable directories.
                java.nio.file.Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
                    @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                        if (stop.get()) return FileVisitResult.TERMINATE;
                        Path name = dir.getFileName();
                        if (dir.equals(data) || dir.equals(obb) ||
                            (!hidden && !dir.equals(root) && name != null && name.toString().startsWith(".")))
                            return FileVisitResult.SKIP_SUBTREE;
                        return FileVisitResult.CONTINUE;
                    }

                    @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (stop.get()) return FileVisitResult.TERMINATE;
                        Path fn = file.getFileName();
                        if (fn == null) return FileVisitResult.CONTINUE;
                        String name = fn.toString();
                        if (attrs.isRegularFile() && matches(name) && (hidden || !name.startsWith(".")) && seen.add(file))
                            result.add(new FileItem(file.toString(), false, attrs.size(), attrs.lastModifiedTime().toMillis()));
                        return FileVisitResult.CONTINUE;
                    }

                    @Override public FileVisitResult visitFileFailed(Path file, IOException error) {
                        return stop.get() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                    }

                    @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) {
                        return stop.get() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException | SecurityException ignored) { /* volume removed mid-scan */ }
        }
        return result;
    }
}
