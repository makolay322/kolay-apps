package io.github.makolay322.dosyalar;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.Reader;

/** Bounded preview using the salvaged viewer's BOM and charset handling. */
final class TextScreen extends Screen {
    private final FileSource source;
    private final FileItem item;
    private boolean closed;

    TextScreen(FileSource source, FileItem item) { this.source = source; this.item = item; }

    @Override public View create() {
        LinearLayout page = new LinearLayout(c.a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(new Header(c, item.name, Files.size(item.size), c.nav::pop,
            Ui.iconButton(c, Icon.Kind.LINK, Label.OPEN_WITH.text(), () -> Files.openWith(c, source, item))).view);
        ScrollView scroll = new ScrollView(c.a);
        TextView text = Ui.text(c, Label.LOADING.text(), 15, c.p.ink, 400);
        text.setPadding(c.dp(16), 0, c.dp(16), c.dp(24));
        text.setTextIsSelectable(true);
        scroll.addView(text);
        page.addView(scroll);
        c.io.execute(() -> {
            StringBuilder result = new StringBuilder();
            try (Reader reader = Plain.reader(source.openRead(item.path))) {
                char[] buf = new char[4096];
                for (int n; (n = reader.read(buf)) > 0;) {
                    result.append(buf, 0, n);
                    if (result.length() >= 128 * 1024) { result.append("\n…"); break; }
                }
                if (result.length() == 0) result.append(Label.READER_NO_FILE.text());
            } catch (IOException | RuntimeException e) { result.append(Label.CANNOT_READ_DOCUMENT.text()); }
            c.ui.post(() -> { if (!closed) text.setText(result); });
        });
        return page;
    }

    @Override public void onDestroy() { closed = true; }
}
