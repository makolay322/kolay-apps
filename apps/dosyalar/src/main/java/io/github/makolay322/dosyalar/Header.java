package io.github.makolay322.dosyalar;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared page header: back button, title and a (swappable) subtitle. */
public final class Header {
    public final LinearLayout view;
    public final TextView title, subtitle;

    public Header(Ctx c, String title, String sub, Runnable onBack) { this(c, title, sub, onBack, null); }

    public Header(Ctx c, String title, String sub, Runnable onBack, View trailing) {
        view = new LinearLayout(c.a);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(c.dp(Ui.GUTTER), c.dp(12), c.dp(Ui.GUTTER), c.dp(14));
        view.addView(Ui.iconButton(c, Icon.Kind.BACK, Label.BACK.text(), onBack));
        LinearLayout t = new LinearLayout(c.a);
        t.setOrientation(LinearLayout.VERTICAL);
        this.title = Ui.text(c, title, Ui.T_TITLE, c.p.ink, 800);
        if (!c.p.serifHeads) this.title.setLetterSpacing(-0.01f);
        this.title.setSingleLine(true); this.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(this.title);
        subtitle = Ui.text(c, sub, 13, c.p.muted, 400);
        subtitle.setMaxLines(2); subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(subtitle, Ui.lp(-2, -2, 0, c.dp(2), 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(c.dp(14));
        view.addView(t, lp);
        if (trailing != null) { view.addView(trailing); ((LinearLayout.LayoutParams) trailing.getLayoutParams()).setMarginStart(c.dp(8)); }
    }
}
