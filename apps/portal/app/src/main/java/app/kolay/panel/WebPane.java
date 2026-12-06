package app.kolay.panel;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** WebView sekmesi (Ev, Beyin veya Panel alt sekmeleri için; isteğe bağlı kendi başlığıyla). */
@SuppressLint("SetJavaScriptEnabled")
final class WebPane extends LinearLayout {
    interface OnDeskSync { void onChanged(boolean isDesk); }
    final MainActivity a;
    final Dl dl;
    final boolean portal;
    private final boolean hideHeader;
    private final String title;
    private final String path;
    private final String urlKey;
    private final FrameLayout body;
    private final ProgressBar prog;
    WebView web;
    private final LinearLayout err;
    private final TextView errMsg;
    private OnDeskSync onDeskSync;
    private String loadedBase = "";
    private String lastUrl = "";
    private boolean started;
    private TextView portalTitle, chipPortal, chipDesk;
    private LinearLayout chips;
    private boolean desk;

    WebPane(MainActivity a, Dl dl, boolean portal, String title, String path) {
        this(a, dl, portal, title, path, Store.PANEL_URLS, false);
    }

    WebPane(MainActivity a, Dl dl, boolean portal, String title, String path, String urlKey) {
        this(a, dl, portal, title, path, urlKey, false);
    }

    WebPane(MainActivity a, Dl dl, boolean portal, String title, String path, String urlKey, boolean hideHeader) {
        super(a);
        this.a = a;
        this.dl = dl;
        this.portal = portal;
        this.hideHeader = hideHeader;
        this.title = title;
        this.path = path;
        this.urlKey = urlKey;
        setOrientation(VERTICAL);
        setBackgroundColor(Th.bg);

        ImageView rl = null;
        if (!hideHeader) {
            rl = Ui.icon(a, R.drawable.ic_refresh, Th.ink2, 44);
            rl.setContentDescription("Yenile");
            ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
            gear.setContentDescription("Ayarlar");
            gear.setOnClickListener(v -> a.openSettings());

            LinearLayout bar = Ui.header(a, portal ? "Portal" : title, rl, gear);
            if (portal) {
                portalTitle = (TextView) bar.getChildAt(0);
                chips = new LinearLayout(a);
                chips.setOrientation(HORIZONTAL);
                chips.setGravity(Gravity.CENTER_VERTICAL);
                chipPortal = Ui.chip(a, "Portal", true);
                chipDesk = Ui.chip(a, "Desk", false);
                chips.addView(chipPortal);
                chips.addView(new View(a), new LayoutParams(Ui.dp(8), 1));
                chips.addView(chipDesk);
                bar.addView(chips, 1, new LayoutParams(0, -2, 1));
                chipPortal.setOnClickListener(v -> go(false));
                chipDesk.setOnClickListener(v -> go(true));
                refreshChips();
            }
            addView(bar);
        }

        body = new FrameLayout(a);
        web = createWeb();
        if (rl != null) rl.setOnClickListener(v -> reloadCurrent());
        body.addView(web, new FrameLayout.LayoutParams(-1, -1));

        prog = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{
            new ColorDrawable(Color.TRANSPARENT),
            new ClipDrawable(new ColorDrawable(Th.accent), Gravity.START, ClipDrawable.HORIZONTAL)
        });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        prog.setProgressDrawable(ld);
        prog.setVisibility(GONE);
        body.addView(prog, new FrameLayout.LayoutParams(-1, Math.max(1, Ui.dp(2)), Gravity.TOP));

