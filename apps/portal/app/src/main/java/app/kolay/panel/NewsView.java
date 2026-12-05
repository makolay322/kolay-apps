package app.kolay.panel;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Haber sekmesi: tek sütunlu liste; sayfalama before_id ile, yenileme aşağı-çek veya üst yenile düğmesiyle. */
final class NewsView extends LinearLayout {
    private final MainActivity a;
    private final ScrollView sv;
    private final LinearLayout list, emptyBox;
    private final TextView status, emptyMsg;
    private final ImageView beyinBtn;
    private long nextBefore = -1;
    private boolean loading, end, started;
    private float pullY0 = -1; private boolean pullArmed;
    private int gen;
    private final List<NewsApi.Item> shown = new ArrayList<>();

    NewsView(MainActivity a) {
        super(a); this.a = a; setOrientation(VERTICAL); setBackgroundColor(Th.bg);
        ImageView rl = Ui.icon(a, R.drawable.ic_refresh, Th.ink2, 44);
        rl.setContentDescription("Yenile");
        rl.setOnClickListener(v -> { note("Yenileniyor…"); reload(); });
        beyinBtn = Ui.icon(a, R.drawable.ic_beyin, Th.accentInk, 44);
        beyinBtn.setContentDescription("Beyin");
        beyinBtn.setOnClickListener(v -> a.openBeyin());
        ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
        gear.setContentDescription("Ayarlar");
        gear.setOnClickListener(v -> a.openSettings());
        addView(Ui.header(a, "Haber", rl, beyinBtn, gear));

        status = Ui.tv(a, "", 13, Th.ink3, false);
        status.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(6)); status.setVisibility(GONE);
        addView(status);

