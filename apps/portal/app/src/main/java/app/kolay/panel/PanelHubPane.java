package app.kolay.panel;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Birleşik Panel sekmesi: üstte Sunucu / Portal / Desk kısayolları + altta iki WebView. */
final class PanelHubPane extends LinearLayout {
    final MainActivity a;
    final WebPane panel, portal;
    private final TextView titleTv, chipSunucu, chipPortal, chipDesk;
    private final View gapPortal, gapDesk;
    private final HorizontalScrollView chipScroll;
    private int mode = 0; // 0: Sunucu, 1: Portal, 2: Desk

    PanelHubPane(MainActivity a, Dl dl) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        setBackgroundColor(Th.bg);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(6), Ui.dp(4));
        bar.setMinimumHeight(Ui.dp(48));
        bar.setBackground(Th.barBg(Th.bg, Th.line, false));

        titleTv = Ui.tv(a, "Panel", 22, Th.ink, true);
        titleTv.setPadding(Ui.dp(4), 0, 0, 0);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(titleTv, new LayoutParams(0, -2, 1));

        chipScroll = new HorizontalScrollView(a);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout chips = new LinearLayout(a);
        chips.setOrientation(HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);

        chipSunucu = compactChip("Sunucu", true);
        chipPortal = compactChip("Portal", false);
        chipDesk = compactChip("Desk", false);
        gapPortal = new View(a);
        gapDesk = new View(a);

        chips.addView(chipSunucu);
        chips.addView(gapPortal, new LayoutParams(Ui.dp(6), 1));
        chips.addView(chipPortal);
        chips.addView(gapDesk, new LayoutParams(Ui.dp(6), 1));
        chips.addView(chipDesk);
        chipScroll.addView(chips);
        bar.addView(chipScroll, new LayoutParams(0, -2, 1));

        ImageView rl = Ui.icon(a, R.drawable.ic_refresh, Th.ink2, 44);
        rl.setContentDescription("Yenile");
        rl.setOnClickListener(v -> reloadActive());
        bar.addView(rl);

        ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
        gear.setContentDescription("Ayarlar");
        gear.setOnClickListener(v -> a.openSettings());
        bar.addView(gear);
        addView(bar);

        FrameLayout body = new FrameLayout(a);
        panel = new WebPane(a, dl, false, "Sunucu", "/", Store.PANEL_URLS, true);
        portal = new WebPane(a, dl, true, "Portal", "/", Store.PORTAL_URL, true);
        portal.setVisibility(GONE);
        portal.setOnDeskSync(isDesk -> {
            if (mode != 0) {
                mode = isDesk ? 2 : 1;
                updateChipStyles();
            }
        });
        body.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        body.addView(portal, new FrameLayout.LayoutParams(-1, -1));
        addView(body, new LayoutParams(-1, 0, 1));

        chipSunucu.setOnClickListener(v -> showSunucu());
        chipPortal.setOnClickListener(v -> {
            if (mode == 1 && portal.isStarted()) portal.openPortal(false);
            else showPortal(false);
        });
        chipDesk.setOnClickListener(v -> {
            if (mode == 2 && portal.isStarted()) portal.openPortal(true);
            else showPortal(true);
        });

        refreshChips();
    }

    private TextView compactChip(String label, boolean sel) {
        TextView v = Ui.chip(a, label, sel);
        v.setPadding(Ui.dp(12), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        v.setMinHeight(Ui.dp(40));
        return v;
    }

    private void updateChipStyles() {
        Ui.styleChip(chipSunucu, mode == 0);
        Ui.styleChip(chipPortal, mode == 1);
        Ui.styleChip(chipDesk, mode == 2);
    }

    void refreshChips() {
        boolean hasPortal = !Net.norm(Store.get(a, Store.PORTAL_URL)).isEmpty();
        boolean hasDesk = !Net.norm(Store.get(a, Store.DESK_URL)).isEmpty();
        boolean hasRemote = hasPortal || hasDesk;
        if (!hasRemote && mode != 0) {
            mode = 0;
            panel.setVisibility(VISIBLE);
            portal.setVisibility(GONE);
        } else if (mode == 2 && !hasDesk) {
            mode = hasPortal ? 1 : 0;
        } else if (mode == 1 && !hasPortal && hasDesk) {
            mode = 2;
        }
        titleTv.setVisibility(hasRemote ? GONE : VISIBLE);
        chipScroll.setVisibility(hasRemote ? VISIBLE : GONE);
        gapPortal.setVisibility(hasPortal ? VISIBLE : GONE);
        chipPortal.setVisibility(hasPortal ? VISIBLE : GONE);
        gapDesk.setVisibility(hasDesk ? VISIBLE : GONE);
        chipDesk.setVisibility(hasDesk ? VISIBLE : GONE);
        updateChipStyles();
    }

    void showSunucu() {
        mode = 0;
        panel.setVisibility(VISIBLE);
        portal.setVisibility(GONE);
        refreshChips();
        panel.onShown();
    }

    void showPortal(boolean toDesk) {
        String portalUrl = Net.norm(Store.get(a, Store.PORTAL_URL));
        String deskUrl = Net.norm(Store.get(a, Store.DESK_URL));
        if (toDesk && deskUrl.isEmpty()) toDesk = false;
        if (!toDesk && portalUrl.isEmpty() && !deskUrl.isEmpty()) toDesk = true;
        if (portalUrl.isEmpty() && deskUrl.isEmpty()) {
            showSunucu();
            return;
        }
        mode = toDesk ? 2 : 1;
        panel.setVisibility(GONE);
        portal.setVisibility(VISIBLE);
        refreshChips();
        if (!portal.isStarted() || portal.isDesk() != toDesk) {
            portal.openPortal(toDesk);
        } else {
            portal.onShown();
        }
    }

    int getMode() { return mode; }

    void restoreMode(int m) {
        mode = (m == 1 || m == 2) ? m : 0;
        refreshChips();
    }

    boolean isSunucu() { return mode == 0; }

    void onShown() {
        refreshChips();
        if (mode == 0) {
            panel.setVisibility(VISIBLE);
            portal.setVisibility(GONE);
            panel.onShown();
        } else {
            panel.setVisibility(GONE);
            portal.setVisibility(VISIBLE);
            if (!portal.isStarted()) portal.openPortal(mode == 2);
            else portal.onShown();
        }
    }

    void reloadActive() {
        if (mode == 0) panel.reloadCurrent();
        else portal.reloadCurrent();
    }

    boolean back() {
        return mode == 0 ? panel.back() : portal.back();
    }

    void rebase(String p) {
        panel.rebase(p);
    }

    void afterSave() {
        refreshChips();
        panel.start();
        if (mode != 0) portal.openPortal(mode == 2);
        else portal.resetStarted();
    }
}
