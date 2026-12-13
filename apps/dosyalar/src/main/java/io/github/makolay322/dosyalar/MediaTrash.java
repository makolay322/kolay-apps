package io.github.makolay322.dosyalar;

import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.IntentSender;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Only offer Android's recoverable delete when the whole selection maps to indexed media. */
@RequiresApi(30)
final class MediaTrash {
    static final int TRASH = 4104, RESTORE = 4105;

    private MediaTrash() {}

    @SuppressWarnings("deprecation")
    static List<Uri> lookup(ContentResolver resolver, List<String> paths) {
        List<Uri> result = new ArrayList<>();
        if (paths.size() > 2000) return result;
        Set<String> missing = new HashSet<>(paths);
        String[] columns = {MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.VOLUME_NAME,
            MediaStore.MediaColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE};
        try {
            for (int i = 0; i < paths.size(); i += 200) {
                String[] args = paths.subList(i, Math.min(i + 200, paths.size())).toArray(new String[0]);
                String selection = columns[0] + " IN (" + String.join(",", Collections.nCopies(args.length, "?")) + ")";
                try (Cursor rows = resolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                        columns, selection, args, null)) {
                    if (rows == null) return Collections.emptyList();
                    while (rows.moveToNext()) {
                        String volume = rows.getString(1);
                        Uri collection;
                        switch (rows.getInt(3)) {
                            case MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE: collection = MediaStore.Images.Media.getContentUri(volume); break;
                            case MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO: collection = MediaStore.Audio.Media.getContentUri(volume); break;
                            case MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO: collection = MediaStore.Video.Media.getContentUri(volume); break;
                            default: return Collections.emptyList();
                        }
                        if (!missing.remove(rows.getString(0))) return Collections.emptyList();
                        result.add(ContentUris.withAppendedId(collection, rows.getLong(2)));
                    }
                }
            }
        } catch (RuntimeException unavailable) { return Collections.emptyList(); }
        return missing.isEmpty() ? result : Collections.emptyList();
    }

    static void request(Ctx c, List<Uri> items, boolean trash) {
        try {
            PendingIntent request = MediaStore.createTrashRequest(c.a.getContentResolver(), items, trash);
            c.a.startIntentSenderForResult(request.getIntentSender(), trash ? TRASH : RESTORE, null, 0, 0, 0);
        } catch (IntentSender.SendIntentException | RuntimeException e) {
            Files.toast(c, Label.SYSTEM_TRASH_UNAVAILABLE.text());
        }
    }
}