        err = new LinearLayout(a);
        err.setOrientation(VERTICAL);
        err.setGravity(Gravity.CENTER);
        err.setBackgroundColor(Th.bg);
        err.setPadding(Ui.dp(32), Ui.dp(32), Ui.dp(32), Ui.dp(32));
        err.setClickable(true);
        err.setVisibility(GONE);
        errMsg = Ui.tv(a, "", 16, Th.ink, false);
        errMsg.setGravity(Gravity.CENTER);
        err.addView(errMsg);
        TextView rt = Ui.button(a, "Yeniden dene", true);
        LayoutParams bl = new LayoutParams(-1, -2);
        bl.topMargin = Ui.dp(24);
        rt.setOnClickListener(v -> { err.setVisibility(GONE); start(); });
        err.addView(rt, bl);
        body.addView(err, new FrameLayout.LayoutParams(-1, -1));
        addView(body, new LayoutParams(-1, 0, 1));
    }

    private WebView createWeb() {
        WebView w = new WebView(a);
        w.setBackgroundColor(Th.bg);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        w.setWebViewClient(new Client());
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int p) {
                if (view != web) return;
                prog.setProgress(p);
                prog.setVisibility(p >= 100 ? GONE : VISIBLE);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                a.pickFiles(cb, params);
                return true;
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { a.showCustom(w, v, cb); }
            @Override public void onHideCustomView() { a.hideCustom(); }
        });
        w.addJavascriptInterface(dl.new DlBridge(), "PortalDl");
        w.setDownloadListener((url, ua, cd, mime, len) -> dl.download(w, url, ua, cd, mime));
        return w;
    }

    void setOnDeskSync(OnDeskSync cb) { onDeskSync = cb; }
    boolean isStarted() { return started; }
    boolean isDesk() { return desk; }
    void resetStarted() { started = false; }
    void reloadCurrent() { err.setVisibility(GONE); if (!started) start(); else web.reload(); }
    void openPortal(boolean toDesk) { go(toDesk); }

    void refreshChips() {
        if (!portal || hideHeader || portalTitle == null || chips == null) return;
        boolean hasDesk = !Net.norm(Store.get(a, Store.DESK_URL)).isEmpty();
        portalTitle.setVisibility(hasDesk ? GONE : VISIBLE);
        chips.setVisibility(hasDesk ? VISIBLE : GONE);
        if (!hasDesk && desk) updateChipStyle(false);
    }

    private void updateChipStyle(boolean toDesk) {
        desk = toDesk;
        if (onDeskSync != null) onDeskSync.onChanged(desk);
        if (chipPortal == null || chipDesk == null) return;
        Ui.styleChip(chipPortal, !desk);
        Ui.styleChip(chipDesk, desk);
    }

    private void syncChipForUrl(String url) {
        if (!portal || url == null || url.isEmpty()) return;
        String deskUrl = Net.norm(Store.get(a, Store.DESK_URL));
        String portalUrl = Net.norm(Store.get(a, Store.PORTAL_URL));
        if (deskUrl.isEmpty()) {
            if (desk) updateChipStyle(false);
            return;
        }
        String host = Tm.hostOf(url);
        String deskHost = Tm.hostOf(deskUrl);
        String portalHost = Tm.hostOf(portalUrl);
        if (!host.isEmpty() && host.equals(deskHost) && !host.equals(portalHost)) {
            if (!desk) updateChipStyle(true);
        } else if (!host.isEmpty() && host.equals(portalHost) && !host.equals(deskHost)) {
            if (desk) updateChipStyle(false);
        } else if (deskUrl.length() >= portalUrl.length()) {
            if (url.startsWith(deskUrl)) { if (!desk) updateChipStyle(true); }
            else if (url.startsWith(portalUrl)) { if (desk) updateChipStyle(false); }
        } else {
            if (url.startsWith(portalUrl)) { if (desk) updateChipStyle(false); }
            else if (url.startsWith(deskUrl)) { if (!desk) updateChipStyle(true); }
        }
    }

    /** Sekme ilk gösterildiğinde. */
    void onShown() {
        refreshChips();
        if (!started) start();
    }

    private void loadUrl(String u) {
        lastUrl = u;
        web.loadUrl(u);
    }

    private void go(boolean toDesk) {
        refreshChips();
        String deskUrl = Net.norm(Store.get(a, Store.DESK_URL));
        if (toDesk && deskUrl.isEmpty()) toDesk = false;
        updateChipStyle(toDesk);
        err.setVisibility(GONE);
        String u = desk ? deskUrl : Net.norm(Store.get(a, Store.PORTAL_URL));
        if (u.isEmpty()) {
            started = false;
            showError(emptyUrlMessage());
            return;
        }
        started = true;
        loadUrl(u + "/");
    }

    private String emptyUrlMessage() {
        if (Store.BEYIN_URLS.equals(urlKey)) {
            return "Notlar / Beyin adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden Notlar / Beyin adresini ekleyin.";
        }
        if ("Ev".equals(title)) {
            return "Ev kontrolü için sunucu adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden Sunucu paneli adresini ekleyin.";
        }
        if (portal) {
            return "Portal adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden Portal adresini girin.";
        }
        return "Sunucu paneli adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden Sunucu paneli adresini ekleyin.";
    }

    private String unreachableMessage(List<String> urls) {
        if (Store.BEYIN_URLS.equals(urlKey)) {
            return "Notlar / Beyin sunucusuna şu an ulaşılamıyor\n\nAğ gelince veya yenileyince otomatik yeniden denenir.\n\n" + String.join("\n", urls);
        }
        return "Sunucuya şu an ulaşılamıyor\n\nUzak erişim için Panel → Portal sekmesini kullanabilirsiniz; ağ gelince otomatik yeniden denenir.\n\n" + String.join("\n", urls);
    }

    void start() {
        started = true;
        err.setVisibility(GONE);
        if (portal) {
            go(desk);
            return;
        }
        new Thread(() -> {
            List<String> urls = Store.urls(a, urlKey);
            if (urls.isEmpty()) {
                if (Store.PANEL_URLS.equals(urlKey)) Store.setActive(a, "panel", "");
                else if (Store.BEYIN_URLS.equals(urlKey)) Store.setActive(a, "beyin", "");
                showError(emptyUrlMessage());
                started = false;
                return;
            }
            String b = Net.pick(urls, "/", 1500);
            if (Store.PANEL_URLS.equals(urlKey)) Store.setActive(a, "panel", b);
            else if (Store.BEYIN_URLS.equals(urlKey)) Store.setActive(a, "beyin", b);
            if (b == null) {
                showError(unreachableMessage(urls));
                started = false;
                return;
            }
            a.runOnUiThread(() -> {
                loadedBase = b;
                loadUrl(b + path);
            });
        }).start();
    }

    /** Ağ değişince en iyi taban değiştiyse yeniden yükler. */
    void rebase(String b) {
        if (portal || b == null) return;
        if (!started) {
            if (err.getVisibility() == VISIBLE) a.runOnUiThread(() -> { err.setVisibility(GONE); start(); });
            return;
        }
        if (b.equals(loadedBase)) return;
        a.runOnUiThread(() -> {
            loadedBase = b;
            loadUrl(b + path);
        });
    }

    boolean back() {
        if (web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    void onPausePane() { web.onPause(); }
    void onResumePane() { web.onResume(); }
    void onDestroyPane() {
        try {
            web.stopLoading();
            web.setWebChromeClient(null);
            if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
        } catch (Exception ignored) {}
    }

    private void showError(String m) {
        a.runOnUiThread(() -> { prog.setVisibility(GONE); errMsg.setText(m); err.setVisibility(VISIBLE); });
    }

    private List<String> allConfiguredUrls() {
        List<String> out = new ArrayList<>();
        for (String k : new String[]{Store.PANEL_URLS, Store.BEYIN_URLS, Store.PORTAL_URL, Store.DESK_URL}) {
            out.addAll(Store.urls(a, k));
        }
        return out;
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String sc = u.getScheme(), h = u.getHost();
            if (h == null || (!"http".equals(sc) && !"https".equals(sc))) return false;
            List<String> allUrls = allConfiguredUrls();
            if (Tm.isInternalHost(h, allUrls) || Tm.isAuthUrl(h, u.getPath(), allUrls)) return false;
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { return false; }
            return true;
        }
        @Override public void onPageStarted(WebView v, String url, Bitmap favicon) {
            syncChipForUrl(url);
            prog.setProgress(5);
            prog.setVisibility(VISIBLE);
        }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
            syncChipForUrl(url);
        }
        @Override public void onPageFinished(WebView v, String url) {
            if (url != null && !url.isEmpty()) lastUrl = url;
            syncChipForUrl(url);
            prog.setVisibility(GONE);
            v.evaluateJavascript("document.documentElement.style.setProperty('--sai-t','0px','important')", null);
            v.evaluateJavascript(Dl.BLOB_SHIM, null);
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) {
                prog.setVisibility(GONE);
                started = false;
                showError("Bağlantı kurulamadı\n" + e.getDescription());
            }
        }
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            if (Build.VERSION.SDK_INT < 26) return false;
            if (v != web) return true;
            if (a.customOwner == v) a.hideCustom();
            String u = web.getUrl();
            if (u == null || u.isEmpty()) u = lastUrl;
            body.removeView(web);
            try { web.setWebChromeClient(null); web.destroy(); } catch (Exception ignored) {}
            web = createWeb();
            body.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
            prog.setVisibility(GONE);
            if (u != null && !u.isEmpty()) loadUrl(u);
            else {
                started = false;
                if (getVisibility() == VISIBLE) start();
            }
            return true;
        }
    }
}
