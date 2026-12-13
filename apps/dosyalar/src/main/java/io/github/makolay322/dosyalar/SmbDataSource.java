package io.github.makolay322.dosyalar;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import java.io.EOFException;
import java.io.IOException;

/** One SMB handle per Media3 range. Buffer small extractor reads into network-sized requests. */
@androidx.media3.common.util.UnstableApi
final class SmbDataSource extends BaseDataSource {
    private final SmbSource source;
    private final FileItem item;
    private final byte[] buffer = new byte[256 * 1024];
    private SmbSource.RandomRead handle;
    private Uri uri;
    private long position, remaining;
    private int offset, count;

    SmbDataSource(SmbSource source, FileItem item) {
        super(true);
        this.source = source;
        this.item = item;
    }

    @Override public long open(DataSpec spec) throws IOException {
        transferInitializing(spec);
        position = spec.position;
        if (position > item.size) throw new EOFException();
        remaining = item.size - position;
        if (spec.length != C.LENGTH_UNSET) remaining = Math.min(remaining, spec.length);
        handle = source.openRandom(item.path);
        uri = spec.uri;
        offset = count = 0;
        transferStarted(spec);
        return remaining;
    }

    @Override public int read(byte[] dst, int start, int length) throws IOException {
        if (length == 0) return 0;
        if (remaining == 0) return C.RESULT_END_OF_INPUT;
        if (offset == count) {
            offset = 0;
            count = handle.read(position, buffer, 0, (int) Math.min(buffer.length, remaining));
            if (count <= 0) throw new EOFException();
        }
        int n = Math.min(length, count - offset);
        System.arraycopy(buffer, offset, dst, start, n);
        offset += n;
        position += n;
        remaining -= n;
        bytesTransferred(n);
        return n;
    }

    @Override public Uri getUri() { return uri; }

    @Override public void close() {
        if (handle == null) return;
        handle.close();
        handle = null;
        uri = null;
        transferEnded();
    }
}