        FrameLayout fl = new FrameLayout(a);
        sv = new ScrollView(a); sv.setFillViewport(true); sv.setOverScrollMode(OVER_SCROLL_NEVER);
        list = new LinearLayout(a); list.setOrientation(VERTICAL);
        list.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(16));
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        fl.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        emptyBox = new LinearLayout(a);
        emptyBox.setOrientation(VERTICAL);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setPadding(Ui.dp(32), Ui.dp(32), Ui.dp(32), Ui.dp(32));
        emptyBox.setClickable(false);
        emptyBox.setVisibility(GONE);
        emptyMsg = Ui.tv(a, "", 15, Th.ink2, false);
        emptyMsg.setGravity(Gravity.CENTER);
        emptyBox.addView(emptyMsg);
        TextView retry = Ui.button(a, "Tekrar dene", false);
        LayoutParams rlLp = new LayoutParams(-2, -2); rlLp.topMargin = Ui.dp(16);
        retry.setOnClickListener(v -> { note("Yenileniyor…"); reload(); });
        emptyBox.addView(retry, rlLp);
        fl.addView(emptyBox, new FrameLayout.LayoutParams(-1, -1));

        addView(fl, new LayoutParams(-1, 0, 1));

        // aşağı-çek-yenile: en üstteyken parmak ~96dp aşağı çekilip bırakılırsa liste yeniden çekilir
        sv.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: pullY0 = sv.getScrollY() == 0 ? e.getRawY() : -1; pullArmed = false; break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (pullY0 < 0 && sv.getScrollY() == 0) pullY0 = e.getRawY();
                    if (pullY0 >= 0 && sv.getScrollY() == 0 && e.getRawY() - pullY0 > Ui.dp(96)) { if (!pullArmed) note("Bırakınca yenilenir"); pullArmed = true; }
                    else if (pullArmed) { pullArmed = false; note(""); }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                    if (pullArmed && sv.getScrollY() == 0) { pullArmed = false; note("Yenileniyor…"); reload(); }
                    pullY0 = -1; break;
                case android.view.MotionEvent.ACTION_CANCEL:
                    pullY0 = -1;
                    if (pullArmed) { pullArmed = false; note(""); }
                    break;
            }
            return false;
        });
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            View c = sv.getChildAt(0);
            if (c != null && y + sv.getHeight() >= c.getHeight() - Ui.dp(700)) loadMore();
        });
    }

    void refreshBeyin(boolean show) { beyinBtn.setVisibility(show ? VISIBLE : GONE); }
    boolean isStarted() { return started; }

    /** Sekme ilk gösterildiğinde. */
    void onShown() { if (!started) { started = true; reload(); } }

    private void note(String t) { a.runOnUiThread(() -> { status.setText(t); status.setVisibility(t == null || t.isEmpty() ? GONE : VISIBLE); }); }

    void reload() {
        started = true;
        gen++; nextBefore = -1; end = false; loading = false; shown.clear();
        list.removeAllViews();
        emptyBox.setVisibility(GONE);
        loadMore();
    }

    /** Aktif Haber API tabanını bulur (önce önbellek, yoksa paralel seçim). */
    private String base(boolean force) {
        String b = Store.active(a, "news");
        if (!force && !b.isEmpty()) return b;
        b = Net.pick(Store.urls(a, Store.NEWS_URLS), "/api/status", 1500);
        Store.setActive(a, "news", b);
        return b;
    }

    private NewsApi api(boolean force) throws Exception {
        String tok = Store.get(a, Store.NEWS_TOKEN);
        if (tok.isEmpty()) throw new Exception("Ayarlardan Haber API adresi ve token girin");
        String b = base(force);
        if (b == null) throw new Exception("Haber sunucusuna şu an ulaşılamıyor");
        return new NewsApi(b, tok);
    }

    void loadMore() {
        if (loading || end) return;
        loading = true; final int g = gen; final long before = nextBefore;
        if (shown.isEmpty()) {
            emptyBox.setVisibility(GONE);
            note("Yükleniyor…");
        }
        new Thread(() -> {
            try {
                NewsApi.Page p;
                try { p = api(false).items(before, 30); }
                catch (java.io.IOException e) { p = api(true).items(before, 30); }   // ağ değişti: yeniden seç
                final NewsApi.Page page = p;
                a.runOnUiThread(() -> {
                    if (g != gen) return;
                    addCards(page.items);
                    nextBefore = page.nextBeforeId; if (page.nextBeforeId <= 0 || page.items.isEmpty()) end = true;
                    loading = false;
                    note("");
                    if (shown.isEmpty()) {
                        emptyMsg.setText("Henüz haber yok");
                        emptyBox.setVisibility(VISIBLE);
                    } else {
                        emptyBox.setVisibility(GONE);
                    }
                });
            } catch (final Exception e) {
                Store.setActive(a, "news", "");
                a.runOnUiThread(() -> {
                    if (g != gen) return;
                    loading = false;
                    String msg = e.getMessage() == null ? "Hata" : e.getMessage();
                    if (shown.isEmpty()) {
                        note("");
                        emptyMsg.setText(msg);
                        emptyBox.setVisibility(VISIBLE);
                    } else {
                        emptyBox.setVisibility(GONE);
                        note(msg);
                    }
                });
            }
        }).start();
    }

    /** Liste yayın zamanına göre azalan gelir (sunucu ts DESC); tek sütun, her satır tam genişlikte bir karo. */
    private void addCards(List<NewsApi.Item> items) {
        for (NewsApi.Item it : items) {
            shown.add(it);
            list.addView(card(it));
        }
    }

    /** Karo: solda kare thumbnail, sağda başlık + kaynak + zaman. */
    private View card(final NewsApi.Item it) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(HORIZONTAL);
        c.setBackground(Th.ripple(Th.alpha(Th.accent, 42), Th.box(Th.surface, 14, Th.line)));
        c.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        LayoutParams lp = new LayoutParams(-1, -2); lp.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4)); c.setLayoutParams(lp);
        final int th = Ui.dp(56);
        ImageView iv = new ImageView(a); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.addView(thumb(iv, srcName(it), 8, 11), new LayoutParams(th, th));
        if (it.image != null) Img.load(a, iv, imgUrl(it.image), th, null);
        LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL); b.setPadding(Ui.dp(8), 0, 0, 0);
        TextView t = Ui.tv(a, it.title, 14, Th.ink, true); t.setMaxLines(5); t.setEllipsize(TextUtils.TruncateAt.END); b.addView(t);
        int n = it.sources.size();
        String src = it.source.isEmpty() ? (n > 0 ? it.sources.get(0).name : "") : it.source;
        if (n > 1) src = src + " +" + (n - 1);
        if (!src.isEmpty()) {
            TextView s = Ui.tv(a, src, 12, Th.accentInk, true); s.setSingleLine(true); s.setEllipsize(TextUtils.TruncateAt.END); s.setPadding(0, Ui.dp(4), 0, 0); b.addView(s);
        }
        if (it.ts > 0) { TextView m = Ui.tv(a, Ui.ago(it.ts), 12, Th.ink3, false); m.setSingleLine(true); b.addView(m); }
        c.addView(b, new LayoutParams(0, -2, 1));
        c.setOnClickListener(v -> detail(it));
        return c;
    }

    private static String srcName(NewsApi.Item it) {
        String n = it.source.isEmpty() ? (it.sources.isEmpty() ? "" : it.sources.get(0).name) : it.source;
        return n == null ? "" : n.trim();
    }

    /** Resim yoksa / yüklenemezse görünen yer tutucu: gazete ikonu + kaynak baş harfi (tema renkleri, ağ isteği yok). */
    private FrameLayout thumb(ImageView iv, String src, int radius, int letterSp) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Th.box(Th.accentSoft, radius, 0)); f.setClipToOutline(true);
        f.addView(new NewsIcon(a, Th.accentInk, src.isEmpty() ? "" : src.substring(0, src.offsetByCodePoints(0, 1)).toUpperCase(new java.util.Locale("tr", "TR")), letterSp),
            new FrameLayout.LayoutParams(-1, -1));
        if (iv != null) f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    /** Gazete çizimi (Canvas) + baş harf. */
    static final class NewsIcon extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final String ch; private final int sp;
        NewsIcon(android.content.Context c, int color, String ch, int sp) {
            super(c); this.ch = ch; this.sp = sp; p.setColor(color);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h) * 0.46f, st = Math.max(1.5f, s / 12f);
            float x = (w - s) / 2f, y = (h - s) / 2f - (ch.isEmpty() ? 0 : s * 0.22f);
            p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(st); p.setStrokeCap(android.graphics.Paint.Cap.ROUND); p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            cv.drawRoundRect(new android.graphics.RectF(x, y, x + s * 0.78f, y + s), s * 0.06f, s * 0.06f, p);
            cv.drawLine(x + s * 0.78f, y + s * 0.3f, x + s, y + s * 0.3f, p);
            cv.drawLine(x + s, y + s * 0.3f, x + s, y + s * 0.85f, p);
            for (int i = 0; i < 3; i++) { float ly = y + s * (0.3f + 0.22f * i); cv.drawLine(x + s * 0.14f, ly, x + s * (i == 2 ? 0.45f : 0.64f), ly, p); }
            if (!ch.isEmpty()) {
                p.setStyle(android.graphics.Paint.Style.FILL); p.setTextAlign(android.graphics.Paint.Align.CENTER);
                p.setTextSize(Th.dp(sp)); p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                cv.drawText(ch, w / 2f, y + s + (h - y - s) * 0.5f + p.getTextSize() * 0.35f, p);
            }
        }
    }

    private String imgUrl(String u) {
        if (u.startsWith("/")) { String b = Store.active(a, "news"); if (!b.isEmpty()) return b + u; }
        return u;
    }

    /** Tam ekran detay (Geri, ESC ve Kapat düğmesi kapatır). */
    private void detail(final NewsApi.Item it) {
        final Dialog d = new Dialog(a, Th.light ? android.R.style.Theme_Material_Light_NoActionBar : android.R.style.Theme_Material_NoActionBar);
        Window w = d.getWindow(); w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Th.bg));
        w.setLayout(-1, -1);
        d.setCancelable(true);
        d.setOnKeyListener((dl, code, ev) -> { if (code == android.view.KeyEvent.KEYCODE_ESCAPE && ev.getAction() == android.view.KeyEvent.ACTION_UP) { dl.dismiss(); return true; } return false; });
        LinearLayout root = new LinearLayout(a); root.setOrientation(VERTICAL); root.setBackgroundColor(Th.bg);
        LinearLayout bar = new LinearLayout(a); bar.setOrientation(HORIZONTAL); bar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        bar.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(4));
        bar.setBackground(Th.barBg(Th.bg, Th.line, false));
        TextView close = Ui.button(a, "✕  Kapat", false); close.setOnClickListener(v -> d.dismiss());
        bar.addView(close, new LayoutParams(-2, Ui.dp(44)));
        root.addView(bar, new LayoutParams(-1, -2));

        ScrollView s = new ScrollView(a);
        LinearLayout b = new LinearLayout(a); b.setOrientation(VERTICAL); b.setPadding(Ui.dp(20), Ui.dp(12), Ui.dp(20), Ui.dp(32));
        if (it.image != null) {
            ImageView iv = new ImageView(a); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int cw = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(40);
            LayoutParams il = new LayoutParams(-1, (int) (cw * 0.56)); il.bottomMargin = Ui.dp(12);
            b.addView(thumb(iv, srcName(it), 10, 16), il); Img.load(a, iv, imgUrl(it.image), cw, null);
        } else {
            LayoutParams il = new LayoutParams(-1, Ui.dp(112)); il.bottomMargin = Ui.dp(12);
            b.addView(thumb(null, srcName(it), 10, 16), il);
        }
        TextView titleTv = Ui.tv(a, it.title, 22, Th.ink, true);
        titleTv.setTextIsSelectable(true);
        b.addView(titleTv);

        List<String> parts = new ArrayList<>();
        if (!it.source.isEmpty()) parts.add(it.source);
        if (!it.category.isEmpty()) parts.add(it.category);
        if (it.ts > 0) parts.add(Ui.clock(it.ts));
        String meta = TextUtils.join(" · ", parts);
        if (!meta.isEmpty()) { TextView m = Ui.tv(a, meta, 13, Th.ink3, false); m.setPadding(0, Ui.dp(4), 0, Ui.dp(10)); b.addView(m); }

        TextView sm = Ui.tv(a, it.summary, 16, Th.ink2, false);
        sm.setLineSpacing(0, 1.2f);
        sm.setTextIsSelectable(true);
        b.addView(sm);

        if (!it.sources.isEmpty()) {
            TextView h = Ui.tv(a, "Kaynaklar", 13, Th.ink3, true); h.setPadding(0, Ui.dp(16), 0, Ui.dp(4)); b.addView(h);
            for (final NewsApi.Src src : it.sources) {
                TextView l = Ui.tv(a, src.name.isEmpty() ? String.valueOf(src.url) : src.name, 15, Th.accentInk, false);
                l.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(10)); l.setSingleLine(true); l.setEllipsize(TextUtils.TruncateAt.END);
                l.setMinHeight(Ui.dp(44)); l.setGravity(Gravity.CENTER_VERTICAL);
                l.setBackground(Th.rippleBorderless(Th.alpha(Th.accent, 42), new android.graphics.drawable.ColorDrawable(Color.WHITE)));
                l.setOnClickListener(v -> open(src.url));
                b.addView(l);
            }
        }

        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(HORIZONTAL);
        LayoutParams al = new LayoutParams(-1, -2); al.topMargin = Ui.dp(16);
        boolean hasUrl = it.url != null && !it.url.isEmpty();
        if (hasUrl) {
            TextView open = Ui.button(a, "Aç", true);
            open.setOnClickListener(v -> open(it.url));
            actions.addView(open, new LayoutParams(0, -2, 1));
            actions.addView(new View(a), new LayoutParams(Ui.dp(8), 1));
        }
        TextView share = Ui.button(a, "Paylaş", !hasUrl);
        share.setOnClickListener(v -> shareItem(it));
        actions.addView(share, new LayoutParams(hasUrl ? 0 : -1, -2, hasUrl ? 1 : 0));
        b.addView(actions, al);

        s.addView(b); root.addView(s, new LayoutParams(-1, 0, 1));
        d.setContentView(root);
        d.show();
        w.setLayout(-1, -1);
        Th.bars(w, Th.bg);
    }

    private void shareItem(NewsApi.Item it) {
        String text = (it.url != null && !it.url.isEmpty())
            ? (it.title.isEmpty() ? it.url : it.title + "\n" + it.url)
            : (it.title + (it.summary.isEmpty() ? "" : "\n\n" + it.summary));
        Intent si = new Intent(Intent.ACTION_SEND);
        si.setType("text/plain");
        si.putExtra(Intent.EXTRA_SUBJECT, it.title);
        si.putExtra(Intent.EXTRA_TEXT, text);
        try { a.startActivity(Intent.createChooser(si, "Haberi paylaş")); } catch (Exception ignored) {}
    }

    private void open(String u) {
        if (u == null) return;
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception ignored) {}
    }
}
