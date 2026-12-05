package app.kolay.panel;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/** Sunucu veya uzak Portal WebView sekmesi (üstte ince çubuk: başlık veya kısayollar + yenile + ayarlar). */
@SuppressLint("SetJavaScriptEnabled")
final class WebPane extends LinearLayout {
    final MainActivity a;
    final boolean portal;
    private final String path;
    private final String urlKey;
    final WebView web;
    private final LinearLayout err;
    private final TextView errMsg;
    private String loadedBase = "";
    private boolean started;
    private TextView chipPortal, chipDesk;
    private boolean desk;

    WebPane(MainActivity a, Dl dl, boolean portal, String title, String path) {
        this(a, dl, portal, title, path, Store.PANEL_URLS);
    }

    WebPane(MainActivity a, Dl dl, boolean portal, String title, String path, String urlKey) {
        super(a);
        this.a = a;
        this.portal = portal;
        this.path = path;
        this.urlKey = urlKey;
        setOrientation(VERTICAL);
        setBackgroundColor(Th.bg);

        ImageView rl = Ui.icon(a, R.drawable.ic_refresh, Th.ink2, 44);
        ImageView gear = Ui.icon(a, R.drawable.ic_gear, Th.ink2, 44);
        gear.setOnClickListener(v -> a.openSettings());
        LinearLayout bar;
        if (portal) {
            bar = Ui.header(a, "", rl, gear);
            LinearLayout first = bar;
            first.removeViewAt(0);
            LinearLayout chips = new LinearLayout(a);
            chips.setOrientation(HORIZONTAL);
            chipPortal = Ui.chip(a, "Portal", true);
            chipDesk = Ui.chip(a, "Desk", false);
            chips.addView(chipPortal);
            View g = new View(a);
            chips.addView(g, new LayoutParams(Ui.dp(8), 1));
            chips.addView(chipDesk);
            first.addView(chips, 0, new LayoutParams(0, -2, 1));
            chipPortal.setOnClickListener(v -> go(false));
            chipDesk.setOnClickListener(v -> go(true));
            refreshChips();
        } else {
            bar = Ui.header(a, title, rl, gear);
        }
        addView(bar);

        FrameLayout body = new FrameLayout(a);
        web = new WebView(a);
        web.setBackgroundColor(Th.bg);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { a.showCustom(web, v, cb); }
            @Override public void onHideCustomView() { a.hideCustom(); }
        });
        rl.setOnClickListener(v -> { if (!started) start(); else web.reload(); });
        web.addJavascriptInterface(dl.new DlBridge(), "PortalDl");
        web.setDownloadListener((url, ua, cd, mime, len) -> dl.download(web, url, ua, cd, mime));
        body.addView(web, new FrameLayout.LayoutParams(-1, -1));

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

    void refreshChips() {
        if (!portal) return;
        boolean hasDesk = !Net.norm(Store.get(a, Store.DESK_URL)).isEmpty();
        chipDesk.setVisibility(hasDesk ? VISIBLE : GONE);
        if (!hasDesk && desk) desk = false;
    }

    /** Sekme ilk gösterildiğinde. */
    void onShown() {
        refreshChips();
        if (!started) start();
    }

    private void go(boolean toDesk) {
        refreshChips();
        String deskUrl = Net.norm(Store.get(a, Store.DESK_URL));
        if (toDesk && deskUrl.isEmpty()) toDesk = false;
        desk = toDesk;
        chipPortal.setBackground(Th.box(!desk ? Th.accent : Th.surface2, 20, !desk ? 0 : Th.line));
        chipPortal.setTextColor(!desk ? Th.onAccent : Th.ink2);
        chipDesk.setBackground(Th.box(desk ? Th.accent : Th.surface2, 20, desk ? 0 : Th.line));
        chipDesk.setTextColor(desk ? Th.onAccent : Th.ink2);
        err.setVisibility(GONE);
        String u = desk ? deskUrl : Net.norm(Store.get(a, Store.PORTAL_URL));
        if (u.isEmpty()) {
            started = false;
            showError("Portal adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden Portal adresini girin.");
            return;
        }
        started = true;
        web.loadUrl(u + "/");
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
                showError("Sunucu adresi henüz ayarlanmadı\n\nSağ üstteki Ayarlar simgesinden sunucu adresini ekleyin.");
                started = false;
                return;
            }
            String b = Net.pick(urls, "/", 1500);
            if (Store.PANEL_URLS.equals(urlKey)) Store.setActive(a, "panel", b);
            if (b == null) {
                showError("Sunucuya şu an ulaşılamıyor\n\nUzak erişim için Portal sekmesini kullanabilirsiniz; ağ gelince otomatik yeniden denenir.\n\n" + String.join("\n", urls));
                started = false;
                return;
            }
            a.runOnUiThread(() -> {
                loadedBase = b;
                web.loadUrl(b + path);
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
            web.loadUrl(b + path);
        });
    }

    boolean back() {
        if (web.canGoBack()) { web.goBack(); return true; }
        return false;
    }

    private void showError(String m) {
        a.runOnUiThread(() -> { errMsg.setText(m); err.setVisibility(VISIBLE); });
    }

    private boolean internal(String h) {
        if (h == null) return false;
        String host = h.toLowerCase(Locale.US);
        boolean allowTs = false;
        for (String k : new String[]{Store.PANEL_URLS, Store.BEYIN_URLS, Store.PORTAL_URL, Store.DESK_URL}) {
            for (String u : Store.urls(a, k)) {
                try {
                    String ch = Uri.parse(u).getHost();
                    if (ch == null) continue;
                    String cfgHost = ch.toLowerCase(Locale.US);
                    if (cfgHost.endsWith(".ts.net")) allowTs = true;
                    if (host.equals(cfgHost)) return true;
                    if (!Tm.isIpOrLocal(cfgHost) && cfgHost.indexOf('.') >= 0 && host.endsWith("." + cfgHost)) return true;
                } catch (Exception ignored) {}
            }
        }
        return allowTs && host.endsWith(".ts.net");
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String sc = u.getScheme(), h = u.getHost();
            if (h == null || (!"http".equals(sc) && !"https".equals(sc))) return false;
            if (portal || internal(h)) return false;
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { return false; }
            return true;
        }
        @Override public void onPageFinished(WebView v, String url) {
            v.evaluateJavascript("document.documentElement.style.setProperty('--sai-t','0px','important')", null);
            v.evaluateJavascript(Dl.BLOB_SHIM, null);
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) { started = false; showError("Bağlantı kurulamadı\n" + e.getDescription()); }
        }
    }
}
