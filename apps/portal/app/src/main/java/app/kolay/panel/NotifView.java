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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bildirim sekmesi: yerel SQLite geçmişi; tek kanal (sunucu+medya+ev); öncelik 4-5 vurgulu. */
final class NotifView extends LinearLayout {
    private final MainActivity a;
    private final ListView list;
    private final TextView empty, unreadTv, readAll;
    private final LinearLayout subBar;
    private final ImageView beyinBtn;
    private final Adapter ad = new Adapter();
    private final ExecutorService dbExec = Executors.newSingleThreadExecutor();
    private List<NtfyDb.Row> rows = new ArrayList<>();
    private final String grp = "sunucu";
    private final Runnable onNew = this::refresh;

    NotifView(MainActivity a) {
        super(a); this.a = a; setOrientation(VERTICAL); setBackgroundColor(Th.bg);
        beyinBtn = Ui.icon(a, R.drawable.ic_beyin, Th.accentInk, 44);
        beyinBtn.setContentDescription("Beyin");
        beyinBtn.setOnClickListener(v -> a.openBeyin());
        ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
        gear.setContentDescription("Ayarlar");
        gear.setOnClickListener(v -> a.openSettings());
        addView(Ui.header(a, "Bildirim", beyinBtn, gear));

        subBar = new LinearLayout(a);
        subBar.setOrientation(HORIZONTAL);
        subBar.setGravity(Gravity.CENTER_VERTICAL);
        subBar.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        subBar.setBackground(Th.barBg(Th.bg, Th.line, false));
        subBar.setVisibility(GONE);
        unreadTv = Ui.tv(a, "", 13, Th.ink3, true);
        subBar.addView(unreadTv, new LayoutParams(0, -2, 1));
        readAll = Ui.button(a, "Tümünü okundu yap", false);
        readAll.setTextSize(13);
        readAll.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        readAll.setOnClickListener(v -> markAllRead());
        subBar.addView(readAll);
        addView(subBar);

        FrameLayout fl = new FrameLayout(a);
        list = new ListView(a); list.setDivider(null); list.setSelector(android.R.color.transparent); list.setAdapter(ad); list.setClipToPadding(false);
        list.setPadding(0, Ui.dp(4), 0, Ui.dp(8));
        list.setOnItemClickListener((p, v, i, id) -> { if (i >= 0 && i < rows.size()) detail(rows.get(i)); });
        fl.addView(list, new FrameLayout.LayoutParams(-1, -1));
        empty = Ui.tv(a, "", 14, Th.ink3, false); empty.setGravity(Gravity.CENTER); empty.setPadding(Ui.dp(32), 0, Ui.dp(32), 0);
        fl.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        addView(fl, new LayoutParams(-1, 0, 1));
    }

    void refreshBeyin(boolean show) { beyinBtn.setVisibility(show ? VISIBLE : GONE); }
    Runnable getOnNew() { return onNew; }
    void onShown() { Bus.add(onNew); refresh(); }
    void onHidden() { Bus.remove(onNew); }
    void shutdown() { dbExec.shutdown(); }

    private void markAllRead() {
        for (NtfyDb.Row r : rows) r.read = true;
        ad.notifyDataSetChanged();
        updateSubBar();
        final NtfyDb db = NtfyDb.get(a);
        dbExec.execute(() -> {
            db.markAllRead(null);
            a.runOnUiThread(a::updateBadge);
        });
    }

    private void updateSubBar() {
        if (rows.isEmpty()) {
            subBar.setVisibility(GONE);
            return;
        }
        int unread = 0;
        for (NtfyDb.Row r : rows) if (!r.read) unread++;
        subBar.setVisibility(VISIBLE);
        unreadTv.setText(unread > 0 ? unread + " okunmamış" : "Tümü okundu");
        unreadTv.setTextColor(unread > 0 ? Th.accentInk : Th.ink3);
        readAll.setEnabled(unread > 0);
        readAll.setAlpha(unread > 0 ? 1f : 0.45f);
    }

    void refresh() {
        final NtfyDb db = NtfyDb.get(a);
        dbExec.execute(() -> {
            final List<NtfyDb.Row> r = db.list(grp, 300);
            a.runOnUiThread(() -> {
                rows = r;
                ad.notifyDataSetChanged();
                String st = NtfyService.state;
                empty.setText(r.isEmpty() ? ("Henüz bildirim yok" + (st.isEmpty() ? "" : "\n" + st)) : "");
                updateSubBar();
                a.updateBadge();
            });
        });
    }

