package app.kolay.panel;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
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
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Tam ekran WebWrapper kabuğu: tüm sekmeler Panel web arayüzünde (:80); ntfy eşitlemesi ve ev dışı yedek Portal korunur. */
public class MainActivity extends Activity {
    static final int REQ_FILE = 41;

    FrameLayout root;
    WebView web;
    ProgressBar prog;
    LinearLayout err;
    TextView errMsg, errPortalBtn;
    ImageView remoteFab;
    SettingsView settings;
    KolayView kolay;

    static volatile boolean foreground;
    volatile boolean lanDown;
    volatile boolean remoteMode;
    private String activePanel = "";
    private String pendingPath = "/istatistik";
    private String lastUrl = "";
    private final AtomicBoolean picking = new AtomicBoolean();
    /** Süren bir yoklama sırasında gelen "sayfayı yükle" isteği (bildirim dokunuşu, yeniden dene). */
    private boolean loadRequested;
    private final Runnable retryLan = () -> connect(pendingPath, false);
    private long lastAutoRepick;
    private boolean clearHistoryOnLoad;

    Dl dl;
    View customView; WebChromeClient.CustomViewCallback customCb;
    ValueCallback<Uri[]> fileCb;
    ConnectivityManager.NetworkCallback netCb; boolean visible;
    private Network lastNetwork;

