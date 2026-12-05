package app.kolay.panel;

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Bildirim sekmesi: yerel SQLite geçmişi; tek kanal (sunucu+medya+ev); öncelik 4-5 vurgulu. */
final class NotifView extends LinearLayout {
    private final MainActivity a;
    private final ListView list;
    private final TextView empty;
    private final Adapter ad = new Adapter();
    private List<NtfyDb.Row> rows = new ArrayList<>();
    private String grp = "sunucu";
    private final Runnable onNew = this::refresh;

    NotifView(MainActivity a) {
        super(a); this.a = a; setOrientation(VERTICAL); setBackgroundColor(Th.bg);
        TextView readAll = Ui.button(a, "Okundu", false); readAll.setTextSize(13); readAll.setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
        readAll.setOnClickListener(v -> { NtfyDb.get(a).markAllRead(null); refresh(); a.updateBadge(); });
        android.widget.ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
        gear.setOnClickListener(v -> a.openSettings());
        addView(Ui.header(a, "Bildirim", readAll, gear));
        FrameLayout fl = new FrameLayout(a);
        list = new ListView(a); list.setDivider(null); list.setSelector(android.R.color.transparent); list.setAdapter(ad); list.setClipToPadding(false);
        list.setOnItemClickListener((p, v, i, id) -> detail(rows.get(i)));
        fl.addView(list, new FrameLayout.LayoutParams(-1, -1));
        empty = Ui.tv(a, "", 14, Th.ink3, false); empty.setGravity(Gravity.CENTER); empty.setPadding(Ui.dp(32), 0, Ui.dp(32), 0);
        fl.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        addView(fl, new LayoutParams(-1, 0, 1));
    }

    Runnable getOnNew() { return onNew; }
    void onShown() { Bus.add(onNew); refresh(); }
    /** Sekmeden ayrılırken görülenler okundu sayılır. */
    void onHidden() { Bus.remove(onNew); NtfyDb.get(a).markAllRead(grp); a.updateBadge(); }

    void refresh() {
        final NtfyDb db = NtfyDb.get(a);
        new Thread(() -> {
            final List<NtfyDb.Row> r = db.list(grp, 300);
                        a.runOnUiThread(() -> {
                rows = r; ad.notifyDataSetChanged();
                String st = NtfyService.state;
                empty.setText(r.isEmpty() ? ("Henüz bildirim yok" + (st.isEmpty() ? "" : "\n" + st)) : "");
                a.updateBadge();
            });
        }).start();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View cv, ViewGroup p) {
            NtfyDb.Row r = rows.get(i);
            LinearLayout wrap = new LinearLayout(a); wrap.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(4));
            int bar = r.prio >= 5 ? Th.danger : r.prio == 4 ? Th.warn : 0;
            LinearLayout c = new LinearLayout(a); c.setOrientation(HORIZONTAL);
            c.setBackground(Th.box(bar != 0 ? Th.alpha(bar, 36) : Th.surface, 12, bar != 0 ? Th.alpha(bar, 120) : Th.line));
            View mark = new View(a);
            mark.setBackground(Th.box(bar != 0 ? bar : (r.read ? 0 : Th.accent), 2, 0));
            LayoutParams ml = new LayoutParams(Ui.dp(4), -1); ml.setMargins(Ui.dp(6), Ui.dp(10), 0, Ui.dp(10));
            c.addView(mark, ml);
            LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL); b.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(14), Ui.dp(10));
            LinearLayout top = new LinearLayout(a); top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tag = Ui.tv(a, (r.prio >= 5 ? "KRİTİK · " : r.prio == 4 ? "ÖNEMLİ · " : "") + r.topic, 11, bar != 0 ? bar : Th.accentInk, true);
            top.addView(tag, new LayoutParams(0, -2, 1));
            top.addView(Ui.tv(a, Ui.ago(r.time), 12, Th.ink3, false));
            b.addView(top);
            String title = r.title != null && !r.title.isEmpty() ? r.title : null;
            if (title != null) { TextView t = Ui.tv(a, title, 15, Th.ink, !r.read); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); b.addView(t); }
            TextView m = Ui.tv(a, Md.plain(r.body), 13, Th.ink2, false); m.setMaxLines(title == null ? 3 : 2); m.setEllipsize(TextUtils.TruncateAt.END);
            m.setPadding(0, Ui.dp(2), 0, 0); b.addView(m);
            c.addView(b, new LayoutParams(0, -2, 1));
            wrap.addView(c, new LayoutParams(-1, -2));
            return wrap;
        }
    }

    private void detail(final NtfyDb.Row r) {
        NtfyDb.get(a).markRead(r.id); r.read = true; ad.notifyDataSetChanged(); a.updateBadge();
        final Dialog d = new Dialog(a, Th.light ? android.R.style.Theme_Material_Light_Dialog_NoActionBar : android.R.style.Theme_Material_Dialog_NoActionBar);
        Window w = d.getWindow(); w.setBackgroundDrawable(Th.sheet(Th.surface));
        w.setGravity(Gravity.BOTTOM); w.setLayout(-1, WindowManager.LayoutParams.WRAP_CONTENT);
        ScrollView s = new ScrollView(a);
        LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL); b.setPadding(Ui.dp(20), Ui.dp(20), Ui.dp(20), Ui.dp(24));
        b.addView(Ui.tv(a, r.topic + " · " + Ui.clock(r.time) + (r.prio >= 4 ? " · öncelik " + r.prio : ""), 12, r.prio >= 4 ? Th.warn : Th.ink3, true));
        if (r.title != null && !r.title.isEmpty()) { TextView t = Ui.tv(a, r.title, 18, Th.ink, true); t.setPadding(0, Ui.dp(6), 0, Ui.dp(8)); b.addView(t); }
        TextView m = Ui.tv(a, "", 15, Th.ink2, false); m.setText(Md.render(r.body, Th.accentInk)); m.setMovementMethod(LinkMovementMethod.getInstance());
        m.setLineSpacing(0, 1.15f); m.setPadding(0, Ui.dp(6), 0, 0); b.addView(m);
        if (r.click != null && !r.click.isEmpty()) {
            TextView open = Ui.button(a, "Aç", true);
            open.setOnClickListener(v -> { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(r.click))); } catch (Exception ignored) {} });
            LayoutParams ol = new LayoutParams(-1, -2); ol.topMargin = Ui.dp(16); b.addView(open, ol);
        }
        s.addView(b); d.setContentView(s); d.show();
    }
}