    private static final class Holder {
        LinearLayout card;
        View mark;
        TextView tag, time, title, msg;
        NtfyDb.Row row;
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View cv, ViewGroup p) {
            Holder h;
            if (cv == null) {
                LinearLayout wrap = new LinearLayout(a);
                wrap.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(4));
                LinearLayout c = new LinearLayout(a);
                c.setOrientation(HORIZONTAL);
                View mark = new View(a);
                LayoutParams ml = new LayoutParams(Ui.dp(4), -1);
                ml.setMargins(Ui.dp(6), Ui.dp(10), 0, Ui.dp(10));
                c.addView(mark, ml);

                LinearLayout b = new LinearLayout(a);
                b.setOrientation(VERTICAL);
                b.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(14), Ui.dp(10));
                LinearLayout top = new LinearLayout(a);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView tag = Ui.tv(a, "", 11, Th.accentInk, true);
                tag.setSingleLine(true); tag.setEllipsize(TextUtils.TruncateAt.END);
                top.addView(tag, new LayoutParams(0, -2, 1));
                TextView time = Ui.tv(a, "", 12, Th.ink3, false);
                time.setPadding(Ui.dp(8), 0, 0, 0);
                top.addView(time);
                b.addView(top);

                TextView title = Ui.tv(a, "", 15, Th.ink, false);
                title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
                b.addView(title);

                TextView msg = Ui.tv(a, "", 13, Th.ink2, false);
                msg.setEllipsize(TextUtils.TruncateAt.END);
                msg.setPadding(0, Ui.dp(2), 0, 0);
                b.addView(msg);

                c.addView(b, new LayoutParams(0, -2, 1));
                wrap.addView(c, new LayoutParams(-1, -2));

                h = new Holder();
                h.card = c; h.mark = mark; h.tag = tag; h.time = time; h.title = title; h.msg = msg;
                c.setOnClickListener(v -> { if (h.row != null) detail(h.row); });
                wrap.setTag(h);
                cv = wrap;
            } else {
                h = (Holder) cv.getTag();
            }

            NtfyDb.Row r = rows.get(i);
            h.row = r;
            int bar = r.prio >= 5 ? Th.danger : r.prio == 4 ? Th.warn : 0;
            h.card.setBackground(Th.ripple(
                Th.alpha(bar != 0 ? bar : Th.accent, 42),
                Th.box(bar != 0 ? Th.alpha(bar, 36) : Th.surface, 12, bar != 0 ? Th.alpha(bar, 120) : Th.line)));
            h.mark.setBackground(Th.box(bar != 0 ? bar : (r.read ? 0 : Th.accent), 2, 0));
            h.tag.setText((r.prio >= 5 ? "KRİTİK · " : r.prio == 4 ? "ÖNEMLİ · " : "") + r.topic);
            h.tag.setTextColor(bar != 0 ? bar : Th.accentInk);
            h.time.setText(Ui.ago(r.time));

            String title = r.title != null && !r.title.isEmpty() ? r.title : null;
            if (title != null) {
                h.title.setVisibility(VISIBLE);
                h.title.setText(title);
                h.title.setTypeface(r.read ? android.graphics.Typeface.DEFAULT : android.graphics.Typeface.DEFAULT_BOLD);
            } else {
                h.title.setVisibility(GONE);
            }
            h.msg.setText(Md.plain(r.body));
            h.msg.setMaxLines(title == null ? 3 : 2);
            return cv;
        }
    }

    private void detail(final NtfyDb.Row r) {
        if (!r.read) {
            r.read = true;
            ad.notifyDataSetChanged();
            updateSubBar();
            final NtfyDb db = NtfyDb.get(a);
            dbExec.execute(() -> {
                db.markRead(r.id);
                a.runOnUiThread(a::updateBadge);
            });
        }
        final Dialog d = new Dialog(a, Th.light ? android.R.style.Theme_Material_Light_Dialog_NoActionBar : android.R.style.Theme_Material_Dialog_NoActionBar);
        Window w = d.getWindow();
        w.setBackgroundDrawable(Th.sheet(Th.surface));
        w.setGravity(Gravity.BOTTOM);

        ScrollView s = new ScrollView(a);
        LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL); b.setPadding(Ui.dp(20), Ui.dp(20), Ui.dp(20), Ui.dp(24));
        int prioColor = r.prio >= 5 ? Th.danger : r.prio == 4 ? Th.warn : Th.ink3;
        b.addView(Ui.tv(a, r.topic + " · " + Ui.clock(r.time) + (r.prio >= 4 ? " · öncelik " + r.prio : ""), 12, prioColor, true));
        if (r.title != null && !r.title.isEmpty()) {
            TextView t = Ui.tv(a, r.title, 18, Th.ink, true);
            t.setPadding(0, Ui.dp(6), 0, Ui.dp(8));
            b.addView(t);
        }
        TextView m = Ui.tv(a, "", 15, Th.ink2, false);
        m.setText(Md.render(r.body, Th.accentInk));
        m.setMovementMethod(LinkMovementMethod.getInstance());
        m.setLineSpacing(0, 1.15f);
        m.setPadding(0, Ui.dp(6), 0, 0);
        b.addView(m);
        if (r.click != null && !r.click.isEmpty()) {
            TextView open = Ui.button(a, "Aç", true);
            open.setOnClickListener(v -> { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(r.click))); } catch (Exception ignored) {} });
            LayoutParams ol = new LayoutParams(-1, -2); ol.topMargin = Ui.dp(16); b.addView(open, ol);
        }
        s.addView(b);
        d.setContentView(s);
        d.show();
        w.setGravity(Gravity.BOTTOM);
        w.setBackgroundDrawable(Th.sheet(Th.surface));
        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }
}