    @Override protected void onCreate(Bundle b) {
        Th.load(this);
        applyStyle();
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new ColorDrawable(Th.bg));
        LegacyUpd.cleanup(this);
        Th.bars(getWindow(), Th.bg);
        themeCookies();
        if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        dl = new Dl(this);
        IntentFilter df = new IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        // DownloadManager başka bir UID ile yayın yapar. Dl yalnız kendi indirme kimliklerini kabul eder.
        String sender = "android.permission.SEND_DOWNLOAD_COMPLETED_INTENTS";
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(dl.dlDone, df, sender, null, Context.RECEIVER_EXPORTED);
        } else {
            // API 24–32'de dışa açma bayrakları yok. Gönderici izni ve indirme kimliği doğrulanır.
            //noinspection UnspecifiedRegisterReceiverFlag
            registerReceiver(dl.dlDone, df, sender, null);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(Th.bg);
        root.setFitsSystemWindows(true);

        web = createWeb();
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        buildChrome();

        setContentView(root);

        NtfySync.channels(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 11);

        String p = getIntent().getStringExtra("path");
        if (p == null && b != null) p = b.getString("path");
        pendingPath = normalizePath(p);
        activePanel = Store.active(this, "panel");

        boolean unconfigured = isUnconfigured();
        if (SettingsView.hasPendingDraft()) {
            settings.restoreDraft(SettingsView.takePendingDraft());
        } else if (unconfigured) {
            kolay.open(null);
        } else if (b != null && b.getBoolean("remoteMode", false) && hasRemote()) {
            openRemoteUrl(b.getBoolean("remoteDesk", false));
        } else {
            connect(pendingPath, true);
        }
        watchNetwork();
        handleSetupIntent(getIntent());
        SelfUpdate.checkOnLaunch(this);
    }

    /** kolayportal://kur#kod derin bağlantısı ya da "Paylaş" ile gelen metin → kurulum kodu kutusu (onaysız kaydetmez). */
    private boolean handleSetupIntent(Intent i) {
        if (i == null) return false;
        String code = null;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null && "kolayportal".equals(i.getData().getScheme())) {
            code = i.getDataString();
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (t != null) code = t.toString();
        }
        if (code == null) return false;
        setIntent(new Intent(this, MainActivity.class));
        final String c = code;
        root.post(() -> KurUi.show(this, c));
        return true;
    }

    /** WebView dışındaki parçalar etkin temanın renkleriyle kurulur; tema web'den değişince yeniden kurulur. */
    private void buildChrome() {
        boolean settingsOpen = settings != null && settings.getVisibility() == View.VISIBLE;
        boolean kolayOpen = kolay != null && kolay.getVisibility() == View.VISIBLE;
        // açık bir ekran yazılan metni kaybetmesin: yalnız kapalı olanlar yeniden kurulur
        if (settingsOpen || kolayOpen || customView != null) return;
        int errShown = err != null ? err.getVisibility() : View.GONE, fabShown = remoteFab != null ? remoteFab.getVisibility() : View.GONE;
        CharSequence errText = errMsg != null ? errMsg.getText() : "";
        for (View v : new View[]{prog, err, remoteFab, settings, kolay}) if (v != null) root.removeView(v);

        prog = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{
            new ColorDrawable(Color.TRANSPARENT),
            new ClipDrawable(new ColorDrawable(Th.accent), Gravity.START, ClipDrawable.HORIZONTAL)
        });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        prog.setProgressDrawable(ld);
        prog.setVisibility(View.GONE);
        root.addView(prog, new FrameLayout.LayoutParams(-1, Math.max(1, Ui.dp(2)), Gravity.TOP));

        err = buildErrorView();
        root.addView(err, new FrameLayout.LayoutParams(-1, -1));

        remoteFab = new ImageView(this);
        remoteFab.setImageResource(R.drawable.ic_gear);
        remoteFab.setColorFilter(Th.ink);
        int fp = Ui.dp(10);
        remoteFab.setPadding(fp, fp, fp, fp);
        remoteFab.setContentDescription(Language.text("Settings", "Ayarlar"));
        remoteFab.setBackground(Th.ripple(Th.alpha(Th.accent, 48), Th.box(Th.alpha(Th.surface, 230), 22, Th.line)));
        remoteFab.setElevation(Ui.dp(4));
        remoteFab.setOnClickListener(v -> openSettings());
        remoteFab.setVisibility(View.GONE);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(Ui.dp(48), Ui.dp(48), Gravity.BOTTOM | Gravity.END);
        rlp.rightMargin = Ui.dp(14);
        rlp.bottomMargin = Ui.dp(16);
        root.addView(remoteFab, rlp);

        settings = new SettingsView(this);
        settings.setVisibility(View.GONE);
        settings.setElevation(Ui.dp(6));   // yüzen dişlinin (4dp) üstünde
        root.addView(settings, new FrameLayout.LayoutParams(-1, -1));

        kolay = new KolayView(this);
        kolay.setVisibility(View.GONE);
        kolay.setElevation(Ui.dp(8));
        root.addView(kolay, new FrameLayout.LayoutParams(-1, -1));
        errMsg.setText(errText);
        err.setVisibility(errShown);
        remoteFab.setVisibility(fabShown);
    }

    private LinearLayout buildErrorView() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Th.bg);
        box.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        box.setClickable(true);
        box.setVisibility(View.GONE);

        errMsg = Ui.tv(this, "", 16, Th.ink, false);
        errMsg.setGravity(Gravity.CENTER);
        box.addView(errMsg);

        TextView retry = Ui.button(this, Language.text("Retry", "Yeniden dene"), true);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Ui.dp(24);
        retry.setOnClickListener(v -> connect(pendingPath, true));
        box.addView(retry, rl);

        errPortalBtn = Ui.button(this, Language.text("Open Family Portal", "Aile Portalı'nı aç"), false);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = Ui.dp(10);
        errPortalBtn.setOnClickListener(v -> openRemoteUrl(false));
        box.addView(errPortalBtn, pl);

        TextView cfg = Ui.button(this, Language.text("Settings", "Ayarlar"), false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(10);
        cfg.setOnClickListener(v -> openSettings());
        box.addView(cfg, cl);
        return box;
    }

    private WebView createWeb() {
        WebView w = new WebView(this);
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
                prog.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                pickFiles(cb, params);
                return true;
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { showCustom(v, cb); }
            @Override public void onHideCustomView() { hideCustom(); }
        });
        w.addJavascriptInterface(dl.new DlBridge(), "PortalDl");
        w.setDownloadListener((url, ua, cd, mime, len) -> dl.download(w, url, ua, cd, mime));
        return w;
    }

    private String defaultPath() {
        return Kolay.defaultPath(Store.guest(this));
    }

    private String normalizePath(String p) {
        return Kolay.normalizePath(p, Store.guest(this));
    }

    private boolean isUnconfigured() {
        return Store.urls(this, Store.PANEL_URLS).isEmpty()
            && Store.get(this, Store.PORTAL_URL).trim().isEmpty()
            && Store.get(this, Store.DESK_URL).trim().isEmpty()
            && Store.urls(this, Store.NTFY_URLS).isEmpty();
    }

    boolean hasRemote() {
        return !Net.norm(Store.get(this, Store.PORTAL_URL)).isEmpty()
            || !Net.norm(Store.get(this, Store.DESK_URL)).isEmpty();
    }

    @Override protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        o.putString("path", pendingPath);
        o.putBoolean("remoteMode", remoteMode);
        o.putBoolean("remoteDesk", isDeskUrl(lastUrl));
        if (settings != null && settings.getVisibility() == View.VISIBLE) settings.stashDraft();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (customView != null) hideCustom();
        if (handleSetupIntent(i)) return;
        if (settings != null && settings.getVisibility() == View.VISIBLE) closeSettings();
        if (i != null && i.hasExtra("path")) {
            String target = normalizePath(i.getStringExtra("path"));
            pendingPath = target;
            if (!activePanel.isEmpty() && !lanDown) openPanelPath(target);
            else connect(target, true);
        }
    }

    private void applyStyle() {
        if (Th.light) setTheme(R.style.AppThemeLight);
        else if (Tm.TAKIM.equals(Th.name)) setTheme(R.style.AppTheme);
        else setTheme(R.style.AppThemeDark);
    }

    /** Sayfa temayı değiştirdi (ya da sunucudaki kaydı uyguladı): sayfayı yeniden yüklemeden yerel parçaları boya. */
    void themeFromWeb(String id) {
        // uygulamada yeni seçilen tema henüz iletilmediyse sunucunun eski değeri onu ezmesin
        if (Store.themePending(this) != null || !isTrustedCurrentPage()) return;
        if (!Tm.norm(id).equals(id) || id.equals(Th.name)) return;
        Store.setTheme(this, id);
        Th.load(this);
        applyStyle();
        themeCookies();
        getWindow().setBackgroundDrawable(new ColorDrawable(Th.bg));
        if (customView == null) Th.bars(getWindow(), Th.bg);
        root.setBackgroundColor(Th.bg);
        web.setBackgroundColor(Th.bg);
        buildChrome();
    }

    /** Uygulama ayarlarında seçilen temayı sayfaya iletir; sayfa sunucudaki kişi kaydına yazar. */
    private void pushTheme(WebView v) {
        final String t = Store.themePending(this);
        if (t == null || !isTrustedCurrentPage()) return;
        v.evaluateJavascript("(function(){var T=window.Tema;if(!T||!T.esitle||T.liste.indexOf('" + Tm.norm(t)
            + "')<0)return false;T.ayarla('" + Tm.norm(t) + "');return true})()", r -> {
                if ("true".equals(r) && t.equals(Store.themePending(this))) Store.setThemePending(this, null);
            });
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean sysDark = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (Tm.SISTEM.equals(Th.name) && Th.light == sysDark) {
            if (settings != null && settings.getVisibility() == View.VISIBLE) settings.stashDraft();
            recreate();
            return;
        }
        if (customView == null) Th.bars(getWindow(), Th.bg);
        else immersive(true);
    }

    private void showError(String msg) {
        runOnUiThread(() -> {
            prog.setVisibility(View.GONE);
            remoteFab.setVisibility(View.GONE);
            errMsg.setText(msg);
            errPortalBtn.setVisibility(hasRemote() ? View.VISIBLE : View.GONE);
            err.setVisibility(View.VISIBLE);
        });
    }

    private void loadWebUrl(String url, boolean remote) {
        err.setVisibility(View.GONE);
        remoteMode = remote;
        // misafir (ev rolü) panelde uygulama ayarları dişlisini görmez: ayarlar (tema, bağlantıyı sıfırla) için yüzen dişli
        remoteFab.setVisibility(remote || Store.guest(this) ? View.VISIBLE : View.GONE);
        lastUrl = url;
        web.loadUrl(url);
    }

    void openPanelPath(String path) {
        pendingPath = normalizePath(path);
        if (!activePanel.isEmpty() && !lanDown) {
            loadWebUrl(activePanel + pendingPath, false);
        } else {
            connect(pendingPath, true);
        }
    }

    void openRequests() {
        String portal = Net.norm(Store.get(this, Store.PORTAL_URL));
        if (!portal.isEmpty() && !Store.guest(this)) loadWebUrl(portal + "/talep/", true);
    }

    void openRemoteUrl(boolean toDesk) {
        String p = Net.norm(Store.get(this, Store.PORTAL_URL));
        String d = Net.norm(Store.get(this, Store.DESK_URL));
        String u = toDesk ? (d.isEmpty() ? p : d) : (p.isEmpty() ? d : p);
        if (u.isEmpty()) {
            showError(Language.text("Family Portal address missing\n\nEnter the Family Portal address in Settings.", "Aile Portalı adresi henüz ayarlanmadı\n\nAyarlar'dan Aile Portalı adresini girin."));
            return;
        }
        loadWebUrl(u + "/", true);
    }

    private boolean isTrustedCurrentPage() {
        if (web == null) return false;
        String cur = web.getUrl();
        if (cur == null || cur.isEmpty()) cur = lastUrl;
        if (cur == null || cur.isEmpty()) return false;
        try {
            String h = Uri.parse(cur).getHost();
            return h != null && Tm.isInternalHost(h, allConfiguredUrls());
        } catch (Exception e) {
            return false;
        }
    }

    void openSettingsFromWeb() {
        if (isTrustedCurrentPage()) openSettings();
    }

    void openRemoteFromWeb(String which) {
        if (!isTrustedCurrentPage()) return;
        openRemoteUrl("desk".equals(which));
    }

    void openSettings() { settings.open(); }

    /** Kolay kurulum ekranı (adres + parola); prefill = QR / adres kodundan gelen adres. */
    void showKolay(String prefill) {
        closeSettings();
        kolay.open(prefill);
    }

    /** "Bağlantıyı sıfırla" sonrası: WebView boşaltılır, kolay kurulum ekranı açılır. */
    void afterReset(String lastAddress) {
        activePanel = "";
        pendingPath = defaultPath();
        lastUrl = "";
        remoteMode = false;
        lanDown = false;
        try { web.stopLoading(); web.clearHistory(); web.loadUrl("about:blank"); } catch (Exception ignored) {}
        clearHistoryOnLoad = true;
        err.setVisibility(View.GONE);
        remoteFab.setVisibility(View.GONE);
        settings.reloadFromStore();
        settings.refreshActive();
        showKolay(lastAddress);
    }

    void closeSettings() {
        hideIme();
        settings.setVisibility(View.GONE);
    }

    private void hideIme() {
        try {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            View focus = getCurrentFocus();
            if (imm != null) imm.hideSoftInputFromWindow((focus != null ? focus : root).getWindowToken(), 0);
        } catch (Exception ignored) {}
    }

    /** Seçili temayı WebView'da açılan tüm yapılandırılmış adreslere `tema` çerezi olarak yazar. */
    void themeCookies() {
        try {
            CookieManager cm = CookieManager.getInstance();
            List<String> all = allConfiguredUrls();
            for (String u : all) {
                String shared = Tm.sharedDomain(u, all);
                cm.setCookie(u, Tm.cookie(Th.name, Uri.parse(u).getHost(), shared));
            }
            cm.flush();
        } catch (Exception ignored) {}
    }

    void afterSave() {
        if (kolay != null) kolay.setVisibility(View.GONE);
        themeCookies();
        NtfyJob.schedule(this, !visible);
        if (visible) NtfySync.start(this);
        closeSettings();
        activePanel = "";
        if (TextUtils.isEmpty(lastUrl) || Store.guest(this)) pendingPath = defaultPath();
        connect(pendingPath, true);
    }

    void toast(String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    void reselect() { connect(pendingPath, false); }

    void connect(final String path, final boolean loadTarget) {
        pendingPath = normalizePath(path);
        if (!picking.compareAndSet(false, true)) { loadRequested |= loadTarget; return; }
        final String prev = activePanel;
        new Thread(() -> {
            boolean posted = false;
            ExecutorService ex = Executors.newFixedThreadPool(2);
            try {
                final List<String> panelUrls = Store.urls(this, Store.PANEL_URLS);
                final List<String> ntfyUrls = Store.urls(this, Store.NTFY_URLS);
                final AtomicReferenceArray<String> res = new AtomicReferenceArray<>(2);
                final CountDownLatch latch = new CountDownLatch(2);
                ex.execute(() -> { try { res.set(0, Net.pick(panelUrls, "/api/health", 1500)); } finally { latch.countDown(); } });
                ex.execute(() -> { try { res.set(1, Net.pick(ntfyUrls, "/v1/health", 1500)); } finally { latch.countDown(); } });
                try { latch.await(2500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }

                final String p = res.get(0), nt = res.get(1);
                Store.setActive(this, "panel", p);
                Store.setActive(this, "ntfy", nt);
                final boolean wasDown = lanDown;
                final boolean down = !panelUrls.isEmpty() && p == null;
                lanDown = down;
                activePanel = p != null ? p : "";

                posted = true;
                runOnUiThread(() -> {
                    picking.set(false);
                    if (isDestroyed()) return;
                    final boolean load = loadTarget || loadRequested;
                    loadRequested = false;
                    settings.refreshActive();
                    boolean errShowing = err.getVisibility() == View.VISIBLE;
                    if (p != null) {
                        // ağ değişti (Wi-Fi <-> mobil/Tailscale): açık sayfa eski adreste kalmasın, aynı yolu yeni adreste aç
                        boolean moved = !prev.isEmpty() && !p.equals(prev) && !remoteMode && lastUrl.startsWith(prev);
                        if (load || errShowing || TextUtils.isEmpty(lastUrl)) {
                            loadWebUrl(p + pendingPath, false);
                        } else if (moved) {
                            String rest = lastUrl.substring(prev.length());
                            loadWebUrl(p + (rest.startsWith("/") ? rest : pendingPath), false);
                        } else if (wasDown && remoteMode) {
                            Toast.makeText(this, Language.text("Connected to home network. Switch to Panel in Settings.", "Ev ağına bağlanıldı (Ayarlar'dan Panel'e geçebilirsiniz)"), Toast.LENGTH_SHORT).show();
                        }
                    } else if (hasRemote()) {
                        if (load || errShowing || !remoteMode) {
                            openRemoteUrl(false);
                        }
                    } else if (load || errShowing || TextUtils.isEmpty(lastUrl)) {
                        String msg = panelUrls.isEmpty()
                            ? Language.text("Panel address missing\n\nEnter a Panel or Family Portal address in Settings.", "Sunucu paneli adresi henüz ayarlanmadı\n\nAyarlar'dan Panel (veya Aile Portalı) adresini girin.")
                            : Language.text("Server currently unreachable\n\nRetrying when the network returns or you refresh.\n\n", "Sunucuya şu an ulaşılamıyor\n\nAğ gelince veya yenileyince yeniden denenir.\n\n") + String.join("\n", panelUrls);
                        showError(msg);
                    }
                    root.removeCallbacks(retryLan);
                    if (down && visible) root.postDelayed(retryLan, 15000);
                });
            } finally {
                ex.shutdownNow();
                if (!posted) picking.set(false);
            }
        }).start();
    }

    private void watchNetwork() {
        netCb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    connect(pendingPath, false);
                    if (n.equals(lastNetwork)) return;
                    lastNetwork = n;
                    if (visible) NtfySync.start(MainActivity.this);
                    else NtfyJob.schedule(MainActivity.this, true);
                });
            }
            @Override public void onLost(Network n) {
                runOnUiThread(() -> {
                    if (isDestroyed() || !n.equals(lastNetwork)) return;
                    lastNetwork = null;
                    NtfyJob.schedule(MainActivity.this, true);
                });
            }
        };
        try { getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(netCb); } catch (Exception ignored) {}
    }

    private List<String> allConfiguredUrls() {
        List<String> out = new ArrayList<>();
        for (String k : new String[]{Store.PANEL_URLS, Store.PORTAL_URL, Store.DESK_URL}) {
            out.addAll(Store.urls(this, k));
        }
        return out;
    }

    private boolean isDeskUrl(String u) {
        if (u == null || u.isEmpty()) return false;
        String d = Net.norm(Store.get(this, Store.DESK_URL));
        if (d.isEmpty()) return false;
        String uh = Tm.hostOf(u), dh = Tm.hostOf(d);
        return (!uh.isEmpty() && uh.equals(dh)) || u.startsWith(d);
    }

    // ---- dosya seçici (<input type="file">) ----
    void pickFiles(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams params) {
        if (fileCb != null) {
            try { fileCb.onReceiveValue(null); } catch (Exception ignored) {}
            fileCb = null;
        }
        fileCb = cb;
        Intent i;
        try {
            i = params != null ? params.createIntent()
                : new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            if (params != null && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
        } catch (Exception e) {
            i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        }
        try {
            startActivityForResult(Intent.createChooser(i, Language.text("Choose file", "Dosya seç")), REQ_FILE);
        } catch (Exception e) {
            if (fileCb != null) {
                try { fileCb.onReceiveValue(null); } catch (Exception ignored) {}
                fileCb = null;
            }
            toast(Language.text("Cannot open file picker", "Dosya seçici açılamadı"));
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE) return;
        ValueCallback<Uri[]> cb = fileCb;
        fileCb = null;
        if (cb == null) return;
        Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null && clip.getItemCount() > 0) {
                List<Uri> uris = new ArrayList<>();
                for (int k = 0; k < clip.getItemCount(); k++) {
                    Uri u = clip.getItemAt(k).getUri();
                    if (u != null) uris.add(u);
                }
                if (!uris.isEmpty()) out = uris.toArray(new Uri[0]);
            } else if (data.getData() != null) {
                out = new Uri[]{data.getData()};
            }
        }
        cb.onReceiveValue(out);
    }

    // ---- tam ekran video ----
    void showCustom(View v, WebChromeClient.CustomViewCallback cb) {
        if (customView != null) { cb.onCustomViewHidden(); return; }
        customView = v; customCb = cb;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        v.setBackgroundColor(Color.BLACK);
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        immersive(true);
        web.evaluateJavascript("(function(){var e=document.fullscreenElement||document.webkitFullscreenElement;"
            + "var v=e&&(e.tagName=='VIDEO'?e:e.querySelector('video'));"
            + "if(!v){var a=document.querySelectorAll('video');for(var i=0;i<a.length;i++)if(!a[i].paused){v=a[i];break}}"
            + "return v&&v.videoWidth&&v.videoWidth<v.videoHeight?1:0})()", r -> {
            if (customView != null && !"1".equals(r)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        });
    }
    void hideCustom() {
        if (customView == null) return;
        root.removeView(customView); customView = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        customCb.onCustomViewHidden(); immersive(false);
    }
    @SuppressWarnings("deprecation")
    void immersive(boolean on) {
        getWindow().getDecorView().setSystemUiVisibility(on
            ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            : Th.barFlags());
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        lastNetwork = cm != null ? cm.getActiveNetwork() : null;
        NtfyJob.schedule(this, lastNetwork == null);
        NtfySync.start(this);
        if (lanDown) root.post(retryLan);
    }

    @Override protected void onStop() {
        visible = false;
        root.removeCallbacks(retryLan);
        NtfySync.stop();
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (web != null) web.onResume();
        SelfUpdate.onResume(this);
    }
    @Override protected void onPause() {
        foreground = false;
        if (web != null) web.onPause();
        try { CookieManager.getInstance().flush(); } catch (Exception ignored) {}
        super.onPause();
    }

    @Override protected void onDestroy() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (fileCb != null) { try { fileCb.onReceiveValue(null); } catch (Exception ignored) {} fileCb = null; }
        if (!isChangingConfigurations()) SettingsView.clearDraft();
        try { unregisterReceiver(dl.dlDone); } catch (Exception ignored) {}
        try { getSystemService(ConnectivityManager.class).unregisterNetworkCallback(netCb); } catch (Exception ignored) {}
        if (web != null) {
            try {
                web.stopLoading();
                web.setWebChromeClient(null);
                if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
                web.destroy();
            } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (customView != null) { hideCustom(); return; }
        if (kolay.getVisibility() == View.VISIBLE && !isUnconfigured()) { hideIme(); kolay.setVisibility(View.GONE); return; }
        if (kolay.getVisibility() == View.VISIBLE) { super.onBackPressed(); return; }
        if (settings.getVisibility() == View.VISIBLE) { closeSettings(); return; }
        if (web != null && web.canGoBack()) { err.setVisibility(View.GONE); web.goBack(); return; }
        super.onBackPressed();
    }

    private void openExternal(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (Exception e) { toast(Language.text("No app can open this link", "Bu bağlantıyı açacak uygulama yok")); }
    }

    private void openMediaIntent(String raw) {
        String[] p = Tm.parseMediaIntent(raw);
        if (p == null) { toast(Language.text("This link cannot be opened", "Bu bağlantı açılamıyor")); return; }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.parse(p[0]), p[1]);
        i.addCategory(Intent.CATEGORY_BROWSABLE);
        if (!p[2].isEmpty()) i.setPackage(p[2]);
        try { startActivity(i); }
        catch (Exception e) { toast(Language.text("No matching player app is installed", "Uygun oynatıcı uygulaması yüklü değil")); }
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.US), h = u.getHost();
            if (!"http".equals(sc) && !"https".equals(sc)) {
                if (Tm.isWebViewScheme(sc)) return false;
                if ("intent".equals(sc)) {
                    // yalnız Portal'ın kendi sayfasından, kullanıcı dokunuşuyla, güvenli medya intent'i
                    if (r.isForMainFrame() && r.hasGesture() && isTrustedCurrentPage()) openMediaIntent(u.toString());
                    return true;
                }
                // mailto:, tel: vb. WebView'da hata sayfasına ve yeniden bağlanmaya yol açıyordu
                if (r.isForMainFrame() && r.hasGesture() && Tm.isExternalScheme(sc)) openExternal(u);
                return true;
            }
            // gömülü çerçeve gezintisi tarayıcıyı açmaz
            if (!r.isForMainFrame() || h == null) return false;
            List<String> allUrls = allConfiguredUrls();
            if (Tm.isInternalHost(h, allUrls) || Tm.isAuthUrl(h, u.getPath(), allUrls)) return false;
            try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { return false; }
            return true;
        }
        @Override public void onPageStarted(WebView v, String url, Bitmap favicon) {
            if (url != null && !url.isEmpty()) lastUrl = url;
            prog.setProgress(5);
            prog.setVisibility(View.VISIBLE);
        }
        @Override public void onPageFinished(WebView v, String url) {
            if (url != null && !url.isEmpty()) lastUrl = url;
            prog.setVisibility(View.GONE);
            // sıfırlamadan sonra geri tuşu eski oturumun sayfalarına dönmesin
            if (clearHistoryOnLoad && !"about:blank".equals(url)) { clearHistoryOnLoad = false; v.clearHistory(); }
            v.evaluateJavascript("document.documentElement.style.setProperty('--sai-t','0px','important')", null);
            v.evaluateJavascript(Dl.BLOB_SHIM, null);
            pushTheme(v);
        }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) {
                prog.setVisibility(View.GONE);
                long now = System.currentTimeMillis();
                // zaman aşımı / ulaşılamadı: bir kez öbür adrese (LAN <-> Tailscale, sonra uzak Portal) kendiliğinden geç
                if (!remoteMode && now - lastAutoRepick > 20000 && !Store.urls(MainActivity.this, Store.PANEL_URLS).isEmpty()) {
                    lastAutoRepick = now;
                    Uri u = r.getUrl();
                    String path = u.getEncodedPath() == null ? defaultPath() : u.getEncodedPath() + (u.getEncodedQuery() != null ? "?" + u.getEncodedQuery() : "");
                    activePanel = "";
                    connect(path, true);
                    return;
                }
                showError(Language.text("Connection failed\n\nCheck the network or the address in Settings.\n\n", "Bağlantı kurulamadı\n\nAğı ya da Ayarlar'daki adresi kontrol edin.\n\n") + e.getDescription());
            }
        }
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            if (Build.VERSION.SDK_INT < 26) return false;
            if (v != web) return true;
            if (customView != null) hideCustom();
            String u = web.getUrl();
            if (u == null || u.isEmpty()) u = lastUrl;
            root.removeView(web);
            try { web.setWebChromeClient(null); web.destroy(); } catch (Exception ignored) {}
            web = createWeb();
            root.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
            prog.setVisibility(View.GONE);
            if (u != null && !u.isEmpty()) web.loadUrl(u);
            else connect(pendingPath, true);
            return true;
        }
    }
}
